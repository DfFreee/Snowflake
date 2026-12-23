package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CustomLyricBinding(
    val neteaseSongId: Long? = null,
    val matchedTitle: String = "",
    val matchedArtist: String = "",
    val customLrcText: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Persistent LRU binding mapping any `mediaId` (`bili:<bvid>`, `local:<id>`, or song id)
 * to either a matched Netease song lyric ID or an imported local `.lrc` file (capped at 64 KB).
 */
object CustomLyricBindingStore {

    const val MAX_BINDINGS = 200
    const val MAX_LRC_BYTES = 64 * 1024

    private val bindingsKey = stringPreferencesKey("custom_lyric_bindings_json_v1")
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun sanitizeLrcText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val bytes = raw.toByteArray(Charsets.UTF_8)
        if (bytes.size <= MAX_LRC_BYTES) return raw
        return String(bytes, 0, MAX_LRC_BYTES, Charsets.UTF_8)
            .substringBeforeLast('\n', raw.take(16_000))
    }

    fun trimBindings(map: Map<String, CustomLyricBinding>): Map<String, CustomLyricBinding> {
        if (map.size <= MAX_BINDINGS) return map
        return map.entries
            .sortedByDescending { it.value.updatedAtMs }
            .take(MAX_BINDINGS)
            .associate { it.key to it.value }
    }

    fun decode(raw: String?): Map<String, CustomLyricBinding> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            trimBindings(jsonParser.decodeFromString<Map<String, CustomLyricBinding>>(raw))
        }.getOrDefault(emptyMap())
    }

    fun encode(map: Map<String, CustomLyricBinding>): String =
        jsonParser.encodeToString(trimBindings(map))

    fun observeAll(context: Context): Flow<Map<String, CustomLyricBinding>> =
        context.dataStore.data.map { prefs -> decode(prefs[bindingsKey]) }

    suspend fun getAll(context: Context): Map<String, CustomLyricBinding> =
        observeAll(context).first()

    suspend fun get(context: Context, mediaId: String): CustomLyricBinding? =
        getAll(context)[mediaId]

    suspend fun bindNeteaseSong(
        context: Context,
        mediaId: String,
        songId: Long,
        title: String,
        artist: String
    ) {
        if (mediaId.isBlank() || songId <= 0L) return
        context.dataStore.edit { prefs ->
            val updated = decode(prefs[bindingsKey]).toMutableMap()
            updated[mediaId] = CustomLyricBinding(
                neteaseSongId = songId,
                matchedTitle = title,
                matchedArtist = artist,
                customLrcText = null,
                updatedAtMs = System.currentTimeMillis()
            )
            prefs[bindingsKey] = encode(updated)
        }
    }

    suspend fun bindCustomLrc(
        context: Context,
        mediaId: String,
        lrcText: String
    ) {
        val clean = sanitizeLrcText(lrcText) ?: return
        if (mediaId.isBlank()) return
        context.dataStore.edit { prefs ->
            val updated = decode(prefs[bindingsKey]).toMutableMap()
            updated[mediaId] = CustomLyricBinding(
                neteaseSongId = null,
                customLrcText = clean,
                updatedAtMs = System.currentTimeMillis()
            )
            prefs[bindingsKey] = encode(updated)
        }
    }

    suspend fun clearBinding(context: Context, mediaId: String) {
        if (mediaId.isBlank()) return
        context.dataStore.edit { prefs ->
            val updated = decode(prefs[bindingsKey]).toMutableMap()
            if (updated.remove(mediaId) != null) {
                prefs[bindingsKey] = encode(updated)
            }
        }
    }

    suspend fun replaceAll(context: Context, map: Map<String, CustomLyricBinding>) {
        context.dataStore.edit { prefs ->
            prefs[bindingsKey] = encode(map)
        }
    }
}
