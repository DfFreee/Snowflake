package com.rcmiku.music.viewModel

import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.account.UserPlaylistType
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.api.recommend.RecommendApi
import com.rcmiku.ncmapi.model.FavoriteSongResponse
import com.rcmiku.ncmapi.model.Playlist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.UserInfoBatch
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryScreenViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : ViewModel() {
    private val cachedUserInfoKey = stringPreferencesKey("cachedUserInfo")
    private val cachedFavoriteSongKey = stringPreferencesKey("cachedFavoriteSong")
    private val cachedUserPlaylistsKey = stringPreferencesKey("cachedUserPlaylists")
    private val _userInfo = MutableStateFlow<UserInfoBatch?>(null)
    val userInfo: StateFlow<UserInfoBatch?> = _userInfo.asStateFlow()

    private val _favoriteSong = MutableStateFlow<FavoriteSongResponse?>(null)
    val favoriteSong: StateFlow<FavoriteSongResponse?> = _favoriteSong.asStateFlow()

    private val _userPlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    val userPlaylists: StateFlow<List<Playlist>> = _userPlaylists.asStateFlow()

    private var lastRefreshElapsedMs: Long = 0L

    init {
        viewModelScope.launch {
            context.dataStore.data.first().let { preferences ->
                preferences[cachedUserInfoKey]?.let { cached ->
                    runCatching { json.decodeFromString<UserInfoBatch>(cached) }
                        .onSuccess { _userInfo.value = it }
                }
                preferences[cachedFavoriteSongKey]?.let { cached ->
                    runCatching { json.decodeFromString<FavoriteSongResponse>(cached) }
                        .onSuccess { _favoriteSong.value = it }
                }
                preferences[cachedUserPlaylistsKey]?.let { cached ->
                    runCatching { json.decodeFromString<List<Playlist>>(cached) }
                        .onSuccess { _userPlaylists.value = it }
                }
            }
            observeUserIdChanges()
        }

        // Instant refresh whenever playlists, likes, or subscriptions change anywhere in the app
        viewModelScope.launch {
            LibraryRefreshBus.events.collect {
                val uid = _userInfo.value?.account?.profile?.userId ?: return@collect
                if (uid > 0L && CookieProvider.isLoggedIn()) {
                    lastRefreshElapsedMs = SystemClock.elapsedRealtime()
                    fetchFavoriteSong(uid)
                    fetchUserPlaylists(uid)
                }
            }
        }
    }

    fun fetchUserInfo() {
        viewModelScope.launch {
            AccountApi.accountInfo().onSuccess {
                _userInfo.value = it
                context.dataStore.edit { preferences -> preferences[cachedUserInfoKey] = json.encodeToString(it) }
                val uid = it.account.profile.userId
                if (uid > 0L) {
                    lastRefreshElapsedMs = SystemClock.elapsedRealtime()
                    fetchFavoriteSong(uid)
                    fetchUserPlaylists(uid)
                }
            }
        }
    }

    /**
     * Silently refresh playlists & liked count on ON_RESUME / tab re-entry with a 3s throttle.
     */
    fun refreshIfStale(minIntervalMs: Long = 3_000L) {
        if (!CookieProvider.isLoggedIn()) return
        val uid = _userInfo.value?.account?.profile?.userId ?: return
        if (uid <= 0L) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastRefreshElapsedMs < minIntervalMs) return
        lastRefreshElapsedMs = now
        fetchFavoriteSong(uid)
        fetchUserPlaylists(uid)
    }

    private fun fetchFavoriteSong(userId: Long) {
        viewModelScope.launch {
            AccountApi.favoriteSong(userId).onSuccess {
                _favoriteSong.value = it
                context.dataStore.edit { preferences -> preferences[cachedFavoriteSongKey] = json.encodeToString(it) }
            }
        }
    }

    private fun fetchUserPlaylists(userId: Long) {
        viewModelScope.launch {
            AccountApi.userPlaylist(
                userId = userId,
                userPlaylistType = UserPlaylistType.CREATE
            ).onSuccess { response ->
                val playlists = response.data.playlist
                _userPlaylists.value = playlists
                context.dataStore.edit { preferences -> preferences[cachedUserPlaylistsKey] = json.encodeToString(playlists) }
            }
        }
    }

    suspend fun loadIntelligenceFromFavorite(playlist: Playlist, currentSongId: Long?): Result<List<Song>> =
        runCatching {
            val tracks = PlaylistApi.playlistV6Detail(playlist.id)
                .getOrThrow().playlist.getAllTracks()
            if (tracks.isEmpty()) error("「我喜欢的音乐」中还没有歌曲")
            val blocked = DislikedTrackRepository.observeIds(context).first()
            val blockedArtists = DislikedTrackRepository.observeArtistIds(context).first()
            val seed = tracks.firstOrNull { it.id == currentSongId }
                ?: tracks.filterNot { it.id in blocked || it.ar.any { a -> a.id in blockedArtists } }.randomOrNull()
                ?: tracks.first()
            val intel = RecommendApi.intelligenceList(
                songId = seed.id,
                playlistId = playlist.id,
                startMusicId = seed.id,
                count = 50
            ).getOrThrow()
            DislikedTrackFilter.filterSongs(intel, blocked, blockedArtists).ifEmpty { listOf(seed) }
        }

    suspend fun createPlaylist(name: String, isPrivate: Boolean): Result<Long> =
        AccountApi.playlistCreate(name = name, isPrivate = isPrivate)
            .map { it.id }
            .onSuccess { LibraryRefreshBus.notifyChanged() }

    suspend fun deletePlaylist(playlist: Playlist, currentUserId: Long): Result<Unit> {
        if (!com.rcmiku.music.data.LibraryPlaylistRules.canDeletePlaylist(playlist, currentUserId)) {
            return Result.failure(IllegalStateException("「我喜欢的音乐」或他人歌单不支持删除"))
        }
        return AccountApi.playlistDelete(playlistId = playlist.id, isLikedPlaylist = false)
            .map { Unit }
            .onSuccess { LibraryRefreshBus.notifyChanged() }
    }

    suspend fun unsubscribePlaylist(playlistId: Long): Result<Unit> =
        PlaylistApi.playlistSub(id = playlistId, isSub = false)
            .map { Unit }
            .onSuccess { LibraryRefreshBus.notifyChanged() }

    fun clear() {
        _userInfo.value = null
        _favoriteSong.value = null
        _userPlaylists.value = emptyList()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeUserIdChanges() {
        viewModelScope.launch {
            userInfo
                .mapLatest { it?.account?.profile?.userId }
                .distinctUntilChanged()
                .collectLatest { userId ->
                    if (userId == null || userId <= 0L) {
                        _favoriteSong.value = null
                        _userPlaylists.value = emptyList()
                    } else {
                        lastRefreshElapsedMs = SystemClock.elapsedRealtime()
                        fetchFavoriteSong(userId)
                        fetchUserPlaylists(userId)
                    }
                }
        }
    }
}
