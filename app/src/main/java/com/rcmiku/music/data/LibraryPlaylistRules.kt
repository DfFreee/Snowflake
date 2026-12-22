package com.rcmiku.music.data

import com.rcmiku.ncmapi.model.Playlist
import com.rcmiku.ncmapi.model.PlaylistV1

data class LibraryBuckets(
    val favoritePlaylist: Playlist?,
    val likedCount: Int,
    val createdPlaylists: List<Playlist>,
    val collectedPlaylists: List<Playlist>
)

object LibraryPlaylistRules {
    const val DEFAULT_USER_PLAYLIST_LIMIT = 1000
    const val QUEUE_SWIPE_THRESHOLD_FRACTION = 0.4f
    const val LYRIC_MANUAL_SCROLL_HOLD_MS = 3_000L

    fun isLikedPlaylist(playlist: Playlist, currentUserId: Long): Boolean {
        if (playlist.specialType == 5) {
            return currentUserId <= 0L || playlist.creator?.userId == currentUserId || playlist.creator == null
        }
        return currentUserId > 0L &&
            !playlist.subscribed &&
            playlist.creator?.userId == currentUserId &&
            playlist.name.endsWith("喜欢的音乐")
    }

    fun canDeletePlaylist(playlist: Playlist, currentUserId: Long): Boolean {
        if (isLikedPlaylist(playlist, currentUserId)) return false
        if (playlist.subscribed) return false
        return currentUserId > 0L && playlist.creator?.userId == currentUserId
    }

    fun validatePlaylistName(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() }

    fun resolveBuckets(
        allPlaylists: List<Playlist>,
        currentUserId: Long,
        likedTrackIds: Collection<Long>
    ): LibraryBuckets {
        val favorite = allPlaylists.firstOrNull {
            it.specialType == 5 && (currentUserId <= 0L || it.creator?.userId == currentUserId)
        } ?: allPlaylists.firstOrNull {
            currentUserId > 0L && !it.subscribed && it.creator?.userId == currentUserId && it.name.endsWith("喜欢的音乐")
        }

        val others = allPlaylists.filterNot { it.id == favorite?.id }
        val created = others.filter {
            !it.subscribed && (currentUserId <= 0L || it.creator?.userId == currentUserId)
        }
        val collected = others.filter {
            it.subscribed || (currentUserId > 0L && it.creator?.userId != currentUserId)
        }

        val effectiveLikedCount = if (likedTrackIds.isNotEmpty()) {
            likedTrackIds.distinct().size
        } else {
            favorite?.trackCount ?: 0
        }

        return LibraryBuckets(
            favoritePlaylist = favorite,
            likedCount = effectiveLikedCount,
            createdPlaylists = created,
            collectedPlaylists = collected
        )
    }

    fun filterOwnedEditablePlaylists(
        playlists: List<PlaylistV1>,
        currentUserId: Long
    ): List<PlaylistV1> = playlists.filter {
        !it.subscribed && (currentUserId <= 0L || it.creator?.userId == currentUserId)
    }
}
