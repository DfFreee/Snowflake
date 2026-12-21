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
import kotlin.math.abs

enum class BackdropMode(val label: String) {
    ALBUM_FLOW("随封面流光"),
    CUSTOM_IMAGE("自定义图片"),
    SOLID_M3("纯净 M3")
}

enum class GlassStyle(val label: String) {
    FROSTED("磨砂玻璃"),
    LIQUID_GLASS("液态玻璃")
}

enum class GlassRenderMode(val label: String) {
    SMOOTH_PREBLURRED("丝滑凝光（推荐）"),
    REALTIME_HAZE("旗舰实时模糊")
}

data class AppearanceSettings(
    val backdropMode: BackdropMode = BackdropMode.ALBUM_FLOW,
    val glassStyle: GlassStyle = GlassStyle.LIQUID_GLASS,
    val glassRenderMode: GlassRenderMode = GlassRenderMode.SMOOTH_PREBLURRED,
    val blurRadiusDp: Float = DEFAULT_BLUR_RADIUS_DP,
    val glassOpacity: Float = DEFAULT_GLASS_OPACITY,
    val manualScrimAlpha: Float = AUTO_SCRIM_SENTINEL,
    val wallpaperScale: Float = 1.0f,
    val wallpaperOffsetX: Float = 0f,
    val wallpaperOffsetY: Float = 0f,
    val followArtworkColor: Boolean = true,
    val hasCustomWallpaper: Boolean = false,
    val customWallpaperVersion: Long = 0L,
    val customBlurVersion: Long = 0L,
    val wallpaperLuminance: Float = 0.25f,
    val wallpaperDominantArgb: Int = DEFAULT_DOMINANT_ARGB,
    // Global camera-cutout Dynamic Island config
    val globalIslandEnabled: Boolean = false,
    val islandOffsetXdp: Float = 0f,
    val islandOffsetYdp: Float = 0f,
    val islandWidthDp: Float = DEFAULT_ISLAND_WIDTH_DP,
    val islandHideInLandscape: Boolean = true,
    val islandAutoHideOnPause: Boolean = true
) {
    companion object {
        const val MIN_BLUR_DP = 0f
        const val MAX_BLUR_DP = 32f
        const val DEFAULT_BLUR_RADIUS_DP = 14f

        const val MIN_GLASS_OPACITY = 0.08f
        const val MAX_GLASS_OPACITY = 0.65f
        const val DEFAULT_GLASS_OPACITY = 0.24f

        const val MIN_WALLPAPER_SCALE = 1.0f
        const val MAX_WALLPAPER_SCALE = 2.0f

        const val MIN_ISLAND_OFFSET_X = -40f
        const val MAX_ISLAND_OFFSET_X = 40f
        const val MIN_ISLAND_OFFSET_Y = -20f
        const val MAX_ISLAND_OFFSET_Y = 40f
        const val MIN_ISLAND_WIDTH_DP = 110f
        const val MAX_ISLAND_WIDTH_DP = 200f
        const val DEFAULT_ISLAND_WIDTH_DP = 136f

        const val AUTO_SCRIM_SENTINEL = -1f
        const val DEFAULT_DOMINANT_ARGB = 0xFF2D6CA2.toInt()
    }
}

object GlobalIslandConfigRules {
    fun clampOffsetX(dp: Float): Float =
        dp.coerceIn(AppearanceSettings.MIN_ISLAND_OFFSET_X, AppearanceSettings.MAX_ISLAND_OFFSET_X)

    fun clampOffsetY(dp: Float): Float =
        dp.coerceIn(AppearanceSettings.MIN_ISLAND_OFFSET_Y, AppearanceSettings.MAX_ISLAND_OFFSET_Y)

    fun clampWidthDp(dp: Float): Float =
        dp.coerceIn(AppearanceSettings.MIN_ISLAND_WIDTH_DP, AppearanceSettings.MAX_ISLAND_WIDTH_DP)

    fun shouldShowOverlay(
        enabled: Boolean,
        hasOverlayPermission: Boolean,
        isLandscape: Boolean,
        hideInLandscape: Boolean,
        isRecognizing: Boolean,
        hasActiveTrack: Boolean,
        isPlaying: Boolean,
        pausedDurationMs: Long,
        autoHideOnPause: Boolean,
        pauseHideTimeoutMs: Long = 15_000L
    ): Boolean {
        if (!enabled || !hasOverlayPermission) return false
        if (isLandscape && hideInLandscape) return false
        if (isRecognizing) return true
        if (!hasActiveTrack) return false
        if (!isPlaying && autoHideOnPause && pausedDurationMs >= pauseHideTimeoutMs) return false
        return true
    }
}

data class WallpaperAnalysis(
    val luminance: Float,
    val dominantArgb: Int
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
        return WallpaperAnalysis(luminance = avgLum, dominantArgb = dominant)
    }

    fun recommendedScrimAlpha(wallpaperLuminance: Float, isDarkTheme: Boolean): Float {
        val lum = wallpaperLuminance.coerceIn(0f, 1f)
        return if (isDarkTheme) {
            (0.24f + lum * 0.44f).coerceIn(0.18f, 0.72f)
        } else {
            (0.66f - lum * 0.40f).coerceIn(0.20f, 0.72f)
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
    private val backdropModeKey = stringPreferencesKey("appearance_backdrop_mode")
    private val glassStyleKey = stringPreferencesKey("appearance_glass_style")
    private val glassRenderModeKey = stringPreferencesKey("appearance_glass_render_mode")
    private val blurRadiusKey = floatPreferencesKey("appearance_blur_radius_dp")
    private val glassOpacityKey = floatPreferencesKey("appearance_glass_opacity")
    private val manualScrimKey = floatPreferencesKey("appearance_manual_scrim")
    private val wallpaperScaleKey = floatPreferencesKey("appearance_wallpaper_scale")
    private val wallpaperOffsetXKey = floatPreferencesKey("appearance_wallpaper_offset_x")
    private val wallpaperOffsetYKey = floatPreferencesKey("appearance_wallpaper_offset_y")
    private val followArtworkKey = booleanPreferencesKey("appearance_follow_artwork_color")
    private val hasCustomWallpaperKey = booleanPreferencesKey("appearance_has_custom_wallpaper")
    private val customWallpaperVersionKey = longPreferencesKey("appearance_custom_wallpaper_version")
    private val customBlurVersionKey = longPreferencesKey("appearance_custom_blur_version")
    private val wallpaperLuminanceKey = floatPreferencesKey("appearance_wallpaper_luminance")
    private val wallpaperDominantKey = intPreferencesKey("appearance_wallpaper_dominant_argb")

    private val globalIslandEnabledKey = booleanPreferencesKey("global_island_enabled")
    private val islandOffsetXKey = floatPreferencesKey("global_island_offset_x")
    private val islandOffsetYKey = floatPreferencesKey("global_island_offset_y")
    private val islandWidthKey = floatPreferencesKey("global_island_width_dp")
    private val islandHideLandscapeKey = booleanPreferencesKey("global_island_hide_landscape")
    private val islandAutoHidePauseKey = booleanPreferencesKey("global_island_auto_hide_pause")

    fun observe(context: Context): Flow<AppearanceSettings> =
        context.dataStore.data.map { prefs -> readFrom(prefs) }.distinctUntilChanged()

    private fun readFrom(prefs: androidx.datastore.preferences.core.Preferences): AppearanceSettings =
        AppearanceSettings(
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
            blurRadiusDp = WallpaperReadability.clampBlurDp(
                prefs[blurRadiusKey] ?: AppearanceSettings.DEFAULT_BLUR_RADIUS_DP
            ),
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
            hasCustomWallpaper = prefs[hasCustomWallpaperKey] ?: false,
            customWallpaperVersion = prefs[customWallpaperVersionKey] ?: 0L,
            customBlurVersion = prefs[customBlurVersionKey] ?: 0L,
            wallpaperLuminance = (prefs[wallpaperLuminanceKey] ?: 0.25f).coerceIn(0f, 1f),
            wallpaperDominantArgb = prefs[wallpaperDominantKey]
                ?: AppearanceSettings.DEFAULT_DOMINANT_ARGB,
            globalIslandEnabled = prefs[globalIslandEnabledKey] ?: false,
            islandOffsetXdp = GlobalIslandConfigRules.clampOffsetX(prefs[islandOffsetXKey] ?: 0f),
            islandOffsetYdp = GlobalIslandConfigRules.clampOffsetY(prefs[islandOffsetYKey] ?: 0f),
            islandWidthDp = GlobalIslandConfigRules.clampWidthDp(
                prefs[islandWidthKey] ?: AppearanceSettings.DEFAULT_ISLAND_WIDTH_DP
            ),
            islandHideInLandscape = prefs[islandHideLandscapeKey] ?: true,
            islandAutoHideOnPause = prefs[islandAutoHidePauseKey] ?: true
        )

    suspend fun update(context: Context, transform: (AppearanceSettings) -> AppearanceSettings) {
        context.dataStore.edit { prefs ->
            val next = transform(readFrom(prefs))
            prefs[backdropModeKey] = next.backdropMode.name
            prefs[glassStyleKey] = next.glassStyle.name
            prefs[glassRenderModeKey] = next.glassRenderMode.name
            prefs[blurRadiusKey] = WallpaperReadability.clampBlurDp(next.blurRadiusDp)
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
            prefs[hasCustomWallpaperKey] = next.hasCustomWallpaper
            prefs[customWallpaperVersionKey] = next.customWallpaperVersion
            prefs[customBlurVersionKey] = next.customBlurVersion
            prefs[wallpaperLuminanceKey] = next.wallpaperLuminance.coerceIn(0f, 1f)
            prefs[wallpaperDominantKey] = next.wallpaperDominantArgb
            prefs[globalIslandEnabledKey] = next.globalIslandEnabled
            prefs[islandOffsetXKey] = GlobalIslandConfigRules.clampOffsetX(next.islandOffsetXdp)
            prefs[islandOffsetYKey] = GlobalIslandConfigRules.clampOffsetY(next.islandOffsetYdp)
            prefs[islandWidthKey] = GlobalIslandConfigRules.clampWidthDp(next.islandWidthDp)
            prefs[islandHideLandscapeKey] = next.islandHideInLandscape
            prefs[islandAutoHidePauseKey] = next.islandAutoHideOnPause
        }
    }

    suspend fun resetVisualDefaults(context: Context) {
        update(context) { current ->
            current.copy(
                glassRenderMode = GlassRenderMode.SMOOTH_PREBLURRED,
                blurRadiusDp = AppearanceSettings.DEFAULT_BLUR_RADIUS_DP,
                glassOpacity = AppearanceSettings.DEFAULT_GLASS_OPACITY,
                manualScrimAlpha = AppearanceSettings.AUTO_SCRIM_SENTINEL,
                wallpaperScale = 1.0f,
                wallpaperOffsetX = 0f,
                wallpaperOffsetY = 0f
            )
        }
    }
}
