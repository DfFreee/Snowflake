package com.rcmiku.music.playback

/**
 * Pure Kotlin guard ensuring offline errors pause playback preserving the current
 * position (never auto-skipping or jumping to local music).
 */
object OfflinePauseGuard {

    // Mirrors androidx.media3.common.PlaybackException codes so this helper
    // stays 100% JVM unit-testable without Android/Media3 static init overhead.
    const val ERROR_CODE_REMOTE_ERROR = 1001
    const val ERROR_CODE_IO_UNSPECIFIED = 2000
    const val ERROR_CODE_IO_NETWORK_CONNECTION_FAILED = 2001
    const val ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT = 2002
    const val ERROR_CODE_IO_BAD_HTTP_STATUS = 2004

    fun shouldPauseOfflineInsteadOfSkipping(
        isOnline: Boolean,
        errorCode: Int,
        isHttpDataSourceCause: Boolean,
        isLocalTrack: Boolean = false
    ): Boolean {
        if (isLocalTrack) return false
        if (isOnline) return false
        // When offline, ANY non-local playback error (including ERROR_CODE_REMOTE_ERROR 1001
        // with cause == null from ResolvingDataSource) must pause immediately without skipping.
        return true
    }
}
