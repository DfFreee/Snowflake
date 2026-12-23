package com.rcmiku.music.viewModel

enum class LyricEmptyUiState {
    HIDDEN,
    BLANK_LOADING,
    LOADING_HINT,
    EMPTY
}

/**
 * Pure JVM-testable state policy preventing "No lyrics" / import buttons from flashing
 * while a track's lyrics are still loading.
 */
object LyricEmptyUiStatePolicy {
    const val BLANK_WINDOW_MS = 350L
    const val LOADING_TIMEOUT_MS = 2_500L

    fun resolve(
        isLoading: Boolean,
        elapsedMs: Long,
        hasLyrics: Boolean
    ): LyricEmptyUiState = when {
        hasLyrics -> LyricEmptyUiState.HIDDEN
        !isLoading -> LyricEmptyUiState.EMPTY
        elapsedMs < BLANK_WINDOW_MS -> LyricEmptyUiState.BLANK_LOADING
        elapsedMs < LOADING_TIMEOUT_MS -> LyricEmptyUiState.LOADING_HINT
        else -> LyricEmptyUiState.EMPTY
    }
}
