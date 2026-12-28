package com.rcmiku.music.widget

enum class WidgetControlAction {
    PLAY_PAUSE,
    NEXT,
    PREV,
    LIKE,
    NONE
}

enum class WidgetColdStartOutcome {
    IGNORE,
    OPEN_APP_EMPTY_SESSION,
    TOGGLE_PAUSE_OR_PLAY,
    RESUME_IN_PLACE,
    SKIP_NEXT,
    SKIP_NEXT_AND_PLAY,
    SKIP_PREV,
    SKIP_PREV_AND_PLAY,
    TOGGLE_LIKE
}

/**
 * Pure JVM-testable policy governing desktop widget button behavior when the app process
 * is alive vs. cold-started after system background kill, plus anti-fake-playing state correction.
 */
object WidgetColdStartPolicy {

    const val EXTRA_FROM_WIDGET = "com.snowflake.music.extra.FROM_WIDGET"
    const val EXTRA_PENDING_WIDGET_ACTION = "com.snowflake.music.extra.PENDING_WIDGET_ACTION"

    fun parseAction(action: String?): WidgetControlAction = when (action) {
        WidgetActions.ACTION_PLAY_PAUSE -> WidgetControlAction.PLAY_PAUSE
        WidgetActions.ACTION_NEXT -> WidgetControlAction.NEXT
        WidgetActions.ACTION_PREV -> WidgetControlAction.PREV
        WidgetActions.ACTION_LIKE -> WidgetControlAction.LIKE
        else -> WidgetControlAction.NONE
    }

    fun isWidgetAction(action: String?): Boolean = parseAction(action) != WidgetControlAction.NONE

    fun resolveOutcome(
        action: WidgetControlAction,
        hasLiveQueue: Boolean,
        isColdStartRestore: Boolean,
        isCurrentlyPlaying: Boolean,
        hasSavedSession: Boolean
    ): WidgetColdStartOutcome {
        if (action == WidgetControlAction.NONE) return WidgetColdStartOutcome.IGNORE

        val hasPlayableQueue = hasLiveQueue || hasSavedSession
        if (!hasPlayableQueue) {
            return WidgetColdStartOutcome.OPEN_APP_EMPTY_SESSION
        }

        if (isColdStartRestore || !hasLiveQueue) {
            return when (action) {
                WidgetControlAction.PLAY_PAUSE -> WidgetColdStartOutcome.RESUME_IN_PLACE
                WidgetControlAction.NEXT -> WidgetColdStartOutcome.SKIP_NEXT_AND_PLAY
                WidgetControlAction.PREV -> WidgetColdStartOutcome.SKIP_PREV_AND_PLAY
                WidgetControlAction.LIKE -> WidgetColdStartOutcome.TOGGLE_LIKE
                WidgetControlAction.NONE -> WidgetColdStartOutcome.IGNORE
            }
        }

        return when (action) {
            WidgetControlAction.PLAY_PAUSE -> WidgetColdStartOutcome.TOGGLE_PAUSE_OR_PLAY
            WidgetControlAction.NEXT -> WidgetColdStartOutcome.SKIP_NEXT
            WidgetControlAction.PREV -> WidgetColdStartOutcome.SKIP_PREV
            WidgetControlAction.LIKE -> WidgetColdStartOutcome.TOGGLE_LIKE
            WidgetControlAction.NONE -> WidgetColdStartOutcome.IGNORE
        }
    }

    /**
     * Prevents widgets from displaying a stale "pause" icon after the playback service stops
     * or is killed by the OS.
     */
    fun resolveWidgetIsPlaying(
        serviceAlive: Boolean,
        playerIsPlaying: Boolean
    ): Boolean = serviceAlive && playerIsPlaying

    /**
     * Determines whether a widget refresh should hydrate the title/artist/cover snapshot
     * from [PlaybackSessionStore] because the process was freshly spawned with defaults.
     */
    fun shouldHydrateSnapshotFromSession(
        currentTitle: String,
        currentArtworkUri: String?
    ): Boolean = (currentTitle.isBlank() || currentTitle == "Snowflake") &&
        currentArtworkUri.isNullOrBlank()
}
