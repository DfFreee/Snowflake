package com.rcmiku.music.utils

/**
 * Pure Kotlin Unicode CodePoint sanitizer for remote titles and descriptions
 * (playlists, albums, artists, podcasts) to strip tofu placeholder glyphs (e.g. U+FFFC, PUA icons,
 * stray control characters, BOM) without harming CJK, Latin, Cyrillic, newlines, or ZWJ Emoji.
 */
object DisplayTextSanitizer {

    private const val OBJECT_REPLACEMENT_CHAR = 0xFFFC
    private const val BOM_CHAR = 0xFEFF

    fun sanitize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (!shouldStripCodePoint(cp)) {
                sb.appendCodePoint(cp)
            }
            i += charCount
        }
        return sb.toString().trim()
    }

    fun shouldStripCodePoint(codePoint: Int): Boolean {
        return when {
            codePoint == OBJECT_REPLACEMENT_CHAR -> true
            codePoint == BOM_CHAR -> true
            // BMP & supplementary Private Use Areas
            codePoint in 0xE000..0xF8FF -> true
            codePoint in 0xF0000..0xFFFFD -> true
            codePoint in 0x100000..0x10FFFD -> true
            // Invisible ASCII/C1 control characters except \t (0x09), \n (0x0A), \r (0x0D)
            codePoint in 0x00..0x08 -> true
            codePoint in 0x0B..0x0C -> true
            codePoint in 0x0E..0x1F -> true
            codePoint in 0x7F..0x9F -> true
            else -> false
        }
    }
}
