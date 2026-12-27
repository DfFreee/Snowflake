package com.rcmiku.music.playback

import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliPagesParserTest {

    @Test
    fun parsesMultiPartPagelistAndViewJsonSortedByPage() {
        val pagelistJson = """
            {
              "code": 0,
              "data": [
                {"cid": 2002, "page": 2, "part": "下半首 &amp; 尾声", "duration": 176},
                {"cid": 1001, "page": 1, "part": "上半首", "duration": 189},
                {"cid": 0, "page": 3, "part": "无效分P", "duration": 10}
              ]
            }
        """.trimIndent()
        val pages = BiliAudioFallbackClient.parsePagesFromPagelistJson(pagelistJson)
        assertEquals(2, pages.size)
        assertEquals(BiliVideoPage(1, 1001L, "上半首", 189), pages[0])
        assertEquals(BiliVideoPage(2, 2002L, "下半首 & 尾声", 176), pages[1])
        assertEquals(1001L, BiliAudioFallbackClient.parseCidFromPagelistJson(pagelistJson))

        val viewJson = """
            {
              "code": 0,
              "data": {
                "bvid": "BV1tCGjz3E98",
                "cid": 1001,
                "pages": [
                  {"cid": 1001, "page": 1, "part": "", "duration": 189},
                  {"cid": 2002, "page": 2, "part": "Part 2", "duration": 176}
                ]
              }
            }
        """.trimIndent()
        val viewPages = BiliAudioFallbackClient.parsePagesFromViewJson(viewJson)
        assertEquals(2, viewPages.size)
        assertEquals("P1", viewPages[0].part)
        assertEquals(2002L, viewPages[1].cid)
    }

    @Test
    fun togglesAndDedupesPerPartFavoritesIndependently() {
        val p1 = BiliFavoriteTrack(
            bvid = "BV1tCGjz3E98",
            title = "P1 上半首",
            author = "谎言鱼",
            durationSec = 189,
            addedAtMs = 100L,
            cid = 1001L,
            pageIndex = 1,
            partTitle = "上半首",
            totalPages = 2
        )
        val p2 = p1.copy(
            title = "P2 下半首",
            durationSec = 176,
            addedAtMs = 200L,
            cid = 2002L,
            pageIndex = 2,
            partTitle = "下半首"
        )
        val (withP1, added1) = BiliFavoriteStore.toggleInList(emptyList(), p1)
        assertTrue(added1)
        val (withBoth, added2) = BiliFavoriteStore.toggleInList(withP1, p2)
        assertTrue(added2)
        assertEquals(2, withBoth.size)
        assertEquals(p2.favoriteKey, withBoth[0].favoriteKey)
        assertEquals(p1.favoriteKey, withBoth[1].favoriteKey)

        // Removing P1 keeps P2 untouched
        val (onlyP2, addedAgain) = BiliFavoriteStore.toggleInList(withBoth, p1)
        assertFalse(addedAgain)
        assertEquals(1, onlyP2.size)
        assertEquals(2002L, onlyP2[0].cid)
    }
}
