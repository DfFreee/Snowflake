package com.rcmiku.music.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingLyricScrollMathTest {

    @Test
    fun keepsShortLinesCenteredAtZeroScroll() {
        assertEquals(0f, FloatingLyricScrollMath.computeTargetScrollX(200f, 400f, 0.0f), 0.001f)
        assertEquals(0f, FloatingLyricScrollMath.computeTargetScrollX(400f, 400f, 0.7f), 0.001f)
    }

    @Test
    fun tracksLongLineAroundAnchorAndClampsWithinBounds() {
        // textWidth=1000, viewport=400, maxScroll=600, anchor=0.45*400=180
        assertEquals(0f, FloatingLyricScrollMath.computeTargetScrollX(1000f, 400f, 0.0f), 0.001f)
        assertEquals(0f, FloatingLyricScrollMath.computeTargetScrollX(1000f, 400f, 0.10f), 0.001f)
        // cursorX=500 -> 500 - 180 = 320
        assertEquals(320f, FloatingLyricScrollMath.computeTargetScrollX(1000f, 400f, 0.50f), 0.001f)
        // cursorX=1000 -> clamped to 600
        assertEquals(600f, FloatingLyricScrollMath.computeTargetScrollX(1000f, 400f, 1.0f), 0.001f)
    }

    @Test
    fun smoothStepMovesTowardTargetAndSnapsWhenSettled() {
        val moved = FloatingLyricScrollMath.stepSmoothScrollX(0f, 100f, smoothing = 0.25f)
        assertEquals(25f, moved, 0.001f)
        val snapped = FloatingLyricScrollMath.stepSmoothScrollX(99.7f, 100f, smoothing = 0.25f)
        assertEquals(100f, snapped, 0.001f)
        assertTrue(moved > 0f)
    }
}
