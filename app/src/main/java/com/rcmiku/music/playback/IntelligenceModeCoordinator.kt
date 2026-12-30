package com.rcmiku.music.playback

import android.content.Context
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.IntelligenceHistoryStore
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.account.UserPlaylistType
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.api.recommend.RecommendApi
import com.rcmiku.ncmapi.model.IntelligenceTrack
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import kotlinx.coroutines.flow.first
import kotlin.random.Random

data class IntelligenceLaunchResult(
    val playlistId: Long,
    val songs: List<Song>,
    val seedPoolTracks: List<Song>
)

/**
 * Single shared Heartbeat (Intelligence) mode orchestrator used by Home, Library,
 * Liked Playlist, and PlaybackService rolling auto-append.
 */
object IntelligenceModeCoordinator {

    suspend fun launchFromHome(
        context: Context,
        currentOnlineSongId: Long?
    ): Result<IntelligenceLaunchResult> = runCatching {
        if (!CookieProvider.isLoggedIn()) {
            error("请先登录网易云账号")
        }
        val account = AccountApi.accountInfo().getOrThrow()
        val uid = account.profile.userId.takeIf { it > 0L } ?: account.account.id
        if (uid <= 0L) error("未获取到用户信息")

        val playlists = AccountApi.userPlaylist(uid, UserPlaylistType.CREATE)
            .getOrThrow().data.playlist
        val likedPlaylist = playlists.firstOrNull { it.specialType == 5 }
            ?: playlists.firstOrNull()
            ?: error("未找到「我喜欢的音乐」歌单")

        val tracks = PlaylistApi.playlistV6Detail(likedPlaylist.id)
            .getOrThrow().playlist.getAllTracks()
        if (tracks.isEmpty()) error("「我喜欢的音乐」中还没有歌曲")

        launchFromTracks(
            context = context,
            playlistId = likedPlaylist.id,
            likedTracks = tracks,
            currentOnlineSongId = currentOnlineSongId
        ).getOrThrow()
    }

    suspend fun launchFromPlaylistId(
        context: Context,
        playlistId: Long,
        currentOnlineSongId: Long?
    ): Result<IntelligenceLaunchResult> = runCatching {
        val tracks = PlaylistApi.playlistV6Detail(playlistId)
            .getOrThrow().playlist.getAllTracks()
        if (tracks.isEmpty()) error("「我喜欢的音乐」中还没有歌曲")
        launchFromTracks(
            context = context,
            playlistId = playlistId,
            likedTracks = tracks,
            currentOnlineSongId = currentOnlineSongId
        ).getOrThrow()
    }

    suspend fun launchFromTracks(
        context: Context,
        playlistId: Long,
        likedTracks: List<Song>,
        currentOnlineSongId: Long?,
        random: Random = Random.Default
    ): Result<IntelligenceLaunchResult> = runCatching {
        if (likedTracks.isEmpty()) error("歌单暂无歌曲")
        val blocked = DislikedTrackRepository.observeIds(context).first()
        val blockedArtists = DislikedTrackRepository.observeArtistIds(context).first()
        val recentPlayed = IntelligenceHistoryStore.getRecentPlayedIds(context)
        val recentSeeds = IntelligenceHistoryStore.getRecentSeedIds(context)

        val currentEligibleSong = currentOnlineSongId?.let { id ->
            likedTracks.firstOrNull { song ->
                song.id == id &&
                    song.id !in blocked &&
                    song.ar.none { it.id in blockedArtists }
            }
        }

        // Keep currently playing liked song at index 0 (never cut off playback),
        // yet actively rotate the API seed when that song was already used as a seed recently.
        val seedChoice: Pair<Song, Boolean> = when {
            currentEligibleSong != null && currentEligibleSong.id !in recentSeeds -> {
                currentEligibleSong to false
            }
            currentEligibleSong != null -> {
                val (rotated, reset) = IntelligenceQueuePlanner.pickNextSeed(
                    likedTracks = likedTracks,
                    blockedSongIds = blocked,
                    blockedArtistIds = blockedArtists,
                    recentSeedIds = recentSeeds,
                    excludeSongIds = setOf(currentEligibleSong.id),
                    random = random
                )
                (rotated ?: currentEligibleSong) to reset
            }
            else -> {
                val (picked, reset) = IntelligenceQueuePlanner.pickNextSeed(
                    likedTracks = likedTracks,
                    blockedSongIds = blocked,
                    blockedArtistIds = blockedArtists,
                    recentSeedIds = recentSeeds,
                    random = random
                )
                (picked ?: likedTracks.first()) to reset
            }
        }

        val (primarySeed, didResetPool) = seedChoice
        IntelligenceHistoryStore.recordSeed(context, primarySeed.id, resetFirst = didResetPool)

        val rawBatch = fetchWithOptionalSingleRetry(
            context = context,
            playlistId = playlistId,
            likedTracks = likedTracks,
            primarySeed = primarySeed,
            blocked = blocked,
            blockedArtists = blockedArtists,
            recentPlayed = recentPlayed,
            recentSeeds = if (didResetPool) listOf(primarySeed.id) else (recentSeeds + primarySeed.id),
            excludeSongIds = listOfNotNull(currentEligibleSong?.id).toSet(),
            random = random
        )

        val arranged = IntelligenceQueuePlanner.arrangeTracks(
            rawTracks = rawBatch,
            blockedSongIds = blocked,
            blockedArtistIds = blockedArtists,
            recentPlayedIds = recentPlayed,
            keepFirstSong = currentEligibleSong,
            random = random
        ).ifEmpty { listOfNotNull(currentEligibleSong ?: primarySeed) }

        IntelligenceLaunchResult(
            playlistId = playlistId,
            songs = arranged,
            seedPoolTracks = likedTracks
        )
    }

    suspend fun fetchAppendBatch(
        context: Context,
        playlistId: Long,
        seedPoolTracks: List<Song>,
        existingQueueIds: Set<Long>,
        random: Random = Random.Default
    ): Result<List<Song>> = runCatching {
        val pool = seedPoolTracks.ifEmpty {
            PlaylistApi.playlistV6Detail(playlistId)
                .getOrThrow().playlist.getAllTracks()
        }
        if (pool.isEmpty()) error("心动种子歌单为空")
        val blocked = DislikedTrackRepository.observeIds(context).first()
        val blockedArtists = DislikedTrackRepository.observeArtistIds(context).first()
        val recentPlayed = IntelligenceHistoryStore.getRecentPlayedIds(context)
        val recentSeeds = IntelligenceHistoryStore.getRecentSeedIds(context)

        val (seed, didReset) = IntelligenceQueuePlanner.pickNextSeed(
            likedTracks = pool,
            blockedSongIds = blocked,
            blockedArtistIds = blockedArtists,
            recentSeedIds = recentSeeds,
            excludeSongIds = existingQueueIds,
            random = random
        )
        val chosenSeed = seed ?: error("没有可用心动种子歌曲")
        IntelligenceHistoryStore.recordSeed(context, chosenSeed.id, resetFirst = didReset)

        val rawBatch = fetchWithOptionalSingleRetry(
            context = context,
            playlistId = playlistId,
            likedTracks = pool,
            primarySeed = chosenSeed,
            blocked = blocked,
            blockedArtists = blockedArtists,
            recentPlayed = recentPlayed,
            recentSeeds = if (didReset) listOf(chosenSeed.id) else (recentSeeds + chosenSeed.id),
            excludeSongIds = existingQueueIds,
            random = random
        )

        IntelligenceQueuePlanner.arrangeTracks(
            rawTracks = rawBatch,
            blockedSongIds = blocked,
            blockedArtistIds = blockedArtists,
            recentPlayedIds = recentPlayed,
            excludeSongIds = existingQueueIds,
            keepFirstSong = null,
            random = random
        )
    }

    private suspend fun fetchWithOptionalSingleRetry(
        context: Context,
        playlistId: Long,
        likedTracks: List<Song>,
        primarySeed: Song,
        blocked: Set<Long>,
        blockedArtists: Set<Long>,
        recentPlayed: List<Long>,
        recentSeeds: List<Long>,
        excludeSongIds: Set<Long>,
        random: Random
    ): List<IntelligenceTrack> {
        val firstBatch = RecommendApi.intelligenceTracks(
            songId = primarySeed.id,
            playlistId = playlistId,
            startMusicId = primarySeed.id,
            count = IntelligenceQueuePlanner.DEFAULT_FETCH_COUNT
        ).getOrThrow()

        val freshCount = IntelligenceQueuePlanner.countFreshTracks(
            rawTracks = firstBatch,
            blockedSongIds = blocked,
            blockedArtistIds = blockedArtists,
            recentPlayedIds = recentPlayed,
            excludeSongIds = excludeSongIds
        )
        if (freshCount >= IntelligenceQueuePlanner.MIN_FRESH_BEFORE_RETRY ||
            likedTracks.size < IntelligenceQueuePlanner.MIN_SEED_POOL_FOR_RETRY
        ) {
            return firstBatch
        }

        // At most one extra retry with a different seed when fresh tracks are scarce.
        val (secondSeed, secondReset) = IntelligenceQueuePlanner.pickNextSeed(
            likedTracks = likedTracks,
            blockedSongIds = blocked,
            blockedArtistIds = blockedArtists,
            recentSeedIds = recentSeeds,
            excludeSongIds = excludeSongIds + primarySeed.id,
            random = random
        )
        if (secondSeed == null || secondSeed.id == primarySeed.id) {
            return firstBatch
        }
        IntelligenceHistoryStore.recordSeed(context, secondSeed.id, resetFirst = secondReset)
        val secondBatch = RecommendApi.intelligenceTracks(
            songId = secondSeed.id,
            playlistId = playlistId,
            startMusicId = secondSeed.id,
            count = IntelligenceQueuePlanner.DEFAULT_FETCH_COUNT
        ).getOrDefault(emptyList())

        return firstBatch + secondBatch
    }
}
