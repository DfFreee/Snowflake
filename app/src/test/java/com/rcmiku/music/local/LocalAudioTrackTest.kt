package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class LocalAudioTrackTest {

    @Test
    fun localAndOnlineMediaIdsAreStrictlyIsolated() {
        val localId = LocalMediaId.fromMediaStoreId(42L)
        assertEquals("local:42", localId)
        assertTrue(LocalMediaId.isLocal(localId))
        assertEquals(42L, LocalMediaId.parseMediaStoreId(localId))
        assertNull(LocalMediaId.parseOnlineSongId(localId))

        val onlineId = "123456789"
        assertFalse(LocalMediaId.isLocal(onlineId))
        assertNull(LocalMediaId.parseMediaStoreId(onlineId))
        assertEquals(123456789L, LocalMediaId.parseOnlineSongId(onlineId))
    }

    @Test
    fun extensionAndDurationFiltersWorkAsExpected() {
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/a.FLAC", 180_000L))
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/b.mp3", 30_000L))
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/c.wav", 60_000L))
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/d.aac", 45_000L))
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/e.m4a", 90_000L))
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/f.ogg", 55_000L))
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/g.opus", 75_000L))

        // Too short (< 30s default)
        assertFalse(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/ringtone.mp3", 12_000L))
        // Allowed when threshold lowered to 0
        assertTrue(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/ringtone.mp3", 12_000L, 0L))
        // Unsupported extension
        assertFalse(LocalAudioFilter.shouldIncludeTrack("/sdcard/Music/cover.jpg", 180_000L))
    }

    @Test
    fun derivesSidecarLrcPathProperly() {
        assertEquals(
            "/storage/emulated/0/Music/Snow/song.lrc",
            LocalAudioFilter.deriveSidecarLrcPath("/storage/emulated/0/Music/Snow/song.flac")
        )
        assertEquals(
            "C:\\Music\\track.lrc",
            LocalAudioFilter.deriveSidecarLrcPath("C:\\Music\\track.mp3")
        )
        assertNull(LocalAudioFilter.deriveSidecarLrcPath(""))
    }

    @Test
    fun decodesUtf8BomAndGbkLrcBytes() {
        val utf8Text = "[00:01.00]雪花飘落"
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            utf8Text.toByteArray(Charsets.UTF_8)
        assertEquals(utf8Text, LocalAudioFilter.decodeLrcBytes(utf8Bom))

        val gbkText = "[00:02.00]本地歌词测试"
        val gbkBytes = gbkText.toByteArray(Charset.forName("GBK"))
        assertEquals(gbkText, LocalAudioFilter.decodeLrcBytes(gbkBytes))
    }
}
