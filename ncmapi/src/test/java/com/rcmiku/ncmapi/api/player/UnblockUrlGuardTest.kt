package com.rcmiku.ncmapi.api.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnblockUrlGuardTest {

    @Test
    fun returnsNullWhenUnblockUrlIsBlankOrWhitespace() {
        assertNull(PlayerApi.resolveUnblockMatchEndpoint(null))
        assertNull(PlayerApi.resolveUnblockMatchEndpoint(""))
        assertNull(PlayerApi.resolveUnblockMatchEndpoint("   \t\n  "))
    }

    @Test
    fun rejectsNonHttpSchemes() {
        assertNull(PlayerApi.resolveUnblockMatchEndpoint("ftp://example.com"))
        assertNull(PlayerApi.resolveUnblockMatchEndpoint("example.com/match"))
        assertNull(PlayerApi.resolveUnblockMatchEndpoint("/match"))
    }

    @Test
    fun normalizesValidHttpAndHttpsEndpoints() {
        assertEquals(
            "https://my-unblock.example/match",
            PlayerApi.resolveUnblockMatchEndpoint("https://my-unblock.example/")
        )
        assertEquals(
            "http://127.0.0.1:8080/match",
            PlayerApi.resolveUnblockMatchEndpoint("  http://127.0.0.1:8080///  ")
        )
    }
}
