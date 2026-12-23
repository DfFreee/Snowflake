package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricOffsetStoreAlignTest {

    @Test
    fun computesInverseAlignOffsetForPositiveAndNegativeShifts() {
        // Song intro is shorter than lyric -> line starts at 20_000ms while player is at 14_500ms -> +5_500ms
        val forward = LyricOffsetStore.computeAlignLineOffsetMs(lineTimeMs = 20_000L, playbackPositionMs = 14_500L)
        assertEquals(5_500L, forward)
        assertEquals(20_000L, 14_500L + forward)

        // Song intro is longer than lyric -> line starts at 10_000ms while player is at 18_200ms -> -8_200ms
        val backward = LyricOffsetStore.computeAlignLineOffsetMs(lineTimeMs = 10_000L, playbackPositionMs = 18_200L)
        assertEquals(-8_200L, backward)
        assertEquals(10_000L, 18_200L + backward)
    }

    @Test
    fun clampsAlignOffsetAndAtomicDeltasToPlusMinus60Seconds() {
        assertEquals(60_000L, LyricOffsetStore.computeAlignLineOffsetMs(lineTimeMs = 90_000L, playbackPositionMs = 1_000L))
        assertEquals(-60_000L, LyricOffsetStore.computeAlignLineOffsetMs(lineTimeMs = 1_000L, playbackPositionMs = 90_000L))

        var map = emptyMap<String, Long>()
        repeat(4) {
            map = LyricOffsetStore.applyDelta(map, "bili:BV123", -LyricOffsetStore.STEP_MS)
        }
        assertEquals(-2_000L, map["bili:BV123"])

        map = LyricOffsetStore.applyDelta(map, "bili:BV123", -100_000L)
        assertEquals(-60_000L, map["bili:BV123"])
    }
}
