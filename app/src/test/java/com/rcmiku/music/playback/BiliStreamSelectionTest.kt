package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliStreamSelectionTest {

    @Test
    fun selectsAacMp4aAndOfficialUposMirrorsBeforeDolbyFlacAndPcdn() {
        val raw = """
            {
              "code": 0,
              "data": {
                "dash": {
                  "audio": [
                    {
                      "id": 30251,
                      "codecs": "fLaC",
                      "bandwidth": 1200000,
                      "baseUrl": "https://upos-sz-mirrorcos.bilivideo.com/flac.m4s"
                    },
                    {
                      "id": 30216,
                      "codecs": "mp4a.40.2",
                      "bandwidth": 66000,
                      "baseUrl": "https://upos-sz-mirrorhw.bilivideo.com/aac64.m4s"
                    },
                    {
                      "id": 30280,
                      "codecs": "mp4a.40.2",
                      "bandwidth": 192000,
                      "baseUrl": "https://xy112x.mcdn.bilivideo.cn/pcdn192.m4s",
                      "backupUrl": [
                        "https://upos-sz-mirrorali.bilivideo.com/mirror192.m4s",
                        "https://szbdyd.com/pcdn_bad.m4s"
                      ]
                    },
                    {
                      "id": 30232,
                      "codecs": "mp4a.40.2",
                      "bandwidth": 132000,
                      "baseUrl": "https://upos-sz-mirrorcos.bilivideo.com/aac132.m4s"
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val ordered = BiliAudioFallbackClient.selectOrderedAudioUrls(raw)
        assertEquals(6, ordered.size)
        // Official upos mirrors of AAC tracks come FIRST (30280 -> 30232 -> 30216)
        assertEquals("https://upos-sz-mirrorali.bilivideo.com/mirror192.m4s", ordered[0])
        assertEquals("https://upos-sz-mirrorcos.bilivideo.com/aac132.m4s", ordered[1])
        assertEquals("https://upos-sz-mirrorhw.bilivideo.com/aac64.m4s", ordered[2])
        // Fragile PCDN nodes come AFTER stable mirrors within AAC tier
        assertTrue(ordered.indexOf("https://xy112x.mcdn.bilivideo.cn/pcdn192.m4s") > 2)
        assertTrue(ordered.indexOf("https://szbdyd.com/pcdn_bad.m4s") > 2)
        // FLAC (non-mp4a) ranks last
        assertEquals("https://upos-sz-mirrorcos.bilivideo.com/flac.m4s", ordered.last())
    }

    @Test
    fun extractsFallbackDurlUrls() {
        val raw = """
            {
              "code": 0,
              "data": {
                "durl": [
                  {
                    "url": "https://upos-sz-mirrorcos.bilivideo.com/fallback.mp4",
                    "backup_url": ["https://upos-sz-mirrorali.bilivideo.com/fallback2.mp4"]
                  }
                ]
              }
            }
        """.trimIndent()
        val urls = BiliAudioFallbackClient.extractDurlUrls(raw)
        assertEquals(
            listOf(
                "https://upos-sz-mirrorcos.bilivideo.com/fallback.mp4",
                "https://upos-sz-mirrorali.bilivideo.com/fallback2.mp4"
            ),
            urls
        )
    }

    @Test
    fun detectsExtendedBilibiliCdnDomains() {
        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://abc.bilivideo.com/a.m4s"))
        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://node.szbdyd.com/b.m4s"))
        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://i0.hdslb.com/c.jpg"))
        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://api.biliapi.net/test"))
        assertTrue(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://www.bilibili.com/video/BV1"))
        assertFalse(PlaybackQualityFallbackPolicy.isBilibiliCdnUrl("https://m8.music.126.net/song.mp3"))
    }

    @Test
    fun buildsDistinctReloadedUriWhilePreservingSongIdAndStrippingInternalParams() {
        val original = "123456?fee=0&pl=320000&dl=0&fl=0&st=0"
        val rev1 = SourceReloadUriBuilder.buildReloadedSourceUriString(original, "BV1abc123", rev = 1L)
        val rev2 = SourceReloadUriBuilder.buildReloadedSourceUriString(rev1, null, rev = 2L)

        assertNotEquals(original, rev1)
        assertNotEquals(rev1, rev2)
        assertTrue(rev1.startsWith("123456?"))
        assertTrue(rev1.contains("fee=0&pl=320000"))
        assertTrue(rev1.contains("src_bili=BV1abc123"))
        assertTrue(rev2.contains("src_bili=ncm"))
        assertTrue(rev2.contains("src_rev=2"))
        assertFalse(rev2.contains("BV1abc123"))

        assertEquals(
            "fee=0&pl=320000",
            SourceReloadUriBuilder.stripSourceReloadParams("fee=0&src_bili=BV1&pl=320000&src_rev=9")
        )
        assertNull(SourceReloadUriBuilder.stripSourceReloadParams("src_bili=ncm&src_rev=1"))
    }
}
