package com.rcmiku.music.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveIslandTextFormatterTest {

    @Test
    fun truncatesShortCriticalTextWithin7Chars() {
        assertEquals("Snow", LiveIslandTextFormatter.formatShortCriticalText(""))
        assertEquals("晴天", LiveIslandTextFormatter.formatShortCriticalText("  晴天  "))
        assertEquals("1234567", LiveIslandTextFormatter.formatShortCriticalText("1234567"))
        val truncated = LiveIslandTextFormatter.formatShortCriticalText("超长歌曲名称测试内容")
        assertTrue(truncated.length <= LiveIslandTextFormatter.MAX_SHORT_TEXT_LEN)
        assertTrue(truncated.endsWith("…"))
    }

    @Test
    fun formatsPlaybackAndRecognizeCapsules() {
        val fromLyric = LiveIslandTextFormatter.formatPlaybackCapsule(
            title = "Very Long Song Title",
            currentLyricHint = "雪花飘落"
        )
        assertEquals("雪花飘落", fromLyric)

        val fallbackTitle = LiveIslandTextFormatter.formatPlaybackCapsule(
            title = "夜曲",
            currentLyricHint = "   "
        )
        assertEquals("夜曲", fallbackTitle)

        assertEquals("识曲 3s", LiveIslandTextFormatter.formatRecognizeCapsule(3.2f))
        assertEquals("识曲 12s", LiveIslandTextFormatter.formatRecognizeCapsule(11.8f))
    }

    @Test
    fun normalizesProgressSafely() {
        assertEquals(0, LiveIslandTextFormatter.normalizeProgress(-100L, 1000L))
        assertEquals(0, LiveIslandTextFormatter.normalizeProgress(500L, 0L))
        assertEquals(500, LiveIslandTextFormatter.normalizeProgress(50_000L, 100_000L))
        assertEquals(1000, LiveIslandTextFormatter.normalizeProgress(120_000L, 100_000L))
    }
}
