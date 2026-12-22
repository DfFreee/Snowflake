package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviousTrackActionPolicyTest {

    @Test
    fun alwaysSkipPreviousSkipsRegardlessOfPositionWhenPreviousExists() {
        for (posMs in listOf(0L, 1_500L, 10_000L, 180_000L)) {
            assertEquals(
                "Expected skip at pos=$posMs",
                PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM,
                PreviousTrackActionPolicy.resolveAction(
                    alwaysSkipPrevious = true,
                    hasPreviousMediaItem = true,
                    currentPositionMs = posMs
                )
            )
        }
    }

    @Test
    fun restartsSafelyWhenNoPreviousMediaItemExists() {
        assertEquals(
            PreviousTrackAction.RESTART_CURRENT_ITEM,
            PreviousTrackActionPolicy.resolveAction(
                alwaysSkipPrevious = true,
                hasPreviousMediaItem = false,
                currentPositionMs = 0L
            )
        )
        assertEquals(
            PreviousTrackAction.RESTART_CURRENT_ITEM,
            PreviousTrackActionPolicy.resolveAction(
                alwaysSkipPrevious = false,
                hasPreviousMediaItem = false,
                currentPositionMs = 500L
            )
        )
    }

    @Test
    fun standardModeSkipsWithin3SecondsAndRestartsAfter3Seconds() {
        assertEquals(
            PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM,
            PreviousTrackActionPolicy.resolveAction(
                alwaysSkipPrevious = false,
                hasPreviousMediaItem = true,
                currentPositionMs = 0L
            )
        )
        assertEquals(
            PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM,
            PreviousTrackActionPolicy.resolveAction(
                alwaysSkipPrevious = false,
                hasPreviousMediaItem = true,
                currentPositionMs = 3_000L
            )
        )
        assertEquals(
            PreviousTrackAction.RESTART_CURRENT_ITEM,
            PreviousTrackActionPolicy.resolveAction(
                alwaysSkipPrevious = false,
                hasPreviousMediaItem = true,
                currentPositionMs = 3_001L
            )
        )
        assertEquals(
            PreviousTrackAction.RESTART_CURRENT_ITEM,
            PreviousTrackActionPolicy.resolveAction(
                alwaysSkipPrevious = false,
                hasPreviousMediaItem = true,
                currentPositionMs = 45_000L
            )
        )
    }
}
