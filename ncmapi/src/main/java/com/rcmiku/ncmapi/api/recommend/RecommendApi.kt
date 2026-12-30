package com.rcmiku.ncmapi.api.recommend

import com.rcmiku.ncmapi.api.apiGet
import com.rcmiku.ncmapi.api.apiPost
import com.rcmiku.ncmapi.model.*

object RecommendApi {
    suspend fun recommendSongs(): Result<DailySongsResponse> =
        apiGet("/recommend/songs")

    suspend fun recommendPlaylist(): Result<RecommendPlaylistResponse> {
        val raw = apiGet<RecommendRawResponse>(
            "/personalized",
            mapOf("limit" to 10)
        ).getOrThrow()
        return Result.success(
            RecommendPlaylistResponse(
                result = raw.result,
                recommend = raw.result
            )
        )
    }

    suspend fun personalizedPlaylist(): Result<PersonalizedPlaylistResponse> =
        apiGet("/personalized", mapOf("limit" to 10))

    suspend fun newAlbum(): Result<NewAlbumResponse> =
        apiGet("/album/new", mapOf("limit" to 10))

    suspend fun intelligenceTracks(
        songId: Long,
        playlistId: Long,
        startMusicId: Long = songId,
        count: Int = 50
    ): Result<List<IntelligenceTrack>> =
        apiGet<IntelligenceListResponse>(
            "/playmode/intelligence/list",
            mapOf(
                "songId" to songId,
                "playlistId" to playlistId,
                "startMusicId" to startMusicId,
                "count" to count
            )
        ).map { response ->
            response.data.mapNotNull { item ->
                val song = item.songInfo ?: return@mapNotNull null
                if (song.id <= 0L) null else IntelligenceTrack(song = song, recommended = item.recommended)
            }
        }

    suspend fun intelligenceList(
        songId: Long,
        playlistId: Long,
        startMusicId: Long = songId,
        count: Int = 50
    ): Result<List<Song>> =
        intelligenceTracks(
            songId = songId,
            playlistId = playlistId,
            startMusicId = startMusicId,
            count = count
        ).map { tracks -> tracks.map { it.song } }

    suspend fun recommendDislike(songId: Long): Result<ApiCodeResponse> =
        apiPost("/recommend/dislike", mapOf("songId" to songId))

    suspend fun fmTrash(songId: Long): Result<ApiCodeResponse> =
        apiPost("/fm_trash", mapOf("songId" to songId))

    @kotlinx.serialization.Serializable
    data class RecommendRawResponse(
        val result: List<Playlist> = emptyList()
    )
}
