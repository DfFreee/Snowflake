package com.rcmiku.music.data

import com.rcmiku.ncmapi.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DislikedTrackFilterTest {

    private val sampleSongs = listOf(
        Song(id = 101L, name = "Alpha"),
        Song(id = 202L, name = "Beta"),
        Song(id = 303L, name = "Gamma")
    )

    @Test
    fun addRemoveAndUndoOperateCorrectly() {
        val trackA = DislikedTrack(songId = 202L, title = "Beta", artist = "ArtistB", timestamp = 1000L)
        val trackB = DislikedTrack(songId = 303L, title = "Gamma", artist = "ArtistC", timestamp = 2000L)

        var list = DislikedTrackFilter.addTrack(emptyList(), trackA)
        list = DislikedTrackFilter.addTrack(list, trackB)
        // Re-adding same songId deduplicates and moves to front
        list = DislikedTrackFilter.addTrack(list, trackA.copy(timestamp = 3000L))
        assertEquals(listOf(202L, 303L), list.map { it.songId })
        assertEquals(3000L, list.first().timestamp)

        // Undo removes songId cleanly
        list = DislikedTrackFilter.removeTrack(list, 202L)
        assertEquals(listOf(303L), list.map { it.songId })
    }

    @Test
    fun filterSongsRemovesBlacklistedTracksFromRecommendations() {
        val blocked = setOf(202L)
        val filtered = DislikedTrackFilter.filterSongs(sampleSongs, blocked)
        assertEquals(listOf(101L, 303L), filtered.map { it.id })

        // Restoring via undo brings track back
        val restored = DislikedTrackFilter.filterSongs(sampleSongs, emptySet())
        assertEquals(3, restored.size)
        assertTrue(restored.any { it.id == 202L })
    }

    @Test
    fun ignoresInvalidNonPositiveSongIds() {
        val list = DislikedTrackFilter.addTrack(
            emptyList(),
            DislikedTrack(songId = 0L, title = "Invalid", artist = "None")
        )
        assertTrue(list.isEmpty())
    }
}
