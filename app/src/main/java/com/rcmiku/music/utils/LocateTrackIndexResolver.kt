package com.rcmiku.music.utils

import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.ncmapi.model.Song

/**
 * Pure JVM-testable helper for resolving the currently playing track's index
 * inside playlists, merged liked-music lists, and local-music lists.
 */
object LocateTrackIndexResolver {

    fun findInSongs(
        songs: List<Song>,
        currentOnlineId: Long?
    ): Int {
        if (currentOnlineId == null) return -1
        return songs.indexOfFirst { it.id == currentOnlineId }
    }

    fun findInLikedEntries(
        entries: List<LikedPlaylistEntry>,
        currentOnlineId: Long?,
        currentRawMediaId: String?
    ): Int {
        if (currentOnlineId == null && !BiliMediaId.isBili(currentRawMediaId)) return -1
        return entries.indexOfFirst { entry ->
            when (entry) {
                is LikedPlaylistEntry.Netease -> currentOnlineId != null && entry.song.id == currentOnlineId
                is LikedPlaylistEntry.Bili -> currentRawMediaId == BiliMediaId.fromBvid(entry.track.bvid)
            }
        }
    }

    fun findInLocalTracks(
        tracks: List<LocalAudioTrack>,
        currentRawMediaId: String?
    ): Int {
        if (currentRawMediaId.isNullOrBlank()) return -1
        return tracks.indexOfFirst { it.mediaId == currentRawMediaId }
    }
}
