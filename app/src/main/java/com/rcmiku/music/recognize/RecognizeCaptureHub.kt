package com.rcmiku.music.recognize

import com.rcmiku.ncmapi.api.recognize.AudioMatchCandidate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

enum class RecognizeSourceMode {
    MIC,
    INTERNAL
}

sealed interface RecognizeUiState {
    data object Idle : RecognizeUiState
    data class Listening(
        val mode: RecognizeSourceMode,
        val elapsedSeconds: Float,
        val rmsLevel: Float,
        val currentAttempt: Int = 0,
        val statusText: String = "正在聆听…"
    ) : RecognizeUiState

    data class Matched(
        val mode: RecognizeSourceMode,
        val candidates: List<AudioMatchCandidate>
    ) : RecognizeUiState

    data class NoMatch(
        val mode: RecognizeSourceMode,
        val message: String
    ) : RecognizeUiState

    data class Error(
        val mode: RecognizeSourceMode,
        val message: String
    ) : RecognizeUiState
}

object RecognizeStateGuard {
    const val MAX_CANDIDATES = 5

    fun canEmitListening(stopping: Boolean, terminalReached: Boolean): Boolean =
        !stopping && !terminalReached

    fun deduplicateTopCandidates(
        candidates: List<AudioMatchCandidate>,
        limit: Int = MAX_CANDIDATES
    ): List<AudioMatchCandidate> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val seen = LinkedHashSet<Long>()
        val result = ArrayList<AudioMatchCandidate>(minOf(candidates.size, limit))
        for (item in candidates) {
            if (seen.add(item.song.id)) {
                result.add(item)
                if (result.size >= limit) break
            }
        }
        return result
    }
}

object RecognizeCaptureHub {
    private val _state = MutableStateFlow<RecognizeUiState>(RecognizeUiState.Idle)
    val state: StateFlow<RecognizeUiState> = _state.asStateFlow()

    fun update(newState: RecognizeUiState) {
        _state.value = newState
    }

    fun reset() {
        _state.value = RecognizeUiState.Idle
    }

    fun computeNormalizedRms(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until count) {
            val normalized = samples[i] / 32768.0
            sumSq += normalized * normalized
        }
        val rms = sqrt(sumSq / count).toFloat()
        // Boost quiet signals gently so ripples remain visibly responsive
        return (rms * 5.0f).coerceIn(0f, 1f)
    }
}
