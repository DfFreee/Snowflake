package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliAudioClientHeaderTest {

    @Test
    fun standardHeadersIncludeAnti412BrowserFieldsAndOptionalCookie() {
        val headers = BiliAudioFallbackClient.buildStandardHeaders("buvid3=abc; b_nut=123")
        assertEquals(BiliAudioFallbackClient.ORIGIN, headers["Origin"])
        assertEquals(BiliAudioFallbackClient.REFERER, headers["Referer"])
        assertEquals(BiliAudioFallbackClient.ACCEPT_HEADER, headers["Accept"])
        assertEquals(BiliAudioFallbackClient.ACCEPT_LANGUAGE_HEADER, headers["Accept-Language"])
        assertEquals(BiliAudioFallbackClient.DESKTOP_USER_AGENT, headers["User-Agent"])
        assertEquals("buvid3=abc; b_nut=123", headers["Cookie"])

        val noCookieHeaders = BiliAudioFallbackClient.buildStandardHeaders(null)
        assertTrue(!noCookieHeaders.containsKey("Cookie"))
    }

    @Test
    fun extractsBuvid3AndBNutFromSetCookieHeaders() {
        val cookie = BiliAudioFallbackClient.extractSessionCookies(
            listOf(
                "buvid3=XYZ-123; Path=/; Domain=.bilibili.com",
                "other=ignored; Path=/",
                "b_nut=1730000000; Path=/; Secure"
            )
        )
        assertEquals("buvid3=XYZ-123; b_nut=1730000000", cookie)
        assertNull(BiliAudioFallbackClient.extractSessionCookies(listOf("foo=bar; Path=/")))
    }

    @Test
    fun parsesCidFromPagelistAndViewFallback() {
        val pagelist = """{"code":0,"data":[{"cid":987654321,"page":1}]}"""
        assertEquals(987654321L, BiliAudioFallbackClient.parseCidFromPagelistJson(pagelist))
        assertNull(BiliAudioFallbackClient.parseCidFromPagelistJson("""{"code":-404,"data":[]}"""))

        val view = """{"code":0,"data":{"bvid":"BV1xx411c7mD","cid":1122334455}}"""
        assertEquals(1122334455L, BiliAudioFallbackClient.parseCidFromViewJson(view))
        assertNull(BiliAudioFallbackClient.parseCidFromViewJson("""{"code":-412,"data":{}}"""))
    }
}
