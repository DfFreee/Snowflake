package com.rcmiku.ncmapi.api

import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.NeteaseClientConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrLoginRequestSpecTest {

    @Test
    fun qrRoutes_defaultToType3AndNoCheckToken() {
        assertEquals(3, AccountApi.DEFAULT_QR_LOGIN_TYPE)

        val keyRoute = buildNeteaseRouteSpec("/login/qr/key")
        assertEquals("/api/login/qrcode/unikey", keyRoute.uri)
        assertEquals(3, keyRoute.data["type"])
        assertTrue(keyRoute.isQrLogin)

        val checkRoute = buildNeteaseRouteSpec("/login/qr/check", mapOf("key" to "test_unikey"))
        assertEquals("/api/login/qrcode/client/login", checkRoute.uri)
        assertEquals("test_unikey", checkRoute.data["key"])
        assertEquals(3, checkRoute.data["type"])
        assertEquals(true, checkRoute.data["noCheckToken"])
        assertTrue(checkRoute.isQrLogin)
    }

    @Test
    fun qrCookieMap_usesPcFingerprintWithoutAndroidMarkers() {
        setStableDeviceId("stable-device-id-1234")
        val cookies = buildQrRequestCookieMap(
            baseCookies = mapOf(
                CookieKeys.OS to "android",
                CookieKeys.MOBILE_NAME to "Mi A3",
                CookieKeys.CHANNEL to "xiaomi",
                CookieKeys.RESOLUTION to "2268x1080",
                CookieKeys.OS_VER to "16",
                CookieKeys.VERSION_CODE to "6006066"
            ),
            deviceId = getStableDeviceId(),
            nmtid = "fixednmtid00112233445566778899aa"
        )

        assertEquals("pc", cookies[CookieKeys.OS])
        assertEquals(NeteaseClientConfig.PC_APP_VERSION, cookies[CookieKeys.APP_VER])
        assertEquals("stable-device-id-1234", cookies[CookieKeys.DEVICE_ID])
        assertEquals("fixednmtid00112233445566778899aa", cookies["NMTID"])
        assertFalse(cookies.containsKey(CookieKeys.MOBILE_NAME))
        assertFalse(cookies.containsKey(CookieKeys.CHANNEL))
        assertFalse(cookies.containsKey(CookieKeys.RESOLUTION))
        assertFalse(cookies.containsKey(CookieKeys.OS_VER))
        assertFalse(cookies.containsKey(CookieKeys.VERSION_CODE))
        assertTrue(NeteaseClientConfig.PC_USER_AGENT.contains("Windows NT"))
        assertFalse(NeteaseClientConfig.PC_USER_AGENT.contains("NeteaseMusic"))
        assertFalse(NeteaseClientConfig.PC_USER_AGENT.contains("; wv"))
    }
}
