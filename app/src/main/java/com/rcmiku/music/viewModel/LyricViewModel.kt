package com.rcmiku.music.viewModel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.model.LyricContent
import com.rcmiku.ncmapi.model.LyricResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LyricViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _lyric = MutableStateFlow<LyricResponse?>(null)
    val lyric: StateFlow<LyricResponse?> = _lyric.asStateFlow()

    fun fetchLyric(musicId: Long) {
        viewModelScope.launch {
            _lyric.value = null
            val v1 = PlayerApi.lyricV1(musicId).getOrNull()
            if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
                _lyric.value = v1
            } else {
                _lyric.value = PlayerApi.songLyric(musicId).getOrNull() ?: v1
            }
        }
    }

    fun fetchLocalLyric(filePath: String?, contentUri: String?) {
        viewModelScope.launch {
            _lyric.value = null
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

    fun clear() {
        _lyric.value = null
    }
}
