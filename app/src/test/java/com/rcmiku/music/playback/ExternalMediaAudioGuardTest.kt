package com.rcmiku.music.playback

import android.media.AudioAttributes
import android.media.AudioManager
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalMediaAudioGuardTest {

    @Test
    fun guardConstantsMatchV155Specification() {
        assertEquals(900L, ExternalMediaAudioGuard.DEBOUNCE_DELAY_MS)
        assertEquals(900L, ExternalMediaAudioGuard.RESUME_DEBOUNCE_DELAY_MS)
        assertEquals(1500L, ExternalMediaAudioGuard.COEXIST_EXIT_DEBOUNCE_MS)
        assertEquals(20_000L, ExternalMediaAudioGuard.MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS)
    }

    @Test
    fun pausesPolitelyOnceForConcurrentMediaGameOrVoiceStream() {
        assertTrue(ExternalMediaAudioGuard.isRelevantExternalUsage(AudioAttributes.USAGE_GAME))
        assertTrue(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_MEDIA
                )
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_GAME
                )
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_VOICE_COMMUNICATION
                )
            )
        )
        // Already manually paused -> NEVER trigger pause for concurrent video/browser audio
        assertFalse(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_MEDIA
                )
            )
        )
    }

    @Test
    fun manualPlayDoesNotMiscountOwnSingleStreamAsExternal() {
        assertFalse(
            ExternalMediaAudioGuard.shouldActivateCoexistOnManualPlay(
                recentlyPausedByExternal = false,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_MEDIA)
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldActivateCoexistOnManualPlay(
                recentlyPausedByExternal = false,
                activeRelevantStreamUsages = emptyList()
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldActivateCoexistOnManualPlay(
                recentlyPausedByExternal = true,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_MEDIA)
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldActivateCoexistOnManualPlay(
                recentlyPausedByExternal = false,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_GAME
                )
            )
        )
    }

    @Test
    fun neteaseAudioFocusPolicyNeverGhostResumesOnPermanentLossOrManualPause() {
        // 1) Playing + permanent AUDIOFOCUS_LOSS (opening Bilibili / video) -> pause & NO auto-resume
        assertEquals(
            AudioFocusAction.PAUSE_NO_AUTO_RESUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        // 2) Manually paused BEFORE opening video -> LOSS & TRANSIENT & GAIN all yield NONE (never ghost-resume)
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
            )
        )
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
        // 3) Playing + transient interruption (WeChat voice / call) -> pause for transient resume -> GAIN resumes
        assertEquals(
            AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
            )
        )
        assertEquals(
            AudioFocusAction.RESUME_FROM_TRANSIENT,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = true,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
        // 4) Coexist override -> ignore permanent and transient losses
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = true,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = true,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
            )
        )
        // 5) Toggle OFF + duck -> lower volume temporarily and restore cleanly on GAIN
        assertEquals(
            AudioFocusAction.DUCK_VOLUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = false,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
            )
        )
        assertEquals(
            AudioFocusAction.RESTORE_VOLUME_ONLY,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = false,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                isDucked = true,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
    }

    @Test
    fun coexistOverrideBlocksSecondaryPauseAcrossAllAppsAndExitsOnceQuiet() {
        assertFalse(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_GAME
                ),
                userCoexistOverride = true
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldExitCoexistOverride(
                userCoexistOverride = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_GAME
                )
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldExitCoexistOverride(
                userCoexistOverride = true,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_MEDIA)
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldExitCoexistOverride(
                userCoexistOverride = true,
                activeRelevantStreamUsages = emptyList()
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldExitCoexistOverride(
                userCoexistOverride = false,
                activeRelevantStreamUsages = emptyList()
            )
        )
    }

    @Test
    fun channelAResumesOnlyWithinTwentySecondWindow() {
        // Short clip (5s) -> resume!
        assertTrue(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalChannelA = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
        // Exact boundary (20s) -> resume!
        assertTrue(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalChannelA = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_NOTIFICATION),
                pausedAtMs = 1_000L,
                nowMs = 1_000L + ExternalMediaAudioGuard.MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS
            )
        )
        // Over 20s (e.g. long video) -> expire and NEVER ghost-resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalChannelA = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 1_000L + ExternalMediaAudioGuard.MAX_CHANNEL_A_AUTO_RESUME_WINDOW_MS + 1L
            )
        )
        // External stream still active -> do NOT resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalChannelA = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_MEDIA),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
        // Not paused by Channel A (e.g. manual pause or permanent focus loss) -> NEVER resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalChannelA = false,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
    }

    @Test
    fun playWhenReadyTransitionsSuppressSelfPauseAndClearOnUserOrNoisyEvents() {
        assertEquals(
            PlayWhenReadyGuardAction.CONSUME_SUPPRESSED_SELF_PAUSE,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                suppressNextUserPauseClear = true
            )
        )
        assertEquals(
            PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                suppressNextUserPauseClear = false
            )
        )
        assertEquals(
            PlayWhenReadyGuardAction.MARK_AUDIO_FOCUS_LOSS,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                suppressNextUserPauseClear = false
            )
        )
        assertEquals(
            PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY,
                suppressNextUserPauseClear = true
            )
        )
        assertEquals(
            PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = true,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                suppressNextUserPauseClear = false
            )
        )
    }
}
