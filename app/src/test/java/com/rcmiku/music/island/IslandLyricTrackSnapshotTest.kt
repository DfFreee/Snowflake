package com.rcmiku.music.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IslandLyricTrackSnapshotTest {

    @Test
    fun classifiesLocalBiliAndOnlineSnapshotsWithoutTouchingPlayer() {
        val localSnap = IslandLyricTrackSnapshot.from(
            mediaId = "local:42",
            title = "Local Track",
            artist = "Local Artist",
            filePath = "/music/a.flac",
            contentUri = "content://media/42",
            durationMs = 210_000L
        )
        assertEquals(IslandLyricSourceKind.LOCAL, localSnap.sourceKind)
        assertNull(localSnap.onlineSongId)
        assertEquals("/music/a.flac", localSnap.filePath)

        val biliSnap = IslandLyricTrackSnapshot.from(
            mediaId = "bili:BV1xx411c7mD",
            title = "【4K】夜曲",
            artist = "周杰伦",
            filePath = null,
            contentUri = "bili://BV1xx411c7mD",
            durationMs = 226_000L
        )
        assertEquals(IslandLyricSourceKind.BILIBILI, biliSnap.sourceKind)
        assertNull(biliSnap.onlineSongId)

        val onlineSnap = IslandLyricTrackSnapshot.from(
            mediaId = "123456",
            title = "晴天",
            artist = "周杰伦",
            filePath = null,
            contentUri = null,
            durationMs = -10L
        )
        assertEquals(IslandLyricSourceKind.NETEASE, onlineSnap.sourceKind)
        assertEquals(123456L, onlineSnap.onlineSongId)
        assertEquals(0L, onlineSnap.durationMs)
    }
}
