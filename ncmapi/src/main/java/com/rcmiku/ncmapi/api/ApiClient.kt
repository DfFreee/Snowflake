package com.rcmiku.ncmapi.api

import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.NeteaseClientConfig
import com.rcmiku.ncmapi.utils.json as apiJson
import com.rcmiku.ncmapi.utils.parseSetCookieHeaders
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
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
    val isQrLogin: Boolean = false,
    val domainOverride: String? = null,
    val userAgentOverride: String? = null
)
private typealias Encryption = NeteaseEncryption
private typealias Route = NeteaseRouteSpec
private const val WEB_DOMAIN = "https://music.163.com"
private const val API_DOMAIN = "https://interface.music.163.com"
private const val CLIENT_LOG_DOMAIN = "https://clientlog.music.163.com"
private const val ANONYMOUS_ID_XOR_KEY = "3go8&\$8*3*3h0k(2)2"
private const val MUSIC_A_COOKIE = "MUSIC_A"
private const val NMTID_COOKIE = "NMTID"

private val secureRandom = SecureRandom()
private val pcDeviceIdRegex = Regex("^[0-9A-F]{52}$")

private fun randomHex(byteCount: Int, uppercase: Boolean): String {
    val bytes = ByteArray(byteCount)
    secureRandom.nextBytes(bytes)
    val hexChars = if (uppercase) "0123456789ABCDEF" else "0123456789abcdef"
    val out = CharArray(byteCount * 2)
    for (i in bytes.indices) {
        val v = bytes[i].toInt() and 0xFF
        out[i * 2] = hexChars[v ushr 4]
        out[i * 2 + 1] = hexChars[v and 0x0F]
    }
    return String(out)
}

private fun randomLowerLetters(count: Int): String {
    val out = CharArray(count)
    for (i in 0 until count) {
        out[i] = ('a' + secureRandom.nextInt(26))
    }
    return String(out)
}

/**
 * Generates a standard 52-character uppercase hex PC client deviceId (26 random bytes).
 */
fun generatePcDeviceId(): String = randomHex(byteCount = 26, uppercase = true)

/**
 * Encodes a PC deviceId into the NetEase `/api/register/anonimous` `username` parameter.
 * Matches NeteaseCloudMusicApiEnhanced / SPlayer-Next byte-for-byte.
 */
fun encodeAnonymousUsername(deviceId: String): String {
    val keyBytes = ANONYMOUS_ID_XOR_KEY.toByteArray(Charsets.UTF_8)
    val idBytes = deviceId.toByteArray(Charsets.UTF_8)
    val xored = ByteArray(idBytes.size) { i ->
        (idBytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
    }
    val digest = MessageDigest.getInstance("MD5").digest(xored)
    val encodedHash = Base64.getEncoder().encodeToString(digest)
    val payload = "$deviceId $encodedHash".toByteArray(Charsets.UTF_8)
    return Base64.getEncoder().encodeToString(payload)
}

@Volatile
private var stableDeviceId: String = UUID.randomUUID().toString().replace("-", "")

@Volatile
private var pcDeviceId: String = generatePcDeviceId()

private val sessionInitTs: Long = System.currentTimeMillis()
private val sessionNtesNuid: String = randomHex(byteCount = 16, uppercase = false)
private val sessionWnmcid: String = "${randomLowerLetters(6)}.$sessionInitTs.01.0"

@Volatile
private var cachedServerNmtid: String? = null

@Volatile
private var cachedMusicA: String? = null

@Volatile
private var cachedMusicADeviceId: String? = null

private val anonymousRegisterMutex = Mutex()

/**
 * Injects a persisted device identifier for non-PC endpoints.
 * Note: Android IDs are intentionally NOT mixed into the PC QR login chain.
 */
fun setStableDeviceId(id: String) {
    val normalized = id.trim()
    if (normalized.isNotEmpty()) {
        stableDeviceId = normalized
    }
}

fun getStableDeviceId(): String = stableDeviceId

fun getOrCreatePcDeviceId(): String = pcDeviceId

fun setPcDeviceId(id: String) {
    val normalized = id.trim().uppercase()
    if (pcDeviceIdRegex.matches(normalized)) {
        if (pcDeviceId != normalized) {
            pcDeviceId = normalized
            cachedMusicA = null
            cachedMusicADeviceId = null
        }
    }
}

fun getCachedServerNmtid(): String? = cachedServerNmtid

fun getCachedMusicA(): String? = cachedMusicA

fun cacheServerSessionCookies(setCookieHeaders: List<String>) {
    if (setCookieHeaders.isEmpty()) return
    val parsed = parseSetCookieHeaders(setCookieHeaders)
    parsed[NMTID_COOKIE]?.takeIf { it.isNotBlank() }?.let { cachedServerNmtid = it }
    parsed[MUSIC_A_COOKIE]?.takeIf { it.isNotBlank() }?.let {
        cachedMusicA = it
        cachedMusicADeviceId = pcDeviceId
    }
}

/**
 * Builds the complete PC desktop QR login Cookie map using a single consistent 52-char deviceId.
 * Never fabricates a random UUID `NMTID`: only includes `NMTID` when received from server `Set-Cookie`.
 */
fun buildQrRequestCookieMap(
    baseCookies: Map<String, String> = CookieProvider.getCookieMap(),
    deviceId: String = pcDeviceId,
    serverNmtid: String? = cachedServerNmtid,
    musicA: String? = cachedMusicA,
    ntesNuid: String = sessionNtesNuid,
    initTs: Long = sessionInitTs,
    wnmcid: String = sessionWnmcid
): Map<String, String> = buildMap {
    putAll(NeteaseClientConfig.pcQrCookieOverrides)
    put(CookieKeys.DEVICE_ID, deviceId)
    put("_ntes_nuid", ntesNuid)
    put("_ntes_nnid", "$ntesNuid,$initTs")
    put("WNMCID", wnmcid)
    put("WEVNSM", "1.0.0")
    put("__remember_me", "true")
    baseCookies[CookieKeys.CSRF]?.takeIf { it.isNotBlank() }?.let { put(CookieKeys.CSRF, it) }
    val resolvedNmtid = serverNmtid?.takeIf { it.isNotBlank() }
        ?: baseCookies[NMTID_COOKIE]?.takeIf { it.isNotBlank() }
    if (resolvedNmtid != null) {
        put(NMTID_COOKIE, resolvedNmtid)
    }
    val hasMusicU = !baseCookies[CookieKeys.MUSIC_U].isNullOrBlank()
    val resolvedMusicA = musicA?.takeIf { it.isNotBlank() }
        ?: baseCookies[MUSIC_A_COOKIE]?.takeIf { it.isNotBlank() }
    if (!hasMusicU && resolvedMusicA != null) {
        put(MUSIC_A_COOKIE, resolvedMusicA)
    }
}

/**
 * Registers an anonymous PC device session via `/weapi/register/anonimous` to obtain the
 * official `MUSIC_A` token and server-issued `NMTID`. Cached per `pcDeviceId` to avoid spam.
 */
suspend fun ensurePcAnonymousToken(forceRefresh: Boolean = false): String? =
    anonymousRegisterMutex.withLock {
        val currentId = pcDeviceId
        if (!forceRefresh && cachedMusicA != null && cachedMusicADeviceId == currentId) {
            return@withLock cachedMusicA
        }
        runCatching {
            val username = encodeAnonymousUsername(currentId)
            val raw = sendWithHeaders(route("/register/anonimous", mapOf("username" to username)))
            // Fallback to JSON `token` field if Set-Cookie omitted MUSIC_A
            if (cachedMusicA.isNullOrBlank() || cachedMusicADeviceId != currentId) {
                val jsonToken = runCatching {
                    (apiJson.parseToJsonElement(raw.body) as? JsonObject)
                        ?.get("token")?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                if (!jsonToken.isNullOrBlank()) {
                    cachedMusicA = jsonToken
                    cachedMusicADeviceId = currentId
                }
            }
            cachedMusicA
        }.getOrNull()
    }

fun buildNeteaseRouteSpec(path: String, p: Map<String, Any> = emptyMap()): NeteaseRouteSpec =
    route(path, p)

private fun route(path: String, p: Map<String, Any>): Route {
    fun required(key: String): Any = requireNotNull(p[key]) { "Missing $key for $path" }
    fun weapi(
        uri: String,
        data: Map<String, Any> = emptyMap(),
        isQrLogin: Boolean = false,
        userAgentOverride: String? = null
    ) = Route(
        uri = uri,
        data = data,
        encryption = Encryption.WEAPI,
        isQrLogin = isQrLogin,
        userAgentOverride = userAgentOverride
    )
    fun eapi(
        uri: String,
        data: Map<String, Any> = emptyMap(),
        isQrLogin: Boolean = false,
        domainOverride: String? = null,
        userAgentOverride: String? = null
    ) = Route(
        uri = uri,
        data = data,
        encryption = Encryption.EAPI,
        isQrLogin = isQrLogin,
        domainOverride = domainOverride,
        userAgentOverride = userAgentOverride
    )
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
        "/dj/program" -> weapi(
            "/api/dj/program/byradio",
            mapOf(
                "radioId" to required("rid"),
                "limit" to (p["limit"] ?: 30),
                "offset" to (p["offset"] ?: 0),
                "asc" to (p["asc"]?.toString()?.toBooleanStrictOrNull() ?: false)
            )
        )
        "/dj/sublist" -> weapi(
            "/api/djradio/get/subed",
            mapOf(
                "limit" to (p["limit"] ?: 100),
                "offset" to (p["offset"] ?: 0),
                "total" to true
            )
        )
        "/dj/sub" -> weapi(
            "/api/djradio/${if (p["t"].toString() == "1") "sub" else "unsub"}",
            mapOf("id" to required("rid"))
        )
        "/user/audio" -> weapi(
            "/api/djradio/get/byuser",
            mapOf("userId" to required("uid"))
        )
        "/likelist" -> eapi("/api/song/like/get", p.filterKeys { it == "uid" })
        "/register/anonimous" -> weapi(
            uri = "/api/register/anonimous",
            data = mapOf("username" to required("username")),
            isQrLogin = true,
            userAgentOverride = NeteaseClientConfig.PC_DESKTOP_USER_AGENT
        )
        "/login/qr/key" -> eapi(
            uri = "/api/login/qrcode/unikey",
            data = mapOf(
                "type" to (p["type"] ?: 3),
                "e_r" to false
            ),
            isQrLogin = true,
            domainOverride = NeteaseClientConfig.EAPI_PC_DOMAIN,
            userAgentOverride = NeteaseClientConfig.PC_DESKTOP_USER_AGENT
        )
        "/login/qr/check" -> eapi(
            uri = "/api/login/qrcode/client/login",
            data = mapOf(
                "key" to required("key"),
                "type" to (p["type"] ?: 3),
                "noCheckToken" to true,
                "e_r" to false
            ),
            isQrLogin = true,
            domainOverride = NeteaseClientConfig.EAPI_PC_DOMAIN,
            userAgentOverride = NeteaseClientConfig.PC_DESKTOP_USER_AGENT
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
            val op = if (path.endsWith("add")) "add" else "del"
            val pid = (p["pid"] ?: p["id"] ?: error("Missing playlist ID")).toString()
            val ids = (p["tracks"] ?: p["ids"] ?: "").toString().split(',').map { it.trim() }.filter { it.isNotBlank() }
            weapi(
                "/api/playlist/manipulate/tracks",
                buildPlaylistManipulateParams(op = op, pid = pid, trackIds = ids)
            )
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

fun buildPlaylistManipulateParams(
    op: String,
    pid: String,
    trackIds: List<String>
): Map<String, Any> {
    val cleanIds = trackIds.map { it.trim() }.filter { it.isNotBlank() }
    return mapOf(
        "op" to op,
        "pid" to pid,
        "trackIds" to "[${cleanIds.joinToString(",")}]",
        "imme" to "true"
    )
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
    val headerKeys = listOf("osver", "deviceId", "os", "appver", "versioncode", "mobilename", "resolution", "channel")
    val header = buildMap<String, Any> {
        headerKeys.forEach { key ->
            cookie[key]?.let { put(key, it) }
        }
        put("buildver", (System.currentTimeMillis() / 1000).toString())
        put("requestId", "${System.currentTimeMillis()}_${(0..9999).random()}")
        put("__csrf", csrf)
        if (route.isQrLogin) {
            cookie[MUSIC_A_COOKIE]?.takeIf { it.isNotBlank() }?.let { put(MUSIC_A_COOKIE, it) }
            cookie[NMTID_COOKIE]?.takeIf { it.isNotBlank() }?.let { put(NMTID_COOKIE, it) }
        } else {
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
    val resolvedDomain = domain ?: route.domainOverride
    val url = when (route.encryption) {
        Encryption.WEAPI -> (resolvedDomain ?: WEB_DOMAIN) + "/weapi/" + route.uri.removePrefix("/api/")
        Encryption.EAPI -> (resolvedDomain ?: API_DOMAIN) + "/eapi/" + route.uri.removePrefix("/api/")
    }
    val response = apiClient.request(url) {
        method = HttpMethod.Post
        contentType(ContentType.Application.FormUrlEncoded)
        when {
            route.userAgentOverride != null -> header("User-Agent", route.userAgentOverride)
            os == "osx" -> header(
                "User-Agent",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            )
        }
        header("Cookie", cookie.entries.joinToString("; ") { "${it.key}=${it.value}" })
        if (route.encryption == Encryption.WEAPI) header("Referer", WEB_DOMAIN)
        setBody(fields.entries.joinToString("&") { (key, value) ->
            "${key.encodeURLParameter()}=${value.encodeURLParameter()}"
        })
    }
    val setCookies = response.headers.getAll("Set-Cookie").orEmpty()
    cacheServerSessionCookies(setCookies)
    val body = response.bodyAsText()
    response.requireSuccess(body)
    return NeteaseRawResponse(
        body = body,
        setCookies = setCookies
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
