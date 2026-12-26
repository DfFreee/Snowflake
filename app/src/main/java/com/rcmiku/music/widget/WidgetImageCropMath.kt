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
