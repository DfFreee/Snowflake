package com.rcmiku.music.utils

import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.ncmapi.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class LocateTrackIndexResolverTest {

    @Test
    fun `finds online song index inside regular playlist`() {
        val songs = listOf(Song(id = 101L), Song(id = 202L), Song(id = 303L))
        assertEquals(1, LocateTrackIndexResolver.findInSongs(songs, 202L))
        assertEquals(-1, LocateTrackIndexResolver.findInSongs(songs, 999L))
        assertEquals(-1, LocateTrackIndexResolver.findInSongs(songs, null))
    }

    @Test
    fun `finds netease and bilibili tracks in merged liked list`() {
        val entries = listOf(
            LikedPlaylistEntry.Netease(song = Song(id = 11L), addedAtMs = 300L, originalIndex = 0),
            LikedPlaylistEntry.Bili(
                track = BiliFavoriteTrack(bvid = "BV1xx411c7mD", title = "Demo", author = "UP", coverUrl = "")
            ),
            LikedPlaylistEntry.Netease(song = Song(id = 22L), addedAtMs = 100L, originalIndex = 1)
        )
        assertEquals(0, LocateTrackIndexResolver.findInLikedEntries(entries, 11L, "11"))
        assertEquals(
            1,
            LocateTrackIndexResolver.findInLikedEntries(entries, null, BiliMediaId.fromBvid("BV1xx411c7mD"))
        )
        assertEquals(2, LocateTrackIndexResolver.findInLikedEntries(entries, 22L, "22"))
        assertEquals(-1, LocateTrackIndexResolver.findInLikedEntries(entries, null, "local:123"))
    }

    @Test
    fun `finds local track by prefixed mediaId`() {
        val tracks = listOf(
            LocalAudioTrack(
                mediaStoreId = 10L, title = "A", artist = "", album = "", albumId = 0L,
                durationMs = 1000L, contentUri = "", filePath = "", folderName = "", folderPath = "",
                format = "FLAC", sizeBytes = 1L, albumArtUri = null
            ),
            LocalAudioTrack(
                mediaStoreId = 20L, title = "B", artist = "", album = "", albumId = 0L,
                durationMs = 1000L, contentUri = "", filePath = "", folderName = "", folderPath = "",
                format = "MP3", sizeBytes = 1L, albumArtUri = null
            )
        )
        assertEquals(1, LocateTrackIndexResolver.findInLocalTracks(tracks, "local:20"))
        assertEquals(-1, LocateTrackIndexResolver.findInLocalTracks(tracks, "local:99"))
        assertEquals(-1, LocateTrackIndexResolver.findInLocalTracks(tracks, "20"))
    }
}
