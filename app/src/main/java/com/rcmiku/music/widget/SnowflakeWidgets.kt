package com.rcmiku.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.PreblurredWallpaper
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WidgetBgCrop
import com.rcmiku.music.appearance.WidgetStyle
import com.rcmiku.music.constants.dynamicThemeColorKey
import com.rcmiku.music.constants.themeSeedColorKey
import com.rcmiku.music.playback.PlaybackService
import com.rcmiku.music.playback.PlaybackSessionStore
import com.rcmiku.music.ui.theme.AppThemeSeed
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

object WidgetActions {
    const val ACTION_PLAY_PAUSE = "com.snowflake.music.widget.PLAY_PAUSE"
    const val ACTION_PREV = "com.snowflake.music.widget.PREV"
    const val ACTION_NEXT = "com.snowflake.music.widget.NEXT"
    const val ACTION_LIKE = "com.snowflake.music.widget.LIKE"
}

enum class WidgetLayoutTier {
    SQUARE_2X2,
    COMPACT_4X1,
    CARD_4X2,
    LARGE_4X3
}

data class SystemWallpaperTone(
    val supportsDarkText: Boolean,
    val primaryArgb: Int? = null,
    val secondaryArgb: Int? = null
)

data class WidgetPalette(
    val bgStartArgb: Int,
    val bgEndArgb: Int,
    val borderArgb: Int,
    val titleArgb: Int,
    val subtitleArgb: Int,
    val iconArgb: Int,
    val playCircleArgb: Int,
    val playIconArgb: Int,
    val likedHeartArgb: Int,
    val progressTintArgb: Int = playCircleArgb
)

/**
 * Pure Kotlin responsive layout tiering, aspect-matched background sizing,
 * live app-theme accent resolution, and WCAG high-contrast widget palette engine.
 */
object WidgetStyling {

    fun resolveLayoutTier(widthDp: Float, heightDp: Float): WidgetLayoutTier = when {
        widthDp < 185f -> WidgetLayoutTier.SQUARE_2X2
        heightDp < 92f -> WidgetLayoutTier.COMPACT_4X1
        heightDp >= 168f -> WidgetLayoutTier.LARGE_4X3
        else -> WidgetLayoutTier.CARD_4X2
    }

    /**
     * Aspect-matched full-bleed background bitmap dimensions per layout tier so
     * gradients stay crisp and corners are clipped geometrically by widget_clip_outline.
     */
    fun backgroundDimensionsFor(tier: WidgetLayoutTier): Pair<Int, Int> = when (tier) {
        WidgetLayoutTier.SQUARE_2X2 -> 240 to 240
        WidgetLayoutTier.COMPACT_4X1 -> 480 to 120
        WidgetLayoutTier.CARD_4X2 -> 480 to 240
        WidgetLayoutTier.LARGE_4X3 -> 480 to 360
    }

    /**
     * Matches MainScreen + SnowflakeTheme accent precedence verbatim so widgets always
     * mirror the app's true theme color instead of using any hardcoded blue.
     */
    fun resolveAppThemeAccentArgb(
        appearance: AppearanceSettings,
        artworkDominantArgb: Int?,
        useDynamicThemeColor: Boolean,
        systemDynamicAccentArgb: Int?,
        selectedThemeSeedArgb: Int
    ): Int = when {
        appearance.followArtworkColor &&
            appearance.backdropMode == BackdropMode.CUSTOM_IMAGE &&
            appearance.hasCustomWallpaper -> appearance.wallpaperDominantArgb

        appearance.followArtworkColor &&
            appearance.backdropMode != BackdropMode.SOLID_M3 &&
            artworkDominantArgb != null -> artworkDominantArgb

        useDynamicThemeColor && systemDynamicAccentArgb != null -> systemDynamicAccentArgb

        else -> selectedThemeSeedArgb
    }

    fun resolvePalette(
        style: WidgetStyle,
        opacity: Float,
        isDarkTheme: Boolean,
        artworkDominantArgb: Int,
        appAccentArgb: Int = artworkDominantArgb,
        uiStyleMode: UiStyleMode = UiStyleMode.LIQUID_GLASS,
        hasCustomWidgetBg: Boolean = false,
        widgetBgLuminance: Float = 0.25f,
        wallpaperTone: SystemWallpaperTone? = null,
        mistLuminanceOverride: Float? = null
    ): WidgetPalette {
        val clampedOpacity = opacity.coerceIn(
            AppearanceSettings.MIN_WIDGET_OPACITY,
            AppearanceSettings.MAX_WIDGET_OPACITY
        )
        val effectiveStyle = if (style == WidgetStyle.CUSTOM_IMAGE && !hasCustomWidgetBg) {
            WidgetStyle.SYSTEM_GLASS
        } else {
            style
        }
        val alphaByte = (clampedOpacity * 255f).toInt().coerceIn(0, 255)
        val borderAlpha = if (effectiveStyle == WidgetStyle.SYSTEM_GLASS && uiStyleMode == UiStyleMode.MATERIAL_3) {
            (clampedOpacity * 0.24f * 255f).toInt().coerceIn(0, 255)
        } else {
            (clampedOpacity * 0.56f * 255f).toInt().coerceIn(0, 255)
        }
        val accentRgb = appAccentArgb and 0x00FFFFFF
        val opaqueAccent = (0xFF shl 24) or accentRgb

        // Adjust accent slightly when a very pale seed sits on a light card or very dark on dark card.
        val lightButtonFill = ensureButtonVisibility(opaqueAccent, onLightSurface = true)
        val darkButtonFill = ensureButtonVisibility(opaqueAccent, onLightSurface = false)
        val lightButtonIcon = pickHighContrastIcon(lightButtonFill)
        val darkButtonIcon = pickHighContrastIcon(darkButtonFill)

        return when (effectiveStyle) {
            WidgetStyle.CUSTOM_IMAGE -> {
                val useLightText = widgetBgLuminance < 0.56f
                val playFill = if (useLightText) 0xF0FFFFFF.toInt() else lightButtonFill
                val playIcon = if (useLightText) {
                    pickHighContrastIcon(
                        0xFFFFFFFF.toInt(),
                        preferredDark = blendRgb(accentRgb, 0x0F1926, 0.55f) or (0xFF shl 24)
                    )
                } else {
                    lightButtonIcon
                }
                val scrimColor = if (useLightText) 0x0E1622 else 0xF6F9FD
                val scrimStrength = if (useLightText) 0.42f else 0.46f
                WidgetPalette(
                    bgStartArgb = argbWithAlpha(scrimColor, (clampedOpacity * scrimStrength * 255f).toInt()),
                    bgEndArgb = argbWithAlpha(scrimColor, (clampedOpacity * (scrimStrength + 0.14f).coerceAtMost(0.75f) * 255f).toInt()),
                    borderArgb = argbWithAlpha(if (useLightText) 0xFFFFFF else 0x162436, borderAlpha),
                    titleArgb = if (useLightText) 0xFFF8FBFF.toInt() else 0xFF0E1622.toInt(),
                    subtitleArgb = if (useLightText) 0xFFE3EDF8.toInt() else 0xFF283749.toInt(),
                    iconArgb = if (useLightText) 0xFFF5F9FF.toInt() else 0xFF132030.toInt(),
                    playCircleArgb = playFill,
                    playIconArgb = playIcon,
                    likedHeartArgb = if (useLightText) 0xFFFF7A98.toInt() else 0xFFE5395B.toInt(),
                    progressTintArgb = playFill
                )
            }

            WidgetStyle.ARTWORK_GRADIENT -> {
                // Blurred album-cover mist ("封面柔雾")
                val baseRgb = artworkDominantArgb and 0x00FFFFFF
                val lum = mistLuminanceOverride ?: WallpaperReadability.relativeLuminance(artworkDominantArgb)
                val useLightText = lum < 0.56f
                val playFill = if (useLightText) 0xF2FFFFFF.toInt() else lightButtonFill
                val playIcon = if (useLightText) {
                    pickHighContrastIcon(
                        0xFFFFFFFF.toInt(),
                        preferredDark = blendRgb(baseRgb, 0x0F2034, 0.58f) or (0xFF shl 24)
                    )
                } else {
                    lightButtonIcon
                }
                val veilRgb = if (useLightText) blendRgb(baseRgb, 0x0C1524, 0.58f) else blendRgb(baseRgb, 0xF6F9FD, 0.62f)
                WidgetPalette(
                    bgStartArgb = argbWithAlpha(veilRgb, (clampedOpacity * 0.36f * 255f).toInt()),
                    bgEndArgb = argbWithAlpha(veilRgb, (clampedOpacity * 0.52f * 255f).toInt()),
                    borderArgb = argbWithAlpha(if (useLightText) 0xFFFFFF else 0x162436, borderAlpha),
                    titleArgb = if (useLightText) 0xFFF9FCFF.toInt() else 0xFF0E1622.toInt(),
                    subtitleArgb = if (useLightText) 0xFFE4EEF8.toInt() else 0xFF283749.toInt(),
                    iconArgb = if (useLightText) 0xFFF4F8FF.toInt() else 0xFF152233.toInt(),
                    playCircleArgb = playFill,
                    playIconArgb = playIcon,
                    likedHeartArgb = if (useLightText) 0xFFFF7A98.toInt() else 0xFFE5395B.toInt(),
                    progressTintArgb = playFill
                )
            }

            WidgetStyle.SYSTEM_GLASS -> {
                // Both LIQUID_GLASS and MATERIAL_3 strictly share app polarity (isDarkTheme)
                // and app accent color (appAccentArgb) — differing only in material finish.
                if (isDarkTheme) {
                    val startRgb = blendRgb(0x131B29, accentRgb, 0.14f)
                    val endRgb = blendRgb(0x1D283A, accentRgb, 0.24f)
                    WidgetPalette(
                        bgStartArgb = argbWithAlpha(startRgb, alphaByte),
                        bgEndArgb = argbWithAlpha(endRgb, alphaByte),
                        borderArgb = argbWithAlpha(
                            blendRgb(accentRgb, 0xFFFFFF, 0.55f),
                            (borderAlpha * if (uiStyleMode == UiStyleMode.LIQUID_GLASS) 0.90f else 0.72f).toInt().coerceAtMost(215)
                        ),
                        titleArgb = 0xFFF7FAFF.toInt(),
                        subtitleArgb = 0xFFD8E3F2.toInt(),
                        iconArgb = 0xFFEEF4FC.toInt(),
                        playCircleArgb = darkButtonFill,
                        playIconArgb = darkButtonIcon,
                        likedHeartArgb = 0xFFFF6E8E.toInt(),
                        progressTintArgb = darkButtonFill
                    )
                } else {
                    val startRgb = blendRgb(0xF8FBFF, accentRgb, 0.07f)
                    val endRgb = blendRgb(0xEDF3FA, accentRgb, 0.15f)
                    WidgetPalette(
                        bgStartArgb = argbWithAlpha(startRgb, alphaByte),
                        bgEndArgb = argbWithAlpha(endRgb, alphaByte),
                        borderArgb = argbWithAlpha(
                            blendRgb(0xFFFFFF, accentRgb, 0.28f),
                            (borderAlpha * 1.25f).toInt().coerceAtMost(220)
                        ),
                        titleArgb = 0xFF101925.toInt(),
                        subtitleArgb = 0xFF2E3F54.toInt(),
                        iconArgb = 0xFF1B2B3F.toInt(),
                        playCircleArgb = lightButtonFill,
                        playIconArgb = lightButtonIcon,
                        likedHeartArgb = 0xFFE5395B.toInt(),
                        progressTintArgb = lightButtonFill
                    )
                }
            }
        }
    }

    fun wcagContrastRatio(argbA: Int, argbB: Int): Double {
        val l1 = linearLuminance(argbA)
        val l2 = linearLuminance(argbB)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun pickHighContrastIcon(
        buttonFillArgb: Int,
        preferredLight: Int = 0xFFFFFFFF.toInt(),
        preferredDark: Int = 0xFF0E1622.toInt()
    ): Int {
        val lightRatio = wcagContrastRatio(preferredLight, buttonFillArgb)
        val darkRatio = wcagContrastRatio(preferredDark, buttonFillArgb)
        return when {
            lightRatio >= darkRatio && lightRatio >= 4.5 -> preferredLight
            darkRatio >= 4.5 -> preferredDark
            wcagContrastRatio(0xFFFFFFFF.toInt(), buttonFillArgb) >= wcagContrastRatio(0xFF000000.toInt(), buttonFillArgb) -> 0xFFFFFFFF.toInt()
            else -> 0xFF000000.toInt()
        }
    }

    private fun ensureButtonVisibility(accentArgb: Int, onLightSurface: Boolean): Int {
        val surface = if (onLightSurface) 0xFFEEF3FA.toInt() else 0xFF1A2434.toInt()
        if (wcagContrastRatio(accentArgb, surface) >= 2.6) return (0xFF shl 24) or (accentArgb and 0x00FFFFFF)
        val target = if (onLightSurface) 0x162438 else 0xEEF5FF
        val rgb = accentArgb and 0x00FFFFFF
        var blended = rgb
        for (step in 1..6) {
            blended = blendRgb(rgb, target, step * 0.12f)
            val candidate = (0xFF shl 24) or blended
            if (wcagContrastRatio(candidate, surface) >= 2.6) return candidate
        }
        return (0xFF shl 24) or blended
    }

    private fun linearLuminance(argb: Int): Double {
        fun lin(ch: Int): Double {
            val c = (ch and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * lin(argb ushr 16) + 0.7152 * lin(argb ushr 8) + 0.0722 * lin(argb)
    }

    private fun argbWithAlpha(rgb: Int, alpha: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (rgb and 0x00FFFFFF)

    private fun blendRgb(rgbA: Int, rgbB: Int, ratioB: Float): Int {
        val t = ratioB.coerceIn(0f, 1f)
        val rA = (rgbA ushr 16) and 0xFF
        val gA = (rgbA ushr 8) and 0xFF
        val bA = rgbA and 0xFF
        val rB = (rgbB ushr 16) and 0xFF
        val gB = (rgbB ushr 8) and 0xFF
        val bB = rgbB and 0xFF
        val r = (rA + (rB - rA) * t).toInt().coerceIn(0, 255)
        val g = (gA + (gB - gA) * t).toInt().coerceIn(0, 255)
        val b = (bA + (bB - bA) * t).toInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or b
    }
}

@OptIn(UnstableApi::class)
private fun dispatchWidgetControlClick(context: Context, action: String) {
    val serviceIntent = Intent(context, PlaybackService::class.java).apply {
        this.action = action
        putExtra(WidgetColdStartPolicy.EXTRA_FROM_WIDGET, true)
    }
    val started = runCatching {
        ContextCompat.startForegroundService(context, serviceIntent)
    }.isSuccess
    if (!started) {
        // Fallback for extreme OEM battery savers that reject background FGS starts:
        // open MainActivity carrying the pending widget action so playback still resumes cleanly.
        runCatching {
            val activityIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(WidgetColdStartPolicy.EXTRA_PENDING_WIDGET_ACTION, action)
            }
            context.startActivity(activityIntent)
        }
    }
}

class SnowflakeCompactWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (WidgetColdStartPolicy.isWidgetAction(action)) {
            dispatchWidgetControlClick(context, action!!)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }
}

class SnowflakeCardWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (WidgetColdStartPolicy.isWidgetAction(action)) {
            dispatchWidgetControlClick(context, action!!)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }
}

/**
 * Pure native Android AppWidget updater supporting 3 clear visual styles
 * (system theme / artwork gradient / aspect-locked custom image), full 0%-100% opacity,
 * geometric clipToOutline rounded corners at all resize ratios, Android 12+ SizeF layouts,
 * and real-time synchronization with the app's true theme accent color.
 */
object SnowflakeWidgetUpdater {

    data class Snapshot(
        val title: String = "Snowflake",
        val artist: String = "轻盈听歌",
        val isPlaying: Boolean = false,
        val isLiked: Boolean = false,
        val showLike: Boolean = false,
        val artworkUri: String? = null,
        val progressPercent: Int = 0
    )

    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile
    private var lastSnapshot = Snapshot()
    @Volatile
    private var cachedArtworkUri: String? = null
    @Volatile
    private var cachedArtworkBitmap: Bitmap? = null
    @Volatile
    private var cachedDominantArgb: Int? = null
    @Volatile
    private var cachedMistArtworkUri: String? = null
    private val cachedMistByKey = HashMap<String, Pair<Bitmap, Float>>()
    @Volatile
    private var cachedWidgetBgVersion: Long = -1L
    @Volatile
    private var cachedWidgetBgBitmap: Bitmap? = null
    @Volatile
    private var lastAppearance: AppearanceSettings = AppearanceSettings()
    @Volatile
    private var lastUseDynamicColor: Boolean = false
    @Volatile
    private var lastThemeSeedArgb: Int = AppThemeSeed.PURPLE.seedColor.toArgb()

    fun invalidateCustomBgCache() {
        cachedWidgetBgVersion = -1L
        cachedWidgetBgBitmap = null
    }

    fun refreshCustomBgBlur(context: Context, blurDp: Float) {
        val ctx = context.applicationContext
        lastAppearance = lastAppearance.copy(
            widgetBgBlurDp = WidgetImageCropMath.clampBlurDp(blurDp)
        )
        renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        pushLastSnapshot(ctx)
    }

    /**
     * Preserves title, artist, cover, background and theme while forcing the play/pause
     * button to show "play" when the playback service stops or is removed.
     */
    fun markPausedPreserveVisuals(context: Context) {
        val ctx = context.applicationContext
        val pausedSnap = lastSnapshot.copy(isPlaying = false)
        lastSnapshot = pausedSnap
        val immediateArt = if (pausedSnap.artworkUri == cachedArtworkUri) cachedArtworkBitmap else null
        renderAll(ctx, pausedSnap, immediateArt, cachedDominantArgb)
    }

    @OptIn(UnstableApi::class)
    fun pushLastSnapshot(context: Context) {
        val ctx = context.applicationContext
        ioScope.launch {
            loadThemePrefs(ctx)
            ensureCustomBgLoaded(ctx, lastAppearance)
            val serviceAlive = PlaybackService.isServiceAlive
            if (WidgetColdStartPolicy.shouldHydrateSnapshotFromSession(
                    lastSnapshot.title,
                    lastSnapshot.artworkUri
                )
            ) {
                val saved = runCatching { PlaybackSessionStore.loadSync(ctx) }.getOrNull()
                val activeItem = saved?.items?.getOrNull(saved.currentIndex)
                if (activeItem != null && activeItem.title.isNotBlank()) {
                    val durMs = activeItem.durationMs.coerceAtLeast(0L)
                    val pct = if (durMs > 0L) {
                        ((saved.positionMs.coerceAtLeast(0L) * 100L) / durMs).toInt().coerceIn(0, 100)
                    } else 0
                    lastSnapshot = Snapshot(
                        title = activeItem.title,
                        artist = activeItem.artist.ifBlank { "未知歌手" },
                        isPlaying = false,
                        isLiked = false,
                        showLike = !activeItem.isLocal,
                        artworkUri = activeItem.artworkUri.takeIf { it.isNotBlank() },
                        progressPercent = pct
                    )
                }
            }
            val correctedSnap = lastSnapshot.copy(
                isPlaying = WidgetColdStartPolicy.resolveWidgetIsPlaying(
                    serviceAlive = serviceAlive,
                    playerIsPlaying = lastSnapshot.isPlaying
                )
            )
            lastSnapshot = correctedSnap
            val targetUri = correctedSnap.artworkUri
            if (targetUri != null && targetUri != cachedArtworkUri) {
                val loaded = loadBoundedRoundedBitmapAndColor(ctx, targetUri, targetPx = 192, cornerPx = 30f)
                if (loaded != null) {
                    cachedArtworkUri = targetUri
                    cachedArtworkBitmap = loaded.first
                    cachedDominantArgb = loaded.second
                }
            }
            renderAll(ctx, correctedSnap, cachedArtworkBitmap, cachedDominantArgb)
        }
    }

    fun pushWithThemeOverride(
        context: Context,
        useDynamicColor: Boolean? = null,
        themeSeedArgb: Int? = null
    ) {
        val ctx = context.applicationContext
        if (useDynamicColor != null) lastUseDynamicColor = useDynamicColor
        if (themeSeedArgb != null) lastThemeSeedArgb = themeSeedArgb
        renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        ioScope.launch {
            loadThemePrefs(ctx)
            ensureCustomBgLoaded(ctx, lastAppearance)
            if (useDynamicColor != null) lastUseDynamicColor = useDynamicColor
            if (themeSeedArgb != null) lastThemeSeedArgb = themeSeedArgb
            renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        }
    }

    fun refreshStyleAndOpacity(context: Context, style: WidgetStyle, opacity: Float) {
        val ctx = context.applicationContext
        lastAppearance = lastAppearance.copy(widgetStyle = style, widgetOpacity = opacity)
        renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        pushLastSnapshot(ctx)
    }

    fun refreshCustomBgTransform(
        context: Context,
        tierKey: String,
        scale: Float,
        focusX: Float,
        focusY: Float
    ) {
        val ctx = context.applicationContext
        val crop = WidgetBgCrop(
            scale = WidgetImageCropMath.clampZoom(scale),
            focusX = WidgetImageCropMath.clampFocus(focusX),
            focusY = WidgetImageCropMath.clampFocus(focusY)
        )
        lastAppearance = lastAppearance.withTierCrop(tierKey, crop)
        renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        pushLastSnapshot(ctx)
    }

    fun updateAll(
        context: Context,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isLiked: Boolean,
        showLike: Boolean,
        artworkUri: String?,
        progressPercent: Int = 0
    ) {
        val ctx = context.applicationContext
        val snap = Snapshot(
            title = title.ifBlank { "Snowflake" },
            artist = artist.ifBlank { "轻盈听歌" },
            isPlaying = isPlaying,
            isLiked = isLiked,
            showLike = showLike,
            artworkUri = artworkUri?.takeIf { it.isNotBlank() },
            progressPercent = progressPercent.coerceIn(0, 100)
        )
        lastSnapshot = snap

        val manager = AppWidgetManager.getInstance(ctx)
        val hasCompact = manager.getAppWidgetIds(
            ComponentName(ctx, SnowflakeCompactWidgetProvider::class.java)
        ).isNotEmpty()
        val hasCard = manager.getAppWidgetIds(
            ComponentName(ctx, SnowflakeCardWidgetProvider::class.java)
        ).isNotEmpty()
        if (!hasCompact && !hasCard) return

        val immediateArt = if (snap.artworkUri == cachedArtworkUri) cachedArtworkBitmap else null
        renderAll(ctx, snap, immediateArt, cachedDominantArgb)

        ioScope.launch {
            loadThemePrefs(ctx)
            ensureCustomBgLoaded(ctx, lastAppearance)
            if (snap.artworkUri != null && snap.artworkUri != cachedArtworkUri) {
                val targetUri = snap.artworkUri
                val loaded = loadBoundedRoundedBitmapAndColor(ctx, targetUri, targetPx = 192, cornerPx = 30f)
                if (loaded != null) {
                    cachedArtworkUri = targetUri
                    cachedArtworkBitmap = loaded.first
                    cachedDominantArgb = loaded.second
                }
            }
            renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        }
    }

    private fun ensureCustomBgLoaded(ctx: Context, appearance: AppearanceSettings) {
        if (!appearance.hasCustomWidgetBg) {
            cachedWidgetBgBitmap = null
            cachedWidgetBgVersion = -1L
            return
        }
        if (appearance.widgetBgVersion == cachedWidgetBgVersion && cachedWidgetBgBitmap != null) {
            return
        }
        val bmp = WidgetBackgroundStore.loadOriginalBitmap(ctx)
        cachedWidgetBgBitmap = bmp
        cachedWidgetBgVersion = if (bmp != null) appearance.widgetBgVersion else -1L
    }

    private suspend fun loadThemePrefs(ctx: Context) {
        runCatching {
            val appearance = AppearanceRepository.observe(ctx).first()
            val prefs = ctx.dataStore.data.first()
            lastAppearance = appearance
            lastUseDynamicColor = prefs[dynamicThemeColorKey] ?: false
            val seedName = prefs[themeSeedColorKey]
            val seed = AppThemeSeed.entries.firstOrNull { it.name == seedName } ?: AppThemeSeed.PURPLE
            lastThemeSeedArgb = seed.seedColor.toArgb()
        }
    }

    @OptIn(UnstableApi::class)
    private fun renderAll(
        context: Context,
        snap: Snapshot,
        artwork: Bitmap?,
        artworkDominantArgb: Int?
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val systemDynamicAccentArgb = if (lastUseDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val resId = if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
            runCatching { ContextCompat.getColor(context, resId) }.getOrNull()
        } else null

        val appAccentArgb = WidgetStyling.resolveAppThemeAccentArgb(
            appearance = lastAppearance,
            artworkDominantArgb = artworkDominantArgb,
            useDynamicThemeColor = lastUseDynamicColor,
            systemDynamicAccentArgb = systemDynamicAccentArgb,
            selectedThemeSeedArgb = lastThemeSeedArgb
        )
        val customBgBmp = if (lastAppearance.widgetStyle == WidgetStyle.CUSTOM_IMAGE &&
            lastAppearance.hasCustomWidgetBg
        ) {
            cachedWidgetBgBitmap ?: WidgetBackgroundStore.loadOriginalBitmap(context)?.also {
                cachedWidgetBgBitmap = it
                cachedWidgetBgVersion = lastAppearance.widgetBgVersion
            }
        } else {
            null
        }
        val usableCustomBg = customBgBmp?.takeIf { !it.isRecycled }

        // Pre-resolve cached blurred artwork mist so palette luminance adapts accurately
        val mistArtwork = if (lastAppearance.widgetStyle == WidgetStyle.ARTWORK_GRADIENT) {
            artwork?.takeIf { !it.isRecycled }
        } else null
        val mistKey = snap.artworkUri ?: cachedArtworkUri
        if (mistKey != cachedMistArtworkUri) {
            synchronized(cachedMistByKey) {
                cachedMistByKey.clear()
                cachedMistArtworkUri = mistKey
            }
        }
        fun getOrBuildArtworkMist(key: String, w: Int, h: Int): Pair<Bitmap, Float>? {
            val src = mistArtwork ?: return null
            synchronized(cachedMistByKey) {
                cachedMistByKey[key]?.let { return it }
            }
            val built = buildArtworkMistSourceAndLuminance(src, w, h) ?: return null
            synchronized(cachedMistByKey) {
                cachedMistByKey[key] = built
            }
            return built
        }
        val referenceMistLum = if (mistArtwork != null) {
            getOrBuildArtworkMist("CARD_4X2_480x240", 480, 240)?.second
        } else null

        val palette = WidgetStyling.resolvePalette(
            style = lastAppearance.widgetStyle,
            opacity = lastAppearance.widgetOpacity,
            isDarkTheme = isDark,
            artworkDominantArgb = artworkDominantArgb ?: appAccentArgb,
            appAccentArgb = appAccentArgb,
            uiStyleMode = lastAppearance.uiStyleMode,
            hasCustomWidgetBg = usableCustomBg != null,
            widgetBgLuminance = lastAppearance.widgetBgLuminance,
            mistLuminanceOverride = referenceMistLum
        )

        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun controlPi(providerClass: Class<out AppWidgetProvider>, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, providerClass).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        val bgCache = mutableMapOf<String, Bitmap>()
        fun bgForDimensions(key: String, tier: WidgetLayoutTier, w: Int, h: Int): Bitmap = bgCache.getOrPut(key) {
            when {
                usableCustomBg != null -> {
                    val tierCrop = lastAppearance.cropForTier(tier.name)
                    createCroppedCustomBg(
                        source = usableCustomBg,
                        width = w,
                        height = h,
                        zoom = tierCrop.scale,
                        focusX = tierCrop.focusX,
                        focusY = tierCrop.focusY,
                        blurDp = lastAppearance.widgetBgBlurDp,
                        opacity = lastAppearance.widgetOpacity,
                        palette = palette
                    )
                }
                mistArtwork != null -> {
                    val mist = getOrBuildArtworkMist(key, w, h)
                    if (mist != null) {
                        composeBlurredMistBg(
                            mistSource = mist.first,
                            width = w,
                            height = h,
                            opacity = lastAppearance.widgetOpacity,
                            palette = palette
                        )
                    } else {
                        createLiquidGlassBg(w, h, palette, lastAppearance.widgetOpacity)
                    }
                }
                lastAppearance.widgetStyle == WidgetStyle.ARTWORK_GRADIENT ||
                    lastAppearance.uiStyleMode == UiStyleMode.LIQUID_GLASS -> {
                    createLiquidGlassBg(w, h, palette, lastAppearance.widgetOpacity)
                }
                else -> createFullBleedGradientBg(w, h, palette)
            }
        }

        fun buildForTier(
            providerClass: Class<out AppWidgetProvider>,
            tier: WidgetLayoutTier,
            reqBase: Int,
            overrideDims: Pair<Int, Int>? = null
        ): RemoteViews {
            val layoutId = when (tier) {
                WidgetLayoutTier.SQUARE_2X2 -> R.layout.widget_square
                WidgetLayoutTier.COMPACT_4X1 -> R.layout.widget_compact
                WidgetLayoutTier.CARD_4X2 -> R.layout.widget_card
                WidgetLayoutTier.LARGE_4X3 -> R.layout.widget_large
            }
            val (bgW, bgH) = overrideDims ?: WidgetStyling.backgroundDimensionsFor(tier)
            val cacheKey = "${tier.name}_${bgW}x${bgH}"
            return RemoteViews(context.packageName, layoutId).apply {
                setImageViewBitmap(R.id.widget_bg, bgForDimensions(cacheKey, tier, bgW, bgH))
                setInt(R.id.widget_border, "setColorFilter", palette.borderArgb)
                setTextViewText(R.id.widget_title, snap.title)
                setTextColor(R.id.widget_title, palette.titleArgb)
                if (tier != WidgetLayoutTier.SQUARE_2X2) {
                    setTextViewText(R.id.widget_artist, snap.artist)
                    setTextColor(R.id.widget_artist, palette.subtitleArgb)
                }
                if (artwork != null) {
                    setImageViewBitmap(R.id.widget_cover, artwork)
                } else {
                    setImageViewResource(R.id.widget_cover, R.drawable.ic_music_note)
                }
                setInt(R.id.widget_prev, "setColorFilter", palette.iconArgb)
                setInt(R.id.widget_next, "setColorFilter", palette.iconArgb)
                setInt(R.id.widget_play_circle, "setColorFilter", palette.playCircleArgb)
                setImageViewResource(
                    R.id.widget_play_pause,
                    if (snap.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                )
                setInt(R.id.widget_play_pause, "setColorFilter", palette.playIconArgb)

                if (tier == WidgetLayoutTier.CARD_4X2 || tier == WidgetLayoutTier.LARGE_4X3) {
                    setViewVisibility(R.id.widget_like, if (snap.showLike) View.VISIBLE else View.GONE)
                    setImageViewResource(
                        R.id.widget_like,
                        if (snap.isLiked) R.drawable.ic_widget_heart_filled else R.drawable.ic_widget_heart_outline
                    )
                    setInt(
                        R.id.widget_like,
                        "setColorFilter",
                        if (snap.isLiked) palette.likedHeartArgb else palette.iconArgb
                    )
                    setOnClickPendingIntent(R.id.widget_like, controlPi(providerClass, WidgetActions.ACTION_LIKE, reqBase + 4))
                }
                if (tier == WidgetLayoutTier.LARGE_4X3) {
                    setProgressBar(R.id.widget_progress, 100, snap.progressPercent, false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setColorStateList(
                            R.id.widget_progress,
                            "setProgressTintList",
                            ColorStateList.valueOf(palette.progressTintArgb)
                        )
                    }
                }

                setOnClickPendingIntent(R.id.widget_cover, openAppPi)
                setOnClickPendingIntent(R.id.widget_text_area, openAppPi)
                setOnClickPendingIntent(R.id.widget_prev, controlPi(providerClass, WidgetActions.ACTION_PREV, reqBase + 1))
                setOnClickPendingIntent(R.id.widget_play_pause, controlPi(providerClass, WidgetActions.ACTION_PLAY_PAUSE, reqBase + 2))
                setOnClickPendingIntent(R.id.widget_next, controlPi(providerClass, WidgetActions.ACTION_NEXT, reqBase + 3))
            }
        }

        fun updateProvider(providerClass: Class<out AppWidgetProvider>, defaultTier: WidgetLayoutTier, reqBase: Int) {
            val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
            if (ids.isEmpty()) return
            for (widgetId in ids) {
                val rv = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val sizeMap = mapOf(
                        SizeF(110f, 110f) to buildForTier(providerClass, WidgetLayoutTier.SQUARE_2X2, reqBase),
                        SizeF(220f, 52f) to buildForTier(providerClass, WidgetLayoutTier.COMPACT_4X1, reqBase),
                        SizeF(250f, 110f) to buildForTier(providerClass, WidgetLayoutTier.CARD_4X2, reqBase),
                        SizeF(250f, 180f) to buildForTier(providerClass, WidgetLayoutTier.LARGE_4X3, reqBase)
                    )
                    RemoteViews(sizeMap)
                } else {
                    val opts = manager.getAppWidgetOptions(widgetId)
                    val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).toFloat()
                    val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, if (defaultTier == WidgetLayoutTier.COMPACT_4X1) 56 else 120).toFloat()
                    val dims = if (usableCustomBg != null) {
                        WidgetImageCropMath.computeBoundedOutputSize(w, h)
                    } else null
                    buildForTier(providerClass, WidgetStyling.resolveLayoutTier(w, h), reqBase, overrideDims = dims)
                }
                manager.updateAppWidget(widgetId, rv)
            }
        }

        updateProvider(SnowflakeCompactWidgetProvider::class.java, WidgetLayoutTier.COMPACT_4X1, reqBase = 200)
        updateProvider(SnowflakeCardWidgetProvider::class.java, WidgetLayoutTier.CARD_4X2, reqBase = 300)
    }

    private fun buildArtworkMistSourceAndLuminance(
        artwork: Bitmap,
        targetW: Int,
        targetH: Int
    ): Pair<Bitmap, Float>? = runCatching {
        val dims = PreblurredWallpaper.computeDownsampledSize(targetW, targetH, maxEdge = 96)
        val workW = dims.width.coerceAtLeast(16)
        val workH = dims.height.coerceAtLeast(12)
        val crop = WidgetImageCropMath.computeCropRect(
            srcW = artwork.width,
            srcH = artwork.height,
            targetW = workW,
            targetH = workH
        )
        val small = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(
            artwork,
            Rect(crop.left, crop.top, crop.right, crop.bottom),
            Rect(0, 0, workW, workH),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        val rawPixels = IntArray(workW * workH)
        small.getPixels(rawPixels, 0, workW, 0, 0, workW, workH)
        val blurred = PreblurredWallpaper.boxBlurArgb(rawPixels, workW, workH, radius = 10, passes = 3)
        val vibrant = WidgetImageCropMath.boostSaturationArgb(blurred, saturationBoost = 1.30f)
        small.setPixels(vibrant, 0, workW, 0, 0, workW, workH)
        val lum = WallpaperReadability.analyzePixels(vibrant).luminance
        small to lum
    }.getOrNull()

    private fun composeBlurredMistBg(
        mistSource: Bitmap,
        width: Int,
        height: Int,
        opacity: Float,
        palette: WidgetPalette
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val alphaByte = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        if (alphaByte > 0) {
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaByte
            }
            canvas.drawBitmap(
                mistSource,
                Rect(0, 0, mistSource.width, mistSource.height),
                Rect(0, 0, width, height),
                imgPaint
            )
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    palette.bgStartArgb,
                    palette.bgEndArgb,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
            drawGlassSheenAndRim(canvas, width, height, opacity)
        }
        return bmp
    }

    private fun createCroppedCustomBg(
        source: Bitmap,
        width: Int,
        height: Int,
        zoom: Float,
        focusX: Float,
        focusY: Float,
        blurDp: Float,
        opacity: Float,
        palette: WidgetPalette
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val alphaByte = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        if (alphaByte > 0) {
            val crop = WidgetImageCropMath.computeCropRect(
                srcW = source.width,
                srcH = source.height,
                targetW = width,
                targetH = height,
                zoom = zoom,
                focusX = focusX,
                focusY = focusY
            )
            val srcRect = Rect(crop.left, crop.top, crop.right, crop.bottom)
            val dstRect = Rect(0, 0, width, height)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaByte
            }
            val blurRadius = WidgetImageCropMath.blurRadiusForDownsampled(blurDp)
            if (blurRadius > 0) {
                val workDims = PreblurredWallpaper.computeDownsampledSize(width, height, maxEdge = 160)
                val workW = workDims.width.coerceAtLeast(16)
                val workH = workDims.height.coerceAtLeast(12)
                val workBmp = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
                Canvas(workBmp).drawBitmap(
                    source,
                    srcRect,
                    Rect(0, 0, workW, workH),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                val px = IntArray(workW * workH)
                workBmp.getPixels(px, 0, workW, 0, 0, workW, workH)
                val blurredPx = PreblurredWallpaper.boxBlurArgb(px, workW, workH, radius = blurRadius, passes = 3)
                workBmp.setPixels(blurredPx, 0, workW, 0, 0, workW, workH)
                canvas.drawBitmap(workBmp, Rect(0, 0, workW, workH), dstRect, imgPaint)
                workBmp.recycle()
            } else {
                canvas.drawBitmap(source, srcRect, dstRect, imgPaint)
            }
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    palette.bgStartArgb,
                    palette.bgEndArgb,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
            drawGlassSheenAndRim(canvas, width, height, opacity)
        }
        return bmp
    }

    /**
     * Liquid glass surface renderer: soft diagonal frosted tint + specular top reflection
     * band + subtle diagonal refraction highlight edge (linearly scaled by opacity).
     */
    private fun createLiquidGlassBg(
        width: Int,
        height: Int,
        palette: WidgetPalette,
        opacity: Float
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                palette.bgStartArgb,
                palette.bgEndArgb,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
        drawGlassSheenAndRim(canvas, width, height, opacity)
        return bmp
    }

    private fun drawGlassSheenAndRim(
        canvas: Canvas,
        width: Int,
        height: Int,
        opacity: Float
    ) {
        val clamped = opacity.coerceIn(0f, 1f)
        if (clamped <= 0.01f) return
        val topHighlightAlpha = (clamped * 0.20f * 255f).toInt().coerceIn(0, 64)
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height * 0.45f,
                (topHighlightAlpha shl 24) or 0xFFFFFF,
                0x00FFFFFF,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height * 0.45f, sheenPaint)

        val rimStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            val tlAlpha = (clamped * 0.48f * 255f).toInt().coerceIn(0, 140)
            val brAlpha = (clamped * 0.16f * 255f).toInt().coerceIn(0, 60)
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                (tlAlpha shl 24) or 0xFFFFFF,
                (brAlpha shl 24) or 0xBFD7F2,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(1.25f, 1.25f, width - 1.25f, height - 1.25f, rimStroke)
    }

    /**
     * Full-bleed gradient bitmap without baked corners: native root clipToOutline
     * with widget_clip_outline handles geometrically perfect corners at every resize ratio.
     */
    private fun createFullBleedGradientBg(
        width: Int,
        height: Int,
        palette: WidgetPalette
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                palette.bgStartArgb,
                palette.bgEndArgb,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
        return bmp
    }

    private fun loadBoundedRoundedBitmapAndColor(
        context: Context,
        uriStr: String,
        targetPx: Int,
        cornerPx: Float
    ): Pair<Bitmap, Int>? = runCatching {
        val safeUriStr = com.rcmiku.ncmapi.utils.SafeHttpsUrl.upgradeKnownMediaUrl(uriStr) ?: uriStr
        val rawBytes = if (safeUriStr.startsWith("http://") || safeUriStr.startsWith("https://")) {
            val conn = (URL(safeUriStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 6_000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        } else {
            context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { it.readBytes() }
                ?: return@runCatching null
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        var sample = 1
        while (boundsOpts.outWidth / sample > targetPx * 2 &&
            boundsOpts.outHeight / sample > targetPx * 2
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return@runCatching null

        val scaled = Bitmap.createScaledBitmap(decoded, targetPx, targetPx, true)
        if (scaled !== decoded) decoded.recycle()

        val sampleSmall = Bitmap.createScaledBitmap(scaled, 24, 24, true)
        val px = IntArray(24 * 24)
        sampleSmall.getPixels(px, 0, 24, 0, 0, 24, 24)
        if (sampleSmall !== scaled) sampleSmall.recycle()
        val dominant = WallpaperReadability.analyzePixels(px).dominantArgb

        val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat()), cornerPx, cornerPx, paint)
        scaled.recycle()
        output to dominant
    }.getOrNull()
}
