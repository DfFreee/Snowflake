package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperReadabilityTest {

    @Test
    fun analyzesBrightAndDarkImagesDeterministically() {
        val brightPixels = IntArray(64) { 0xFFF5F8FF.toInt() }
        val darkPixels = IntArray(64) { 0xFF0A0E18.toInt() }

        val bright = WallpaperReadability.analyzePixels(brightPixels)
        val dark = WallpaperReadability.analyzePixels(darkPixels)

        assertTrue(bright.luminance > 0.90f)
        assertTrue(dark.luminance < 0.12f)

        // Repeated sampling produces identical output
        assertEquals(bright, WallpaperReadability.analyzePixels(brightPixels))
        assertEquals(dark, WallpaperReadability.analyzePixels(darkPixels))
    }

    @Test
    fun dominantColorPrefersVibrantAccentOverNeutralBackground() {
        val pixels = IntArray(100) { idx ->
            if (idx < 60) 0xFF101010.toInt() // dark neutral backdrop
            else 0xFF2896F0.toInt() // vibrant ice-blue subject
        }
        val analysis = WallpaperReadability.analyzePixels(pixels)
        val r = (analysis.dominantArgb ushr 16) and 0xFF
        val b = analysis.dominantArgb and 0xFF
        assertTrue("Expected dominant ice-blue (b > r), got r=$r b=$b", b > r + 100)
    }

    @Test
    fun recommendsSafeScrimForLightAndDarkThemes() {
        // Dark theme needs stronger darkening scrim on bright wallpapers
        val darkOnBright = WallpaperReadability.recommendedScrimAlpha(0.95f, isDarkTheme = true)
        val darkOnDark = WallpaperReadability.recommendedScrimAlpha(0.10f, isDarkTheme = true)
        assertTrue(darkOnBright > darkOnDark)
        assertTrue(darkOnBright >= 0.60f)

        // Light theme needs stronger lightening veil on dark wallpapers
        val lightOnDark = WallpaperReadability.recommendedScrimAlpha(0.05f, isDarkTheme = false)
        val lightOnBright = WallpaperReadability.recommendedScrimAlpha(0.90f, isDarkTheme = false)
        assertTrue(lightOnDark > lightOnBright)
        assertTrue(lightOnDark >= 0.60f)
    }

    @Test
    fun clampsVisualParametersWithinSafeBounds() {
        assertEquals(0f, WallpaperReadability.clampBlurDp(-10f), 0.001f)
        assertEquals(32f, WallpaperReadability.clampBlurDp(99f), 0.001f)
        assertEquals(0.08f, WallpaperReadability.clampGlassOpacity(0f), 0.001f)
        assertEquals(0.65f, WallpaperReadability.clampGlassOpacity(1f), 0.001f)
        assertEquals(1.0f, WallpaperReadability.clampWallpaperScale(0.5f), 0.001f)
        assertEquals(2.0f, WallpaperReadability.clampWallpaperScale(5f), 0.001f)
        assertEquals(-1f, WallpaperReadability.clampOffset(-3f), 0.001f)
        assertEquals(1f, WallpaperReadability.clampOffset(3f), 0.001f)
    }
}
