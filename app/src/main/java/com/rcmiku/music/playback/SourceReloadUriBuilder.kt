package com.rcmiku.music.playback

/**
 * Pure Kotlin URI helper that guarantees ExoPlayer `replaceMediaItem` produces a
 * strictly distinct URI whenever audio source overrides change, while keeping
 * Netease API query parameters clean of internal reload markers.
 */
object SourceReloadUriBuilder {
    const val PARAM_SRC_BILI = "src_bili"
    const val PARAM_SRC_REV = "src_rev"

    fun stripSourceReloadParams(query: String?): String? {
        if (query.isNullOrBlank()) return null
        val kept = query.split("&")
            .map { it.trim() }
            .filter { part ->
                part.isNotEmpty() &&
                    !part.startsWith("$PARAM_SRC_BILI=") &&
                    !part.startsWith("$PARAM_SRC_REV=")
            }
        return kept.takeIf { it.isNotEmpty() }?.joinToString("&")
    }

    fun buildReloadedSourceUriString(
        rawUri: String,
        overrideBvid: String?,
        rev: Long
    ): String {
        val base = rawUri.substringBefore("?")
        val existingQuery = if (rawUri.contains("?")) rawUri.substringAfter("?") else null
        val cleaned = stripSourceReloadParams(existingQuery)
        val tag = overrideBvid?.trim()?.takeIf { it.isNotEmpty() } ?: "ncm"
        val newParams = "$PARAM_SRC_BILI=$tag&$PARAM_SRC_REV=$rev"
        return if (cleaned.isNullOrBlank()) "$base?$newParams" else "$base?$cleaned&$newParams"
    }
}
