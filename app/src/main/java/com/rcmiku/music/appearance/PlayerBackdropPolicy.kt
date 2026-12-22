package com.rcmiku.music.appearance

/**
 * Pure Kotlin policy determining the frosted atmosphere backdrop for the full-screen Player,
 * Lyric, and Queue surfaces (Scheme A: unified frosted surround + solid control pod).
 */
object PlayerBackdropPolicy {

    enum class BackdropSource {
        CUSTOM_WALLPAPER_FROSTED,
        ARTWORK_BLURRED,
        ALBUM_FLOW_FALLBACK,
        SOLID_M3
    }

    enum class CustomWallpaperCacheTier {
        GLASS_BLURRED,
        WALLPAPER_BLURRED,
        CRISP
    }

    data class Spec(
        val source: BackdropSource,
        val extraBlurDp: Float,
        val frostVeilAlpha: Float,
        val useHardwareBlur: Boolean
    )

    fun pickCustomWallpaperCacheTier(
        hasGlassBlurFile: Boolean,
        hasWallpaperBlurFile: Boolean
    ): CustomWallpaperCacheTier = when {
        hasGlassBlurFile -> CustomWallpaperCacheTier.GLASS_BLURRED
        hasWallpaperBlurFile -> CustomWallpaperCacheTier.WALLPAPER_BLURRED
        else -> CustomWallpaperCacheTier.CRISP
    }

    fun resolve(
        settings: AppearanceSettings,
        artworkUri: String?,
        hasGlassBlurFile: Boolean,
        hasWallpaperBlurFile: Boolean,
        isDark: Boolean,
        isLyricSurface: Boolean = false,
        apiLevel: Int = 36
    ): Spec {
        return when (settings.backdropMode) {
            BackdropMode.SOLID_M3 -> Spec(
                source = BackdropSource.SOLID_M3,
                extraBlurDp = 0f,
                frostVeilAlpha = 0f,
                useHardwareBlur = false
            )

            BackdropMode.CUSTOM_IMAGE -> {
                if (settings.hasCustomWallpaper) {
                    val tier = pickCustomWallpaperCacheTier(hasGlassBlurFile, hasWallpaperBlurFile)
                    val extraBlur = when (tier) {
                        CustomWallpaperCacheTier.GLASS_BLURRED -> {
                            if (settings.glassBlurDp < 12f) 16f else 0f
                        }
                        CustomWallpaperCacheTier.WALLPAPER_BLURRED -> {
                            if (settings.wallpaperBlurDp < 12f) 20f else 10f
                        }
                        CustomWallpaperCacheTier.CRISP -> 24f
                    }
                    val veil = when {
                        isLyricSurface && isDark -> 0.64f
                        isLyricSurface -> 0.62f
                        isDark -> 0.46f
                        else -> 0.42f
                    }
                    Spec(
                        source = BackdropSource.CUSTOM_WALLPAPER_FROSTED,
                        extraBlurDp = extraBlur,
                        frostVeilAlpha = veil,
                        useHardwareBlur = apiLevel >= 31 && extraBlur > 0f
                    )
                } else {
                    resolveArtworkOrFlow(artworkUri, isDark, isLyricSurface, apiLevel)
                }
            }

            BackdropMode.ALBUM_FLOW -> {
                resolveArtworkOrFlow(artworkUri, isDark, isLyricSurface, apiLevel)
            }
        }
    }

    private fun resolveArtworkOrFlow(
        artworkUri: String?,
        isDark: Boolean,
        isLyricSurface: Boolean,
        apiLevel: Int
    ): Spec {
        return if (!artworkUri.isNullOrBlank() && apiLevel >= 31) {
            val veil = when {
                isLyricSurface && isDark -> 0.68f
                isLyricSurface -> 0.66f
                isDark -> 0.52f
                else -> 0.50f
            }
            Spec(
                source = BackdropSource.ARTWORK_BLURRED,
                extraBlurDp = 32f,
                frostVeilAlpha = veil,
                useHardwareBlur = true
            )
        } else {
            Spec(
                source = BackdropSource.ALBUM_FLOW_FALLBACK,
                extraBlurDp = 0f,
                frostVeilAlpha = if (isLyricSurface) 0.18f else 0f,
                useHardwareBlur = false
            )
        }
    }
}
