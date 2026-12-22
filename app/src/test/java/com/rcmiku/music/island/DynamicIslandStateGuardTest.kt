package com.rcmiku.music.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicIslandStateGuardTest {

    @Test
    fun blankTitleDoesNotOverwriteLastAnnouncedMediaIdAndFlashesWhenMetadataArrives() {
        val first = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = true,
            globalIslandEnabled = true,
            hasOverlayPermission = true,
            isLandscape = false,
            hideInLandscape = true,
            mediaId = "1002",
            title = "",
            lastAnnouncedMediaId = "1001"
        )
        assertFalse(first.shouldFlash)
        assertEquals("1001", first.nextLastAnnouncedMediaId)
        assertNotNull(first.nextPendingEvent)
        assertEquals("1002", first.nextPendingEvent?.mediaId)

        // When onMediaMetadataChanged later fills title, it MUST flash immediately!
        val second = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = true,
            globalIslandEnabled = true,
            hasOverlayPermission = true,
            isLandscape = false,
            hideInLandscape = true,
            mediaId = "1002",
            title = "Snowfall",
            lastAnnouncedMediaId = first.nextLastAnnouncedMediaId
        )
        assertTrue(second.shouldFlash)
        assertEquals("1002", second.nextLastAnnouncedMediaId)
        assertNull(second.nextPendingEvent)
    }

    @Test
    fun eventBeforeDataStoreFirstFrameIsQueuedInsteadOfDropped() {
        val beforeLoad = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = false,
            globalIslandEnabled = false,
            hasOverlayPermission = true,
            isLandscape = false,
            hideInLandscape = true,
            mediaId = "2001",
            title = "Winter Song",
            lastAnnouncedMediaId = null
        )
        assertFalse(beforeLoad.shouldFlash)
        assertNull(beforeLoad.nextLastAnnouncedMediaId)
        assertEquals("2001", beforeLoad.nextPendingEvent?.mediaId)
        assertEquals("Winter Song", beforeLoad.nextPendingEvent?.title)

        // Once DataStore emits enabled=true, replaying the pending event flashes!
        val replayed = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = true,
            globalIslandEnabled = true,
            hasOverlayPermission = true,
            isLandscape = false,
            hideInLandscape = true,
            mediaId = beforeLoad.nextPendingEvent?.mediaId,
            title = beforeLoad.nextPendingEvent?.title.orEmpty(),
            lastAnnouncedMediaId = beforeLoad.nextLastAnnouncedMediaId,
            isManualReplay = beforeLoad.nextPendingEvent?.isManualReplay == true
        )
        assertTrue(replayed.shouldFlash)
        assertEquals("2001", replayed.nextLastAnnouncedMediaId)
        assertNull(replayed.nextPendingEvent)
    }

    @Test
    fun deduplicatesRepeatedMetadataCallbacksButAllowsExplicitManualReplay() {
        val dup = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = true,
            globalIslandEnabled = true,
            hasOverlayPermission = true,
            isLandscape = false,
            hideInLandscape = true,
            mediaId = "3001",
            title = "Aurora",
            lastAnnouncedMediaId = "3001",
            isManualReplay = false
        )
        assertFalse(dup.shouldFlash)
        assertEquals("3001", dup.nextLastAnnouncedMediaId)

        val manualReplay = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = true,
            globalIslandEnabled = true,
            hasOverlayPermission = true,
            isLandscape = false,
            hideInLandscape = true,
            mediaId = "3001",
            title = "Aurora",
            lastAnnouncedMediaId = "3001",
            isManualReplay = true
        )
        assertTrue(manualReplay.shouldFlash)
        assertEquals("3001", manualReplay.nextLastAnnouncedMediaId)
    }

    @Test
    fun initialBindBaselineAndDisabledOrLandscapeSuppression() {
        // Fresh service with empty player does not consume baseline
        assertNull(
            DynamicIslandStateGuard.resolveInitialBindBaseline(
                currentMediaId = null,
                currentTitle = "",
                isPlaying = false,
                existingLastAnnouncedMediaId = null
            )
        )
        // Playing with blank title keeps baseline null so metadata completion flashes
        assertNull(
            DynamicIslandStateGuard.resolveInitialBindBaseline(
                currentMediaId = "5001",
                currentTitle = "",
                isPlaying = true,
                existingLastAnnouncedMediaId = null
            )
        )
        // Paused restored item records baseline to prevent stale popup on launch
        assertEquals(
            "5002",
            DynamicIslandStateGuard.resolveInitialBindBaseline(
                currentMediaId = "5002",
                currentTitle = "Restored",
                isPlaying = false,
                existingLastAnnouncedMediaId = null
            )
        )
        // Landscape suppression does not flash
        val landscapeSuppressed = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = true,
            globalIslandEnabled = true,
            hasOverlayPermission = true,
            isLandscape = true,
            hideInLandscape = true,
            mediaId = "6001",
            title = "Game Theme",
            lastAnnouncedMediaId = "5002"
        )
        assertFalse(landscapeSuppressed.shouldFlash)
        assertEquals("6001", landscapeSuppressed.nextLastAnnouncedMediaId)
    }

    @Test
    fun coordinatesPlaybackHostAndStandaloneRecognizeFallback() {
        // Never spin up standalone fallback when PlaybackService is already hosting
        assertFalse(
            DynamicIslandStateGuard.shouldRunStandaloneHost(
                playbackServiceBound = true,
                enabled = true,
                hasOverlayPermission = true,
                hasActiveOverlayOrRecognize = true
            )
        )
        // Allow standalone fallback when no PlaybackService is bound and recognition/overlay is active
        assertTrue(
            DynamicIslandStateGuard.shouldRunStandaloneHost(
                playbackServiceBound = false,
                enabled = true,
                hasOverlayPermission = true,
                hasActiveOverlayOrRecognize = true
            )
        )
        // Stay idle when no active overlay or recognition needs a window
        assertFalse(
            DynamicIslandStateGuard.shouldRunStandaloneHost(
                playbackServiceBound = false,
                enabled = true,
                hasOverlayPermission = true,
                hasActiveOverlayOrRecognize = false
            )
        )
    }
}
