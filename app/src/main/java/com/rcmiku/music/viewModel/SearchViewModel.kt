package com.rcmiku.music.viewModel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.searchHistoryDataStore
import com.rcmiku.music.playback.BiliAudioFallbackClient
import com.rcmiku.music.playback.BiliAudioMatcher
import com.rcmiku.music.playback.BiliCandidate
import com.rcmiku.ncmapi.api.search.SearchApi
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.ncmapi.model.SearchResources
import com.rcmiku.ncmapi.model.SearchSuggestKeywordResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchSource {
    NETEASE,
    BILIBILI
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _searchSource = MutableStateFlow(SearchSource.NETEASE)
    val searchSource: StateFlow<SearchSource> = _searchSource.asStateFlow()

    private val _searchType = MutableStateFlow(SearchType.Song)
    val searchType: StateFlow<SearchType> = _searchType.asStateFlow()

    private val _searchValue = MutableStateFlow("")
    private val _searchResults = MutableStateFlow<List<SearchResources>>(emptyList())
    val searchResults: StateFlow<List<SearchResources>> = _searchResults.asStateFlow()

    private val _biliResults = MutableStateFlow<List<BiliCandidate>>(emptyList())
    val biliResults: StateFlow<List<BiliCandidate>> = _biliResults.asStateFlow()

    private val _biliLoading = MutableStateFlow(false)
    val biliLoading: StateFlow<Boolean> = _biliLoading.asStateFlow()

    private val _biliLoadingMore = MutableStateFlow(false)
    val biliLoadingMore: StateFlow<Boolean> = _biliLoadingMore.asStateFlow()

    private val _biliHasMore = MutableStateFlow(false)
    val biliHasMore: StateFlow<Boolean> = _biliHasMore.asStateFlow()

    private val _biliPage = MutableStateFlow(1)
    val biliPage: StateFlow<Int> = _biliPage.asStateFlow()

    private val _biliError = MutableStateFlow<String?>(null)
    val biliError: StateFlow<String?> = _biliError.asStateFlow()

    private val _suggestKeywordResponse = MutableStateFlow<SearchSuggestKeywordResponse?>(null)
    val suggestKeywordResponse: StateFlow<SearchSuggestKeywordResponse?> =
        _suggestKeywordResponse.asStateFlow()
    private var suggestJob: Job? = null
    private var biliSearchJob: Job? = null
    private var biliActiveKeyword: String = ""

    fun updateSearchSource(source: SearchSource) {
        if (_searchSource.value == source) return
        _searchSource.value = source
        fetchSearchResults()
    }

    fun updateSearchType(searchType: SearchType) {
        _searchType.value = searchType
        if (_searchSource.value == SearchSource.NETEASE) {
            fetchSearchResults()
        }
    }

    fun updateSearchValue(searchValue: String) {
        _searchValue.value = searchValue
        if (searchValue.isNotBlank()) {
            saveSearch(searchValue)
        }
        fetchSearchResults()
    }

    fun retryBiliSearch() {
        fetchBiliResults()
    }

    fun loadMoreBiliResults() {
        val keyword = biliActiveKeyword.ifBlank { _searchValue.value.trim() }
        if (keyword.isEmpty() || _biliLoading.value || _biliLoadingMore.value || !_biliHasMore.value) {
            return
        }
        val nextPage = _biliPage.value + 1
        if (nextPage > MAX_BILI_PAGES) {
            _biliHasMore.value = false
            return
        }
        _biliLoadingMore.value = true
        biliSearchJob?.cancel()
        biliSearchJob = viewModelScope.launch {
            BiliAudioFallbackClient.searchVideos(keyword = keyword, limit = BILI_PAGE_LIMIT, page = nextPage)
                .onSuccess { list ->
                    val existingKeys = _biliResults.value.map { it.bvid.lowercase() }.toSet()
                    val uniqueNew = list.filter { it.bvid.lowercase() !in existingKeys }
                    if (uniqueNew.isNotEmpty()) {
                        _biliResults.value = _biliResults.value + uniqueNew
                    }
                    _biliPage.value = nextPage
                    _biliHasMore.value = uniqueNew.isNotEmpty() && nextPage < MAX_BILI_PAGES
                }
                .onFailure {
                    // Keep page 1 results visible so user can retry loading the next page
                }
            _biliLoadingMore.value = false
        }
    }

    fun fetchSearchKeyword(searchValue: String) {
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch {
            delay(300)
            _suggestKeywordResponse.value = SearchApi.searchSuggestKeyword(searchValue).getOrNull()
        }
    }

    private fun fetchSearchResults() {
        val keyword = _searchValue.value.trim()
        if (keyword.isEmpty()) {
            _searchResults.value = emptyList()
            _biliResults.value = emptyList()
            _biliError.value = null
            _biliLoading.value = false
            _biliLoadingMore.value = false
            _biliHasMore.value = false
            _biliPage.value = 1
            biliActiveKeyword = ""
            return
        }

        if (_searchSource.value == SearchSource.BILIBILI) {
            fetchBiliResults()
            return
        }

        viewModelScope.launch {
            _searchResults.value = SearchApi.search(
                offset = 0,
                limit = 100,
                keyword = keyword,
                type = _searchType.value
            ).getOrNull()?.data?.resources.orEmpty()
        }
    }

    private fun fetchBiliResults() {
        val keyword = _searchValue.value.trim()
        if (keyword.isEmpty()) {
            _biliResults.value = emptyList()
            _biliError.value = null
            _biliLoading.value = false
            _biliLoadingMore.value = false
            _biliHasMore.value = false
            _biliPage.value = 1
            biliActiveKeyword = ""
            return
        }
        val directBvid = BiliAudioMatcher.extractDirectBvid(keyword)
        biliSearchJob?.cancel()
        biliActiveKeyword = keyword
        _biliPage.value = 1
        _biliHasMore.value = false
        _biliLoadingMore.value = false
        _biliLoading.value = true
        _biliError.value = null
        biliSearchJob = viewModelScope.launch {
            BiliAudioFallbackClient.searchVideos(keyword = keyword, limit = BILI_PAGE_LIMIT, page = 1)
                .onSuccess { list ->
                    _biliResults.value = list.distinctBy { it.bvid.lowercase() }
                    _biliError.value = null
                    _biliHasMore.value = directBvid == null && list.isNotEmpty()
                }
                .onFailure { err ->
                    _biliResults.value = emptyList()
                    _biliHasMore.value = false
                    _biliError.value = err.message ?: "B 站搜索失败，请重试"
                }
            _biliLoading.value = false
        }
    }

    companion object {
        private const val BILI_PAGE_LIMIT = 25
        private const val MAX_BILI_PAGES = 5
    }

    val searchHistory: Flow<List<String>> = getSearchHistory(context).stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        emptyList()
    )

    private fun saveSearch(query: String) {
        viewModelScope.launch {
            saveSearchQuery(context, query)
        }
    }

    private suspend fun saveSearchQuery(context: Context, query: String) {
        context.searchHistoryDataStore.updateData { currentHistory ->
            val historyList = currentHistory.historyList.toMutableList()
            historyList.remove(query)
            historyList.add(0, query)
            if (historyList.size > 10) historyList.removeAt(historyList.lastIndex)
            currentHistory.toBuilder().clearHistory().addAllHistory(historyList).build()
        }
    }

    private fun getSearchHistory(context: Context): Flow<List<String>> {
        return context.searchHistoryDataStore.data.map { it.historyList }
    }

    fun deleteSearchQuery(query: String) {
        viewModelScope.launch {
            removeSearchQuery(context, query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            context.searchHistoryDataStore.updateData { currentHistory ->
                currentHistory.toBuilder().clearHistory().build()
            }
        }
    }

    private suspend fun removeSearchQuery(context: Context, query: String) {
        context.searchHistoryDataStore.updateData { currentHistory ->
            val historyList = currentHistory.historyList.toMutableList()
            historyList.remove(query)
            currentHistory.toBuilder().clearHistory().addAllHistory(historyList).build()
        }
    }
}
