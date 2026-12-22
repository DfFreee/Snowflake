package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBackdropPolicyTest {

    @Test
    fun solidM3UsesCleanSolidBackgroundWithNoBlurOrVeil() {
        val spec = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(backdropMode = BackdropMode.SOLID_M3),
            artworkUri = "https://example.com/cover.jpg",
            hasGlassBlurFile = true,
            hasWallpaperBlurFile = true,
            isDark = false,
            isLyricSurface = false,
            apiLevel = 36
        )
        assertEquals(PlayerBackdropPolicy.BackdropSource.SOLID_M3, spec.source)
        assertEquals(0f, spec.extraBlurDp, 0.001f)
        assertEquals(0f, spec.frostVeilAlpha, 0.001f)
        assertFalse(spec.useHardwareBlur)
    }

    @Test
    fun customWallpaperPrefersGlassBlurAndAddsSoftBlurWhenGlassBlurIsLow() {
        assertEquals(
            PlayerBackdropPolicy.CustomWallpaperCacheTier.GLASS_BLURRED,
            PlayerBackdropPolicy.pickCustomWallpaperCacheTier(hasGlassBlurFile = true, hasWallpaperBlurFile = true)
        )
        assertEquals(
            PlayerBackdropPolicy.CustomWallpaperCacheTier.WALLPAPER_BLURRED,
            PlayerBackdropPolicy.pickCustomWallpaperCacheTier(hasGlassBlurFile = false, hasWallpaperBlurFile = true)
        )
        assertEquals(
            PlayerBackdropPolicy.CustomWallpaperCacheTier.CRISP,
            PlayerBackdropPolicy.pickCustomWallpaperCacheTier(hasGlassBlurFile = false, hasWallpaperBlurFile = false)
        )

        // When user's glassBlurDp >= 12f and glass blur cache exists, no extra hardware blur needed
        val alreadySoft = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(
                backdropMode = BackdropMode.CUSTOM_IMAGE,
                hasCustomWallpaper = true,
                glassBlurDp = 18f
            ),
            artworkUri = null,
            hasGlassBlurFile = true,
            hasWallpaperBlurFile = false,
            isDark = false,
            isLyricSurface = false,
            apiLevel = 36
        )
        assertEquals(PlayerBackdropPolicy.BackdropSource.CUSTOM_WALLPAPER_FROSTED, alreadySoft.source)
        assertEquals(0f, alreadySoft.extraBlurDp, 0.001f)
        assertFalse(alreadySoft.useHardwareBlur)

        // When glassBlurDp < 12f, apply 16dp extra hardware blur on API 31+
        val lowBlur = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(
                backdropMode = BackdropMode.CUSTOM_IMAGE,
                hasCustomWallpaper = true,
                glassBlurDp = 6f
            ),
            artworkUri = null,
            hasGlassBlurFile = true,
            hasWallpaperBlurFile = false,
            isDark = true,
            isLyricSurface = false,
            apiLevel = 36
        )
        assertEquals(16f, lowBlur.extraBlurDp, 0.001f)
        assertTrue(lowBlur.useHardwareBlur)
        assertTrue(lowBlur.frostVeilAlpha > alreadySoft.frostVeilAlpha)

        // Fallback to crisp file triggers 24dp blur on API 31+, disabled on API 30
        val crispApi30 = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(
                backdropMode = BackdropMode.CUSTOM_IMAGE,
                hasCustomWallpaper = true,
                glassBlurDp = 0f
            ),
            artworkUri = null,
            hasGlassBlurFile = false,
            hasWallpaperBlurFile = false,
            isDark = false,
            isLyricSurface = true,
            apiLevel = 30
        )
        assertEquals(24f, crispApi30.extraBlurDp, 0.001f)
        assertFalse(crispApi30.useHardwareBlur)
        assertTrue("Lyric veil must be stronger for readability", crispApi30.frostVeilAlpha >= 0.6f)
    }

    @Test
    fun albumFlowBlursArtworkOnApi31PlusAndFallsBackGracefully() {
        val playerBlurred = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(backdropMode = BackdropMode.ALBUM_FLOW),
            artworkUri = "https://example.com/art.jpg",
            hasGlassBlurFile = false,
            hasWallpaperBlurFile = false,
            isDark = false,
            isLyricSurface = false,
            apiLevel = 36
        )
        val lyricBlurred = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(backdropMode = BackdropMode.ALBUM_FLOW),
            artworkUri = "https://example.com/art.jpg",
            hasGlassBlurFile = false,
            hasWallpaperBlurFile = false,
            isDark = false,
            isLyricSurface = true,
            apiLevel = 36
        )
        assertEquals(PlayerBackdropPolicy.BackdropSource.ARTWORK_BLURRED, playerBlurred.source)
        assertEquals(32f, playerBlurred.extraBlurDp, 0.001f)
        assertTrue(playerBlurred.useHardwareBlur)
        assertTrue(lyricBlurred.frostVeilAlpha > playerBlurred.frostVeilAlpha)

        // No artwork URI -> ALBUM_FLOW_FALLBACK
        val noArt = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(backdropMode = BackdropMode.ALBUM_FLOW),
            artworkUri = "",
            hasGlassBlurFile = false,
            hasWallpaperBlurFile = false,
            isDark = true,
            isLyricSurface = false,
            apiLevel = 36
        )
        assertEquals(PlayerBackdropPolicy.BackdropSource.ALBUM_FLOW_FALLBACK, noArt.source)
        assertFalse(noArt.useHardwareBlur)

        // API 30 -> ALBUM_FLOW_FALLBACK even with artworkUri
        val oldApi = PlayerBackdropPolicy.resolve(
            settings = AppearanceSettings(backdropMode = BackdropMode.ALBUM_FLOW),
            artworkUri = "https://example.com/art.jpg",
            hasGlassBlurFile = false,
            hasWallpaperBlurFile = false,
            isDark = true,
            isLyricSurface = true,
            apiLevel = 30
        )
        assertEquals(PlayerBackdropPolicy.BackdropSource.ALBUM_FLOW_FALLBACK, oldApi.source)
        assertTrue(oldApi.frostVeilAlpha > 0f)
    }
}
