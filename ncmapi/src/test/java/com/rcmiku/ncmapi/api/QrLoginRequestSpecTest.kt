package com.rcmiku.ncmapi.api

import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.NeteaseClientConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class QrLoginRequestSpecTest {

    @Test
    fun generatePcDeviceId_outputs52UppercaseHexChars() {
        val id = generatePcDeviceId()
        assertEquals(52, id.length)
        assertTrue(Regex("^[0-9A-F]{52}$").matches(id))
    }

    @Test
    fun encodeAnonymousUsername_matchesOfficialXorMd5Base64Format() {
        val deviceId = generatePcDeviceId()
        val encoded = encodeAnonymousUsername(deviceId)
        val decoded = String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
        val parts = decoded.split(' ')
        assertEquals(2, parts.size)
        assertEquals(deviceId, parts[0])
        assertEquals(24, parts[1].length) // Base64(16-byte MD5) == 24 chars
    }

    @Test
    fun qrRoutes_useInterfacePcDomainType3ErFalseAndDesktopUa() {
        assertEquals(3, AccountApi.DEFAULT_QR_LOGIN_TYPE)

        val keyRoute = buildNeteaseRouteSpec("/login/qr/key")
        assertEquals("/api/login/qrcode/unikey", keyRoute.uri)
        assertEquals(3, keyRoute.data["type"])
        assertEquals(false, keyRoute.data["e_r"])
        assertEquals(NeteaseClientConfig.EAPI_PC_DOMAIN, keyRoute.domainOverride)
        assertEquals(NeteaseClientConfig.PC_DESKTOP_USER_AGENT, keyRoute.userAgentOverride)
        assertTrue(keyRoute.userAgentOverride!!.contains("NeteaseMusicDesktop/"))
        assertTrue(keyRoute.isQrLogin)

        val checkRoute = buildNeteaseRouteSpec("/login/qr/check", mapOf("key" to "test_unikey"))
        assertEquals("/api/login/qrcode/client/login", checkRoute.uri)
        assertEquals("test_unikey", checkRoute.data["key"])
        assertEquals(3, checkRoute.data["type"])
        assertEquals(true, checkRoute.data["noCheckToken"])
        assertEquals(false, checkRoute.data["e_r"])
        assertEquals(NeteaseClientConfig.EAPI_PC_DOMAIN, checkRoute.domainOverride)
        assertEquals(NeteaseClientConfig.PC_DESKTOP_USER_AGENT, checkRoute.userAgentOverride)
        assertTrue(checkRoute.isQrLogin)

        val anonRoute = buildNeteaseRouteSpec("/register/anonimous", mapOf("username" to "abc"))
        assertEquals("/api/register/anonimous", anonRoute.uri)
        assertEquals(NeteaseEncryption.WEAPI, anonRoute.encryption)
        assertTrue(anonRoute.isQrLogin)
    }

    @Test
    fun qrCookieMap_carriesFullPcFieldsAndOnlyRealServerNmtidAndMusicA() {
        val deviceId = generatePcDeviceId()
        setPcDeviceId(deviceId)

        // Before server Set-Cookie arrives: MUST NOT emit fabricated UUID NMTID or MUSIC_A
        val beforeServerCookies = buildQrRequestCookieMap(
            baseCookies = emptyMap(),
            deviceId = deviceId,
            serverNmtid = null,
            musicA = null,
            ntesNuid = "0123456789abcdef0123456789abcdef",
            initTs = 1700000000000L,
            wnmcid = "abcdef.1700000000000.01.0"
        )
        assertEquals("pc", beforeServerCookies[CookieKeys.OS])
        assertEquals(NeteaseClientConfig.PC_APP_VERSION, beforeServerCookies[CookieKeys.APP_VER])
        assertEquals(NeteaseClientConfig.PC_OS_VERSION, beforeServerCookies[CookieKeys.OS_VER])
        assertEquals(NeteaseClientConfig.PC_CHANNEL, beforeServerCookies[CookieKeys.CHANNEL])
        assertEquals(NeteaseClientConfig.PC_VERSION_CODE, beforeServerCookies[CookieKeys.VERSION_CODE])
        assertEquals(NeteaseClientConfig.PC_RESOLUTION, beforeServerCookies[CookieKeys.RESOLUTION])
        assertEquals("", beforeServerCookies[CookieKeys.MOBILE_NAME])
        assertEquals(deviceId, beforeServerCookies[CookieKeys.DEVICE_ID])
        assertEquals("0123456789abcdef0123456789abcdef,1700000000000", beforeServerCookies["_ntes_nnid"])
        assertEquals("abcdef.1700000000000.01.0", beforeServerCookies["WNMCID"])
        assertEquals("1.0.0", beforeServerCookies["WEVNSM"])
        assertEquals("true", beforeServerCookies["__remember_me"])
        assertFalse(beforeServerCookies.containsKey("NMTID"))
        assertFalse(beforeServerCookies.containsKey("MUSIC_A"))

        // After server returns Set-Cookie: both NMTID and MUSIC_A are reused
        cacheServerSessionCookies(
            listOf(
                "NMTID=server_real_nmtid_001; Path=/; Domain=.163.com",
                "MUSIC_A=server_real_music_a_token; Path=/; HttpOnly"
            )
        )
        assertEquals("server_real_nmtid_001", getCachedServerNmtid())
        assertEquals("server_real_music_a_token", getCachedMusicA())

        val afterServerCookies = buildQrRequestCookieMap(baseCookies = emptyMap(), deviceId = deviceId)
        assertEquals("server_real_nmtid_001", afterServerCookies["NMTID"])
        assertEquals("server_real_music_a_token", afterServerCookies["MUSIC_A"])
    }
}
