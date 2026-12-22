package com.rcmiku.music.viewModel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.ncmapi.api.album.AlbumApi
import com.rcmiku.ncmapi.model.AlbumDetailResponse
import com.rcmiku.ncmapi.model.AlbumInfoResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

class AlbumScreenViewModel @Inject constructor(savedStateHandle: SavedStateHandle) :
    ViewModel() {
    private val albumId = savedStateHandle.get<Long>("albumId")

    private val _albumDetail =
        MutableStateFlow<Result<AlbumDetailResponse>?>(null)
    val albumDetail: StateFlow<Result<AlbumDetailResponse>?> =
        _albumDetail.asStateFlow()
    private val _albumInfo =
        MutableStateFlow<AlbumInfoResponse?>(null)
    val albumInfo: StateFlow<AlbumInfoResponse?> =
        _albumInfo.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val id = albumId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            _albumDetail.value = AlbumApi.albumDetail(id)
            _albumInfo.value = AlbumApi.albumInfo(id).getOrNull()
            _isRefreshing.value = false
        }
    }

    private fun fetchAlbumInfo() {
        viewModelScope.launch {
            albumId?.let {
                _albumInfo.value = AlbumApi.albumInfo(albumId).getOrNull()
            }
        }
    }

    fun albumSub(isSub: Boolean) {
        viewModelScope.launch {
            albumId?.let {
                AlbumApi.albumSub(id = albumId, isSub = isSub).onSuccess {
                    fetchAlbumInfo()
                }
            }
        }
    }

}