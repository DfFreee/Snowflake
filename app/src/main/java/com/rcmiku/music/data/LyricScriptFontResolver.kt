package com.rcmiku.music.data

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle

enum class LyricFontSlot(
    val storageKey: String,
    val filePrefix: String,
    val label: String,
    val hint: String
) {
    GENERAL_CJK(
        storageKey = "general",
        filePrefix = "slot_general_",
        label = "中文 / 通用默认",
        hint = "中文歌词/翻译与默认兜底"
    ),
    LATIN_EN(
        storageKey = "latin",
        filePrefix = "slot_latin_",
        label = "英文 / 罗马音",
        hint = "单独美化英文歌词、数字与罗马音"
    ),
    JP_KR(
        storageKey = "jpkr",
        filePrefix = "slot_jpkr_",
        label = "日文 / 韩文",
        hint = "渲染日语假名/日文句与韩文"
    )
}

data class LyricFontSegment(
    val text: String,
    val slot: LyricFontSlot
)

/**
 * Pure Kotlin Unicode script segmenter ensuring cohesive multi-language typography:
 * - If a line contains Japanese Kana or Korean Hangul and [hasJpKrFont] is true,
 *   all Kana/Hangul plus accompanying CJK Hanzi and Japanese punctuation stay unified in [LyricFontSlot.JP_KR].
 * - Pure ASCII/Latin runs route to [LyricFontSlot.LATIN_EN] when [hasLatinFont] is true.
 * - Adjacent segments sharing the same resolved slot are merged cleanly.
 */
object LyricScriptFontResolver {

    fun segmentByScript(
        text: String,
        hasLatinFont: Boolean,
        hasJpKrFont: Boolean,
        preferLatinForLine: Boolean = false
    ): List<LyricFontSegment> {
        if (text.isEmpty()) return emptyList()
        if (!hasLatinFont && !hasJpKrFont) {
            return listOf(LyricFontSegment(text, LyricFontSlot.GENERAL_CJK))
        }

        val lineHasJpOrKr = hasJpKrFont && text.any { isJapaneseKana(it) || isKoreanHangul(it) }
        val result = ArrayList<LyricFontSegment>(4)
        val buffer = StringBuilder()
        var currentSlot: LyricFontSlot? = null

        fun flush() {
            val slot = currentSlot
            if (slot != null && buffer.isNotEmpty()) {
                result += LyricFontSegment(buffer.toString(), slot)
                buffer.clear()
            }
        }

        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val slot = when {
                hasJpKrFont && (isJapaneseKana(ch) || isKoreanHangul(ch)) -> LyricFontSlot.JP_KR
                hasLatinFont && isLatinOrDigit(ch) -> LyricFontSlot.LATIN_EN
                hasLatinFont && preferLatinForLine && isCommonLatinPunctuationOrSpace(ch) -> LyricFontSlot.LATIN_EN
                hasLatinFont && currentSlot == LyricFontSlot.LATIN_EN && isCommonLatinPunctuationOrSpace(ch) -> {
                    // Look past contiguous spaces/Latin punctuation:
                    // - If followed by another Latin char OR end-of-token (e.g. "FEEL ", "don't, "),
                    //   keep it in LATIN_EN so trailing spaces never fall back to a taller CJK font.
                    // - If followed by CJK/JP/KR script (e.g. "My Song 这一首"), yield the separator.
                    var look = i + 1
                    while (look < text.length && isCommonLatinPunctuationOrSpace(text[look])) {
                        look++
                    }
                    val nextScriptChar = text.getOrNull(look)
                    if (nextScriptChar == null || isLatinOrDigit(nextScriptChar)) {
                        LyricFontSlot.LATIN_EN
                    } else if (lineHasJpOrKr) {
                        LyricFontSlot.JP_KR
                    } else {
                        LyricFontSlot.GENERAL_CJK
                    }
                }
                lineHasJpOrKr -> LyricFontSlot.JP_KR
                else -> LyricFontSlot.GENERAL_CJK
            }
            if (currentSlot != null && currentSlot != slot) {
                flush()
            }
            currentSlot = slot
            buffer.append(ch)
            i++
        }
        flush()
        return result
    }

    fun isJapaneseKana(ch: Char): Boolean =
        ch in '\u3040'..'\u309F' || // Hiragana
            ch in '\u30A0'..'\u30FF' || // Katakana
            ch in '\uFF65'..'\uFF9F' || // Halfwidth Katakana
            ch == '\u30FC'              // Prolonged sound mark

    fun isKoreanHangul(ch: Char): Boolean =
        ch in '\uAC00'..'\uD7AF' || // Hangul Syllables
            ch in '\u1100'..'\u11FF' || // Hangul Jamo
            ch in '\u3130'..'\u318F'    // Hangul Compatibility Jamo

    private fun isLatinOrDigit(ch: Char): Boolean =
        ch in 'A'..'Z' ||
            ch in 'a'..'z' ||
            ch in '0'..'9' ||
            ch in '\u00C0'..'\u024F' // Latin-1 Supplement & Extended-A/B (covers macrons in romaji!)

    private fun isCommonLatinPunctuationOrSpace(ch: Char): Boolean =
        ch == ' ' || ch == '\'' || ch == '’' || ch == '-' || ch == ',' ||
            ch == '.' || ch == '!' || ch == '?' || ch == ':' || ch == ';' ||
            ch == '(' || ch == ')' || ch == '&' || ch == '/'
}

fun buildMultiFontAnnotatedString(
    text: String,
    generalFont: FontFamily?,
    latinFont: FontFamily?,
    jpKrFont: FontFamily?,
    preferLatinForLine: Boolean = false
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    if (generalFont == null && latinFont == null && jpKrFont == null) {
        return AnnotatedString(text)
    }
    val segments = LyricScriptFontResolver.segmentByScript(
        text = text,
        hasLatinFont = latinFont != null,
        hasJpKrFont = jpKrFont != null,
        preferLatinForLine = preferLatinForLine
    )
    return buildAnnotatedString {
        for (seg in segments) {
            val resolved = when (seg.slot) {
                LyricFontSlot.LATIN_EN -> latinFont ?: generalFont
                LyricFontSlot.JP_KR -> jpKrFont ?: generalFont
                LyricFontSlot.GENERAL_CJK -> generalFont
            }
            if (resolved != null) {
                withStyle(SpanStyle(fontFamily = resolved)) {
                    append(seg.text)
                }
            } else {
                append(seg.text)
            }
        }
    }
}
