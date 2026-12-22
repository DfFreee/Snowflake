package com.rcmiku.ncmapi.utils

private val cookieAttributes = setOf(
    "path",
    "domain",
    "expires",
    "max-age",
    "httponly",
    "secure",
    "samesite",
    "priority",
    "partitioned",
    "version",
    "comment"
)

fun parseCookieString(cookie: String): Map<String, String> {
    val result = linkedMapOf<String, String>()
    cookie.split(";").forEach { part ->
        val trimmed = part.trim()
        val eqIndex = trimmed.indexOf('=')
        if (eqIndex > 0) {
            val key = trimmed.substring(0, eqIndex).trim()
            val value = trimmed.substring(eqIndex + 1).trim()
            if (key.isNotEmpty() && key.lowercase() !in cookieAttributes && value.isNotEmpty()) {
                result[key] = value
            }
        }
    }
    return result
}

fun parseSetCookieHeaders(headers: List<String>): Map<String, String> {
    val result = linkedMapOf<String, String>()
    headers.forEach { rawHeader ->
        val firstSegment = rawHeader.substringBefore(';').trim()
        val eqIndex = firstSegment.indexOf('=')
        if (eqIndex > 0) {
            val key = firstSegment.substring(0, eqIndex).trim()
            val value = firstSegment.substring(eqIndex + 1).trim()
            if (key.isNotEmpty() && key.lowercase() !in cookieAttributes && value.isNotEmpty()) {
                result[key] = value
            }
        }
    }
    return result
}

fun formatCookieHeader(cookieMap: Map<String, String>): String =
    cookieMap.entries.joinToString("; ") { (k, v) -> "$k=$v" }

/**
 * Parses a user-pasted NetEase Cloud Music cookie input into a normalized cookie map.
 * Supports:
 * 1) Full browser header: `Cookie: MUSIC_U=...; __csrf=...;`
 * 2) Fragment: `MUSIC_U=...` (with optional quotes/newlines/whitespace)
 * 3) Raw `MUSIC_U` token value only (auto-wrapped as `MUSIC_U=<value>`)
 *
 * Returns an empty map if no valid `MUSIC_U` value can be extracted.
 */
fun parseUserCookieInput(rawInput: String): Map<String, String> {
    val cleaned = rawInput
        .replace("\r", " ")
        .replace("\n", " ")
        .trim()
        .removePrefix("Cookie:")
        .removePrefix("cookie:")
        .trim()
        .trim('"', '\'')
        .trim()
    if (cleaned.isEmpty()) return emptyMap()

    val parsed = if ('=' in cleaned) {
        val rawMap = parseCookieString(cleaned)
        buildMap {
            rawMap.forEach { (k, v) ->
                val cleanVal = v.trim().trim('"', '\'').trim()
                if (k.isNotEmpty() && cleanVal.isNotEmpty()) {
                    put(k, cleanVal)
                }
            }
        }
    } else {
        // Pure MUSIC_U token must not contain whitespace or semicolons
        if (cleaned.any { it.isWhitespace() || it == ';' } || cleaned.length < 16) {
            return emptyMap()
        }
        mapOf(CookieKeys.MUSIC_U to cleaned)
    }

    val musicU = parsed[CookieKeys.MUSIC_U]?.trim().orEmpty()
    if (musicU.length < 16 || musicU.any { it.isWhitespace() }) {
        return emptyMap()
    }
    return parsed
}
