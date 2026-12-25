package com.rcmiku.music.playback

import com.rcmiku.music.data.LocalListeningStatsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Characterization tests locking PlaybackService policy helpers before and after splitting
 * into PlaybackMediaSourceResolver, PlaybackLyricCoordinator, and PlaybackWidgetAndSessionSync.
 */
class PlaybackServicePolicyCharacterizationTest {

    @Test
    fun resolveCustomLayoutKind_routesBiliLocalAndNetease() {
        assertEquals(CustomLayoutKind.BILIBILI, PlaybackMediaSourceResolver.resolveCustomLayoutKind("bili:BV1xx411c7mD"))
        assertEquals(CustomLayoutKind.LOCAL, PlaybackMediaSourceResolver.resolveCustomLayoutKind("local:42"))
        assertEquals(CustomLayoutKind.NETEASE, PlaybackMediaSourceResolver.resolveCustomLayoutKind("186016"))
        assertEquals(CustomLayoutKind.LOCAL, PlaybackMediaSourceResolver.resolveCustomLayoutKind(null))
    }

    @Test
    fun computeCacheKey_handlesNativeBiliExplicitKeyAndNeteaseOverride() {
        assertEquals(
            "bili#bv1xx411c7md#v4",
            PlaybackMediaSourceResolver.computeCacheKey("bili", "BV1xx411c7mD", null, null, "exhigh", null)
        )
        assertEquals(
            "custom-key",
            PlaybackMediaSourceResolver.computeCacheKey("https", "example.com", "/123", "custom-key", "exhigh", null)
        )
        assertEquals(
            "/186016#lossless#BV1abc#v4",
            PlaybackMediaSourceResolver.computeCacheKey("https", "music.163.com", "/186016", null, "lossless", "BV1abc")
        )
        assertEquals(
            "/186016#standard#ncm#v4",
            PlaybackMediaSourceResolver.computeCacheKey("https", "music.163.com", "/186016", null, "standard", null)
        )
    }

    @Test
    fun offloadScrobbleProgressAndStatsSourcePoliciesRemainStable() {
        assertTrue(PlaybackMediaSourceResolver.shouldDisableAudioOffload("bili:BV1abc", hasBiliOverride = false))
        assertTrue(PlaybackMediaSourceResolver.shouldDisableAudioOffload("186016", hasBiliOverride = true))
        assertFalse(PlaybackMediaSourceResolver.shouldDisableAudioOffload("186016", hasBiliOverride = false))
        assertFalse(PlaybackMediaSourceResolver.shouldDisableAudioOffload("local:99", hasBiliOverride = false))

        assertEquals(30, PlaybackMediaSourceResolver.resolveScrobbleThresholdSeconds(null))
        assertEquals(30, PlaybackMediaSourceResolver.resolveScrobbleThresholdSeconds(200))
        assertEquals(15, PlaybackMediaSourceResolver.resolveScrobbleThresholdSeconds(30))
        assertEquals(5, PlaybackMediaSourceResolver.resolveScrobbleThresholdSeconds(4))

        assertEquals(0, PlaybackMediaSourceResolver.computeProgressPercent(5_000L, 0L))
        assertEquals(50, PlaybackMediaSourceResolver.computeProgressPercent(100_000L, 200_000L))
        assertEquals(100, PlaybackMediaSourceResolver.computeProgressPercent(250_000L, 200_000L))

        assertEquals(LocalListeningStatsStore.SOURCE_LOCAL, PlaybackMediaSourceResolver.resolveListeningSourceType("local:5", false))
        assertEquals(LocalListeningStatsStore.SOURCE_BILIBILI, PlaybackMediaSourceResolver.resolveListeningSourceType("bili:BV1x", false))
        assertEquals(LocalListeningStatsStore.SOURCE_BILIBILI, PlaybackMediaSourceResolver.resolveListeningSourceType("186016", true))
        assertEquals(LocalListeningStatsStore.SOURCE_NETEASE, PlaybackMediaSourceResolver.resolveListeningSourceType("186016", false))
    }
}
