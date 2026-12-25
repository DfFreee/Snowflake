package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferedMediaDataSourceWindowTest {

    @Test
    fun `cache hit checks window boundaries accurately`() {
        val start = 4_096L
        val len = 4 * 1024 * 1024
        assertFalse(SlidingBufferWindow.isCacheHit(4_095L, start, len))
        assertTrue(SlidingBufferWindow.isCacheHit(4_096L, start, len))
        assertTrue(SlidingBufferWindow.isCacheHit(start + len - 1, start, len))
        assertFalse(SlidingBufferWindow.isCacheHit(start + len, start, len))
        assertFalse(SlidingBufferWindow.isCacheHit(0L, 0L, 0))
    }

    @Test
    fun `availableBytesInCache reports exact remaining bytes`() {
        assertEquals(400, SlidingBufferWindow.availableBytesInCache(1_000L, 400L, 1_000))
        assertEquals(1, SlidingBufferWindow.availableBytesInCache(1_399L, 400L, 1_000))
        assertEquals(0, SlidingBufferWindow.availableBytesInCache(1_400L, 400L, 1_000))
        assertEquals(0, SlidingBufferWindow.availableBytesInCache(100L, 400L, 1_000))
    }
}
