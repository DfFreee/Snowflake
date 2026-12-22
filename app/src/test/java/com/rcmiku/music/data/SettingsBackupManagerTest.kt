package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupManagerTest {

    @Test
    fun roundTripsPayloadAndStrictlyExcludesCredentialsAndPrivateUrls() {
        val original = SnowflakeBackupPayload(
            schemaVersion = 1,
            exportedAtMs = 1_700_000_000_000L,
            dislikedTracks = listOf(DislikedTrack(1001L, "Test Song", "Artist A", 123L)),
            dislikedArtists = listOf(DislikedArtist(2002L, "Artist B", 456L)),
            appearance = AppearanceBackupDto(
                wallpaperBlurDp = 0f,
                glassBlurDp = 20f,
                globalIslandEnabled = true
            ),
            alwaysSkipPrevious = false,
            biliAudioFallbackEnabled = true,
            lyricFontScale = 1.2f,
            lyricOffsets = mapOf("1001" to -500L),
            customAudioSources = mapOf(
                3003L to BiliSourceOverride("BV1xx411c7mD", "Test Bili", "UP", 240)
            )
        )

        val encoded = SettingsBackupManager.encodePayload(original)

        // Security invariant: NEVER serialize auth cookies, user IDs, or private server URLs
        assertFalse(encoded.contains("MUSIC_U", ignoreCase = true))
        assertFalse(encoded.contains("ncmCookie", ignoreCase = true))
        assertFalse(encoded.contains("__csrf", ignoreCase = true))
        assertFalse(encoded.contains("userId", ignoreCase = true))
        assertFalse(encoded.contains("unblockBaseUrl", ignoreCase = true))
        assertFalse(encoded.contains("githubMirrorPrefix", ignoreCase = true))

        val decoded = SettingsBackupManager.decodePayload(encoded)
        assertTrue(decoded.isSuccess)
        val restored = decoded.getOrThrow()
        assertEquals(original, restored)
    }
}
