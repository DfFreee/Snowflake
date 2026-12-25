package com.rcmiku.music.utils

import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.local.LocalMediaId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface LocateJumpTarget {
    data object LocalMusic : LocateJumpTarget
    data class Playlist(val playlistId: Long) : LocateJumpTarget
    data object None : LocateJumpTarget
}

/**
 * Pure JVM-testable resolver deciding whether a cross-screen jump action should
 * be offered when the currently playing track is not in the open playlist.
 */
object LocateCrossPlaylistResolver {

    fun resolveTarget(
        currentRawMediaId: String?,
        currentPlaylistId: Long,
        sourceId: Long,
        sourceName: String?
    ): LocateJumpTarget {
        if (LocalMediaId.isLocal(currentRawMediaId)) {
            return LocateJumpTarget.LocalMusic
        }
        if (sourceId > 0L &&
            sourceId != currentPlaylistId &&
            sourceName != MediaSessionConstants.SOURCE_RADIO &&
            sourceName != MediaSessionConstants.SOURCE_INTELLIGENCE
        ) {
            return LocateJumpTarget.Playlist(sourceId)
        }
        return LocateJumpTarget.None
    }
}

/**
 * Lightweight one-shot bus instructing a newly opened Playlist / LocalMusic screen
 * to automatically locate and pulse-highlight the currently playing track once loaded.
 */
object PendingLocateBus {
    private val _pendingPlaylistId = MutableStateFlow<Long?>(null)
    val pendingPlaylistId: StateFlow<Long?> = _pendingPlaylistId.asStateFlow()

    private val _pendingLocalLocate = MutableStateFlow(false)
    val pendingLocalLocate: StateFlow<Boolean> = _pendingLocalLocate.asStateFlow()

    fun requestPlaylistLocate(playlistId: Long) {
        _pendingPlaylistId.value = playlistId
    }

    fun consumePlaylistLocate(playlistId: Long): Boolean {
        return if (_pendingPlaylistId.value == playlistId) {
            _pendingPlaylistId.value = null
            true
        } else {
            false
        }
    }

    fun requestLocalMusicLocate() {
        _pendingLocalLocate.value = true
    }

    fun consumeLocalMusicLocate(): Boolean {
        return if (_pendingLocalLocate.value) {
            _pendingLocalLocate.value = false
            true
        } else {
            false
        }
    }
}
