package com.rcmiku.music.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class QrChainIdTest {

    @Test
    fun buildQrLoginUrl_attachesExactChainIdFormat() {
        val deviceId = "0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123"
        val ts = 1766370000000L
        assertEquals(
            "v1_${deviceId}_pc_login_$ts",
            QrCodeUtils.buildQrChainId(deviceId, ts)
        )
        assertEquals(
            "https://music.163.com/login?codekey=mykey123&chainId=v1_${deviceId}_pc_login_$ts",
            QrCodeUtils.buildQrLoginUrl(unikey = "mykey123", deviceId = deviceId, timestampMs = ts)
        )
        // Legacy single-arg overload preserved for compatibility
        assertEquals(
            "https://music.163.com/login?codekey=mykey123",
            QrCodeUtils.buildQrLoginUrl("mykey123")
        )
    }
}
