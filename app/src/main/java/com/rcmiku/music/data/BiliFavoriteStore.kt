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
data class BiliFavoriteTrack(
    val bvid: String,
    val title: String,
    val author: String,
    val coverUrl: String = "",
    val durationSec: Int = 0,
    val addedAtMs: Long = System.currentTimeMillis()
)

/**
 * Local DataStore JSON persistence for favorited Bilibili tracks blended into
 * "我喜欢的音乐" with a `B站源` badge. Zero sensitive credentials stored.
 */
object BiliFavoriteStore {

    private val favoritesKey = stringPreferencesKey("bili_favorite_tracks_json_v1")
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun dedupeFavorites(list: List<BiliFavoriteTrack>): List<BiliFavoriteTrack> {
        val seen = linkedMapOf<String, BiliFavoriteTrack>()
        for (item in list) {
            val cleanBvid = item.bvid.trim()
            if (cleanBvid.isBlank()) continue
            val normalizedKey = cleanBvid.lowercase()
            if (normalizedKey !in seen) {
                seen[normalizedKey] = item.copy(bvid = cleanBvid)
            }
        }
        return seen.values.sortedByDescending { it.addedAtMs }
    }

    fun toggleInList(
        current: List<BiliFavoriteTrack>,
        track: BiliFavoriteTrack
    ): Pair<List<BiliFavoriteTrack>, Boolean> {
        val cleanBvid = track.bvid.trim()
        if (cleanBvid.isBlank()) return current to false
        val exists = current.any { it.bvid.equals(cleanBvid, ignoreCase = true) }
        return if (exists) {
            current.filterNot { it.bvid.equals(cleanBvid, ignoreCase = true) } to false
        } else {
            val added = track.copy(
                bvid = cleanBvid,
                addedAtMs = if (track.addedAtMs > 0L) track.addedAtMs else System.currentTimeMillis()
            )
            dedupeFavorites(listOf(added) + current) to true
        }
    }

    fun decode(raw: String?): List<BiliFavoriteTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            dedupeFavorites(jsonParser.decodeFromString<List<BiliFavoriteTrack>>(raw))
        }.getOrDefault(emptyList())
    }

    fun encode(list: List<BiliFavoriteTrack>): String =
        jsonParser.encodeToString(dedupeFavorites(list))

    fun observeAll(context: Context): Flow<List<BiliFavoriteTrack>> =
        context.dataStore.data.map { prefs -> decode(prefs[favoritesKey]) }

    fun observeBvids(context: Context): Flow<Set<String>> =
        observeAll(context).map { list -> list.mapTo(HashSet()) { it.bvid.lowercase() } }

    suspend fun getAll(context: Context): List<BiliFavoriteTrack> =
        observeAll(context).first()

    suspend fun toggle(context: Context, track: BiliFavoriteTrack): Boolean {
        var added = false
        context.dataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val (updated, nowLiked) = toggleInList(current, track)
            added = nowLiked
            prefs[favoritesKey] = encode(updated)
        }
        return added
    }

    suspend fun removeBvids(context: Context, bvids: Collection<String>) {
        if (bvids.isEmpty()) return
        val targets = bvids.map { it.trim().lowercase() }.toSet()
        context.dataStore.edit { prefs ->
            val updated = decode(prefs[favoritesKey])
                .filterNot { it.bvid.lowercase() in targets }
            prefs[favoritesKey] = encode(updated)
        }
    }

    suspend fun replaceAll(context: Context, list: List<BiliFavoriteTrack>) {
        context.dataStore.edit { prefs ->
            prefs[favoritesKey] = encode(list)
        }
    }
}
