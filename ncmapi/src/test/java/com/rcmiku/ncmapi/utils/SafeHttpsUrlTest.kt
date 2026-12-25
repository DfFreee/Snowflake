package com.rcmiku.ncmapi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeHttpsUrlTest {

    @Test
    fun upgradesKnownNeteaseAndBilibiliHttpMediaUrlsToHttps() {
        assertEquals(
            "https://p1.music.126.net/abc/123.jpg?param=512y512",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://p1.music.126.net/abc/123.jpg?param=512y512")
        )
        assertEquals(
            "https://m7.music.126.net/20261225/stream.mp3",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://m7.music.126.net/20261225/stream.mp3")
        )
        assertEquals(
            "https://music.126.net/cover.jpg",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://music.126.net/cover.jpg")
        )
        assertEquals(
            "https://m8.127.net/audio.flac",
            SafeHttpsUrl.upgradeKnownMediaUrl("HTTP://m8.127.net/audio.flac")
        )
        assertEquals(
            "https://music.163.com/song/media/outer/url?id=123.mp3",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://music.163.com/song/media/outer/url?id=123.mp3")
        )
        assertEquals(
            "https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/123.m4s?sign=abc",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://upos-sz-mirrorcos.bilivideo.com/upgcxcode/123.m4s?sign=abc")
        )
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/abc.jpg",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://i0.hdslb.com/bfs/archive/abc.jpg")
        )
    }

    @Test
    fun leavesUnknownHostsAndNonHttpSchemesUntouched() {
        assertEquals(
            "https://p1.music.126.net/abc.jpg",
            SafeHttpsUrl.upgradeKnownMediaUrl("https://p1.music.126.net/abc.jpg")
        )
        assertEquals(
            "content://media/external/audio/media/42",
            SafeHttpsUrl.upgradeKnownMediaUrl("content://media/external/audio/media/42")
        )
        assertEquals(
            "file:///storage/emulated/0/Music/a.flac",
            SafeHttpsUrl.upgradeKnownMediaUrl("file:///storage/emulated/0/Music/a.flac")
        )
        assertEquals(
            "http://example.com/untrusted.mp3",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://example.com/untrusted.mp3")
        )
        assertEquals(
            "http://evil-126.net/fake.mp3",
            SafeHttpsUrl.upgradeKnownMediaUrl("http://evil-126.net/fake.mp3")
        )
        assertFalse(SafeHttpsUrl.isKnownMediaHost("evil-126.net"))
        assertTrue(SafeHttpsUrl.isKnownMediaHost("m701.music.126.net"))
        assertNull(SafeHttpsUrl.upgradeKnownMediaUrl(null))
        assertEquals("", SafeHttpsUrl.upgradeKnownMediaUrl(""))
    }
}
