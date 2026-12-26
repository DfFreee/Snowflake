package com.rcmiku.music.local

/**
 * Pure JVM aspect-ratio & adaptive preview container math for the
 * VideoAudioExtractorScreen preview surface (zero distortion, zero letterbox frame).
 */
object VideoPreviewAspectMath {
    const val DEFAULT_ASPECT_RATIO = 16f / 9f
    const val MIN_ASPECT_RATIO = 0.45f
    const val MAX_ASPECT_RATIO = 2.5f
    const val MAX_PREVIEW_HEIGHT_DP = 360f

    data class PreviewContainerSizeDp(
        val widthDp: Float,
        val heightDp: Float
    )

    /**
     * Computes true display aspect ratio (width / height) accounting for:
     * - rotationDegrees (swaps width & height when odd multiple of 90 degrees),
     * - pixelWidthHeightRatio (SAR > 0),
     * - safe fallback to 16:9 on invalid/zero metadata,
     * - clamping to [MIN_ASPECT_RATIO, MAX_ASPECT_RATIO].
     */
    fun computeDisplayAspectRatio(
        rawWidth: Int,
        rawHeight: Int,
        pixelWidthHeightRatio: Float = 1f,
        rotationDegrees: Int = 0
    ): Float {
        if (rawWidth <= 0 || rawHeight <= 0) return DEFAULT_ASPECT_RATIO
        val normalizedRot = ((rotationDegrees % 360) + 360) % 360
        val effectiveW: Float
        val effectiveH: Float
        if (normalizedRot % 180 != 0) {
            effectiveW = rawHeight.toFloat()
            effectiveH = rawWidth.toFloat()
        } else {
            effectiveW = rawWidth.toFloat()
            effectiveH = rawHeight.toFloat()
        }
        val sar = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0f) {
            pixelWidthHeightRatio
        } else {
            1f
        }
        val ratio = (effectiveW * sar) / effectiveH
        if (!ratio.isFinite() || ratio <= 0f) return DEFAULT_ASPECT_RATIO
        return ratio.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
    }

    /**
     * Fits a video of [aspectRatio] inside ([maxWidthDp] x [maxHeightDp]) tightly
     * so the container matches the true picture ratio with zero black letterbox margin:
     * - Landscape / square (maxWidth / aspectRatio <= maxHeight): full width, tight height.
     * - Tall portrait (maxWidth / aspectRatio > maxHeight): capped height, centered narrow width.
     */
    fun computeAdaptivePreviewSize(
        maxWidthDp: Float,
        maxHeightDp: Float,
        aspectRatio: Float
    ): PreviewContainerSizeDp {
        val safeMaxW = maxWidthDp.coerceAtLeast(1f)
        val safeMaxH = maxHeightDp.coerceAtLeast(1f)
        val safeRatio = if (aspectRatio.isFinite() && aspectRatio > 0f) {
            aspectRatio.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
        } else {
            DEFAULT_ASPECT_RATIO
        }
        val fittedHeight = safeMaxW / safeRatio
        return if (fittedHeight <= safeMaxH) {
            PreviewContainerSizeDp(
                widthDp = safeMaxW,
                heightDp = fittedHeight
            )
        } else {
            PreviewContainerSizeDp(
                widthDp = (safeMaxH * safeRatio).coerceAtMost(safeMaxW),
                heightDp = safeMaxH
            )
        }
    }
}
