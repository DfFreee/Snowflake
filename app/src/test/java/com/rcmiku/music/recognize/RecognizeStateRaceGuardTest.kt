package com.rcmiku.music.recognize

import com.rcmiku.ncmapi.api.recognize.AudioMatchCandidate
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizeStateRaceGuardTest {

    private fun candidate(id: Long, title: String, matchScore: Int = 100): AudioMatchCandidate =
        AudioMatchCandidate(
            song = Song(
                id = id,
                name = title,
                ar = listOf(Artist(id = id * 10, name = "Artist $id")),
                al = SongAlbum(id = id * 100, name = "Album $id")
            ),
            startTimeMs = 0L,
            matchScore = matchScore
        )

    @Test
    fun canEmitListening_blocksTrailingFramesAfterTerminalOrStop() {
        assertTrue(RecognizeStateGuard.canEmitListening(stopping = false, terminalReached = false))
        assertFalse(RecognizeStateGuard.canEmitListening(stopping = true, terminalReached = false))
        assertFalse(RecognizeStateGuard.canEmitListening(stopping = false, terminalReached = true))
        assertFalse(RecognizeStateGuard.canEmitListening(stopping = true, terminalReached = true))
    }

    @Test
    fun deduplicateTopCandidates_removesDuplicatesAndCapsAtFive() {
        val raw = listOf(
            candidate(1L, "Song 1"),
            candidate(2L, "Song 2"),
            candidate(1L, "Song 1 Dup"),
            candidate(3L, "Song 3"),
            candidate(4L, "Song 4"),
            candidate(2L, "Song 2 Dup"),
            candidate(5L, "Song 5"),
            candidate(6L, "Song 6"),
            candidate(7L, "Song 7")
        )

        val result = RecognizeStateGuard.deduplicateTopCandidates(raw)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), result.map { it.song.id })
        assertEquals("Song 1", result.first().song.name)
    }

    @Test
    fun deduplicateTopCandidates_handlesEmptyAndCustomLimit() {
        assertTrue(RecognizeStateGuard.deduplicateTopCandidates(emptyList()).isEmpty())
        val raw = listOf(candidate(10L, "A"), candidate(20L, "B"), candidate(30L, "C"))
        assertEquals(listOf(10L, 20L), RecognizeStateGuard.deduplicateTopCandidates(raw, limit = 2).map { it.song.id })
        assertTrue(RecognizeStateGuard.deduplicateTopCandidates(raw, limit = 0).isEmpty())
    }
}
