package com.rcmiku.music.island

/**
 * Pure JVM-testable alpha visibility policy for desktop floating lyrics.
 * Keeps lyrics persistently visible while enabled, smoothly dimming on pause
 * or instrumental/empty-lyric states and restoring full clarity while interacting.
 */
object FloatingLyricAlphaPolicy {
    fun isInstrumentalOrEmptyLyric(
        primaryText: String,
        hasParsedLyrics: Boolean
    ): Boolean {
        if (!hasParsedLyrics) return true
        val trimmed = primaryText.trim()
        if (trimmed.isEmpty()) return true
        return trimmed.contains("纯音乐") ||
            trimmed.contains("请欣赏") ||
            trimmed.contains("instrumental", ignoreCase = true)
    }

    fun resolveEffectiveAlpha(
        baseAlpha: Float,
        isPlaying: Boolean,
        isInstrumentalOrNoLyric: Boolean,
        isInteracting: Boolean
    ): Float {
        val clampedBase = baseAlpha.coerceIn(0.4f, 1.0f)
        if (isInteracting) return clampedBase
        if (isPlaying && !isInstrumentalOrNoLyric) return clampedBase
        return (clampedBase * 0.38f).coerceIn(0.24f, 0.50f)
    }
}
