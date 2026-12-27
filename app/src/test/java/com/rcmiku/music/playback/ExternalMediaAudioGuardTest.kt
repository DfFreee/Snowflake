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
    fun guardConstantsMatchV156Specification() {
        assertEquals(900L, ExternalMediaAudioGuard.DEBOUNCE_DELAY_MS)
        assertEquals(900L, ExternalMediaAudioGuard.RESUME_DEBOUNCE_DELAY_MS)
        assertEquals(1800L, ExternalMediaAudioGuard.INITIAL_FOCUS_LOSS_QUIET_CHECK_MS)
        assertEquals(1500L, ExternalMediaAudioGuard.COEXIST_EXIT_DEBOUNCE_MS)
        assertEquals(15 * 60 * 1000L, ExternalMediaAudioGuard.MAX_AUTO_RESUME_WINDOW_MS)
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
    fun videoInterruptionResumesWhenEnabledAndNeverGhostResumesAfterManualPause() {
        // 1) Playing + Bilibili AUDIOFOCUS_LOSS + autoResume ON -> pause & monitor quiet to resume
        assertEquals(
            AudioFocusAction.PAUSE_FOR_QUIET_RESUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        // 2) Playing + Bilibili AUDIOFOCUS_LOSS + autoResume sub-toggle OFF -> pause & NO auto-resume
        assertEquals(
            AudioFocusAction.PAUSE_NO_AUTO_RESUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = false,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        // 3) Manually paused BEFORE opening video -> LOSS / TRANSIENT / GAIN all return NONE (never ghost-resume)
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
            )
        )
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
        // 4) Transient interruption (WeChat voice / call) -> resumes on GAIN when sub-toggle ON
        assertEquals(
            AudioFocusAction.PAUSE_FOR_TRANSIENT_RESUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
            )
        )
        assertEquals(
            AudioFocusAction.RESUME_FROM_TRANSIENT,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = true,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
        // 5) Sub-toggle OFF blocks GAIN resume too
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = false,
                isSnowflakePlaying = false,
                userCoexistOverride = false,
                waitingForTransientResume = true,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
        // 6) Coexist override blocks re-pausing
        assertEquals(
            AudioFocusAction.NONE,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = true,
                autoResumeEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = true,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS
            )
        )
        // 7) Master toggle OFF + duck -> lower volume temporarily and restore cleanly on GAIN
        assertEquals(
            AudioFocusAction.DUCK_VOLUME,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = false,
                autoResumeEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = false,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
            )
        )
        assertEquals(
            AudioFocusAction.RESTORE_VOLUME_ONLY,
            ExternalMediaAudioGuard.resolveAudioFocusChangeAction(
                featureEnabled = false,
                autoResumeEnabled = true,
                isSnowflakePlaying = true,
                userCoexistOverride = false,
                waitingForTransientResume = false,
                pausedForQuietResume = false,
                isDucked = true,
                focusChange = AudioManager.AUDIOFOCUS_GAIN
            )
        )
    }

    @Test
    fun resumesWithinFifteenMinuteWindowAndRespectsSubToggle() {
        // Quiet within 15 min -> resume!
        assertTrue(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                autoResumeEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 1_000L + ExternalMediaAudioGuard.MAX_AUTO_RESUME_WINDOW_MS
            )
        )
        // Sub-toggle OFF -> do NOT resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                autoResumeEnabled = false,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 5_000L
            )
        )
        // Over 15 min -> expire and NEVER ghost-resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                autoResumeEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 1_000L + ExternalMediaAudioGuard.MAX_AUTO_RESUME_WINDOW_MS + 1L
            )
        )
        // External stream still active -> wait!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                autoResumeEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_MEDIA),
                pausedAtMs = 1_000L,
                nowMs = 5_000L
            )
        )
        // Not paused by external (e.g. manual pause) -> NEVER resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                autoResumeEnabled = true,
                pausedByExternalAudio = false,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 5_000L
            )
        )
    }

    @Test
    fun coexistOverrideBlocksSecondaryPauseAndExitsOnceQuiet() {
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
    }
}
