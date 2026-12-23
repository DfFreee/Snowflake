package com.rcmiku.music.widget

import com.rcmiku.music.appearance.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizingAndStyleTest {

    @Test
    fun mapsWidgetDimensionsToFourResponsiveTiers() {
        assertEquals(WidgetLayoutTier.SQUARE_2X2, WidgetStyling.resolveLayoutTier(130f, 130f))
        assertEquals(WidgetLayoutTier.COMPACT_4X1, WidgetStyling.resolveLayoutTier(260f, 64f))
        assertEquals(WidgetLayoutTier.CARD_4X2, WidgetStyling.resolveLayoutTier(260f, 128f))
        assertEquals(WidgetLayoutTier.LARGE_4X3, WidgetStyling.resolveLayoutTier(260f, 190f))
    }

    @Test
    fun generatesHighContrastDistinctPalettesForAllFourStyles() {
        val sysLight = WidgetStyling.resolvePalette(WidgetStyle.SYSTEM_GLASS, 0.86f, isDarkTheme = false, artworkDominantArgb = 0xFF2D6CA2.toInt())
        val sysDark = WidgetStyling.resolvePalette(WidgetStyle.SYSTEM_GLASS, 0.86f, isDarkTheme = true, artworkDominantArgb = 0xFF2D6CA2.toInt())
        val transLight = WidgetStyling.resolvePalette(WidgetStyle.TRANSPARENT_LIGHT, 0.40f, isDarkTheme = false, artworkDominantArgb = 0xFF2D6CA2.toInt())
        val transDark = WidgetStyling.resolvePalette(WidgetStyle.TRANSPARENT_DARK, 0.40f, isDarkTheme = true, artworkDominantArgb = 0xFF2D6CA2.toInt())
        val artworkGrad = WidgetStyling.resolvePalette(WidgetStyle.ARTWORK_GRADIENT, 0.90f, isDarkTheme = false, artworkDominantArgb = 0xFF1A3C6E.toInt())

        assertNotEquals(sysLight.bgStartArgb, sysDark.bgStartArgb)
        assertNotEquals(transLight.titleArgb, transDark.titleArgb)
        // Dark dominant artwork automatically chooses bright title text
        assertTrue((artworkGrad.titleArgb and 0x00FFFFFF) > 0xE0E0E0)
    }
}
