package com.rcmiku.music.island

/**
 * Pure Kotlin hardware DisplayCutout anchor calculator for the transient Dynamic Island.
 * Works across all Android device form factors with zero hardcoded device models:
 * - Centered punch-hole (Moto / Pixel / Samsung / OnePlus)
 * - Top-left / top-right corner punch-hole
 * - Wide dual-camera pill / notch
 * - Cutout-free / under-display camera / foldable inner screen / tablet
 */
object DynamicIslandCutoutGeometry {

    data class CutoutRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val centerX: Float get() = (left + right) * 0.5f
        val centerY: Float get() = (top + bottom) * 0.5f
    }

    data class CutoutAnchor(
        val hasCutout: Boolean,
        val pivotFractionX: Float,
        val hiddenTranslationYPx: Float,
        val hiddenScaleX: Float,
        val hiddenScaleY: Float
    )

    fun computeAnchor(
        screenWidthPx: Int,
        windowLeftPx: Float,
        windowWidthPx: Float,
        belowCutoutTopPx: Float,
        compactCardWidthPx: Float,
        compactCardHeightPx: Float,
        cutoutRect: CutoutRect?
    ): CutoutAnchor {
        val safeCardW = compactCardWidthPx.coerceAtLeast(1f)
        val safeCardH = compactCardHeightPx.coerceAtLeast(1f)
        val safeTop = belowCutoutTopPx.coerceAtLeast(0f)

        val validCutout = cutoutRect?.takeIf { it.width > 0 && it.height > 0 }
        if (validCutout == null || screenWidthPx <= 0 || windowWidthPx <= 0f) {
            return CutoutAnchor(
                hasCutout = false,
                pivotFractionX = 0.5f,
                hiddenTranslationYPx = -safeTop,
                hiddenScaleX = 0.72f,
                hiddenScaleY = 0.42f
            )
        }

        val cardLeftX = windowLeftPx + (windowWidthPx - safeCardW) * 0.5f
        val pivotX = ((validCutout.centerX - cardLeftX) / safeCardW).coerceIn(0.06f, 0.94f)
        val hiddenScaleX = (validCutout.width.toFloat() / safeCardW).coerceIn(0.10f, 0.28f)
        val hiddenScaleY = (validCutout.height.toFloat() / safeCardH).coerceIn(0.22f, 0.44f)
        val hiddenTranslationY = -(safeTop - validCutout.centerY + safeCardH * 0.12f).coerceAtLeast(0f)

        return CutoutAnchor(
            hasCutout = true,
            pivotFractionX = pivotX,
            hiddenTranslationYPx = hiddenTranslationY,
            hiddenScaleX = hiddenScaleX,
            hiddenScaleY = hiddenScaleY
        )
    }
}
