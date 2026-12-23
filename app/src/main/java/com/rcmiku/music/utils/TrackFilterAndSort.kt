package com.rcmiku.music.utils

import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.ncmapi.model.Song

enum class TrackSortMode(val label: String) {
    DEFAULT("默认顺序"),
    TITLE_ASC("按歌名 A-Z"),
    ARTIST_ASC("按歌手 A-Z")
}

/**
 * Pure Kotlin in-playlist / local track search filter and sorting helpers.
 */
object TrackFilterAndSort {

    fun filterAndSortSongs(
        songs: List<Song>,
        query: String,
        sortMode: TrackSortMode
    ): List<Song> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            songs
        } else {
            songs.filter { song ->
                song.name.lowercase().contains(q) ||
                    song.ar.any { it.name.lowercase().contains(q) } ||
                    song.al.name.lowercase().contains(q)
            }
        }
        return when (sortMode) {
            TrackSortMode.DEFAULT -> filtered
            TrackSortMode.TITLE_ASC -> filtered.sortedBy { it.name.lowercase() }
            TrackSortMode.ARTIST_ASC -> filtered.sortedBy {
                it.ar.firstOrNull()?.name?.lowercase().orEmpty()
            }
        }
    }

    fun filterAndSortBiliTracks(
        tracks: List<BiliFavoriteTrack>,
        query: String,
        sortMode: TrackSortMode
    ): List<BiliFavoriteTrack> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.lowercase().contains(q) ||
                    track.author.lowercase().contains(q)
            }
        }
        return when (sortMode) {
            TrackSortMode.DEFAULT -> filtered
            TrackSortMode.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            TrackSortMode.ARTIST_ASC -> filtered.sortedBy { it.author.lowercase() }
        }
    }

    fun filterAndSortLocalTracks(
        tracks: List<LocalAudioTrack>,
        query: String,
        sortMode: TrackSortMode
    ): List<LocalAudioTrack> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.lowercase().contains(q) ||
                    track.artist.lowercase().contains(q) ||
                    track.album.lowercase().contains(q)
            }
        }
        return when (sortMode) {
            TrackSortMode.DEFAULT -> filtered
            TrackSortMode.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            TrackSortMode.ARTIST_ASC -> filtered.sortedBy { it.artist.lowercase() }
        }
    }
}
