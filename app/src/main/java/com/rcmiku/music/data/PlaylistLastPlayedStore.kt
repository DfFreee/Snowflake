package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.playlistLastPlayedJsonKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class LastPlayedTrackRecord(
    val sourceKey: String,
    val mediaId: String,
    val title: String,
    val artist: String,
    val updatedAtMs: Long
)

/**
 * Pure JVM-testable rules for "Continue playing last track" banners inside
 * playlists and the local music library.
 */
object PlaylistLastPlayedPolicy {
    const val MAX_RECORDS = 60
    const val LOCAL_SOURCE_KEY = "local:all"

    fun playlistSourceKey(playlistId: Long): String = "playlist:$playlistId"

    fun shouldShowResumeBanner(
        record: LastPlayedTrackRecord?,
        currentPlayingRawMediaId: String?,
        trackExistsInList: Boolean
    ): Boolean {
        if (record == null || !trackExistsInList) return false
        if (record.mediaId.isBlank() || record.title.isBlank()) return false
        return record.mediaId != currentPlayingRawMediaId
    }

    fun upsertWithLru(
        existing: Map<String, LastPlayedTrackRecord>,
        record: LastPlayedTrackRecord,
        maxSize: Int = MAX_RECORDS
    ): Map<String, LastPlayedTrackRecord> {
        val updated = existing.toMutableMap()
        updated[record.sourceKey] = record
        if (updated.size <= maxSize) return updated
        val keep = updated.entries
            .sortedByDescending { it.value.updatedAtMs }
            .take(maxSize)
        return LinkedHashMap<String, LastPlayedTrackRecord>(keep.size).apply {
            keep.forEach { put(it.key, it.value) }
        }
    }
}

object PlaylistLastPlayedStore {
    private val storeJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeRecord(context: Context, sourceKey: String): Flow<LastPlayedTrackRecord?> =
        context.dataStore.data.map { prefs ->
            decode(prefs[playlistLastPlayedJsonKey])[sourceKey]
        }

    suspend fun getAll(context: Context): Map<String, LastPlayedTrackRecord> =
        decode(context.dataStore.data.first()[playlistLastPlayedJsonKey])

    suspend fun saveRecord(context: Context, record: LastPlayedTrackRecord) {
        if (record.sourceKey.isBlank() || record.mediaId.isBlank() || record.title.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = decode(prefs[playlistLastPlayedJsonKey])
            val next = PlaylistLastPlayedPolicy.upsertWithLru(current, record)
            prefs[playlistLastPlayedJsonKey] = storeJson.encodeToString(next)
        }
    }

    suspend fun clearRecord(context: Context, sourceKey: String) {
        context.dataStore.edit { prefs ->
            val current = decode(prefs[playlistLastPlayedJsonKey])
            if (sourceKey !in current) return@edit
            val next = current.toMutableMap().apply { remove(sourceKey) }
            prefs[playlistLastPlayedJsonKey] = storeJson.encodeToString(next)
        }
    }

    suspend fun replaceAll(context: Context, records: Map<String, LastPlayedTrackRecord>) {
        context.dataStore.edit { prefs ->
            val trimmed = records.entries
                .sortedByDescending { it.value.updatedAtMs }
                .take(PlaylistLastPlayedPolicy.MAX_RECORDS)
                .associate { it.key to it.value }
            prefs[playlistLastPlayedJsonKey] = storeJson.encodeToString(trimmed)
        }
    }

    private fun decode(raw: String?): Map<String, LastPlayedTrackRecord> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            storeJson.decodeFromString<Map<String, LastPlayedTrackRecord>>(raw)
        }.getOrDefault(emptyMap())
    }
}
