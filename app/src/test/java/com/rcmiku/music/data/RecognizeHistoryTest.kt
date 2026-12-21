package com.rcmiku.music.data

import com.rcmiku.ncmapi.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizeHistoryTest {

    @Test
    fun addDeduplicatesAndSortsNewestFirst() {
        val songA = Song(id = 1L, name = "Song A")
        val songB = Song(id = 2L, name = "Song B")

        var list = RecognizeHistoryStore.addEntry(
            emptyList(),
            RecognizeHistoryEntry(song = songA, startTimeMs = 1000L, timestamp = 100L)
        )
        list = RecognizeHistoryStore.addEntry(
            list,
            RecognizeHistoryEntry(song = songB, startTimeMs = 2000L, timestamp = 200L)
        )
        list = RecognizeHistoryStore.addEntry(
            list,
            RecognizeHistoryEntry(song = songA, startTimeMs = 5000L, timestamp = 300L)
        )

        assertEquals(listOf(1L, 2L), list.map { it.song.id })
        assertEquals(5000L, list.first().startTimeMs)
        assertEquals(300L, list.first().timestamp)
    }

    @Test
    fun removeAndIgnoreInvalidSongId() {
        val songA = Song(id = 10L, name = "Valid")
        val invalid = Song(id = 0L, name = "Invalid")

        var list = RecognizeHistoryStore.addEntry(
            emptyList(),
            RecognizeHistoryEntry(song = invalid, timestamp = 10L)
        )
        assertTrue(list.isEmpty())

        list = RecognizeHistoryStore.addEntry(
            list,
            RecognizeHistoryEntry(song = songA, timestamp = 20L)
        )
        assertEquals(1, list.size)

        list = RecognizeHistoryStore.removeEntry(list, 10L)
        assertTrue(list.isEmpty())
    }
}
