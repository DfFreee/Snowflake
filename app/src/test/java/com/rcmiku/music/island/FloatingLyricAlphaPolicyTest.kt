package com.rcmiku.music.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingLyricAlphaPolicyTest {

    @Test
    fun `empty or unparsed lyrics detected as instrumental or empty`() {
        assertTrue(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("晴天 - 周杰伦", hasParsedLyrics = false))
        assertTrue(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("", hasParsedLyrics = true))
        assertTrue(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("   ", hasParsedLyrics = true))
    }

    @Test
    fun `instrumental hints detected case insensitively`() {
        assertTrue(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("纯音乐，请欣赏", hasParsedLyrics = true))
        assertTrue(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("请欣赏这段旋律", hasParsedLyrics = true))
        assertTrue(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("Pure Instrumental Version", hasParsedLyrics = true))
        assertFalse(FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric("刮风这天我试过握着你手", hasParsedLyrics = true))
    }

    @Test
    fun `playing normal lyrics uses clamped base alpha`() {
        assertEquals(
            0.92f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 0.92f,
                isPlaying = true,
                isInstrumentalOrNoLyric = false,
                isInteracting = false
            ),
            0.0001f
        )
        assertEquals(
            0.40f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 0.20f,
                isPlaying = true,
                isInstrumentalOrNoLyric = false,
                isInteracting = false
            ),
            0.0001f
        )
        assertEquals(
            1.0f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 1.4f,
                isPlaying = true,
                isInstrumentalOrNoLyric = false,
                isInteracting = false
            ),
            0.0001f
        )
    }

    @Test
    fun `paused state smoothly dims within safe range`() {
        assertEquals(
            0.92f * 0.38f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 0.92f,
                isPlaying = false,
                isInstrumentalOrNoLyric = false,
                isInteracting = false
            ),
            0.0001f
        )
        assertEquals(
            0.24f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 0.40f,
                isPlaying = false,
                isInstrumentalOrNoLyric = false,
                isInteracting = false
            ),
            0.0001f
        )
        assertEquals(
            0.38f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 1.0f,
                isPlaying = false,
                isInstrumentalOrNoLyric = false,
                isInteracting = false
            ),
            0.0001f
        )
    }

    @Test
    fun `instrumental and no lyric states dim while playing`() {
        assertEquals(
            0.38f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 1.0f,
                isPlaying = true,
                isInstrumentalOrNoLyric = true,
                isInteracting = false
            ),
            0.0001f
        )
    }

    @Test
    fun `interacting restores clear base alpha even when paused or instrumental`() {
        assertEquals(
            0.85f,
            FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
                baseAlpha = 0.85f,
                isPlaying = false,
                isInstrumentalOrNoLyric = true,
                isInteracting = true
            ),
            0.0001f
        )
    }
}
