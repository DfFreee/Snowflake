package com.rcmiku.music.playback

import androidx.media3.common.Player

/**
 * NetEase-style single-button 3-state playback order mode shared across
 * full-screen Player and PlayerQueue.
 */
enum class PlaybackOrderMode(val label: String) {
    LIST_LOOP("列表循环"),
    SHUFFLE("随机播放"),
    REPEAT_ONE("单曲循环")
}

object PlaybackOrderPolicy {

    /**
     * Maps ExoPlayer (repeatMode, shuffleModeEnabled) into the unified 3-state mode.
     * Legacy REPEAT_MODE_OFF is gracefully normalized to LIST_LOOP.
     */
    fun fromPlayerState(repeatMode: Int, shuffleModeEnabled: Boolean): PlaybackOrderMode = when {
        repeatMode == Player.REPEAT_MODE_ONE -> PlaybackOrderMode.REPEAT_ONE
        shuffleModeEnabled -> PlaybackOrderMode.SHUFFLE
        else -> PlaybackOrderMode.LIST_LOOP
    }

    /**
     * Strict 3-state cycle: LIST_LOOP -> SHUFFLE -> REPEAT_ONE -> LIST_LOOP.
     */
    fun nextMode(current: PlaybackOrderMode): PlaybackOrderMode = when (current) {
        PlaybackOrderMode.LIST_LOOP -> PlaybackOrderMode.SHUFFLE
        PlaybackOrderMode.SHUFFLE -> PlaybackOrderMode.REPEAT_ONE
        PlaybackOrderMode.REPEAT_ONE -> PlaybackOrderMode.LIST_LOOP
    }

    /**
     * Maps the unified mode back to ExoPlayer (repeatMode, shuffleModeEnabled).
     * SHUFFLE keeps REPEAT_MODE_ALL so random playback never stops unexpectedly.
     */
    fun toExoState(mode: PlaybackOrderMode): Pair<Int, Boolean> = when (mode) {
        PlaybackOrderMode.LIST_LOOP -> Player.REPEAT_MODE_ALL to false
        PlaybackOrderMode.SHUFFLE -> Player.REPEAT_MODE_ALL to true
        PlaybackOrderMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE to false
    }

    /**
     * Normalizes persisted legacy REPEAT_MODE_OFF sessions to REPEAT_MODE_ALL.
     */
    fun normalizeLegacyRepeatMode(repeatMode: Int): Int =
        if (repeatMode == Player.REPEAT_MODE_OFF) Player.REPEAT_MODE_ALL else repeatMode
}
