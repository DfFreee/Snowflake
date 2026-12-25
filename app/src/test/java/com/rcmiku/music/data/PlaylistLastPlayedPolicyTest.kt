package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistLastPlayedPolicyTest {

    private fun rec(key: String, mediaId: String, updatedAt: Long, title: String = "Song") =
        LastPlayedTrackRecord(
            sourceKey = key,
            mediaId = mediaId,
            title = title,
            artist = "Artist",
            updatedAtMs = updatedAt
        )

    @Test
    fun `shouldShowResumeBanner requires record, track in list, and different playing track`() {
        val sample = rec("playlist:1", "100", 1_000L)
        assertTrue(PlaylistLastPlayedPolicy.shouldShowResumeBanner(sample, "200", trackExistsInList = true))
        assertTrue(PlaylistLastPlayedPolicy.shouldShowResumeBanner(sample, null, trackExistsInList = true))
        assertFalse(PlaylistLastPlayedPolicy.shouldShowResumeBanner(sample, "100", trackExistsInList = true))
        assertFalse(PlaylistLastPlayedPolicy.shouldShowResumeBanner(sample, "200", trackExistsInList = false))
        assertFalse(PlaylistLastPlayedPolicy.shouldShowResumeBanner(null, "200", trackExistsInList = true))
        assertFalse(PlaylistLastPlayedPolicy.shouldShowResumeBanner(rec("playlist:1", "100", 1_000L, title = ""), "200", trackExistsInList = true))
    }

    @Test
    fun `upsertWithLru keeps most recent entries up to maxSize`() {
        var map = emptyMap<String, LastPlayedTrackRecord>()
        for (i in 1..65) {
            map = PlaylistLastPlayedPolicy.upsertWithLru(
                existing = map,
                record = rec("playlist:$i", "$i", i.toLong()),
                maxSize = 60
            )
        }
        assertEquals(60, map.size)
        assertFalse("playlist:1" in map)
        assertFalse("playlist:5" in map)
        assertTrue("playlist:6" in map)
        assertTrue("playlist:65" in map)
    }
}
