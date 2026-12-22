package com.rcmiku.music.ui.components

import com.rcmiku.music.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricSeekOffsetTest {

    @Test
    fun computesAlignedSeekPositionForPositiveNegativeAndBoundaryOffsets() {
        assertEquals(10_000L, computeLyricSeekPositionMs(lineTimeMs = 10_000L, offsetMs = 0L))
        assertEquals(9_500L, computeLyricSeekPositionMs(lineTimeMs = 10_000L, offsetMs = 500L))
        assertEquals(10_500L, computeLyricSeekPositionMs(lineTimeMs = 10_000L, offsetMs = -500L))
        assertEquals(0L, computeLyricSeekPositionMs(lineTimeMs = 300L, offsetMs = 1_000L))
        assertEquals(0L, computeLyricSeekPositionMs(lineTimeMs = 0L, offsetMs = 500L))
    }

    @Test
    fun extractsReleaseTagFromGitHubRedirectLocation() {
        assertEquals(
            "v1.3.2",
            AppUpdateManager.extractTagFromRedirectLocation(
                "https://github.com/DfFreee/Snowflake/releases/tag/v1.3.2"
            )
        )
        assertNull(AppUpdateManager.extractTagFromRedirectLocation("https://github.com/DfFreee/Snowflake/releases"))
        assertNull(AppUpdateManager.extractTagFromRedirectLocation(null))
    }
}
