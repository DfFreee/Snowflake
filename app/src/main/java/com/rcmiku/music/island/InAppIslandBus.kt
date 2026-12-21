package com.rcmiku.music.island

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface InAppIslandEvent {
    data class TrackChanged(
        val title: String,
        val artist: String,
        val artworkUri: String?
    ) : InAppIslandEvent

    data class IntelligenceToggled(val enabled: Boolean) : InAppIslandEvent

    data class DislikedUndo(
        val songId: Long,
        val title: String
    ) : InAppIslandEvent

    data class Notice(
        val message: String,
        val actionLabel: String? = null,
        val onAction: (() -> Unit)? = null
    ) : InAppIslandEvent
}

object InAppIslandBus {
    private val _events = MutableSharedFlow<InAppIslandEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<InAppIslandEvent> = _events.asSharedFlow()

    fun emit(event: InAppIslandEvent) {
        _events.tryEmit(event)
    }
}
