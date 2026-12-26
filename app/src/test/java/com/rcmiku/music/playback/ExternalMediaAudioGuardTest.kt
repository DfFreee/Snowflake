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
    fun guardConstantsMatchSpecification() {
        assertEquals(350L, ExternalMediaAudioGuard.DEBOUNCE_DELAY_MS)
        assertEquals(900L, ExternalMediaAudioGuard.RESUME_DEBOUNCE_DELAY_MS)
        assertEquals(1800L, ExternalMediaAudioGuard.INITIAL_FOCUS_LOSS_QUIET_CHECK_MS)
        assertEquals(1500L, ExternalMediaAudioGuard.COEXIST_EXIT_DEBOUNCE_MS)
        assertEquals(10 * 60 * 1000L, ExternalMediaAudioGuard.MAX_AUTO_RESUME_WINDOW_MS)
    }

    @Test
    fun pausesPolitelyOnceForConcurrentMediaGameOrVoiceStream() {
        // Two active relevant streams (Snowflake + Telegram/Bilibili/Game/Voice) -> polite initial pause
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
    }

    @Test
    fun coexistOverrideBlocksSecondaryPauseAcrossAllAppsAndExitsOnceQuiet() {
        // User manually pressed Play while game/video/voice is running -> NEVER re-pause!
        assertFalse(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_MEDIA
                ),
                userCoexistOverride = true
            )
        )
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
        // Still 2 relevant streams active -> remain in coexist override
        assertFalse(
            ExternalMediaAudioGuard.shouldExitCoexistOverride(
                userCoexistOverride = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_GAME
                )
            )
        )
        // External stream gone (only Snowflake or none) -> exit coexist override cleanly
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
    fun ignoresNotificationsAlarmsClicksSingleStreamAndDisabledToggle() {
        // Snowflake + WeChat notification ping / click / alarm -> NEVER pause!
        assertFalse(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_NOTIFICATION,
                    AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
                    AudioAttributes.USAGE_ALARM
                )
            )
        )
        // Disabled switch -> NEVER pause!
        assertFalse(
            ExternalMediaAudioGuard.shouldPauseForConcurrentMedia(
                featureEnabled = false,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_MEDIA
                )
            )
        )
        // Duck focus loss respects toggle
        assertTrue(
            ExternalMediaAudioGuard.shouldPauseOnDuckFocusLoss(
                featureEnabled = true,
                isSnowflakePlaying = true,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldPauseOnDuckFocusLoss(
                featureEnabled = false,
                isSnowflakePlaying = true,
                focusChange = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
            )
        )
    }

    @Test
    fun resumesOnlyWhenExternalQuietAndWithinTenMinuteWindow() {
        // Quiet (empty or notification/alarm only) within window -> resume!
        assertTrue(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
        assertTrue(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(
                    AudioAttributes.USAGE_NOTIFICATION,
                    AudioAttributes.USAGE_ALARM
                ),
                pausedAtMs = 1_000L,
                nowMs = 1_000L + ExternalMediaAudioGuard.MAX_AUTO_RESUME_WINDOW_MS
            )
        )

        // External media/game/voice still active -> do NOT resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_MEDIA),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = listOf(AudioAttributes.USAGE_VOICE_COMMUNICATION),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )

        // Past 10-minute expiration window -> NEVER ghost-resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 1_000L + ExternalMediaAudioGuard.MAX_AUTO_RESUME_WINDOW_MS + 1L
            )
        )

        // Disabled switch / not paused by external / already playing -> NEVER resume!
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = false,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = false,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = true,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 1_000L,
                nowMs = 6_000L
            )
        )

        // Negative clock delta -> reject safely
        assertFalse(
            ExternalMediaAudioGuard.shouldResumeAfterExternalQuiet(
                featureEnabled = true,
                pausedByExternalAudio = true,
                isSnowflakePlaying = false,
                activeRelevantStreamUsages = emptyList(),
                pausedAtMs = 10_000L,
                nowMs = 9_000L
            )
        )
    }

    @Test
    fun playWhenReadyTransitionsSuppressSelfPauseAndClearOnUserOrNoisyEvents() {
        // Self-initiated pause triggers USER_REQUEST -> consume flag instead of wiping pausedByExternalAudio
        assertEquals(
            PlayWhenReadyGuardAction.CONSUME_SUPPRESSED_SELF_PAUSE,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                suppressNextUserPauseClear = true
            )
        )
        // Genuine manual pause -> clear pending auto-resume
        assertEquals(
            PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                suppressNextUserPauseClear = false
            )
        )
        // System permanent audio focus loss -> mark Channel B pause
        assertEquals(
            PlayWhenReadyGuardAction.MARK_AUDIO_FOCUS_LOSS,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                suppressNextUserPauseClear = false
            )
        )
        // Headphones disconnected -> immediately clear pending resume
        assertEquals(
            PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME,
            ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY,
                suppressNextUserPauseClear = true
            )
        )
        // Playback resumed -> clear pending resume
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
