package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceSettingsBlurSplitTest {

    @Test
    fun freshInstallUsesCrispWallpaperAndFrostedGlassDefaults() {
        val resolved = BlurSettingsMigration.resolve(
            savedWallpaperBlur = null,
            savedGlassBlur = null,
            legacyBlurRadius = null
        )
        assertEquals(0f, resolved.wallpaperBlurDp, 0.001f)
        assertEquals(18f, resolved.glassBlurDp, 0.001f)

        val defaults = AppearanceSettings()
        assertEquals(0f, defaults.wallpaperBlurDp, 0.001f)
        assertEquals(18f, defaults.glassBlurDp, 0.001f)
        assertEquals(28f, AppearanceSettings.MAX_REALTIME_HAZE_BLUR_DP, 0.001f)
    }

    @Test
    fun legacyBlurRadiusMigratesToGlassBlurWhileKeepingWallpaperCrisp() {
        val resolved = BlurSettingsMigration.resolve(
            savedWallpaperBlur = null,
            savedGlassBlur = null,
            legacyBlurRadius = 14f
        )
        assertEquals(0f, resolved.wallpaperBlurDp, 0.001f)
        assertEquals(14f, resolved.glassBlurDp, 0.001f)
    }

    @Test
    fun explicitNewKeysOverrideLegacyBlurRadius() {
        val resolved = BlurSettingsMigration.resolve(
            savedWallpaperBlur = 8f,
            savedGlassBlur = 22f,
            legacyBlurRadius = 14f
        )
        assertEquals(8f, resolved.wallpaperBlurDp, 0.001f)
        assertEquals(22f, resolved.glassBlurDp, 0.001f)
    }

    @Test
    fun valuesAreClampedAndEffectiveGlassCacheUsesMax() {
        val clamped = BlurSettingsMigration.resolve(
            savedWallpaperBlur = -5f,
            savedGlassBlur = 99f,
            legacyBlurRadius = null
        )
        assertEquals(0f, clamped.wallpaperBlurDp, 0.001f)
        assertEquals(32f, clamped.glassBlurDp, 0.001f)

        assertEquals(24f, BlurSettingsMigration.effectiveGlassCacheBlurDp(24f, 10f), 0.001f)
        assertEquals(18f, BlurSettingsMigration.effectiveGlassCacheBlurDp(0f, 18f), 0.001f)
        assertEquals(32f, BlurSettingsMigration.effectiveGlassCacheBlurDp(40f, 12f), 0.001f)
    }
}
