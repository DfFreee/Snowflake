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

    @Test
    fun cleansSlashArtistsAndTrailingAnnotationsAndBuildsQuickSearchChips() {
        assertEquals(
            "光年之外 G.E.M.邓紫棋",
            BiliAudioMatcher.buildCleanSearchKeyword("光年之外（《太空旅客》电影中文主题曲）", "G.E.M.邓紫棋")
        )
        assertEquals(
            "晴天 周杰伦 林俊杰",
            BiliAudioMatcher.buildCleanSearchKeyword("晴天 (Live版)", "周杰伦 / 林俊杰 / 五月天")
        )
        assertEquals(
            "(Theme)",
            BiliAudioMatcher.buildCleanSearchKeyword("(Theme)", "")
        )

        val chips = BiliAudioMatcher.buildQuickSearchChips("晴天（经典版）", "周杰伦 / 蔡依林")
        assertEquals(3, chips.size)
        assertEquals("歌名+歌手" to "晴天 周杰伦 蔡依林", chips[0])
        assertEquals("仅歌名" to "晴天", chips[1])
        assertEquals("歌名 原曲" to "晴天 原曲", chips[2])

        val noArtistChips = BiliAudioMatcher.buildQuickSearchChips("晴天", "")
        assertEquals(2, noArtistChips.size)
        assertEquals("晴天", noArtistChips[0].second)
        assertEquals("晴天 原曲", noArtistChips[1].second)
    }

    @Test
    fun extractsDirectBvidFromBareStringOrBilibiliUrl() {
        assertEquals("BV1xx411c7mD", BiliAudioMatcher.extractDirectBvid("BV1xx411c7mD"))
        assertEquals("BV1xx411c7mD", BiliAudioMatcher.extractDirectBvid("bv1xx411c7mD"))
        assertEquals(
            "BV1AB411c7mD",
            BiliAudioMatcher.extractDirectBvid("https://www.bilibili.com/video/BV1AB411c7mD/?spm_id_from=333.337")
        )
        assertEquals(null, BiliAudioMatcher.extractDirectBvid("晴天 周杰伦"))
        assertEquals(null, BiliAudioMatcher.extractDirectBvid("BV123"))
    }

    @Test
    fun manualModeKeepsLongOfficialMvAndPrioritizesOriginalNearDuration() {
        val raw = listOf(
            BiliRawSearchItem(
                bvid = "BV1longmv",
                title = "晴天 周杰伦 官方剧情 MV",
                author = "官方号",
                duration = "9:30"
            ),
            BiliRawSearchItem(
                bvid = "BV1cover",
                title = "晴天 翻唱 吉他教学",
                author = "某UP",
                duration = "4:29"
            ),
            BiliRawSearchItem(
                bvid = "BV1orig",
                title = "晴天 周杰伦 原曲 无损",
                author = "音乐馆",
                duration = "4:30"
            ),
            BiliRawSearchItem(
                bvid = "BV1speed",
                title = "晴天 变速 鬼畜",
                author = "鬼畜区",
                duration = "3:10"
            )
        )

        val ranked = BiliAudioMatcher.rankCandidates(
            songTitle = "晴天",
            artistName = "周杰伦",
            targetDurationSec = 269,
            rawItems = raw,
            maxResults = 25,
            strictDurationFilter = false
        )

        assertEquals(4, ranked.size)
        assertTrue(ranked.any { it.bvid == "BV1longmv" })
        assertEquals("BV1orig", ranked.first().bvid)
        assertTrue(ranked.first().score > ranked.first { it.bvid == "BV1cover" }.score)
        assertTrue(ranked.first { it.bvid == "BV1longmv" }.score > ranked.first { it.bvid == "BV1speed" }.score)
    }

    @Test
    fun customKeywordModeScoresByUserQueryWithoutOldTitleSuppression() {
        val raw = listOf(
            BiliRawSearchItem(
                bvid = "BV1match",
                title = "2024 鸟巢演唱会 特别安可",
                author = "现场收录",
                duration = "4:50"
            ),
            BiliRawSearchItem(
                bvid = "BV1old",
                title = "普通旧歌名 剪辑",
                author = "某UP",
                duration = "4:30"
            )
        )

        val ranked = BiliAudioMatcher.rankCandidates(
            songTitle = "普通旧歌名",
            artistName = "旧歌手",
            targetDurationSec = 270,
            rawItems = raw,
            maxResults = 25,
            strictDurationFilter = false,
            isCustomKeyword = true,
            customKeyword = "鸟巢演唱会 特别安可"
        )

        assertEquals(2, ranked.size)
        assertEquals("BV1match", ranked.first().bvid)
    }

    @Test
    fun parsesDirectViewJsonIntoCandidate() {
        val json = """
            {
              "code": 0,
              "data": {
                "bvid": "BV1xx411c7mD",
                "title": "晴天 官方原版",
                "pic": "//i0.hdslb.com/bfs/archive/cover.jpg",
                "duration": 269,
                "owner": { "name": "官方音乐" }
              }
            }
        """.trimIndent()
        val c = BiliAudioFallbackClient.parseDirectViewCandidate(json, "BV1fallback")
        assertEquals("BV1xx411c7mD", c?.bvid)
        assertEquals("晴天 官方原版", c?.title)
        assertEquals("官方音乐", c?.author)
        assertEquals("https://i0.hdslb.com/bfs/archive/cover.jpg", c?.coverUrl)
        assertEquals(269, c?.durationSec)
    }
}
