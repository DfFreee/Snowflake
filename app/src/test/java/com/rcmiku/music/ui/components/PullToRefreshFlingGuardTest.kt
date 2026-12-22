package com.rcmiku.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullToRefreshFlingGuardTest {

    @Test
    fun consumesResidualDownwardFlingWhenPullGestureWasActive() {
        assertTrue(
            PullToRefreshFlingGuard.shouldConsumeDownwardFling(
                availableY = 1800f,
                distanceFraction = 0.45f,
                sawDownwardPull = true
            )
        )
        assertEquals(
            1800f,
            PullToRefreshFlingGuard.consumedVelocityY(
                availableY = 1800f,
                distanceFraction = 0.45f,
                sawDownwardPull = true
            ),
            0.001f
        )

        // Even if indicator just snapped near 0 but downward pull flag was set
        assertTrue(
            PullToRefreshFlingGuard.shouldConsumeDownwardFling(
                availableY = 950f,
                distanceFraction = 0f,
                sawDownwardPull = true
            )
        )
        // Even if distanceFraction is still > 0 regardless of flag
        assertTrue(
            PullToRefreshFlingGuard.shouldConsumeDownwardFling(
                availableY = 600f,
                distanceFraction = 0.12f,
                sawDownwardPull = false
            )
        )
    }

    @Test
    fun neverConsumesUpwardFlingOrZeroVelocity() {
        assertFalse(
            PullToRefreshFlingGuard.shouldConsumeDownwardFling(
                availableY = -2400f,
                distanceFraction = 0.35f,
                sawDownwardPull = true
            )
        )
        assertEquals(
            0f,
            PullToRefreshFlingGuard.consumedVelocityY(
                availableY = -2400f,
                distanceFraction = 0.35f,
                sawDownwardPull = true
            ),
            0.001f
        )
        assertFalse(
            PullToRefreshFlingGuard.shouldConsumeDownwardFling(
                availableY = 0f,
                distanceFraction = 0.5f,
                sawDownwardPull = true
            )
        )
    }

    @Test
    fun doesNotInterceptNormalIdleDownwardFlingWhenNoPullHappened() {
        assertFalse(
            PullToRefreshFlingGuard.shouldConsumeDownwardFling(
                availableY = 1200f,
                distanceFraction = 0f,
                sawDownwardPull = false
            )
        )
        assertEquals(
            0f,
            PullToRefreshFlingGuard.consumedVelocityY(
                availableY = 1200f,
                distanceFraction = 0.0005f,
                sawDownwardPull = false
            ),
            0.001f
        )
    }
}
