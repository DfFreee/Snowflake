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
    private const val STREAM_CACHE_TTL_MS = 45 * 60 * 1000L
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000

    private data class CachedStream(val url: String, val expiresAtMs: Long)

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val buvidMutex = Mutex()
    @Volatile
    private var cachedBuvid3: String? = null
    private val streamCache = ConcurrentHashMap<String, CachedStream>()

    private suspend fun ensureBuvid3(): String? {
        cachedBuvid3?.let { return it }
        return buvidMutex.withLock {
            cachedBuvid3?.let { return@withLock it }
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL(REFERER).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
                    }
                    try {
                        conn.responseCode
                        val setCookies = conn.headerFields["Set-Cookie"]
                            ?: conn.headerFields["set-cookie"]
                            ?: emptyList()
                        setCookies.firstNotNullOfOrNull { header ->
                            header.split(";").firstOrNull { it.trim().startsWith("buvid3=") }?.trim()
                        }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
            }
            cachedBuvid3 = fetched
            fetched
        }
    }

    private suspend fun httpGetText(url: String, buvid: String?): String = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
            setRequestProperty("Referer", REFERER)
            if (!buvid.isNullOrBlank()) {
                setRequestProperty("Cookie", buvid)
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
        maxResults: Int = 5
    ): Result<List<BiliCandidate>> = runCatching {
        val keyword = listOf(songTitle.trim(), artistName.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        check(keyword.isNotEmpty()) { "歌曲标题为空" }
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(keyword, Charsets.UTF_8.name())
        }
        val buvid = ensureBuvid3()
        val body = httpGetText(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded",
            buvid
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

        val buvid = ensureBuvid3()
        val encodedBvid = withContext(Dispatchers.IO) {
            URLEncoder.encode(cleanBvid, Charsets.UTF_8.name())
        }
        val viewBody = httpGetText(
            "https://api.bilibili.com/x/web-interface/view?bvid=$encodedBvid",
            buvid
        )
        val viewRoot = jsonParser.parseToJsonElement(viewBody).jsonObject
        check((viewRoot["code"]?.jsonPrimitive?.intOrNull ?: -1) == 0) { "获取视频信息失败" }
        val cid = viewRoot["data"]?.jsonObject?.get("cid")?.jsonPrimitive?.longOrNull
            ?: error("未找到视频 cid")

        val playBody = httpGetText(
            "https://api.bilibili.com/x/player/playurl?bvid=$encodedBvid&cid=$cid&fnval=16",
            buvid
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
