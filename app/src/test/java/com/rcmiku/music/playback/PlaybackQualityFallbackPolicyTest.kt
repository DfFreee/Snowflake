package com.rcmiku.music.playback

import com.rcmiku.ncmapi.api.player.SongLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQualityFallbackPolicyTest {

    @Test
    fun qualityLadderStepsDownFromPreferredToStandard() {
        assertEquals(
            listOf(SongLevel.HIRES, SongLevel.LOSSLESS, SongLevel.EXHIGH, SongLevel.HIGHER, SongLevel.STANDARD),
            PlaybackQualityFallbackPolicy.qualityLadder(SongLevel.HIRES)
        )
        assertEquals(
            listOf(SongLevel.EXHIGH, SongLevel.HIGHER, SongLevel.STANDARD),
            PlaybackQualityFallbackPolicy.qualityLadder(SongLevel.EXHIGH)
        )
        assertEquals(
            listOf(SongLevel.STANDARD),
            PlaybackQualityFallbackPolicy.qualityLadder(SongLevel.STANDARD)
        )
    }

    @Test
    fun detectsTrialOrInvalidUrlsAndBilibiliCdn() {
        assertTrue(PlaybackQualityFallbackPolicy.isTrialOrInvalid("", false, 200_000L))
        assertTrue(PlaybackQualityFallbackPolicy.isTrialOrInvalid("https://example.com/a.mp3", true, 200_000L))
        assertTrue(PlaybackQualityFallbackPolicy.isTrialOrInvalid("https://example.com/musicrep-ts/a.mp3", false, 200_000L))
        assertTrue(PlaybackQualityFallbackPolicy.isTrialOrInvalid("https://example.com/a.mp3", false, 30_000L))
        assertFalse(PlaybackQualityFallbackPolicy.isTrialOrInvalid("https://example.com/full.flac", false, 240_000L))

        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/a.m4s"))
        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://xy123.akamaized.net/audio.m4s"))
        assertFalse(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://m8.music.126.net/song.flac"))
    }

    @Test
    fun tripsCircuitBreakerAfterThreeConsecutiveFailures() {
        assertFalse(PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(0))
        assertFalse(PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(1))
        assertFalse(PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(2))
        assertTrue(PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(3))
        assertTrue(PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(5))
    }
}
