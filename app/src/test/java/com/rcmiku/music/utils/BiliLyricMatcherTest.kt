package com.rcmiku.music.utils

import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliLyricMatcherTest {

    @Test
    fun cleansNoisyBilibiliTitlesAndExtractsBookTitle() {
        assertEquals(
            "晴天",
            BiliLyricMatcher.cleanTitle("【4K Hi-Res】《晴天》官方MV 完整版 无损音质")
        )
        assertEquals(
            "夜曲 周杰伦",
            BiliLyricMatcher.cleanSearchQuery("[官方MV] 夜曲（现场纯享版）", "周杰伦")
        )
        // Generic uploader name should not pollute search query
        val query = BiliLyricMatcher.cleanSearchQuery("【双语字幕】Lemon (Live)", "柠檬音乐搬运频道")
        assertTrue(query.contains("Lemon"))
        assertTrue(!query.contains("搬运"))

        // Empty or punctuation-only title safely returns empty
        assertEquals("", BiliLyricMatcher.cleanTitle("【】 [ ] — ..."))
        assertEquals("", BiliLyricMatcher.cleanSearchQuery("   ", "UP"))
    }

    @Test
    fun picksBestNeteaseSongByTitleArtistAndDuration() {
        val wrongDuration = Song(
            id = 1L,
            name = "晴天",
            ar = listOf(Artist(name = "周杰伦")),
            dt = 60_000L
        )
        val instrumental = Song(
            id = 2L,
            name = "晴天 (伴奏)",
            ar = listOf(Artist(name = "周杰伦")),
            dt = 269_000L
        )
        val exactMatch = Song(
            id = 3L,
            name = "晴天",
            ar = listOf(Artist(name = "周杰伦")),
            dt = 269_000L
        )
        val best = BiliLyricMatcher.pickBestSongMatch(
            cleanedTitle = "晴天",
            rawAuthor = "周杰伦",
            targetDurationSec = 270,
            candidates = listOf(wrongDuration, instrumental, exactMatch)
        )
        assertEquals(3L, best?.id)
        assertNull(BiliLyricMatcher.pickBestSongMatch("晴天", "周杰伦", 270, emptyList()))
    }
}
