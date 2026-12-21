package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DislikedTracksSortFilterTest {

    private val sample = listOf(
        DislikedTrack(songId = 1L, title = "Zebra", artist = "Bob", timestamp = 100L),
        DislikedTrack(songId = 2L, title = "Alpha", artist = "Alice", timestamp = 300L),
        DislikedTrack(songId = 3L, title = "Midnight Snow", artist = "Charlie", timestamp = 200L)
    )

    @Test
    fun filtersByTitleOrArtistCaseInsensitively() {
        val byArtist = DislikedTrackFilter.filterAndSort(sample, "alice", DislikedTrackSortOrder.RECENT)
        assertEquals(listOf(2L), byArtist.map { it.songId })

        val byTitle = DislikedTrackFilter.filterAndSort(sample, "SNOW", DislikedTrackSortOrder.RECENT)
        assertEquals(listOf(3L), byTitle.map { it.songId })
    }

    @Test
    fun sortsByRecentAndAlphabeticalTitle() {
        val byRecent = DislikedTrackFilter.filterAndSort(sample, "", DislikedTrackSortOrder.RECENT)
        assertEquals(listOf(2L, 3L, 1L), byRecent.map { it.songId })

        val byTitle = DislikedTrackFilter.filterAndSort(sample, "", DislikedTrackSortOrder.TITLE)
        assertEquals(listOf(2L, 3L, 1L), byTitle.map { it.songId }) // Alpha, Midnight Snow, Zebra
    }

    @Test
    fun batchRemoveRestoresSelectedTracksCleanly() {
        val remaining = DislikedTrackFilter.removeTracks(sample, setOf(1L, 3L))
        assertEquals(listOf(2L), remaining.map { it.songId })

        val empty = DislikedTrackFilter.removeTracks(remaining, setOf(2L))
        assertTrue(empty.isEmpty())
    }
}
