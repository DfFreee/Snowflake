package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliAudioMatcherTest {

    @Test
    fun stripsHtmlTagsAndEntitiesAndParsesDurations() {
        assertEquals(
            "Snowfall - Winter Mix",
            BiliAudioMatcher.stripHtmlTags("<em class=\"keyword\">Snowfall</em> &amp; Winter Mix".replace("&amp;", "-"))
        )
        assertEquals(
            "晴天 周杰伦",
            BiliAudioMatcher.stripHtmlTags("<em class=\"keyword\">晴天</em>  周杰伦 ")
        )
        assertEquals(269, BiliAudioMatcher.parseDurationSeconds("4:29"))
        assertEquals(3665, BiliAudioMatcher.parseDurationSeconds("1:01:05"))
        assertEquals(180, BiliAudioMatcher.parseDurationSeconds("180"))
        assertEquals(0, BiliAudioMatcher.parseDurationSeconds(""))
    }

    @Test
    fun ranksExactDurationAndArtistMatchFirstAndFiltersLongOrShortVideos() {
        val raw = listOf(
            BiliRawSearchItem(
                bvid = "BV1short",
                title = "晴天 周杰伦 高潮片段",
                author = "短视频",
                duration = "0:22"
            ),
            BiliRawSearchItem(
                bvid = "BV1long",
                title = "晴天 周杰伦 乐理深度解说 20分钟",
                author = "乐评人",
                duration = "12:00"
            ),
            BiliRawSearchItem(
                bvid = "BV1cover",
                title = "晴天 吉他弹唱翻唱",
                author = "某UP",
                duration = "4:30"
            ),
            BiliRawSearchItem(
                bvid = "BV1best",
                title = "<em class=\"keyword\">晴天</em> - 周杰伦 官方无损音质",
                author = "音乐馆",
                pic = "//i0.hdslb.com/bfs/archive/best.jpg",
                duration = "4:29"
            ),
            BiliRawSearchItem(
                bvid = "BV1ok",
                title = "晴天 周杰伦",
                author = "云听",
                duration = "4:35"
            ),
            BiliRawSearchItem(
                bvid = "BV1dj",
                title = "晴天 DJ Remix 版",
                author = "电音",
                duration = "4:29"
            ),
            BiliRawSearchItem(
                bvid = "BV1alt",
                title = "周杰伦 晴天",
                author = "怀旧金曲",
                duration = "4:26"
            ),
            BiliRawSearchItem(
                bvid = "BV1extra",
                title = "晴天 现场版",
                author = "演唱会",
                duration = "4:45"
            )
        )

        val ranked = BiliAudioMatcher.rankCandidates(
            songTitle = "晴天",
            artistName = "周杰伦",
            targetDurationSec = 269,
            rawItems = raw,
            maxResults = 5
        )

        assertEquals(5, ranked.size)
        assertEquals("BV1best", ranked.first().bvid)
        assertEquals("晴天 - 周杰伦 官方无损音质", ranked.first().title)
        assertEquals("https://i0.hdslb.com/bfs/archive/best.jpg", ranked.first().coverUrl)
        assertFalse(ranked.any { it.bvid == "BV1short" })
        assertFalse(ranked.any { it.bvid == "BV1long" })
        assertTrue(ranked.first().score > ranked.last().score)
    }
}
