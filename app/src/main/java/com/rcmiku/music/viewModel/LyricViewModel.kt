package com.rcmiku.music.viewModel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.CustomLyricBindingStore
import com.rcmiku.music.local.LocalAudioFilter
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.utils.BiliLyricMatcher
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.search.SearchApi
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.ncmapi.model.LyricContent
import com.rcmiku.ncmapi.model.LyricResponse
import com.rcmiku.ncmapi.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@HiltViewModel
class LyricViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _lyric = MutableStateFlow<LyricResponse?>(null)
    val lyric: StateFlow<LyricResponse?> = _lyric.asStateFlow()

    private val _matchedLabel = MutableStateFlow<String?>(null)
    val matchedLabel: StateFlow<String?> = _matchedLabel.asStateFlow()

    private val _searchCandidates = MutableStateFlow<List<Song>>(emptyList())
    val searchCandidates: StateFlow<List<Song>> = _searchCandidates.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val autoMatchMemoryCache = ConcurrentHashMap<String, LyricResponse>()

    private suspend fun fetchNeteaseLyric(musicId: Long): LyricResponse? {
        val v1 = PlayerApi.lyricV1(musicId).getOrNull()
        return if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
            v1
        } else {
            PlayerApi.songLyric(musicId).getOrNull() ?: v1
        }
    }

    fun fetchLyric(musicId: Long, mediaId: String = musicId.toString()) {
        viewModelScope.launch {
            _lyric.value = null
            _matchedLabel.value = null
            val binding = CustomLyricBindingStore.get(context, mediaId)
            if (binding?.customLrcText != null) {
                _lyric.value = LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                _matchedLabel.value = "已导入本地歌词"
                return@launch
            }
            val targetId = binding?.neteaseSongId ?: musicId
            _lyric.value = fetchNeteaseLyric(targetId)
            if (binding?.neteaseSongId != null) {
                _matchedLabel.value = listOf(binding.matchedTitle, binding.matchedArtist)
                    .filter { it.isNotBlank() }.joinToString(" · ")
            }
        }
    }

    fun fetchBiliLyric(
        mediaId: String,
        rawTitle: String,
        rawAuthor: String,
        durationSec: Int
    ) {
        viewModelScope.launch {
            _lyric.value = null
            _matchedLabel.value = null
            val binding = CustomLyricBindingStore.get(context, mediaId)
            if (binding?.customLrcText != null) {
                _lyric.value = LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                _matchedLabel.value = "已导入本地歌词"
                return@launch
            }
            if (binding?.neteaseSongId != null) {
                _lyric.value = fetchNeteaseLyric(binding.neteaseSongId)
                _matchedLabel.value = listOf(binding.matchedTitle, binding.matchedArtist)
                    .filter { it.isNotBlank() }.joinToString(" · ")
                return@launch
            }

            autoMatchMemoryCache[mediaId]?.let { cached ->
                _lyric.value = cached
                return@launch
            }

            val query = BiliLyricMatcher.cleanSearchQuery(rawTitle, rawAuthor)
            if (query.isBlank()) return@launch
            val candidates = SearchApi.search(
                offset = 0,
                limit = 10,
                keyword = query,
                type = SearchType.Song
            ).getOrNull()?.data?.resources.orEmpty().mapNotNull { it.song }

            val best = BiliLyricMatcher.pickBestSongMatch(
                cleanedTitle = BiliLyricMatcher.cleanTitle(rawTitle).ifBlank { query },
                rawAuthor = rawAuthor,
                targetDurationSec = durationSec,
                candidates = candidates
            ) ?: return@launch

            val fetched = fetchNeteaseLyric(best.id) ?: return@launch
            autoMatchMemoryCache[mediaId] = fetched
            _lyric.value = fetched
            _matchedLabel.value = "已自动匹配：${best.name}"
        }
    }

    fun fetchLocalLyric(
        mediaId: String?,
        filePath: String?,
        contentUri: String?
    ) {
        viewModelScope.launch {
            _lyric.value = null
            _matchedLabel.value = null
            if (!mediaId.isNullOrBlank()) {
                val binding = CustomLyricBindingStore.get(context, mediaId)
                if (binding?.customLrcText != null) {
                    _lyric.value = LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                    _matchedLabel.value = "已导入本地歌词"
                    return@launch
                }
                if (binding?.neteaseSongId != null) {
                    _lyric.value = fetchNeteaseLyric(binding.neteaseSongId)
                    _matchedLabel.value = listOf(binding.matchedTitle, binding.matchedArtist)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    return@launch
                }
            }
            val text = LocalAudioScanner.loadLocalLyric(
                context = context,
                filePath = filePath,
                contentUri = contentUri
            )
            _lyric.value = if (!text.isNullOrBlank()) {
                LyricResponse(lrc = LyricContent(lyric = text))
            } else {
                null
            }
        }
    }

    fun searchLyricCandidates(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) {
            _searchCandidates.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            _searchCandidates.value = SearchApi.search(
                offset = 0,
                limit = 8,
                keyword = clean,
                type = SearchType.Song
            ).getOrNull()?.data?.resources.orEmpty()
                .mapNotNull { it.song }
                .take(5)
            _isSearching.value = false
        }
    }

    fun bindNeteaseCandidate(mediaId: String, song: Song) {
        viewModelScope.launch {
            val artist = song.ar.joinToString(" / ") { it.name }
            CustomLyricBindingStore.bindNeteaseSong(
                context = context,
                mediaId = mediaId,
                songId = song.id,
                title = song.name,
                artist = artist
            )
            autoMatchMemoryCache.remove(mediaId)
            _lyric.value = fetchNeteaseLyric(song.id)
            _matchedLabel.value = "已绑定：${song.name}"
        }
    }

    fun importLocalLrcUri(mediaId: String, uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching null
                    LocalAudioFilter.decodeLrcBytes(bytes)
                }.getOrNull()
            }
            if (!text.isNullOrBlank()) {
                CustomLyricBindingStore.bindCustomLrc(context, mediaId, text)
                autoMatchMemoryCache.remove(mediaId)
                _lyric.value = LyricResponse(lrc = LyricContent(lyric = text))
                _matchedLabel.value = "已导入本地歌词"
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    fun clearBindingAndReload(
        mediaId: String,
        isBili: Boolean,
        isLocal: Boolean,
        onlineId: Long?,
        rawTitle: String,
        rawAuthor: String,
        durationSec: Int,
        filePath: String?,
        contentUri: String?
    ) {
        viewModelScope.launch {
            CustomLyricBindingStore.clearBinding(context, mediaId)
            autoMatchMemoryCache.remove(mediaId)
            when {
                isBili -> fetchBiliLyric(mediaId, rawTitle, rawAuthor, durationSec)
                isLocal -> fetchLocalLyric(mediaId, filePath, contentUri)
                onlineId != null -> fetchLyric(onlineId, mediaId)
                else -> clear()
            }
        }
    }

    fun clear() {
        _lyric.value = null
        _matchedLabel.value = null
    }
}
