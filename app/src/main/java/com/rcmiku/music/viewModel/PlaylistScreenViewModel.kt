package com.rcmiku.music.viewModel

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.api.recommend.RecommendApi
import com.rcmiku.ncmapi.model.PlaylistDetailResponse
import com.rcmiku.ncmapi.model.PlaylistInfoResponse
import com.rcmiku.ncmapi.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure detector for whether a playlist represents the user's "我喜欢的音乐" liked music playlist.
 */
fun isLikedMusicPlaylist(
    noCache: Boolean,
    specialType: Int?,
    creatorUserId: Long?,
    currentUserId: Long,
    playlistName: String?
): Boolean {
    if (noCache) return true
    if (specialType == 5) return true
    return currentUserId > 0L &&
        creatorUserId == currentUserId &&
        playlistName?.endsWith("喜欢的音乐") == true
}

@HiltViewModel
class PlaylistScreenViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context
) :
    ViewModel() {
    private val playlistId = savedStateHandle.get<Long>("playlistId")
    private val limit = savedStateHandle.get<Int>("limit")
    private val noCache = savedStateHandle.get<Boolean>("noCache") ?: false
    private val _playlistDetail =
        MutableStateFlow<PlaylistDetailResponse?>(null)
    val playlistDetail: StateFlow<PlaylistDetailResponse?> =
        _playlistDetail.asStateFlow()

    private val _playlistInfo =
        MutableStateFlow<PlaylistInfoResponse?>(null)
    val playlistInfo: StateFlow<PlaylistInfoResponse?> =
        _playlistInfo.asStateFlow()

    val isNoCacheLiked: Boolean get() = noCache

    fun checkIsLikedPlaylist(currentUserId: Long): Boolean {
        val playlist = _playlistDetail.value?.playlist
        return isLikedMusicPlaylist(
            noCache = noCache,
            specialType = playlist?.specialType,
            creatorUserId = playlist?.creator?.userId,
            currentUserId = currentUserId,
            playlistName = playlist?.name
        )
    }

    init {
        viewModelScope.launch {
            if (noCache)
                fetchWithObserver()
            else
                playlistId?.let {
                    limit?.let {
                        _playlistDetail.value = PlaylistApi.playlistDetail(
                            id = playlistId,
                            limit = limit,
                        ).getOrNull()
                    }
                    fetchPlaylistInfo()
                }
        }
    }

    private fun fetchWithObserver() {
        viewModelScope.launch {
            context.favoriteSongIdsDatastore.data.distinctUntilChanged().collectLatest {
                playlistId?.let {
                    AccountApi.favoriteSongLikeChange().onSuccess {
                        _playlistDetail.value = PlaylistApi.playlistV6Detail(
                            id = playlistId,
                        ).getOrNull()
                    }
                }
            }
        }
    }

    private fun fetchPlaylistInfo() {
        viewModelScope.launch {
            playlistId?.let {
                _playlistInfo.value = PlaylistApi.playlistInfo(it).getOrNull()
            }
        }
    }

    fun playlistSub(isSub: Boolean) {
        viewModelScope.launch {
            playlistId?.let {
                PlaylistApi.playlistSub(id = it, isSub = isSub).onSuccess {
                    fetchPlaylistInfo()
                    LibraryRefreshBus.notifyChanged()
                }
            }
        }
    }

    suspend fun loadIntelligenceSongs(seedSongId: Long?): Result<List<Song>> = runCatching {
        val pid = playlistId ?: error("歌单 ID 无效")
        val tracks = _playlistDetail.value?.playlist?.getAllTracks().orEmpty()
        if (tracks.isEmpty()) error("歌单暂无歌曲")
        val blocked = DislikedTrackRepository.observeIds(context).first()
        val blockedArtists = DislikedTrackRepository.observeArtistIds(context).first()
        val seed = tracks.firstOrNull { it.id == seedSongId }
            ?: tracks.filterNot { it.id in blocked || it.ar.any { a -> a.id in blockedArtists } }.randomOrNull()
            ?: tracks.first()
        val list = RecommendApi.intelligenceList(
            songId = seed.id,
            playlistId = pid,
            startMusicId = seed.id,
            count = 50
        ).getOrThrow()
        DislikedTrackFilter.filterSongs(list, blocked, blockedArtists).ifEmpty { listOf(seed) }
    }

}