package com.rcmiku.music.appearance

/**
 * Pure Kotlin math matching Compose ContentScale.Crop + graphicsLayer scale/translation,
 * used by SMOOTH_PREBLURRED window-aligned frosted glass cards.
 */
object GlassBackdropCropMath {

    data class TransformedImageBounds(
        val left: Float,
        val top: Float,
        val scale: Float,
        val width: Float,
        val height: Float
    )

    data class VisibleSourceRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * Computes where the source image (srcWidth x srcHeight) lands inside a root container
     * (dstWidth x dstHeight) when rendered with ContentScale.Crop plus the same graphicsLayer
     * transform used by SnowflakeBackdropLayer:
     *   scaleX = scaleY = wallpaperScale
     *   translationX = offsetX * dstWidth * 0.25f
     *   translationY = offsetY * dstHeight * 0.25f
     */
    fun computeTransformedBounds(
        srcWidth: Float,
        srcHeight: Float,
        dstWidth: Float,
        dstHeight: Float,
        wallpaperScale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): TransformedImageBounds? {
        if (srcWidth <= 0f || srcHeight <= 0f || dstWidth <= 0f || dstHeight <= 0f) {
            return null
        }
        val safeScale = WallpaperReadability.clampWallpaperScale(wallpaperScale)
        val safeOffsetX = WallpaperReadability.clampOffset(offsetX)
        val safeOffsetY = WallpaperReadability.clampOffset(offsetY)

        val baseScale = maxOf(dstWidth / srcWidth, dstHeight / srcHeight)
        val totalScale = baseScale * safeScale
        val finalWidth = srcWidth * totalScale
        val finalHeight = srcHeight * totalScale

        val tx = safeOffsetX * dstWidth * 0.25f
        val ty = safeOffsetY * dstHeight * 0.25f

        val left = (dstWidth - finalWidth) * 0.5f + tx
        val top = (dstHeight - finalHeight) * 0.5f + ty

        return TransformedImageBounds(
            left = left,
            top = top,
            scale = totalScale,
            width = finalWidth,
            height = finalHeight
        )
    }

    /**
     * Computes the exact portion of the source bitmap that projects onto a card positioned at
     * (cardLeft, cardTop, cardWidth, cardHeight) in the root container's coordinate space.
     * Returned coordinates are clamped to [0, srcWidth] x [0, srcHeight].
     */
    fun computeVisibleSourceRect(
        srcWidth: Float,
        srcHeight: Float,
        dstWidth: Float,
        dstHeight: Float,
        cardLeft: Float,
        cardTop: Float,
        cardWidth: Float,
        cardHeight: Float,
        wallpaperScale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): VisibleSourceRect? {
        if (cardWidth <= 0f || cardHeight <= 0f) return null
        val bounds = computeTransformedBounds(
            srcWidth = srcWidth,
            srcHeight = srcHeight,
            dstWidth = dstWidth,
            dstHeight = dstHeight,
            wallpaperScale = wallpaperScale,
            offsetX = offsetX,
            offsetY = offsetY
        ) ?: return null
        if (bounds.scale <= 0f) return null

        val rawLeft = (cardLeft - bounds.left) / bounds.scale
        val rawTop = (cardTop - bounds.top) / bounds.scale
        val rawRight = (cardLeft + cardWidth - bounds.left) / bounds.scale
        val rawBottom = (cardTop + cardHeight - bounds.top) / bounds.scale

        return VisibleSourceRect(
            left = rawLeft.coerceIn(0f, srcWidth),
            top = rawTop.coerceIn(0f, srcHeight),
            right = rawRight.coerceIn(0f, srcWidth),
            bottom = rawBottom.coerceIn(0f, srcHeight)
        )
    }
}
