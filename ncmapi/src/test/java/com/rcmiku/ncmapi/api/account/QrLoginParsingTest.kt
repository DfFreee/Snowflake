package com.rcmiku.ncmapi.api.account

import com.rcmiku.ncmapi.model.QrKeyResponse
import com.rcmiku.ncmapi.model.QrLoginStatus
import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.json
import com.rcmiku.ncmapi.utils.parseSetCookieHeaders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrLoginParsingTest {

    @Test
    fun qrKeyResponseSupportsBothTopLevelAndNestedData() {
        val topLevel = json.decodeFromString<QrKeyResponse>("""{"code":200,"unikey":"abc-123"}""")
        assertEquals("abc-123", topLevel.resolvedUnikey())

        val nested = json.decodeFromString<QrKeyResponse>("""{"code":200,"data":{"code":200,"unikey":"nested-456"}}""")
        assertEquals("nested-456", nested.resolvedUnikey())
    }

    @Test
    fun status800To802ParseCorrectly() {
        val waiting = AccountApi.parseQrCheckResult("""{"code":801,"message":"等待扫码"}""")
        assertEquals(QrLoginStatus.WAITING_SCAN, waiting.response.code)
        assertTrue(waiting.cookieMap.isEmpty())

        val confirm = AccountApi.parseQrCheckResult(
            """{"code":802,"message":"待确认","nickname":"SnowUser","avatarUrl":"https://example.com/a.jpg"}"""
        )
        assertEquals(QrLoginStatus.WAITING_CONFIRM, confirm.response.code)
        assertEquals("SnowUser", confirm.response.nickname)
        assertEquals("https://example.com/a.jpg", confirm.response.avatarUrl)

        val expired = AccountApi.parseQrCheckResult("""{"code":800,"message":"二维码不存在或已过期"}""")
        assertEquals(QrLoginStatus.EXPIRED, expired.response.code)
    }

    @Test
    fun status803ExtractsMusicUAndCsrfFromSetCookieHeaders() {
        val setCookies = listOf(
            "MUSIC_U=secret_token_xyz; Path=/; Domain=.music.163.com; HttpOnly; Max-Age=2592000",
            "__csrf=csrf_token_999; Path=/; SameSite=Lax; Secure",
            "NMTID=nmt_val; Path=/",
            "EMPTY_DEL=; Path=/; Max-Age=0"
        )
        val result = AccountApi.parseQrCheckResult(
            body = """{"code":803,"message":"授权登陆成功"}""",
            setCookieHeaders = setCookies
        )

        assertEquals(QrLoginStatus.AUTHORIZED, result.response.code)
        assertEquals("secret_token_xyz", result.cookieMap[CookieKeys.MUSIC_U])
        assertEquals("csrf_token_999", result.cookieMap[CookieKeys.CSRF])
        assertEquals("nmt_val", result.cookieMap["NMTID"])
        assertFalse(result.cookieMap.containsKey("EMPTY_DEL"))
        assertFalse(result.cookieMap.containsKey("Path"))
        assertTrue(result.cookieString.contains("MUSIC_U=secret_token_xyz"))
        assertTrue(result.cookieString.contains("__csrf=csrf_token_999"))
    }

    @Test
    fun setCookieHeadersOverrideFallbackBodyCookie() {
        val parsed = parseSetCookieHeaders(
            listOf(
                "MUSIC_U=fresh_header_token; Path=/; HttpOnly",
                "__csrf=fresh_csrf; Path=/"
            )
        )
        val result = AccountApi.parseQrCheckResult(
            body = """{"code":803,"cookie":"MUSIC_U=old_body_token; __csrf=old_csrf"}""",
            setCookieHeaders = listOf(
                "MUSIC_U=fresh_header_token; Path=/; HttpOnly",
                "__csrf=fresh_csrf; Path=/"
            )
        )

        assertEquals(parsed[CookieKeys.MUSIC_U], result.cookieMap[CookieKeys.MUSIC_U])
        assertEquals("fresh_header_token", result.cookieMap[CookieKeys.MUSIC_U])
        assertEquals("fresh_csrf", result.cookieMap[CookieKeys.CSRF])
    }
}
