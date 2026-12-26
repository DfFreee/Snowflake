package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricScriptFontResolverTest {

    @Test
    fun unifiesJapaneseKanjiAndKanaIntoJpKrSlot() {
        val segments = LyricScriptFontResolver.segmentByScript(
            text = "グッバイ宣言",
            hasLatinFont = true,
            hasJpKrFont = true
        )
        assertEquals(1, segments.size)
        assertEquals("グッバイ宣言", segments[0].text)
        assertEquals(LyricFontSlot.JP_KR, segments[0].slot)
    }

    @Test
    fun splitsMixedJapaneseAndEnglishWhileKeepingKanjiWithKana() {
        val segments = LyricScriptFontResolver.segmentByScript(
            text = "夜に駆ける CRAZY IN THE TOWN 宣言",
            hasLatinFont = true,
            hasJpKrFont = true
        )
        assertEquals(
            listOf(
                LyricFontSegment("夜に駆ける ", LyricFontSlot.JP_KR),
                LyricFontSegment("CRAZY IN THE TOWN", LyricFontSlot.LATIN_EN),
                LyricFontSegment(" 宣言", LyricFontSlot.JP_KR)
            ),
            segments
        )
    }

    @Test
    fun splitsChineseAndEnglishWhenLatinConfigured() {
        val segments = LyricScriptFontResolver.segmentByScript(
            text = "为你写下 My Song 这一首",
            hasLatinFont = true,
            hasJpKrFont = true
        )
        assertEquals(
            listOf(
                LyricFontSegment("为你写下 ", LyricFontSlot.GENERAL_CJK),
                LyricFontSegment("My Song", LyricFontSlot.LATIN_EN),
                LyricFontSegment(" 这一首", LyricFontSlot.GENERAL_CJK)
            ),
            segments
        )
    }

    @Test
    fun handlesKoreanHangulAndFallsBackCleanlyWhenOptionalSlotsMissing() {
        val kr = LyricScriptFontResolver.segmentByScript(
            text = "사랑해 Forever",
            hasLatinFont = true,
            hasJpKrFont = true
        )
        assertEquals(
            listOf(
                LyricFontSegment("사랑해 ", LyricFontSlot.JP_KR),
                LyricFontSegment("Forever", LyricFontSlot.LATIN_EN)
            ),
            kr
        )

        val fallback = LyricScriptFontResolver.segmentByScript(
            text = "グッバイ宣言 Hello",
            hasLatinFont = false,
            hasJpKrFont = false
        )
        assertEquals(listOf(LyricFontSegment("グッバイ宣言 Hello", LyricFontSlot.GENERAL_CJK)), fallback)
    }

    @Test
    fun keepsTrailingSpacesAndPunctuationInsideLatinWordTokens() {
        assertEquals(
            listOf(LyricFontSegment("FEEL ", LyricFontSlot.LATIN_EN)),
            LyricScriptFontResolver.segmentByScript("FEEL ", hasLatinFont = true, hasJpKrFont = true)
        )
        assertEquals(
            listOf(LyricFontSegment("WHOLE ", LyricFontSlot.LATIN_EN)),
            LyricScriptFontResolver.segmentByScript("WHOLE ", hasLatinFont = true, hasJpKrFont = false)
        )
        assertEquals(
            listOf(LyricFontSegment("don't, ", LyricFontSlot.LATIN_EN)),
            LyricScriptFontResolver.segmentByScript("don't, ", hasLatinFont = true, hasJpKrFont = true)
        )
        assertEquals(
            listOf(LyricFontSegment("THEN", LyricFontSlot.LATIN_EN)),
            LyricScriptFontResolver.segmentByScript("THEN", hasLatinFont = true, hasJpKrFont = true)
        )
    }
}
