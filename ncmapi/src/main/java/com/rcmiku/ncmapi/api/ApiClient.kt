package com.rcmiku.ncmapi.api

import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.NeteaseClientConfig
import com.rcmiku.ncmapi.utils.json as apiJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

var UNBLOCK_BASE_URL = ""

/** Shared HTTP client. Third-party matching requests must not receive the account Cookie. */
val apiClient = HttpClient(OkHttp) {
    defaultRequest {
        header("User-Agent", NeteaseClientConfig.USER_AGENT)
        header("Accept", "application/json")
    }
}

enum class NeteaseEncryption { WEAPI, EAPI }
data class NeteaseRouteSpec(
    val uri: String,
    val data: Map<String, Any>,
    val encryption: NeteaseEncryption,
    val isQrLogin: Boolean = false
)
private typealias Encryption = NeteaseEncryption
private typealias Route = NeteaseRouteSpec
private const val WEB_DOMAIN = "https://music.163.com"
private const val API_DOMAIN = "https://interface.music.163.com"
private const val CLIENT_LOG_DOMAIN = "https://clientlog.music.163.com"

@Volatile
private var stableDeviceId: String = UUID.randomUUID().toString().replace("-", "")
private val sessionNmtid: String = UUID.randomUUID().toString().replace("-", "")

/**
 * Injects a persisted device identifier so QR login requests do not rotate IDs on every launch.
 */
fun setStableDeviceId(id: String) {
    val normalized = id.trim()
    if (normalized.isNotEmpty()) {
        stableDeviceId = normalized
    }
}

fun getStableDeviceId(): String = stableDeviceId

private val androidOnlyCookieKeys = setOf(
    CookieKeys.MOBILE_NAME,
    CookieKeys.CHANNEL,
    CookieKeys.RESOLUTION,
    CookieKeys.OS_VER,
    CookieKeys.VERSION_CODE
)

fun buildQrRequestCookieMap(
    baseCookies: Map<String, String> = CookieProvider.getCookieMap(),
    deviceId: String = stableDeviceId,
    nmtid: String = sessionNmtid
): Map<String, String> = buildMap {
    baseCookies.forEach { (k, v) ->
        if (k !in androidOnlyCookieKeys) {
            put(k, v)
        }
    }
    putAll(NeteaseClientConfig.pcQrCookieOverrides)
    put(CookieKeys.DEVICE_ID, deviceId)
    if (!containsKey("NMTID")) {
        put("NMTID", nmtid)
    }
}

fun buildNeteaseRouteSpec(path: String, p: Map<String, Any> = emptyMap()): NeteaseRouteSpec =
    route(path, p)

private fun route(path: String, p: Map<String, Any>): Route {
    fun required(key: String): Any = requireNotNull(p[key]) { "Missing $key for $path" }
    fun weapi(uri: String, data: Map<String, Any> = emptyMap()) = Route(uri, data, Encryption.WEAPI)
    fun eapi(uri: String, data: Map<String, Any> = emptyMap(), isQrLogin: Boolean = false) =
        Route(uri, data, Encryption.EAPI, isQrLogin = isQrLogin)
    return when (path) {
        "/album" -> weapi("/api/v1/album/${required("id")}")
        "/album/detail/dynamic" -> eapi("/api/album/detail/dynamic", mapOf("id" to required("id")))
        "/album/new" -> weapi("/api/album/new", mapOf("limit" to (p["limit"] ?: 30), "offset" to 0, "total" to true, "area" to "ALL"))
        "/album/sub" -> weapi("/api/album/${if (p["t"].toString() == "1") "sub" else "unsub"}", mapOf("id" to required("id")))
        "/album/sublist" -> weapi("/api/album/sublist", mapOf("limit" to (p["limit"] ?: 25), "offset" to (p["offset"] ?: 0), "total" to true))
        "/artist/album" -> weapi("/api/artist/albums/${required("id")}", mapOf("limit" to (p["limit"] ?: 30), "offset" to (p["offset"] ?: 0), "total" to true))
        "/artist/detail" -> eapi("/api/artist/head/info/get", mapOf("id" to required("id")))
        "/artist/top/song" -> weapi("/api/artist/top/song", mapOf("id" to required("id")))
        "/cloudsearch" -> eapi("/api/cloudsearch/pc", mapOf("s" to required("keywords"), "type" to (p["type"] ?: 1), "limit" to (p["limit"] ?: 30), "offset" to (p["offset"] ?: 0), "total" to true))
        "/dj/detail" -> weapi("/api/djradio/v2/get", mapOf("id" to required("rid")))
        "/dj/program" -> weapi("/api/dj/program/byradio", mapOf("radioId" to required("rid"), "limit" to (p["limit"] ?: 30), "offset" to (p["offset"] ?: 0), "asc" to false))
        "/likelist" -> eapi("/api/song/like/get", p.filterKeys { it == "uid" })
        "/login/qr/key" -> eapi(
            "/api/login/qrcode/unikey",
            mapOf("type" to (p["type"] ?: 3)),
            isQrLogin = true
        )
        "/login/qr/check" -> eapi(
            "/api/login/qrcode/client/login",
            mapOf(
                "key" to required("key"),
                "type" to (p["type"] ?: 3),
                "noCheckToken" to true
            ),
            isQrLogin = true
        )
        "/lyric" -> eapi("/api/song/lyric", mapOf("id" to required("id"), "tv" to -1, "lv" to -1, "rv" to -1, "kv" to -1, "_nmclfl" to 1))
        "/lyric/new" -> eapi(
            "/api/song/lyric/v1",
            mapOf(
                "id" to required("id"),
                "cp" to false,
                "tv" to 0,
                "lv" to 0,
                "rv" to 0,
                "kv" to 0,
                "yv" to 0,
                "ytv" to 0,
                "yrv" to 0
            )
        )
        "/fm_trash" -> weapi("/api/radio/trash/add", mapOf("songId" to required("songId")))
        "/playmode/intelligence/list" -> eapi(
            "/api/playmode/intelligence/list",
            mapOf(
                "songId" to required("songId"),
                "playlistId" to required("playlistId"),
                "startMusicId" to (p["startMusicId"] ?: required("songId")),
                "type" to "fromPlayOne",
                "count" to (p["count"] ?: 50)
            )
        )
        "/recommend/dislike" -> eapi(
            "/api/v2/discovery/recommend/dislike",
            mapOf(
                "resId" to required("songId"),
                "resType" to 4,
                "sceneType" to 1
            )
        )
        "/personalized" -> weapi("/api/personalized/playlist", mapOf("limit" to (p["limit"] ?: 30), "total" to true, "n" to 1000))
        "/playlist/create" -> weapi(
            "/api/playlist/create",
            mapOf(
                "name" to required("name"),
                "privacy" to (p["privacy"] ?: "0"),
                "type" to (p["type"] ?: "NORMAL")
            )
        )
        "/playlist/delete" -> weapi("/api/playlist/remove", mapOf("ids" to "[${required("id")}]"))
        "/playlist/detail" -> eapi("/api/v6/playlist/detail", mapOf("id" to required("id"), "n" to 100000, "s" to 8))
        "/playlist/detail/dynamic" -> eapi("/api/playlist/detail/dynamic", mapOf("id" to required("id")))
        "/playlist/subscribe" -> eapi("/api/playlist/${if (p["t"].toString() == "1") "subscribe" else "unsubscribe"}", mapOf("id" to required("id")))
        "/playlist/track/add", "/playlist/track/delete" -> {
            val ids = (p["tracks"] ?: p["ids"] ?: "").toString().split(',').filter { it.isNotBlank() }
            val tracks = apiJson.encodeToString(JsonArray.serializer(), JsonArray(ids.map { buildJsonObject { put("type", JsonPrimitive(3)); put("id", JsonPrimitive(it)) } }))
            weapi("/api/playlist/track/${if (path.endsWith("add")) "add" else "delete"}", mapOf("id" to (p["pid"] ?: p["id"] ?: error("Missing playlist ID")), "tracks" to tracks))
        }
        "/recommend/songs" -> weapi("/api/v3/discovery/recommend/songs")
        "/search/suggest" -> weapi("/api/search/suggest/web", mapOf("s" to required("keywords")))
        "/song/like" -> eapi("/api/song/like", mapOf("trackId" to required("id"), "userid" to required("uid"), "like" to required("like")))
        "/song/url/v1" -> eapi("/api/song/enhance/player/url/v1", mapOf("ids" to "[${required("id")}]", "level" to (p["level"] ?: "standard"), "encodeType" to "flac"))
        "/toplist" -> eapi("/api/toplist")
        "/user/account" -> weapi("/api/nuser/account/get")
        "/user/cloud" -> weapi("/api/v1/cloud/get", mapOf("limit" to (p["limit"] ?: 30), "offset" to (p["offset"] ?: 0)))
        "/user/playlist" -> weapi("/api/user/playlist", mapOf("uid" to required("uid"), "limit" to (p["limit"] ?: 1000), "offset" to (p["offset"] ?: 0), "includeVideo" to true))
        "/user/record" -> weapi("/api/v1/play/record", mapOf("uid" to required("uid"), "type" to (p["type"] ?: 0)))
        else -> error("Unsupported NetEase route: $path")
    }
}

private fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is List<*> -> JsonArray(map { it.toJsonElement() })
    is Map<*, *> -> JsonObject(entries.associate { it.key.toString() to it.value.toJsonElement() })
    else -> JsonPrimitive(toString())
}

private fun cookieMap(os: String? = null, isQrLogin: Boolean = false): Map<String, String> =
    if (isQrLogin) {
        buildQrRequestCookieMap()
    } else {
        buildMap {
            putAll(NeteaseClientConfig.cookieOverrides)
            put(CookieKeys.DEVICE_ID, stableDeviceId)
            putAll(CookieProvider.getCookieMap())
            if (os != null) put(CookieKeys.OS, os)
        }
    }

data class NeteaseRawResponse(
    val body: String,
    val setCookies: List<String> = emptyList()
)

private suspend fun sendWithHeaders(route: Route, os: String? = null, domain: String? = null): NeteaseRawResponse {
    val cookie = cookieMap(os = os, isQrLogin = route.isQrLogin)
    val csrf = cookie[CookieKeys.CSRF].orEmpty()
    val headerKeys = if (route.isQrLogin) {
        listOf("deviceId", "os", "appver")
    } else {
        listOf("osver", "deviceId", "os", "appver", "versioncode", "mobilename", "resolution", "channel")
    }
    val header = buildMap<String, Any> {
        headerKeys.forEach { key ->
            cookie[key]?.let { put(key, it) }
        }
        put("buildver", (System.currentTimeMillis() / 1000).toString())
        put("requestId", "${System.currentTimeMillis()}_${(0..9999).random()}")
        put("__csrf", csrf)
        if (!route.isQrLogin) {
            cookie[CookieKeys.MUSIC_U]?.let { put(CookieKeys.MUSIC_U, it) }
        }
    }
    val data = route.data.toMutableMap()
    if (route.encryption == Encryption.EAPI) data["header"] = header else data["csrf_token"] = csrf
    val json = apiJson.encodeToString(JsonObject.serializer(), data.toJsonElement() as JsonObject)
    val fields = when (route.encryption) {
        Encryption.WEAPI -> NeteaseCrypto.weapi(json)
        Encryption.EAPI -> NeteaseCrypto.eapi(route.uri, json)
    }
    val url = when (route.encryption) {
        Encryption.WEAPI -> (domain ?: WEB_DOMAIN) + "/weapi/" + route.uri.removePrefix("/api/")
        Encryption.EAPI -> (domain ?: API_DOMAIN) + "/eapi/" + route.uri.removePrefix("/api/")
    }
    val response = apiClient.request(url) {
        method = HttpMethod.Post
        contentType(ContentType.Application.FormUrlEncoded)
        if (route.isQrLogin) {
            header("User-Agent", NeteaseClientConfig.PC_USER_AGENT)
        } else if (os == "osx") {
            header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
        }
        header("Cookie", cookie.entries.joinToString("; ") { "${it.key}=${it.value}" })
        if (route.encryption == Encryption.WEAPI) header("Referer", WEB_DOMAIN)
        setBody(fields.entries.joinToString("&") { (key, value) ->
            "${key.encodeURLParameter()}=${value.encodeURLParameter()}"
        })
    }
    val body = response.bodyAsText()
    response.requireSuccess(body)
    return NeteaseRawResponse(
        body = body,
        setCookies = response.headers.getAll("Set-Cookie").orEmpty()
    )
}

private suspend fun send(route: Route, os: String? = null, domain: String? = null): String =
    sendWithHeaders(route, os, domain).body

suspend fun requestNeteaseWithCookies(path: String, params: Map<String, Any> = emptyMap()): NeteaseRawResponse {
    return sendWithHeaders(route(path, params))
}

private suspend fun scrobble(p: Map<String, Any>): String {
    val id = requireNotNull(p["id"])
    val sourceId = p["sourceid"] ?: id
    val common = mapOf("id" to id, "type" to "song", "mainsite" to "1", "mainsiteWeb" to "1", "content" to "id=$sourceId")
    val start = mapOf("action" to "startplay", "json" to common)
    val play = mapOf("action" to "play", "json" to common + mapOf("download" to 0, "end" to "playend", "sourceId" to sourceId, "time" to requireNotNull(p["time"]), "wifi" to 0, "source" to "list"))
    for (entry in listOf(start, play)) {
        val logs = apiJson.encodeToString(JsonArray.serializer(), listOf(entry).toJsonElement() as JsonArray)
        val result = send(Route("/api/feedback/weblog", mapOf("logs" to logs), Encryption.EAPI), os = "osx", domain = CLIENT_LOG_DOMAIN)
        val code = (apiJson.parseToJsonElement(result) as? JsonObject)?.get("code")?.jsonPrimitive?.intOrNull
        if (code != 200) error("Scrobble rejected: $result")
    }
    return "{\"code\":200}"
}

suspend fun requestNetease(path: String, params: Map<String, Any> = emptyMap()): String {
    if (path == "/scrobble/v1") return scrobble(params)
    val selected = route(path, params)
    if (path != "/playlist/subscribe") return send(selected)

    // Some accounts are rejected by the desktop endpoint without a fresh anti-cheat token.
    // The web endpoint remains useful as a fallback for a signed-in browser session.
    val desktop = runCatching { send(selected) }
    val desktopBody = desktop.getOrNull()
    val code = desktopBody?.let { body -> runCatching {
        (apiJson.parseToJsonElement(body) as? JsonObject)?.get("code")?.jsonPrimitive?.intOrNull
    }.getOrNull() }
    if (code == 200) return desktopBody
    return send(Route(selected.uri, selected.data, Encryption.WEAPI))
}

suspend inline fun <reified T> apiGet(path: String, params: Map<String, Any> = emptyMap()): Result<T> =
    runCatching { apiJson.decodeFromString<T>(requestNetease(path, params)) }

suspend inline fun <reified T> apiPost(path: String, body: Map<String, Any> = emptyMap()): Result<T> =
    apiGet(path, body)

@PublishedApi
internal fun HttpResponse.requireSuccess(responseBody: String) {
    if (!status.isSuccess()) throw Exception("HTTP ${status.value} ${status.description}: ${responseBody.take(500)}")
}
