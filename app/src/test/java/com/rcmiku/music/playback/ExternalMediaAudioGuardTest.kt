package com.rcmiku.music.playback

import android.media.AudioAttributes
import android.media.AudioManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalMediaAudioGuardTest {

    @Test
    fun pausesOnlyWhenConcurrentExternalMediaGameOrVoiceStreamIsActive() {
        // Two active media streams (Snowflake + Telegram/Bilibili) -> pause!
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
}
