package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PlaybackSessionStoreTest {

    @Test
    fun roundTripsMixedQueueSnapshotAndClampsOutOfRangeIndexAndSize() {
        val items = listOf(
            SavedQueueItem(mediaId = "1001", uri = "1001?fee=0", title = "Netease Song", artist = "A", durationMs = 200_000L),
            SavedQueueItem(mediaId = "bili:BV1abc", uri = "bili://BV1abc", title = "Bili Track", artist = "UP", isBili = true, biliBvid = "BV1abc"),
            SavedQueueItem(mediaId = "local:99", uri = "content://media/99", title = "Local Flac", artist = "Me", isLocal = true, localPath = "/music/a.flac")
        )
        val snapshot = PlaybackSessionSnapshot(
            items = items,
            currentIndex = 99,
            positionMs = -500L,
            repeatMode = 2,
            shuffleModeEnabled = true,
            playbackSpeed = 1.25f,
            savedAtMs = 1_700_000_000L
        )
        val encoded = PlaybackSessionStore.encode(snapshot)
        val decoded = PlaybackSessionStore.decode(encoded)
        assertNotNull(decoded)
        assertEquals(3, decoded!!.items.size)
        assertEquals(2, decoded.currentIndex)
        assertEquals(0L, decoded.positionMs)
        assertEquals(1.25f, decoded.playbackSpeed, 0.001f)
        assertEquals("BV1abc", decoded.items[1].biliBvid)
        assertEquals(true, decoded.items[2].isLocal)

        val oversized = PlaybackSessionSnapshot(
            items = (1..250).map { SavedQueueItem(mediaId = "$it", uri = "$it") },
            currentIndex = 240
        )
        val normalized = PlaybackSessionStore.normalizeSnapshot(oversized)
        assertEquals(PlaybackSessionStore.MAX_SAVED_ITEMS, normalized.items.size)
        assertEquals(PlaybackSessionStore.MAX_SAVED_ITEMS - 1, normalized.currentIndex)
    }
}
