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
                uiStyleMode = com.rcmiku.music.appearance.UiStyleMode.MATERIAL_3.name,
                wallpaperBlurDp = 0f,
                glassBlurDp = 20f,
                listTextReadabilityBackdrop = true,
                widgetStyle = com.rcmiku.music.appearance.WidgetStyle.ARTWORK_GRADIENT.name,
                widgetOpacity = 0.72f,
                globalIslandEnabled = true
            ),
            alwaysSkipPrevious = false,
            biliAudioFallbackEnabled = true,
            lyricFontScale = 1.2f,
            lyricOffsets = mapOf("1001" to -500L),
            customAudioSources = mapOf(
                3003L to BiliSourceOverride("BV1xx411c7mD", "Test Bili", "UP", 240)
            ),
            biliFavorites = listOf(
                BiliFavoriteTrack(
                    bvid = "BV1fav123",
                    title = "Fav Bili Track",
                    author = "UP Fav",
                    coverUrl = "https://i0.hdslb.com/fav.jpg",
                    durationSec = 210,
                    addedAtMs = 1_700_000_000_123L
                )
            ),
            localListeningStats = LocalListeningStats(
                totalSeconds = 600L,
                totalPlays = 3,
                dailySeconds = mapOf("2026-12-22" to 600L),
                sourceSeconds = mapOf(
                    LocalListeningStatsStore.SOURCE_BILIBILI to 400L,
                    LocalListeningStatsStore.SOURCE_NETEASE to 200L
                ),
                tracks = mapOf(
                    "bili:BV1fav123" to ListeningTrackStat(
                        mediaId = "bili:BV1fav123",
                        title = "Fav Bili Track",
                        artist = "UP Fav",
                        sourceType = LocalListeningStatsStore.SOURCE_BILIBILI,
                        totalSeconds = 400L,
                        playCount = 2,
                        lastPlayedAtMs = 1_700_000_000_123L
                    )
                )
            ),
            customLyricBindings = mapOf(
                "bili:BV1fav123" to CustomLyricBinding(
                    neteaseSongId = 123456L,
                    matchedTitle = "晴天",
                    matchedArtist = "周杰伦",
                    updatedAtMs = 1_700_000_000_555L
                )
            ),
            systemLyricPushEnabled = true,
            floatingLyricEnabled = true,
            floatingLyricFontSizeSp = 18f,
            floatingLyricAlpha = 0.8f,
            floatingLyricBgAlpha = 0.25f,
            floatingLyricShowTranslation = false,
            floatingLyricLocked = true,
            pauseOnOtherMediaAudio = false,
            localMusicFilter = com.rcmiku.music.local.LocalMusicFilterState(
                excludedFolders = setOf("/storage/emulated/0/Podcasts"),
                autoExcludeRecordingFolders = true,
                hiddenTrackKeys = setOf("/storage/emulated/0/Music/hidden.flac")
            ),
            playlistLastPlayed = mapOf(
                "playlist:1001" to LastPlayedTrackRecord(
                    sourceKey = "playlist:1001",
                    mediaId = "999",
                    title = "Last Song",
                    artist = "Artist Z",
                    updatedAtMs = 1_700_000_000_999L
                )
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
        assertEquals(1, restored.biliFavorites.size)
        assertEquals(600L, restored.localListeningStats.totalSeconds)
        assertEquals(true, restored.appearance.listTextReadabilityBackdrop)
        assertEquals(123456L, restored.customLyricBindings["bili:BV1fav123"]?.neteaseSongId)
        assertEquals(true, restored.systemLyricPushEnabled)
        assertEquals(true, restored.floatingLyricEnabled)
        assertEquals(true, restored.floatingLyricLocked)
        assertEquals(0.25f, restored.floatingLyricBgAlpha, 0.001f)
        assertEquals(false, restored.pauseOnOtherMediaAudio)
        assertEquals(setOf("/storage/emulated/0/Podcasts"), restored.localMusicFilter.excludedFolders)
        assertEquals(setOf("/storage/emulated/0/Music/hidden.flac"), restored.localMusicFilter.hiddenTrackKeys)
        assertEquals("999", restored.playlistLastPlayed["playlist:1001"]?.mediaId)
        assertEquals(com.rcmiku.music.appearance.UiStyleMode.MATERIAL_3.name, restored.appearance.uiStyleMode)
        assertEquals(com.rcmiku.music.appearance.WidgetStyle.ARTWORK_GRADIENT.name, restored.appearance.widgetStyle)
        assertEquals(0.72f, restored.appearance.widgetOpacity, 0.001f)
    }
}
