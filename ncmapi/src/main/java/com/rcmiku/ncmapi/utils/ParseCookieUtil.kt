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
