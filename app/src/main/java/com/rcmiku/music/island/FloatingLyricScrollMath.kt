package com.rcmiku.music.island

import kotlin.math.abs

/**
 * Pure horizontal vocal-tracking scroll math for the floating karaoke lyric overlay.
 */
object FloatingLyricScrollMath {

    fun computeTargetScrollX(
        textWidthPx: Float,
        viewportWidthPx: Float,
        progressFraction: Float,
        anchorRatio: Float = 0.45f
    ): Float {
        if (viewportWidthPx <= 0f || textWidthPx <= viewportWidthPx) return 0f
        val p = progressFraction.coerceIn(0f, 1f)
        val cursorX = textWidthPx * p
        val maxScroll = (textWidthPx - viewportWidthPx).coerceAtLeast(0f)
        return (cursorX - viewportWidthPx * anchorRatio).coerceIn(0f, maxScroll)
    }

    /**
     * Smooth low-pass step returning the next scroll offset and snapping when delta < 0.5px
     * so frame callbacks stop automatically once settled (zero idle CPU/battery burn).
     */
    fun stepSmoothScrollX(
        currentScrollX: Float,
        targetScrollX: Float,
        smoothing: Float = 0.22f
    ): Float {
        val diff = targetScrollX - currentScrollX
        if (abs(diff) < 0.5f) return targetScrollX
        return currentScrollX + diff * smoothing.coerceIn(0.05f, 1f)
    }
}
