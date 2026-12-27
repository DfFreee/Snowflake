package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.customAudioSourcesJsonKey
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
data class BiliSourceOverride(
    val bvid: String,
    val title: String,
    val author: String = "",
    val durationSec: Int = 0,
    val cid: Long? = null,
    val pageIndex: Int = 0,
    val partTitle: String = "",
    val totalPages: Int = 0
)

/**
 * Lightweight DataStore/JSON persistence mapping online songId -> manual Bilibili audio source.
 */
object CustomAudioSourceStore {

    fun parseMap(raw: String?): Map<Long, BiliSourceOverride> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<Long, BiliSourceOverride>>(raw)
        }.getOrDefault(emptyMap())
    }

    fun encodeMap(map: Map<Long, BiliSourceOverride>): String =
        json.encodeToString(map)

    fun observeAll(context: Context): Flow<Map<Long, BiliSourceOverride>> =
        context.dataStore.data
            .map { parseMap(it[customAudioSourcesJsonKey]) }
            .distinctUntilChanged()

    suspend fun getOverride(context: Context, songId: Long): BiliSourceOverride? =
        observeAll(context).first()[songId]

    suspend fun setOverride(context: Context, songId: Long, override: BiliSourceOverride) {
        context.dataStore.edit { prefs ->
            val next = parseMap(prefs[customAudioSourcesJsonKey]).toMutableMap()
            next[songId] = override
            prefs[customAudioSourcesJsonKey] = encodeMap(next)
        }
    }

    suspend fun clearOverride(context: Context, songId: Long) {
        context.dataStore.edit { prefs ->
            val next = parseMap(prefs[customAudioSourcesJsonKey]).toMutableMap()
            if (next.remove(songId) != null) {
                prefs[customAudioSourcesJsonKey] = encodeMap(next)
            }
        }
    }

    suspend fun replaceAll(context: Context, map: Map<Long, BiliSourceOverride>) {
        context.dataStore.edit { prefs ->
            prefs[customAudioSourcesJsonKey] = encodeMap(map)
        }
    }
}
