package com.rcmiku.ncmapi.api

import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.recognize.RecognizeApi
import com.rcmiku.ncmapi.model.PlaylistDetailResponse
import com.rcmiku.ncmapi.model.SongUrlResponse
import com.rcmiku.ncmapi.utils.SafeHttpsUrl
import com.rcmiku.ncmapi.utils.json as apiJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Offline Ktor MockEngine contract tests covering the 5 critical network response shapes
 * without touching live endpoints or adding any bytes to the Release APK.
 */
class NeteaseMockEngineContractTest {

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun playlistDetailContract_preservesTrackAddedAtTimestampsAndToleratesMissingFields() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "code": 200,
                      "playlist": {
                        "id": 8888,
                        "name": "雪花红心歌单",
                        "specialType": 5,
                        "trackIds": [
                          { "id": 101, "at": 1700000001000 },
                          { "id": 102, "at": 1700000002000 },
                          { "id": 103 }
                        ],
                        "tracks": [
                          { "id": 101, "name": "Song A" }
                        ]
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = jsonHeaders()
            )
        }
        val client = HttpClient(mockEngine)
        try {
            val body = client.get("https://interface.music.163.com/eapi/v6/playlist/detail").bodyAsText()
            val parsed = apiJson.decodeFromString<PlaylistDetailResponse>(body)
            assertEquals(8888L, parsed.playlist.id)
            assertEquals("雪花红心歌单", parsed.playlist.name)
            assertEquals(5, parsed.playlist.specialType)
            assertEquals(1, parsed.playlist.getAllTracks().size)
            val atMap = parsed.playlist.trackAddedAtMap()
            assertEquals(1700000001000L, atMap[101L])
            assertEquals(1700000002000L, atMap[102L])
            assertNull(atMap[103L])
        } finally {
            client.close()
        }
    }

    @Test
    fun songPlayUrlContract_upgradesHttpMusic126ToHttpsAndHandlesEmptyVipUrl() = runTest {
        val mockEngine = MockEngine { request ->
            val body = if (request.url.encodedPath.contains("vip-missing")) {
                """{ "code": 200, "data": [ { "id": 202, "url": null, "br": 0, "time": 0 } ] }"""
            } else {
                """{ "code": 200, "data": [ { "id": 201, "url": "http://m7.music.126.net/2026/song.mp3", "br": 320000, "time": 215000 } ] }"""
            }
            respond(content = body, status = HttpStatusCode.OK, headers = jsonHeaders())
        }
        val client = HttpClient(mockEngine)
        try {
            val okBody = client.post("https://interface.music.163.com/eapi/song/enhance/player/url/v1").bodyAsText()
            val okResp = apiJson.decodeFromString<SongUrlResponse>(okBody)
            val upgraded = okResp.copy(data = okResp.data.map { it.copy(url = SafeHttpsUrl.upgradeKnownMediaUrl(it.url)) })
            assertEquals("https://m7.music.126.net/2026/song.mp3", upgraded.data.first().url)
            assertTrue(PlayerApi.isPlayableFullResponse(upgraded))

            val emptyBody = client.post("https://interface.music.163.com/eapi/vip-missing").bodyAsText()
            val emptyResp = apiJson.decodeFromString<SongUrlResponse>(emptyBody)
            assertNull(SafeHttpsUrl.upgradeKnownMediaUrl(emptyResp.data.first().url))
            assertFalse(PlayerApi.isPlayableFullResponse(emptyResp))
        } finally {
            client.close()
        }
    }

    @Test
    fun bilibiliMediaContract_upgradesAudioAndCoverUrlsToHttps() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "code": 0,
                      "data": {
                        "cover": "http://i0.hdslb.com/bfs/archive/snowflake.jpg",
                        "dash": {
                          "audio": [
                            { "id": 30280, "baseUrl": "http://upos-sz-mirrorcos.bilivideo.com/upgcxcode/123.m4s" }
                          ]
                        }
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = jsonHeaders()
            )
        }
        val client = HttpClient(mockEngine)
        try {
            val root = apiJson.parseToJsonElement(
                client.get("https://api.bilibili.com/x/player/playurl").bodyAsText()
            ).jsonObject
            val data = root["data"]!!.jsonObject
            val cover = SafeHttpsUrl.upgradeKnownMediaUrl(data["cover"]!!.jsonPrimitive.content)
            val audioUrl = SafeHttpsUrl.upgradeKnownMediaUrl(
                data["dash"]!!.jsonObject["audio"]!!.jsonArray.first().jsonObject["baseUrl"]!!.jsonPrimitive.content
            )
            assertEquals("https://i0.hdslb.com/bfs/archive/snowflake.jpg", cover)
            assertEquals("https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/123.m4s", audioUrl)
        } finally {
            client.close()
        }
    }

    @Test
    fun recognizeContract_handlesEmptyAndSortsMultipleCandidatesByScore() = runTest {
        val mockEngine = MockEngine { req ->
            val body = if (req.url.parameters["empty"] == "true") {
                """{ "code": 200, "data": { "result": [] } }"""
            } else {
                """
                    {
                      "code": 200,
                      "data": {
                        "result": [
                          { "score": 60, "startTime": 1000, "song": { "id": 11, "name": "Candidate Low" } },
                          { "score": 95, "startTime": 2000, "song": { "id": 22, "name": "Candidate Top" } },
                          { "score": 80, "startTime": 500, "song": { "id": 22, "name": "Duplicate Lower" } }
                        ]
                      }
                    }
                """.trimIndent()
            }
            respond(content = body, status = HttpStatusCode.OK, headers = jsonHeaders())
        }
        val client = HttpClient(mockEngine)
        try {
            val emptyResp = RecognizeApi.parseAudioMatchResponse(
                client.post("https://interface.music.163.com/api/music/audio/match?empty=true").bodyAsText()
            )
            assertEquals(200, emptyResp.code)
            assertTrue(emptyResp.candidates.isEmpty())

            val multiResp = RecognizeApi.parseAudioMatchResponse(
                client.post("https://interface.music.163.com/api/music/audio/match").bodyAsText()
            )
            assertEquals(2, multiResp.candidates.size)
            assertEquals(22L, multiResp.candidates[0].song.id)
            assertEquals(95, multiResp.candidates[0].matchScore)
            assertEquals(11L, multiResp.candidates[1].song.id)
        } finally {
            client.close()
        }
    }

    @Test
    fun errorContracts_http500MalformedJsonAndNetworkErrorReturnFailureSafely() = runTest {
        val mockEngine = MockEngine { req ->
            when (req.url.parameters["case"]) {
                "500" -> respond("server boom", HttpStatusCode.InternalServerError)
                "badjson" -> respond("{ not valid json", HttpStatusCode.OK, jsonHeaders())
                else -> throw IOException("simulated offline")
            }
        }
        val client = HttpClient(mockEngine)
        try {
            val http500Result = runCatching {
                val resp = client.get("https://interface.music.163.com/test?case=500")
                val body = resp.bodyAsText()
                resp.requireSuccess(body)
                body
            }
            assertTrue(http500Result.isFailure)
            assertTrue(http500Result.exceptionOrNull()?.message.orEmpty().contains("500"))

            val badJsonResult = runCatching {
                val body = client.get("https://interface.music.163.com/test?case=badjson").bodyAsText()
                apiJson.decodeFromString<PlaylistDetailResponse>(body)
            }
            assertTrue(badJsonResult.isFailure)

            val networkResult = runCatching {
                client.get("https://interface.music.163.com/test?case=io").bodyAsText()
            }
            assertTrue(networkResult.isFailure)
            assertTrue(networkResult.exceptionOrNull() is IOException)
        } finally {
            client.close()
        }
    }
}
