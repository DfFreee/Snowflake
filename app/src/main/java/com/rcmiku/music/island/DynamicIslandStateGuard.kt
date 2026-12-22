package com.rcmiku.music.island

/**
 * Pure Kotlin state-machine guards for the transient Dynamic Island overlay.
 * Keeps every subtle anti-drop / anti-duplicate rule 100% JVM unit-testable.
 */
object DynamicIslandStateGuard {

    data class PendingTrackEvent(
        val mediaId: String,
        val title: String,
        val isManualReplay: Boolean = false
    )

    data class TransitionDecision(
        val shouldFlash: Boolean,
        val nextLastAnnouncedMediaId: String?,
        val nextPendingEvent: PendingTrackEvent?
    )

    /**
     * Resolves the baseline mediaId when a Player is bound to the overlay controller.
     * Avoids silently swallowing fresh track transitions when the player has no active item yet.
     */
    fun resolveInitialBindBaseline(
        currentMediaId: String?,
        currentTitle: String,
        isPlaying: Boolean,
        existingLastAnnouncedMediaId: String?
    ): String? {
        if (existingLastAnnouncedMediaId != null) return existingLastAnnouncedMediaId
        if (currentMediaId.isNullOrBlank()) return null
        // Paused restored item should not trigger a stale popup on cold launch.
        if (!isPlaying) return currentMediaId
        // If already actively playing with populated metadata on service bind/rebind,
        // treat it as baseline so rebinding doesn't double-pop the same song.
        return if (currentTitle.isNotBlank()) currentMediaId else null
    }

    /**
     * Evaluates a track transition or metadata update event.
     *
     * Key guarantees:
     * 1. Never advances [lastAnnouncedMediaId] when [title] is blank (waits for metadata update).
     * 2. Never drops an event before DataStore emits its first frame ([settingsLoaded] == false);
     *    queues it in [TransitionDecision.nextPendingEvent] for immediate replay.
     * 3. Supports explicit manual replay on the same mediaId (e.g. user re-tapped same song).
     * 4. Suppresses duplicate metadata callbacks for an already-announced track.
     */
    fun evaluateTrackTransition(
        settingsLoaded: Boolean,
        globalIslandEnabled: Boolean,
        hasOverlayPermission: Boolean,
        isLandscape: Boolean,
        hideInLandscape: Boolean,
        mediaId: String?,
        title: String,
        lastAnnouncedMediaId: String?,
        isManualReplay: Boolean = false
    ): TransitionDecision {
        if (mediaId.isNullOrBlank()) {
            return TransitionDecision(
                shouldFlash = false,
                nextLastAnnouncedMediaId = lastAnnouncedMediaId,
                nextPendingEvent = null
            )
        }

        // Wait for DataStore first frame before judging enabled/landscape flags.
        if (!settingsLoaded) {
            return TransitionDecision(
                shouldFlash = false,
                nextLastAnnouncedMediaId = lastAnnouncedMediaId,
                nextPendingEvent = PendingTrackEvent(
                    mediaId = mediaId,
                    title = title,
                    isManualReplay = isManualReplay
                )
            )
        }

        // Critical: do NOT overwrite lastAnnouncedMediaId when title hasn't arrived yet!
        if (title.isBlank()) {
            return TransitionDecision(
                shouldFlash = false,
                nextLastAnnouncedMediaId = lastAnnouncedMediaId,
                nextPendingEvent = PendingTrackEvent(
                    mediaId = mediaId,
                    title = "",
                    isManualReplay = isManualReplay
                )
            )
        }

        if (mediaId == lastAnnouncedMediaId && !isManualReplay) {
            return TransitionDecision(
                shouldFlash = false,
                nextLastAnnouncedMediaId = lastAnnouncedMediaId,
                nextPendingEvent = null
            )
        }

        val suppressed = !globalIslandEnabled || !hasOverlayPermission || (isLandscape && hideInLandscape)
        if (suppressed) {
            return TransitionDecision(
                shouldFlash = false,
                nextLastAnnouncedMediaId = mediaId,
                nextPendingEvent = null
            )
        }

        return TransitionDecision(
            shouldFlash = true,
            nextLastAnnouncedMediaId = mediaId,
            nextPendingEvent = null
        )
    }

    /**
     * Standalone fallback service should only run when no PlaybackService foreground host is bound.
     */
    fun shouldRunStandaloneHost(
        playbackServiceBound: Boolean,
        enabled: Boolean,
        hasOverlayPermission: Boolean,
        hasActiveOverlayOrRecognize: Boolean
    ): Boolean {
        if (playbackServiceBound) return false
        if (!enabled || !hasOverlayPermission) return false
        return hasActiveOverlayOrRecognize
    }
}
