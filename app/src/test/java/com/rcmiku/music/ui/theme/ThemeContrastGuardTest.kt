package com.rcmiku.music.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastGuardTest {

    private val lightGlassBase = Color(0xFFEEF5FC)
    private val darkGlassBase = Color(0xFF121A2B)

    private val extremeSeeds = listOf(
        "PureWhite" to Color(0xFFFFFFFF),
        "PaleIceBlue" to Color(0xFFE0F4FF),
        "SoftSkyBlue" to Color(0xFFAEDDF8),
        "PaleCream" to Color(0xFFFFF6CC),
        "NearBlack" to Color(0xFF05080F),
        "DeepPlum" to Color(0xFF181028),
        "PureBlack" to Color(0xFF000000)
    )

    @Test
    fun lightSchemeEnforcesWcagContrastForAllExtremeSeeds() {
        for ((name, seed) in extremeSeeds) {
            val scheme = createLightScheme(seed)
            val primaryRatio = wcagContrastRatio(scheme.primary, lightGlassBase)
            val secondaryRatio = wcagContrastRatio(scheme.secondary, lightGlassBase)
            val tertiaryRatio = wcagContrastRatio(scheme.tertiary, lightGlassBase)
            val onSurfaceRatio = wcagContrastRatio(scheme.onSurface, lightGlassBase)
            val onSurfaceVariantRatio = wcagContrastRatio(scheme.onSurfaceVariant, lightGlassBase)

            assertTrue("Light primary contrast too low for $name: $primaryRatio", primaryRatio >= 4.5)
            assertTrue("Light secondary contrast too low for $name: $secondaryRatio", secondaryRatio >= 4.5)
            assertTrue("Light tertiary contrast too low for $name: $tertiaryRatio", tertiaryRatio >= 4.5)
            assertTrue("Light onSurface contrast too low for $name: $onSurfaceRatio", onSurfaceRatio >= 4.5)
            assertTrue("Light onSurfaceVariant contrast too low for $name: $onSurfaceVariantRatio", onSurfaceVariantRatio >= 4.5)
        }
    }

    @Test
    fun darkSchemeEnforcesWcagContrastForAllExtremeSeeds() {
        for ((name, seed) in extremeSeeds) {
            val scheme = createDarkScheme(seed)
            val primaryRatio = wcagContrastRatio(scheme.primary, darkGlassBase)
            val secondaryRatio = wcagContrastRatio(scheme.secondary, darkGlassBase)
            val tertiaryRatio = wcagContrastRatio(scheme.tertiary, darkGlassBase)
            val onSurfaceRatio = wcagContrastRatio(scheme.onSurface, darkGlassBase)
            val onSurfaceVariantRatio = wcagContrastRatio(scheme.onSurfaceVariant, darkGlassBase)

            assertTrue("Dark primary contrast too low for $name: $primaryRatio", primaryRatio >= 4.5)
            assertTrue("Dark secondary contrast too low for $name: $secondaryRatio", secondaryRatio >= 4.5)
            assertTrue("Dark tertiary contrast too low for $name: $tertiaryRatio", tertiaryRatio >= 4.5)
            assertTrue("Dark onSurface contrast too low for $name: $onSurfaceRatio", onSurfaceRatio >= 4.5)
            assertTrue("Dark onSurfaceVariant contrast too low for $name: $onSurfaceVariantRatio", onSurfaceVariantRatio >= 4.5)
        }
    }

    @Test
    fun ensureContrastPreservesAlreadyAccessibleColor() {
        val goodDarkBlue = Color(0xFF0E4A7D)
        val adjusted = ensureContrast(goodDarkBlue, lightGlassBase, minRatio = 4.8)
        assertTrue(wcagContrastRatio(adjusted, lightGlassBase) >= 4.8)
        assertTrue(adjusted == goodDarkBlue)
    }
}
