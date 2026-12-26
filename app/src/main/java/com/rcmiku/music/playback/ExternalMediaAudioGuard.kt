package com.rcmiku.music.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player

enum class PlayWhenReadyGuardAction {
    NONE,
    CONSUME_SUPPRESSED_SELF_PAUSE,
    MARK_AUDIO_FOCUS_LOSS,
    CLEAR_PENDING_RESUME
}

/**
 * Universal third-party media audio pause & auto-resume guard (zero sensitive permissions).
 *
 * Dual-channel support:
 * - Channel A: apps like Telegram that play video/voice audio without requesting AudioFocus
 *   (detected via concurrent AudioPlaybackConfiguration streams).
 * - Channel B: apps like Bilibili / Douyin / WeChat Channels that acquire AUDIOFOCUS_GAIN
 *   (reported via Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS).
 *
 * Includes 4 anti-ghost-resume guardrails:
 * 1) Cleared on manual pause or resume;
 * 2) Cleared immediately on headphone/Bluetooth disconnect (ACTION_AUDIO_BECOMING_NOISY / callback);
 * 3) Cleared immediately when user disables the setting;
 * 4) Hard 10-minute expiration window.
 */
object ExternalMediaAudioGuard {

    const val DEBOUNCE_DELAY_MS = 350L
    const val RESUME_DEBOUNCE_DELAY_MS = 900L
    const val INITIAL_FOCUS_LOSS_QUIET_CHECK_MS = 1800L
    const val COEXIST_EXIT_DEBOUNCE_MS = 1500L
    const val MAX_AUTO_RESUME_WINDOW_MS = 10 * 60 * 1000L

    private val relevantUsages = setOf(
        AudioAttributes.USAGE_MEDIA,
        AudioAttributes.USAGE_GAME,
        AudioAttributes.USAGE_VOICE_COMMUNICATION
    )

    fun isRelevantExternalUsage(usage: Int): Boolean = usage in relevantUsages

    /**
     * Pure decision helper safe for JVM unit testing.
     * Requires at least 2 active relevant streams (Snowflake itself + another app),
     * and yields immediately when user explicitly resumed playback to coexist with games/media.
     */
    fun shouldPauseForConcurrentMedia(
        featureEnabled: Boolean,
        isSnowflakePlaying: Boolean,
        activeRelevantStreamUsages: List<Int>,
        userCoexistOverride: Boolean = false
    ): Boolean {
        if (!featureEnabled || !isSnowflakePlaying || userCoexistOverride) return false
        val relevantCount = activeRelevantStreamUsages.count { it in relevantUsages }
        return relevantCount >= 2
    }

    /**
     * Pure JVM-testable check for leaving manual coexist override once external
     * media/voice streams have completely gone quiet (<= 1 active stream, i.e. Snowflake only or none).
     */
    fun shouldExitCoexistOverride(
        userCoexistOverride: Boolean,
        activeRelevantStreamUsages: List<Int>
    ): Boolean {
        if (!userCoexistOverride) return false
        return activeRelevantStreamUsages.count { it in relevantUsages } <= 1
    }

    fun shouldPauseOnDuckFocusLoss(
        featureEnabled: Boolean,
        isSnowflakePlaying: Boolean,
        focusChange: Int
    ): Boolean {
        if (!featureEnabled || !isSnowflakePlaying) return false
        return focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
    }

    /**
     * Pure JVM-testable auto-resume gate.
     */
    fun shouldResumeAfterExternalQuiet(
        featureEnabled: Boolean,
        pausedByExternalAudio: Boolean,
        isSnowflakePlaying: Boolean,
        activeRelevantStreamUsages: List<Int>,
        pausedAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (!featureEnabled || !pausedByExternalAudio || isSnowflakePlaying) return false
        if (activeRelevantStreamUsages.any { it in relevantUsages }) return false
        val elapsedMs = nowMs - pausedAtMs
        return elapsedMs in 0..MAX_AUTO_RESUME_WINDOW_MS
    }

    /**
     * Pure JVM-testable transition resolver for ExoPlayer onPlayWhenReadyChanged events.
     */
    fun resolvePlayWhenReadyGuardAction(
        playWhenReady: Boolean,
        reason: Int,
        suppressNextUserPauseClear: Boolean
    ): PlayWhenReadyGuardAction {
        if (playWhenReady) return PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME
        return when (reason) {
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ->
                PlayWhenReadyGuardAction.MARK_AUDIO_FOCUS_LOSS
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ->
                PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME
            Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ->
                if (suppressNextUserPauseClear) {
                    PlayWhenReadyGuardAction.CONSUME_SUPPRESSED_SELF_PAUSE
                } else {
                    PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME
                }
            else -> PlayWhenReadyGuardAction.NONE
        }
    }

    private var audioManager: AudioManager? = null
    private var callback: AudioManager.AudioPlaybackCallback? = null
    private var mainHandler: Handler? = null
    private var pendingPauseRunnable: Runnable? = null
    private var pendingResumeRunnable: Runnable? = null
    private var pendingInitialQuietCheckRunnable: Runnable? = null
    private var pendingCoexistExitRunnable: Runnable? = null

    private var isEnabledFn: (() -> Boolean)? = null
    private var isPlayingFn: (() -> Boolean)? = null
    private var onPauseRequestedFn: (() -> Unit)? = null
    private var onResumeRequestedFn: (() -> Unit)? = null
    private var onCoexistModeChangedFn: ((Boolean) -> Unit)? = null

    @Volatile
    private var pausedByExternalAudio = false
    @Volatile
    private var pausedAtMs = 0L
    @Volatile
    private var sawExternalActiveSincePause = false
    @Volatile
    private var userCoexistOverride = false

    fun isCoexistOverrideActive(): Boolean = userCoexistOverride

    fun register(
        context: Context,
        isEnabled: () -> Boolean,
        isPlaying: () -> Boolean,
        onPauseRequested: () -> Unit,
        onResumeRequested: () -> Unit = {},
        onCoexistModeChanged: (Boolean) -> Unit = {}
    ) {
        unregister()
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return
        val handler = Handler(Looper.getMainLooper())
        audioManager = am
        mainHandler = handler
        isEnabledFn = isEnabled
        isPlayingFn = isPlaying
        onPauseRequestedFn = onPauseRequested
        onResumeRequestedFn = onResumeRequested
        onCoexistModeChangedFn = onCoexistModeChanged

        val cb = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                val usages = configs.map { it.audioAttributes.usage }
                handler.post { handlePlaybackConfigChangedOnMain(am, usages) }
            }
        }
        callback = cb
        runCatching { am.registerAudioPlaybackCallback(cb, handler) }
    }

    /**
     * Invoked when the user manually presses Play. If an external media/voice stream is
     * currently active (or Snowflake was just paused by external audio), activates temporary
     * coexist override so games mislabeled as USAGE_MEDIA or grabbing AUDIOFOCUS_GAIN
     * cannot repeatedly kill music playback.
     */
    fun markUserManualPlay() {
        val handler = mainHandler ?: return
        val am = audioManager ?: return
        runOnMain(handler) {
            if (isEnabledFn?.invoke() != true) return@runOnMain
            val activeUsages = runCatching {
                am.activePlaybackConfigurations.map { it.audioAttributes.usage }
            }.getOrDefault(emptyList())
            val hasExternalNow = pausedByExternalAudio || activeUsages.any { it in relevantUsages }
            pausedByExternalAudio = false
            pausedAtMs = 0L
            sawExternalActiveSincePause = false
            cancelPendingRunnables(handler)
            if (hasExternalNow) {
                setCoexistOverride(true)
            } else {
                setCoexistOverride(false)
            }
        }
    }

    private fun setCoexistOverride(active: Boolean) {
        if (userCoexistOverride == active) return
        userCoexistOverride = active
        onCoexistModeChangedFn?.invoke(active)
    }

    /**
     * Marks that Snowflake was paused via system AUDIO_FOCUS_LOSS (Channel B).
     * Schedules an initial quiet check after [INITIAL_FOCUS_LOSS_QUIET_CHECK_MS] so
     * ultra-short external clips that ended before the callback arrived can still resume.
     */
    fun markPausedByAudioFocusLoss() {
        val handler = mainHandler ?: return
        val am = audioManager ?: return
        runOnMain(handler) {
            if (isEnabledFn?.invoke() != true) return@runOnMain
            cancelPendingRunnables(handler)
            pausedByExternalAudio = true
            pausedAtMs = SystemClock.elapsedRealtime()
            sawExternalActiveSincePause = false

            val quietCheck = Runnable {
                pendingInitialQuietCheckRunnable = null
                if (!pausedByExternalAudio) return@Runnable
                val activeUsages = runCatching {
                    am.activePlaybackConfigurations.map { it.audioAttributes.usage }
                }.getOrDefault(emptyList())
                val relevantCount = activeUsages.count { it in relevantUsages }
                if (relevantCount >= 1) {
                    sawExternalActiveSincePause = true
                } else {
                    scheduleResumeCheckOnMain(handler, am, activeUsages)
                }
            }
            pendingInitialQuietCheckRunnable = quietCheck
            handler.postDelayed(quietCheck, INITIAL_FOCUS_LOSS_QUIET_CHECK_MS)
        }
    }

    /**
     * Clears any pending auto-resume state (manual pause/resume, headphone disconnect,
     * setting disabled, or timeout expiration).
     */
    fun clearPendingResume() {
        pausedByExternalAudio = false
        pausedAtMs = 0L
        sawExternalActiveSincePause = false
        val handler = mainHandler ?: return
        runOnMain(handler) {
            pendingResumeRunnable?.let(handler::removeCallbacks)
            pendingResumeRunnable = null
            pendingInitialQuietCheckRunnable?.let(handler::removeCallbacks)
            pendingInitialQuietCheckRunnable = null
            pendingCoexistExitRunnable?.let(handler::removeCallbacks)
            pendingCoexistExitRunnable = null
            setCoexistOverride(false)
        }
    }

    fun unregister() {
        pausedByExternalAudio = false
        pausedAtMs = 0L
        sawExternalActiveSincePause = false
        userCoexistOverride = false
        mainHandler?.let { cancelPendingRunnables(it) }
        val cb = callback
        if (cb != null) {
            runCatching { audioManager?.unregisterAudioPlaybackCallback(cb) }
        }
        callback = null
        audioManager = null
        mainHandler = null
        isEnabledFn = null
        isPlayingFn = null
        onPauseRequestedFn = null
        onResumeRequestedFn = null
        onCoexistModeChangedFn = null
    }

    private fun handlePlaybackConfigChangedOnMain(am: AudioManager, usages: List<Int>) {
        val handler = mainHandler ?: return
        val enabled = isEnabledFn?.invoke() == true
        val playing = isPlayingFn?.invoke() == true
        if (!enabled) {
            clearPendingResume()
            pendingPauseRunnable?.let(handler::removeCallbacks)
            pendingPauseRunnable = null
            return
        }

        // While user manually chose to coexist (e.g., playing a game), never auto-pause;
        // automatically exit override once external relevant streams stay quiet for 1500ms.
        if (userCoexistOverride) {
            if (shouldExitCoexistOverride(true, usages)) {
                pendingCoexistExitRunnable?.let(handler::removeCallbacks)
                val exitRunnable = Runnable {
                    pendingCoexistExitRunnable = null
                    val liveUsages = runCatching {
                        am.activePlaybackConfigurations.map { it.audioAttributes.usage }
                    }.getOrDefault(usages)
                    if (shouldExitCoexistOverride(userCoexistOverride, liveUsages)) {
                        setCoexistOverride(false)
                    }
                }
                pendingCoexistExitRunnable = exitRunnable
                handler.postDelayed(exitRunnable, COEXIST_EXIT_DEBOUNCE_MS)
            } else {
                pendingCoexistExitRunnable?.let(handler::removeCallbacks)
                pendingCoexistExitRunnable = null
            }
            return
        }

        // Channel A: concurrent external stream detection while Snowflake is playing
        val shouldPause = shouldPauseForConcurrentMedia(
            featureEnabled = enabled,
            isSnowflakePlaying = playing,
            activeRelevantStreamUsages = usages,
            userCoexistOverride = false
        )
        pendingPauseRunnable?.let(handler::removeCallbacks)
        pendingPauseRunnable = null
        if (shouldPause) {
            val pauseRunnable = Runnable {
                pendingPauseRunnable = null
                val activeUsages = runCatching {
                    am.activePlaybackConfigurations.map { it.audioAttributes.usage }
                }.getOrDefault(usages)
                if (shouldPauseForConcurrentMedia(
                        featureEnabled = isEnabledFn?.invoke() == true,
                        isSnowflakePlaying = isPlayingFn?.invoke() == true,
                        activeRelevantStreamUsages = activeUsages,
                        userCoexistOverride = userCoexistOverride
                    )
                ) {
                    cancelPendingRunnables(handler)
                    pausedByExternalAudio = true
                    pausedAtMs = SystemClock.elapsedRealtime()
                    sawExternalActiveSincePause = true
                    onPauseRequestedFn?.invoke()
                }
            }
            pendingPauseRunnable = pauseRunnable
            handler.postDelayed(pauseRunnable, DEBOUNCE_DELAY_MS)
            return
        }

        // Auto-resume monitoring while paused by external audio (Channel A or Channel B)
        if (!pausedByExternalAudio) return

        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - pausedAtMs > MAX_AUTO_RESUME_WINDOW_MS) {
            clearPendingResume()
            return
        }

        val relevantCount = usages.count { it in relevantUsages }
        if (relevantCount >= 1) {
            sawExternalActiveSincePause = true
            pendingResumeRunnable?.let(handler::removeCallbacks)
            pendingResumeRunnable = null
            pendingInitialQuietCheckRunnable?.let(handler::removeCallbacks)
            pendingInitialQuietCheckRunnable = null
            return
        }

        val quietWindowElapsed = (nowMs - pausedAtMs) >= INITIAL_FOCUS_LOSS_QUIET_CHECK_MS
        if (sawExternalActiveSincePause || quietWindowElapsed) {
            scheduleResumeCheckOnMain(handler, am, usages)
        }
    }

    private fun scheduleResumeCheckOnMain(
        handler: Handler,
        am: AudioManager,
        fallbackUsages: List<Int>
    ) {
        pendingResumeRunnable?.let(handler::removeCallbacks)
        val resumeRunnable = Runnable {
            pendingResumeRunnable = null
            val activeUsages = runCatching {
                am.activePlaybackConfigurations.map { it.audioAttributes.usage }
            }.getOrDefault(fallbackUsages)
            val nowMs = SystemClock.elapsedRealtime()
            val shouldResume = shouldResumeAfterExternalQuiet(
                featureEnabled = isEnabledFn?.invoke() == true,
                pausedByExternalAudio = pausedByExternalAudio,
                isSnowflakePlaying = isPlayingFn?.invoke() == true,
                activeRelevantStreamUsages = activeUsages,
                pausedAtMs = pausedAtMs,
                nowMs = nowMs
            )
            if (shouldResume) {
                clearPendingResume()
                onResumeRequestedFn?.invoke()
            } else if (nowMs - pausedAtMs > MAX_AUTO_RESUME_WINDOW_MS) {
                clearPendingResume()
            }
        }
        pendingResumeRunnable = resumeRunnable
        handler.postDelayed(resumeRunnable, RESUME_DEBOUNCE_DELAY_MS)
    }

    private fun cancelPendingRunnables(handler: Handler) {
        pendingPauseRunnable?.let(handler::removeCallbacks)
        pendingPauseRunnable = null
        pendingResumeRunnable?.let(handler::removeCallbacks)
        pendingResumeRunnable = null
        pendingInitialQuietCheckRunnable?.let(handler::removeCallbacks)
        pendingInitialQuietCheckRunnable = null
        pendingCoexistExitRunnable?.let(handler::removeCallbacks)
        pendingCoexistExitRunnable = null
    }

    private fun runOnMain(handler: Handler, block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            handler.post(block)
        }
    }
}
