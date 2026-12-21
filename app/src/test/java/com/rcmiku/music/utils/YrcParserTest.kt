package com.rcmiku.music.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YrcParserTest {

    @Test
    fun parsesStandardYrcAndSkipsJsonMetadataLines() {
        val yrc = """
            {"t":0,"c":[{"tx":"作词: "},{"tx":"测试"}]}
            [12000,3200](12000,800,0)雪(12800,700,0)落(13500,900,0)下(14400,800,0)来
            [16000,2500](16000,500,0)Hi(16500,500,0) (17000,1500,0)(Snow)
            {"t":99999,"c":[{"tx":"结尾元信息"}]}
        """.trimIndent()

        val lines = YrcParser.parseYrc(yrc)
        assertEquals(2, lines.size)

        val first = lines[0]
        assertEquals(12000L, first.startMs)
        assertEquals(3200L, first.durationMs)
        assertEquals(4, first.words.size)
        assertEquals("雪落下来", first.fullText)
        assertEquals(12800L, first.words[1].startMs)
        assertEquals(700L, first.words[1].durationMs)

        val second = lines[1]
        assertEquals("Hi (Snow)", second.fullText)
        assertEquals(3, second.words.size)
    }

    @Test
    fun alignsTranslationAndRomajiWithinTolerance() {
        val yrc = """
            [10000,2000](10000,1000,0)ゆ(11000,1000,0)き
            [15000,2000](15000,1000,0)そ(16000,1000,0)ら
        """.trimIndent()
        val ytlrc = """
            [00:10.12]雪
            [00:15.30]天空
        """.trimIndent()
        val yromalrc = """
            [00:09.85]yu ki
            [00:19.00]far away
        """.trimIndent()

        val lines = YrcParser.parseYrc(yrc, ytlrc, yromalrc)
        assertEquals(2, lines.size)
        assertEquals("雪", lines[0].translation)
        assertEquals("yu ki", lines[0].romaji)
        assertEquals("天空", lines[1].translation)
        assertNull(lines[1].romaji)
    }

    @Test
    fun fallsBackToPlainLrcWhenYrcMissingOrMalformed() {
        val lrc = """
            [00:01.50]First line
            [00:05.00]Second line
        """.trimIndent()
        val tlyric = """
            [00:01.50]第一句
            [00:05.10]第二句
        """.trimIndent()

        val parsed = YrcParser.parse(
            yrc = """{"t":0,"c":[{"tx":"only metadata"}]}
broken line without brackets""",
            lrc = lrc,
            tlyric = tlyric
        )
        assertTrue(parsed is ParsedLyrics.PlainLrc)
        val plain = parsed as ParsedLyrics.PlainLrc
        assertEquals(2, plain.lines.size)
        assertEquals("First line", plain.lines[0].text)
        assertEquals("第一句", plain.lines[0].translation)
        assertEquals(5000L, plain.lines[1].time)
    }

    @Test
    fun computesWordSweepProgressAccurately() {
        val word = YrcWord(startMs = 1000L, durationMs = 500L, text = "雪")
        assertEquals(0f, YrcParser.wordProgress(word, 800L), 0.001f)
        assertEquals(0.5f, YrcParser.wordProgress(word, 1250L), 0.001f)
        assertEquals(1f, YrcParser.wordProgress(word, 1500L), 0.001f)
        assertEquals(1f, YrcParser.wordProgress(word, 2000L), 0.001f)
    }

    @Test
    fun returnsEmptyWhenAllSourcesAreBlankOrInvalid() {
        val parsed = YrcParser.parse(yrc = null, lrc = "not a lyric")
        assertEquals(ParsedLyrics.Empty, parsed)
    }
}
