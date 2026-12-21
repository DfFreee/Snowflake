package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalIslandConfigTest {

    @Test
    fun clampsPositionAndWidthOffsetsWithinSafeBounds() {
        assertEquals(-40f, GlobalIslandConfigRules.clampOffsetX(-100f), 0.001f)
        assertEquals(40f, GlobalIslandConfigRules.clampOffsetX(100f), 0.001f)
        assertEquals(-20f, GlobalIslandConfigRules.clampOffsetY(-50f), 0.001f)
        assertEquals(40f, GlobalIslandConfigRules.clampOffsetY(80f), 0.001f)
        assertEquals(110f, GlobalIslandConfigRules.clampWidthDp(60f), 0.001f)
        assertEquals(200f, GlobalIslandConfigRules.clampWidthDp(320f), 0.001f)
    }

    @Test
    fun hidesInLandscapeAndAfterPauseTimeout() {
        // Hidden when disabled or missing overlay permission
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = false, hasOverlayPermission = true, isLandscape = false,
                hideInLandscape = true, isRecognizing = false, hasActiveTrack = true,
                isPlaying = true, pausedDurationMs = 0L, autoHideOnPause = true
            )
        )
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true, hasOverlayPermission = false, isLandscape = false,
                hideInLandscape = true, isRecognizing = false, hasActiveTrack = true,
                isPlaying = true, pausedDurationMs = 0L, autoHideOnPause = true
            )
        )

        // Hidden in landscape when option enabled
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true, hasOverlayPermission = true, isLandscape = true,
                hideInLandscape = true, isRecognizing = false, hasActiveTrack = true,
                isPlaying = true, pausedDurationMs = 0L, autoHideOnPause = true
            )
        )

        // Visible during active background recognition even without a playing track
        assertTrue(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true, hasOverlayPermission = true, isLandscape = false,
                hideInLandscape = true, isRecognizing = true, hasActiveTrack = false,
                isPlaying = false, pausedDurationMs = 60_000L, autoHideOnPause = true
            )
        )

        // Hidden after 15s pause when autoHideOnPause is true
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true, hasOverlayPermission = true, isLandscape = false,
                hideInLandscape = true, isRecognizing = false, hasActiveTrack = true,
                isPlaying = false, pausedDurationMs = 15_000L, autoHideOnPause = true
            )
        )

        // Remains visible when paused only 5s
        assertTrue(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true, hasOverlayPermission = true, isLandscape = false,
                hideInLandscape = true, isRecognizing = false, hasActiveTrack = true,
                isPlaying = false, pausedDurationMs = 5_000L, autoHideOnPause = true
            )
        )
    }
}
