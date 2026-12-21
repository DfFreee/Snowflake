package com.rcmiku.music.viewModel

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.constants.localMinDurationMsKey
import com.rcmiku.music.local.DEFAULT_LOCAL_MIN_DURATION_MS
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LocalMusicViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _tracks = MutableStateFlow<List<LocalAudioTrack>>(emptyList())
    val tracks: StateFlow<List<LocalAudioTrack>> = _tracks.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _minDurationMs = MutableStateFlow(DEFAULT_LOCAL_MIN_DURATION_MS)
    val minDurationMs: StateFlow<Long> = _minDurationMs.asStateFlow()

    private var hasLoadedPref = false

    fun scan(overrideMinDurationMs: Long? = null) {
        viewModelScope.launch {
            if (!hasLoadedPref) {
                hasLoadedPref = true
                val stored = context.dataStore.data.first()[localMinDurationMsKey]
                if (stored != null) {
                    _minDurationMs.value = stored
                }
            }
            val threshold = overrideMinDurationMs ?: _minDurationMs.value
            if (overrideMinDurationMs != null && overrideMinDurationMs != _minDurationMs.value) {
                _minDurationMs.value = overrideMinDurationMs
                context.dataStore.edit { it[localMinDurationMsKey] = overrideMinDurationMs }
            }

            _isScanning.value = true
            try {
                _tracks.value = runCatching {
                    LocalAudioScanner.scan(context, minDurationMs = threshold)
                }.getOrDefault(emptyList())
            } finally {
                _isScanning.value = false
            }
        }
    }
}
