package com.rcmiku.music.utils

import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackFilterAndSortTest {

    @Test
    fun filtersAndSortsNeteaseSongs() {
        val songs = listOf(
            Song(id = 1L, name = "Zulu", ar = listOf(Artist(name = "Charlie")), al = SongAlbum(name = "Sky")),
            Song(id = 2L, name = "alpha", ar = listOf(Artist(name = "Bravo")), al = SongAlbum(name = "Ocean")),
            Song(id = 3L, name = "Beta", ar = listOf(Artist(name = "Alpha")), al = SongAlbum(name = "Star"))
        )

        assertEquals(
            listOf(1L, 2L, 3L),
            TrackFilterAndSort.filterAndSortSongs(songs, "", TrackSortMode.DEFAULT).map { it.id }
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            TrackFilterAndSort.filterAndSortSongs(songs, "", TrackSortMode.TITLE_ASC).map { it.id }
        )
        assertEquals(
            listOf(3L, 2L, 1L),
            TrackFilterAndSort.filterAndSortSongs(songs, "", TrackSortMode.ARTIST_ASC).map { it.id }
        )
        assertEquals(
            listOf(2L),
            TrackFilterAndSort.filterAndSortSongs(songs, "ocean", TrackSortMode.DEFAULT).map { it.id }
        )
    }

    @Test
    fun filtersAndSortsBiliAndLocalTracks() {
        val bili = listOf(
            BiliFavoriteTrack("BV2", "Zebra Song", "UP B"),
            BiliFavoriteTrack("BV1", "Apple Song", "UP A")
        )
        assertEquals(
            listOf("BV1"),
            TrackFilterAndSort.filterAndSortBiliTracks(bili, "apple", TrackSortMode.DEFAULT).map { it.bvid }
        )
        assertEquals(
            listOf("BV1", "BV2"),
            TrackFilterAndSort.filterAndSortBiliTracks(bili, "", TrackSortMode.TITLE_ASC).map { it.bvid }
        )

        val local = listOf(
            LocalAudioTrack(1L, "Rain", "Bob", "Night", 1L, 180_000L, "content://1", "/a", "f", "/f", "flac", 10L, null),
            LocalAudioTrack(2L, "Blue", "Amy", "Day", 2L, 180_000L, "content://2", "/b", "f", "/f", "mp3", 10L, null)
        )
        assertEquals(
            listOf(2L, 1L),
            TrackFilterAndSort.filterAndSortLocalTracks(local, "", TrackSortMode.ARTIST_ASC).map { it.mediaStoreId }
        )
    }
}
