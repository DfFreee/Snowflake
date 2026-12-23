package com.rcmiku.music.appearance

import com.rcmiku.music.ui.theme.createDarkScheme
import com.rcmiku.music.ui.theme.createLightScheme
import com.rcmiku.music.ui.theme.wcagContrastRatio
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePolarityTest {

    @Test
    fun darkWallpaperWithLowScrimFlipsLightSystemToDarkScheme() {
        val settings = AppearanceSettings(
            backdropMode = BackdropMode.CUSTOM_IMAGE,
            hasCustomWallpaper = true,
            wallpaperLuminance = 0.14f
        )
        assertTrue(
            AdaptiveWallpaperContrast.shouldUseDarkColorScheme(
                isSystemDark = false,
                settings = settings,
                scrimAlpha = 0.10f
            )
        )
    }

    @Test
    fun darkWallpaperWithHighLightScrimStaysLightInLightSystem() {
        val settings = AppearanceSettings(
            backdropMode = BackdropMode.CUSTOM_IMAGE,
            hasCustomWallpaper = true,
            wallpaperLuminance = 0.14f
        )
        // High light scrim (0.70) raises effective global luminance well above 0.62 -> stays light!
        assertFalse(
            AdaptiveWallpaperContrast.shouldUseDarkColorScheme(
                isSystemDark = false,
                settings = settings,
                scrimAlpha = 0.70f
            )
        )
    }

    @Test
    fun brightWallpaperWithLowScrimFlipsDarkSystemToLightScheme() {
        val settings = AppearanceSettings(
            backdropMode = BackdropMode.CUSTOM_IMAGE,
            hasCustomWallpaper = true,
            wallpaperLuminance = 0.90f
        )
        assertFalse(
            AdaptiveWallpaperContrast.shouldUseDarkColorScheme(
                isSystemDark = true,
                settings = settings,
                scrimAlpha = 0.10f
            )
        )
    }

    @Test
    fun nonCustomWallpapersAlwaysFollowSystemTheme() {
        val albumFlow = AppearanceSettings(
            backdropMode = BackdropMode.ALBUM_FLOW,
            hasCustomWallpaper = true,
            wallpaperLuminance = 0.05f
        )
        val solid = AppearanceSettings(
            backdropMode = BackdropMode.SOLID_M3,
            hasCustomWallpaper = false,
            wallpaperLuminance = 0.95f
        )
        assertFalse(AdaptiveWallpaperContrast.shouldUseDarkColorScheme(false, albumFlow, 0.0f))
        assertTrue(AdaptiveWallpaperContrast.shouldUseDarkColorScheme(true, albumFlow, 0.0f))
        assertFalse(AdaptiveWallpaperContrast.shouldUseDarkColorScheme(false, solid, 0.0f))
        assertTrue(AdaptiveWallpaperContrast.shouldUseDarkColorScheme(true, solid, 0.0f))
    }

    @Test
    fun flippedDarkAndLightSchemesKeepHighContrastOnSurfaceContent() {
        val seed = Color(0xFF6650A4)
        val darkScheme = createDarkScheme(seed)
        val lightScheme = createLightScheme(seed)
        assertTrue(wcagContrastRatio(darkScheme.onSurface, darkScheme.surface) >= 4.8)
        assertTrue(wcagContrastRatio(lightScheme.onSurface, lightScheme.surface) >= 4.8)
    }
}
