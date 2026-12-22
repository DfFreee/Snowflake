package com.rcmiku.music.viewModel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import com.rcmiku.music.paging.RadioPagingSource
import com.rcmiku.ncmapi.api.radio.RadioApi
import com.rcmiku.ncmapi.model.RadioInfoResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProgramRadioScreenViewModel @Inject constructor(savedStateHandle: SavedStateHandle) :
    ViewModel() {
    private val radioId = savedStateHandle.get<Long>("radioId")

    private val _radioInfo = MutableStateFlow<RadioInfoResponse?>(null)
    val radioInfo: StateFlow<RadioInfoResponse?> = _radioInfo.asStateFlow()

    private val _infoError = MutableStateFlow<String?>(null)
    val infoError: StateFlow<String?> = _infoError.asStateFlow()

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _sortAsc = MutableStateFlow(false)
    val sortAsc: StateFlow<Boolean> = _sortAsc.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        refreshInfo()
    }

    fun refreshInfo() {
        val id = radioId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            _infoError.value = null
            RadioApi.radioInfo(radioId = id)
                .onSuccess { resp ->
                    _radioInfo.value = resp
                    _isSubscribed.value = resp.data.subed
                }
                .onFailure { err ->
                    if (_radioInfo.value == null) {
                        _infoError.value = err.message ?: "加载播客信息失败"
                    }
                }
            _isRefreshing.value = false
        }
    }

    fun toggleSortOrder() {
        _sortAsc.value = !_sortAsc.value
    }

    suspend fun toggleSubscribe(): Result<Boolean> {
        val id = radioId ?: return Result.failure(IllegalStateException("无效播客 ID"))
        val targetSub = !_isSubscribed.value
        return RadioApi.djSubscribe(radioId = id, subscribe = targetSub).map {
            _isSubscribed.value = targetSub
            targetSub
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val radioList = radioId?.let { id ->
        _sortAsc.flatMapLatest { asc ->
            Pager(
                config = PagingConfig(
                    pageSize = 100,
                    prefetchDistance = 20,
                    enablePlaceholders = false
                ),
                pagingSourceFactory = { RadioPagingSource(id, asc = asc) }
            ).flow
        }.cachedIn(viewModelScope)
    } ?: flowOf()
}
