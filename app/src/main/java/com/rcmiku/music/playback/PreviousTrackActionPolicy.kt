package com.rcmiku.music.playback

enum class PreviousTrackAction {
    SKIP_TO_PREVIOUS_ITEM,
    RESTART_CURRENT_ITEM
}

/**
 * Pure Kotlin policy resolving what "Previous" does across all 6 entry points
 * (notification, lockscreen, Bluetooth headset, Player, MiniPlayer swipe, Dynamic Island).
 */
object PreviousTrackActionPolicy {
    const val DEFAULT_RESTART_THRESHOLD_MS = 3_000L

    fun resolveAction(
        alwaysSkipPrevious: Boolean,
        hasPreviousMediaItem: Boolean,
        currentPositionMs: Long,
        restartThresholdMs: Long = DEFAULT_RESTART_THRESHOLD_MS
    ): PreviousTrackAction {
        if (!hasPreviousMediaItem) return PreviousTrackAction.RESTART_CURRENT_ITEM
        if (alwaysSkipPrevious) return PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM
        return if (currentPositionMs <= restartThresholdMs) {
            PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM
        } else {
            PreviousTrackAction.RESTART_CURRENT_ITEM
        }
    }
}
