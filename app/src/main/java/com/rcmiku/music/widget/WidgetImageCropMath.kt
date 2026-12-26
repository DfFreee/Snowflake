package com.rcmiku.music.widget

import com.rcmiku.music.appearance.AppearanceSettings
import kotlin.math.roundToInt

data class WidgetCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height
    val aspectRatio: Float get() = if (height > 0) width.toFloat() / height.toFloat() else 1f
}

/**
 * Pure JVM aspect-locked center/focus crop math for home-screen widgets.
 * Guarantees zero stretching distortion across all resize ratios and never
 * leaves black/white out-of-bounds margins.
 */
object WidgetImageCropMath {

    fun clampZoom(zoom: Float): Float =
        zoom.coerceIn(
            AppearanceSettings.MIN_WIDGET_BG_SCALE,
            AppearanceSettings.MAX_WIDGET_BG_SCALE
        )

    fun clampFocus(value: Float): Float = value.coerceIn(0f, 1f)

    fun clampBlurDp(value: Float): Float =
        value.coerceIn(
            AppearanceSettings.MIN_WIDGET_BG_BLUR_DP,
            AppearanceSettings.MAX_WIDGET_BG_BLUR_DP
        )

    fun computeBlurPercent(blurDp: Float): Int =
        ((clampBlurDp(blurDp) / AppearanceSettings.MAX_WIDGET_BG_BLUR_DP) * 100f)
            .roundToInt()
            .coerceIn(0, 100)

    /**
     * Converts widget custom-image blur dp (0..24) into a visually balanced box-blur radius
     * on the lightweight downsampled working canvas (long edge ~160px).
     */
    fun blurRadiusForDownsampled(blurDp: Float): Int {
        val clamped = clampBlurDp(blurDp)
        if (clamped <= 0.5f) return 0
        return (clamped * 0.58f).roundToInt().coerceIn(1, 14)
    }

    /**
     * Resolves whether a home-screen wallpaper is light enough to warrant dark ink text.
     * - API 31+ provides colorHints containing HINT_SUPPORTS_DARK_TEXT (bit 1).
     * - Older APIs estimate from primaryColor Rec.709 relative luminance (> 0.56f).
     * - Falls back cleanly to !isDarkThemeFallback when wallpaper colors are unavailable.
     */
    fun resolveWallpaperSupportsDarkText(
        colorHints: Int?,
        primaryArgb: Int?,
        isDarkThemeFallback: Boolean
    ): Boolean = when {
        colorHints != null -> (colorHints and 0x1) != 0
        primaryArgb != null -> {
            val r = ((primaryArgb ushr 16) and 0xFF) / 255f
            val g = ((primaryArgb ushr 8) and 0xFF) / 255f
            val b = (primaryArgb and 0xFF) / 255f
            (0.2126f * r + 0.7152f * g + 0.0722f * b) > 0.56f
        }
        else -> !isDarkThemeFallback
    }

    /**
     * Mildly boosts chroma around Rec.709 luminance so strongly blurred album-cover
     * mist remains vibrant instead of turning muddy gray.
     */
    fun boostSaturationArgb(pixels: IntArray, saturationBoost: Float = 1.28f): IntArray {
        if (pixels.isEmpty() || saturationBoost == 1.0f) return pixels.copyOf()
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val nr = (lum + (r - lum) * saturationBoost).roundToInt().coerceIn(0, 255)
            val ng = (lum + (g - lum) * saturationBoost).roundToInt().coerceIn(0, 255)
            val nb = (lum + (b - lum) * saturationBoost).roundToInt().coerceIn(0, 255)
            out[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        return out
    }

    /**
     * Computes an integer pixel source crop rect inside [0..srcW] x [0..srcH]
     * matching targetW / targetH aspect ratio, centered as closely as possible on
     * normalized (focusX, focusY) and scaled by zoom (1.0x..3.0x).
     */
    fun computeCropRect(
        srcW: Int,
        srcH: Int,
        targetW: Int,
        targetH: Int,
        zoom: Float = 1.0f,
        focusX: Float = 0.5f,
        focusY: Float = 0.5f
    ): WidgetCropRect {
        val safeSrcW = srcW.coerceAtLeast(1)
        val safeSrcH = srcH.coerceAtLeast(1)
        val safeTargetW = targetW.coerceAtLeast(1)
        val safeTargetH = targetH.coerceAtLeast(1)

        val safeZoom = clampZoom(zoom)
        val fx = clampFocus(focusX)
        val fy = clampFocus(focusY)

        val srcAspect = safeSrcW.toDouble() / safeSrcH.toDouble()
        val targetAspect = safeTargetW.toDouble() / safeTargetH.toDouble()

        val baseCropW: Double
        val baseCropH: Double
        if (srcAspect > targetAspect) {
            // Source is wider than target: fit height, trim width
            baseCropH = safeSrcH.toDouble()
            baseCropW = baseCropH * targetAspect
        } else {
            // Source is taller than target: fit width, trim height
            baseCropW = safeSrcW.toDouble()
            baseCropH = baseCropW / targetAspect
        }

        val desiredW = (baseCropW / safeZoom).coerceIn(1.0, safeSrcW.toDouble())
        val desiredH = (baseCropH / safeZoom).coerceIn(1.0, safeSrcH.toDouble())

        var cropW = desiredW.roundToInt().coerceIn(1, safeSrcW)
        var cropH = desiredH.roundToInt().coerceIn(1, safeSrcH)

        // Keep integer ratio accurate if rounding drifted slightly
        val idealHFromW = (cropW.toDouble() / targetAspect).roundToInt()
        if (idealHFromW in 1..safeSrcH) {
            cropH = idealHFromW
        } else {
            val idealWFromH = (cropH.toDouble() * targetAspect).roundToInt()
            if (idealWFromH in 1..safeSrcW) {
                cropW = idealWFromH
            }
        }

        val centerX = fx * safeSrcW
        val centerY = fy * safeSrcH
        val left = (centerX - cropW / 2.0)
            .roundToInt()
            .coerceIn(0, (safeSrcW - cropW).coerceAtLeast(0))
        val top = (centerY - cropH / 2.0)
            .roundToInt()
            .coerceIn(0, (safeSrcH - cropH).coerceAtLeast(0))

        return WidgetCropRect(
            left = left,
            top = top,
            width = cropW,
            height = cropH
        )
    }

    /**
     * Converts a drag delta in preview pixels into updated normalized focus coordinates
     * (dragging right shifts the window left so content follows the user's finger).
     */
    fun applyDragToFocus(
        focusX: Float,
        focusY: Float,
        dragDeltaX: Float,
        dragDeltaY: Float,
        previewWidthPx: Float,
        previewHeightPx: Float,
        srcW: Int,
        srcH: Int,
        zoom: Float
    ): Pair<Float, Float> {
        if (previewWidthPx <= 0f || previewHeightPx <= 0f || srcW <= 0 || srcH <= 0) {
            return clampFocus(focusX) to clampFocus(focusY)
        }
        val crop = computeCropRect(
            srcW = srcW,
            srcH = srcH,
            targetW = previewWidthPx.roundToInt().coerceAtLeast(1),
            targetH = previewHeightPx.roundToInt().coerceAtLeast(1),
            zoom = zoom,
            focusX = focusX,
            focusY = focusY
        )
        val fractionX = crop.width.toFloat() / srcW.toFloat()
        val fractionY = crop.height.toFloat() / srcH.toFloat()
        val nextX = clampFocus(focusX - (dragDeltaX / previewWidthPx) * fractionX)
        val nextY = clampFocus(focusY - (dragDeltaY / previewHeightPx) * fractionY)
        return nextX to nextY
    }

    /**
     * Computes a compact RemoteViews bitmap size matching the requested aspect ratio
     * so Binder IPC payloads stay tiny (well under 1 MB even with 4 tiers in a SizeF map).
     */
    fun computeBoundedOutputSize(widthDp: Float, heightDp: Float, maxWidth: Int = 480, maxHeight: Int = 360): Pair<Int, Int> {
        val w = widthDp.coerceAtLeast(1f)
        val h = heightDp.coerceAtLeast(1f)
        val scale = minOf(maxWidth / w, maxHeight / h)
        return (w * scale).roundToInt().coerceIn(120, maxWidth) to
            (h * scale).roundToInt().coerceIn(90, maxHeight)
    }

    /**
     * Computes an aspect-preserving downscale target capping longest edge at [maxEdgePx].
     */
    fun computeDownscaledDimensions(srcW: Int, srcH: Int, maxEdgePx: Int = 1280): Pair<Int, Int> {
        val safeW = srcW.coerceAtLeast(1)
        val safeH = srcH.coerceAtLeast(1)
        val longest = maxOf(safeW, safeH)
        if (longest <= maxEdgePx) return safeW to safeH
        val ratio = maxEdgePx.toDouble() / longest.toDouble()
        return (safeW * ratio).roundToInt().coerceAtLeast(1) to
            (safeH * ratio).roundToInt().coerceAtLeast(1)
    }
}
