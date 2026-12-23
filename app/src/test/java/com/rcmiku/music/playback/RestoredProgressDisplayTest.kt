package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoredProgressDisplayTest {

    @Test
    fun fallsBackToMetadataDurationAndRestoredPositionWhileIdle() {
        val (pos, dur) = PlaybackSessionStore.resolveDisplayPlaybackProgress(
            currentMediaId = "12345",
            currentPositionMs = 0L,
            playerDurationMs = 0L,
            metadataDurationMs = 240_000L,
            restoredProgress = "12345" to 92_000L
        )
        assertEquals(92_000L, pos)
        assertEquals(240_000L, dur)
    }

    @Test
    fun usesLiveProgressOncePlayingAndDoesNotLeakAcrossTracks() {
        val (livePos, liveDur) = PlaybackSessionStore.resolveDisplayPlaybackProgress(
            currentMediaId = "12345",
            currentPositionMs = 105_000L,
            playerDurationMs = 245_000L,
            metadataDurationMs = 240_000L,
            restoredProgress = "12345" to 92_000L
        )
        assertEquals(105_000L, livePos)
        assertEquals(245_000L, liveDur)

        val (otherPos, otherDur) = PlaybackSessionStore.resolveDisplayPlaybackProgress(
            currentMediaId = "99999",
            currentPositionMs = 0L,
            playerDurationMs = 0L,
            metadataDurationMs = 180_000L,
            restoredProgress = "12345" to 92_000L
        )
        assertEquals(0L, otherPos)
        assertEquals(180_000L, otherDur)
    }
}
