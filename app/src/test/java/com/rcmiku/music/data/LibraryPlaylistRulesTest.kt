package com.rcmiku.music.data

import com.rcmiku.ncmapi.model.Playlist
import com.rcmiku.ncmapi.model.PlaylistCreator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPlaylistRulesTest {

    private val me = PlaylistCreator(userId = 100L, nickname = "Snowflake")
    private val other = PlaylistCreator(userId = 999L, nickname = "Other")

    @Test
    fun resolveBuckets_separatesLikedCreatedAndCollectedUsingSubscribedAndLikelistIds() {
        val liked = Playlist(id = 1L, name = "我喜欢的音乐", creator = me, specialType = 5, trackCount = 10, subscribed = false)
        val created1 = Playlist(id = 2L, name = "My Chill", creator = me, trackCount = 5, subscribed = false)
        val collectedOther = Playlist(id = 3L, name = "Others Hits", creator = other, trackCount = 20, subscribed = true)
        val collectedFlagOnly = Playlist(id = 4L, name = "Subbed Flag", creator = me, trackCount = 8, subscribed = true)

        val buckets = LibraryPlaylistRules.resolveBuckets(
            allPlaylists = listOf(liked, created1, collectedOther, collectedFlagOnly),
            currentUserId = 100L,
            likedTrackIds = listOf(11L, 12L, 13L, 11L) // 3 distinct
        )

        assertEquals(1L, buckets.favoritePlaylist?.id)
        assertEquals(3, buckets.likedCount)
        assertEquals(listOf(2L), buckets.createdPlaylists.map { it.id })
        assertEquals(listOf(3L, 4L), buckets.collectedPlaylists.map { it.id })
    }

    @Test
    fun resolveBuckets_fallsBackToTrackCountWhenLikelistEmpty() {
        val liked = Playlist(id = 10L, name = "Snowflake喜欢的音乐", creator = me, specialType = 0, trackCount = 42)
        val buckets = LibraryPlaylistRules.resolveBuckets(
            allPlaylists = listOf(liked),
            currentUserId = 100L,
            likedTrackIds = emptyList()
        )
        assertEquals(10L, buckets.favoritePlaylist?.id)
        assertEquals(42, buckets.likedCount)
    }

    @Test
    fun canDeletePlaylist_blocksLikedMusicAndSubscribedAndOthers() {
        val liked = Playlist(id = 1L, name = "我喜欢的音乐", creator = me, specialType = 5)
        val likedByName = Playlist(id = 2L, name = "我喜欢的音乐", creator = me, specialType = 0)
        val owned = Playlist(id = 3L, name = "晚风", creator = me, specialType = 0, subscribed = false)
        val subscribed = Playlist(id = 4L, name = "收藏", creator = other, subscribed = true)

        assertFalse(LibraryPlaylistRules.canDeletePlaylist(liked, 100L))
        assertFalse(LibraryPlaylistRules.canDeletePlaylist(likedByName, 100L))
        assertFalse(LibraryPlaylistRules.canDeletePlaylist(subscribed, 100L))
        assertTrue(LibraryPlaylistRules.canDeletePlaylist(owned, 100L))
    }

    @Test
    fun constants_andNameValidation_matchSpec() {
        assertEquals(1000, LibraryPlaylistRules.DEFAULT_USER_PLAYLIST_LIMIT)
        assertEquals(0.4f, LibraryPlaylistRules.QUEUE_SWIPE_THRESHOLD_FRACTION, 0.001f)
        assertEquals(3_000L, LibraryPlaylistRules.LYRIC_MANUAL_SCROLL_HOLD_MS)
        assertEquals("冬日清单", LibraryPlaylistRules.validatePlaylistName("  冬日清单  "))
        assertEquals(null, LibraryPlaylistRules.validatePlaylistName("   "))
    }
}
