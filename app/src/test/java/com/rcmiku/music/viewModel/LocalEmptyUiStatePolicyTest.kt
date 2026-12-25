package com.rcmiku.music.viewModel

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalEmptyUiStatePolicyTest {

    @Test
    fun hasTracks_alwaysHidesEmptyPlaceholder() {
        assertEquals(
            LocalEmptyUiState.HIDDEN,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = false,
                isScanning = true,
                elapsedMs = 1000L,
                hasTracks = true
            )
        )
        assertEquals(
            LocalEmptyUiState.HIDDEN,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = true,
                isScanning = false,
                elapsedMs = 0L,
                hasTracks = true
            )
        )
    }

    @Test
    fun beforeInitialScanCompletes_staysBlankThenShowsSpinner() {
        assertEquals(
            LocalEmptyUiState.BLANK_LOADING,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = false,
                isScanning = false,
                elapsedMs = 0L,
                hasTracks = false
            )
        )
        assertEquals(
            LocalEmptyUiState.BLANK_LOADING,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = false,
                isScanning = true,
                elapsedMs = 349L,
                hasTracks = false
            )
        )
        assertEquals(
            LocalEmptyUiState.LOADING_SPINNER,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = false,
                isScanning = true,
                elapsedMs = 350L,
                hasTracks = false
            )
        )
    }

    @Test
    fun scanCompletedWithNoTracks_showsEmptyState() {
        assertEquals(
            LocalEmptyUiState.EMPTY,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = true,
                isScanning = false,
                elapsedMs = 0L,
                hasTracks = false
            )
        )
    }

    @Test
    fun rescanWithNoTracks_usesBlankWindowBeforeSpinner() {
        assertEquals(
            LocalEmptyUiState.BLANK_LOADING,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = true,
                isScanning = true,
                elapsedMs = 120L,
                hasTracks = false
            )
        )
        assertEquals(
            LocalEmptyUiState.LOADING_SPINNER,
            LocalEmptyUiStatePolicy.resolve(
                hasCompletedInitialScan = true,
                isScanning = true,
                elapsedMs = 500L,
                hasTracks = false
            )
        )
    }
}
