package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Test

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
}
