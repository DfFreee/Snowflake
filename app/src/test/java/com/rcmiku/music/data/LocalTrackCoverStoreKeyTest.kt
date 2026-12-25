package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class LocalTrackCoverStoreKeyTest {

    @Test
    fun `normalizeCoverKey prefers normalized filePath and falls back to contentUri`() {
        assertEquals(
            "/storage/emulated/0/Music/a.flac",
            LocalTrackCoverMath.normalizeCoverKey("\\storage\\emulated\\0\\Music\\a.flac", "content://media/1")
        )
        assertEquals(
            "content://media/external/audio/media/99",
            LocalTrackCoverMath.normalizeCoverKey("", "content://media/external/audio/media/99")
        )
    }

    @Test
    fun `computeCenterCropSquare handles landscape portrait and square`() {
        assertEquals(SquareCropRect(left = 200, top = 0, size = 600), LocalTrackCoverMath.computeCenterCropSquare(1000, 600))
        assertEquals(SquareCropRect(left = 0, top = 250, size = 500), LocalTrackCoverMath.computeCenterCropSquare(500, 1000))
        assertEquals(SquareCropRect(left = 0, top = 0, size = 512), LocalTrackCoverMath.computeCenterCropSquare(512, 512))
    }

    @Test
    fun `computeInSampleSize keeps decoded short edge at least target size`() {
        assertEquals(1, LocalTrackCoverMath.computeInSampleSize(600, 800, 512))
        assertEquals(2, LocalTrackCoverMath.computeInSampleSize(1200, 1600, 512))
        assertEquals(4, LocalTrackCoverMath.computeInSampleSize(2400, 3200, 512))
    }

    @Test
    fun `sha256Prefix16 is deterministic 16-char lowercase hex`() {
        val h1 = LocalTrackCoverMath.sha256Prefix16("/storage/emulated/0/Music/test.m4a")
        val h2 = LocalTrackCoverMath.sha256Prefix16("/storage/emulated/0/Music/test.m4a")
        assertEquals(16, h1.length)
        assertEquals(h1, h2)
    }

    @Test
    fun `buildTimestampedCoverFileName busts cache and old prefix matcher cleans stale files`() {
        val key = "/storage/emulated/0/Music/Snowflake/song.m4a"
        val prefix = LocalTrackCoverMath.sha256Prefix16(key)
        val first = LocalTrackCoverMath.buildTimestampedCoverFileName(key, 1700000001000L)
        val second = LocalTrackCoverMath.buildTimestampedCoverFileName(key, 1700000002000L)

        assertNotEquals(first, second)
        assertTrue(first.startsWith("${prefix}_") && first.endsWith(".jpg"))
        assertTrue(LocalTrackCoverMath.isOldCoverFileForPrefix("$prefix.jpg", prefix, keepFileName = second))
        assertTrue(LocalTrackCoverMath.isOldCoverFileForPrefix(first, prefix, keepFileName = second))
        assertFalse(LocalTrackCoverMath.isOldCoverFileForPrefix(second, prefix, keepFileName = second))
        assertFalse(LocalTrackCoverMath.isOldCoverFileForPrefix("otherprefix_123.jpg", prefix, keepFileName = second))
        assertFalse(LocalTrackCoverMath.isOldCoverFileForPrefix("${prefix}_123.tmp", prefix, keepFileName = second))
    }

    @Test
    fun `dual key bind resolve and remove keep filePath and contentUri synchronized`() {
        val map = mutableMapOf<String, String>()
        val path = "\\storage\\emulated\\0\\Music\\Snowflake\\track.m4a"
        val uri = "content://media/external/audio/media/42"
        val jpg = "/data/user/0/com.snowflake.music/files/local_covers/abc_123.jpg"

        val bound = LocalTrackCoverMath.bindDualKeys(map, path, uri, jpg)
        assertEquals(2, bound.size)
        assertEquals(jpg, LocalTrackCoverMath.resolvePathByAnyKey(map, path, null))
        assertEquals(jpg, LocalTrackCoverMath.resolvePathByAnyKey(map, null, uri))
        assertEquals(jpg, LocalTrackCoverMath.resolvePathByAnyKey(map, "/other/path.m4a", uri))

        val orphaned = LocalTrackCoverMath.removeDualKeys(map, path, uri)
        assertEquals(setOf(jpg), orphaned)
        assertNull(LocalTrackCoverMath.resolvePathByAnyKey(map, path, uri))
        assertTrue(map.isEmpty())
    }

    @Test
    fun `draft file matcher and scaled target sizing behave safely`() {
        assertTrue(LocalTrackCoverMath.isDraftCoverFileName("draft_video_frame_1700000000.jpg"))
        assertTrue(LocalTrackCoverMath.isDraftCoverFileName("draft_picked_cover_1700000000.jpg"))
        assertFalse(LocalTrackCoverMath.isDraftCoverFileName("abcdef0123456789_1700000000.jpg"))
        assertFalse(LocalTrackCoverMath.isDraftCoverFileName("draft_video_frame_1700000000.png"))

        // High-res portrait photo scales short edge to 512px preserving aspect ratio
        assertEquals(512 to 682, LocalTrackCoverMath.computeScaledTargetSize(3000, 4000, 512))
        // Small image stays untouched
        assertEquals(320 to 240, LocalTrackCoverMath.computeScaledTargetSize(320, 240, 512))
        // Extreme panorama clamps max edge to MAX_SCALED_EDGE_PX (2048)
        val (pw, ph) = LocalTrackCoverMath.computeScaledTargetSize(10000, 400, 512)
        assertTrue(pw <= LocalTrackCoverMath.MAX_SCALED_EDGE_PX && ph >= 1)
    }

    @Test
    fun `readAllBytesBounded enforces size limit and non-empty check`() {
        val okData = ByteArray(1024) { (it % 127).toByte() }
        val readOk = LocalTrackCoverMath.readAllBytesBounded(ByteArrayInputStream(okData), maxBytes = 2048)
        assertNotNull(readOk)
        assertEquals(1024, readOk!!.size)

        assertNull(LocalTrackCoverMath.readAllBytesBounded(ByteArrayInputStream(ByteArray(0)), maxBytes = 2048))
        assertNull(LocalTrackCoverMath.readAllBytesBounded(ByteArrayInputStream(ByteArray(4096)), maxBytes = 2048))

        assertFalse(LocalTrackCoverMath.hasVisiblePixelsSampled(intArrayOf(0x00000000, 0x00FFFFFF)))
        assertTrue(LocalTrackCoverMath.hasVisiblePixelsSampled(intArrayOf(0x00000000, 0xFF112233.toInt())))
    }
}
