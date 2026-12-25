package com.rcmiku.music.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.localMusicFilterJsonKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class LocalMusicFilterState(
    val excludedFolders: Set<String> = emptySet(),
    val includedFolders: Set<String> = emptySet(),
    val autoExcludeRecordingFolders: Boolean = true,
    val hiddenTrackKeys: Set<String> = emptySet()
)

/**
 * Pure JVM-testable folder & hidden-track filter policy for local music scanning.
 */
object LocalFolderFilterPolicy {
    private val RECORDING_SEGMENT_NAMES: Set<String> = setOf(
        "recordings",
        "recording",
        "callrecord",
        "callrecordings",
        "call_record",
        "call_recordings",
        "soundrecorder",
        "sound_recorder",
        "voicerecorder",
        "voice_recorder",
        "audiorecorder",
        "audio_recorder",
        "record",
        "voice memos",
        "录音",
        "通话录音"
    )

    fun normalizePath(path: String): String =
        path.replace('\\', '/').trim().trimEnd('/').lowercase()

    fun trackKey(filePath: String, contentUri: String): String =
        filePath.ifBlank { contentUri }

    fun isLikelyRecordingFolder(folderPath: String): Boolean {
        val norm = normalizePath(folderPath)
        if (norm.isEmpty()) return false
        if (norm.contains("miui/sound_recorder") || norm.contains("music/recordings")) {
            return true
        }
        val segments = norm.split('/').filter { it.isNotBlank() }
        return segments.any { it in RECORDING_SEGMENT_NAMES }
    }

    fun shouldIncludeFolder(
        folderPath: String,
        filterState: LocalMusicFilterState
    ): Boolean {
        val norm = normalizePath(folderPath)
        val excludedNorms = filterState.excludedFolders.map(::normalizePath).toSet()
        if (norm in excludedNorms) return false

        val includedNorms = filterState.includedFolders.map(::normalizePath).toSet()
        if (includedNorms.isNotEmpty()) {
            return norm in includedNorms
        }

        if (filterState.autoExcludeRecordingFolders && isLikelyRecordingFolder(folderPath)) {
            return false
        }
        return true
    }

    fun filterTracks(
        tracks: List<LocalAudioTrack>,
        filterState: LocalMusicFilterState
    ): List<LocalAudioTrack> {
        val hiddenSet = filterState.hiddenTrackKeys
        return tracks.filter { track ->
            val key = trackKey(track.filePath, track.contentUri)
            if (key in hiddenSet || track.contentUri in hiddenSet || track.filePath in hiddenSet) {
                return@filter false
            }
            shouldIncludeFolder(track.folderPath, filterState)
        }
    }
}

object LocalMusicFilterStore {
    private val filterJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observe(context: Context): Flow<LocalMusicFilterState> =
        context.dataStore.data.map { prefs ->
            decode(prefs[localMusicFilterJsonKey])
        }

    suspend fun get(context: Context): LocalMusicFilterState =
        decode(context.dataStore.data.first()[localMusicFilterJsonKey])

    suspend fun update(
        context: Context,
        transform: (LocalMusicFilterState) -> LocalMusicFilterState
    ) {
        context.dataStore.edit { prefs ->
            val next = transform(decode(prefs[localMusicFilterJsonKey]))
            prefs[localMusicFilterJsonKey] = filterJson.encodeToString(next)
        }
    }

    suspend fun replaceAll(context: Context, state: LocalMusicFilterState) {
        context.dataStore.edit { prefs ->
            prefs[localMusicFilterJsonKey] = filterJson.encodeToString(state)
        }
    }

    suspend fun hideTracks(context: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        update(context) { it.copy(hiddenTrackKeys = it.hiddenTrackKeys + keys) }
    }

    suspend fun restoreTrack(context: Context, key: String) {
        update(context) { it.copy(hiddenTrackKeys = it.hiddenTrackKeys - key) }
    }

    suspend fun restoreAllHidden(context: Context) {
        update(context) { it.copy(hiddenTrackKeys = emptySet()) }
    }

    suspend fun setAutoExcludeRecording(context: Context, enabled: Boolean) {
        update(context) { it.copy(autoExcludeRecordingFolders = enabled) }
    }

    suspend fun toggleFolderExcluded(context: Context, folderPath: String, excluded: Boolean) {
        val norm = LocalFolderFilterPolicy.normalizePath(folderPath)
        update(context) { state ->
            val cleaned = state.excludedFolders.filterNot {
                LocalFolderFilterPolicy.normalizePath(it) == norm
            }.toSet()
            val next = if (excluded) cleaned + folderPath else cleaned
            state.copy(excludedFolders = next)
        }
    }

    private fun decode(raw: String?): LocalMusicFilterState {
        if (raw.isNullOrBlank()) return LocalMusicFilterState()
        return runCatching {
            filterJson.decodeFromString<LocalMusicFilterState>(raw)
        }.getOrDefault(LocalMusicFilterState())
    }
}
