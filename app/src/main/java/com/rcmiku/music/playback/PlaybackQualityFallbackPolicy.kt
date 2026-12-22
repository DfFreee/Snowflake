package com.rcmiku.music.playback

import com.rcmiku.ncmapi.api.player.SongLevel

/**
 * Pure Kotlin quality-degradation ladder, trial detection, CDN detection, and
 * consecutive-failure circuit breaker rules.
 */
object PlaybackQualityFallbackPolicy {

    const val MAX_CONSECUTIVE_FAILURES = 3

    private val descendingOrder = listOf(
        SongLevel.HIRES,
        SongLevel.LOSSLESS,
        SongLevel.EXHIGH,
        SongLevel.HIGHER,
        SongLevel.STANDARD
    )

    fun qualityLadder(preferred: SongLevel): List<SongLevel> {
        val startIndex = descendingOrder.indexOf(preferred).takeIf { it >= 0 }
            ?: descendingOrder.lastIndex
        return descendingOrder.subList(startIndex, descendingOrder.size)
    }

    fun isTrialOrInvalid(
        url: String?,
        hasFreeTrialInfo: Boolean,
        durationMs: Long
    ): Boolean {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        if (hasFreeTrialInfo) return true
        if (trimmed.contains("musicrep-ts", ignoreCase = true)) return true
        if (durationMs in 1L..60_000L) return true
        return false
    }

    fun shouldTripCircuitBreaker(
        consecutiveFailures: Int,
        maxFailures: Int = MAX_CONSECUTIVE_FAILURES
    ): Boolean = consecutiveFailures >= maxFailures

    fun isBilibiliCdnUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("bilivideo.") ||
            lower.contains("szbdyd.") ||
            lower.contains("hdslb.") ||
            lower.contains("biliapi.") ||
            lower.contains("akamaized.") ||
            lower.contains("bilibili.com")
    }
}
