package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMultiSegmentPolicyTest {

    @Test
    fun `filters invalid segments and sorts ascending`() {
        val raw = listOf(
            VideoExtractSegment(id = 1L, startUs = 20_000_000L, endUs = 20_000_000L), // invalid zero-length
            VideoExtractSegment(id = 2L, startUs = 30_000_000L, endUs = 10_000_000L), // invalid inverted
            VideoExtractSegment(id = 3L, startUs = 40_000_000L, endUs = 55_000_000L),
            VideoExtractSegment(id = 4L, startUs = 5_000_000L, endUs = 15_000_000L)
        )
        val result = VideoMultiSegmentPolicy.normalizeAndSortSegments(raw, durationUs = 60_000_000L)
        assertEquals(2, result.size)
        assertEquals(5_000_000L, result[0].startUs)
        assertEquals(15_000_000L, result[0].endUs)
        assertEquals(40_000_000L, result[1].startUs)
        assertEquals(55_000_000L, result[1].endUs)
    }

    @Test
    fun `merges overlapping and touching segments when mergeOverlaps is true`() {
        val raw = listOf(
            VideoExtractSegment(id = 1L, startUs = 10_000_000L, endUs = 25_000_000L),
            VideoExtractSegment(id = 2L, startUs = 20_000_000L, endUs = 35_000_000L), // overlaps
            VideoExtractSegment(id = 3L, startUs = 35_000_000L, endUs = 45_000_000L), // touching
            VideoExtractSegment(id = 4L, startUs = 50_000_000L, endUs = 90_000_000L)  // clamped to 60s
        )
        val merged = VideoMultiSegmentPolicy.normalizeAndSortSegments(
            segments = raw,
            durationUs = 60_000_000L,
            mergeOverlaps = true
        )
        assertEquals(2, merged.size)
        assertEquals(10_000_000L, merged[0].startUs)
        assertEquals(45_000_000L, merged[0].endUs)
        assertEquals(50_000_000L, merged[1].startUs)
        assertEquals(60_000_000L, merged[1].endUs)

        val unmerged = VideoMultiSegmentPolicy.normalizeAndSortSegments(
            segments = raw,
            durationUs = 60_000_000L,
            mergeOverlaps = false
        )
        assertEquals(4, unmerged.size)
    }

    @Test
    fun `computeConcatenatedPtsUs stays strictly monotonic across segments`() {
        val first = VideoMultiSegmentPolicy.computeConcatenatedPtsUs(
            baseOutputUs = 0L,
            sampleTimeUs = 10_000_000L,
            segmentOriginUs = 10_000_000L,
            lastWrittenUs = -1L
        )
        assertEquals(0L, first)

        val next = VideoMultiSegmentPolicy.computeConcatenatedPtsUs(
            baseOutputUs = 0L,
            sampleTimeUs = 10_023_220L,
            segmentOriginUs = 10_000_000L,
            lastWrittenUs = first
        )
        assertEquals(23_220L, next)

        // Simulate timestamp regression inside a segment -> must strictly advance by minStepUs
        val regressed = VideoMultiSegmentPolicy.computeConcatenatedPtsUs(
            baseOutputUs = 0L,
            sampleTimeUs = 10_010_000L,
            segmentOriginUs = 10_000_000L,
            lastWrittenUs = next,
            minStepUs = 1_000L
        )
        assertTrue(regressed > next)
        assertEquals(24_220L, regressed)

        // Next segment seamlessly continues from baseOutputUs = lastWrittenUs + AAC_FRAME_GAP_US
        val seg2Base = regressed + VideoMultiSegmentPolicy.AAC_FRAME_GAP_US
        val seg2First = VideoMultiSegmentPolicy.computeConcatenatedPtsUs(
            baseOutputUs = seg2Base,
            sampleTimeUs = 40_000_000L,
            segmentOriginUs = 40_000_000L,
            lastWrittenUs = regressed
        )
        assertEquals(seg2Base, seg2First)
    }

    @Test
    fun `formatUsMmSs formats minutes and hours cleanly`() {
        assertEquals("00:00", VideoMultiSegmentPolicy.formatUsMmSs(0L))
        assertEquals("01:25", VideoMultiSegmentPolicy.formatUsMmSs(85_000_000L))
        assertEquals("1:02:03", VideoMultiSegmentPolicy.formatUsMmSs(3_723_000_000L))
    }
}
