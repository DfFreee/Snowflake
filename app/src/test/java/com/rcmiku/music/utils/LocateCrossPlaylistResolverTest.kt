package com.rcmiku.music.utils

import com.rcmiku.music.constants.MediaSessionConstants
import org.junit.Assert.assertEquals
import org.junit.Test

class LocateCrossPlaylistResolverTest {

    @Test
    fun `local track offers jump to LocalMusic`() {
        assertEquals(
            LocateJumpTarget.LocalMusic,
            LocateCrossPlaylistResolver.resolveTarget(
                currentRawMediaId = "local:42",
                currentPlaylistId = 100L,
                sourceId = 0L,
                sourceName = MediaSessionConstants.SOURCE_LOCAL
            )
        )
    }

    @Test
    fun `track from another playlist offers jump to that playlist`() {
        assertEquals(
            LocateJumpTarget.Playlist(999L),
            LocateCrossPlaylistResolver.resolveTarget(
                currentRawMediaId = "123456",
                currentPlaylistId = 100L,
                sourceId = 999L,
                sourceName = MediaSessionConstants.SOURCE_LIST
            )
        )
    }

    @Test
    fun `same playlist, radio, intelligence, or no source return None`() {
        assertEquals(
            LocateJumpTarget.None,
            LocateCrossPlaylistResolver.resolveTarget("123", 100L, 100L, MediaSessionConstants.SOURCE_LIST)
        )
        assertEquals(
            LocateJumpTarget.None,
            LocateCrossPlaylistResolver.resolveTarget("123", 100L, 555L, MediaSessionConstants.SOURCE_RADIO)
        )
        assertEquals(
            LocateJumpTarget.None,
            LocateCrossPlaylistResolver.resolveTarget("123", 100L, 555L, MediaSessionConstants.SOURCE_INTELLIGENCE)
        )
        assertEquals(
            LocateJumpTarget.None,
            LocateCrossPlaylistResolver.resolveTarget("123", 100L, 0L, MediaSessionConstants.SOURCE_LIST)
        )
    }
}
