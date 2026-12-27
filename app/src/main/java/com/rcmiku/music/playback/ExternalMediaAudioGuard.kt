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
 * NetEase-style explicit AudioFocus decision result.
 */
enum class AudioFocusAction {
    NONE,
    PAUSE_NO_AUTO_RESUME,
    PAUSE_FOR_TRANSIENT_RESUME,
    DUCK_VOLUME,
    RESUME_FROM_TRANSIENT,
    RESTORE_VOLUME_ONLY
}

/**
 * Universal third-party media audio pause & smart resume guard (zero sensitive permissions).
 *
 * NetEase-style policy:
 * - Permanent focus loss ([AudioManager.AUDIOFOCUS_LOSS], e.g. Bilibili / Douyin / video apps):
 *   politely pause ONLY if Snowflake was actively playing, and NEVER auto-resume when exiting the video.
 * - Transient interruption ([AudioManager.AUDIOFOCUS_LOSS_TRANSIENT], e.g. WeChat voice / phone call):
 *   pause if actively playing, and resume ONLY on [AudioManager.AUDIOFOCUS_GAIN] if not manually paused.
 * - Channel A no-focus concurrent streams (e.g. Telegram short video/voice):
 *   debounce 900ms (filters brief browser AudioTrack initialization such as PRTS Wiki),
 *   and auto-resume ONLY when the external stream finishes within 20 seconds.
 * - Manual pause ALWAYS has highest priority: clears every pending resume flag immediately,
 *   so pausing before watching a video can NEVER ghost-resume after closing it.
 * - Manual replay while an external stream is active (or right after being paused by external audio)
 *   still activates temporary coexist override so games/videos will not repeatedly kill music.
 */
object ExternalMediaAudioGuard {

    const val DEBOUNCE_DELAY_MS = 900L
    const val RESUME_DEBOUNCE_DELAY_MS = 900L
    const val COEXIST_EXIT_DEBOUNCE_MS = 1500L
    const val MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS = 20_000L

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
     * Requires at least 2 active relevant streams (Snowflake itself + another app),
     * and yields immediately when user explicitly resumed playback to coexist.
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
     * Fixes the bug where Snowflake's own single active stream was miscounted as an external app.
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
     * media/voice streams have completely gone quiet (<= 1 active stream).
     */
    fun shouldExitCoexistOverride(
        userCoexistOverride: Boolean,
        activeRelevantStreamUsages: List<Int>
    ): Boolean {
        if (!userCoexistOverride) return false
        return activeRelevantStreamUsages.count { it in relevantUsages } <= 1
    }

    /**
     * Pure JVM-testable NetEase-style AudioFocus transition resolver.
     */
    fun resolveAudioFocusChangeAction(
        featureEnabled: Boolean,
        isSnowflakePlaying: Boolean,
        userCoexistOverride: Boolean,
        waitingForTransientResume: Boolean,
        isDucked: Boolean,
        focusChange: Int
    ): AudioFocusAction {
        return when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (!featureEnabled || userCoexistOverride || !isSnowflakePlaying) {
                    AudioFocusAction.NONE
                } else {
                    // Permanent focus loss (e.g., opening a video app): pause and NEVER auto-resume.
                    AudioFocusAction.PAUSE_NO_AUTO_RESUME
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (!featureEnabled || userCoexistOverride || !isSnowflakePlaying) {
                    AudioFocusAction.NONE
                } else {
                    AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (userCoexistOverride || !isSnowflakePlaying) {
                    AudioFocusAction.NONE
                } else if (featureEnabled) {
                    AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME
                } else {
                    AudioFocusAction.DUCK_VOLUME
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                when {
                    waitingForTransientResume && featureEnabled && !isSnowflakePlaying ->
                        AudioFocusAction.RESUME_FROM_TRANSIENT
                    isDucked -> AudioFocusAction.RESTORE_VOLUME_ONLY
                    else -> AudioFocusAction.NONE
                }
            }
            else -> AudioFocusAction.NONE
        }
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
     * Pure JVM-testable Channel A short-clip auto-resume gate (<= 20s window).
     */
    fun shouldResumeAfterExternalQuiet(
        featureEnabled: Boolean,
        pausedByExternalChannelA: Boolean,
        isSnowflakePlaying: Boolean,
        activeRelevantStreamUsages: List<Int>,
        pausedAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (!featureEnabled || !pausedByExternalChannelA || isSnowflakePlaying) return false
        if (activeRelevantStreamUsages.any { it in relevantUsages }) return false
        val elapsedMs = nowMs - pausedAtMs
        return elapsedMs in 0..MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS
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
    private var pendingCoexistExitRunnable: Runnable? = null

    private var isEnabledFn: (() -> Boolean)? = null
    private var isPlayingFn: (() -> Boolean)? = null
    private var onPauseRequestedFn: (() -> Unit)? = null
    private var onResumeRequestedFn: (() -> Unit)? = null
    private var onDuckVolumeChangedFn: ((Boolean) -> Unit)? = null
    private var onCoexistModeChangedFn: ((Boolean) -> Unit)? = null

    @Volatile
    private var pausedByExternalChannelA = false
    @Volatile
    private var waitingForTransientResume = false
    @Volatile
    private var recentlyPausedByExternalForCoexist = false
    @Volatile
    private var isDucked = false
    @Volatile
    private var pausedAtMs = 0L
    @Volatile
    private var userCoexistOverride = false

    fun isCoexistOverrideActive(): Boolean = userCoexistOverride

    fun isWaitingForTransientResume(): Boolean = waitingForTransientResume

    fun register(
        context: Context,
        isEnabled: () -> Boolean,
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
     * Enforces NetEase-style rules: permanent loss never auto-resumes, manual pause never ghosts.
     */
    fun handleAudioFocusChange(focusChange: Int, isSnowflakeActivelyPlaying: Boolean): AudioFocusAction {
        val enabled = isEnabledFn?.invoke() == true
        val action = resolveAudioFocusChangeAction(
            featureEnabled = enabled,
            isSnowflakePlaying = isSnowflakeActivelyPlaying,
            userCoexistOverride = userCoexistOverride,
            waitingForTransientResume = waitingForTransientResume,
            isDucked = isDucked,
            focusChange = focusChange
        )
        mainHandler?.let { handler ->
            runOnMain(handler) {
                when (action) {
                    AudioFocusAction.PAUSE_NO_AUTO_RESUME -> {
                        cancelPendingRunnables(handler)
                        pausedByExternalChannelA = false
                        waitingForTransientResume = false
                        pausedAtMs = 0L
                        recentlyPausedByExternalForCoexist = true
                        setDucked(false)
                        onPauseRequestedFn?.invoke()
                    }
                    AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME -> {
                        cancelPendingRunnables(handler)
                        pausedByExternalChannelA = false
                        waitingForTransientResume = true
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
                        pausedByExternalChannelA = false
                        waitingForTransientResume = false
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
                            // Explicitly keep manual pause sticky if a video starts after manual pause.
                            pausedByExternalChannelA = false
                            waitingForTransientResume = false
                            pausedAtMs = 0L
                        }
                    }
                }
            }
        }
        return action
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
        pausedByExternalChannelA = false
        waitingForTransientResume = false
        recentlyPausedByExternalForCoexist = false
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
        pausedByExternalChannelA = false
        waitingForTransientResume = false
        recentlyPausedByExternalForCoexist = false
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
     * Clears any pending auto-resume state (e.g., setting disabled, resume executed, timeout).
     */
    fun clearPendingResume() {
        pausedByExternalChannelA = false
        waitingForTransientResume = false
        pausedAtMs = 0L
        val handler = mainHandler ?: return
        runOnMain(handler) {
            pendingResumeRunnable?.let(handler::removeCallbacks)
            pendingResumeRunnable = null
            pendingCoexistExitRunnable?.let(handler::removeCallbacks)
            pendingCoexistExitRunnable = null
            setDucked(false)
            setCoexistOverride(false)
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
        pausedByExternalChannelA = false
        waitingForTransientResume = false
        recentlyPausedByExternalForCoexist = false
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
        isPlayingFn = null
        onPauseRequestedFn = null
        onResumeRequestedFn = null
        onDuckVolumeChangedFn = null
        onCoexistModeChangedFn = null
    }

    private fun handlePlaybackConfigChangedOnMain(am: AudioManager, usages: List<Int>) {
        val handler = mainHandler ?: return
        val enabled = isEnabledFn?.invoke() == true
        val playing = isPlayingFn?.invoke() == true
        if (!enabled) {
            clearPendingResume()
            recentlyPausedByExternalForCoexist = false
            pendingPauseRunnable?.let(handler::removeCallbacks)
            pendingPauseRunnable = null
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
                    cancelPendingRunnables(handler)
                    pausedByExternalChannelA = true
                    waitingForTransientResume = false
                    recentlyPausedByExternalForCoexist = true
                    pausedAtMs = SystemClock.elapsedRealtime()
                    onPauseRequestedFn?.invoke()
                }
            }
            pendingPauseRunnable = pauseRunnable
            handler.postDelayed(pauseRunnable, DEBOUNCE_DELAY_MS)
            return
        }

        // Channel A auto-resume applies ONLY when Channel A itself paused active playback (<= 20s).
        if (!pausedByExternalChannelA) return

        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - pausedAtMs > MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS) {
            pausedByExternalChannelA = false
            pausedAtMs = 0L
            pendingResumeRunnable?.let(handler::removeCallbacks)
            pendingResumeRunnable = null
            return
        }

        val relevantCount = usages.count { it in relevantUsages }
        if (relevantCount >= 1) {
            pendingResumeRunnable?.let(handler::removeCallbacks)
            pendingResumeRunnable = null
            return
        }

        scheduleResumeCheckOnMain(handler, am, usages)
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
                pausedByExternalChannelA = pausedByExternalChannelA,
                isSnowflakePlaying = isPlayingFn?.invoke() == true,
                activeRelevantStreamUsages = activeUsages,
                pausedAtMs = pausedAtMs,
                nowMs = nowMs
            )
            if (shouldResume) {
                pausedByExternalChannelA = false
                recentlyPausedByExternalForCoexist = false
                pausedAtMs = 0L
                onResumeRequestedFn?.invoke()
            } else if (nowMs - pausedAtMs > MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS) {
                pausedByExternalChannelA = false
                pausedAtMs = 0L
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
