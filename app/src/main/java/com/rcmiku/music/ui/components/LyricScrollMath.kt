package com.rcmiku.music.ui.components

import kotlin.math.abs

/**
 * Pure JVM planner for damped smooth lyric return-to-current scrolling.
 * Avoids Compose's abrupt instant jump when animateScrollToItem spans far distances.
 */
object LyricScrollMath {
    const val FAR_JUMP_THRESHOLD = 8
    const val STAGING_BUFFER_ITEMS = 5
    const val NEAR_DURATION_MS = 480
    const val FAR_DURATION_MS = 520

    data class SnapPlan(
        val preScrollIndex: Int?,
        val targetIndex: Int,
        val durationMs: Int
    )

    fun computeSnapPlan(
        currentIndex: Int,
        totalItems: Int,
        firstVisibleIndex: Int,
        lastVisibleIndex: Int
    ): SnapPlan? {
        if (totalItems <= 0) return null
        val lastIndex = totalItems - 1
        val target = (currentIndex - 2).coerceIn(0, lastIndex)
        if (target in firstVisibleIndex..lastVisibleIndex) {
            return SnapPlan(preScrollIndex = null, targetIndex = target, durationMs = NEAR_DURATION_MS)
        }
        val distance = abs(target - firstVisibleIndex)
        return if (distance > FAR_JUMP_THRESHOLD) {
            val pre = if (target > firstVisibleIndex) {
                (target - STAGING_BUFFER_ITEMS).coerceAtLeast(0)
            } else {
                (target + STAGING_BUFFER_ITEMS).coerceAtMost(lastIndex)
            }
            SnapPlan(preScrollIndex = pre, targetIndex = target, durationMs = FAR_DURATION_MS)
        } else {
            SnapPlan(preScrollIndex = null, targetIndex = target, durationMs = FAR_DURATION_MS)
        }
    }
}
