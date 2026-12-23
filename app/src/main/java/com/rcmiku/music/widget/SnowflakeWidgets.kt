package com.rcmiku.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WidgetStyle
import com.rcmiku.music.playback.PlaybackService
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

data class WidgetPalette(
    val bgStartArgb: Int,
    val bgEndArgb: Int,
    val borderArgb: Int,
    val titleArgb: Int,
    val subtitleArgb: Int,
    val iconArgb: Int,
    val playCircleArgb: Int,
    val playIconArgb: Int,
    val likedHeartArgb: Int
)

/**
 * Pure Kotlin responsive layout tiering & high-contrast widget color palette engine.
 */
object WidgetStyling {

    fun resolveLayoutTier(widthDp: Float, heightDp: Float): WidgetLayoutTier = when {
        widthDp < 185f -> WidgetLayoutTier.SQUARE_2X2
        heightDp < 92f -> WidgetLayoutTier.COMPACT_4X1
        heightDp >= 168f -> WidgetLayoutTier.LARGE_4X3
        else -> WidgetLayoutTier.CARD_4X2
    }

    fun resolvePalette(
        style: WidgetStyle,
        opacity: Float,
        isDarkTheme: Boolean,
        artworkDominantArgb: Int
    ): WidgetPalette {
        val clampedOpacity = opacity.coerceIn(
            AppearanceSettings.MIN_WIDGET_OPACITY,
            AppearanceSettings.MAX_WIDGET_OPACITY
        )
        val alphaByte = (clampedOpacity * 255f).toInt().coerceIn(0, 255)
        val borderAlpha = ((if (clampedOpacity < 0.35f) 0.28f else 0.52f) * 255f).toInt()

        return when (style) {
            WidgetStyle.TRANSPARENT_LIGHT -> WidgetPalette(
                bgStartArgb = argbWithAlpha(0xFFFFFF, (clampedOpacity * 0.22f * 255f).toInt()),
                bgEndArgb = argbWithAlpha(0xE8F2FF, (clampedOpacity * 0.16f * 255f).toInt()),
                borderArgb = argbWithAlpha(0xFFFFFF, (borderAlpha * 0.65f).toInt()),
                titleArgb = 0xFFF7FAFF.toInt(),
                subtitleArgb = 0xFFE2ECF7.toInt(),
                iconArgb = 0xFFF7FAFF.toInt(),
                playCircleArgb = 0xE6FFFFFF.toInt(),
                playIconArgb = 0xFF15385B.toInt(),
                likedHeartArgb = 0xFFFF6B8B.toInt()
            )

            WidgetStyle.TRANSPARENT_DARK -> WidgetPalette(
                bgStartArgb = argbWithAlpha(0xFFFFFF, (clampedOpacity * 0.32f * 255f).toInt()),
                bgEndArgb = argbWithAlpha(0xDCEAF8, (clampedOpacity * 0.24f * 255f).toInt()),
                borderArgb = argbWithAlpha(0x1E2E42, (borderAlpha * 0.45f).toInt()),
                titleArgb = 0xFF0D1520.toInt(),
                subtitleArgb = 0xFF283648.toInt(),
                iconArgb = 0xFF132030.toInt(),
                playCircleArgb = 0xFF1F5D99.toInt(),
                playIconArgb = 0xFFFFFFFF.toInt(),
                likedHeartArgb = 0xFFE5395B.toInt()
            )

            WidgetStyle.ARTWORK_GRADIENT -> {
                val baseRgb = artworkDominantArgb and 0x00FFFFFF
                val lum = WallpaperReadability.relativeLuminance(artworkDominantArgb)
                val darkEnd = blendRgb(baseRgb, 0x101A28, 0.38f)
                val lightEnd = blendRgb(baseRgb, 0xF2F7FD, 0.42f)
                val useLightText = lum < 0.56f
                WidgetPalette(
                    bgStartArgb = argbWithAlpha(baseRgb, alphaByte),
                    bgEndArgb = argbWithAlpha(if (useLightText) darkEnd else lightEnd, alphaByte),
                    borderArgb = argbWithAlpha(if (useLightText) 0xFFFFFF else 0x162436, borderAlpha),
                    titleArgb = if (useLightText) 0xFFF8FBFF.toInt() else 0xFF0E1622.toInt(),
                    subtitleArgb = if (useLightText) 0xFFE1ECF8.toInt() else 0xFF29384A.toInt(),
                    iconArgb = if (useLightText) 0xFFF4F8FF.toInt() else 0xFF152233.toInt(),
                    playCircleArgb = if (useLightText) 0xF2FFFFFF.toInt() else 0xFF1E5C99.toInt(),
                    playIconArgb = if (useLightText) blendRgb(baseRgb, 0x0F2640, 0.55f) or (0xFF shl 24) else 0xFFFFFFFF.toInt(),
                    likedHeartArgb = if (useLightText) 0xFFFF7A98.toInt() else 0xFFE5395B.toInt()
                )
            }

            WidgetStyle.SYSTEM_GLASS -> {
                if (isDarkTheme) {
                    WidgetPalette(
                        bgStartArgb = argbWithAlpha(0x162235, alphaByte),
                        bgEndArgb = argbWithAlpha(0x213550, (alphaByte * 0.94f).toInt()),
                        borderArgb = argbWithAlpha(0xB8DCFF, (borderAlpha * 0.65f).toInt()),
                        titleArgb = 0xFFF7FAFF.toInt(),
                        subtitleArgb = 0xFFD4E3F4.toInt(),
                        iconArgb = 0xFFEAF3FF.toInt(),
                        playCircleArgb = 0xFF66B9FF.toInt(),
                        playIconArgb = 0xFF0D2036.toInt(),
                        likedHeartArgb = 0xFFFF6E8E.toInt()
                    )
                } else {
                    WidgetPalette(
                        bgStartArgb = argbWithAlpha(0xF6FBFF, alphaByte),
                        bgEndArgb = argbWithAlpha(0xE1EFFB, alphaByte),
                        borderArgb = argbWithAlpha(0xFFFFFF, (borderAlpha * 1.4f).toInt().coerceAtMost(230)),
                        titleArgb = 0xFF101925.toInt(),
                        subtitleArgb = 0xFF2E3F54.toInt(),
                        iconArgb = 0xFF1B2B3F.toInt(),
                        playCircleArgb = 0xFF2777C2.toInt(),
                        playIconArgb = 0xFFFFFFFF.toInt(),
                        likedHeartArgb = 0xFFE5395B.toInt()
                    )
                }
            }
        }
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

class SnowflakeCompactWidgetProvider : AppWidgetProvider() {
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
 * Pure native Android AppWidget updater supporting 4 visual styles, custom opacity,
 * Android 12+ responsive SizeF layouts (2x2 / 4x1 / 4x2 / 4x3+), and bounded rounded artwork.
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
    private var cachedDominantArgb: Int = AppearanceSettings.DEFAULT_DOMINANT_ARGB
    @Volatile
    private var lastStyle: WidgetStyle = WidgetStyle.SYSTEM_GLASS
    @Volatile
    private var lastOpacity: Float = AppearanceSettings.DEFAULT_WIDGET_OPACITY

    fun pushLastSnapshot(context: Context) {
        val ctx = context.applicationContext
        ioScope.launch {
            val appearance = runCatching { AppearanceRepository.observe(ctx).first() }.getOrNull()
            if (appearance != null) {
                lastStyle = appearance.widgetStyle
                lastOpacity = appearance.widgetOpacity
            }
            renderAll(ctx, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
        }
    }

    fun refreshStyleAndOpacity(context: Context, style: WidgetStyle, opacity: Float) {
        lastStyle = style
        lastOpacity = opacity
        renderAll(context.applicationContext, lastSnapshot, cachedArtworkBitmap, cachedDominantArgb)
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
            val appearance = runCatching { AppearanceRepository.observe(ctx).first() }.getOrNull()
            if (appearance != null) {
                lastStyle = appearance.widgetStyle
                lastOpacity = appearance.widgetOpacity
            }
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

    @OptIn(UnstableApi::class)
    private fun renderAll(
        context: Context,
        snap: Snapshot,
        artwork: Bitmap?,
        dominantArgb: Int
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val palette = WidgetStyling.resolvePalette(
            style = lastStyle,
            opacity = lastOpacity,
            isDarkTheme = isDark,
            artworkDominantArgb = dominantArgb
        )
        val bgBitmap = createRoundedGradientBg(width = 360, height = 160, corner = 34f, palette = palette)

        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun servicePi(action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        fun buildForTier(tier: WidgetLayoutTier, reqBase: Int): RemoteViews {
            val layoutId = when (tier) {
                WidgetLayoutTier.SQUARE_2X2 -> R.layout.widget_square
                WidgetLayoutTier.COMPACT_4X1 -> R.layout.widget_compact
                WidgetLayoutTier.CARD_4X2 -> R.layout.widget_card
                WidgetLayoutTier.LARGE_4X3 -> R.layout.widget_large
            }
            return RemoteViews(context.packageName, layoutId).apply {
                setImageViewBitmap(R.id.widget_bg, bgBitmap)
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
                    setOnClickPendingIntent(R.id.widget_like, servicePi(WidgetActions.ACTION_LIKE, reqBase + 4))
                }
                if (tier == WidgetLayoutTier.LARGE_4X3) {
                    setProgressBar(R.id.widget_progress, 100, snap.progressPercent, false)
                }

                setOnClickPendingIntent(R.id.widget_cover, openAppPi)
                setOnClickPendingIntent(R.id.widget_text_area, openAppPi)
                setOnClickPendingIntent(R.id.widget_prev, servicePi(WidgetActions.ACTION_PREV, reqBase + 1))
                setOnClickPendingIntent(R.id.widget_play_pause, servicePi(WidgetActions.ACTION_PLAY_PAUSE, reqBase + 2))
                setOnClickPendingIntent(R.id.widget_next, servicePi(WidgetActions.ACTION_NEXT, reqBase + 3))
            }
        }

        fun updateProvider(providerClass: Class<out AppWidgetProvider>, defaultTier: WidgetLayoutTier, reqBase: Int) {
            val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
            if (ids.isEmpty()) return
            for (widgetId in ids) {
                val rv = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val sizeMap = mapOf(
                        SizeF(110f, 110f) to buildForTier(WidgetLayoutTier.SQUARE_2X2, reqBase),
                        SizeF(220f, 52f) to buildForTier(WidgetLayoutTier.COMPACT_4X1, reqBase),
                        SizeF(250f, 110f) to buildForTier(WidgetLayoutTier.CARD_4X2, reqBase),
                        SizeF(250f, 180f) to buildForTier(WidgetLayoutTier.LARGE_4X3, reqBase)
                    )
                    RemoteViews(sizeMap)
                } else {
                    val opts = manager.getAppWidgetOptions(widgetId)
                    val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).toFloat()
                    val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, if (defaultTier == WidgetLayoutTier.COMPACT_4X1) 56 else 120).toFloat()
                    buildForTier(WidgetStyling.resolveLayoutTier(w, h), reqBase)
                }
                manager.updateAppWidget(widgetId, rv)
            }
        }

        updateProvider(SnowflakeCompactWidgetProvider::class.java, WidgetLayoutTier.COMPACT_4X1, reqBase = 200)
        updateProvider(SnowflakeCardWidgetProvider::class.java, WidgetLayoutTier.CARD_4X2, reqBase = 300)
    }

    private fun createRoundedGradientBg(
        width: Int,
        height: Int,
        corner: Float,
        palette: WidgetPalette
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(1.5f, 1.5f, width - 1.5f, height - 1.5f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                palette.bgStartArgb,
                palette.bgEndArgb,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, corner, corner, fillPaint)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = palette.borderArgb
        }
        canvas.drawRoundRect(rect, corner, corner, strokePaint)
        return bmp
    }

    private fun loadBoundedRoundedBitmapAndColor(
        context: Context,
        uriStr: String,
        targetPx: Int,
        cornerPx: Float
    ): Pair<Bitmap, Int>? = runCatching {
        val rawBytes = if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
            val conn = (URL(uriStr).openConnection() as HttpURLConnection).apply {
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
