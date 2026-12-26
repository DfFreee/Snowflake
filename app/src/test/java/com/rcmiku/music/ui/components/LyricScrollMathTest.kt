package com.rcmiku.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricScrollMathTest {

    @Test
    fun returnsNullWhenListEmpty() {
        assertNull(LyricScrollMath.computeSnapPlan(currentIndex = 5, totalItems = 0, firstVisibleIndex = 0, lastVisibleIndex = 0))
    }

    @Test
    fun scrollsDirectlyWithoutPreJumpWhenTargetVisible() {
        val plan = LyricScrollMath.computeSnapPlan(
            currentIndex = 10,
            totalItems = 40,
            firstVisibleIndex = 5,
            lastVisibleIndex = 14
        )
        assertEquals(LyricScrollMath.SnapPlan(preScrollIndex = null, targetIndex = 8, durationMs = LyricScrollMath.NEAR_DURATION_MS), plan)
    }

    @Test
    fun prePositionsFiveLinesBeforeTargetForFarForwardJump() {
        val plan = LyricScrollMath.computeSnapPlan(
            currentIndex = 30,
            totalItems = 50,
            firstVisibleIndex = 2,
            lastVisibleIndex = 8
        )
        // target = 28, distance = 26 > 8, pre = 28 - 5 = 23
        assertEquals(LyricScrollMath.SnapPlan(preScrollIndex = 23, targetIndex = 28, durationMs = LyricScrollMath.FAR_DURATION_MS), plan)
    }

    @Test
    fun prePositionsFiveLinesAfterTargetForFarBackwardJumpAndClampsBounds() {
        val plan = LyricScrollMath.computeSnapPlan(
            currentIndex = 3,
            totalItems = 50,
            firstVisibleIndex = 30,
            lastVisibleIndex = 38
        )
        // target = 1, distance = 29 > 8, pre = 1 + 5 = 6
        assertEquals(LyricScrollMath.SnapPlan(preScrollIndex = 6, targetIndex = 1, durationMs = LyricScrollMath.FAR_DURATION_MS), plan)

        val clamped = LyricScrollMath.computeSnapPlan(
            currentIndex = 0,
            totalItems = 4,
            firstVisibleIndex = 0,
            lastVisibleIndex = 3
        )
        assertEquals(0, clamped?.targetIndex)
    }
}
