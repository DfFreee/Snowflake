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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private const val MAX_LYRIC_MEMORY_CACHE_SIZE = 24

private data class CachedLyricEntry(
    val lyric: LyricResponse,
    val label: String?
)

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

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var currentLoadedMediaId: String? = null
    private var loadJob: Job? = null
    private val requestSeq = AtomicLong(0L)

    private val lyricMemoryCache: MutableMap<String, CachedLyricEntry> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, CachedLyricEntry>(MAX_LYRIC_MEMORY_CACHE_SIZE, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedLyricEntry>?): Boolean =
                    size > MAX_LYRIC_MEMORY_CACHE_SIZE
            }
        )

    private val autoMatchMemoryCache = ConcurrentHashMap<String, LyricResponse>()

    private fun tryServeFromCache(mediaId: String): Boolean {
        val cached = lyricMemoryCache[mediaId] ?: return false
        loadJob?.cancel()
        requestSeq.incrementAndGet()
        currentLoadedMediaId = mediaId
        _lyric.value = cached.lyric
        _matchedLabel.value = cached.label
        _isLoading.value = false
        return true
    }

    private fun storeCache(mediaId: String, lyric: LyricResponse, label: String?) {
        lyricMemoryCache[mediaId] = CachedLyricEntry(lyric = lyric, label = label)
    }

    private fun invalidateCache(mediaId: String) {
        lyricMemoryCache.remove(mediaId)
        autoMatchMemoryCache.remove(mediaId)
    }

    private fun hasUsableText(resp: LyricResponse?): Boolean =
        resp != null && (!resp.yrc?.lyric.isNullOrBlank() || !resp.lrc?.lyric.isNullOrBlank())

    private suspend fun fetchNeteaseLyric(musicId: Long): LyricResponse? {
        val v1 = PlayerApi.lyricV1(musicId).getOrNull()
        return if (hasUsableText(v1)) {
            v1
        } else {
            PlayerApi.songLyric(musicId).getOrNull() ?: v1
        }
    }

    fun fetchLyric(musicId: Long, mediaId: String = musicId.toString()) {
        if (tryServeFromCache(mediaId)) return
        loadJob?.cancel()
        val token = requestSeq.incrementAndGet()
        currentLoadedMediaId = mediaId
        _lyric.value = null
        _matchedLabel.value = null
        _isLoading.value = true
        loadJob = viewModelScope.launch {
            try {
                val binding = CustomLyricBindingStore.get(context, mediaId)
                if (requestSeq.get() != token) return@launch
                if (binding?.customLrcText != null) {
                    val resp = LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                    val label = "已导入本地歌词"
                    storeCache(mediaId, resp, label)
                    _lyric.value = resp
                    _matchedLabel.value = label
                    return@launch
                }
                val targetId = binding?.neteaseSongId ?: musicId
                val fetched = fetchNeteaseLyric(targetId)
                if (requestSeq.get() != token) return@launch
                val label = if (binding?.neteaseSongId != null) {
                    listOf(binding.matchedTitle, binding.matchedArtist)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                } else {
                    null
                }
                if (fetched != null && hasUsableText(fetched)) {
                    storeCache(mediaId, fetched, label)
                }
                _lyric.value = fetched
                _matchedLabel.value = label
            } finally {
                if (requestSeq.get() == token) {
                    _isLoading.value = false
                }
            }
        }
    }

    fun fetchBiliLyric(
        mediaId: String,
        rawTitle: String,
        rawAuthor: String,
        durationSec: Int
    ) {
        if (tryServeFromCache(mediaId)) return
        loadJob?.cancel()
        val token = requestSeq.incrementAndGet()
        currentLoadedMediaId = mediaId
        _lyric.value = null
        _matchedLabel.value = null
        _isLoading.value = true
        loadJob = viewModelScope.launch {
            try {
                val binding = CustomLyricBindingStore.get(context, mediaId)
                if (requestSeq.get() != token) return@launch
                if (binding?.customLrcText != null) {
                    val resp = LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                    val label = "已导入本地歌词"
                    storeCache(mediaId, resp, label)
                    _lyric.value = resp
                    _matchedLabel.value = label
                    return@launch
                }
                if (binding?.neteaseSongId != null) {
                    val fetched = fetchNeteaseLyric(binding.neteaseSongId)
                    if (requestSeq.get() != token) return@launch
                    val label = listOf(binding.matchedTitle, binding.matchedArtist)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (fetched != null && hasUsableText(fetched)) {
                        storeCache(mediaId, fetched, label)
                    }
                    _lyric.value = fetched
                    _matchedLabel.value = label
                    return@launch
                }

                autoMatchMemoryCache[mediaId]?.let { cached ->
                    storeCache(mediaId, cached, null)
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
                if (requestSeq.get() != token) return@launch

                val best = BiliLyricMatcher.pickBestSongMatch(
                    cleanedTitle = BiliLyricMatcher.cleanTitle(rawTitle).ifBlank { query },
                    rawAuthor = rawAuthor,
                    targetDurationSec = durationSec,
                    candidates = candidates
                ) ?: return@launch

                val fetched = fetchNeteaseLyric(best.id) ?: return@launch
                if (requestSeq.get() != token) return@launch
                val label = "已自动匹配：${best.name}"
                autoMatchMemoryCache[mediaId] = fetched
                if (hasUsableText(fetched)) {
                    storeCache(mediaId, fetched, label)
                }
                _lyric.value = fetched
                _matchedLabel.value = label
            } finally {
                if (requestSeq.get() == token) {
                    _isLoading.value = false
                }
            }
        }
    }

    fun fetchLocalLyric(
        mediaId: String?,
        filePath: String?,
        contentUri: String?
    ) {
        if (!mediaId.isNullOrBlank() && tryServeFromCache(mediaId)) return
        loadJob?.cancel()
        val token = requestSeq.incrementAndGet()
        currentLoadedMediaId = mediaId
        _lyric.value = null
        _matchedLabel.value = null
        _isLoading.value = true
        loadJob = viewModelScope.launch {
            try {
                if (!mediaId.isNullOrBlank()) {
                    val binding = CustomLyricBindingStore.get(context, mediaId)
                    if (requestSeq.get() != token) return@launch
                    if (binding?.customLrcText != null) {
                        val resp = LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                        val label = "已导入本地歌词"
                        storeCache(mediaId, resp, label)
                        _lyric.value = resp
                        _matchedLabel.value = label
                        return@launch
                    }
                    if (binding?.neteaseSongId != null) {
                        val fetched = fetchNeteaseLyric(binding.neteaseSongId)
                        if (requestSeq.get() != token) return@launch
                        val label = listOf(binding.matchedTitle, binding.matchedArtist)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        if (fetched != null && hasUsableText(fetched)) {
                            storeCache(mediaId, fetched, label)
                        }
                        _lyric.value = fetched
                        _matchedLabel.value = label
                        return@launch
                    }
                }
                val text = LocalAudioScanner.loadLocalLyric(
                    context = context,
                    filePath = filePath,
                    contentUri = contentUri
                )
                if (requestSeq.get() != token) return@launch
                val resp = if (!text.isNullOrBlank()) {
                    LyricResponse(lrc = LyricContent(lyric = text))
                } else {
                    null
                }
                if (resp != null && !mediaId.isNullOrBlank()) {
                    storeCache(mediaId, resp, null)
                }
                _lyric.value = resp
            } finally {
                if (requestSeq.get() == token) {
                    _isLoading.value = false
                }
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
            invalidateCache(mediaId)
            val fetched = fetchNeteaseLyric(song.id)
            val label = "已绑定：${song.name}"
            if (fetched != null && hasUsableText(fetched)) {
                storeCache(mediaId, fetched, label)
            }
            if (currentLoadedMediaId == mediaId) {
                _lyric.value = fetched
                _matchedLabel.value = label
                _isLoading.value = false
            }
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
                invalidateCache(mediaId)
                val resp = LyricResponse(lrc = LyricContent(lyric = text))
                val label = "已导入本地歌词"
                storeCache(mediaId, resp, label)
                if (currentLoadedMediaId == mediaId) {
                    _lyric.value = resp
                    _matchedLabel.value = label
                    _isLoading.value = false
                }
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
            invalidateCache(mediaId)
            when {
                isBili -> fetchBiliLyric(mediaId, rawTitle, rawAuthor, durationSec)
                isLocal -> fetchLocalLyric(mediaId, filePath, contentUri)
                onlineId != null -> fetchLyric(onlineId, mediaId)
                else -> clear()
            }
        }
    }

    fun clear() {
        loadJob?.cancel()
        requestSeq.incrementAndGet()
        currentLoadedMediaId = null
        _lyric.value = null
        _matchedLabel.value = null
        _isLoading.value = false
    }
}
