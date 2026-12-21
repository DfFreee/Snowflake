package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.recognizeHistoryKey
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
data class RecognizeHistoryEntry(
    val song: Song,
    val startTimeMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)

object RecognizeHistoryStore {
    const val MAX_HISTORY_SIZE = 100

    fun addEntry(
        current: List<RecognizeHistoryEntry>,
        entry: RecognizeHistoryEntry
    ): List<RecognizeHistoryEntry> {
        if (entry.song.id <= 0L) return current
        val deduped = current.filterNot { it.song.id == entry.song.id }
        return (listOf(entry) + deduped)
            .sortedByDescending { it.timestamp }
            .take(MAX_HISTORY_SIZE)
    }

    fun removeEntry(
        current: List<RecognizeHistoryEntry>,
        songId: Long
    ): List<RecognizeHistoryEntry> =
        current.filterNot { it.song.id == songId }
}

object RecognizeHistoryRepository {
    fun observe(context: Context): Flow<List<RecognizeHistoryEntry>> =
        context.dataStore.data
            .map { prefs -> decode(prefs[recognizeHistoryKey]) }
            .distinctUntilChanged()

    suspend fun add(context: Context, song: Song, startTimeMs: Long = 0L) {
        if (song.id <= 0L) return
        context.dataStore.edit { prefs ->
            val current = decode(prefs[recognizeHistoryKey])
            val updated = RecognizeHistoryStore.addEntry(
                current,
                RecognizeHistoryEntry(
                    song = song,
                    startTimeMs = startTimeMs,
                    timestamp = System.currentTimeMillis()
                )
            )
            prefs[recognizeHistoryKey] = json.encodeToString(updated)
        }
    }

    suspend fun remove(context: Context, songId: Long) {
        context.dataStore.edit { prefs ->
            val current = decode(prefs[recognizeHistoryKey])
            val updated = RecognizeHistoryStore.removeEntry(current, songId)
            prefs[recognizeHistoryKey] = json.encodeToString(updated)
        }
    }

    suspend fun clear(context: Context) {
        context.dataStore.edit { prefs ->
            prefs[recognizeHistoryKey] = "[]"
        }
    }

    private fun decode(raw: String?): List<RecognizeHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<RecognizeHistoryEntry>>(raw)
        }.getOrDefault(emptyList())
    }
}
