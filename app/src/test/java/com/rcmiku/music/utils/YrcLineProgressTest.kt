package com.rcmiku.music.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YrcLineProgressTest {

    @Test
    fun interpolatesKaraokeProgressByExactWordTimestamps() {
        val line = YrcLine(
            startMs = 1_000L,
            durationMs = 4_000L,
            words = listOf(
                YrcWord(startMs = 1_000L, durationMs = 1_000L, text = "你好"),
                YrcWord(startMs = 2_000L, durationMs = 3_000L, text = "世界")
            ),
            translation = "Hello world"
        )
        val parsed = ParsedLyrics.Karaoke(listOf(line))

        val start = YrcParser.resolveActiveLyricProgress(parsed, 1_000L)
        assertEquals("你好世界", start.primaryText)
        assertEquals("Hello world", start.translation)
        assertEquals(0f, start.progressFraction, 0.001f)

        // End of first word ("你好" = 2/4 chars = 0.5)
        val midWord = YrcParser.resolveActiveLyricProgress(parsed, 2_000L)
        assertEquals(0.5f, midWord.progressFraction, 0.001f)

        // Halfway through slow second word ("世界" = 2 + 1 = 3/4 chars = 0.75)
        val slowTail = YrcParser.resolveActiveLyricProgress(parsed, 3_500L)
        assertEquals(0.75f, slowTail.progressFraction, 0.001f)

        // Completed line -> 1.0
        val end = YrcParser.resolveActiveLyricProgress(parsed, 6_000L)
        assertEquals(1f, end.progressFraction, 0.001f)
    }

    @Test
    fun interpolatesPlainLrcProgressAcrossClampedLineDuration() {
        val lines = listOf(
            LrcLineEx(time = 10_000L, text = "Line 1", translation = "第一行"),
            LrcLineEx(time = 14_000L, text = "Line 2")
        )
        val parsed = ParsedLyrics.PlainLrc(lines)

        val mid = YrcParser.resolveActiveLyricProgress(parsed, 12_000L)
        assertEquals("Line 1", mid.primaryText)
        assertEquals("第一行", mid.translation)
        assertEquals(0.5f, mid.progressFraction, 0.001f)
        assertTrue(mid.lineKey.startsWith("lrc_0_"))
    }
}
