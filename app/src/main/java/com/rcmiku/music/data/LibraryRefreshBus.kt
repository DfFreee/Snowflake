package com.rcmiku.music.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Lightweight event bus notifying the Library ("我的") screen to silently refresh
 * playlists, covers, track counts, and liked songs right after any mutation.
 */
object LibraryRefreshBus {
    private val _events = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val events: SharedFlow<Long> = _events.asSharedFlow()

    fun notifyChanged() {
        _events.tryEmit(System.currentTimeMillis())
    }
}
