package com.rcmiku.music.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetColdStartPolicyTest {

    @Test
    fun liveQueuePreservesDirectControls() {
        assertEquals(
            WidgetColdStartOutcome.TOGGLE_PAUSE_OR_PLAY,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.PLAY_PAUSE,
                hasLiveQueue = true,
                isColdStartRestore = false,
                isCurrentlyPlaying = true,
                hasSavedSession = true
            )
        )
        assertEquals(
            WidgetColdStartOutcome.SKIP_NEXT,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.NEXT,
                hasLiveQueue = true,
                isColdStartRestore = false,
                isCurrentlyPlaying = false,
                hasSavedSession = true
            )
        )
        assertEquals(
            WidgetColdStartOutcome.SKIP_PREV,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.PREV,
                hasLiveQueue = true,
                isColdStartRestore = false,
                isCurrentlyPlaying = true,
                hasSavedSession = true
            )
        )
        assertEquals(
            WidgetColdStartOutcome.TOGGLE_LIKE,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.LIKE,
                hasLiveQueue = true,
                isColdStartRestore = false,
                isCurrentlyPlaying = true,
                hasSavedSession = true
            )
        )
    }

    @Test
    fun coldStartAfterKillRestoresAndExecutesControlInPlace() {
        assertEquals(
            WidgetColdStartOutcome.RESUME_IN_PLACE,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.PLAY_PAUSE,
                hasLiveQueue = false,
                isColdStartRestore = true,
                isCurrentlyPlaying = false,
                hasSavedSession = true
            )
        )
        assertEquals(
            WidgetColdStartOutcome.SKIP_NEXT_AND_PLAY,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.NEXT,
                hasLiveQueue = false,
                isColdStartRestore = true,
                isCurrentlyPlaying = false,
                hasSavedSession = true
            )
        )
        assertEquals(
            WidgetColdStartOutcome.SKIP_PREV_AND_PLAY,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.PREV,
                hasLiveQueue = false,
                isColdStartRestore = true,
                isCurrentlyPlaying = false,
                hasSavedSession = true
            )
        )
    }

    @Test
    fun emptySessionOpensMainActivityAndDeadServiceResetsPlayingState() {
        assertEquals(
            WidgetColdStartOutcome.OPEN_APP_EMPTY_SESSION,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.PLAY_PAUSE,
                hasLiveQueue = false,
                isColdStartRestore = false,
                isCurrentlyPlaying = false,
                hasSavedSession = false
            )
        )
        assertEquals(
            WidgetColdStartOutcome.IGNORE,
            WidgetColdStartPolicy.resolveOutcome(
                action = WidgetControlAction.NONE,
                hasLiveQueue = false,
                isColdStartRestore = false,
                isCurrentlyPlaying = false,
                hasSavedSession = false
            )
        )

        assertFalse(WidgetColdStartPolicy.resolveWidgetIsPlaying(serviceAlive = false, playerIsPlaying = true))
        assertFalse(WidgetColdStartPolicy.resolveWidgetIsPlaying(serviceAlive = false, playerIsPlaying = false))
        assertFalse(WidgetColdStartPolicy.resolveWidgetIsPlaying(serviceAlive = true, playerIsPlaying = false))
        assertTrue(WidgetColdStartPolicy.resolveWidgetIsPlaying(serviceAlive = true, playerIsPlaying = true))

        assertTrue(WidgetColdStartPolicy.shouldHydrateSnapshotFromSession("Snowflake", null))
        assertTrue(WidgetColdStartPolicy.shouldHydrateSnapshotFromSession("", ""))
        assertFalse(WidgetColdStartPolicy.shouldHydrateSnapshotFromSession("夜曲", "https://example.com/a.jpg"))
        assertFalse(WidgetColdStartPolicy.shouldHydrateSnapshotFromSession("夜曲", null))
    }
}
