package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFolderFilterPolicyTest {

    private fun sampleTrack(
        id: Long,
        folderPath: String,
        fileName: String
    ) = LocalAudioTrack(
        mediaStoreId = id,
        title = fileName.substringBeforeLast('.'),
        artist = "Artist",
        album = "Album",
        albumId = 1L,
        durationMs = 180_000L,
        contentUri = "content://media/external/audio/media/$id",
        filePath = "$folderPath/$fileName",
        folderName = folderPath.substringAfterLast('/'),
        folderPath = folderPath,
        format = "FLAC",
        sizeBytes = 10_000_000L,
        albumArtUri = null
    )

    @Test
    fun `detects common phone recording directories case insensitively`() {
        assertTrue(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/Recordings"))
        assertTrue(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/Music/Recordings/Standard Recordings"))
        assertTrue(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/MIUI/sound_recorder/call_rec"))
        assertTrue(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/CallRecord"))
        assertTrue(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/VoiceRecorder"))
        assertTrue(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/通话录音"))
        assertFalse(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/Music/Snowflake"))
        assertFalse(LocalFolderFilterPolicy.isLikelyRecordingFolder("/storage/emulated/0/Download/OST"))
    }

    @Test
    fun `filters excluded folders, auto-excluded recordings, and hidden tracks`() {
        val music = sampleTrack(1L, "/storage/emulated/0/Music", "song.flac")
        val rec = sampleTrack(2L, "/storage/emulated/0/Recordings", "call.m4a")
        val podcast = sampleTrack(3L, "/storage/emulated/0/Podcasts", "ep1.mp3")
        val hidden = sampleTrack(4L, "/storage/emulated/0/Music", "hidden.flac")

        val state = LocalMusicFilterState(
            excludedFolders = setOf("/storage/emulated/0/Podcasts"),
            autoExcludeRecordingFolders = true,
            hiddenTrackKeys = setOf(hidden.filePath)
        )
        val result = LocalFolderFilterPolicy.filterTracks(listOf(music, rec, podcast, hidden), state)
        assertEquals(listOf(1L), result.map { it.mediaStoreId })
    }

    @Test
    fun `allowlist overrides default inclusion when non-empty and respects exclusions`() {
        val state = LocalMusicFilterState(
            includedFolders = setOf("/storage/emulated/0/Music/Snowflake", "/storage/emulated/0/Recordings"),
            excludedFolders = setOf("/storage/emulated/0/Recordings"),
            autoExcludeRecordingFolders = true
        )
        assertTrue(LocalFolderFilterPolicy.shouldIncludeFolder("/storage/emulated/0/Music/Snowflake", state))
        assertFalse(LocalFolderFilterPolicy.shouldIncludeFolder("/storage/emulated/0/Music/Other", state))
        assertFalse(LocalFolderFilterPolicy.shouldIncludeFolder("/storage/emulated/0/Recordings", state))
    }

    @Test
    fun `disabling autoExcludeRecordingFolders allows recording directories`() {
        val state = LocalMusicFilterState(autoExcludeRecordingFolders = false)
        assertTrue(LocalFolderFilterPolicy.shouldIncludeFolder("/storage/emulated/0/Recordings", state))
    }
}
