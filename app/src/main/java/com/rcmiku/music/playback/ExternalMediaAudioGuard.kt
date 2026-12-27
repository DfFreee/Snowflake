package com.rcmiku.music.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import java.lang.reflect.Method

enum class PlayWhenReadyGuardAction {
    NONE,
    CONSUME_SUPPRESSED_SELF_PAUSE,
    MARK_AUDIO_FOCUS_LOSS,
    CLEAR_PENDING_RESUME
}

/**
 * Explicit AudioFocus transition result balancing Bilibili/Douyin auto-resume
 * with strict zero-ghost-resume protection when manually paused.
 */
enum class AudioFocusAction {
    NONE,
    PAUSE_NO_AUTO_RESUME,
    PAUSE_FOR_QUIET_RESUME,
    PAUSE_FOR_TRANSIENT_RESUME,
    DUCK_VOLUME,
    RESUME_FROM_TRANSIENT,
    RESTORE_VOLUME_ONLY
}

/**
 * Universal third-party media audio pause & smart resume guard (zero sensitive permissions).
 *
 * V1.5.6 policy:
 * - Iron Rule 1 (manual pause always wins): ONLY interruptions that happened while Snowflake
 *   was actively playing may arm auto-resume. Manually pausing before opening a video (or during
 *   playback via app / notification / lock screen / headset / headphone unplug) clears all resume
 *   flags immediately and NEVER ghost-resumes.
 * - Permanent focus loss ([AudioManager.AUDIOFOCUS_LOSS], e.g. Bilibili / Douyin):
 *   when both master pause toggle AND auto-resume sub-toggle are enabled and Snowflake was playing,
 *   monitors external audio streams and resumes once all relevant external streams stay quiet
 *   (1800ms initial check + 900ms quiet debounce, 15-minute expiration window).
 * - Transient interruption ([AudioManager.AUDIOFOCUS_LOSS_TRANSIENT], e.g. WeChat voice / call):
 *   resumes immediately on [AudioManager.AUDIOFOCUS_GAIN] when auto-resume is enabled.
 * - Channel A no-focus concurrent streams (e.g. Telegram):
 *   keeps 900ms debounce to block transient silent web AudioTracks (e.g. PRTS Wiki),
 *   and resumes within the same 15-minute window when auto-resume is enabled.
 * - Manual replay while an external stream is active (or right after being paused by external audio)
 *   still activates temporary coexist override without miscounting Snowflake's own single stream.
 */
object ExternalMediaAudioGuard {

    const val DEBOUNCE_DELAY_MS = 900L
    const val RESUME_DEBOUNCE_DELAY_MS = 900L
    const val INITIAL_FOCUS_LOSS_QUIET_CHECK_MS = 1800L
    const val COEXIST_EXIT_DEBOUNCE_MS = 1500L
    const val MAX_AUTO_RESUME_WINDOW_MS = 15 * 60 * 1000L

    private val relevantUsages = setOf(
        AudioAttributes.USAGE_MEDIA,
        AudioAttributes.USAGE_GAME,
        AudioAttributes.USAGE_VOICE_COMMUNICATION
    )

    private val isActiveMethod: Method? by lazy {
        runCatching {
            AudioPlaybackConfiguration::class.java.getMethod("isActive")
        }.getOrNull()
    }

    fun isRelevantExternalUsage(usage: Int): Boolean = usage in relevantUsages

    fun extractActiveUsages(configs: List<AudioPlaybackConfiguration>): List<Int> {
        val method = isActiveMethod
        return configs.mapNotNull { config ->
            val active = if (method != null) {
                runCatching { (method.invoke(config) as? Boolean) ?: true }.getOrDefault(true)
            } else {
                true
            }
            if (active) config.audioAttributes.usage else null
        }
    }

    /**
     * Pure JVM-testable Channel A concurrent-stream pause decision.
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
     * Pure JVM-testable decision for entering coexist override on manual Play.
     * Avoids miscounting Snowflake's own single active stream as an external app.
     */
    fun shouldActivateCoexistOnManualPlay(
        recentlyPausedByExternal: Boolean,
        activeRelevantStreamUsages: List<Int>
    ): Boolean {
        if (recentlyPausedByExternal) return true
        return activeRelevantStreamUsages.count { it in relevantUsages } >= 2
    }

    /**
     * Pure JVM-testable check for leaving manual coexist override once external
     * media/voice streams have gone quiet (<= 1 active stream).
     */
    fun shouldExitCoexistOverride(
        userCoexistOverride: Boolean,
        activeRelevantStreamUsages: List<Int>
    ): Boolean {
        if (!userCoexistOverride) return false
        return activeRelevantStreamUsages.count { it in relevantUsages } <= 1
    }

    /**
     * Pure JVM-testable explicit AudioFocus transition resolver.
     */
    fun resolveAudioFocusChangeAction(
        featureEnabled: Boolean,
        autoResumeEnabled: Boolean = true,
        isSnowflakePlaying: Boolean,
        userCoexistOverride: Boolean,
        waitingForTransientResume: Boolean,
        pausedForQuietResume: Boolean = false,
        isDucked: Boolean,
        focusChange: Int
    ): AudioFocusAction {
        return when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (!featureEnabled || userCoexistOverride || !isSnowflakePlaying) {
                    AudioFocusAction.NONE
                } else if (autoResumeEnabled) {
                    AudioFocusAction.PAUSE_FOR_QUIET_RESUME
                } else {
                    AudioFocusAction.PAUSE_NO_AUTO_RESUME
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (!featureEnabled || userCoexistOverride || !isSnowflakePlaying) {
                    AudioFocusAction.NONE
                } else if (autoResumeEnabled) {
                    AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME
                } else {
                    AudioFocusAction.PAUSE_NO_AUTO_RESUME
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (userCoexistOverride || !isSnowflakePlaying) {
                    AudioFocusAction.NONE
                } else if (!featureEnabled) {
                    AudioFocusAction.DUCK_VOLUME
                } else if (autoResumeEnabled) {
                    AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME
                } else {
                    AudioFocusAction.PAUSE_NO_AUTO_RESUME
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                when {
                    (waitingForTransientResume || pausedForQuietResume) &&
                        featureEnabled && autoResumeEnabled && !isSnowflakePlaying ->
                        AudioFocusAction.RESUME_FROM_TRANSIENT
                    isDucked -> AudioFocusAction.RESTORE_VOLUME_ONLY
                    else -> AudioFocusAction.NONE
                }
            }
            else -> AudioFocusAction.NONE
        }
    }

    /**
     * Pure JVM-testable quiet-monitor auto-resume gate (15-minute window).
     */
    fun shouldResumeAfterExternalQuiet(
        featureEnabled: Boolean,
        autoResumeEnabled: Boolean = true,
        pausedByExternalAudio: Boolean,
        isSnowflakePlaying: Boolean,
        activeRelevantStreamUsages: List<Int>,
        pausedAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (!featureEnabled || !autoResumeEnabled || !pausedByExternalAudio || isSnowflakePlaying) return false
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
    private var isAutoResumeEnabledFn: (() -> Boolean)? = null
    private var isPlayingFn: (() -> Boolean)? = null
    private var onPauseRequestedFn: (() -> Unit)? = null
    private var onResumeRequestedFn: (() -> Unit)? = null
    private var onDuckVolumeChangedFn: ((Boolean) -> Unit)? = null
    private var onCoexistModeChangedFn: ((Boolean) -> Unit)? = null

    @Volatile
    private var pausedByExternalAudio = false
    @Volatile
    private var waitingForTransientResume = false
    @Volatile
    private var recentlyPausedByExternalForCoexist = false
    @Volatile
    private var sawExternalActiveSincePause = false
    @Volatile
    private var isDucked = false
    @Volatile
    private var pausedAtMs = 0L
    @Volatile
    private var userCoexistOverride = false

    fun isCoexistOverrideActive(): Boolean = userCoexistOverride

    fun register(
        context: Context,
        isEnabled: () -> Boolean,
        isAutoResumeEnabled: () -> Boolean = { true },
        isPlaying: () -> Boolean,
        onPauseRequested: () -> Unit,
        onResumeRequested: () -> Unit = {},
        onDuckVolumeChanged: (Boolean) -> Unit = {},
        onCoexistModeChanged: (Boolean) -> Unit = {}
    ) {
        unregister()
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return
        val handler = Handler(Looper.getMainLooper())
        audioManager = am
        mainHandler = handler
        isEnabledFn = isEnabled
        isAutoResumeEnabledFn = isAutoResumeEnabled
        isPlayingFn = isPlaying
        onPauseRequestedFn = onPauseRequested
        onResumeRequestedFn = onResumeRequested
        onDuckVolumeChangedFn = onDuckVolumeChanged
        onCoexistModeChangedFn = onCoexistModeChanged

        val cb = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                val usages = extractActiveUsages(configs)
                handler.post { handlePlaybackConfigChangedOnMain(am, usages) }
            }
        }
        callback = cb
        runCatching { am.registerAudioPlaybackCallback(cb, handler) }
    }

    /**
     * Handles an explicit system AudioFocus callback on the main thread.
     */
    fun handleAudioFocusChange(focusChange: Int, isSnowflakeActivelyPlaying: Boolean): AudioFocusAction {
        val enabled = isEnabledFn?.invoke() == true
        val autoResume = isAutoResumeEnabledFn?.invoke() == true
        val action = resolveAudioFocusChangeAction(
            featureEnabled = enabled,
            autoResumeEnabled = autoResume,
            isSnowflakePlaying = isSnowflakeActivelyPlaying,
            userCoexistOverride = userCoexistOverride,
            waitingForTransientResume = waitingForTransientResume,
            pausedForQuietResume = pausedByExternalAudio,
            isDucked = isDucked,
            focusChange = focusChange
        )
        val handler = mainHandler ?: return action
        val am = audioManager ?: return action
        runOnMain(handler) {
            when (action) {
                AudioFocusAction.PAUSE_NO_AUTO_RESUME -> {
                    cancelPendingRunnables(handler)
                    pausedByExternalAudio = false
                    waitingForTransientResume = false
                    sawExternalActiveSincePause = false
                    pausedAtMs = 0L
                    recentlyPausedByExternalForCoexist = true
                    setDucked(false)
                    onPauseRequestedFn?.invoke()
                }
                AudioFocusAction.PAUSE_FOR_QUIET_RESUME -> {
                    cancelPendingRunnables(handler)
                    pausedByExternalAudio = true
                    waitingForTransientResume = false
                    sawExternalActiveSincePause = false
                    pausedAtMs = SystemClock.elapsedRealtime()
                    recentlyPausedByExternalForCoexist = true
                    setDucked(false)
                    onPauseRequestedFn?.invoke()
                    scheduleInitialQuietCheckOnMain(handler, am)
                }
                AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME -> {
                    cancelPendingRunnables(handler)
                    pausedByExternalAudio = false
                    waitingForTransientResume = true
                    sawExternalActiveSincePause = false
                    pausedAtMs = SystemClock.elapsedRealtime()
                    recentlyPausedByExternalForCoexist = true
                    setDucked(false)
                    onPauseRequestedFn?.invoke()
                }
                AudioFocusAction.DUCK_VOLUME -> {
                    setDucked(true)
                }
                AudioFocusAction.RESUME_FROM_TRANSIENT -> {
                    cancelPendingRunnables(handler)
                    pausedByExternalAudio = false
                    waitingForTransientResume = false
                    sawExternalActiveSincePause = false
                    pausedAtMs = 0L
                    recentlyPausedByExternalForCoexist = false
                    setDucked(false)
                    onResumeRequestedFn?.invoke()
                }
                AudioFocusAction.RESTORE_VOLUME_ONLY -> {
                    setDucked(false)
                }
                AudioFocusAction.NONE -> {
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS && !isSnowflakeActivelyPlaying) {
                        // Iron Rule 1: keep manual pause sticky if a video starts after manual pause.
                        if (!pausedByExternalAudio && !waitingForTransientResume) {
                            sawExternalActiveSincePause = false
                            pausedAtMs = 0L
                        }
                    }
                }
            }
        }
        return action
    }

    private fun scheduleInitialQuietCheckOnMain(handler: Handler, am: AudioManager) {
        pendingInitialQuietCheckRunnable?.let(handler::removeCallbacks)
        val quietCheck = Runnable {
            pendingInitialQuietCheckRunnable = null
            if (!pausedByExternalAudio) return@Runnable
            if (isAutoResumeEnabledFn?.invoke() != true || isEnabledFn?.invoke() != true) {
                pausedByExternalAudio = false
                pausedAtMs = 0L
                return@Runnable
            }
            val activeUsages = runCatching {
                extractActiveUsages(am.activePlaybackConfigurations)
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

    /**
     * Invoked when the user manually presses Play. Activates temporary coexist override ONLY
     * if Snowflake was just paused by an external app or 2+ relevant streams are genuinely active.
     */
    fun markUserManualPlay(): Boolean {
        val handler = mainHandler ?: return false
        val am = audioManager ?: return false
        if (isEnabledFn?.invoke() != true) return false
        val activeUsages = runCatching {
            extractActiveUsages(am.activePlaybackConfigurations)
        }.getOrDefault(emptyList())
        val shouldCoexist = shouldActivateCoexistOnManualPlay(
            recentlyPausedByExternal = recentlyPausedByExternalForCoexist,
            activeRelevantStreamUsages = activeUsages
        )
        pausedByExternalAudio = false
        waitingForTransientResume = false
        recentlyPausedByExternalForCoexist = false
        sawExternalActiveSincePause = false
        pausedAtMs = 0L
        setDucked(false)
        cancelPendingRunnables(handler)
        setCoexistOverride(shouldCoexist)
        return shouldCoexist
    }

    /**
     * Invoked on ANY manual pause (app UI, notification, lock screen, headset, headphone unplug).
     * Highest priority: wipes all auto-resume flags and timers unconditionally.
     */
    fun markUserManualPause() {
        pausedByExternalAudio = false
        waitingForTransientResume = false
        recentlyPausedByExternalForCoexist = false
        sawExternalActiveSincePause = false
        pausedAtMs = 0L
        val handler = mainHandler ?: run {
            userCoexistOverride = false
            isDucked = false
            return
        }
        runOnMain(handler) {
            cancelPendingRunnables(handler)
            setDucked(false)
            setCoexistOverride(false)
        }
    }

    /**
     * Clears pending auto-resume timers without disturbing coexist override (e.g., sub-toggle turned off).
     */
    fun clearPendingResume() {
        pausedByExternalAudio = false
        waitingForTransientResume = false
        sawExternalActiveSincePause = false
        pausedAtMs = 0L
        val handler = mainHandler ?: return
        runOnMain(handler) {
            pendingResumeRunnable?.let(handler::removeCallbacks)
            pendingResumeRunnable = null
            pendingInitialQuietCheckRunnable?.let(handler::removeCallbacks)
            pendingInitialQuietCheckRunnable = null
        }
    }

    private fun setCoexistOverride(active: Boolean) {
        if (userCoexistOverride == active) return
        userCoexistOverride = active
        onCoexistModeChangedFn?.invoke(active)
    }

    private fun setDucked(ducked: Boolean) {
        if (isDucked == ducked) return
        isDucked = ducked
        onDuckVolumeChangedFn?.invoke(ducked)
    }

    fun unregister() {
        pausedByExternalAudio = false
        waitingForTransientResume = false
        recentlyPausedByExternalForCoexist = false
        sawExternalActiveSincePause = false
        isDucked = false
        pausedAtMs = 0L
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
        isAutoResumeEnabledFn = null
        isPlayingFn = null
        onPauseRequestedFn = null
        onResumeRequestedFn = null
        onDuckVolumeChangedFn = null
        onCoexistModeChangedFn = null
    }

    private fun handlePlaybackConfigChangedOnMain(am: AudioManager, usages: List<Int>) {
        val handler = mainHandler ?: return
        val enabled = isEnabledFn?.invoke() == true
        val autoResume = isAutoResumeEnabledFn?.invoke() == true
        val playing = isPlayingFn?.invoke() == true
        if (!enabled) {
            markUserManualPause()
            return
        }

        if (userCoexistOverride) {
            if (shouldExitCoexistOverride(true, usages)) {
                pendingCoexistExitRunnable?.let(handler::removeCallbacks)
                val exitRunnable = Runnable {
                    pendingCoexistExitRunnable = null
                    val liveUsages = runCatching {
                        extractActiveUsages(am.activePlaybackConfigurations)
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

        // Channel A: concurrent external stream detection while Snowflake is actively playing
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
                    extractActiveUsages(am.activePlaybackConfigurations)
                }.getOrDefault(usages)
                if (shouldPauseForConcurrentMedia(
                        featureEnabled = isEnabledFn?.invoke() == true,
                        isSnowflakePlaying = isPlayingFn?.invoke() == true,
                        activeRelevantStreamUsages = activeUsages,
                        userCoexistOverride = userCoexistOverride
                    )
                ) {
                    val resumeAllowed = isAutoResumeEnabledFn?.invoke() == true
                    cancelPendingRunnables(handler)
                    pausedByExternalAudio = resumeAllowed
                    waitingForTransientResume = false
                    recentlyPausedByExternalForCoexist = true
                    sawExternalActiveSincePause = true
                    pausedAtMs = if (resumeAllowed) SystemClock.elapsedRealtime() else 0L
                    onPauseRequestedFn?.invoke()
                }
            }
            pendingPauseRunnable = pauseRunnable
            handler.postDelayed(pauseRunnable, DEBOUNCE_DELAY_MS)
            return
        }

        // Quiet-monitor auto-resume applies ONLY when active playback was interrupted and sub-toggle is ON.
        if (!pausedByExternalAudio || !autoResume) return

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
                extractActiveUsages(am.activePlaybackConfigurations)
            }.getOrDefault(fallbackUsages)
            val nowMs = SystemClock.elapsedRealtime()
            val shouldResume = shouldResumeAfterExternalQuiet(
                featureEnabled = isEnabledFn?.invoke() == true,
                autoResumeEnabled = isAutoResumeEnabledFn?.invoke() == true,
                pausedByExternalAudio = pausedByExternalAudio,
                isSnowflakePlaying = isPlayingFn?.invoke() == true,
                activeRelevantStreamUsages = activeUsages,
                pausedAtMs = pausedAtMs,
                nowMs = nowMs
            )
            if (shouldResume) {
                pausedByExternalAudio = false
                waitingForTransientResume = false
                recentlyPausedByExternalForCoexist = false
                sawExternalActiveSincePause = false
                pausedAtMs = 0L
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
