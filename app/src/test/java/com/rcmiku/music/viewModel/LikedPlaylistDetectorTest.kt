package com.rcmiku.music.viewModel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LikedPlaylistDetectorTest {

    @Test
    fun detectsLikedPlaylistViaNoCacheFlag() {
        assertTrue(
            isLikedMusicPlaylist(
                noCache = true,
                specialType = 0,
                creatorUserId = 99L,
                currentUserId = 1L,
                playlistName = "普通歌单"
            )
        )
    }

    @Test
    fun detectsLikedPlaylistViaSpecialTypeFive() {
        assertTrue(
            isLikedMusicPlaylist(
                noCache = false,
                specialType = 5,
                creatorUserId = 99L,
                currentUserId = 1L,
                playlistName = "Favorites"
            )
        )
    }

    @Test
    fun detectsLikedPlaylistViaOwnerAndNameSuffix() {
        assertTrue(
            isLikedMusicPlaylist(
                noCache = false,
                specialType = 0,
                creatorUserId = 12345L,
                currentUserId = 12345L,
                playlistName = "氦基米喜欢的音乐"
            )
        )
    }

    @Test
    fun rejectsNonLikedPlaylistsAndOtherUsersLikedPlaylist() {
        // Another user's "喜欢的音乐" without specialType == 5
        assertFalse(
            isLikedMusicPlaylist(
                noCache = false,
                specialType = 0,
                creatorUserId = 67890L,
                currentUserId = 12345L,
                playlistName = "别人喜欢的音乐"
            )
        )
        // Logged-out user (currentUserId == 0)
        assertFalse(
            isLikedMusicPlaylist(
                noCache = false,
                specialType = 0,
                creatorUserId = 0L,
                currentUserId = 0L,
                playlistName = "喜欢的音乐"
            )
        )
        // Regular user-created playlist
        assertFalse(
            isLikedMusicPlaylist(
                noCache = false,
                specialType = 0,
                creatorUserId = 12345L,
                currentUserId = 12345L,
                playlistName = "深夜学习纯音乐"
            )
        )
    }
}
