package com.rcmiku.music.playback

import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object IntelligenceModeState {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    @Volatile
    var playlistId: Long? = null
        private set

    @Volatile
    var seedPoolTracks: List<Song> = emptyList()
        private set

    @Volatile
    private var onExitListener: (() -> Unit)? = null

    fun setOnExitListener(listener: (() -> Unit)?) {
        onExitListener = listener
    }

    fun enterSession(playlistId: Long, seedPoolTracks: List<Song> = emptyList()) {
        this.playlistId = playlistId.takeIf { it > 0L }
        if (seedPoolTracks.isNotEmpty()) {
            this.seedPoolTracks = seedPoolTracks
        }
        _active.value = true
    }

    fun exitSession() {
        val wasActive = _active.value || playlistId != null || seedPoolTracks.isNotEmpty()
        playlistId = null
        seedPoolTracks = emptyList()
        _active.value = false
        if (wasActive) {
            onExitListener?.invoke()
        }
    }

    fun setActive(enabled: Boolean) {
        if (enabled) {
            _active.value = true
        } else {
            exitSession()
        }
    }
}
