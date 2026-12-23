package com.rcmiku.music.utils

import kotlin.math.abs

data class YrcWord(
    val startMs: Long,
    val durationMs: Long,
    val text: String
)

data class YrcLine(
    val startMs: Long,
    val durationMs: Long,
    val words: List<YrcWord>,
    val translation: String? = null,
    val romaji: String? = null
) {
    val fullText: String = words.joinToString(separator = "") { it.text }
    val endMs: Long get() = startMs + durationMs
}

data class LrcLineEx(
    val time: Long,
    val text: String,
    val translation: String? = null,
    val romaji: String? = null
)

data class ActiveLyricProgress(
    val primaryText: String = "",
    val translation: String? = null,
    val progressFraction: Float = 0f,
    val lineKey: String = ""
)

sealed interface ParsedLyrics {
    data class Karaoke(val lines: List<YrcLine>) : ParsedLyrics {
        val hasTranslation: Boolean = lines.any { !it.translation.isNullOrBlank() }
        val hasRomaji: Boolean = lines.any { !it.romaji.isNullOrBlank() }
    }

    data class PlainLrc(val lines: List<LrcLineEx>) : ParsedLyrics {
        val hasTranslation: Boolean = lines.any { !it.translation.isNullOrBlank() }
        val hasRomaji: Boolean = lines.any { !it.romaji.isNullOrBlank() }
    }

    data object Empty : ParsedLyrics
}

object YrcParser {
    private val lineHeaderRegex = Regex("""^\[(\d+),\s*(\d+)](.*)$""")
    private val wordTokenRegex = Regex("""\((\d+),\s*(\d+),\s*-?\d+\)(.*?)(?=\(\d+,\s*\d+,\s*-?\d+\)|$)""")
    private val lrcTimestampRegex = Regex("""\[(\d+):(\d{1,2})(?:\.(\d{1,3}))?]""")
    private const val ALIGN_TOLERANCE_MS = 500L

    fun parse(
        yrc: String?,
        ytlrc: String? = null,
        yromalrc: String? = null,
        lrc: String? = null,
        tlyric: String? = null,
        romalrc: String? = null
    ): ParsedLyrics {
        val karaokeLines = parseYrc(
            rawYrc = yrc,
            rawYtlrc = ytlrc.takeUnless { it.isNullOrBlank() } ?: tlyric,
            rawYromalrc = yromalrc.takeUnless { it.isNullOrBlank() } ?: romalrc
        )
        if (karaokeLines.isNotEmpty()) {
            return ParsedLyrics.Karaoke(karaokeLines)
        }

        val plainLines = parsePlainLrc(
            rawLrc = lrc,
            rawTlyric = tlyric,
            rawRomalrc = romalrc
        )
        if (plainLines.isNotEmpty()) {
            return ParsedLyrics.PlainLrc(plainLines)
        }
        return ParsedLyrics.Empty
    }

    fun parseYrc(
        rawYrc: String?,
        rawYtlrc: String? = null,
        rawYromalrc: String? = null
    ): List<YrcLine> {
        if (rawYrc.isNullOrBlank()) return emptyList()

        val translationEntries = parseLrcTimestampMap(rawYtlrc)
        val romajiEntries = parseLrcTimestampMap(rawYromalrc)

        val result = mutableListOf<YrcLine>()
        rawYrc.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach
            if (isJsonMetadataLine(trimmed)) return@forEach

            val headerMatch = lineHeaderRegex.matchEntire(trimmed) ?: return@forEach
            val lineStartMs = headerMatch.groupValues[1].toLongOrNull() ?: return@forEach
            val lineDurationMs = headerMatch.groupValues[2].toLongOrNull() ?: 0L
            val content = headerMatch.groupValues[3]

            val words = mutableListOf<YrcWord>()
            wordTokenRegex.findAll(content).forEach { match ->
                val wordStart = match.groupValues[1].toLongOrNull() ?: return@forEach
                val wordDuration = match.groupValues[2].toLongOrNull() ?: 0L
                val wordText = match.groupValues[3]
                if (wordText.isNotEmpty()) {
                    words += YrcWord(
                        startMs = wordStart,
                        durationMs = wordDuration,
                        text = wordText
                    )
                }
            }

            if (words.isEmpty()) return@forEach

            result += YrcLine(
                startMs = lineStartMs,
                durationMs = lineDurationMs.coerceAtLeast(
                    words.last().let { (it.startMs + it.durationMs) - lineStartMs }.coerceAtLeast(0L)
                ),
                words = words,
                translation = matchNearestText(lineStartMs, translationEntries),
                romaji = matchNearestText(lineStartMs, romajiEntries)
            )
        }
        return result.sortedBy { it.startMs }
    }

    fun parsePlainLrc(
        rawLrc: String?,
        rawTlyric: String? = null,
        rawRomalrc: String? = null
    ): List<LrcLineEx> {
        if (rawLrc.isNullOrBlank()) return emptyList()
        val mainEntries = parseLrcTimestampMap(rawLrc)
        if (mainEntries.isEmpty()) return emptyList()

        val translationEntries = parseLrcTimestampMap(rawTlyric)
        val romajiEntries = parseLrcTimestampMap(rawRomalrc)

        return mainEntries
            .sortedBy { it.first }
            .map { (timeMs, text) ->
                LrcLineEx(
                    time = timeMs,
                    text = text,
                    translation = if (text.isNotBlank()) matchNearestText(timeMs, translationEntries) else null,
                    romaji = if (text.isNotBlank()) matchNearestText(timeMs, romajiEntries) else null
                )
            }
    }

    fun wordProgress(word: YrcWord, positionMs: Long): Float {
        if (positionMs <= word.startMs) return 0f
        if (word.durationMs <= 0L) return 1f
        return ((positionMs - word.startMs).toFloat() / word.durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun findActiveKaraokeLineIndex(lines: List<YrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        return lines.indexOfLast { it.startMs <= positionMs }
    }

    fun findActivePlainLineIndex(lines: List<LrcLineEx>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        return lines.indexOfLast { it.time <= positionMs }
    }

    /**
     * Resolves the active lyric line together with a true vocal-synced progress fraction (0f..1f).
     * - For YRC word-by-word lyrics, interpolates exact sung characters over word timestamps.
     * - For plain LRC lyrics, interpolates smoothly across the line's duration (clamped 1.2s..12s).
     */
    fun resolveActiveLyricProgress(
        parsed: ParsedLyrics,
        effectivePositionMs: Long
    ): ActiveLyricProgress = when (parsed) {
        is ParsedLyrics.Karaoke -> {
            val idx = findActiveKaraokeLineIndex(parsed.lines, effectivePositionMs)
            val line = parsed.lines.getOrNull(idx) ?: return ActiveLyricProgress()
            val fullText = line.fullText
            val totalChars = fullText.length
            val progress = if (totalChars <= 0) {
                0f
            } else {
                var sungChars = 0f
                for (word in line.words) {
                    val wp = wordProgress(word, effectivePositionMs)
                    sungChars += wp * word.text.length
                }
                (sungChars / totalChars.toFloat()).coerceIn(0f, 1f)
            }
            ActiveLyricProgress(
                primaryText = fullText,
                translation = line.translation,
                progressFraction = progress,
                lineKey = "yrc_${idx}_${line.startMs}"
            )
        }

        is ParsedLyrics.PlainLrc -> {
            val idx = findActivePlainLineIndex(parsed.lines, effectivePositionMs)
            val line = parsed.lines.getOrNull(idx) ?: return ActiveLyricProgress()
            val nextLine = parsed.lines.getOrNull(idx + 1)
            val lineDurMs = ((nextLine?.time ?: (line.time + 4_500L)) - line.time)
                .coerceIn(1_200L, 12_000L)
            val progress = ((effectivePositionMs - line.time).toFloat() / lineDurMs.toFloat())
                .coerceIn(0f, 1f)
            ActiveLyricProgress(
                primaryText = line.text,
                translation = line.translation,
                progressFraction = progress,
                lineKey = "lrc_${idx}_${line.time}"
            )
        }

        ParsedLyrics.Empty -> ActiveLyricProgress()
    }

    private fun isJsonMetadataLine(line: String): Boolean =
        line.startsWith("{") && line.endsWith("}")

    private fun parseLrcTimestampMap(raw: String?): List<Pair<Long, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        val entries = mutableListOf<Pair<Long, String>>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || isJsonMetadataLine(trimmed)) return@forEach

            val matches = lrcTimestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val lastMatchEnd = matches.last().range.last + 1
            val text = trimmed.substring(lastMatchEnd).trim()
            matches.forEach { match ->
                val min = match.groupValues[1].toLongOrNull() ?: return@forEach
                val sec = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                entries += (min * 60_000L + sec * 1_000L + ms) to text
            }
        }
        return entries
    }

    private fun matchNearestText(
        targetTimeMs: Long,
        candidates: List<Pair<Long, String>>
    ): String? {
        if (candidates.isEmpty()) return null
        var bestText: String? = null
        var bestDiff = Long.MAX_VALUE
        for ((timeMs, text) in candidates) {
            if (text.isBlank()) continue
            val diff = abs(timeMs - targetTimeMs)
            if (diff <= ALIGN_TOLERANCE_MS && diff < bestDiff) {
                bestDiff = diff
                bestText = text
            }
        }
        return bestText
    }
}
