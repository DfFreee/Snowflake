package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningDurationAccumulatorTest {

    private fun meta(id: String, title: String = "Track $id") = ListeningTrackMeta(
        mediaId = id,
        title = title,
        artist = "Artist",
        coverUrl = "",
        sourceType = "NETEASE"
    )

    @Test
    fun accumulatesMonotonicallyPreservesSubSecondRemainderFlushesAt10sAndCountsPlayAt15s() {
        val acc = ListeningDurationAccumulator()
        val track = meta("101")

        // Start playing at t = 0
        assertTrue(acc.update(nowElapsedMs = 0L, isPlaying = true, currentMeta = track, isAudible = true).isEmpty())
        assertTrue(acc.isSegmentRunning)

        // Advance with jittered sub-second ticks summing to 10.2s
        assertTrue(acc.update(nowElapsedMs = 3_600L, isPlaying = true, currentMeta = track, isAudible = true).isEmpty())
        assertTrue(acc.update(nowElapsedMs = 7_100L, isPlaying = true, currentMeta = track, isAudible = true).isEmpty())
        val firstFlush = acc.update(nowElapsedMs = 10_200L, isPlaying = true, currentMeta = track, isAudible = true)
        assertEquals(1, firstFlush.size)
        assertEquals(10L, firstFlush[0].deltaSec)
        assertFalse(firstFlush[0].isNewSession)

        // Reach 15.0s -> playCount triggers immediately
        val secondFlush = acc.update(nowElapsedMs = 15_000L, isPlaying = true, currentMeta = track, isAudible = true)
        assertEquals(1, secondFlush.size)
        assertEquals(5L, secondFlush[0].deltaSec)
        assertTrue(secondFlush[0].isNewSession)

        // Continuing past 15s does not double-count playCount in the same session
        val thirdFlush = acc.update(nowElapsedMs = 25_000L, isPlaying = true, currentMeta = track, isAudible = true)
        assertEquals(1, thirdFlush.size)
        assertEquals(10L, thirdFlush[0].deltaSec)
        assertFalse(thirdFlush[0].isNewSession)
    }

    @Test
    fun pausedBackgroundDurationIsNeverCounted() {
        val acc = ListeningDurationAccumulator()
        val track = meta("102")

        acc.update(nowElapsedMs = 0L, isPlaying = true, currentMeta = track, isAudible = true)
        acc.update(nowElapsedMs = 4_000L, isPlaying = true, currentMeta = track, isAudible = true)

        val paused = acc.pauseAndFlush(nowElapsedMs = 4_500L, settleCurrentElapsed = true)
        assertNotNull(paused)
        assertEquals(4L, paused!!.deltaSec)
        assertFalse(acc.isSegmentRunning)

        // Sitting paused in background for 3 hours
        val threeHoursMs = 3 * 3600 * 1000L
        assertTrue(
            acc.update(nowElapsedMs = threeHoursMs, isPlaying = false, currentMeta = track, isAudible = true).isEmpty()
        )
        // Resuming starts from a fresh timestamp; 0s back-filled
        assertTrue(
            acc.update(nowElapsedMs = threeHoursMs + 1_000L, isPlaying = true, currentMeta = track, isAudible = true).isEmpty()
        )
        val afterResume = acc.pauseAndFlush(nowElapsedMs = threeHoursMs + 3_000L, settleCurrentElapsed = true)
        assertNotNull(afterResume)
        assertEquals(2L, afterResume!!.deltaSec)
    }

    @Test
    fun mutedOrZeroVolumeDoesNotCountAndResetsStartTimestampOnUnmute() {
        val acc = ListeningDurationAccumulator()
        val track = meta("103")

        acc.update(nowElapsedMs = 0L, isPlaying = true, currentMeta = track, isAudible = true)
        acc.update(nowElapsedMs = 3_000L, isPlaying = true, currentMeta = track, isAudible = true)

        // Mute detected at t = 4s: flushes prior 3s, does NOT count muted second
        val onMute = acc.update(nowElapsedMs = 4_000L, isPlaying = true, currentMeta = track, isAudible = false)
        assertEquals(1, onMute.size)
        assertEquals(3L, onMute[0].deltaSec)
        assertFalse(acc.isSegmentRunning)

        // Stay muted for 5 minutes while playing silently
        assertTrue(acc.update(nowElapsedMs = 304_000L, isPlaying = true, currentMeta = track, isAudible = false).isEmpty())

        // Unmute at t = 305s: starts from fresh timestamp with 0s back-fill
        assertTrue(acc.update(nowElapsedMs = 305_000L, isPlaying = true, currentMeta = track, isAudible = true).isEmpty())
        val afterUnmute = acc.pauseAndFlush(nowElapsedMs = 307_200L, settleCurrentElapsed = true)
        assertNotNull(afterUnmute)
        assertEquals(2L, afterUnmute!!.deltaSec)
    }

    @Test
    fun capsSingleSegmentDeltaAt15SecondsAgainstDozeJump() {
        val acc = ListeningDurationAccumulator()
        val track = meta("104")

        acc.update(nowElapsedMs = 0L, isPlaying = true, currentMeta = track, isAudible = true)
        // Simulate 120s jump after Doze wakeup
        val flushes = acc.update(nowElapsedMs = 120_000L, isPlaying = true, currentMeta = track, isAudible = true)
        assertEquals(1, flushes.size)
        assertEquals(ListeningDurationAccumulator.MAX_SEGMENT_DELTA_SEC, flushes[0].deltaSec)
        assertTrue(flushes[0].isNewSession)
    }

    @Test
    fun trackTransitionAndMidTickMismatchPreventCrossTalk() {
        val acc = ListeningDurationAccumulator()
        val trackA = meta("A")
        val trackB = meta("B")

        acc.update(nowElapsedMs = 0L, isPlaying = true, currentMeta = trackA, isAudible = true)
        acc.update(nowElapsedMs = 5_000L, isPlaying = true, currentMeta = trackA, isAudible = true)

        val transitionFlush = acc.onTrackTransition(
            nowElapsedMs = 7_000L,
            newMeta = trackB,
            settlePreviousElapsed = true
        )
        assertNotNull(transitionFlush)
        assertEquals("A", transitionFlush!!.mediaId)
        assertEquals(7L, transitionFlush.deltaSec)
        assertEquals("B", acc.activeMediaId)

        // Start Track B, then simulate a mid-tick mismatch to Track C without explicit transition
        val trackC = meta("C")
        acc.update(nowElapsedMs = 7_000L, isPlaying = true, currentMeta = trackB, isAudible = true)
        val mismatchFlushes = acc.update(nowElapsedMs = 10_000L, isPlaying = true, currentMeta = trackC, isAudible = true)
        assertEquals(1, mismatchFlushes.size)
        assertEquals("B", mismatchFlushes[0].mediaId)
        assertEquals(3L, mismatchFlushes[0].deltaSec)
        assertEquals("C", acc.activeMediaId)

        // Muted pause discards tail
        assertNull(acc.pauseAndFlush(nowElapsedMs = 15_000L, settleCurrentElapsed = false))
    }
}
