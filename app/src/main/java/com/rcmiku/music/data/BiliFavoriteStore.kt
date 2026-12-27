package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rcmiku.music.playback.BiliMediaId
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
    val addedAtMs: Long = System.currentTimeMillis(),
    val cid: Long? = null,
    val pageIndex: Int = 0,
    val partTitle: String = "",
    val totalPages: Int = 0
) {
    val favoriteKey: String get() = BiliMediaId.favoriteKey(bvid, cid)
    val mediaId: String get() = BiliMediaId.fromBvidAndCid(bvid, cid)
}

/**
 * Local DataStore JSON persistence for favorited Bilibili tracks blended into
 * "我喜欢的音乐" with a `B站源` badge. Supports both legacy `bili:<bvid>` and
 * per-part `bili:<bvid>:<cid>` favorites independently without breaking old records.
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
            val normalizedCid = item.cid?.takeIf { it > 0L }
            val normalizedItem = item.copy(bvid = cleanBvid, cid = normalizedCid)
            val normalizedKey = normalizedItem.favoriteKey
            if (normalizedKey !in seen) {
                seen[normalizedKey] = normalizedItem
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
        val normalizedTrack = track.copy(
            bvid = cleanBvid,
            cid = track.cid?.takeIf { it > 0L }
        )
        val targetKey = normalizedTrack.favoriteKey
        val exists = current.any { it.favoriteKey == targetKey }
        return if (exists) {
            current.filterNot { it.favoriteKey == targetKey } to false
        } else {
            val added = normalizedTrack.copy(
                addedAtMs = if (normalizedTrack.addedAtMs > 0L) normalizedTrack.addedAtMs else System.currentTimeMillis()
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

    /**
     * Emits normalized favorite keys (`bvid` lowercase for legacy/single-part,
     * `bvid:cid` lowercase for per-part favorites).
     */
    fun observeBvids(context: Context): Flow<Set<String>> =
        observeAll(context).map { list -> list.mapTo(HashSet()) { it.favoriteKey } }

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

    suspend fun removeBvids(context: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val targets = keys.map { it.trim().lowercase() }.toSet()
        context.dataStore.edit { prefs ->
            val updated = decode(prefs[favoritesKey])
                .filterNot { it.favoriteKey in targets || it.bvid.lowercase() in targets }
            prefs[favoritesKey] = encode(updated)
        }
    }

    suspend fun replaceAll(context: Context, list: List<BiliFavoriteTrack>) {
        context.dataStore.edit { prefs ->
            prefs[favoritesKey] = encode(list)
        }
    }
}
