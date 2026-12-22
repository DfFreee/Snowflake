package com.rcmiku.music.data

import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.account.PlayManipulateType
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCreateDeleteApiTest {

    @Test
    fun playlistCreate_rejectsBlankNameWithoutNetworkCall() = runBlocking {
        val result = AccountApi.playlistCreate(name = "   ", isPrivate = true)
        assertTrue(result.isFailure)
    }

    @Test
    fun playlistDelete_blocksLikedMusicAndInvalidIds() = runBlocking {
        val likedBlocked = AccountApi.playlistDelete(playlistId = 12345L, isLikedPlaylist = true)
        assertTrue(likedBlocked.isFailure)
        assertTrue(likedBlocked.exceptionOrNull()?.message?.contains("我喜欢的音乐") == true)

        val invalidId = AccountApi.playlistDelete(playlistId = 0L, isLikedPlaylist = false)
        assertTrue(invalidId.isFailure)
    }

    @Test
    fun playlistManipulate_rejectsEmptySongIds() = runBlocking {
        val result = AccountApi.playlistManipulate(
            playlistId = 100L,
            songIds = listOf(0L, -1L),
            manipulateType = PlayManipulateType.ADD
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun userPlaylistRawResponse_parsesSubscribedFlagAndSpecialType() {
        val rawJson = """
            {
              "playlist": [
                {"id": 1, "name": "我喜欢的音乐", "specialType": 5, "subscribed": false, "trackCount": 120},
                {"id": 2, "name": "收集的歌单", "specialType": 0, "subscribed": true, "trackCount": 35}
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<AccountApi.UserPlaylistRawResponse>(rawJson)
        assertEquals(2, parsed.playlist.size)
        assertEquals(5, parsed.playlist[0].specialType)
        assertFalse(parsed.playlist[0].toPlaylist().subscribed)
        assertTrue(parsed.playlist[1].toPlaylist().subscribed)
    }
}
