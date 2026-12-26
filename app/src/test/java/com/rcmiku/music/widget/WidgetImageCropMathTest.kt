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
    fun keepsSamePolarityAndAccentAcrossMaterial3AndLiquidGlassSystemWidgets() {
        val conflictingDarkGreenTone = SystemWallpaperTone(
            supportsDarkText = false,
            primaryArgb = 0xFF1F6E4A.toInt()
        )
        val conflictingLightTone = SystemWallpaperTone(
            supportsDarkText = true,
            primaryArgb = 0xFFEAF3FF.toInt()
        )
        val appAccent = 0xFFD75A8A.toInt()

        for (dark in listOf(false, true)) {
            val m3 = WidgetStyling.resolvePalette(
                style = WidgetStyle.SYSTEM_GLASS,
                opacity = 0.65f,
                isDarkTheme = dark,
                artworkDominantArgb = appAccent,
                appAccentArgb = appAccent,
                uiStyleMode = UiStyleMode.MATERIAL_3,
                wallpaperTone = conflictingLightTone
            )
            val glass = WidgetStyling.resolvePalette(
                style = WidgetStyle.SYSTEM_GLASS,
                opacity = 0.65f,
                isDarkTheme = dark,
                artworkDominantArgb = appAccent,
                appAccentArgb = appAccent,
                uiStyleMode = UiStyleMode.LIQUID_GLASS,
                wallpaperTone = conflictingDarkGreenTone
            )
            // Same polarity (bg/title/subtitle/icon) and same accent button color
            assertEquals(m3.bgStartArgb, glass.bgStartArgb)
            assertEquals(m3.bgEndArgb, glass.bgEndArgb)
            assertEquals(m3.titleArgb, glass.titleArgb)
            assertEquals(m3.subtitleArgb, glass.subtitleArgb)
            assertEquals(m3.playCircleArgb, glass.playCircleArgb)
            assertEquals(m3.playIconArgb, glass.playIconArgb)
            assertTrue(WidgetStyling.wcagContrastRatio(glass.playIconArgb, glass.playCircleArgb) >= 4.5)
        }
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

    @Test
    fun isolatesPerTierWidgetCropsWithLegacyFallbackAndSafeJsonCodec() {
        val base = AppearanceSettings(
            widgetBgScale = 1.4f,
            widgetBgFocusX = 0.25f,
            widgetBgFocusY = 0.75f
        )

        // Falls back seamlessly to legacy single crop when tier entry absent
        val fallback = base.cropForTier(WidgetLayoutTier.COMPACT_4X1.name)
        assertEquals(1.4f, fallback.scale, 0.001f)
        assertEquals(0.25f, fallback.focusX, 0.001f)
        assertEquals(0.75f, fallback.focusY, 0.001f)

        // Updating one tier MUST NOT touch the other 3 tiers
        val updated = base.withTierCrop(
            WidgetLayoutTier.CARD_4X2.name,
            com.rcmiku.music.appearance.WidgetBgCrop(scale = 2.2f, focusX = 0.8f, focusY = 0.2f)
        )
        val cardCrop = updated.cropForTier(WidgetLayoutTier.CARD_4X2.name)
        assertEquals(2.2f, cardCrop.scale, 0.001f)
        assertEquals(0.8f, cardCrop.focusX, 0.001f)
        assertEquals(0.2f, cardCrop.focusY, 0.001f)
        for (otherTier in listOf(
            WidgetLayoutTier.COMPACT_4X1,
            WidgetLayoutTier.SQUARE_2X2,
            WidgetLayoutTier.LARGE_4X3
        )) {
            assertEquals(fallback, updated.cropForTier(otherTier.name))
        }

        // JSON encode/decode round-trip + clamping + malformed JSON graceful fallback
        val encoded = com.rcmiku.music.appearance.WidgetBgCropsCodec.encode(
            mapOf(
                WidgetLayoutTier.SQUARE_2X2.name to com.rcmiku.music.appearance.WidgetBgCrop(
                    scale = 9.0f,
                    focusX = -2.0f,
                    focusY = 2.0f
                )
            )
        )
        val decoded = com.rcmiku.music.appearance.WidgetBgCropsCodec.decode(encoded)
        val sq = decoded.getValue(WidgetLayoutTier.SQUARE_2X2.name)
        assertEquals(AppearanceSettings.MAX_WIDGET_BG_SCALE, sq.scale, 0.001f)
        assertEquals(0.0f, sq.focusX, 0.001f)
        assertEquals(1.0f, sq.focusY, 0.001f)

        assertTrue(com.rcmiku.music.appearance.WidgetBgCropsCodec.decode("{invalid json").isEmpty())
        assertTrue(com.rcmiku.music.appearance.WidgetBgCropsCodec.decode("").isEmpty())
        assertTrue(com.rcmiku.music.appearance.WidgetBgCropsCodec.decode(null).isEmpty())

        // Resetting map clears all 4 tiers back to centered default
        val cleared = updated.copy(
            widgetBgScale = 1.0f,
            widgetBgFocusX = 0.5f,
            widgetBgFocusY = 0.5f,
            widgetBgCrops = emptyMap()
        )
        for (tier in WidgetLayoutTier.entries) {
            assertEquals(
                com.rcmiku.music.appearance.WidgetBgCrop(1.0f, 0.5f, 0.5f),
                cleared.cropForTier(tier.name)
            )
        }
    }
}
