package com.rcmiku.music.utils

import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.ncmapi.model.Song

enum class TrackSortMode(val label: String) {
    DEFAULT("默认顺序"),
    TITLE_ASC("按歌名 A-Z"),
    ARTIST_ASC("按歌手 A-Z")
}

sealed interface LikedPlaylistEntry {
    val stableKey: String
    val sortTitle: String
    val sortArtist: String

    data class Netease(
        val song: Song,
        val addedAtMs: Long,
        val originalIndex: Int
    ) : LikedPlaylistEntry {
        override val stableKey: String get() = "pl_${song.id}_$originalIndex"
        override val sortTitle: String get() = song.name
        override val sortArtist: String get() = song.ar.firstOrNull()?.name.orEmpty()
    }

    data class Bili(
        val track: BiliFavoriteTrack
    ) : LikedPlaylistEntry {
        override val stableKey: String get() = "bili_fav_${track.favoriteKey}"
        override val sortTitle: String get() = track.title
        override val sortArtist: String get() = track.author
    }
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

    /**
     * Merges NetEase liked songs and Bilibili favorite tracks into a single chronological list.
     *
     * - When [sortMode] is [TrackSortMode.DEFAULT]:
     *   - Uses real NetEase `trackIds.at` timestamps when available, safely interpolating missing
     *     entries from neighboring known timestamps so older songs never jump ahead of today's tracks.
     *   - If the entire NetEase playlist lacks timestamps, preserves NetEase API order first and
     *     appends Bilibili favorites sorted descending by `addedAtMs` rather than forcibly pinning
     *     Bilibili tracks above everything.
     * - When [sortMode] is `TITLE_ASC` / `ARTIST_ASC`: sorts the unified merged list together.
     */
    fun mergeAndSortLikedEntries(
        songs: List<Song>,
        trackAddedAtMap: Map<Long, Long>,
        biliFavorites: List<BiliFavoriteTrack>,
        query: String,
        sortMode: TrackSortMode
    ): List<LikedPlaylistEntry> {
        val resolvedTimestamps = resolveNeteaseTimestamps(songs, trackAddedAtMap)
        val hasAnyNeteaseTimestamp = resolvedTimestamps.any { it > 0L }

        val neteaseEntries = songs.mapIndexed { index, song ->
            LikedPlaylistEntry.Netease(
                song = song,
                addedAtMs = resolvedTimestamps[index],
                originalIndex = index
            )
        }
        val biliEntries = biliFavorites.map { LikedPlaylistEntry.Bili(it) }

        val mergedDefault: List<LikedPlaylistEntry> = if (hasAnyNeteaseTimestamp) {
            val tagged = buildList(neteaseEntries.size + biliEntries.size) {
                neteaseEntries.forEach { add(Triple(it, it.addedAtMs, it.originalIndex)) }
                biliEntries.forEachIndexed { idx, entry ->
                    add(Triple(entry, entry.track.addedAtMs.coerceAtLeast(0L), songs.size + idx))
                }
            }
            tagged.sortedWith(
                compareByDescending<Triple<LikedPlaylistEntry, Long, Int>> { it.second }
                    .thenBy { it.third }
            ).map { it.first }
        } else {
            neteaseEntries + biliEntries.sortedByDescending { it.track.addedAtMs }
        }

        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            mergedDefault
        } else {
            mergedDefault.filter { entry ->
                when (entry) {
                    is LikedPlaylistEntry.Netease -> {
                        entry.song.name.lowercase().contains(q) ||
                            entry.song.ar.any { it.name.lowercase().contains(q) } ||
                            entry.song.al.name.lowercase().contains(q)
                    }
                    is LikedPlaylistEntry.Bili -> {
                        entry.track.title.lowercase().contains(q) ||
                            entry.track.author.lowercase().contains(q)
                    }
                }
            }
        }

        return when (sortMode) {
            TrackSortMode.DEFAULT -> filtered
            TrackSortMode.TITLE_ASC -> filtered.sortedBy { it.sortTitle.lowercase() }
            TrackSortMode.ARTIST_ASC -> filtered.sortedBy { it.sortArtist.lowercase() }
        }
    }

    private fun resolveNeteaseTimestamps(
        songs: List<Song>,
        trackAddedAtMap: Map<Long, Long>
    ): LongArray {
        val result = LongArray(songs.size) { idx ->
            trackAddedAtMap[songs[idx].id]?.takeIf { it > 0L } ?: 0L
        }
        if (result.none { it > 0L }) return result

        // Forward-fill missing timestamps using the previous known track's timestamp (-1ms to keep order)
        for (i in 1 until result.size) {
            if (result[i] == 0L && result[i - 1] > 1L) {
                result[i] = result[i - 1] - 1L
            }
        }
        // Backward-fill any leading missing timestamps using the next known track (+1ms to keep order)
        for (i in result.size - 2 downTo 0) {
            if (result[i] == 0L && result[i + 1] > 0L) {
                result[i] = result[i + 1] + 1L
            }
        }
        return result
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
