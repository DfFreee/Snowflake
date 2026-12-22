package com.rcmiku.music.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePauseGuardTest {

    @Test
    fun pausesPreservingPositionOnOfflineIoOrHttpErrors() {
        assertTrue(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = false,
                errorCode = OfflinePauseGuard.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                isHttpDataSourceCause = false
            )
        )
        assertTrue(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = false,
                errorCode = OfflinePauseGuard.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                isHttpDataSourceCause = false
            )
        )
        assertTrue(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = false,
                errorCode = OfflinePauseGuard.ERROR_CODE_REMOTE_ERROR,
                isHttpDataSourceCause = false
            )
        )
        assertTrue(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = false,
                errorCode = 1000,
                isHttpDataSourceCause = true
            )
        )
    }

    @Test
    fun pausesEvenOnUnknownErrorCodeWhenOfflineOnlineTrack() {
        assertTrue(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = false,
                errorCode = 4001,
                isHttpDataSourceCause = false,
                isLocalTrack = false
            )
        )
    }

    @Test
    fun doesNotTriggerOfflinePauseWhenOnlineOrLocalTrack() {
        assertFalse(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = true,
                errorCode = OfflinePauseGuard.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                isHttpDataSourceCause = true
            )
        )
        assertFalse(
            OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                isOnline = false,
                errorCode = OfflinePauseGuard.ERROR_CODE_REMOTE_ERROR,
                isHttpDataSourceCause = false,
                isLocalTrack = true
            )
        )
    }
}
