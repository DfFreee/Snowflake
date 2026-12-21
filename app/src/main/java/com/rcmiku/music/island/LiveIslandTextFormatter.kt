package com.rcmiku.music.island

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.roundToInt

/**
 * Pure Kotlin formatter for Android 16 promoted notification (Live Updates)
 * short critical text and progress normalization.
 */
object LiveIslandTextFormatter {
    const val MAX_SHORT_TEXT_LEN = 7
    const val MAX_PROGRESS = 1000

    fun formatShortCriticalText(text: String, maxLen: Int = MAX_SHORT_TEXT_LEN): String {
        val cleaned = text.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return "Snow"
        if (cleaned.length <= maxLen) return cleaned
        return if (maxLen <= 1) cleaned.take(1) else cleaned.take(maxLen - 1) + "…"
    }

    fun formatPlaybackCapsule(title: String, currentLyricHint: String? = null): String {
        val source = currentLyricHint?.takeIf { it.isNotBlank() } ?: title.ifBlank { "正在播放" }
        return formatShortCriticalText(source, MAX_SHORT_TEXT_LEN)
    }

    fun formatRecognizeCapsule(elapsedSeconds: Float): String {
        val sec = elapsedSeconds.roundToInt().coerceAtLeast(0)
        return formatShortCriticalText("识曲 ${sec}s", MAX_SHORT_TEXT_LEN)
    }

    fun normalizeProgress(positionMs: Long, durationMs: Long): Int {
        if (durationMs <= 0L || positionMs <= 0L) return 0
        val ratio = (positionMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0)
        return (ratio * MAX_PROGRESS).roundToInt().coerceIn(0, MAX_PROGRESS)
    }
}

sealed interface InAppIslandEvent {
    data class TrackChanged(
        val title: String,
        val artist: String,
        val artworkUri: String?
    ) : InAppIslandEvent

    data class IntelligenceToggled(val enabled: Boolean) : InAppIslandEvent

    data class DislikedUndo(
        val songId: Long,
        val title: String
    ) : InAppIslandEvent

    data class Notice(
        val message: String,
        val actionLabel: String? = null,
        val onAction: (() -> Unit)? = null
    ) : InAppIslandEvent
}

object InAppIslandBus {
    private val _events = MutableSharedFlow<InAppIslandEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<InAppIslandEvent> = _events.asSharedFlow()

    fun emit(event: InAppIslandEvent) {
        _events.tryEmit(event)
    }
}
