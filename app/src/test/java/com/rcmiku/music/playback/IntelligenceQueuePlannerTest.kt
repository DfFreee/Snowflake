package com.rcmiku.music.playback

import androidx.media3.common.Player
import com.rcmiku.music.data.IntelligenceHistoryStore
import com.rcmiku.music.extensions.setIntelligencePlaylist
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.IntelligenceTrack
import com.rcmiku.ncmapi.model.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import android.app.Application
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IntelligenceQueuePlannerTest {

    private fun song(id: Long, artistId: Long = id * 10): Song = Song(
        id = id,
        name = "Song $id",
        ar = listOf(Artist(id = artistId, name = "Artist $artistId"))
    )

    @After
    fun tearDown() {
        IntelligenceModeState.setOnExitListener(null)
        IntelligenceModeState.exitSession()
    }

    @Test
    fun interleavesNewAndLikedTracksTwoToOneAndSoftDemotesRecentOldestFirst() {
        val raw = listOf(
            IntelligenceTrack(song(1), recommended = true),
            IntelligenceTrack(song(2), recommended = true),
            IntelligenceTrack(song(3), recommended = true),
            IntelligenceTrack(song(4), recommended = false),
            IntelligenceTrack(song(5), recommended = false),
            // Duplicate of song 1 should dedupe cleanly
            IntelligenceTrack(song(1), recommended = true),
            // Blacklisted song 6
            IntelligenceTrack(song(6), recommended = true),
            // Recent songs: 10 is older than 11
            IntelligenceTrack(song(11), recommended = true),
            IntelligenceTrack(song(10), recommended = false)
        )

        val arranged = IntelligenceQueuePlanner.arrangeTracks(
            rawTracks = raw,
            blockedSongIds = setOf(6L),
            blockedArtistIds = emptySet(),
            recentPlayedIds = listOf(10L, 11L),
            keepFirstSong = song(99),
            random = Random(42)
        )

        // Pinned song stays at index 0
        assertEquals(99L, arranged.first().id)
        // Fresh tracks (3 new + 2 liked = 5) come strictly BEFORE recent tracks (10, 11)
        val freshIds = arranged.subList(1, 6).map { it.id }
        assertTrue(freshIds.containsAll(listOf(1L, 2L, 3L, 4L, 5L)))
        assertFalse(6L in arranged.map { it.id })
        assertEquals(arranged.size, arranged.map { it.id }.distinct().size)

        // 2:1 new-first rhythm: indices 0,1 are new; index 2 is liked; index 3 is new; index 4 is liked
        val newSet = setOf(1L, 2L, 3L)
        val likedSet = setOf(4L, 5L)
        assertTrue(freshIds[0] in newSet)
        assertTrue(freshIds[1] in newSet)
        assertTrue(freshIds[2] in likedSet)
        assertTrue(freshIds[3] in newSet)
        assertTrue(freshIds[4] in likedSet)

        // Soft demotion keeps recent tracks at the tail ordered oldest-played first (10 before 11)
        assertEquals(listOf(10L, 11L), arranged.subList(6, 8).map { it.id })
    }

    @Test
    fun smallPlaylistSoftDemotionNeverReturnsEmptyList() {
        val raw = listOf(
            IntelligenceTrack(song(1), recommended = false),
            IntelligenceTrack(song(2), recommended = false)
        )
        val arranged = IntelligenceQueuePlanner.arrangeTracks(
            rawTracks = raw,
            blockedSongIds = emptySet(),
            blockedArtistIds = emptySet(),
            recentPlayedIds = listOf(2L, 1L),
            random = Random(1)
        )
        assertEquals(listOf(2L, 1L), arranged.map { it.id })
    }

    @Test
    fun seedRotationAvoidsRecentSeedsAndResetsWhenExhausted() {
        val liked = (1L..5L).map { song(it) }
        val (picked, reset) = IntelligenceQueuePlanner.pickNextSeed(
            likedTracks = liked,
            blockedSongIds = emptySet(),
            blockedArtistIds = emptySet(),
            recentSeedIds = listOf(1L, 2L, 3L, 4L),
            random = Random(0)
        )
        assertFalse(reset)
        assertEquals(5L, picked?.id)

        val (rotated, didReset) = IntelligenceQueuePlanner.pickNextSeed(
            likedTracks = liked,
            blockedSongIds = emptySet(),
            blockedArtistIds = emptySet(),
            recentSeedIds = listOf(1L, 2L, 3L, 4L, 5L),
            random = Random(7)
        )
        assertTrue(didReset)
        assertNotNull(rotated)
    }

    @Test
    fun fifoHistoryCapsAt150PlayedAnd15SeedsAndRoundTripsJson() {
        var played = emptyList<Long>()
        for (id in 1L..165L) {
            played = IntelligenceQueuePlanner.appendFifoUnique(
                existing = played,
                newId = id,
                maxSize = IntelligenceQueuePlanner.MAX_RECENT_PLAYED_IDS
            )
        }
        assertEquals(150, played.size)
        assertEquals(16L, played.first())
        assertEquals(165L, played.last())

        // Revisiting an older ID bumps it to tail without growing list
        played = IntelligenceQueuePlanner.appendFifoUnique(played, 16L, 150)
        assertEquals(150, played.size)
        assertEquals(17L, played.first())
        assertEquals(16L, played.last())

        val encoded = IntelligenceHistoryStore.encodeIds(played)
        assertEquals(played, IntelligenceHistoryStore.decodeIds(encoded))
    }

    @Test
    fun autoAppendTriggerAndQueueTrimEnforceBoundaries() {
        // Remaining == 5 triggers append
        assertTrue(
            IntelligenceQueuePlanner.shouldTriggerAutoAppend(
                isActive = true,
                playlistId = 10L,
                mediaItemCount = 30,
                currentIndex = 24,
                inFlight = false,
                lastAttemptElapsedMs = 0L,
                nowElapsedMs = 1_000L,
                consecutiveFailures = 0
            )
        )
        // Remaining == 6 does NOT trigger
        assertFalse(
            IntelligenceQueuePlanner.shouldTriggerAutoAppend(
                isActive = true,
                playlistId = 10L,
                mediaItemCount = 30,
                currentIndex = 23,
                inFlight = false,
                lastAttemptElapsedMs = 0L,
                nowElapsedMs = 1_000L,
                consecutiveFailures = 0
            )
        )
        // Single-flight lock blocks concurrent append
        assertFalse(
            IntelligenceQueuePlanner.shouldTriggerAutoAppend(
                isActive = true,
                playlistId = 10L,
                mediaItemCount = 30,
                currentIndex = 28,
                inFlight = true,
                lastAttemptElapsedMs = 0L,
                nowElapsedMs = 20_000L,
                consecutiveFailures = 0
            )
        )
        // 8s cooldown enforced
        assertFalse(
            IntelligenceQueuePlanner.shouldTriggerAutoAppend(
                isActive = true,
                playlistId = 10L,
                mediaItemCount = 30,
                currentIndex = 28,
                inFlight = false,
                lastAttemptElapsedMs = 10_000L,
                nowElapsedMs = 17_999L,
                consecutiveFailures = 0
            )
        )
        // 2 consecutive failures triggers backoff pause
        assertFalse(
            IntelligenceQueuePlanner.shouldTriggerAutoAppend(
                isActive = true,
                playlistId = 10L,
                mediaItemCount = 30,
                currentIndex = 28,
                inFlight = false,
                lastAttemptElapsedMs = 0L,
                nowElapsedMs = 30_000L,
                consecutiveFailures = 2
            )
        )

        // Queue trim keeps 30 tracks behind currentIndex when > 180 and currentIndex > 60
        assertNull(IntelligenceQueuePlanner.computeTrimRange(180, 70))
        assertNull(IntelligenceQueuePlanner.computeTrimRange(190, 60))
        assertEquals(0 until 40, IntelligenceQueuePlanner.computeTrimRange(190, 70))
    }

    @Test
    fun setIntelligencePlaylistKeepsActiveTrueAndNormalPlaylistExitsSession() {
        var exitCallbackCount = 0
        IntelligenceModeState.setOnExitListener { exitCallbackCount++ }

        val stubPlayer = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                java.lang.Float.TYPE -> 0f
                java.lang.Double.TYPE -> 0.0
                else -> null
            }
        } as Player

        val queue = listOf(song(1), song(2))
        val pool = listOf(song(1), song(2), song(3))

        // Regression guard for LibraryScreen bug: setIntelligencePlaylist MUST keep active == true
        stubPlayer.setIntelligencePlaylist(songs = queue, sourceId = 888L, seedPoolTracks = pool)
        assertTrue(IntelligenceModeState.active.value)
        assertEquals(888L, IntelligenceModeState.playlistId)
        assertEquals(3, IntelligenceModeState.seedPoolTracks.size)

        // Switching to a regular playlist exits session and fires cancellation callback
        stubPlayer.setPlaylist(songs = listOf(song(9)), sourceId = 999L)
        assertFalse(IntelligenceModeState.active.value)
        assertNull(IntelligenceModeState.playlistId)
        assertTrue(IntelligenceModeState.seedPoolTracks.isEmpty())
        assertEquals(1, exitCallbackCount)
    }
}
