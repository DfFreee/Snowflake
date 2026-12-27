package com.rcmiku.music.playback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
    private const val PROBE_TIMEOUT_MS = 3_500
    private const val MAX_PROBED_URLS = 4
    private val htmlTagRegex = Regex("<[^>]+>")
    private val PREFERRED_AAC_IDS = listOf(30280, 30232, 30216)

    private data class CachedStream(val url: String, val expiresAtMs: Long)
    private data class CachedPages(val pages: List<BiliVideoPage>, val expiresAtMs: Long)

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val cookieMutex = Mutex()
    @Volatile
    private var cachedBiliCookies: String? = null
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val pagelistCache = ConcurrentHashMap<String, CachedPages>()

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

    fun parsePagesFromPagelistJson(body: String): List<BiliVideoPage> = runCatching {
        val root = jsonParser.parseToJsonElement(body).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching emptyList()
        root["data"]?.jsonArray.orEmpty().mapIndexedNotNull { index, el ->
            val obj = el.jsonObject
            val cid = obj["cid"]?.jsonPrimitive?.longOrNull ?: return@mapIndexedNotNull null
            if (cid <= 0L) return@mapIndexedNotNull null
            val pageNum = (obj["page"]?.jsonPrimitive?.intOrNull ?: (index + 1)).coerceAtLeast(1)
            val part = BiliAudioMatcher.stripHtmlTags(
                obj["part"]?.jsonPrimitive?.contentOrNull.orEmpty()
            ).ifBlank { "P$pageNum" }
            val durationSec = (obj["duration"]?.jsonPrimitive?.intOrNull ?: 0).coerceAtLeast(0)
            BiliVideoPage(page = pageNum, cid = cid, part = part, durationSec = durationSec)
        }.sortedBy { it.page }
    }.getOrDefault(emptyList())

    fun parsePagesFromViewJson(body: String): List<BiliVideoPage> = runCatching {
        val root = jsonParser.parseToJsonElement(body).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching emptyList()
        root["data"]?.jsonObject?.get("pages")?.jsonArray.orEmpty().mapIndexedNotNull { index, el ->
            val obj = el.jsonObject
            val cid = obj["cid"]?.jsonPrimitive?.longOrNull ?: return@mapIndexedNotNull null
            if (cid <= 0L) return@mapIndexedNotNull null
            val pageNum = (obj["page"]?.jsonPrimitive?.intOrNull ?: (index + 1)).coerceAtLeast(1)
            val part = BiliAudioMatcher.stripHtmlTags(
                obj["part"]?.jsonPrimitive?.contentOrNull.orEmpty()
            ).ifBlank { "P$pageNum" }
            val durationSec = (obj["duration"]?.jsonPrimitive?.intOrNull ?: 0).coerceAtLeast(0)
            BiliVideoPage(page = pageNum, cid = cid, part = part, durationSec = durationSec)
        }.sortedBy { it.page }
    }.getOrDefault(emptyList())

    fun parseCidFromPagelistJson(body: String): Long? =
        parsePagesFromPagelistJson(body).firstOrNull()?.cid

    fun parseCidFromViewJson(body: String): Long? = runCatching {
        val root = jsonParser.parseToJsonElement(body).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching null
        root["data"]?.jsonObject?.get("cid")?.jsonPrimitive?.longOrNull
            ?: parsePagesFromViewJson(body).firstOrNull()?.cid
    }.getOrNull()

    fun parseDirectViewCandidate(body: String, fallbackBvid: String): BiliCandidate? = runCatching {
        val root = jsonParser.parseToJsonElement(body).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching null
        val data = root["data"]?.jsonObject ?: return@runCatching null
        val bvid = data["bvid"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackBvid
        val title = BiliAudioMatcher.stripHtmlTags(
            data["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
        if (title.isEmpty()) return@runCatching null
        val author = BiliAudioMatcher.stripHtmlTags(
            data["owner"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
        )
        val pic = BiliAudioMatcher.normalizeCoverUrl(
            data["pic"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
        val durationSec = (data["duration"]?.jsonPrimitive?.intOrNull ?: 0).coerceAtLeast(0)
        BiliCandidate(
            bvid = bvid,
            title = title,
            author = author,
            coverUrl = pic,
            durationSec = durationSec,
            score = 999
        )
    }.getOrNull()

    /**
     * Ranks Bilibili DASH audio URLs so Android-friendly AAC tracks (`mp4a` / 30280→30232→30216)
     * precede Dolby/FLAC, and official `upos-*` mirrors precede fragile PCDN nodes (`mcdn`/`szbdyd`).
     */
    fun selectOrderedAudioUrls(playRootJson: String): List<String> = runCatching {
        val root = jsonParser.parseToJsonElement(playRootJson).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching emptyList()
        val dashAudios = root["data"]?.jsonObject
            ?.get("dash")?.jsonObject
            ?.get("audio")?.jsonArray
            .orEmpty()
            .map { it.jsonObject }
        if (dashAudios.isEmpty()) return@runCatching emptyList()

        val isAacTrack: (JsonObject) -> Boolean = { obj ->
            val codecs = obj["codecs"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            val id = obj["id"]?.jsonPrimitive?.intOrNull ?: 0
            codecs.startsWith("mp4a") || id in PREFERRED_AAC_IDS
        }

        val orderedTracks = dashAudios.sortedWith(
            compareBy<JsonObject> { if (isAacTrack(it)) 0 else 1 }
                .thenBy { obj ->
                    val id = obj["id"]?.jsonPrimitive?.intOrNull ?: 0
                    val rank = PREFERRED_AAC_IDS.indexOf(id)
                    if (rank >= 0) rank else PREFERRED_AAC_IDS.size
                }
                .thenByDescending { it["bandwidth"]?.jsonPrimitive?.longOrNull ?: 0L }
        )

        val candidatesWithTier = mutableListOf<Triple<Int, Int, String>>()
        orderedTracks.forEachIndexed { trackIdx, obj ->
            val urls = buildList {
                (obj["baseUrl"]?.jsonPrimitive?.contentOrNull
                    ?: obj["base_url"]?.jsonPrimitive?.contentOrNull)
                    ?.takeIf { it.isNotBlank() }?.let(::add)
                (obj["backupUrl"]?.jsonArray ?: obj["backup_url"]?.jsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf(String::isNotBlank) }
                    ?.let(::addAll)
            }
            urls.forEach { url ->
                val tier = if (isAacTrack(obj)) 0 else 1
                val hostRank = classifyMirrorHostRank(url)
                candidatesWithTier.add(Triple(tier, hostRank * 100 + trackIdx, url))
            }
        }

        candidatesWithTier
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
            .distinct()
    }.getOrDefault(emptyList())

    private fun classifyMirrorHostRank(url: String): Int {
        val lower = url.lowercase()
        return when {
            lower.contains("mcdn.bilivideo.") || lower.contains("szbdyd.com") -> 2
            lower.contains("upos-") -> 0
            lower.contains("bilivideo.com") -> 0
            else -> 1
        }
    }

    fun extractDurlUrls(playRootJson: String): List<String> = runCatching {
        val root = jsonParser.parseToJsonElement(playRootJson).jsonObject
        if ((root["code"]?.jsonPrimitive?.intOrNull ?: -1) != 0) return@runCatching emptyList()
        val durl = root["data"]?.jsonObject?.get("durl")?.jsonArray.orEmpty()
        buildList {
            durl.forEach { el ->
                val obj = el.jsonObject
                obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
                obj["backup_url"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf(String::isNotBlank) }
                    ?.let(::addAll)
            }
        }.distinct()
    }.getOrDefault(emptyList())

    private fun normalizeCoverUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
            else -> trimmed
        }
    }

    private fun cleanSearchTitle(raw: String): String =
        raw.replace(htmlTagRegex, "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()

    private fun parseDurationSeconds(raw: String): Int {
        val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            1 -> parts[0]
            else -> 0
        }
    }

    private suspend fun probeUrlAlive(url: String, cookie: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                instanceFollowRedirects = true
                buildStandardHeaders(cookie).forEach { (k, v) ->
                    setRequestProperty(k, v)
                }
                setRequestProperty("Range", "bytes=0-1023")
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    return@runCatching false
                }
                val buf = ByteArray(16)
                val read = conn.inputStream.use { it.read(buf) }
                read > 0
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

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
        keywordOverride: String? = null,
        page: Int = 1,
        pageSize: Int = 30,
        strictDurationFilter: Boolean = true,
        isCustomKeyword: Boolean = false
    ): Result<List<BiliCandidate>> = runCatching {
        val safePage = page.coerceIn(1, 5)
        val safePageSize = pageSize.coerceIn(10, 50)
        val cookies = ensureBiliCookies()

        val directBvid = if (safePage == 1) {
            keywordOverride?.let { BiliAudioMatcher.extractDirectBvid(it) }
        } else null
        if (directBvid != null) {
            val encodedBvid = withContext(Dispatchers.IO) {
                URLEncoder.encode(directBvid, Charsets.UTF_8.name())
            }
            val viewBody = httpGetText(
                "https://api.bilibili.com/x/web-interface/view?bvid=$encodedBvid",
                cookies
            )
            val directCandidate = parseDirectViewCandidate(viewBody, directBvid)
                ?: error("未找到该 BV 号对应的视频")
            return@runCatching listOf(directCandidate)
        }

        val keyword = keywordOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: BiliAudioMatcher.buildCleanSearchKeyword(songTitle, artistName)
        check(keyword.isNotEmpty()) { "歌曲标题为空" }
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(keyword, Charsets.UTF_8.name())
        }
        val body = httpGetText(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded&page=$safePage&page_size=$safePageSize",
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
            maxResults = maxResults,
            strictDurationFilter = strictDurationFilter,
            isCustomKeyword = isCustomKeyword,
            customKeyword = if (isCustomKeyword) keyword else ""
        )
    }

    suspend fun searchVideos(
        keyword: String,
        limit: Int = 25,
        page: Int = 1
    ): Result<List<BiliCandidate>> = runCatching {
        val cleanKeyword = keyword.trim()
        check(cleanKeyword.isNotEmpty()) { "请输入搜索关键词" }
        val safePage = page.coerceIn(1, 5)
        val cookies = ensureBiliCookies()

        val directBvid = if (safePage == 1) {
            BiliAudioMatcher.extractDirectBvid(cleanKeyword)
        } else null
        if (directBvid != null) {
            val encodedBvid = withContext(Dispatchers.IO) {
                URLEncoder.encode(directBvid, Charsets.UTF_8.name())
            }
            val viewBody = httpGetText(
                "https://api.bilibili.com/x/web-interface/view?bvid=$encodedBvid",
                cookies
            )
            val directCandidate = parseDirectViewCandidate(viewBody, directBvid)
                ?: error("未找到该 BV 号对应的视频")
            return@runCatching listOf(directCandidate)
        }

        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(cleanKeyword, Charsets.UTF_8.name())
        }
        val pageSize = limit.coerceIn(1, 50)
        val body = httpGetText(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded&page=$safePage&page_size=$pageSize",
            cookies
        )
        val root = jsonParser.parseToJsonElement(body).jsonObject
        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        check(code == 0) { "B 站搜索接口返回异常 ($code)" }
        val results = root["data"]?.jsonObject?.get("result")?.jsonArray.orEmpty()
        results.mapNotNull { el ->
            val obj = el.jsonObject
            val bvid = obj["bvid"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (bvid.isBlank()) return@mapNotNull null
            BiliCandidate(
                bvid = bvid,
                title = cleanSearchTitle(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                author = obj["author"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                coverUrl = normalizeCoverUrl(obj["pic"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                durationSec = parseDurationSeconds(obj["duration"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                score = 0
            )
        }.take(limit)
    }

    suspend fun fetchVideoPages(bvid: String): Result<List<BiliVideoPage>> = runCatching {
        val cleanBvid = bvid.trim()
        check(cleanBvid.startsWith("BV", ignoreCase = true)) { "无效的 B站 BV 号" }
        val cacheKey = cleanBvid.lowercase()
        val now = System.currentTimeMillis()
        pagelistCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let {
            return@runCatching it.pages
        }

        val cookies = ensureBiliCookies()
        val encodedBvid = withContext(Dispatchers.IO) {
            URLEncoder.encode(cleanBvid, Charsets.UTF_8.name())
        }
        val pages = runCatching {
            val pagelistBody = httpGetText(
                "https://api.bilibili.com/x/player/pagelist?bvid=$encodedBvid",
                cookies
            )
            parsePagesFromPagelistJson(pagelistBody)
        }.getOrDefault(emptyList()).ifEmpty {
            val viewBody = httpGetText(
                "https://api.bilibili.com/x/web-interface/view?bvid=$encodedBvid",
                cookies
            )
            parsePagesFromViewJson(viewBody)
        }
        if (pages.isNotEmpty()) {
            pagelistCache[cacheKey] = CachedPages(
                pages = pages,
                expiresAtMs = now + STREAM_CACHE_TTL_MS
            )
        }
        pages
    }

    suspend fun resolveAudioUrlByBvid(
        bvid: String,
        preferredCid: Long? = null
    ): Result<String> = runCatching {
        val cleanBvid = bvid.trim()
        check(cleanBvid.startsWith("BV", ignoreCase = true)) { "无效的 B站 BV 号" }
        val explicitCid = preferredCid?.takeIf { it > 0L }
        val cacheKey = if (explicitCid != null) {
            "${cleanBvid.lowercase()}#$explicitCid"
        } else {
            cleanBvid.lowercase()
        }

        val now = System.currentTimeMillis()
        streamCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let {
            return@runCatching it.url
        }

        val cookies = ensureBiliCookies()
        val encodedBvid = withContext(Dispatchers.IO) {
            URLEncoder.encode(cleanBvid, Charsets.UTF_8.name())
        }
        // When a specific part cid is chosen, skip pagelist lookup and query that exact cid.
        val cid = explicitCid ?: runCatching {
            val pagelistBody = httpGetText(
                "https://api.bilibili.com/x/player/pagelist?bvid=$encodedBvid",
                cookies
            )
            val parsedPages = parsePagesFromPagelistJson(pagelistBody)
            if (parsedPages.isNotEmpty()) {
                pagelistCache[cleanBvid.lowercase()] = CachedPages(
                    pages = parsedPages,
                    expiresAtMs = now + STREAM_CACHE_TTL_MS
                )
            }
            parsedPages.firstOrNull()?.cid
        }.getOrNull() ?: run {
            val viewBody = httpGetText(
                "https://api.bilibili.com/x/web-interface/view?bvid=$encodedBvid",
                cookies
            )
            parseCidFromViewJson(viewBody)
        } ?: error("未找到视频 cid")

        val playBody = runCatching {
            httpGetText(
                "https://api.bilibili.com/x/player/playurl?bvid=$encodedBvid&cid=$cid&fnval=16",
                cookies
            )
        }.getOrNull().orEmpty()

        val dashCandidates = selectOrderedAudioUrls(playBody)
        val aliveDashUrl = dashCandidates.take(MAX_PROBED_URLS).firstOrNull { candidate ->
            probeUrlAlive(candidate, cookies)
        }
        if (!aliveDashUrl.isNullOrBlank()) {
            streamCache[cacheKey] = CachedStream(
                url = aliveDashUrl,
                expiresAtMs = now + STREAM_CACHE_TTL_MS
            )
            return@runCatching aliveDashUrl
        }

        // Fallback: standard HTML5 MP4 durl (fnval=1) when DASH audio fails or is blocked by PCDN.
        val durlBody = runCatching {
            httpGetText(
                "https://api.bilibili.com/x/player/playurl?bvid=$encodedBvid&cid=$cid&qn=32&fnval=1&platform=html5",
                cookies
            )
        }.getOrNull().orEmpty()
        val durlCandidates = extractDurlUrls(durlBody)
        val aliveDurl = durlCandidates.take(3).firstOrNull { candidate ->
            probeUrlAlive(candidate, cookies)
        } ?: durlCandidates.firstOrNull()
            ?: dashCandidates.firstOrNull()
            ?: error("该视频不包含可用音频流")

        streamCache[cacheKey] = CachedStream(
            url = aliveDurl,
            expiresAtMs = now + STREAM_CACHE_TTL_MS
        )
        aliveDurl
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
