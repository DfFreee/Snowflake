package com.rcmiku.music.appearance

import kotlin.math.roundToInt

/**
 * Pure Kotlin geometry math for the interactive full-screen wallpaper cropper.
 * Guarantees zero black borders for any aspect ratio (16:9, 21:9, portrait, square).
 */
object WallpaperCropMath {
    const val MAX_USER_ZOOM = 4.0f

    data class IntRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /**
     * Returns the base scale factor that makes the image completely cover the crop box.
     */
    fun baseCoverScale(
        imageWidth: Float,
        imageHeight: Float,
        frameWidth: Float,
        frameHeight: Float
    ): Float {
        if (imageWidth <= 0f || imageHeight <= 0f || frameWidth <= 0f || frameHeight <= 0f) {
            return 1f
        }
        return maxOf(frameWidth / imageWidth, frameHeight / imageHeight)
    }

    fun clampUserZoom(zoom: Float): Float =
        zoom.coerceIn(1f, MAX_USER_ZOOM)

    /**
     * Maximum absolute translation (in viewport px) allowed along each axis so that
     * the scaled image continues to completely cover the crop frame.
     */
    fun maxPanOffset(
        imageWidth: Float,
        imageHeight: Float,
        frameWidth: Float,
        frameHeight: Float,
        userZoom: Float
    ): Pair<Float, Float> {
        val totalScale = baseCoverScale(imageWidth, imageHeight, frameWidth, frameHeight) *
            clampUserZoom(userZoom)
        val drawnW = imageWidth * totalScale
        val drawnH = imageHeight * totalScale
        val maxX = ((drawnW - frameWidth) * 0.5f).coerceAtLeast(0f)
        val maxY = ((drawnH - frameHeight) * 0.5f).coerceAtLeast(0f)
        return maxX to maxY
    }

    fun clampPan(
        offsetX: Float,
        offsetY: Float,
        imageWidth: Float,
        imageHeight: Float,
        frameWidth: Float,
        frameHeight: Float,
        userZoom: Float
    ): Pair<Float, Float> {
        val (maxX, maxY) = maxPanOffset(imageWidth, imageHeight, frameWidth, frameHeight, userZoom)
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }

    /**
     * Computes the exact pixel crop rectangle in the source image coordinate space.
     */
    fun computeSourceCropRect(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
        userZoom: Float,
        offsetX: Float,
        offsetY: Float
    ): IntRect {
        if (imageWidth <= 0 || imageHeight <= 0 || frameWidth <= 0f || frameHeight <= 0f) {
            return IntRect(0, 0, maxOf(1, imageWidth), maxOf(1, imageHeight))
        }
        val zoom = clampUserZoom(userZoom)
        val totalScale = baseCoverScale(
            imageWidth.toFloat(),
            imageHeight.toFloat(),
            frameWidth,
            frameHeight
        ) * zoom
        val (clampedX, clampedY) = clampPan(
            offsetX,
            offsetY,
            imageWidth.toFloat(),
            imageHeight.toFloat(),
            frameWidth,
            frameHeight,
            zoom
        )

        val visibleW = (frameWidth / totalScale).coerceAtMost(imageWidth.toFloat())
        val visibleH = (frameHeight / totalScale).coerceAtMost(imageHeight.toFloat())

        val centerX = imageWidth * 0.5f - (clampedX / totalScale)
        val centerY = imageHeight * 0.5f - (clampedY / totalScale)

        val rawLeft = (centerX - visibleW * 0.5f).roundToInt()
        val rawTop = (centerY - visibleH * 0.5f).roundToInt()

        val cropW = visibleW.roundToInt().coerceIn(1, imageWidth)
        val cropH = visibleH.roundToInt().coerceIn(1, imageHeight)
        val left = rawLeft.coerceIn(0, imageWidth - cropW)
        val top = rawTop.coerceIn(0, imageHeight - cropH)

        return IntRect(
            left = left,
            top = top,
            right = left + cropW,
            bottom = top + cropH
        )
    }
}
