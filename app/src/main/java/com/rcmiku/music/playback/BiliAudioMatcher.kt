package com.rcmiku.music.playback

import kotlinx.serialization.Serializable

@Serializable
data class BiliRawSearchItem(
    val bvid: String,
    val title: String,
    val author: String = "",
    val pic: String = "",
    val duration: String = ""
)

@Serializable
data class BiliCandidate(
    val bvid: String,
    val title: String,
    val author: String,
    val coverUrl: String,
    val durationSec: Int,
    val score: Int
)

@Serializable
data class BiliVideoPage(
    val page: Int,
    val cid: Long,
    val part: String,
    val durationSec: Int
)

/**
 * Pure Kotlin scorer ranking public Bilibili video search results as audio-only fallbacks.
 */
object BiliAudioMatcher {

    private val htmlTagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")
    private val trailingParenRegex = Regex("\\s*[(\uFF08][^()\uFF08\uFF09]{1,48}[)\uFF09]\\s*$")
    private val bvidRegex = Regex("\\b(BV[0-9A-Za-z]{10})\\b", RegexOption.IGNORE_CASE)
    private val noisyKeywords = listOf(
        "翻唱", "伴奏", "dj", "remix", "纯音乐", "钢琴", "吉他", "鼓", "贝斯",
        "教学", "教程", "reaction", "测评", "盘点", "解说", "鬼畜", "变速", "降调", "升调",
        "8d", "环绕", "cover", "instrumental", "karaoke", "ktv"
    )
    private val officialBoostKeywords = listOf(
        "原曲", "官方", "official", "hi-res", "无损", "mv"
    )

    fun stripTrailingAnnotations(rawTitle: String): String {
        val original = rawTitle.trim()
        if (original.isEmpty()) return ""
        var cleaned = original
        repeat(3) {
            val next = cleaned.replace(trailingParenRegex, "").trim()
            if (next == cleaned) return@repeat
            cleaned = next
        }
        return cleaned.ifEmpty { original }
    }

    /**
     * Cleans default search keywords for Bilibili:
     * - Gently strips trailing parenthetical annotations from songTitle (preserving original if empty).
     * - Replaces slash-delimited multi-artist lists with up to 2 primary artists joined by spaces.
     */
    fun buildCleanSearchKeyword(songTitle: String, artistName: String): String {
        val cleanTitle = stripTrailingAnnotations(songTitle)
        val cleanArtists = artistName
            .split("/", "、", ",", "，", "&")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(2)
            .joinToString(" ")
        return listOf(cleanTitle, cleanArtists)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    /**
     * Returns up to 3 deduplicated one-tap quick search chips: (label to keyword).
     */
    fun buildQuickSearchChips(songTitle: String, artistName: String): List<Pair<String, String>> {
        val titleOnly = stripTrailingAnnotations(songTitle)
        if (titleOnly.isEmpty()) return emptyList()
        val withArtist = buildCleanSearchKeyword(songTitle, artistName)
        val candidates = listOf(
            "歌名+歌手" to withArtist,
            "仅歌名" to titleOnly,
            "歌名 原曲" to "$titleOnly 原曲"
        )
        val seen = linkedSetOf<String>()
        return buildList {
            for ((label, kw) in candidates) {
                val normalized = kw.replace(whitespaceRegex, " ").trim()
                if (normalized.isEmpty()) continue
                if (seen.add(normalized.lowercase())) {
                    add(label to normalized)
                }
                if (size >= 3) break
            }
        }
    }

    /**
     * Extracts a normalized BV ID from either a bare BV string or a Bilibili video URL.
     */
    fun extractDirectBvid(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val match = bvidRegex.find(trimmed)?.groupValues?.getOrNull(1) ?: return null
        return "BV" + match.substring(2)
    }

    fun stripHtmlTags(raw: String): String =
        raw.replace(htmlTagRegex, "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(whitespaceRegex, " ")
            .trim()

    fun parseDurationSeconds(durationStr: String): Int {
        val trimmed = durationStr.trim()
        if (trimmed.isEmpty()) return 0
        if (trimmed.all { it.isDigit() }) {
            return trimmed.toIntOrNull()?.coerceAtLeast(0) ?: 0
        }
        val parts = trimmed.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]).coerceAtLeast(0)
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).coerceAtLeast(0)
            else -> 0
        }
    }

    fun normalizeCoverUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            else -> trimmed
        }
    }

    fun rankCandidates(
        songTitle: String,
        artistName: String,
        targetDurationSec: Int,
        rawItems: List<BiliRawSearchItem>,
        maxResults: Int = 5,
        strictDurationFilter: Boolean = true,
        isCustomKeyword: Boolean = false,
        customKeyword: String = ""
    ): List<BiliCandidate> {
        val cleanSong = songTitle.trim().lowercase()
        val cleanArtist = artistName.trim().lowercase()
        val cleanCustom = customKeyword.trim().lowercase()
        val useCustom = isCustomKeyword && cleanCustom.isNotEmpty()
        if ((!useCustom && cleanSong.isEmpty()) || rawItems.isEmpty()) return emptyList()

        val artistTokens = cleanArtist
            .split("/", "、", ",", "，", "&", " ")
            .map { it.trim() }
            .filter { it.length >= 2 }

        return rawItems
            .asSequence()
            .filter { it.bvid.startsWith("BV", ignoreCase = true) }
            .mapNotNull { raw ->
                val cleanTitle = stripHtmlTags(raw.title)
                if (cleanTitle.isEmpty()) return@mapNotNull null
                val durationSec = parseDurationSeconds(raw.duration)
                if (strictDurationFilter) {
                    // Auto-fallback mode keeps strict short/long filtering
                    if (durationSec in 1..29) return@mapNotNull null
                    if (targetDurationSec >= 45 && durationSec > (targetDurationSec * 1.8f).toInt()) {
                        return@mapNotNull null
                    }
                }
                val score = scoreItem(
                    cleanTitle = cleanTitle,
                    author = raw.author,
                    durationSec = durationSec,
                    cleanSong = cleanSong,
                    cleanArtist = cleanArtist,
                    artistTokens = artistTokens,
                    targetDurationSec = targetDurationSec,
                    strictDurationFilter = strictDurationFilter,
                    useCustomKeyword = useCustom,
                    cleanCustomKeyword = cleanCustom
                )
                BiliCandidate(
                    bvid = raw.bvid.trim(),
                    title = cleanTitle,
                    author = stripHtmlTags(raw.author),
                    coverUrl = normalizeCoverUrl(raw.pic),
                    durationSec = durationSec,
                    score = score
                )
            }
            .sortedByDescending { it.score }
            .distinctBy { it.bvid }
            .take(maxResults)
            .toList()
    }

    private fun scoreItem(
        cleanTitle: String,
        author: String,
        durationSec: Int,
        cleanSong: String,
        cleanArtist: String,
        artistTokens: List<String>,
        targetDurationSec: Int,
        strictDurationFilter: Boolean,
        useCustomKeyword: Boolean,
        cleanCustomKeyword: String
    ): Int {
        val titleLower = cleanTitle.lowercase()
        val authorLower = author.lowercase()
        val combinedLower = "$titleLower $authorLower"
        var score = 0

        if (useCustomKeyword) {
            // Custom keyword mode scores strictly on user's query so old metadata never suppresses matches
            when {
                titleLower == cleanCustomKeyword -> score += 85
                titleLower.contains(cleanCustomKeyword) -> score += 68
                combinedLower.contains(cleanCustomKeyword) -> score += 52
                else -> {
                    val tokens = cleanCustomKeyword.split(" ", "/", "-", "_", "·", "、", ",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (tokens.isNotEmpty()) {
                        val hits = tokens.count { combinedLower.contains(it) }
                        score += (hits * 58) / tokens.size
                    }
                }
            }
        } else {
            // Title relevance
            when {
                titleLower == cleanSong -> score += 65
                titleLower.contains(cleanSong) -> score += 50
                else -> {
                    val songTokens = cleanSong.split(" ", "-", "_", "·").filter { it.length >= 2 }
                    val hits = songTokens.count { titleLower.contains(it) }
                    if (songTokens.isNotEmpty()) {
                        score += (hits * 35) / songTokens.size
                    }
                }
            }

            // Artist match
            if (cleanArtist.isNotEmpty()) {
                val exactHit = titleLower.contains(cleanArtist) || authorLower.contains(cleanArtist)
                val tokenHit = artistTokens.any { titleLower.contains(it) || authorLower.contains(it) }
                when {
                    exactHit -> score += 28
                    tokenHit -> score += 18
                }
            }
        }

        // Official / original / lossless audio cues
        val officialBonus = if (strictDurationFilter) 8 else 12
        if (officialBoostKeywords.any { titleLower.contains(it) }) {
            score += officialBonus
        }

        // Duration accuracy weight (strong bonus when diff <= 8s; soft penalty in manual mode)
        if (targetDurationSec > 0 && durationSec > 0) {
            val diff = kotlin.math.abs(durationSec - targetDurationSec)
            score += when {
                diff <= 3 -> 45
                diff <= 8 -> 36
                diff <= 15 -> 22
                diff <= 30 -> 8
                strictDurationFilter && diff > (targetDurationSec * 0.45f) -> -30
                !strictDurationFilter && durationSec in 1..29 -> -35
                !strictDurationFilter && diff > (targetDurationSec * 0.8f) -> -12
                else -> -8
            }
        } else if (!strictDurationFilter && durationSec in 1..29) {
            score -= 35
        }

        // Demote covers, tutorials, commentary, kichiku, speed changes unless explicitly searched
        val protectQuery = if (useCustomKeyword) cleanCustomKeyword else cleanSong
        for (keyword in noisyKeywords) {
            if (titleLower.contains(keyword) && !protectQuery.contains(keyword)) {
                score -= 28
            }
        }

        return score
    }
}
