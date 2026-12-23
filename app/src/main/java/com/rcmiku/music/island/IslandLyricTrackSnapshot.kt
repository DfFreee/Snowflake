package com.rcmiku.music.island

import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.BiliMediaId

enum class IslandLyricSourceKind {
    NETEASE,
    BILIBILI,
    LOCAL
}

/**
 * Pure immutable snapshot captured on the MAIN thread before launching IO lyric lookup,
 * guaranteeing ExoPlayer is never accessed from background threads.
 */
data class IslandLyricTrackSnapshot(
    val mediaId: String,
    val sourceKind: IslandLyricSourceKind,
    val onlineSongId: Long?,
    val title: String,
    val artist: String,
    val filePath: String?,
    val contentUri: String?,
    val durationMs: Long
) {
    companion object {
        fun from(
            mediaId: String,
            title: String,
            artist: String,
            filePath: String?,
            contentUri: String?,
            durationMs: Long
        ): IslandLyricTrackSnapshot {
            val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
            val kind = when {
                LocalMediaId.isLocal(mediaId) -> IslandLyricSourceKind.LOCAL
                BiliMediaId.isBili(mediaId) -> IslandLyricSourceKind.BILIBILI
                else -> IslandLyricSourceKind.NETEASE
            }
            return IslandLyricTrackSnapshot(
                mediaId = mediaId,
                sourceKind = kind,
                onlineSongId = onlineId,
                title = title,
                artist = artist,
                filePath = filePath,
                contentUri = contentUri,
                durationMs = durationMs.coerceAtLeast(0L)
            )
        }
    }
}
