package com.rcmiku.music.appearance

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

enum class UiStyleMode(val label: String, val subtitle: String) {
    MATERIAL_3("纯净 Material 3", "原生圆润卡片与标准控件，干净克制不割裂"),
    LIQUID_GLASS("完整液态玻璃", "全站统一通透毛玻璃、细条滑块与轻盈开关")
}

enum class BackdropMode(val label: String) {
    ALBUM_FLOW("跟随封面"),
    CUSTOM_IMAGE("自定义壁纸"),
    SOLID_M3("纯色默认")
}

enum class GlassStyle(val label: String) {
    FROSTED("普通磨砂"),
    LIQUID_GLASS("液态高亮")
}

enum class GlassRenderMode(val label: String) {
    SMOOTH_PREBLURRED("省电流畅（推荐）"),
    REALTIME_HAZE("实时动态模糊")
}

enum class WidgetStyle(val label: String) {
    SYSTEM_GLASS("跟随应用主题"),
    ARTWORK_GRADIENT("封面柔雾"),
    CUSTOM_IMAGE("自定义图片");

    companion object {
        fun fromStoredName(raw: String?): WidgetStyle = when (raw?.trim()) {
            "TRANSPARENT_LIGHT", "TRANSPARENT_DARK", SYSTEM_GLASS.name -> SYSTEM_GLASS
            ARTWORK_GRADIENT.name -> ARTWORK_GRADIENT
            CUSTOM_IMAGE.name -> CUSTOM_IMAGE
            else -> SYSTEM_GLASS
        }
    }
}

@Serializable
data class WidgetBgCrop(
    val scale: Float = AppearanceSettings.DEFAULT_WIDGET_BG_SCALE,
    val focusX: Float = AppearanceSettings.DEFAULT_WIDGET_BG_FOCUS,
    val focusY: Float = AppearanceSettings.DEFAULT_WIDGET_BG_FOCUS
) {
    fun clamped(): WidgetBgCrop = WidgetBgCrop(
        scale = scale.coerceIn(AppearanceSettings.MIN_WIDGET_BG_SCALE, AppearanceSettings.MAX_WIDGET_BG_SCALE),
        focusX = focusX.coerceIn(0f, 1f),
        focusY = focusY.coerceIn(0f, 1f)
    )
}

object WidgetBgCropsCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(crops: Map<String, WidgetBgCrop>): String {
        if (crops.isEmpty()) return ""
        val sanitized = crops.mapValues { it.value.clamped() }
        return runCatching { json.encodeToString(sanitized) }.getOrDefault("")
    }

    fun decode(raw: String?): Map<String, WidgetBgCrop> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, WidgetBgCrop>>(raw)
                .mapValues { it.value.clamped() }
        }.getOrDefault(emptyMap())
    }
}

data class AppearanceSettings(
    val uiStyleMode: UiStyleMode = UiStyleMode.LIQUID_GLASS,
    val backdropMode: BackdropMode = BackdropMode.ALBUM_FLOW,
    val glassStyle: GlassStyle = GlassStyle.LIQUID_GLASS,
    val glassRenderMode: GlassRenderMode = GlassRenderMode.SMOOTH_PREBLURRED,
    val wallpaperBlurDp: Float = DEFAULT_WALLPAPER_BLUR_DP,
    val glassBlurDp: Float = DEFAULT_GLASS_BLUR_DP,
    val glassOpacity: Float = DEFAULT_GLASS_OPACITY,
    val manualScrimAlpha: Float = AUTO_SCRIM_SENTINEL,
    val wallpaperScale: Float = 1.0f,
    val wallpaperOffsetX: Float = 0f,
    val wallpaperOffsetY: Float = 0f,
    val followArtworkColor: Boolean = true,
    val listTextReadabilityBackdrop: Boolean = false,
    val hasCustomWallpaper: Boolean = false,
    val customWallpaperVersion: Long = 0L,
    val customWallpaperBlurVersion: Long = 0L,
    val customGlassBlurVersion: Long = 0L,
    val wallpaperLuminance: Float = 0.25f,
    val wallpaperTopLuminance: Float = 0.25f,
    val wallpaperMidLuminance: Float = 0.25f,
    val wallpaperBottomLuminance: Float = 0.25f,
    val wallpaperDominantArgb: Int = DEFAULT_DOMINANT_ARGB,
    val widgetStyle: WidgetStyle = WidgetStyle.SYSTEM_GLASS,
    val widgetOpacity: Float = DEFAULT_WIDGET_OPACITY,
    val hasCustomWidgetBg: Boolean = false,
    val widgetBgVersion: Long = 0L,
    val widgetBgLuminance: Float = 0.25f,
    val widgetBgDominantArgb: Int = DEFAULT_DOMINANT_ARGB,
    val widgetBgScale: Float = DEFAULT_WIDGET_BG_SCALE,
    val widgetBgFocusX: Float = DEFAULT_WIDGET_BG_FOCUS,
    val widgetBgFocusY: Float = DEFAULT_WIDGET_BG_FOCUS,
    val widgetBgCrops: Map<String, WidgetBgCrop> = emptyMap(),
    val widgetBgBlurDp: Float = DEFAULT_WIDGET_BG_BLUR_DP,
    // Transient global Dynamic Island config (legacy offset/width/pause prefs ignored safely)
    val globalIslandEnabled: Boolean = false,
    val islandHideInLandscape: Boolean = true
) {
    /**
     * Resolves independent crop params for a widget layout tier, falling back cleanly
     * to the legacy single (widgetBgScale, widgetBgFocusX, widgetBgFocusY) fields.
     */
    fun cropForTier(tierKey: String): WidgetBgCrop =
        (widgetBgCrops[tierKey] ?: WidgetBgCrop(widgetBgScale, widgetBgFocusX, widgetBgFocusY)).clamped()

    /**
     * Returns a copy updating ONLY [tierKey]'s crop without touching any other tier.
     */
    fun withTierCrop(tierKey: String, crop: WidgetBgCrop): AppearanceSettings {
        val nextMap = widgetBgCrops.toMutableMap()
        nextMap[tierKey] = crop.clamped()
        return copy(widgetBgCrops = nextMap)
    }

    companion object {
        const val MIN_BLUR_DP = 0f
        const val MAX_BLUR_DP = 32f
        const val DEFAULT_WALLPAPER_BLUR_DP = 0f
        const val DEFAULT_GLASS_BLUR_DP = 18f
        const val MAX_REALTIME_HAZE_BLUR_DP = 28f

        const val MIN_GLASS_OPACITY = 0.08f
        const val MAX_GLASS_OPACITY = 0.65f
        const val DEFAULT_GLASS_OPACITY = 0.24f

        const val MIN_WIDGET_OPACITY = 0.0f
        const val MAX_WIDGET_OPACITY = 1.0f
        const val DEFAULT_WIDGET_OPACITY = 0.86f

        const val MIN_WIDGET_BG_SCALE = 1.0f
        const val MAX_WIDGET_BG_SCALE = 3.0f
        const val DEFAULT_WIDGET_BG_SCALE = 1.0f
        const val DEFAULT_WIDGET_BG_FOCUS = 0.5f

        const val MIN_WIDGET_BG_BLUR_DP = 0f
        const val MAX_WIDGET_BG_BLUR_DP = 24f
        const val DEFAULT_WIDGET_BG_BLUR_DP = 0f

        const val MIN_WALLPAPER_SCALE = 1.0f
        const val MAX_WALLPAPER_SCALE = 2.0f

        const val AUTO_SCRIM_SENTINEL = -1f
        const val DEFAULT_DOMINANT_ARGB = 0xFF2D6CA2.toInt()
    }
}

/**
 * Pure Kotlin migration and effective-radius rules for decoupled wallpaper/glass blur sliders.
 */
object BlurSettingsMigration {
    data class ResolvedBlur(
        val wallpaperBlurDp: Float,
        val glassBlurDp: Float
    )

    fun resolve(
        savedWallpaperBlur: Float?,
        savedGlassBlur: Float?,
        legacyBlurRadius: Float?
    ): ResolvedBlur {
        val wallpaper = WallpaperReadability.clampBlurDp(
            savedWallpaperBlur ?: AppearanceSettings.DEFAULT_WALLPAPER_BLUR_DP
        )
        val glass = WallpaperReadability.clampBlurDp(
            savedGlassBlur ?: legacyBlurRadius ?: AppearanceSettings.DEFAULT_GLASS_BLUR_DP
        )
        return ResolvedBlur(wallpaperBlurDp = wallpaper, glassBlurDp = glass)
    }

    fun effectiveGlassCacheBlurDp(wallpaperBlurDp: Float, glassBlurDp: Float): Float =
        WallpaperReadability.clampBlurDp(maxOf(wallpaperBlurDp, glassBlurDp))
}

object GlobalIslandConfigRules {
    const val TRACK_FLASH_DURATION_MS = 4_000L
    const val EXPANDED_IDLE_TIMEOUT_MS = 15_000L
    const val EXPAND_DISMISS_LOCK_MS = 250L
    const val RECOGNIZE_MATCHED_DURATION_MS = 6_000L
    const val TRANSITION_DEBOUNCE_MS = 200L
    const val EXIT_ANIMATION_MS = 215L
    const val EXIT_TWEEN_MS = 190
    const val SWIPE_DISMISS_THRESHOLD_DP = 24f
    const val COMPACT_WINDOW_HEIGHT_DP = 104
    const val EXPANDED_WINDOW_HEIGHT_DP = 236

    fun windowHeightDp(isExpanded: Boolean): Int =
        if (isExpanded) EXPANDED_WINDOW_HEIGHT_DP else COMPACT_WINDOW_HEIGHT_DP

    fun shouldShowOverlay(
        enabled: Boolean,
        hasOverlayPermission: Boolean,
        isLandscape: Boolean,
        hideInLandscape: Boolean,
        isRecognizing: Boolean,
        isMatchedShowing: Boolean,
        isTrackFlashActive: Boolean,
        isExpanded: Boolean
    ): Boolean {
        if (!enabled || !hasOverlayPermission) return false
        if (isLandscape && hideInLandscape) return false
        return isExpanded || isRecognizing || isMatchedShowing || isTrackFlashActive
    }

    fun shouldCancelPendingDetach(
        hasPendingDetach: Boolean,
        shouldShowNow: Boolean
    ): Boolean = hasPendingDetach && shouldShowNow

    fun canDismissOnOutsideTouch(
        isExpanded: Boolean,
        expandedAtElapsedMs: Long,
        nowElapsedMs: Long
    ): Boolean {
        if (!isExpanded) return false
        return (nowElapsedMs - expandedAtElapsedMs) >= EXPAND_DISMISS_LOCK_MS
    }

    fun remainingTimeoutMs(
        isExpanded: Boolean,
        isMatchedShowing: Boolean,
        isTrackFlashActive: Boolean
    ): Long? = when {
        isExpanded -> EXPANDED_IDLE_TIMEOUT_MS
        isMatchedShowing -> RECOGNIZE_MATCHED_DURATION_MS
        isTrackFlashActive -> TRACK_FLASH_DURATION_MS
        else -> null
    }
}

data class WallpaperAnalysis(
    val luminance: Float,
    val dominantArgb: Int,
    val topLuminance: Float = luminance,
    val midLuminance: Float = luminance,
    val bottomLuminance: Float = luminance
)

/**
 * Pure Kotlin wallpaper luminance, dominant color sampling, and readability helpers.
 */
object WallpaperReadability {

    fun clampBlurDp(value: Float): Float =
        value.coerceIn(AppearanceSettings.MIN_BLUR_DP, AppearanceSettings.MAX_BLUR_DP)

    fun clampGlassOpacity(value: Float): Float =
        value.coerceIn(AppearanceSettings.MIN_GLASS_OPACITY, AppearanceSettings.MAX_GLASS_OPACITY)

    fun clampWallpaperScale(value: Float): Float =
        value.coerceIn(AppearanceSettings.MIN_WALLPAPER_SCALE, AppearanceSettings.MAX_WALLPAPER_SCALE)

    fun clampOffset(value: Float): Float = value.coerceIn(-1f, 1f)

    fun relativeLuminance(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
    }

    fun analyzePixels(pixels: IntArray): WallpaperAnalysis {
        if (pixels.isEmpty()) {
            return WallpaperAnalysis(0.25f, AppearanceSettings.DEFAULT_DOMINANT_ARGB)
        }

        val counts = IntArray(64)
        val sumR = LongArray(64)
        val sumG = LongArray(64)
        val sumB = LongArray(64)
        var lumSum = 0.0

        for (argb in pixels) {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            lumSum += (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0

            val ri = r ushr 6
            val gi = g ushr 6
            val bi = b ushr 6
            val bucket = (ri shl 4) or (gi shl 2) or bi
            counts[bucket]++
            sumR[bucket] += r.toLong()
            sumG[bucket] += g.toLong()
            sumB[bucket] += b.toLong()
        }

        var bestBucket = 0
        var bestScore = -1f
        for (i in 0 until 64) {
            val c = counts[i]
            if (c == 0) continue
            val avgR = (sumR[i] / c).toInt()
            val avgG = (sumG[i] / c).toInt()
            val avgB = (sumB[i] / c).toInt()
            val maxC = maxOf(avgR, avgG, avgB)
            val minC = minOf(avgR, avgG, avgB)
            val saturation = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC.toFloat()
            val lum = (0.2126f * avgR + 0.7152f * avgG + 0.0722f * avgB) / 255f
            val lumPenalty = 1f - abs(lum - 0.5f) * 0.7f
            val score = c.toFloat() * (0.45f + saturation * 1.4f) * lumPenalty
            if (score > bestScore) {
                bestScore = score
                bestBucket = i
            }
        }

        val dominant = if (counts[bestBucket] > 0) {
            val c = counts[bestBucket]
            val r = (sumR[bestBucket] / c).toInt().coerceIn(0, 255)
            val g = (sumG[bestBucket] / c).toInt().coerceIn(0, 255)
            val b = (sumB[bestBucket] / c).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        } else {
            AppearanceSettings.DEFAULT_DOMINANT_ARGB
        }

        val avgLum = (lumSum / pixels.size.toDouble()).toFloat().coerceIn(0f, 1f)
        return WallpaperAnalysis(
            luminance = avgLum,
            dominantArgb = dominant,
            topLuminance = avgLum,
            midLuminance = avgLum,
            bottomLuminance = avgLum
        )
    }

    /**
     * Computes Rec.709 relative luminance across three vertical screen zones:
     * top (0%..22%), mid (22%..78%), bottom (78%..100%).
     */
    fun analyzePixelsZoned(pixels: IntArray, width: Int, height: Int): WallpaperAnalysis {
        val base = analyzePixels(pixels)
        if (pixels.isEmpty() || width <= 0 || height <= 0 || pixels.size < width * height) {
            return base
        }
        val topEnd = (height * 0.22f).toInt().coerceIn(1, height)
        val bottomStart = (height * 0.78f).toInt().coerceIn(topEnd, height)

        var topSum = 0.0; var topCnt = 0
        var midSum = 0.0; var midCnt = 0
        var botSum = 0.0; var botCnt = 0
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val lum = relativeLuminance(pixels[rowOffset + x]).toDouble()
                when {
                    y < topEnd -> { topSum += lum; topCnt++ }
                    y >= bottomStart -> { botSum += lum; botCnt++ }
                    else -> { midSum += lum; midCnt++ }
                }
            }
        }
        return base.copy(
            topLuminance = if (topCnt > 0) (topSum / topCnt).toFloat().coerceIn(0f, 1f) else base.luminance,
            midLuminance = if (midCnt > 0) (midSum / midCnt).toFloat().coerceIn(0f, 1f) else base.luminance,
            bottomLuminance = if (botCnt > 0) (botSum / botCnt).toFloat().coerceIn(0f, 1f) else base.luminance
        )
    }

    fun recommendedScrimAlpha(wallpaperLuminance: Float, isDarkTheme: Boolean): Float {
        val lum = wallpaperLuminance.coerceIn(0f, 1f)
        return if (isDarkTheme) {
            (0.30f + lum * 0.44f).coerceIn(0.26f, 0.76f)
        } else {
            (0.70f - lum * 0.34f).coerceIn(0.32f, 0.76f)
        }
    }

    fun resolveScrimAlpha(settings: AppearanceSettings, isDarkTheme: Boolean): Float =
        if (settings.manualScrimAlpha >= 0f) {
            settings.manualScrimAlpha.coerceIn(0f, 0.75f)
        } else {
            recommendedScrimAlpha(settings.wallpaperLuminance, isDarkTheme)
        }
}

object AppearanceRepository {
    private val uiStyleModeKey = stringPreferencesKey("appearance_ui_style_mode")
    private val backdropModeKey = stringPreferencesKey("appearance_backdrop_mode")
    private val glassStyleKey = stringPreferencesKey("appearance_glass_style")
    private val glassRenderModeKey = stringPreferencesKey("appearance_glass_render_mode")
    private val legacyBlurRadiusKey = floatPreferencesKey("appearance_blur_radius_dp")
    private val wallpaperBlurKey = floatPreferencesKey("appearance_wallpaper_blur_dp")
    private val glassBlurKey = floatPreferencesKey("appearance_glass_blur_dp")
    private val glassOpacityKey = floatPreferencesKey("appearance_glass_opacity")
    private val manualScrimKey = floatPreferencesKey("appearance_manual_scrim")
    private val wallpaperScaleKey = floatPreferencesKey("appearance_wallpaper_scale")
    private val wallpaperOffsetXKey = floatPreferencesKey("appearance_wallpaper_offset_x")
    private val wallpaperOffsetYKey = floatPreferencesKey("appearance_wallpaper_offset_y")
    private val followArtworkKey = booleanPreferencesKey("appearance_follow_artwork_color")
    private val listTextBackdropKey = booleanPreferencesKey("appearance_list_text_readability_backdrop")
    private val hasCustomWallpaperKey = booleanPreferencesKey("appearance_has_custom_wallpaper")
    private val customWallpaperVersionKey = longPreferencesKey("appearance_custom_wallpaper_version")
    private val legacyCustomBlurVersionKey = longPreferencesKey("appearance_custom_blur_version")
    private val customWallpaperBlurVersionKey = longPreferencesKey("appearance_custom_wallpaper_blur_version")
    private val customGlassBlurVersionKey = longPreferencesKey("appearance_custom_glass_blur_version")
    private val wallpaperLuminanceKey = floatPreferencesKey("appearance_wallpaper_luminance")
    private val wallpaperTopLumKey = floatPreferencesKey("appearance_wallpaper_top_luminance")
    private val wallpaperMidLumKey = floatPreferencesKey("appearance_wallpaper_mid_luminance")
    private val wallpaperBottomLumKey = floatPreferencesKey("appearance_wallpaper_bottom_luminance")
    private val wallpaperDominantKey = intPreferencesKey("appearance_wallpaper_dominant_argb")
    private val widgetStyleKey = stringPreferencesKey("appearance_widget_style")
    private val widgetOpacityKey = floatPreferencesKey("appearance_widget_opacity")
    private val hasCustomWidgetBgKey = booleanPreferencesKey("appearance_has_custom_widget_bg")
    private val widgetBgVersionKey = longPreferencesKey("appearance_widget_bg_version")
    private val widgetBgLuminanceKey = floatPreferencesKey("appearance_widget_bg_luminance")
    private val widgetBgDominantKey = intPreferencesKey("appearance_widget_bg_dominant_argb")
    private val widgetBgScaleKey = floatPreferencesKey("appearance_widget_bg_scale")
    private val widgetBgFocusXKey = floatPreferencesKey("appearance_widget_bg_focus_x")
    private val widgetBgFocusYKey = floatPreferencesKey("appearance_widget_bg_focus_y")
    private val widgetBgCropsJsonKey = stringPreferencesKey("appearance_widget_bg_crops_json")
    private val widgetBgBlurKey = floatPreferencesKey("appearance_widget_bg_blur_dp")

    private val globalIslandEnabledKey = booleanPreferencesKey("global_island_enabled")
    private val islandHideLandscapeKey = booleanPreferencesKey("global_island_hide_landscape")

    fun observe(context: Context): Flow<AppearanceSettings> =
        context.dataStore.data.map { prefs -> readFrom(prefs) }.distinctUntilChanged()

    private fun readFrom(prefs: androidx.datastore.preferences.core.Preferences): AppearanceSettings {
        val resolvedBlur = BlurSettingsMigration.resolve(
            savedWallpaperBlur = prefs[wallpaperBlurKey],
            savedGlassBlur = prefs[glassBlurKey],
            legacyBlurRadius = prefs[legacyBlurRadiusKey]
        )
        return AppearanceSettings(
            uiStyleMode = runCatching {
                UiStyleMode.valueOf(prefs[uiStyleModeKey] ?: UiStyleMode.LIQUID_GLASS.name)
            }.getOrDefault(UiStyleMode.LIQUID_GLASS),
            backdropMode = runCatching {
                BackdropMode.valueOf(prefs[backdropModeKey] ?: BackdropMode.ALBUM_FLOW.name)
            }.getOrDefault(BackdropMode.ALBUM_FLOW),
            glassStyle = runCatching {
                GlassStyle.valueOf(prefs[glassStyleKey] ?: GlassStyle.LIQUID_GLASS.name)
            }.getOrDefault(GlassStyle.LIQUID_GLASS),
            glassRenderMode = runCatching {
                GlassRenderMode.valueOf(
                    prefs[glassRenderModeKey] ?: GlassRenderMode.SMOOTH_PREBLURRED.name
                )
            }.getOrDefault(GlassRenderMode.SMOOTH_PREBLURRED),
            wallpaperBlurDp = resolvedBlur.wallpaperBlurDp,
            glassBlurDp = resolvedBlur.glassBlurDp,
            glassOpacity = WallpaperReadability.clampGlassOpacity(
                prefs[glassOpacityKey] ?: AppearanceSettings.DEFAULT_GLASS_OPACITY
            ),
            manualScrimAlpha = prefs[manualScrimKey] ?: AppearanceSettings.AUTO_SCRIM_SENTINEL,
            wallpaperScale = WallpaperReadability.clampWallpaperScale(
                prefs[wallpaperScaleKey] ?: 1.0f
            ),
            wallpaperOffsetX = WallpaperReadability.clampOffset(prefs[wallpaperOffsetXKey] ?: 0f),
            wallpaperOffsetY = WallpaperReadability.clampOffset(prefs[wallpaperOffsetYKey] ?: 0f),
            followArtworkColor = prefs[followArtworkKey] ?: true,
            listTextReadabilityBackdrop = prefs[listTextBackdropKey] ?: false,
            hasCustomWallpaper = prefs[hasCustomWallpaperKey] ?: false,
            customWallpaperVersion = prefs[customWallpaperVersionKey] ?: 0L,
            customWallpaperBlurVersion = prefs[customWallpaperBlurVersionKey] ?: 0L,
            customGlassBlurVersion = prefs[customGlassBlurVersionKey]
                ?: prefs[legacyCustomBlurVersionKey]
                ?: 0L,
            wallpaperLuminance = (prefs[wallpaperLuminanceKey] ?: 0.25f).coerceIn(0f, 1f),
            wallpaperTopLuminance = (prefs[wallpaperTopLumKey] ?: prefs[wallpaperLuminanceKey] ?: 0.25f).coerceIn(0f, 1f),
            wallpaperMidLuminance = (prefs[wallpaperMidLumKey] ?: prefs[wallpaperLuminanceKey] ?: 0.25f).coerceIn(0f, 1f),
            wallpaperBottomLuminance = (prefs[wallpaperBottomLumKey] ?: prefs[wallpaperLuminanceKey] ?: 0.25f).coerceIn(0f, 1f),
            wallpaperDominantArgb = prefs[wallpaperDominantKey]
                ?: AppearanceSettings.DEFAULT_DOMINANT_ARGB,
            widgetStyle = WidgetStyle.fromStoredName(prefs[widgetStyleKey]),
            widgetOpacity = (prefs[widgetOpacityKey] ?: AppearanceSettings.DEFAULT_WIDGET_OPACITY)
                .coerceIn(AppearanceSettings.MIN_WIDGET_OPACITY, AppearanceSettings.MAX_WIDGET_OPACITY),
            hasCustomWidgetBg = prefs[hasCustomWidgetBgKey] ?: false,
            widgetBgVersion = prefs[widgetBgVersionKey] ?: 0L,
            widgetBgLuminance = (prefs[widgetBgLuminanceKey] ?: 0.25f).coerceIn(0f, 1f),
            widgetBgDominantArgb = prefs[widgetBgDominantKey]
                ?: AppearanceSettings.DEFAULT_DOMINANT_ARGB,
            widgetBgScale = (prefs[widgetBgScaleKey] ?: AppearanceSettings.DEFAULT_WIDGET_BG_SCALE)
                .coerceIn(AppearanceSettings.MIN_WIDGET_BG_SCALE, AppearanceSettings.MAX_WIDGET_BG_SCALE),
            widgetBgFocusX = (prefs[widgetBgFocusXKey] ?: AppearanceSettings.DEFAULT_WIDGET_BG_FOCUS)
                .coerceIn(0f, 1f),
            widgetBgFocusY = (prefs[widgetBgFocusYKey] ?: AppearanceSettings.DEFAULT_WIDGET_BG_FOCUS)
                .coerceIn(0f, 1f),
            widgetBgCrops = WidgetBgCropsCodec.decode(prefs[widgetBgCropsJsonKey]),
            widgetBgBlurDp = (prefs[widgetBgBlurKey] ?: AppearanceSettings.DEFAULT_WIDGET_BG_BLUR_DP)
                .coerceIn(AppearanceSettings.MIN_WIDGET_BG_BLUR_DP, AppearanceSettings.MAX_WIDGET_BG_BLUR_DP),
            globalIslandEnabled = prefs[globalIslandEnabledKey] ?: false,
            islandHideInLandscape = prefs[islandHideLandscapeKey] ?: true
        )
    }

    suspend fun update(context: Context, transform: (AppearanceSettings) -> AppearanceSettings) {
        context.dataStore.edit { prefs ->
            val next = transform(readFrom(prefs))
            prefs[uiStyleModeKey] = next.uiStyleMode.name
            prefs[backdropModeKey] = next.backdropMode.name
            prefs[glassStyleKey] = next.glassStyle.name
            prefs[glassRenderModeKey] = next.glassRenderMode.name
            prefs[wallpaperBlurKey] = WallpaperReadability.clampBlurDp(next.wallpaperBlurDp)
            prefs[glassBlurKey] = WallpaperReadability.clampBlurDp(next.glassBlurDp)
            prefs[glassOpacityKey] = WallpaperReadability.clampGlassOpacity(next.glassOpacity)
            prefs[manualScrimKey] = if (next.manualScrimAlpha < 0f) {
                AppearanceSettings.AUTO_SCRIM_SENTINEL
            } else {
                next.manualScrimAlpha.coerceIn(0f, 0.75f)
            }
            prefs[wallpaperScaleKey] = WallpaperReadability.clampWallpaperScale(next.wallpaperScale)
            prefs[wallpaperOffsetXKey] = WallpaperReadability.clampOffset(next.wallpaperOffsetX)
            prefs[wallpaperOffsetYKey] = WallpaperReadability.clampOffset(next.wallpaperOffsetY)
            prefs[followArtworkKey] = next.followArtworkColor
            prefs[listTextBackdropKey] = next.listTextReadabilityBackdrop
            prefs[hasCustomWallpaperKey] = next.hasCustomWallpaper
            prefs[customWallpaperVersionKey] = next.customWallpaperVersion
            prefs[customWallpaperBlurVersionKey] = next.customWallpaperBlurVersion
            prefs[customGlassBlurVersionKey] = next.customGlassBlurVersion
            prefs[wallpaperLuminanceKey] = next.wallpaperLuminance.coerceIn(0f, 1f)
            prefs[wallpaperTopLumKey] = next.wallpaperTopLuminance.coerceIn(0f, 1f)
            prefs[wallpaperMidLumKey] = next.wallpaperMidLuminance.coerceIn(0f, 1f)
            prefs[wallpaperBottomLumKey] = next.wallpaperBottomLuminance.coerceIn(0f, 1f)
            prefs[wallpaperDominantKey] = next.wallpaperDominantArgb
            prefs[widgetStyleKey] = next.widgetStyle.name
            prefs[widgetOpacityKey] = next.widgetOpacity
                .coerceIn(AppearanceSettings.MIN_WIDGET_OPACITY, AppearanceSettings.MAX_WIDGET_OPACITY)
            prefs[hasCustomWidgetBgKey] = next.hasCustomWidgetBg
            prefs[widgetBgVersionKey] = next.widgetBgVersion
            prefs[widgetBgLuminanceKey] = next.widgetBgLuminance.coerceIn(0f, 1f)
            prefs[widgetBgDominantKey] = next.widgetBgDominantArgb
            prefs[widgetBgScaleKey] = next.widgetBgScale
                .coerceIn(AppearanceSettings.MIN_WIDGET_BG_SCALE, AppearanceSettings.MAX_WIDGET_BG_SCALE)
            prefs[widgetBgFocusXKey] = next.widgetBgFocusX.coerceIn(0f, 1f)
            prefs[widgetBgFocusYKey] = next.widgetBgFocusY.coerceIn(0f, 1f)
            prefs[widgetBgCropsJsonKey] = WidgetBgCropsCodec.encode(next.widgetBgCrops)
            prefs[widgetBgBlurKey] = next.widgetBgBlurDp
                .coerceIn(AppearanceSettings.MIN_WIDGET_BG_BLUR_DP, AppearanceSettings.MAX_WIDGET_BG_BLUR_DP)
            prefs[globalIslandEnabledKey] = next.globalIslandEnabled
            prefs[islandHideLandscapeKey] = next.islandHideInLandscape
        }
    }

    suspend fun resetVisualDefaults(context: Context) {
        update(context) { current ->
            current.copy(
                glassRenderMode = GlassRenderMode.SMOOTH_PREBLURRED,
                wallpaperBlurDp = AppearanceSettings.DEFAULT_WALLPAPER_BLUR_DP,
                glassBlurDp = AppearanceSettings.DEFAULT_GLASS_BLUR_DP,
                glassOpacity = AppearanceSettings.DEFAULT_GLASS_OPACITY,
                manualScrimAlpha = AppearanceSettings.AUTO_SCRIM_SENTINEL,
                wallpaperScale = 1.0f,
                wallpaperOffsetX = 0f,
                wallpaperOffsetY = 0f,
                listTextReadabilityBackdrop = false
            )
        }
    }
}
