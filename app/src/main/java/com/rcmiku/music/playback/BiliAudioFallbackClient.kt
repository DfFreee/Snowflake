package com.rcmiku.music.playback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Kotlin public Bilibili DASH audio-only resolver (zero backend, zero login,
 * zero extra HTTP dependency — uses JDK HttpURLConnection directly).
 */
object BiliAudioFallbackClient {

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val REFERER = "https://www.bilibili.com/"
    const val ORIGIN = "https://www.bilibili.com"
    const val ACCEPT_HEADER = "application/json, text/plain, */*"
    const val ACCEPT_LANGUAGE_HEADER = "zh-CN,zh;q=0.9,en;q=0.8"
    private const val STREAM_CACHE_TTL_MS = 45 * 60 * 1000L
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000

    private data class CachedStream(val url: String, val expiresAtMs: Long)

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val cookieMutex = Mutex()
    @Volatile
    private var cachedBiliCookies: String? = null
    private val streamCache = ConcurrentHashMap<String, CachedStream>()

    fun buildStandardHeaders(cookie: String? = null): Map<String, String> = buildMap {
        put("User-Agent", DESKTOP_USER_AGENT)
        put("Referer", REFERER)
        put("Origin", ORIGIN)
        put("Accept", ACCEPT_HEADER)
        put("Accept-Language", ACCEPT_LANGUAGE_HEADER)
        if (!cookie.isNullOrBlank()) {
            put("Cookie", cookie)
        }
    }

    fun extractSessionCookies(setCookieHeaders: List<String>): String? {
        val parts = linkedMapOf<String, String>()
        setCookieHeaders.forEach { header ->
            val firstSegment = header.substringBefore(";").trim()
            val eqIdx = firstSegment.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val name = firstSegment.substring(0, eqIdx).trim()
            if (name == "buvid3" || name == "b_nut") {
                parts[name] = firstSegment
            }
        }
        return parts.values.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    fun parseCidFromPagelistJson(body: String): Long? = runCatching {
        val root = jsonParser.parseToJsonElement(body).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching null
        root["data"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("cid")?.jsonPrimitive?.longOrNull
    }.getOrNull()

    fun parseCidFromViewJson(body: String): Long? = runCatching {
        val root = jsonParser.parseToJsonElement(body).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching null
        root["data"]?.jsonObject?.get("cid")?.jsonPrimitive?.longOrNull
    }.getOrNull()

    private suspend fun ensureBiliCookies(): String? {
        cachedBiliCookies?.let { return it }
        return cookieMutex.withLock {
            cachedBiliCookies?.let { return@withLock it }
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL(REFERER).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
                        setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        setRequestProperty("Accept-Language", ACCEPT_LANGUAGE_HEADER)
                    }
                    try {
                        conn.responseCode
                        val setCookies = buildList {
                            conn.headerFields["Set-Cookie"]?.let(::addAll)
                            conn.headerFields["set-cookie"]?.let(::addAll)
                        }
                        extractSessionCookies(setCookies)
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
            }
            cachedBiliCookies = fetched
            fetched
        }
    }

    private suspend fun httpGetText(url: String, cookie: String?): String = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            buildStandardHeaders(cookie).forEach { (k, v) ->
                setRequestProperty(k, v)
            }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(code in 200..299) { "HTTP $code" }
            body
        } finally {
            conn.disconnect()
        }
    }

    suspend fun searchCandidates(
        songTitle: String,
        artistName: String,
        targetDurationSec: Int,
        maxResults: Int = 5,
        keywordOverride: String? = null
    ): Result<List<BiliCandidate>> = runCatching {
        val keyword = keywordOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOf(songTitle.trim(), artistName.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        check(keyword.isNotEmpty()) { "歌曲标题为空" }
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(keyword, Charsets.UTF_8.name())
        }
        val cookies = ensureBiliCookies()
        val body = httpGetText(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded",
            cookies
        )

        val root = jsonParser.parseToJsonElement(body).jsonObject
        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        check(code == 0) { "B 站搜索接口返回异常 ($code)" }
        val results = root["data"]?.jsonObject?.get("result")?.jsonArray.orEmpty()
        val rawItems = results.mapNotNull { el ->
            val obj = el.jsonObject
            val bvid = obj["bvid"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (bvid.isBlank()) return@mapNotNull null
            BiliRawSearchItem(
                bvid = bvid,
                title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                author = obj["author"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                pic = obj["pic"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                duration = obj["duration"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
        BiliAudioMatcher.rankCandidates(
            songTitle = songTitle,
            artistName = artistName,
            targetDurationSec = targetDurationSec,
            rawItems = rawItems,
            maxResults = maxResults
        )
    }

    suspend fun resolveAudioUrlByBvid(bvid: String): Result<String> = runCatching {
        val cleanBvid = bvid.trim()
        check(cleanBvid.startsWith("BV", ignoreCase = true)) { "无效的 B站 BV 号" }

        val now = System.currentTimeMillis()
        streamCache[cleanBvid]?.takeIf { it.expiresAtMs > now }?.let {
            return@runCatching it.url
        }

        val cookies = ensureBiliCookies()
        val encodedBvid = withContext(Dispatchers.IO) {
            URLEncoder.encode(cleanBvid, Charsets.UTF_8.name())
        }
        // Prefer lightweight pagelist endpoint (less prone to HTTP 412 risk control) and
        // fall back to /x/web-interface/view if pagelist fails.
        val cid = runCatching {
            val pagelistBody = httpGetText(
                "https://api.bilibili.com/x/player/pagelist?bvid=$encodedBvid",
                cookies
            )
            parseCidFromPagelistJson(pagelistBody)
        }.getOrNull() ?: run {
            val viewBody = httpGetText(
                "https://api.bilibili.com/x/web-interface/view?bvid=$encodedBvid",
                cookies
            )
            parseCidFromViewJson(viewBody)
        } ?: error("未找到视频 cid")

        val playBody = httpGetText(
            "https://api.bilibili.com/x/player/playurl?bvid=$encodedBvid&cid=$cid&fnval=16",
            cookies
        )
        val playRoot = jsonParser.parseToJsonElement(playBody).jsonObject
        check((playRoot["code"]?.jsonPrimitive?.intOrNull ?: -1) == 0) { "获取音频流失败" }
        val dashAudios = playRoot["data"]?.jsonObject
            ?.get("dash")?.jsonObject
            ?.get("audio")?.jsonArray
            .orEmpty()

        val bestAudio = dashAudios
            .map { it.jsonObject }
            .sortedByDescending { it["bandwidth"]?.jsonPrimitive?.longOrNull ?: 0L }
            .firstNotNullOfOrNull { obj ->
                val base = obj["baseUrl"]?.jsonPrimitive?.contentOrNull
                    ?: obj["base_url"]?.jsonPrimitive?.contentOrNull
                val backup = obj["backupUrl"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
                    ?: obj["backup_url"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
                base?.takeIf { it.isNotBlank() } ?: backup?.takeIf { it.isNotBlank() }
            } ?: error("该视频不包含可用 DASH 音频流")

        streamCache[cleanBvid] = CachedStream(
            url = bestAudio,
            expiresAtMs = now + STREAM_CACHE_TTL_MS
        )
        bestAudio
    }

    suspend fun resolveBestAudio(
        songTitle: String,
        artistName: String,
        targetDurationSec: Int
    ): Result<Pair<BiliCandidate, String>> = runCatching {
        val candidates = searchCandidates(songTitle, artistName, targetDurationSec, maxResults = 5)
            .getOrThrow()
        for (candidate in candidates) {
            if (candidate.score < 20) continue
            val url = resolveAudioUrlByBvid(candidate.bvid).getOrNull()
            if (!url.isNullOrBlank()) {
                return@runCatching candidate to url
            }
        }
        error("未找到匹配的 B 站公开音频流")
    }
}
