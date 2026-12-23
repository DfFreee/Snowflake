package com.rcmiku.music.utils

import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class LikedPlaylistMergeSortTest {

    private fun song(id: Long, name: String, artist: String) = Song(
        id = id,
        name = name,
        ar = listOf(Artist(id = id, name = artist))
    )

    private fun bili(bvid: String, title: String, author: String, addedAtMs: Long) = BiliFavoriteTrack(
        bvid = bvid,
        title = title,
        author = author,
        coverUrl = "",
        durationSec = 180,
        addedAtMs = addedAtMs
    )

    @Test
    fun interleavesNeteaseAndBiliByRealFavoriteTimestampDescending() {
        val songs = listOf(
            song(1L, "Newest NCM", "Artist A"),
            song(2L, "Middle NCM", "Artist C"),
            song(3L, "Oldest NCM", "Artist B")
        )
        val atMap = mapOf(
            1L to 4000L,
            2L to 2000L,
            3L to 1000L
        )
        val biliFavs = listOf(
            bili("BV1", "Bili Between 1 and 2", "UP X", addedAtMs = 3000L),
            bili("BV2", "Bili Between 2 and 3", "UP Y", addedAtMs = 1500L)
        )

        val merged = TrackFilterAndSort.mergeAndSortLikedEntries(
            songs = songs,
            trackAddedAtMap = atMap,
            biliFavorites = biliFavs,
            query = "",
            sortMode = TrackSortMode.DEFAULT
        )

        assertEquals(
            listOf("Newest NCM", "Bili Between 1 and 2", "Middle NCM", "Bili Between 2 and 3", "Oldest NCM"),
            merged.map { it.sortTitle }
        )
    }

    @Test
    fun interpolatesMissingNeteaseTimestampWithoutJumpingAheadOfToday() {
        val songs = listOf(
            song(1L, "Today NCM", "A"),
            song(2L, "Missing At NCM", "B"),
            song(3L, "Older NCM", "C")
        )
        val atMap = mapOf(
            1L to 5000L,
            3L to 1000L
        )
        val biliFavs = listOf(
            bili("BV9", "Very Recent Bili", "UP", addedAtMs = 6000L)
        )

        val merged = TrackFilterAndSort.mergeAndSortLikedEntries(
            songs = songs,
            trackAddedAtMap = atMap,
            biliFavorites = biliFavs,
            query = "",
            sortMode = TrackSortMode.DEFAULT
        )

        assertEquals(
            listOf("Very Recent Bili", "Today NCM", "Missing At NCM", "Older NCM"),
            merged.map { it.sortTitle }
        )
    }

    @Test
    fun avoidsPinningBiliAboveNeteaseWhenPlaylistHasNoTimestamps() {
        val songs = listOf(
            song(1L, "NCM First", "A"),
            song(2L, "NCM Second", "B")
        )
        val biliFavs = listOf(
            bili("BV1", "Bili Old", "UP", addedAtMs = 100L),
            bili("BV2", "Bili New", "UP", addedAtMs = 500L)
        )

        val merged = TrackFilterAndSort.mergeAndSortLikedEntries(
            songs = songs,
            trackAddedAtMap = emptyMap(),
            biliFavorites = biliFavs,
            query = "",
            sortMode = TrackSortMode.DEFAULT
        )

        assertEquals(
            listOf("NCM First", "NCM Second", "Bili New", "Bili Old"),
            merged.map { it.sortTitle }
        )
    }

    @Test
    fun filtersAndSortsUnifiedListAcrossSources() {
        val songs = listOf(
            song(1L, "Alpha Rain", "Zed"),
            song(2L, "Charlie Snow", "Amy")
        )
        val biliFavs = listOf(
            bili("BV1", "Bravo Rain", "Mike", addedAtMs = 2000L)
        )

        val filtered = TrackFilterAndSort.mergeAndSortLikedEntries(
            songs = songs,
            trackAddedAtMap = mapOf(1L to 3000L, 2L to 1000L),
            biliFavorites = biliFavs,
            query = "rain",
            sortMode = TrackSortMode.TITLE_ASC
        )
        assertEquals(listOf("Alpha Rain", "Bravo Rain"), filtered.map { it.sortTitle })

        val byArtist = TrackFilterAndSort.mergeAndSortLikedEntries(
            songs = songs,
            trackAddedAtMap = mapOf(1L to 3000L, 2L to 1000L),
            biliFavorites = biliFavs,
            query = "",
            sortMode = TrackSortMode.ARTIST_ASC
        )
        assertEquals(listOf("Charlie Snow", "Bravo Rain", "Alpha Rain"), byArtist.map { it.sortTitle })
    }
}
