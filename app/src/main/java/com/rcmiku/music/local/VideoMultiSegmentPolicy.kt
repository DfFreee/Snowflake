package com.rcmiku.music.local

import java.util.Locale

data class VideoExtractSegment(
    val id: Long,
    val startUs: Long,
    val endUs: Long
)

enum class MultiSegmentExportMode(val label: String) {
    MERGE_SINGLE("合并为单个音频"),
    SPLIT_SEPARATE("分别导出多首")
}

/**
 * Pure JVM-testable helpers for multi-segment lossless extraction, overlap merging,
 * and strictly monotonic concatenated presentation timestamps.
 */
object VideoMultiSegmentPolicy {

    const val AAC_FRAME_GAP_US: Long = 23_220L
    const val SEEK_PREROLL_GUARD_US: Long = 50_000L

    fun normalizeAndSortSegments(
        segments: List<VideoExtractSegment>,
        durationUs: Long,
        mergeOverlaps: Boolean = true
    ): List<VideoExtractSegment> {
        val safeDuration = durationUs.coerceAtLeast(0L)
        val valid = segments.mapNotNull { seg ->
            val start = seg.startUs.coerceAtLeast(0L)
            val end = if (safeDuration > 0L) seg.endUs.coerceAtMost(safeDuration) else seg.endUs
            if (end <= start) null else seg.copy(startUs = start, endUs = end)
        }.sortedWith(compareBy<VideoExtractSegment> { it.startUs }.thenBy { it.endUs })

        if (!mergeOverlaps || valid.size <= 1) return valid

        val merged = mutableListOf<VideoExtractSegment>()
        var current = valid.first()
        for (i in 1 until valid.size) {
            val next = valid[i]
            if (next.startUs <= current.endUs) {
                current = current.copy(endUs = maxOf(current.endUs, next.endUs))
            } else {
                merged += current
                current = next
            }
        }
        merged += current
        return merged
    }

    fun computeConcatenatedPtsUs(
        baseOutputUs: Long,
        sampleTimeUs: Long,
        segmentOriginUs: Long,
        lastWrittenUs: Long,
        minStepUs: Long = 1_000L
    ): Long {
        val offsetInSegment = (sampleTimeUs - segmentOriginUs).coerceAtLeast(0L)
        val candidate = baseOutputUs + offsetInSegment
        return if (lastWrittenUs >= 0L && candidate <= lastWrittenUs) {
            lastWrittenUs + minStepUs.coerceAtLeast(0L)
        } else {
            candidate
        }
    }

    fun formatUsMmSs(us: Long): String {
        val totalSec = (us.coerceAtLeast(0L) / 1_000_000L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
