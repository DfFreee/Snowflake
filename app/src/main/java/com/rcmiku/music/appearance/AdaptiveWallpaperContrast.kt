package com.rcmiku.music.appearance

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.foundation.isSystemInDarkTheme
import com.rcmiku.music.ui.glass.LocalAppearanceSettings

enum class WallpaperZone {
    TOP,
    MID,
    BOTTOM
}

data class BareTextContrastStyle(
    val color: Color,
    val shadow: Shadow,
    val isLightOnDark: Boolean
)

data class GlassContentColors(
    val primaryContent: Color,
    val secondaryContent: Color,
    val iconTint: Color,
    val isLightOnDark: Boolean
)

/**
 * Pure Kotlin zone-aware adaptive contrast calculator for complex wallpapers.
 * Ensures bare floating titles, section headers, and glass card content always stay
 * crisp and readable (WCAG >= 4.5:1) regardless of wallpaper brightness or scrim level.
 */
object AdaptiveWallpaperContrast {

    private const val LIGHT_SCRIM_LUMINANCE = 0.96f
    private const val DARK_SCRIM_LUMINANCE = 0.04f
    private const val LIGHT_GLASS_BASE_LUM = 0.95f
    private const val DARK_GLASS_BASE_LUM = 0.09f

    const val BARE_FLIP_THRESHOLD = 0.46f
    const val GLASS_FLIP_THRESHOLD = 0.48f

    fun effectiveBackdropLuminance(
        zoneLuminance: Float,
        scrimAlpha: Float,
        isDarkTheme: Boolean
    ): Float {
        val z = zoneLuminance.coerceIn(0f, 1f)
        val a = scrimAlpha.coerceIn(0f, 1f)
        val scrimLum = if (isDarkTheme) DARK_SCRIM_LUMINANCE else LIGHT_SCRIM_LUMINANCE
        return (z * (1f - a) + scrimLum * a).coerceIn(0f, 1f)
    }

    fun blendedGlassLuminance(
        effectiveBackdropLum: Float,
        glassOpacity: Float,
        isDarkTheme: Boolean
    ): Float {
        val b = effectiveBackdropLum.coerceIn(0f, 1f)
        val a = glassOpacity.coerceIn(0f, 1f)
        val glassBase = if (isDarkTheme) DARK_GLASS_BASE_LUM else LIGHT_GLASS_BASE_LUM
        return (b * (1f - a) + glassBase * a).coerceIn(0f, 1f)
    }

    fun resolveBareTextStyle(effectiveBackdropLum: Float): BareTextContrastStyle {
        val useLightText = effectiveBackdropLum < BARE_FLIP_THRESHOLD
        return if (useLightText) {
            BareTextContrastStyle(
                color = Color(0xFFF6F9FF),
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.68f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f
                ),
                isLightOnDark = true
            )
        } else {
            BareTextContrastStyle(
                color = Color(0xFF0F1620),
                shadow = Shadow(
                    color = Color.White.copy(alpha = 0.72f),
                    offset = Offset(0f, 1f),
                    blurRadius = 6f
                ),
                isLightOnDark = false
            )
        }
    }

    fun resolveGlassContentColors(blendedGlassLum: Float): GlassContentColors {
        val useLightText = blendedGlassLum < GLASS_FLIP_THRESHOLD
        return if (useLightText) {
            GlassContentColors(
                primaryContent = Color(0xFFF7FAFF),
                secondaryContent = Color(0xFFDCE6F2).copy(alpha = 0.90f),
                iconTint = Color(0xFFF7FAFF),
                isLightOnDark = true
            )
        } else {
            GlassContentColors(
                primaryContent = Color(0xFF0B111A),
                secondaryContent = Color(0xFF243040).copy(alpha = 0.88f),
                iconTint = Color(0xFF0B111A),
                isLightOnDark = false
            )
        }
    }

    fun zoneLuminanceFor(settings: AppearanceSettings, zone: WallpaperZone): Float = when (zone) {
        WallpaperZone.TOP -> settings.wallpaperTopLuminance
        WallpaperZone.MID -> settings.wallpaperMidLuminance
        WallpaperZone.BOTTOM -> settings.wallpaperBottomLuminance
    }

    /**
     * Computes the WCAG 2.1 contrast ratio from two gamma-encoded sRGB luma values (0f..1f),
     * matching [WallpaperReadability.relativeLuminance] and [colorRelativeLuminance].
     */
    fun wcagContrastRatio(luminanceA: Float, luminanceB: Float): Double {
        val linA = srgbToLinear(luminanceA)
        val linB = srgbToLinear(luminanceB)
        val lighter = maxOf(linA, linB)
        val darker = minOf(linA, linB)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun srgbToLinear(value: Float): Double {
        val c = value.coerceIn(0f, 1f).toDouble()
        return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    fun colorRelativeLuminance(color: Color): Float =
        (0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue).coerceIn(0f, 1f)
}

@Composable
fun rememberAdaptiveBareTextStyle(
    zone: WallpaperZone = WallpaperZone.MID
): BareTextContrastStyle? {
    val settings = LocalAppearanceSettings.current
    val isDark = isSystemInDarkTheme()
    if (settings.backdropMode != BackdropMode.CUSTOM_IMAGE || !settings.hasCustomWallpaper) {
        return null
    }
    return remember(settings, zone, isDark) {
        val scrim = WallpaperReadability.resolveScrimAlpha(settings, isDark)
        val zoneLum = AdaptiveWallpaperContrast.zoneLuminanceFor(settings, zone)
        val effLum = AdaptiveWallpaperContrast.effectiveBackdropLuminance(zoneLum, scrim, isDark)
        AdaptiveWallpaperContrast.resolveBareTextStyle(effLum)
    }
}

@Composable
fun rememberAdaptiveGlassContentColors(
    zone: WallpaperZone,
    glassOpacityOverride: Float? = null
): GlassContentColors {
    val settings = LocalAppearanceSettings.current
    val isDark = isSystemInDarkTheme()
    val defaultPrimary = MaterialTheme.colorScheme.onSurface
    val defaultSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val defaultIcon = MaterialTheme.colorScheme.onSurface
    if (settings.backdropMode != BackdropMode.CUSTOM_IMAGE || !settings.hasCustomWallpaper) {
        return remember(defaultPrimary, defaultSecondary, defaultIcon, isDark) {
            GlassContentColors(
                primaryContent = defaultPrimary,
                secondaryContent = defaultSecondary,
                iconTint = defaultIcon,
                isLightOnDark = isDark
            )
        }
    }
    return remember(settings, zone, glassOpacityOverride, isDark) {
        val scrim = WallpaperReadability.resolveScrimAlpha(settings, isDark)
        val zoneLum = AdaptiveWallpaperContrast.zoneLuminanceFor(settings, zone)
        val effLum = AdaptiveWallpaperContrast.effectiveBackdropLuminance(zoneLum, scrim, isDark)
        val rawAlpha = glassOpacityOverride ?: settings.glassOpacity
        val blendedLum = AdaptiveWallpaperContrast.blendedGlassLuminance(effLum, rawAlpha, isDark)
        AdaptiveWallpaperContrast.resolveGlassContentColors(blendedLum)
    }
}
