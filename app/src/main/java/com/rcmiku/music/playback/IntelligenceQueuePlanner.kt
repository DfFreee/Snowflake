package com.rcmiku.music.playback

import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.ncmapi.model.IntelligenceTrack
import com.rcmiku.ncmapi.model.Song
import kotlin.random.Random

/**
 * Pure JVM-testable planning, shuffling, interleaving, soft-demotion, seed rotation,
 * auto-append gating, and queue-trim rules for Heartbeat (Intelligence) mode.
 */
object IntelligenceQueuePlanner {

    const val MAX_RECENT_PLAYED_IDS = 150
    const val MAX_RECENT_SEED_IDS = 15
    const val DEFAULT_FETCH_COUNT = 50
    const val APPEND_TRIGGER_REMAINING = 5
    const val MIN_APPEND_COOLDOWN_MS = 8_000L
    const val MAX_CONSECUTIVE_APPEND_FAILURES = 2
    const val QUEUE_TRIM_THRESHOLD = 180
    const val MIN_CURRENT_INDEX_FOR_TRIM = 60
    const val QUEUE_KEEP_BEFORE_CURRENT = 30
    const val MIN_FRESH_BEFORE_RETRY = 8
    const val MIN_SEED_POOL_FOR_RETRY = 5

    /**
     * Appends [newId] to a FIFO-ordered unique list capped at [maxSize] (head = oldest, tail = newest).
     * Re-visiting an existing ID moves it to the tail so recency order stays exact.
     */
    fun appendFifoUnique(
        existing: List<Long>,
        newId: Long,
        maxSize: Int
    ): List<Long> {
        if (newId <= 0L || maxSize <= 0) return existing.takeLast(maxSize.coerceAtLeast(0))
        val updated = existing.filter { it > 0L && it != newId } + newId
        return if (updated.size > maxSize) updated.takeLast(maxSize) else updated
    }

    /**
     * Picks a seed song from [likedTracks] avoiding blacklisted items and [recentSeedIds].
     * Returns `(seedSong, didResetSeedPool)`.
     */
    fun pickNextSeed(
        likedTracks: List<Song>,
        blockedSongIds: Set<Long>,
        blockedArtistIds: Set<Long>,
        recentSeedIds: List<Long>,
        excludeSongIds: Set<Long> = emptySet(),
        random: Random = Random.Default
    ): Pair<Song?, Boolean> {
        val eligibleAll = likedTracks.filter { song ->
            song.id > 0L &&
                song.id !in blockedSongIds &&
                song.ar.none { it.id in blockedArtistIds }
        }
        if (eligibleAll.isEmpty()) return null to false

        val eligiblePreferred = eligibleAll.filterNot { it.id in excludeSongIds }
        val basePool = if (eligiblePreferred.isNotEmpty()) eligiblePreferred else eligibleAll
        val recentSet = recentSeedIds.toSet()
        val unvisited = basePool.filterNot { it.id in recentSet }
        return if (unvisited.isNotEmpty()) {
            unvisited[random.nextInt(unvisited.size)] to false
        } else {
            // Every eligible song has been used as a seed recently -> reset rotation cleanly.
            basePool[random.nextInt(basePool.size)] to true
        }
    }

    /**
     * Counts unique, non-blocked, non-queued tracks that are not in [recentPlayedIds].
     */
    fun countFreshTracks(
        rawTracks: List<IntelligenceTrack>,
        blockedSongIds: Set<Long>,
        blockedArtistIds: Set<Long>,
        recentPlayedIds: List<Long>,
        excludeSongIds: Set<Long> = emptySet()
    ): Int {
        val recentSet = recentPlayedIds.toSet()
        return rawTracks
            .asSequence()
            .map { it.song }
            .filter { song ->
                song.id > 0L &&
                    song.id !in blockedSongIds &&
                    song.id !in excludeSongIds &&
                    song.ar.none { it.id in blockedArtistIds } &&
                    song.id !in recentSet
            }
            .distinctBy { it.id }
            .count()
    }

    /**
     * Builds an ordered playback batch using:
     * 1) Blacklist + queue exclusion + ID deduplication
     * 2) Soft demotion of [recentPlayedIds] (fresh tracks first; recent tracks appended oldest-first)
     * 3) Independent shuffling inside fresh-new (`recommended == true`) and fresh-liked groups
     * 4) 2:1 new-first interleaving (`N, N, L, N, N, L...`) so sessions feel fresh yet familiar
     * 5) Optional pinned [keepFirstSong] at index 0 without interrupting current playback
     */
    fun arrangeTracks(
        rawTracks: List<IntelligenceTrack>,
        blockedSongIds: Set<Long>,
        blockedArtistIds: Set<Long>,
        recentPlayedIds: List<Long>,
        excludeSongIds: Set<Long> = emptySet(),
        keepFirstSong: Song? = null,
        random: Random = Random.Default
    ): List<Song> {
        val pinnedId = keepFirstSong?.id?.takeIf { it > 0L }
        val filteredSongsById = linkedMapOf<Long, IntelligenceTrack>()

        val validTracks = rawTracks.filter { it.song.id > 0L }
        val allowedSongIds = DislikedTrackFilter.filterSongs(
            songs = validTracks.map { it.song },
            dislikedIds = blockedSongIds,
            dislikedArtistIds = blockedArtistIds
        ).mapTo(HashSet()) { it.id }

        for (item in validTracks) {
            val id = item.song.id
            if (id !in allowedSongIds) continue
            if (id in excludeSongIds) continue
            if (pinnedId != null && id == pinnedId) continue
            val existing = filteredSongsById[id]
            if (existing == null || (!existing.recommended && item.recommended)) {
                filteredSongsById[id] = item
            }
        }

        val recentRank = HashMap<Long, Int>(recentPlayedIds.size)
        recentPlayedIds.forEachIndexed { idx, id ->
            // Lower index = played longer ago (preferred first during soft-demotion fallback).
            recentRank[id] = idx
        }

        val freshNew = mutableListOf<Song>()
        val freshLiked = mutableListOf<Song>()
        val recentTracks = mutableListOf<Song>()

        for (item in filteredSongsById.values) {
            if (item.song.id in recentRank) {
                recentTracks.add(item.song)
            } else if (item.recommended) {
                freshNew.add(item.song)
            } else {
                freshLiked.add(item.song)
            }
        }

        freshNew.shuffle(random)
        freshLiked.shuffle(random)
        val interleavedFresh = interleaveTwoToOne(freshNew, freshLiked)
        val sortedRecent = recentTracks.sortedBy { recentRank[it.id] ?: Int.MAX_VALUE }

        return buildList {
            if (keepFirstSong != null && keepFirstSong.id > 0L) {
                add(keepFirstSong)
            }
            addAll(interleavedFresh)
            addAll(sortedRecent)
        }
    }

    /**
     * Interleaves `primary` (recommended new songs) and `secondary` (liked songs)
     * in a 2:1 ratio, draining whichever group remains cleanly once the other ends.
     */
    fun interleaveTwoToOne(primary: List<Song>, secondary: List<Song>): List<Song> {
        val result = ArrayList<Song>(primary.size + secondary.size)
        var i = 0
        var j = 0
        while (i < primary.size || j < secondary.size) {
            repeat(2) {
                if (i < primary.size) {
                    result.add(primary[i++])
                }
            }
            if (j < secondary.size) {
                result.add(secondary[j++])
            }
        }
        return result
    }

    /**
     * Gates rolling tail auto-append with remaining-count threshold, single-flight lock,
     * minimum cooldown, and consecutive-failure backoff.
     */
    fun shouldTriggerAutoAppend(
        isActive: Boolean,
        playlistId: Long?,
        mediaItemCount: Int,
        currentIndex: Int,
        inFlight: Boolean,
        lastAttemptElapsedMs: Long,
        nowElapsedMs: Long,
        consecutiveFailures: Int
    ): Boolean {
        if (!isActive || playlistId == null || playlistId <= 0L) return false
        if (inFlight) return false
        if (consecutiveFailures >= MAX_CONSECUTIVE_APPEND_FAILURES) return false
        if (mediaItemCount <= 0 || currentIndex !in 0 until mediaItemCount) return false
        val remaining = mediaItemCount - 1 - currentIndex
        if (remaining > APPEND_TRIGGER_REMAINING) return false
        if (lastAttemptElapsedMs > 0L && (nowElapsedMs - lastAttemptElapsedMs) < MIN_APPEND_COOLDOWN_MS) {
            return false
        }
        return true
    }

    /**
     * Computes a safe head-trim range `[0, removeCount)` to prevent unbounded queue growth
     * while preserving at least [QUEUE_KEEP_BEFORE_CURRENT] tracks behind [currentIndex].
     */
    fun computeTrimRange(mediaItemCount: Int, currentIndex: Int): IntRange? {
        if (mediaItemCount <= QUEUE_TRIM_THRESHOLD) return null
        if (currentIndex <= MIN_CURRENT_INDEX_FOR_TRIM) return null
        val removeCount = currentIndex - QUEUE_KEEP_BEFORE_CURRENT
        if (removeCount <= 0 || removeCount >= mediaItemCount) return null
        return 0 until removeCount
    }
}
