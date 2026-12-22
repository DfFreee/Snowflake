package com.rcmiku.music.playback

import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.local.LocalMediaId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliMediaIdAndFavoriteTest {

    @Test
    fun biliMediaIdDoesNotCollideWithLocalOrNeteaseIds() {
        val biliId = BiliMediaId.fromBvid(" BV1xx411c7mD ")
        assertEquals("bili:BV1xx411c7mD", biliId)
        assertTrue(BiliMediaId.isBili(biliId))
        assertEquals("BV1xx411c7mD", BiliMediaId.parseBvid(biliId))
        assertEquals("bili://BV1xx411c7mD", BiliMediaId.fromUri("BV1xx411c7mD"))

        // Disjoint from LocalMediaId and numeric Netease IDs
        assertFalse(LocalMediaId.isLocal(biliId))
        assertNull(LocalMediaId.parseOnlineSongId(biliId))
        assertFalse(BiliMediaId.isBili("local:99"))
        assertFalse(BiliMediaId.isBili("12345678"))
        assertNull(BiliMediaId.parseBvid("12345678"))
    }

    @Test
    fun serializesDedupesAndTogglesBiliFavorites() {
        val t1 = BiliFavoriteTrack(
            bvid = "BV1aaa",
            title = "Song A",
            author = "UP A",
            coverUrl = "https://i0.hdslb.com/a.jpg",
            durationSec = 200,
            addedAtMs = 1_000L
        )
        val t1Dup = t1.copy(bvid = "bv1aaa", addedAtMs = 900L)
        val t2 = BiliFavoriteTrack(
            bvid = "BV1bbb",
            title = "Song B",
            author = "UP B",
            durationSec = 180,
            addedAtMs = 2_000L
        )

        val encoded = BiliFavoriteStore.encode(listOf(t1, t1Dup, t2))
        val decoded = BiliFavoriteStore.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals("BV1bbb", decoded[0].bvid)
        assertEquals("BV1aaa", decoded[1].bvid)

        val (removedList, likedAfterRemove) = BiliFavoriteStore.toggleInList(decoded, t1)
        assertFalse(likedAfterRemove)
        assertEquals(1, removedList.size)

        val (reAddedList, likedAfterAdd) = BiliFavoriteStore.toggleInList(removedList, t1)
        assertTrue(likedAfterAdd)
        assertEquals(2, reAddedList.size)
    }
}
