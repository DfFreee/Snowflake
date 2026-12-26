package com.rcmiku.music.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackOrderPolicyTest {

    @Test
    fun cyclesStrictlyThroughThreeStates() {
        val m1 = PlaybackOrderMode.LIST_LOOP
        val m2 = PlaybackOrderPolicy.nextMode(m1)
        val m3 = PlaybackOrderPolicy.nextMode(m2)
        val m4 = PlaybackOrderPolicy.nextMode(m3)

        assertEquals(PlaybackOrderMode.SHUFFLE, m2)
        assertEquals(PlaybackOrderMode.REPEAT_ONE, m3)
        assertEquals(PlaybackOrderMode.LIST_LOOP, m4)
    }

    @Test
    fun mapsBidirectionallyWithExoPlayerStates() {
        for (mode in PlaybackOrderMode.entries) {
            val (repeat, shuffle) = PlaybackOrderPolicy.toExoState(mode)
            assertEquals(mode, PlaybackOrderPolicy.fromPlayerState(repeat, shuffle))
        }
        assertEquals(Player.REPEAT_MODE_ALL to false, PlaybackOrderPolicy.toExoState(PlaybackOrderMode.LIST_LOOP))
        assertEquals(Player.REPEAT_MODE_ALL to true, PlaybackOrderPolicy.toExoState(PlaybackOrderMode.SHUFFLE))
        assertEquals(Player.REPEAT_MODE_ONE to false, PlaybackOrderPolicy.toExoState(PlaybackOrderMode.REPEAT_ONE))
    }

    @Test
    fun normalizesLegacyRepeatModeOffAndChecksChineseLabels() {
        assertEquals(
            PlaybackOrderMode.LIST_LOOP,
            PlaybackOrderPolicy.fromPlayerState(Player.REPEAT_MODE_OFF, false)
        )
        assertEquals(
            PlaybackOrderMode.REPEAT_ONE,
            PlaybackOrderPolicy.fromPlayerState(Player.REPEAT_MODE_ONE, true)
        )
        assertEquals(Player.REPEAT_MODE_ALL, PlaybackOrderPolicy.normalizeLegacyRepeatMode(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, PlaybackOrderPolicy.normalizeLegacyRepeatMode(Player.REPEAT_MODE_ONE))
        assertEquals(Player.REPEAT_MODE_ALL, PlaybackOrderPolicy.normalizeLegacyRepeatMode(Player.REPEAT_MODE_ALL))

        assertEquals("列表循环", PlaybackOrderMode.LIST_LOOP.label)
        assertEquals("随机播放", PlaybackOrderMode.SHUFFLE.label)
        assertEquals("单曲循环", PlaybackOrderMode.REPEAT_ONE.label)
    }
}
