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

/**
 * Pure Kotlin scorer ranking public Bilibili video search results as audio-only fallbacks.
 */
object BiliAudioMatcher {

    private val htmlTagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")
    private val noisyKeywords = listOf(
        "翻唱", "伴奏", "dj", "remix", "纯音乐", "钢琴", "吉他", "鼓", "贝斯",
        "教学", "教程", "reaction", "测评", "盘点", "解说", "鬼畜", "变速", "降调", "升调",
        "8d", "环绕", "cover", "instrumental", "karaoke", "ktv"
    )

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
        maxResults: Int = 5
    ): List<BiliCandidate> {
        val cleanSong = songTitle.trim().lowercase()
        val cleanArtist = artistName.trim().lowercase()
        if (cleanSong.isEmpty() || rawItems.isEmpty()) return emptyList()

        val artistTokens = cleanArtist
            .split("/", "、", ",", "&", " ")
            .map { it.trim() }
            .filter { it.length >= 2 }

        return rawItems
            .asSequence()
            .filter { it.bvid.startsWith("BV", ignoreCase = true) }
            .mapNotNull { raw ->
                val cleanTitle = stripHtmlTags(raw.title)
                if (cleanTitle.isEmpty()) return@mapNotNull null
                val durationSec = parseDurationSeconds(raw.duration)
                // Strictly filter ultra-short clips (< 30s) and long commentary videos (> 1.8x original)
                if (durationSec in 1..29) return@mapNotNull null
                if (targetDurationSec >= 45 && durationSec > (targetDurationSec * 1.8f).toInt()) {
                    return@mapNotNull null
                }
                val score = scoreItem(
                    cleanTitle = cleanTitle,
                    author = raw.author,
                    durationSec = durationSec,
                    cleanSong = cleanSong,
                    cleanArtist = cleanArtist,
                    artistTokens = artistTokens,
                    targetDurationSec = targetDurationSec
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
        targetDurationSec: Int
    ): Int {
        val titleLower = cleanTitle.lowercase()
        val authorLower = author.lowercase()
        var score = 0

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

        // Official / lossless audio cues
        if (titleLower.contains("官方") || titleLower.contains("official") || titleLower.contains("hi-res") ||
            titleLower.contains("无损") || titleLower.contains("mv")
        ) {
            score += 8
        }

        // Duration accuracy weight (strong bonus when diff <= 8s)
        if (targetDurationSec > 0 && durationSec > 0) {
            val diff = kotlin.math.abs(durationSec - targetDurationSec)
            score += when {
                diff <= 3 -> 45
                diff <= 8 -> 36
                diff <= 15 -> 22
                diff <= 30 -> 8
                diff > (targetDurationSec * 0.45f) -> -30
                else -> -8
            }
        }

        // Filter/penalize unrelated covers, instrumentals, DJ mixes unless original title includes them
        for (keyword in noisyKeywords) {
            if (titleLower.contains(keyword) && !cleanSong.contains(keyword)) {
                score -= 28
            }
        }

        return score
    }
}
