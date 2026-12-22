package com.rcmiku.ncmapi

import com.rcmiku.ncmapi.model.ProgramRadioResponse
import com.rcmiku.ncmapi.model.RadioInfoResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastModelParsingTest {

    private val parser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun parsesTopLevelByRadioResponseWithoutDataWrapper() {
        val raw = """
            {
              "count": 705,
              "code": 200,
              "more": true,
              "programs": [
                {
                  "id": 2500123456,
                  "name": "第 1 期：凌晨的耳机与白噪音",
                  "coverUrl": "https://p1.music.126.net/prog-cover.jpg",
                  "listenerCount": 18234,
                  "createTime": 1730000000000,
                  "mainSong": {
                    "id": 99887766,
                    "name": "第 1 期：凌晨的耳机与白噪音",
                    "artists": [{ "id": 1001, "name": "Snowflake FM" }],
                    "duration": 245000
                  },
                  "dj": {
                    "nickname": "夜航主播",
                    "avatarUrl": "https://p1.music.126.net/avatar.jpg"
                  }
                }
              ]
            }
        """.trimIndent()

        val resp = parser.decodeFromString<ProgramRadioResponse>(raw)
        assertEquals(200, resp.code)
        assertEquals(705, resp.count)
        assertTrue(resp.resolvedMore)
        assertEquals(1, resp.resolvedPrograms.size)
        val first = resp.resolvedPrograms.first()
        assertEquals(2500123456L, first.id)
        assertEquals("https://p1.music.126.net/prog-cover.jpg", first.picUrl)
        assertEquals(18234L, first.listenerCount)
        assertEquals(99887766L, first.mainSong.id)
        assertEquals(245000L, first.mainSong.duration)
        assertEquals("Snowflake FM", first.mainSong.artists.first().name)
    }

    @Test
    fun parsesNestedProgramRadioDataFallback() {
        val raw = """
            {
              "code": 200,
              "data": {
                "more": false,
                "programs": [
                  {
                    "id": 101,
                    "name": "Nested Ep",
                    "mainSong": { "id": 202, "name": "Nested Ep" }
                  }
                ]
              }
            }
        """.trimIndent()

        val resp = parser.decodeFromString<ProgramRadioResponse>(raw)
        assertFalse(resp.resolvedMore)
        assertEquals(1, resp.resolvedPrograms.size)
        assertEquals(101L, resp.resolvedPrograms.first().id)
    }

    @Test
    fun parsesRadioInfoWithPicUrlOnlyAndRealCounts() {
        val raw = """
            {
              "code": 200,
              "data": {
                "id": 793745436,
                "name": "晚安播客电台",
                "picUrl": "https://p2.music.126.net/radio-pic.jpg",
                "programCount": 705,
                "subCount": 124560,
                "playCount": 0,
                "desc": "真实 /api/djradio/v2/get 返回仅含 picUrl 不含 coverUrl",
                "subed": true,
                "dj": {
                  "nickname": "主播A",
                  "avatarUrl": "https://p2.music.126.net/dj.jpg"
                }
              }
            }
        """.trimIndent()

        val resp = parser.decodeFromString<RadioInfoResponse>(raw)
        assertEquals(793745436L, resp.data.id)
        assertEquals("https://p2.music.126.net/radio-pic.jpg", resp.data.picUrl)
        assertEquals(705, resp.data.programCount)
        assertEquals(124560L, resp.data.subCount)
        assertEquals(0.0, resp.data.playCount, 0.001)
        assertTrue(resp.data.subed)
    }
}
