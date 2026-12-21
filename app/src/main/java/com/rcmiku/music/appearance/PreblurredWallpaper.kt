package com.rcmiku.music.appearance

import kotlin.math.roundToInt

/**
 * Pure Kotlin fast downsampled Box/Stack-style blur for pre-baked 120Hz wallpapers.
 * Zero RenderEffect / AGSL / API-level restrictions: works identically on API 26..36.
 */
object PreblurredWallpaper {

    data class Dimensions(val width: Int, val height: Int)

    fun computeDownsampledSize(
        srcWidth: Int,
        srcHeight: Int,
        maxEdge: Int = 420
    ): Dimensions {
        if (srcWidth <= 0 || srcHeight <= 0) return Dimensions(1, 1)
        val longest = maxOf(srcWidth, srcHeight)
        if (longest <= maxEdge) return Dimensions(srcWidth, srcHeight)
        val scale = maxEdge.toFloat() / longest.toFloat()
        return Dimensions(
            width = (srcWidth * scale).roundToInt().coerceAtLeast(1),
            height = (srcHeight * scale).roundToInt().coerceAtLeast(1)
        )
    }

    /**
     * Converts UI blur radius (0..32dp) into a visually balanced radius on the downsampled bitmap.
     */
    fun radiusForDownsampled(blurRadiusDp: Float): Int {
        if (blurRadiusDp <= 0.5f) return 0
        return (blurRadiusDp * 0.65f).roundToInt().coerceIn(1, 24)
    }

    /**
     * Fast 3-pass separable box blur approximating a Gaussian kernel on ARGB pixels.
     * Mutates a copy and returns a new IntArray (safe for JVM unit tests).
     */
    fun boxBlurArgb(
        pixels: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        passes: Int = 3
    ): IntArray {
        if (pixels.isEmpty() || width <= 0 || height <= 0 || radius <= 0 || passes <= 0) {
            return pixels.copyOf()
        }
        val safeRadius = radius.coerceAtMost(maxOf(width, height).coerceAtLeast(1))
        var src = pixels.copyOf()
        var tmp = IntArray(pixels.size)

        repeat(passes) {
            blurHorizontal(src, tmp, width, height, safeRadius)
            blurVertical(tmp, src, width, height, safeRadius)
        }
        return src
    }

    private fun blurHorizontal(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int
    ) {
        val windowSize = radius * 2 + 1
        for (y in 0 until height) {
            val rowOffset = y * width
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0

            for (i in -radius..radius) {
                val x = i.coerceIn(0, width - 1)
                val p = src[rowOffset + x]
                sumA += (p ushr 24) and 0xFF
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }

            for (x in 0 until width) {
                dst[rowOffset + x] =
                    ((sumA / windowSize) shl 24) or
                        ((sumR / windowSize) shl 16) or
                        ((sumG / windowSize) shl 8) or
                        (sumB / windowSize)

                val outX = (x - radius).coerceIn(0, width - 1)
                val inX = (x + radius + 1).coerceIn(0, width - 1)
                val pOut = src[rowOffset + outX]
                val pIn = src[rowOffset + inX]
                sumA += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
                sumR += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                sumG += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                sumB += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }

    private fun blurVertical(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int
    ) {
        val windowSize = radius * 2 + 1
        for (x in 0 until width) {
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0

            for (i in -radius..radius) {
                val y = i.coerceIn(0, height - 1)
                val p = src[y * width + x]
                sumA += (p ushr 24) and 0xFF
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }

            for (y in 0 until height) {
                dst[y * width + x] =
                    ((sumA / windowSize) shl 24) or
                        ((sumR / windowSize) shl 16) or
                        ((sumG / windowSize) shl 8) or
                        (sumB / windowSize)

                val outY = (y - radius).coerceIn(0, height - 1)
                val inY = (y + radius + 1).coerceIn(0, height - 1)
                val pOut = src[outY * width + x]
                val pIn = src[inY * width + x]
                sumA += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
                sumR += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                sumG += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                sumB += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
}
