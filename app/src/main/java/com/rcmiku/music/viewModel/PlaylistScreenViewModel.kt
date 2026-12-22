package com.rcmiku.music.viewModel

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.account.PlayManipulateType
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
) : ViewModel() {
    private val playlistId = savedStateHandle.get<Long>("playlistId")
    private val limit = savedStateHandle.get<Int>("limit")
    private val noCache = savedStateHandle.get<Boolean>("noCache") ?: false
    private val _playlistDetail = MutableStateFlow<PlaylistDetailResponse?>(null)
    val playlistDetail: StateFlow<PlaylistDetailResponse?> = _playlistDetail.asStateFlow()

    private val _playlistInfo = MutableStateFlow<PlaylistInfoResponse?>(null)
    val playlistInfo: StateFlow<PlaylistInfoResponse?> = _playlistInfo.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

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
            if (noCache) {
                fetchWithObserver()
            } else {
                refresh()
            }
        }
    }

    fun refresh() {
        val pid = playlistId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            if (noCache) {
                _playlistDetail.value = PlaylistApi.playlistV6Detail(id = pid).getOrNull()
            } else {
                _playlistDetail.value = PlaylistApi.playlistDetail(
                    id = pid,
                    limit = limit ?: 1000
                ).getOrNull()
                _playlistInfo.value = PlaylistApi.playlistInfo(pid).getOrNull()
            }
            _isRefreshing.value = false
        }
    }

    private fun fetchWithObserver() {
        viewModelScope.launch {
            context.favoriteSongIdsDatastore.data.distinctUntilChanged().collectLatest {
                playlistId?.let { pid ->
                    AccountApi.favoriteSongLikeChange().onSuccess {
                        _playlistDetail.value = PlaylistApi.playlistV6Detail(id = pid).getOrNull()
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
            playlistId?.let { id ->
                PlaylistApi.playlistSub(id = id, isSub = isSub)
                    .onSuccess {
                        fetchPlaylistInfo()
                        LibraryRefreshBus.notifyChanged()
                        Toast.makeText(
                            context,
                            if (isSub) "已收藏歌单" else "已取消收藏歌单",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: if (isSub) "收藏歌单失败" else "取消收藏失败",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
        }
    }

    suspend fun removeTracks(songIds: List<Long>): Result<Unit> {
        val pid = playlistId ?: return Result.failure(IllegalArgumentException("歌单 ID 无效"))
        return AccountApi.playlistManipulate(
            playlistId = pid,
            songIds = songIds,
            manipulateType = PlayManipulateType.DEL
        ).map { Unit }.onSuccess {
            LibraryRefreshBus.notifyChanged()
            refresh()
        }
    }

    suspend fun unlikeTracks(songIds: List<Long>, currentUserId: Long): Result<Int> {
        val validIds = songIds.filter { it > 0L }.distinct()
        if (validIds.isEmpty()) return Result.failure(IllegalArgumentException("未选择有效在线歌曲"))
        var removedCount = 0
        validIds.forEach { sid ->
            AccountApi.songLike(like = false, songId = sid, userId = currentUserId)
                .onSuccess {
                    FavoriteSongIdsUtil.removeSongId(context, sid)
                    removedCount++
                }
        }
        return if (removedCount > 0) {
            LibraryRefreshBus.notifyChanged()
            refresh()
            Result.success(removedCount)
        } else {
            Result.failure(IllegalStateException("取消红心失败，请检查网络或登录状态"))
        }
    }

    suspend fun deletePlaylist(currentUserId: Long): Result<Unit> {
        val pid = playlistId ?: return Result.failure(IllegalArgumentException("歌单 ID 无效"))
        if (checkIsLikedPlaylist(currentUserId)) {
            return Result.failure(IllegalStateException("「我喜欢的音乐」不支持删除"))
        }
        return AccountApi.playlistDelete(playlistId = pid, isLikedPlaylist = false)
            .map { Unit }
            .onSuccess { LibraryRefreshBus.notifyChanged() }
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
