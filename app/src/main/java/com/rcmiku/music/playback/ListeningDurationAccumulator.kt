package com.rcmiku.music.playback

data class ListeningTrackMeta(
    val mediaId: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val sourceType: String
)

data class ListeningFlushPayload(
    val mediaId: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val sourceType: String,
    val deltaSec: Long,
    val isNewSession: Boolean
)

/**
 * Pure monotonic-clock listening duration accumulator with 4-gate validation:
 * 1) player.isPlaying == true
 * 2) currentMediaId is non-blank and matches activeMediaId (else settles old track before switching)
 * 3) audible (player.volume > 0f && system STREAM_MUSIC volume > 0)
 * 4) per-segment hard cap (MAX_SEGMENT_DELTA_SEC = 15L) against Doze/clock jump spikes
 */
internal class ListeningDurationAccumulator(
    private val maxSegmentDeltaSec: Long = MAX_SEGMENT_DELTA_SEC,
    private val minPlayCountSeconds: Long = MIN_PLAY_COUNT_SECONDS,
    private val flushThresholdSec: Long = FLUSH_THRESHOLD_SEC
) {
    companion object {
        const val MAX_SEGMENT_DELTA_SEC = 15L
        const val MIN_PLAY_COUNT_SECONDS = 15L
        const val FLUSH_THRESHOLD_SEC = 10L
    }

    private var activeMeta: ListeningTrackMeta? = null
    private var segmentStartElapsedMs: Long? = null
    private var remainderMs: Long = 0L
    private var pendingSeconds: Long = 0L
    private var sessionSeconds: Long = 0L
    private var playCountRecorded: Boolean = false
    private var pendingNewPlay: Boolean = false

    val activeMediaId: String? get() = activeMeta?.mediaId
    val isSegmentRunning: Boolean get() = segmentStartElapsedMs != null

    /**
     * Advances accumulator state using a monotonic timestamp and current playback/audibility gates.
     */
    fun update(
        nowElapsedMs: Long,
        isPlaying: Boolean,
        currentMeta: ListeningTrackMeta?,
        isAudible: Boolean,
        forceFlush: Boolean = false
    ): List<ListeningFlushPayload> {
        val flushes = mutableListOf<ListeningFlushPayload>()
        val nextMeta = currentMeta?.takeIf { it.mediaId.isNotBlank() }
        val targetId = nextMeta?.mediaId

        if (targetId != activeMeta?.mediaId) {
            if (isPlaying && isAudible) {
                settleActiveSegment(nowElapsedMs)
            }
            segmentStartElapsedMs = null
            remainderMs = 0L
            drainPending()?.let { flushes += it }
            resetSession(nextMeta)
        } else if (nextMeta != null && activeMeta != null) {
            activeMeta = activeMeta!!.copy(
                title = nextMeta.title.ifBlank { activeMeta!!.title },
                artist = nextMeta.artist.ifBlank { activeMeta!!.artist },
                coverUrl = nextMeta.coverUrl.ifBlank { activeMeta!!.coverUrl },
                sourceType = nextMeta.sourceType
            )
        }

        val eligible = isPlaying && isAudible && activeMeta != null
        if (eligible) {
            if (segmentStartElapsedMs == null) {
                segmentStartElapsedMs = nowElapsedMs
                remainderMs = 0L
            } else {
                settleActiveSegment(nowElapsedMs)
                segmentStartElapsedMs = nowElapsedMs
            }
            if (forceFlush || pendingSeconds >= flushThresholdSec || pendingNewPlay) {
                drainPending()?.let { flushes += it }
            }
        } else {
            // Stop counting immediately without back-filling muted/paused duration.
            segmentStartElapsedMs = null
            remainderMs = 0L
            drainPending()?.let { flushes += it }
        }

        return flushes
    }

    /**
     * Explicit pause / stop / destroy settlement.
     * Only accrues the active interval when [settleCurrentElapsed] is true.
     */
    fun pauseAndFlush(
        nowElapsedMs: Long,
        settleCurrentElapsed: Boolean
    ): ListeningFlushPayload? {
        if (settleCurrentElapsed) {
            settleActiveSegment(nowElapsedMs)
        }
        segmentStartElapsedMs = null
        remainderMs = 0L
        return drainPending()
    }

    /**
     * Explicit track transition settling the previous track before switching session state.
     */
    fun onTrackTransition(
        nowElapsedMs: Long,
        newMeta: ListeningTrackMeta?,
        settlePreviousElapsed: Boolean
    ): ListeningFlushPayload? {
        if (settlePreviousElapsed) {
            settleActiveSegment(nowElapsedMs)
        }
        segmentStartElapsedMs = null
        remainderMs = 0L
        val oldFlush = drainPending()
        resetSession(newMeta?.takeIf { it.mediaId.isNotBlank() })
        return oldFlush
    }

    private fun settleActiveSegment(nowElapsedMs: Long) {
        val start = segmentStartElapsedMs ?: return
        val rawElapsedMs = (nowElapsedMs - start).coerceAtLeast(0L)
        if (rawElapsedMs <= 0L) return
        val totalMs = (remainderMs + rawElapsedMs).coerceAtLeast(0L)
        val rawSeconds = totalMs / 1000L
        val cappedSeconds = rawSeconds.coerceIn(0L, maxSegmentDeltaSec)
        remainderMs = if (rawSeconds > maxSegmentDeltaSec) {
            0L
        } else {
            totalMs % 1000L
        }
        if (cappedSeconds > 0L) {
            pendingSeconds += cappedSeconds
            sessionSeconds += cappedSeconds
            if (!playCountRecorded && sessionSeconds >= minPlayCountSeconds) {
                playCountRecorded = true
                pendingNewPlay = true
            }
        }
    }

    private fun resetSession(next: ListeningTrackMeta?) {
        activeMeta = next
        segmentStartElapsedMs = null
        remainderMs = 0L
        pendingSeconds = 0L
        sessionSeconds = 0L
        playCountRecorded = false
        pendingNewPlay = false
    }

    private fun drainPending(): ListeningFlushPayload? {
        val meta = activeMeta ?: return null
        val delta = pendingSeconds
        val newPlay = pendingNewPlay
        if (delta <= 0L && !newPlay) return null
        pendingSeconds = 0L
        pendingNewPlay = false
        return ListeningFlushPayload(
            mediaId = meta.mediaId,
            title = meta.title,
            artist = meta.artist,
            coverUrl = meta.coverUrl,
            sourceType = meta.sourceType,
            deltaSec = delta,
            isNewSession = newPlay
        )
    }
}
