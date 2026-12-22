package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.dislikedArtistsKey
import com.rcmiku.music.constants.dislikedTracksKey
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.recommend.RecommendApi
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.DebugLog
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class DislikedTrack(
    val songId: Long,
    val title: String,
    val artist: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class DislikedArtist(
    val artistId: Long,
    val artistName: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class DislikedTrackSortOrder(val label: String) {
    RECENT("最近屏蔽"),
    TITLE("名称 A-Z")
}

object DislikedTrackFilter {
    fun filterSongs(
        songs: List<Song>,
        dislikedIds: Set<Long>,
        dislikedArtistIds: Set<Long> = emptySet()
    ): List<Song> {
        if (dislikedIds.isEmpty() && dislikedArtistIds.isEmpty()) return songs
        return songs.filterNot { song ->
            song.id in dislikedIds ||
                (dislikedArtistIds.isNotEmpty() && song.ar.any { it.id > 0L && it.id in dislikedArtistIds })
        }
    }

    fun addArtist(current: List<DislikedArtist>, artist: DislikedArtist): List<DislikedArtist> {
        if (artist.artistId <= 0L) return current
        val filtered = current.filterNot { it.artistId == artist.artistId }
        return listOf(artist) + filtered
    }

    fun removeArtist(current: List<DislikedArtist>, artistId: Long): List<DislikedArtist> =
        current.filterNot { it.artistId == artistId }

    fun removeArtists(current: List<DislikedArtist>, artistIds: Set<Long>): List<DislikedArtist> {
        if (artistIds.isEmpty()) return current
        return current.filterNot { it.artistId in artistIds }
    }

    fun filterAndSortArtists(
        artists: List<DislikedArtist>,
        query: String,
        sortOrder: DislikedTrackSortOrder
    ): List<DislikedArtist> {
        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) {
            artists
        } else {
            artists.filter { it.artistName.lowercase().contains(trimmed) }
        }
        return when (sortOrder) {
            DislikedTrackSortOrder.RECENT -> filtered.sortedByDescending { it.timestamp }
            DislikedTrackSortOrder.TITLE -> filtered.sortedWith(
                compareBy<DislikedArtist> { it.artistName.lowercase() }.thenByDescending { it.timestamp }
            )
        }
    }

    fun addTrack(current: List<DislikedTrack>, track: DislikedTrack): List<DislikedTrack> {
        if (track.songId <= 0L) return current
        val filtered = current.filterNot { it.songId == track.songId }
        return listOf(track) + filtered
    }

    fun removeTrack(current: List<DislikedTrack>, songId: Long): List<DislikedTrack> =
        current.filterNot { it.songId == songId }

    fun removeTracks(current: List<DislikedTrack>, songIds: Set<Long>): List<DislikedTrack> {
        if (songIds.isEmpty()) return current
        return current.filterNot { it.songId in songIds }
    }

    fun filterAndSort(
        tracks: List<DislikedTrack>,
        query: String,
        sortOrder: DislikedTrackSortOrder
    ): List<DislikedTrack> {
        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) {
            tracks
        } else {
            tracks.filter {
                it.title.lowercase().contains(trimmed) ||
                    it.artist.lowercase().contains(trimmed)
            }
        }
        return when (sortOrder) {
            DislikedTrackSortOrder.RECENT -> filtered.sortedByDescending { it.timestamp }
            DislikedTrackSortOrder.TITLE -> filtered.sortedWith(
                compareBy<DislikedTrack> { it.title.lowercase() }.thenByDescending { it.timestamp }
            )
        }
    }
}

data class DislikeUndoEvent(
    val songId: Long,
    val title: String
)

data class AppSnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

object DislikeFeedbackBus {
    private val _events = MutableSharedFlow<DislikeUndoEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DislikeUndoEvent> = _events.asSharedFlow()

    private val _snackbarEvents = MutableSharedFlow<AppSnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<AppSnackbarEvent> = _snackbarEvents.asSharedFlow()

    fun emitDisliked(songId: Long, title: String) {
        _events.tryEmit(DislikeUndoEvent(songId = songId, title = title))
    }

    fun showMessage(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _snackbarEvents.tryEmit(
            AppSnackbarEvent(
                message = message,
                actionLabel = actionLabel,
                onAction = onAction
            )
        )
    }
}

object DislikedTrackRepository {
    private val reportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeTracks(context: Context): Flow<List<DislikedTrack>> =
        context.dataStore.data
            .map { prefs -> decodeTracks(prefs[dislikedTracksKey]) }
            .distinctUntilChanged()

    fun observeIds(context: Context): Flow<Set<Long>> =
        observeTracks(context)
            .map { list -> list.mapTo(LinkedHashSet()) { it.songId } }
            .distinctUntilChanged()

    suspend fun add(context: Context, track: DislikedTrack) {
        context.dataStore.edit { prefs ->
            val current = decodeTracks(prefs[dislikedTracksKey])
            val updated = DislikedTrackFilter.addTrack(current, track)
            prefs[dislikedTracksKey] = json.encodeToString(updated)
        }
    }

    suspend fun remove(context: Context, songId: Long) {
        context.dataStore.edit { prefs ->
            val current = decodeTracks(prefs[dislikedTracksKey])
            val updated = DislikedTrackFilter.removeTrack(current, songId)
            prefs[dislikedTracksKey] = json.encodeToString(updated)
        }
    }

    suspend fun removeBatch(context: Context, songIds: Set<Long>) {
        if (songIds.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeTracks(prefs[dislikedTracksKey])
            val updated = DislikedTrackFilter.removeTracks(current, songIds)
            prefs[dislikedTracksKey] = json.encodeToString(updated)
        }
    }

    suspend fun clear(context: Context) {
        context.dataStore.edit { prefs ->
            prefs[dislikedTracksKey] = "[]"
        }
    }

    suspend fun replaceTracks(context: Context, tracks: List<DislikedTrack>) {
        context.dataStore.edit { prefs ->
            prefs[dislikedTracksKey] = json.encodeToString(tracks.distinctBy { it.songId })
        }
    }

    suspend fun dislikeSong(
        context: Context,
        song: Song,
        isIntelligenceOrFm: Boolean
    ) {
        if (song.id <= 0L) return
        val artistText = song.ar.joinToString("/") { it.name }.ifBlank { "未知歌手" }
        add(
            context,
            DislikedTrack(
                songId = song.id,
                title = song.name.ifBlank { "未知歌曲" },
                artist = artistText,
                timestamp = System.currentTimeMillis()
            )
        )
        DislikeFeedbackBus.emitDisliked(song.id, song.name)

        if (CookieProvider.isLoggedIn()) {
            reportScope.launch {
                runCatching {
                    RecommendApi.recommendDislike(song.id)
                    if (isIntelligenceOrFm) {
                        RecommendApi.fmTrash(song.id)
                    }
                }.onFailure { err ->
                    DebugLog.append("dislike report failed song=${song.id}: ${err.message}")
                }
            }
        }
    }

    private fun decodeTracks(raw: String?): List<DislikedTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DislikedTrack>>(raw)
        }.getOrDefault(emptyList())
    }

    fun observeArtists(context: Context): Flow<List<DislikedArtist>> =
        context.dataStore.data
            .map { prefs -> decodeArtists(prefs[dislikedArtistsKey]) }
            .distinctUntilChanged()

    fun observeArtistIds(context: Context): Flow<Set<Long>> =
        observeArtists(context)
            .map { list -> list.mapTo(LinkedHashSet()) { it.artistId } }
            .distinctUntilChanged()

    suspend fun addArtist(context: Context, artist: DislikedArtist) {
        context.dataStore.edit { prefs ->
            val current = decodeArtists(prefs[dislikedArtistsKey])
            val updated = DislikedTrackFilter.addArtist(current, artist)
            prefs[dislikedArtistsKey] = json.encodeToString(updated)
        }
    }

    suspend fun removeArtist(context: Context, artistId: Long) {
        context.dataStore.edit { prefs ->
            val current = decodeArtists(prefs[dislikedArtistsKey])
            val updated = DislikedTrackFilter.removeArtist(current, artistId)
            prefs[dislikedArtistsKey] = json.encodeToString(updated)
        }
    }

    suspend fun removeArtistsBatch(context: Context, artistIds: Set<Long>) {
        if (artistIds.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeArtists(prefs[dislikedArtistsKey])
            val updated = DislikedTrackFilter.removeArtists(current, artistIds)
            prefs[dislikedArtistsKey] = json.encodeToString(updated)
        }
    }

    suspend fun clearArtists(context: Context) {
        context.dataStore.edit { prefs ->
            prefs[dislikedArtistsKey] = "[]"
        }
    }

    suspend fun replaceArtists(context: Context, artists: List<DislikedArtist>) {
        context.dataStore.edit { prefs ->
            prefs[dislikedArtistsKey] = json.encodeToString(artists.distinctBy { it.artistId })
        }
    }

    suspend fun dislikeArtist(context: Context, artistId: Long, artistName: String) {
        if (artistId <= 0L) return
        val cleanName = artistName.ifBlank { "未知歌手" }
        addArtist(
            context = context,
            artist = DislikedArtist(
                artistId = artistId,
                artistName = cleanName,
                timestamp = System.currentTimeMillis()
            )
        )
        DislikeFeedbackBus.showMessage("已屏蔽歌手「$cleanName」")
    }

    private fun decodeArtists(raw: String?): List<DislikedArtist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DislikedArtist>>(raw)
        }.getOrDefault(emptyList())
    }
}
