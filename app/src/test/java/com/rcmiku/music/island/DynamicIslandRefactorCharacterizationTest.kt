package com.rcmiku.music.island

import com.rcmiku.music.utils.LrcLineEx
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcLine
import com.rcmiku.music.utils.YrcWord
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Characterization tests locking DynamicIslandGeometry math and lyric line resolution
 * before and after splitting DynamicIslandOverlayController.
 */
class DynamicIslandRefactorCharacterizationTest {

    @Test
    fun geometryHelpers_preserveWindowCardAndCutoutOffsets() {
        assertEquals(1015, DynamicIslandGeometry.computeFixedWindowWidthPx(1080))
        assertEquals(1, DynamicIslandGeometry.computeFixedWindowWidthPx(0))
        assertEquals(907.2f, DynamicIslandGeometry.computeCompactCardWidthPx(1080), 0.01f)
        assertEquals(136, DynamicIslandGeometry.computeBelowCutoutOffsetPx(statusTopPx = 96, cutoutTopPx = 118, minBarPx = 72, marginPx = 18))
        assertEquals(90, DynamicIslandGeometry.computeBelowCutoutOffsetPx(statusTopPx = 0, cutoutTopPx = 0, minBarPx = 72, marginPx = 18))
        assertEquals(420, DynamicIslandGeometry.computeOverlayWindowHeightPx(belowCutoutTopPx = 120, windowHeightPx = 300))
        assertEquals(120, DynamicIslandGeometry.computeOverlayWindowHeightPx(belowCutoutTopPx = 120, windowHeightPx = -10))
    }

    @Test
    fun resolveDynamicIslandLyricLine_matchesKaraokePlainAndEmptyWithOffset() {
        val karaoke = ParsedLyrics.Karaoke(
            listOf(
                YrcLine(startMs = 1_000L, durationMs = 2_000L, words = listOf(YrcWord(1_000L, 1_000L, "第一句"))),
                YrcLine(startMs = 5_000L, durationMs = 2_000L, words = listOf(YrcWord(5_000L, 1_000L, "第二句")))
            )
        )
        assertEquals("", resolveDynamicIslandLyricLine(karaoke, positionMs = 500L, offsetMs = 0L))
        assertEquals("第一句", resolveDynamicIslandLyricLine(karaoke, positionMs = 2_500L, offsetMs = 0L))
        assertEquals("第二句", resolveDynamicIslandLyricLine(karaoke, positionMs = 4_200L, offsetMs = 1_000L))

        val plain = ParsedLyrics.PlainLrc(
            listOf(
                LrcLineEx(time = 1_500L, text = "  Line One  "),
                LrcLineEx(time = 4_000L, text = "Line Two")
            )
        )
        assertEquals("Line One", resolveDynamicIslandLyricLine(plain, positionMs = 3_999L, offsetMs = 0L))
        assertEquals("Line Two", resolveDynamicIslandLyricLine(plain, positionMs = 4_000L, offsetMs = 0L))
        assertEquals("", resolveDynamicIslandLyricLine(plain, positionMs = 500L, offsetMs = -2_000L))
        assertEquals("", resolveDynamicIslandLyricLine(ParsedLyrics.Empty, positionMs = 5_000L, offsetMs = 0L))
    }
}
