package com.rcmiku.music.viewModel

enum class LocalEmptyUiState {
    HIDDEN,
    BLANK_LOADING,
    LOADING_SPINNER,
    EMPTY
}

/**
 * Pure JVM-testable state policy preventing "No local songs found" from flashing
 * during the initial frame before MediaStore scan begins or finishes.
 */
object LocalEmptyUiStatePolicy {
    const val BLANK_WINDOW_MS = 350L

    fun resolve(
        hasCompletedInitialScan: Boolean,
        isScanning: Boolean,
        elapsedMs: Long,
        hasTracks: Boolean
    ): LocalEmptyUiState = when {
        hasTracks -> LocalEmptyUiState.HIDDEN
        !hasCompletedInitialScan || isScanning -> {
            if (elapsedMs < BLANK_WINDOW_MS) {
                LocalEmptyUiState.BLANK_LOADING
            } else {
                LocalEmptyUiState.LOADING_SPINNER
            }
        }
        else -> LocalEmptyUiState.EMPTY
    }
}
