package com.rcmiku.ncmapi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieLoginParserTest {

    private val sampleToken = "0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun parseUserCookieInput_acceptsRawMusicUToken() {
        val parsed = parseUserCookieInput("  $sampleToken  ")
        assertEquals(mapOf(CookieKeys.MUSIC_U to sampleToken), parsed)
    }

    @Test
    fun parseUserCookieInput_acceptsKeyValueFragmentWithQuotesAndNewlines() {
        val parsed = parseUserCookieInput("\n  \"MUSIC_U=$sampleToken\" \r\n")
        assertEquals(sampleToken, parsed[CookieKeys.MUSIC_U])
    }

    @Test
    fun parseUserCookieInput_acceptsFullBrowserCookieHeader() {
        val input = "Cookie: NMTID=abc123; MUSIC_U=$sampleToken; __csrf=deadbeef; Path=/; HttpOnly"
        val parsed = parseUserCookieInput(input)
        assertEquals(sampleToken, parsed[CookieKeys.MUSIC_U])
        assertEquals("deadbeef", parsed[CookieKeys.CSRF])
        assertEquals("abc123", parsed["NMTID"])
        assertTrue(!parsed.containsKey("Path"))
        assertTrue(!parsed.containsKey("HttpOnly"))
    }

    @Test
    fun parseUserCookieInput_rejectsBlankTooShortAndInvalidInputs() {
        assertTrue(parseUserCookieInput("").isEmpty())
        assertTrue(parseUserCookieInput("   \n  ").isEmpty())
        assertTrue(parseUserCookieInput("shorttoken").isEmpty())
        assertTrue(parseUserCookieInput("MUSIC_U=short").isEmpty())
        assertTrue(parseUserCookieInput("__csrf=abc123; NMTID=xyz").isEmpty())
        assertTrue(parseUserCookieInput("has space inside token value 123456789").isEmpty())
    }
}
