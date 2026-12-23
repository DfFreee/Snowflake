package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.lyricOffsetsJsonKey
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Pure Kotlin LRU-bounded per-track lyric time offset store (max 500 entries, ±60s range).
 */
object LyricOffsetStore {

    const val MAX_ENTRIES = 500
    const val STEP_MS = 500L
    const val MIN_OFFSET_MS = -60_000L
    const val MAX_OFFSET_MS = 60_000L

    /**
     * Pure inverse helper for "long-press lyric line to align it to current playback time":
     * `effectivePos = playbackPositionMs + offsetMs == lineTimeMs` (clamped within ±[maxAbsOffsetMs]).
     */
    fun computeAlignLineOffsetMs(
        lineTimeMs: Long,
        playbackPositionMs: Long,
        maxAbsOffsetMs: Long = MAX_OFFSET_MS
    ): Long {
        val raw = lineTimeMs - playbackPositionMs
        val cap = maxAbsOffsetMs.coerceAtLeast(0L)
        return raw.coerceIn(-cap, cap)
    }

    fun putWithLruLimit(
        current: Map<String, Long>,
        mediaId: String,
        offsetMs: Long,
        maxEntries: Int = MAX_ENTRIES
    ): Map<String, Long> {
        if (mediaId.isBlank()) return current
        val next = LinkedHashMap<String, Long>(current.size + 1)
        current.forEach { (k, v) ->
            if (k != mediaId) next[k] = v
        }
        val clamped = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
        if (clamped != 0L) {
            next[mediaId] = clamped
        }
        while (next.size > maxEntries) {
            val oldestKey = next.keys.firstOrNull() ?: break
            next.remove(oldestKey)
        }
        return next
    }

    fun applyDelta(
        current: Map<String, Long>,
        mediaId: String,
        deltaMs: Long,
        maxEntries: Int = MAX_ENTRIES
    ): Map<String, Long> {
        val base = current[mediaId] ?: 0L
        return putWithLruLimit(current, mediaId, base + deltaMs, maxEntries)
    }

    fun resetOffset(current: Map<String, Long>, mediaId: String): Map<String, Long> =
        putWithLruLimit(current, mediaId, 0L)

    fun parseMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, Long>>(raw)
        }.getOrDefault(emptyMap())
    }

    fun encodeMap(map: Map<String, Long>): String =
        json.encodeToString(map)

    fun observeAll(context: Context): Flow<Map<String, Long>> =
        context.dataStore.data
            .map { parseMap(it[lyricOffsetsJsonKey]) }
            .distinctUntilChanged()

    suspend fun setOffset(context: Context, mediaId: String, offsetMs: Long) {
        context.dataStore.edit { prefs ->
            val next = putWithLruLimit(parseMap(prefs[lyricOffsetsJsonKey]), mediaId, offsetMs)
            prefs[lyricOffsetsJsonKey] = encodeMap(next)
        }
    }

    /**
     * Atomically applies [deltaMs] inside the DataStore transaction so rapid taps on
     * `-0.5s` / `+0.5s` never lose updates due to stale Compose state.
     */
    suspend fun adjustOffset(context: Context, mediaId: String, deltaMs: Long): Long {
        if (mediaId.isBlank()) return 0L
        var updated = 0L
        context.dataStore.edit { prefs ->
            val next = applyDelta(parseMap(prefs[lyricOffsetsJsonKey]), mediaId, deltaMs)
            updated = next[mediaId] ?: 0L
            prefs[lyricOffsetsJsonKey] = encodeMap(next)
        }
        return updated
    }

    suspend fun replaceAll(context: Context, map: Map<String, Long>) {
        context.dataStore.edit { prefs ->
            val bounded = LinkedHashMap<String, Long>()
            map.entries.toList().takeLast(MAX_ENTRIES).forEach { (k, v) ->
                if (k.isNotBlank() && v != 0L) {
                    bounded[k] = v.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
                }
            }
            prefs[lyricOffsetsJsonKey] = encodeMap(bounded)
        }
    }
}
