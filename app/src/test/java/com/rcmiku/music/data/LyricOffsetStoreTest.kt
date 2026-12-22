package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricOffsetStoreTest {

    @Test
    fun accumulatesResetsAndClampsOffsets() {
        var map = emptyMap<String, Long>()
        map = LyricOffsetStore.applyDelta(map, "101", 500L)
        assertEquals(500L, map["101"])
        map = LyricOffsetStore.applyDelta(map, "101", -1000L)
        assertEquals(-500L, map["101"])
        map = LyricOffsetStore.resetOffset(map, "101")
        assertNull(map["101"])
        map = LyricOffsetStore.putWithLruLimit(map, "102", 99_000L)
        assertEquals(LyricOffsetStore.MAX_OFFSET_MS, map["102"])
    }

    @Test
    fun enforces500EntryLruEviction() {
        var map = emptyMap<String, Long>()
        for (i in 1..505) {
            map = LyricOffsetStore.putWithLruLimit(map, "song_$i", 500L, maxEntries = 500)
        }
        assertEquals(500, map.size)
        assertFalse(map.containsKey("song_1"))
        assertFalse(map.containsKey("song_5"))
        assertTrue(map.containsKey("song_6"))
        assertTrue(map.containsKey("song_505"))
    }
}
