package com.rcmiku.music.viewModel

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.account.UserPlaylistType
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.api.recommend.RecommendApi
import com.rcmiku.ncmapi.model.DailySongsData
import com.rcmiku.ncmapi.model.DailySongsResponse
import com.rcmiku.ncmapi.model.RecommendPlaylistResponse
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class IntelligenceLaunchResult(
    val playlistId: Long,
    val songs: List<Song>
)

@HiltViewModel
class HomeScreenViewModel @Inject constructor(@ApplicationContext private val context: Context) :
    ViewModel() {

    private val cachedRecommendSongsKey = stringPreferencesKey("cachedRecommendSongs")
    private val cachedRecommendPlaylistKey = stringPreferencesKey("cachedRecommendPlaylist")

    private val _rawRecommendSongs =
        MutableStateFlow<Result<DailySongsResponse>?>(null)

    val dislikedIds: StateFlow<Set<Long>> =
        DislikedTrackRepository.observeIds(context)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val dislikedArtistIds: StateFlow<Set<Long>> =
        DislikedTrackRepository.observeArtistIds(context)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val recommendSongs: StateFlow<Result<DailySongsResponse>?> =
        combine(_rawRecommendSongs, dislikedIds, dislikedArtistIds) { rawResult, blockedIds, blockedArtists ->
            rawResult?.map { response ->
                response.copy(
                    data = DailySongsData(
                        dailySongs = DislikedTrackFilter.filterSongs(
                            response.data.dailySongs,
                            blockedIds,
                            blockedArtists
                        )
                    )
                )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _recommendPlaylist =
        MutableStateFlow<Result<RecommendPlaylistResponse>?>(null)
    val recommendPlaylist: StateFlow<Result<RecommendPlaylistResponse>?> =
        _recommendPlaylist.asStateFlow()

    private fun fetchRecommendSongs() {
        viewModelScope.launch {
            val result = RecommendApi.recommendSongs()
            result.onSuccess { response ->
                _rawRecommendSongs.value = result
                context.dataStore.edit { preferences ->
                    preferences[cachedRecommendSongsKey] = json.encodeToString(response)
                }
            }
            if (result.isFailure && _rawRecommendSongs.value == null) {
                _rawRecommendSongs.value = result
            }
        }
    }

    private fun fetchFavoriteSongIds() {
        viewModelScope.launch {
            AccountApi.favoriteSongIds().getOrNull()?.ids?.let {
                FavoriteSongIdsUtil.updateSongIds(context, it)
            }
        }
    }

    private fun fetchRecommendPlaylist() {
        viewModelScope.launch {
            val result = RecommendApi.recommendPlaylist()
            result.onSuccess { response ->
                _recommendPlaylist.value = result
                context.dataStore.edit { preferences ->
                    preferences[cachedRecommendPlaylistKey] = json.encodeToString(response)
                }
            }
            if (result.isFailure && _recommendPlaylist.value == null) {
                _recommendPlaylist.value = result
            }
        }
    }

    private suspend fun loadCachedData() {
        context.dataStore.data.first().let { preferences ->
            preferences[cachedRecommendSongsKey]?.let { cached ->
                runCatching { json.decodeFromString<DailySongsResponse>(cached) }
                    .onSuccess { _rawRecommendSongs.value = Result.success(it) }
            }
            preferences[cachedRecommendPlaylistKey]?.let { cached ->
                runCatching { json.decodeFromString<RecommendPlaylistResponse>(cached) }
                    .onSuccess { _recommendPlaylist.value = Result.success(it) }
            }
        }
    }

    suspend fun loadIntelligenceQueue(currentOnlineSongId: Long?): Result<IntelligenceLaunchResult> =
        runCatching {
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

            val blocked = DislikedTrackRepository.observeIds(context).first()
            val blockedArtists = DislikedTrackRepository.observeArtistIds(context).first()
            val seedSong = tracks.firstOrNull { it.id == currentOnlineSongId }
                ?: tracks.filterNot { it.id in blocked || it.ar.any { a -> a.id in blockedArtists } }.randomOrNull()
                ?: tracks.first()

            val intelligenceSongs = RecommendApi.intelligenceList(
                songId = seedSong.id,
                playlistId = likedPlaylist.id,
                startMusicId = seedSong.id,
                count = 50
            ).getOrThrow()

            val filtered = DislikedTrackFilter.filterSongs(intelligenceSongs, blocked, blockedArtists)
            val finalSongs = if (filtered.isNotEmpty()) filtered else listOf(seedSong)
            IntelligenceLaunchResult(playlistId = likedPlaylist.id, songs = finalSongs)
        }

    init {
        viewModelScope.launch {
            loadCachedData()
            fetchRecommendSongs()
            fetchRecommendPlaylist()
            fetchFavoriteSongIds()
        }
    }

    fun refresh() {
        fetchRecommendSongs()
        fetchRecommendPlaylist()
        fetchFavoriteSongIds()
    }
}
