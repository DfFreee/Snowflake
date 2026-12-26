package com.rcmiku.music.widget

import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.appearance.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WidgetImageCropMathTest {

    @Test
    fun maintainsStrictAspectRatioAcrossLandscapePortraitAndSquareForAllFourTiers() {
        val sources = listOf(
            1280 to 720,   // landscape 16:9
            720 to 1280,   // portrait 9:16
            1000 to 1000   // square 1:1
        )
        val tiers = WidgetLayoutTier.entries.map { WidgetStyling.backgroundDimensionsFor(it) }
        val zooms = listOf(1.0f, 1.5f, 2.5f, 3.0f)

        for ((srcW, srcH) in sources) {
            for ((targetW, targetH) in tiers) {
                val expectedAspect = targetW.toFloat() / targetH.toFloat()
                for (zoom in zooms) {
                    val rect = WidgetImageCropMath.computeCropRect(
                        srcW = srcW,
                        srcH = srcH,
                        targetW = targetW,
                        targetH = targetH,
                        zoom = zoom,
                        focusX = 0.2f,
                        focusY = 0.8f
                    )
                    assertTrue("left out of bounds: $rect", rect.left >= 0)
                    assertTrue("top out of bounds: $rect", rect.top >= 0)
                    assertTrue("right out of bounds for $srcW: $rect", rect.right <= srcW)
                    assertTrue("bottom out of bounds for $srcH: $rect", rect.bottom <= srcH)
                    val diff = abs(rect.aspectRatio - expectedAspect)
                    assertTrue(
                        "Expected aspect $expectedAspect for src=${srcW}x$srcH dst=${targetW}x$targetH zoom=$zoom, got ${rect.aspectRatio} ($rect)",
                        diff <= 0.03f
                    )
                }
            }
        }
    }

    @Test
    fun clampsZoomAndFocusOutOfBoundsSafely() {
        assertEquals(AppearanceSettings.MIN_WIDGET_BG_SCALE, WidgetImageCropMath.clampZoom(0.2f), 0.001f)
        assertEquals(AppearanceSettings.MAX_WIDGET_BG_SCALE, WidgetImageCropMath.clampZoom(9.0f), 0.001f)
        assertEquals(0f, WidgetImageCropMath.clampFocus(-0.5f), 0.001f)
        assertEquals(1f, WidgetImageCropMath.clampFocus(1.7f), 0.001f)

        val rect = WidgetImageCropMath.computeCropRect(
            srcW = 1000,
            srcH = 800,
            targetW = 480,
            targetH = 120,
            zoom = 10f,
            focusX = -5f,
            focusY = 5f
        )
        assertEquals(0, rect.left)
        assertEquals(800, rect.bottom)
    }

    @Test
    fun migratesLegacyTransparentWidgetStylesToSystemGlass() {
        assertEquals(WidgetStyle.SYSTEM_GLASS, WidgetStyle.fromStoredName("TRANSPARENT_LIGHT"))
        assertEquals(WidgetStyle.SYSTEM_GLASS, WidgetStyle.fromStoredName("TRANSPARENT_DARK"))
        assertEquals(WidgetStyle.SYSTEM_GLASS, WidgetStyle.fromStoredName("SYSTEM_GLASS"))
        assertEquals(WidgetStyle.ARTWORK_GRADIENT, WidgetStyle.fromStoredName("ARTWORK_GRADIENT"))
        assertEquals(WidgetStyle.CUSTOM_IMAGE, WidgetStyle.fromStoredName("CUSTOM_IMAGE"))
        assertEquals(WidgetStyle.SYSTEM_GLASS, WidgetStyle.fromStoredName("UNKNOWN_OLD_VALUE"))
        assertEquals(WidgetStyle.SYSTEM_GLASS, WidgetStyle.fromStoredName(null))
    }

    @Test
    fun unlocksFullZeroToHundredPercentLinearOpacityForSystemGlass() {
        assertEquals(0.0f, AppearanceSettings.MIN_WIDGET_OPACITY, 0.001f)
        for (mode in UiStyleMode.entries) {
            val zero = WidgetStyling.resolvePalette(
                style = WidgetStyle.SYSTEM_GLASS,
                opacity = 0.0f,
                isDarkTheme = false,
                artworkDominantArgb = 0xFF3366AA.toInt(),
                uiStyleMode = mode
            )
            val half = WidgetStyling.resolvePalette(
                style = WidgetStyle.SYSTEM_GLASS,
                opacity = 0.5f,
                isDarkTheme = false,
                artworkDominantArgb = 0xFF3366AA.toInt(),
                uiStyleMode = mode
            )
            val full = WidgetStyling.resolvePalette(
                style = WidgetStyle.SYSTEM_GLASS,
                opacity = 1.0f,
                isDarkTheme = false,
                artworkDominantArgb = 0xFF3366AA.toInt(),
                uiStyleMode = mode
            )
            assertEquals(0, (zero.bgStartArgb ushr 24) and 0xFF)
            assertEquals(127, (half.bgStartArgb ushr 24) and 0xFF)
            assertEquals(255, (full.bgStartArgb ushr 24) and 0xFF)
        }
    }

    @Test
    fun adaptsLiquidGlassWidgetContrastToLightAndDarkSystemWallpaperColors() {
        val lightTone = SystemWallpaperTone(supportsDarkText = true, primaryArgb = 0xFFEAF3FF.toInt())
        val darkTone = SystemWallpaperTone(supportsDarkText = false, primaryArgb = 0xFF152238.toInt())

        val lightPalette = WidgetStyling.resolvePalette(
            style = WidgetStyle.SYSTEM_GLASS,
            opacity = 0.55f,
            isDarkTheme = true, // Even if app is dark, light phone wallpaper picks dark ink
            artworkDominantArgb = 0xFF3366AA.toInt(),
            uiStyleMode = UiStyleMode.LIQUID_GLASS,
            wallpaperTone = lightTone
        )
        val darkPalette = WidgetStyling.resolvePalette(
            style = WidgetStyle.SYSTEM_GLASS,
            opacity = 0.55f,
            isDarkTheme = false, // Even if app is light, dark phone wallpaper picks white ink
            artworkDominantArgb = 0xFF3366AA.toInt(),
            uiStyleMode = UiStyleMode.LIQUID_GLASS,
            wallpaperTone = darkTone
        )

        assertTrue(WidgetStyling.wcagContrastRatio(lightPalette.titleArgb, 0xFFF2F7FF.toInt()) >= 4.5)
        assertTrue(WidgetStyling.wcagContrastRatio(darkPalette.titleArgb, 0xFF162030.toInt()) >= 4.5)
        assertTrue(WidgetStyling.wcagContrastRatio(lightPalette.playIconArgb, lightPalette.playCircleArgb) >= 4.5)
        assertTrue(WidgetStyling.wcagContrastRatio(darkPalette.playIconArgb, darkPalette.playCircleArgb) >= 4.5)

        assertTrue(WidgetImageCropMath.resolveWallpaperSupportsDarkText(colorHints = 0x1, primaryArgb = 0xFF111111.toInt(), isDarkThemeFallback = true))
        assertEquals(false, WidgetImageCropMath.resolveWallpaperSupportsDarkText(colorHints = 0x0, primaryArgb = 0xFFFFFFFF.toInt(), isDarkThemeFallback = false))
        assertTrue(WidgetImageCropMath.resolveWallpaperSupportsDarkText(colorHints = null, primaryArgb = 0xFFEFF4FA.toInt(), isDarkThemeFallback = true))
        assertEquals(false, WidgetImageCropMath.resolveWallpaperSupportsDarkText(colorHints = null, primaryArgb = 0xFF182230.toInt(), isDarkThemeFallback = false))
        assertTrue(WidgetImageCropMath.resolveWallpaperSupportsDarkText(colorHints = null, primaryArgb = null, isDarkThemeFallback = false))
    }

    @Test
    fun clampsWidgetBgBlurDpAndMapsRadiusAndSaturationBoost() {
        assertEquals(0f, WidgetImageCropMath.clampBlurDp(-5f), 0.001f)
        assertEquals(24f, WidgetImageCropMath.clampBlurDp(50f), 0.001f)
        assertEquals(0, WidgetImageCropMath.computeBlurPercent(0f))
        assertEquals(50, WidgetImageCropMath.computeBlurPercent(12f))
        assertEquals(100, WidgetImageCropMath.computeBlurPercent(24f))
        assertEquals(0, WidgetImageCropMath.blurRadiusForDownsampled(0f))
        assertEquals(0, WidgetImageCropMath.blurRadiusForDownsampled(0.4f))
        assertTrue(WidgetImageCropMath.blurRadiusForDownsampled(12f) in 4..10)
        assertTrue(WidgetImageCropMath.blurRadiusForDownsampled(24f) in 10..14)

        val boosted = WidgetImageCropMath.boostSaturationArgb(intArrayOf(0xFF80A0C0.toInt()), 1.3f)
        val r = (boosted[0] ushr 16) and 0xFF
        val b = boosted[0] and 0xFF
        assertTrue("Expected chroma spread to increase", (b - r) > (0xC0 - 0x80))
    }
}
