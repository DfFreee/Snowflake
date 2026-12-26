package com.rcmiku.music.widget

import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.appearance.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizingAndStyleTest {

    @Test
    fun mapsWidgetDimensionsToFourResponsiveTiersAndMatchedBackgroundSizes() {
        assertEquals(WidgetLayoutTier.SQUARE_2X2, WidgetStyling.resolveLayoutTier(130f, 130f))
        assertEquals(WidgetLayoutTier.COMPACT_4X1, WidgetStyling.resolveLayoutTier(260f, 64f))
        assertEquals(WidgetLayoutTier.CARD_4X2, WidgetStyling.resolveLayoutTier(260f, 128f))
        assertEquals(WidgetLayoutTier.LARGE_4X3, WidgetStyling.resolveLayoutTier(260f, 190f))

        assertEquals(240 to 240, WidgetStyling.backgroundDimensionsFor(WidgetLayoutTier.SQUARE_2X2))
        assertEquals(480 to 120, WidgetStyling.backgroundDimensionsFor(WidgetLayoutTier.COMPACT_4X1))
        assertEquals(480 to 240, WidgetStyling.backgroundDimensionsFor(WidgetLayoutTier.CARD_4X2))
        assertEquals(480 to 360, WidgetStyling.backgroundDimensionsFor(WidgetLayoutTier.LARGE_4X3))
    }

    @Test
    fun generatesHighContrastDistinctPalettesAcrossThreeStyles() {
        assertEquals(3, WidgetStyle.entries.size)
        assertEquals("跟随应用主题", WidgetStyle.SYSTEM_GLASS.label)
        assertEquals("封面渐变", WidgetStyle.ARTWORK_GRADIENT.label)
        assertEquals("自定义图片", WidgetStyle.CUSTOM_IMAGE.label)

        val sysLight = WidgetStyling.resolvePalette(WidgetStyle.SYSTEM_GLASS, 0.86f, isDarkTheme = false, artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFFD75A8A.toInt())
        val sysDark = WidgetStyling.resolvePalette(WidgetStyle.SYSTEM_GLASS, 0.86f, isDarkTheme = true, artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFFD75A8A.toInt())
        val artworkGrad = WidgetStyling.resolvePalette(WidgetStyle.ARTWORK_GRADIENT, 0.90f, isDarkTheme = false, artworkDominantArgb = 0xFF1A3C6E.toInt(), appAccentArgb = 0xFF1A3C6E.toInt())
        val customDarkBg = WidgetStyling.resolvePalette(
            WidgetStyle.CUSTOM_IMAGE, 0.90f, isDarkTheme = false,
            artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFFD75A8A.toInt(),
            hasCustomWidgetBg = true, widgetBgLuminance = 0.2f
        )
        val customLightBg = WidgetStyling.resolvePalette(
            WidgetStyle.CUSTOM_IMAGE, 0.90f, isDarkTheme = true,
            artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFFD75A8A.toInt(),
            hasCustomWidgetBg = true, widgetBgLuminance = 0.85f
        )
        val customFallback = WidgetStyling.resolvePalette(
            WidgetStyle.CUSTOM_IMAGE, 0.86f, isDarkTheme = false,
            artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFFD75A8A.toInt(),
            hasCustomWidgetBg = false
        )

        assertNotEquals(sysLight.bgStartArgb, sysDark.bgStartArgb)
        assertNotEquals(customDarkBg.titleArgb, customLightBg.titleArgb)
        assertEquals(sysLight.bgStartArgb, customFallback.bgStartArgb)
        assertTrue((artworkGrad.titleArgb and 0x00FFFFFF) > 0xE0E0E0)
    }

    @Test
    fun resolvesAppThemeAccentFollowingExactMainScreenPrecedence() {
        val wallpaperColor = 0xFFE07A1F.toInt()
        val artworkColor = 0xFF0F9D8A.toInt()
        val dynamicColor = 0xFF9C4D8B.toInt()
        val seedColor = 0xFFD75A8A.toInt()

        // 1. Custom wallpaper with followArtworkColor -> wallpaper dominant color
        val fromWallpaper = WidgetStyling.resolveAppThemeAccentArgb(
            appearance = AppearanceSettings(
                backdropMode = BackdropMode.CUSTOM_IMAGE,
                hasCustomWallpaper = true,
                wallpaperDominantArgb = wallpaperColor,
                followArtworkColor = true
            ),
            artworkDominantArgb = artworkColor,
            useDynamicThemeColor = true,
            systemDynamicAccentArgb = dynamicColor,
            selectedThemeSeedArgb = seedColor
        )
        assertEquals(wallpaperColor, fromWallpaper)

        // 2. Album flow with followArtworkColor -> artwork dominant color
        val fromArtwork = WidgetStyling.resolveAppThemeAccentArgb(
            appearance = AppearanceSettings(
                backdropMode = BackdropMode.ALBUM_FLOW,
                followArtworkColor = true
            ),
            artworkDominantArgb = artworkColor,
            useDynamicThemeColor = true,
            systemDynamicAccentArgb = dynamicColor,
            selectedThemeSeedArgb = seedColor
        )
        assertEquals(artworkColor, fromArtwork)

        // 3. SOLID_M3 with system dynamic color enabled -> Material You accent
        val fromDynamic = WidgetStyling.resolveAppThemeAccentArgb(
            appearance = AppearanceSettings(
                backdropMode = BackdropMode.SOLID_M3,
                followArtworkColor = true
            ),
            artworkDominantArgb = artworkColor,
            useDynamicThemeColor = true,
            systemDynamicAccentArgb = dynamicColor,
            selectedThemeSeedArgb = seedColor
        )
        assertEquals(dynamicColor, fromDynamic)

        // 4. Explicit theme seed (no follow, no dynamic) -> AppThemeSeed color
        val fromSeed = WidgetStyling.resolveAppThemeAccentArgb(
            appearance = AppearanceSettings(
                backdropMode = BackdropMode.SOLID_M3,
                followArtworkColor = false
            ),
            artworkDominantArgb = artworkColor,
            useDynamicThemeColor = false,
            systemDynamicAccentArgb = dynamicColor,
            selectedThemeSeedArgb = seedColor
        )
        assertEquals(seedColor, fromSeed)

        // Confirm play button responds to accent seed instead of hardcoded blue
        val rosePalette = WidgetStyling.resolvePalette(WidgetStyle.SYSTEM_GLASS, 0.90f, isDarkTheme = false, artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFFD75A8A.toInt())
        val greenPalette = WidgetStyling.resolvePalette(WidgetStyle.SYSTEM_GLASS, 0.90f, isDarkTheme = false, artworkDominantArgb = 0xFF2D6CA2.toInt(), appAccentArgb = 0xFF4D8B31.toInt())
        assertNotEquals(rosePalette.playCircleArgb, greenPalette.playCircleArgb)
    }

    @Test
    fun maintainsWcagPlayIconContrastAcrossLightAndDarkAccents() {
        val accents = listOf(
            0xFFF5F8FA.toInt(), // Very bright accent
            0xFFFFEB3B.toInt(), // Bright yellow
            0xFF6650A4.toInt(), // Default purple
            0xFFD75A8A.toInt(), // Rose
            0xFF0F9D8A.toInt(), // Teal
            0xFF101824.toInt()  // Very dark accent
        )
        for (accent in accents) {
            for (dark in listOf(false, true)) {
                val p = WidgetStyling.resolvePalette(
                    style = WidgetStyle.SYSTEM_GLASS,
                    opacity = 0.90f,
                    isDarkTheme = dark,
                    artworkDominantArgb = accent,
                    appAccentArgb = accent
                )
                val ratio = WidgetStyling.wcagContrastRatio(p.playIconArgb, p.playCircleArgb)
                assertTrue("Expected contrast >= 4.5 for accent=0x${accent.toUInt().toString(16)} dark=$dark but got $ratio", ratio >= 4.5)
            }
        }
    }

    @Test
    fun material3AndLiquidGlassWidgetPalettesScaleOpacityLinearlyFromZeroToFull() {
        val m3Low = WidgetStyling.resolvePalette(
            style = WidgetStyle.SYSTEM_GLASS,
            opacity = 0.0f,
            isDarkTheme = false,
            artworkDominantArgb = 0xFF6650A4.toInt(),
            appAccentArgb = 0xFF6650A4.toInt(),
            uiStyleMode = UiStyleMode.MATERIAL_3
        )
        val m3Mid = WidgetStyling.resolvePalette(
            style = WidgetStyle.SYSTEM_GLASS,
            opacity = 0.40f,
            isDarkTheme = false,
            artworkDominantArgb = 0xFF6650A4.toInt(),
            appAccentArgb = 0xFF6650A4.toInt(),
            uiStyleMode = UiStyleMode.MATERIAL_3
        )
        val glassMid = WidgetStyling.resolvePalette(
            style = WidgetStyle.SYSTEM_GLASS,
            opacity = 0.40f,
            isDarkTheme = false,
            artworkDominantArgb = 0xFF6650A4.toInt(),
            appAccentArgb = 0xFF6650A4.toInt(),
            uiStyleMode = UiStyleMode.LIQUID_GLASS
        )
        assertEquals(0, (m3Low.bgStartArgb ushr 24) and 0xFF)
        assertEquals((0.40f * 255f).toInt(), (m3Mid.bgStartArgb ushr 24) and 0xFF)
        assertEquals((0.40f * 255f).toInt(), (glassMid.bgStartArgb ushr 24) and 0xFF)
        assertTrue(WidgetStyling.wcagContrastRatio(m3Mid.playIconArgb, m3Mid.playCircleArgb) >= 4.5)
        assertTrue(WidgetStyling.wcagContrastRatio(glassMid.playIconArgb, glassMid.playCircleArgb) >= 4.5)
    }
}
