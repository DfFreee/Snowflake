package com.rcmiku.music.utils

import com.rcmiku.ncmapi.model.Song
import kotlin.math.abs

/**
 * Pure Kotlin title denoiser & best-song matcher for finding Netease lyrics
 * (YRC / translation / romaji) for native Bilibili (`bili:<bvid>`) or local tracks.
 */
object BiliLyricMatcher {

    private val bracketRegex = Regex("""【[^】]*】|\[[^\]]*]""")
    private val parenNoiseRegex = Regex(
        """[（(][^）)]*(?:官方|MV|mv|4K|8K|1080|60fps|Hi-?Res|无损|高音质|现场|Live|LIVE|纯享|完整版|歌词|字幕|搬运|音质|翻唱|Cover|cover|伴奏|动态|高清|杜比|FLAC|MP3|直拍|打歌|饭拍|双语|中日|中英|中字|特效|4k|hi-res)[^）)]*[）)]"""
    )
    private val bookTitleRegex = Regex("""《([^》]+)》""")
    private val trailingNoiseRegex = Regex(
        """\b(?:Official\s*MV|Official\s*Video|Official\s*Audio|Music\s*Video|MV|4K|8K|Hi-?Res|FLAC|Live|LIVE|Ver\.?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val chineseNoiseRegex = Regex(
        """(?:官方\s*MV|完整版|高音质|纯享版?|无损音质?|动态歌词|歌词版?|带字幕|中文字幕|双语字幕|现场版?|搬运|高清修复?|首发)"""
    )
    private val separatorsRegex = Regex("""[|｜/／_—–·•]+""")
    private val whitespaceRegex = Regex("""\s+""")
    private val punctuationOnlyRegex = Regex("""^[\p{P}\p{S}\s]+$""")
    private val genericUploaderRegex = Regex(
        """(?:音乐|搬运|字幕|歌词|剪辑|混剪|分享|电台|档案馆|频道|Studio|Music|Official|Records)""",
        RegexOption.IGNORE_CASE
    )

    fun cleanTitle(rawTitle: String): String {
        val base = rawTitle.trim()
        if (base.isEmpty()) return ""
        val withoutBrackets = base
            .replace(bracketRegex, " ")
            .replace(parenNoiseRegex, " ")
        val bookMatch = bookTitleRegex.find(withoutBrackets)?.groupValues?.getOrNull(1)?.trim()
        val candidate = if (!bookMatch.isNullOrBlank()) {
            bookMatch
        } else {
            withoutBrackets
                .replace(trailingNoiseRegex, " ")
                .replace(chineseNoiseRegex, " ")
                .replace(separatorsRegex, " ")
        }
        val collapsed = candidate.replace(whitespaceRegex, " ").trim(' ', '-', '—', '_', '~', '·')
        if (collapsed.isEmpty() || punctuationOnlyRegex.matches(collapsed)) return ""
        return collapsed
    }

    fun cleanSearchQuery(rawTitle: String, rawAuthor: String = ""): String {
        val title = cleanTitle(rawTitle)
        if (title.isEmpty()) return ""
        val author = rawAuthor.trim()
            .takeIf { it.isNotEmpty() && !genericUploaderRegex.containsMatchIn(it) && it.length <= 16 }
            .orEmpty()
        return when {
            author.isEmpty() -> title
            title.contains(author, ignoreCase = true) -> title
            title.contains(" - ") -> title.replace(" - ", " ").replace(whitespaceRegex, " ").trim()
            else -> "$title $author"
        }
    }

    fun pickBestSongMatch(
        cleanedTitle: String,
        rawAuthor: String,
        targetDurationSec: Int,
        candidates: List<Song>
    ): Song? {
        if (candidates.isEmpty()) return null
        val normTitle = normalizeForScore(cleanTitle(cleanedTitle).ifEmpty { cleanedTitle })
        if (normTitle.isEmpty()) return null
        val normAuthor = normalizeForScore(rawAuthor)

        var bestSong: Song? = null
        var bestScore = Int.MIN_VALUE

        for (song in candidates) {
            val songTitle = normalizeForScore(song.name)
            if (songTitle.isEmpty()) continue
            val artists = song.ar.joinToString(" ") { normalizeForScore(it.name) }

            var score = 0
            score += when {
                songTitle == normTitle -> 65
                normTitle.contains(songTitle) -> 42
                songTitle.contains(normTitle) -> 36
                else -> -25
            }

            if (normAuthor.isNotEmpty() && artists.isNotEmpty()) {
                when {
                    artists.contains(normAuthor) || normAuthor.contains(artists.substringBefore(" ")) -> score += 28
                    song.ar.any { ar ->
                        val n = normalizeForScore(ar.name)
                        n.length >= 2 && normTitle.contains(n)
                    } -> score += 22
                }
            }

            if (targetDurationSec > 0 && song.dt > 0L) {
                val diffSec = abs((song.dt / 1000L).toInt() - targetDurationSec)
                score += when {
                    diffSec <= 5 -> 30
                    diffSec <= 12 -> 16
                    diffSec <= 25 -> 4
                    diffSec > 90 -> -30
                    else -> -12
                }
            }

            // Slight penalty for karaoke/instrumental versions unless requested
            val rawLower = song.name.lowercase()
            if ((rawLower.contains("伴奏") || rawLower.contains("instrumental")) &&
                !cleanedTitle.lowercase().let { it.contains("伴奏") || it.contains("instrumental") }
            ) {
                score -= 24
            }

            if (score > bestScore) {
                bestScore = score
                bestSong = song
            }
        }

        return if (bestScore >= 15) bestSong else null
    }

    private fun normalizeForScore(input: String): String =
        input.lowercase()
            .replace(Regex("""[\p{P}\p{S}\s]+"""), "")
            .trim()
}
