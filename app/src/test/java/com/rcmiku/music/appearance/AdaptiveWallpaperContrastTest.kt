package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveWallpaperContrastTest {

    @Test
    fun darkWallpaperWithLowScrimFlipsToCrispLightBareText() {
        val effLum = AdaptiveWallpaperContrast.effectiveBackdropLuminance(
            zoneLuminance = 0.08f,
            scrimAlpha = 0.10f,
            isDarkTheme = false
        )
        assertTrue(effLum < AdaptiveWallpaperContrast.BARE_FLIP_THRESHOLD)
        val bare = AdaptiveWallpaperContrast.resolveBareTextStyle(effLum)
        assertTrue(bare.isLightOnDark)
        val textLum = AdaptiveWallpaperContrast.colorRelativeLuminance(bare.color)
        assertTrue(AdaptiveWallpaperContrast.wcagContrastRatio(textLum, effLum) >= 4.5)
    }

    @Test
    fun brightWallpaperKeepsDarkInkBareText() {
        val effLum = AdaptiveWallpaperContrast.effectiveBackdropLuminance(
            zoneLuminance = 0.90f,
            scrimAlpha = 0.30f,
            isDarkTheme = false
        )
        val bare = AdaptiveWallpaperContrast.resolveBareTextStyle(effLum)
        assertFalse(bare.isLightOnDark)
        val textLum = AdaptiveWallpaperContrast.colorRelativeLuminance(bare.color)
        assertTrue(AdaptiveWallpaperContrast.wcagContrastRatio(textLum, effLum) >= 4.5)
    }

    @Test
    fun glassContentFlipsForDarkBlendedGlassAndMaintainsWcagRatio() {
        val darkGlassLum = AdaptiveWallpaperContrast.blendedGlassLuminance(
            effectiveBackdropLum = 0.15f,
            glassOpacity = 0.25f,
            isDarkTheme = false
        )
        val lightOnDark = AdaptiveWallpaperContrast.resolveGlassContentColors(darkGlassLum)
        assertTrue(lightOnDark.isLightOnDark)
        assertTrue(
            AdaptiveWallpaperContrast.wcagContrastRatio(
                AdaptiveWallpaperContrast.colorRelativeLuminance(lightOnDark.primaryContent),
                darkGlassLum
            ) >= 4.5
        )

        val brightGlassLum = AdaptiveWallpaperContrast.blendedGlassLuminance(
            effectiveBackdropLum = 0.85f,
            glassOpacity = 0.35f,
            isDarkTheme = false
        )
        val darkOnLight = AdaptiveWallpaperContrast.resolveGlassContentColors(brightGlassLum)
        assertFalse(darkOnLight.isLightOnDark)
        assertTrue(
            AdaptiveWallpaperContrast.wcagContrastRatio(
                AdaptiveWallpaperContrast.colorRelativeLuminance(darkOnLight.primaryContent),
                brightGlassLum
            ) >= 4.5
        )
    }

    @Test
    fun computesDistinctThreeZoneLuminances() {
        val w = 10
        val h = 100
        val pixels = IntArray(w * h) { idx ->
            val y = idx / w
            when {
                y < 22 -> 0xFF000000.toInt() // Dark top
                y >= 78 -> 0xFFFFFFFF.toInt() // Bright bottom
                else -> 0xFF808080.toInt() // Mid gray
            }
        }
        val analysis = WallpaperReadability.analyzePixelsZoned(pixels, w, h)
        assertTrue(analysis.topLuminance < 0.05f)
        assertTrue(analysis.midLuminance in 0.45f..0.55f)
        assertTrue(analysis.bottomLuminance > 0.95f)
        assertEquals(0xFF000000.toInt(), pixels[0])
    }

    @Test
    fun darkTopZoneWallpaperProducesCrispWhiteTopAppBarStyle() {
        val topSettings = AppearanceSettings(
            backdropMode = BackdropMode.CUSTOM_IMAGE,
            hasCustomWallpaper = true,
            wallpaperTopLuminance = 0.06f,
            wallpaperMidLuminance = 0.85f,
            wallpaperBottomLuminance = 0.90f,
            manualScrimAlpha = 0.05f
        )
        val topZoneLum = AdaptiveWallpaperContrast.zoneLuminanceFor(topSettings, WallpaperZone.TOP)
        val effTopLum = AdaptiveWallpaperContrast.effectiveBackdropLuminance(
            zoneLuminance = topZoneLum,
            scrimAlpha = 0.05f,
            isDarkTheme = false
        )
        val topStyle = AdaptiveWallpaperContrast.resolveBareTextStyle(effTopLum)
        assertTrue(topStyle.isLightOnDark)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF8FAFF), topStyle.color)
        assertTrue(
            AdaptiveWallpaperContrast.wcagContrastRatio(
                AdaptiveWallpaperContrast.colorRelativeLuminance(topStyle.color),
                effTopLum
            ) >= 4.5
        )
    }

    @Test
    fun midLuminanceWallpaperAround48PercentKeepsCrispWhiteBareText() {
        assertEquals(0.62f, AdaptiveWallpaperContrast.BARE_FLIP_THRESHOLD, 0.0001f)
        val effMidLum = AdaptiveWallpaperContrast.effectiveBackdropLuminance(
            zoneLuminance = 0.30f,
            scrimAlpha = 0.26f,
            isDarkTheme = false
        )
        assertTrue("Expected effMidLum ($effMidLum) to stay below 0.62", effMidLum < 0.62f)
        val bare = AdaptiveWallpaperContrast.resolveBareTextStyle(effMidLum)
        assertTrue(bare.isLightOnDark)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF8FAFF), bare.color)
    }
}
