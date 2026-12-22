package com.rcmiku.music.data

import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DislikedArtistFilterTest {

    private fun song(id: Long, title: String, vararg artists: Pair<Long, String>): Song =
        Song(
            id = id,
            name = title,
            ar = artists.map { (aid, name) -> Artist(id = aid, name = name) }
        )

    @Test
    fun filterSongs_excludesBothBlockedSongIdsAndBlockedArtistIds() {
        val songs = listOf(
            song(1L, "Keep Me", 10L to "Alpha"),
            song(2L, "Blocked Song", 10L to "Alpha"),
            song(3L, "Blocked Artist Solo", 20L to "Beta"),
            song(4L, "Collab With Blocked", 10L to "Alpha", 20L to "Beta"),
            song(5L, "Zero Id Artist", 0L to "Unknown")
        )

        val result = DislikedTrackFilter.filterSongs(
            songs = songs,
            dislikedIds = setOf(2L),
            dislikedArtistIds = setOf(20L, 0L)
        )

        assertEquals(listOf(1L, 5L), result.map { it.id })
    }

    @Test
    fun addRemoveAndBatchRemoveArtists_behaveDeterministically() {
        val a1 = DislikedArtist(artistId = 100L, artistName = "Alice", timestamp = 1000L)
        val a2 = DislikedArtist(artistId = 200L, artistName = "Bob", timestamp = 2000L)
        val a3 = DislikedArtist(artistId = 300L, artistName = "Charlie", timestamp = 3000L)
        val invalid = DislikedArtist(artistId = 0L, artistName = "Invalid", timestamp = 4000L)

        var list = emptyList<DislikedArtist>()
        list = DislikedTrackFilter.addArtist(list, a1)
        list = DislikedTrackFilter.addArtist(list, a2)
        list = DislikedTrackFilter.addArtist(list, a3)
        list = DislikedTrackFilter.addArtist(list, invalid)
        assertEquals(listOf(300L, 200L, 100L), list.map { it.artistId })

        // Re-adding existing artist moves it to the front without duplicates
        val a1Updated = a1.copy(timestamp = 5000L)
        list = DislikedTrackFilter.addArtist(list, a1Updated)
        assertEquals(listOf(100L, 300L, 200L), list.map { it.artistId })

        list = DislikedTrackFilter.removeArtist(list, 300L)
        assertEquals(listOf(100L, 200L), list.map { it.artistId })

        list = DislikedTrackFilter.removeArtists(list, setOf(100L, 200L))
        assertTrue(list.isEmpty())
    }

    @Test
    fun filterAndSortArtists_supportsSearchAndBothSortOrders() {
        val artists = listOf(
            DislikedArtist(1L, "Zeta", timestamp = 300L),
            DislikedArtist(2L, "alpha", timestamp = 100L),
            DislikedArtist(3L, "Beta Band", timestamp = 200L)
        )

        assertEquals(
            listOf(1L, 3L, 2L),
            DislikedTrackFilter.filterAndSortArtists(artists, "", DislikedTrackSortOrder.RECENT).map { it.artistId }
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            DislikedTrackFilter.filterAndSortArtists(artists, "", DislikedTrackSortOrder.TITLE).map { it.artistId }
        )
        assertEquals(
            listOf(3L),
            DislikedTrackFilter.filterAndSortArtists(artists, "band", DislikedTrackSortOrder.RECENT).map { it.artistId }
        )
    }
}
