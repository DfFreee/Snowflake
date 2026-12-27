package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliMediaIdTest {

    @Test
    fun legacyFormatRemainsBackwardsCompatible() {
        val id = BiliMediaId.fromBvid("BV1tCGjz3E98")
        assertEquals("bili:BV1tCGjz3E98", id)
        assertTrue(BiliMediaId.isBili(id))
        assertEquals("BV1tCGjz3E98", BiliMediaId.parseBvid(id))
        assertNull(BiliMediaId.parseCid(id))
        assertEquals("bili://BV1tCGjz3E98", BiliMediaId.fromUri("BV1tCGjz3E98"))
        assertEquals("bv1tcgjz3e98", BiliMediaId.favoriteKey("BV1tCGjz3E98"))
        assertEquals("bili#bv1tcgjz3e98#v4", BiliMediaId.cacheKey("BV1tCGjz3E98"))
    }

    @Test
    fun multiPartFormatEncodesAndParsesBvidAndCidCleanly() {
        val id = BiliMediaId.fromBvidAndCid("BV1tCGjz3E98", 123456789L)
        assertEquals("bili:BV1tCGjz3E98:123456789", id)
        assertTrue(BiliMediaId.isBili(id))
        assertEquals("BV1tCGjz3E98", BiliMediaId.parseBvid(id))
        assertEquals(123456789L, BiliMediaId.parseCid(id))
        assertEquals("bili://BV1tCGjz3E98/123456789", BiliMediaId.fromUri("BV1tCGjz3E98", 123456789L))
        assertEquals("bv1tcgjz3e98:123456789", BiliMediaId.favoriteKey("BV1tCGjz3E98", 123456789L))
        assertEquals("bili#bv1tcgjz3e98#123456789#v4", BiliMediaId.cacheKey("BV1tCGjz3E98", 123456789L))

        val uriRef = BiliMediaId.parseUriRef("BV1tCGjz3E98", "/123456789")
        assertEquals(BiliTrackRef("BV1tCGjz3E98", 123456789L), uriRef)

        val legacyUriRef = BiliMediaId.parseUriRef("BV1tCGjz3E98", "")
        assertEquals(BiliTrackRef("BV1tCGjz3E98", null), legacyUriRef)
    }

    @Test
    fun handlesInvalidAndNonPositiveCidSafely() {
        assertEquals(BiliMediaId.fromBvid("BV1abc"), BiliMediaId.fromBvidAndCid("BV1abc", null))
        assertEquals(BiliMediaId.fromBvid("BV1abc"), BiliMediaId.fromBvidAndCid("BV1abc", 0L))
        assertEquals(BiliMediaId.fromBvid("BV1abc"), BiliMediaId.fromBvidAndCid("BV1abc", -5L))

        val badCidRef = BiliMediaId.parseRef("bili:BV1abc:notanumber")
        assertEquals("BV1abc", badCidRef?.bvid)
        assertNull(badCidRef?.cid)

        assertFalse(BiliMediaId.isBili("local:42"))
        assertFalse(BiliMediaId.isBili("186016"))
        assertNull(BiliMediaId.parseRef("bili:   "))
        assertNull(BiliMediaId.parseRef("bili::123"))
    }
}
