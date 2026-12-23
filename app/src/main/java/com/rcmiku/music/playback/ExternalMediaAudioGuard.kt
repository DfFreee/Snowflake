package com.rcmiku.music.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper

/**
 * Universal third-party media audio duck/pause guard (no sensitive permissions).
 * Handles apps like Telegram that play video audio without requesting AudioFocus,
 * while strictly ignoring notification pings, alarms, and UI click sounds.
 */
object ExternalMediaAudioGuard {

    const val DEBOUNCE_DELAY_MS = 350L

    private val relevantUsages = setOf(
        AudioAttributes.USAGE_MEDIA,
        AudioAttributes.USAGE_GAME,
        AudioAttributes.USAGE_VOICE_COMMUNICATION
    )

    fun isRelevantExternalUsage(usage: Int): Boolean = usage in relevantUsages

    /**
     * Pure decision helper safe for JVM unit testing.
     * Requires at least 2 active relevant streams (Snowflake itself + another app).
     */
    fun shouldPauseForConcurrentMedia(
        featureEnabled: Boolean,
        isSnowflakePlaying: Boolean,
        activeRelevantStreamUsages: List<Int>
    ): Boolean {
        if (!featureEnabled || !isSnowflakePlaying) return false
        val relevantCount = activeRelevantStreamUsages.count { it in relevantUsages }
        return relevantCount >= 2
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

    private var audioManager: AudioManager? = null
    private var callback: AudioManager.AudioPlaybackCallback? = null
    private var mainHandler: Handler? = null
    private var pendingPauseRunnable: Runnable? = null

    fun register(
        context: Context,
        isEnabled: () -> Boolean,
        isPlaying: () -> Boolean,
        onPauseRequested: () -> Unit
    ) {
        unregister()
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return
        val handler = Handler(Looper.getMainLooper())
        audioManager = am
        mainHandler = handler
        val cb = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                val usages = configs.map { it.audioAttributes.usage }
                val shouldPause = shouldPauseForConcurrentMedia(
                    featureEnabled = isEnabled(),
                    isSnowflakePlaying = isPlaying(),
                    activeRelevantStreamUsages = usages
                )
                handler.post {
                    pendingPauseRunnable?.let(handler::removeCallbacks)
                    pendingPauseRunnable = null
                    if (shouldPause) {
                        val r = Runnable {
                            val activeUsages = runCatching {
                                am.activePlaybackConfigurations.map { it.audioAttributes.usage }
                            }.getOrDefault(usages)
                            if (shouldPauseForConcurrentMedia(
                                    featureEnabled = isEnabled(),
                                    isSnowflakePlaying = isPlaying(),
                                    activeRelevantStreamUsages = activeUsages
                                )
                            ) {
                                onPauseRequested()
                            }
                        }
                        pendingPauseRunnable = r
                        handler.postDelayed(r, DEBOUNCE_DELAY_MS)
                    }
                }
            }
        }
        callback = cb
        runCatching { am.registerAudioPlaybackCallback(cb, handler) }
    }

    fun unregister() {
        pendingPauseRunnable?.let { mainHandler?.removeCallbacks(it) }
        pendingPauseRunnable = null
        val cb = callback
        if (cb != null) {
            runCatching { audioManager?.unregisterAudioPlaybackCallback(cb) }
        }
        callback = null
        audioManager = null
        mainHandler = null
    }
}
