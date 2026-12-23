package com.rcmiku.music.viewModel

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricEmptyUiStatePolicyTest {

    @Test
    fun `hasLyrics always returns hidden`() {
        assertEquals(
            LyricEmptyUiState.HIDDEN,
            LyricEmptyUiStatePolicy.resolve(isLoading = true, elapsedMs = 0L, hasLyrics = true)
        )
        assertEquals(
            LyricEmptyUiState.HIDDEN,
            LyricEmptyUiStatePolicy.resolve(isLoading = false, elapsedMs = 5_000L, hasLyrics = true)
        )
    }

    @Test
    fun `short loading window stays blank without flashing empty state`() {
        assertEquals(
            LyricEmptyUiState.BLANK_LOADING,
            LyricEmptyUiStatePolicy.resolve(isLoading = true, elapsedMs = 0L, hasLyrics = false)
        )
        assertEquals(
            LyricEmptyUiState.BLANK_LOADING,
            LyricEmptyUiStatePolicy.resolve(isLoading = true, elapsedMs = 349L, hasLyrics = false)
        )
    }

    @Test
    fun `mid loading window shows loading hint`() {
        assertEquals(
            LyricEmptyUiState.LOADING_HINT,
            LyricEmptyUiStatePolicy.resolve(isLoading = true, elapsedMs = 350L, hasLyrics = false)
        )
        assertEquals(
            LyricEmptyUiState.LOADING_HINT,
            LyricEmptyUiStatePolicy.resolve(isLoading = true, elapsedMs = 2_499L, hasLyrics = false)
        )
    }

    @Test
    fun `timeout fallback and finished empty show empty state`() {
        assertEquals(
            LyricEmptyUiState.EMPTY,
            LyricEmptyUiStatePolicy.resolve(isLoading = true, elapsedMs = 2_500L, hasLyrics = false)
        )
        assertEquals(
            LyricEmptyUiState.EMPTY,
            LyricEmptyUiStatePolicy.resolve(isLoading = false, elapsedMs = 100L, hasLyrics = false)
        )
    }
}
