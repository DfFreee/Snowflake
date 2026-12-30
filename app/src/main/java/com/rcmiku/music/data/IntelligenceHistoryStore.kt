package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.intelligenceRecentPlayedIdsKey
import com.rcmiku.music.constants.intelligenceRecentSeedIdsKey
import com.rcmiku.music.playback.IntelligenceQueuePlanner
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * Lightweight DataStore persistence for Heartbeat (Intelligence) mode:
 * - `recentPlayedIds`: FIFO max 150 IDs (recorded ONLY when a track actually starts playing)
 * - `recentSeedIds`: FIFO max 15 IDs (rotated across launches and auto-appends)
 */
object IntelligenceHistoryStore {

    private val jsonParser = Json { ignoreUnknownKeys = true }

    fun decodeIds(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            jsonParser.decodeFromString<List<Long>>(raw).filter { it > 0L }
        }.getOrDefault(emptyList())
    }

    fun encodeIds(ids: List<Long>): String =
        jsonParser.encodeToString(ids.filter { it > 0L })

    suspend fun getRecentPlayedIds(context: Context): List<Long> =
        decodeIds(context.dataStore.data.first()[intelligenceRecentPlayedIdsKey])

    suspend fun recordPlayed(context: Context, songId: Long) {
        if (songId <= 0L) return
        context.dataStore.edit { prefs ->
            val current = decodeIds(prefs[intelligenceRecentPlayedIdsKey])
            val updated = IntelligenceQueuePlanner.appendFifoUnique(
                existing = current,
                newId = songId,
                maxSize = IntelligenceQueuePlanner.MAX_RECENT_PLAYED_IDS
            )
            prefs[intelligenceRecentPlayedIdsKey] = encodeIds(updated)
        }
    }

    suspend fun getRecentSeedIds(context: Context): List<Long> =
        decodeIds(context.dataStore.data.first()[intelligenceRecentSeedIdsKey])

    suspend fun recordSeed(context: Context, seedId: Long, resetFirst: Boolean = false) {
        if (seedId <= 0L) return
        context.dataStore.edit { prefs ->
            val base = if (resetFirst) emptyList() else decodeIds(prefs[intelligenceRecentSeedIdsKey])
            val updated = IntelligenceQueuePlanner.appendFifoUnique(
                existing = base,
                newId = seedId,
                maxSize = IntelligenceQueuePlanner.MAX_RECENT_SEED_IDS
            )
            prefs[intelligenceRecentSeedIdsKey] = encodeIds(updated)
        }
    }
}
