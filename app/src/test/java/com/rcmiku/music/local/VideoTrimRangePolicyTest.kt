package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoTrimRangePolicyTest {

    @Test
    fun `default full range keeps start 0 and null end`() {
        assertEquals(0L to null, VideoTrimRangePolicy.normalizeTrimRangeUs(0L, null, 60_000_000L))
        assertEquals(0L to null, VideoTrimRangePolicy.normalizeTrimRangeUs(-500L, 60_000_000L, 60_000_000L))
    }

    @Test
    fun `valid subrange is preserved cleanly`() {
        assertEquals(
            10_000_000L to 35_000_000L,
            VideoTrimRangePolicy.normalizeTrimRangeUs(10_000_000L, 35_000_000L, 60_000_000L)
        )
    }

    @Test
    fun `inverted or out-of-bounds trim endpoints normalize safely`() {
        assertEquals(
            20_000_000L to null,
            VideoTrimRangePolicy.normalizeTrimRangeUs(20_000_000L, 15_000_000L, 60_000_000L)
        )
        assertEquals(
            59_900_000L to null,
            VideoTrimRangePolicy.normalizeTrimRangeUs(90_000_000L, 120_000_000L, 60_000_000L)
        )
    }

    @Test
    fun `rebasePresentationTimeUs anchors to zero and stays monotonic`() {
        assertEquals(0L, VideoTrimRangePolicy.rebasePresentationTimeUs(10_000_000L, 10_000_000L, -1L))
        assertEquals(500_000L, VideoTrimRangePolicy.rebasePresentationTimeUs(10_500_000L, 10_000_000L, 0L))
        // Non-decreasing clamp if a B-frame or sync frame delivers an earlier timestamp
        assertEquals(500_000L, VideoTrimRangePolicy.rebasePresentationTimeUs(10_400_000L, 10_000_000L, 500_000L))
    }
}
