/*
 * NetEase Cloud Music audio-match client matching the protocol documented in:
 * https://github.com/XiaoMengXinX/NeteaseCloudMusic-Audio-Recognize-Reverse (GPLv3)
 */
package com.rcmiku.ncmapi.api.recognize

import com.rcmiku.ncmapi.api.apiClient
import com.rcmiku.ncmapi.api.requireSuccess
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import com.rcmiku.ncmapi.utils.json
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

data class AudioMatchCandidate(
    val song: Song,
    val startTimeMs: Long = 0L,
    val matchScore: Int = 0
)

data class AudioMatchResponse(
    val code: Int,
    val candidates: List<AudioMatchCandidate>,
    val rawBody: String = ""
)

object RecognizeApi {
    private const val MATCH_URL = "https://interface.music.163.com/api/music/audio/match"

    /**
     * Queries NetEase Cloud Music's audio-match endpoint with a shazam_v2 AFP fingerprint.
     * Deliberately omits account Cookies to match the upstream standalone client behavior.
     */
    suspend fun audioMatch(
        rawFingerprintBase64: String,
        durationSeconds: Int,
        sessionId: String = UUID.randomUUID().toString()
    ): Result<AudioMatchResponse> = runCatching {
        val safeDuration = durationSeconds.coerceAtLeast(1)
        val formBody = buildString {
            append("sessionId=").append(sessionId.encodeURLParameter())
            append("&algorithmCode=").append("shazam_v2")
            append("&duration=").append(safeDuration)
            append("&rawdata=").append(rawFingerprintBase64.encodeURLParameter())
            append("&times=2")
            append("&decrypt=1")
        }

        val response = apiClient.request(MATCH_URL) {
            method = HttpMethod.Post
            contentType(ContentType.Application.FormUrlEncoded.withParameter("charset", "UTF-8"))
            header("accept", "*/*")
            header("accept-language", "zh-CN,zh-TW;q=0.9,zh;q=0.8")
            header("cache-control", "no-cache")
            header("pragma", "no-cache")
            header("sec-ch-ua-platform", "\"Windows\"")
            header("sec-fetch-dest", "empty")
            header("sec-fetch-mode", "cors")
            header("sec-fetch-site", "none")
            setBody(formBody)
        }
        val body = response.bodyAsText()
        response.requireSuccess(body)
        parseAudioMatchResponse(body)
    }

    fun parseAudioMatchResponse(body: String): AudioMatchResponse {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            ?: return AudioMatchResponse(code = -1, candidates = emptyList(), rawBody = body)

        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 200) {
            return AudioMatchResponse(code = code, candidates = emptyList(), rawBody = body)
        }

        val dataObj = root["data"] as? JsonObject
        val resultArray = (dataObj?.get("result") as? JsonArray) ?: emptyArrayJson()

        val candidates = resultArray.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val songObj = obj["song"] as? JsonObject ?: return@mapNotNull null
            val song = parseSongFlexible(songObj) ?: return@mapNotNull null
            val startTimeMs = obj["startTime"]?.jsonPrimitive?.longOrNull ?: 0L
            val score = obj["score"]?.jsonPrimitive?.intOrNull
                ?: obj["matchScore"]?.jsonPrimitive?.intOrNull
                ?: 0
            AudioMatchCandidate(
                song = song,
                startTimeMs = startTimeMs,
                matchScore = score
            )
        }.sortedWith(
            compareByDescending<AudioMatchCandidate> { it.matchScore }
                .thenBy { it.startTimeMs }
        ).distinctBy { it.song.id }

        return AudioMatchResponse(code = code, candidates = candidates, rawBody = body)
    }

    private fun parseSongFlexible(obj: JsonObject): Song? {
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return null
        if (id <= 0L) return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val duration = obj["dt"]?.jsonPrimitive?.longOrNull
            ?: obj["duration"]?.jsonPrimitive?.longOrNull
            ?: 0L
        val fee = obj["fee"]?.jsonPrimitive?.intOrNull ?: 0

        // Supports both modern "ar"/"al" and legacy "artists"/"album" JSON shapes.
        val artistsArray = (obj["ar"] as? JsonArray) ?: (obj["artists"] as? JsonArray)
        val artists = artistsArray?.mapNotNull { elem ->
            val a = elem as? JsonObject ?: return@mapNotNull null
            Artist(
                id = a["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                name = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }.orEmpty()

        val albumObj = (obj["al"] as? JsonObject) ?: (obj["album"] as? JsonObject)
        val album = if (albumObj != null) {
            val picUrl = albumObj["picUrl"]?.jsonPrimitive?.contentOrNull
                ?: albumObj["blurPicUrl"]?.jsonPrimitive?.contentOrNull
                ?: ""
            SongAlbum(
                id = albumObj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                name = albumObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                picUrl = picUrl,
                pic = albumObj["pic"]?.jsonPrimitive?.longOrNull ?: 0L
            )
        } else {
            SongAlbum()
        }

        return Song(
            id = id,
            name = name,
            ar = artists,
            al = album,
            dt = duration,
            fee = fee
        )
    }

    private fun emptyArrayJson(): JsonArray = JsonArray(emptyList<JsonElement>())
}
