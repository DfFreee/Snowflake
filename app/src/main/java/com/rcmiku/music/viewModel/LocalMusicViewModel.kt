package com.rcmiku.music.viewModel

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.constants.localMinDurationMsKey
import com.rcmiku.music.data.LocalCoverState
import com.rcmiku.music.data.LocalTrackCoverMath
import com.rcmiku.music.data.LocalTrackCoverStore
import com.rcmiku.music.local.DEFAULT_LOCAL_MIN_DURATION_MS
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.local.LocalFolderFilterPolicy
import com.rcmiku.music.local.LocalMusicFilterState
import com.rcmiku.music.local.LocalMusicFilterStore
import com.rcmiku.music.local.VideoAudioExtractManager
import com.rcmiku.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LocalFolderSummary(
    val folderName: String,
    val folderPath: String,
    val trackCount: Int,
    val isRecordingFolder: Boolean,
    val isExcluded: Boolean
)

@HiltViewModel
class LocalMusicViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _rawTracks = MutableStateFlow<List<LocalAudioTrack>>(emptyList())

    val filterState: StateFlow<LocalMusicFilterState> =
        LocalMusicFilterStore.observe(context)
            .stateIn(viewModelScope, SharingStarted.Eagerly, LocalMusicFilterState())

    val coverState: StateFlow<LocalCoverState> =
        LocalTrackCoverStore.observeCovers(context)
            .stateIn(viewModelScope, SharingStarted.Eagerly, LocalCoverState())

    val tracks: StateFlow<List<LocalAudioTrack>> =
        combine(_rawTracks, filterState, coverState) { raw, filter, _ ->
            LocalFolderFilterPolicy.filterTracks(raw, filter).map { track ->
                val customUri = LocalTrackCoverStore.resolveCoverUriString(
                    context = context,
                    filePath = track.filePath,
                    contentUri = track.contentUri
                )
                if (customUri != null) track.copy(albumArtUri = customUri) else track
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allFolders: StateFlow<List<LocalFolderSummary>> =
        combine(_rawTracks, filterState) { raw, filter ->
            val excludedNorms = filter.excludedFolders.map(LocalFolderFilterPolicy::normalizePath).toSet()
            raw.groupBy { it.folderPath.ifBlank { it.folderName } }
                .entries
                .map { (pathKey, list) ->
                    val norm = LocalFolderFilterPolicy.normalizePath(pathKey)
                    val isRec = LocalFolderFilterPolicy.isLikelyRecordingFolder(pathKey)
                    val isManuallyExcluded = norm in excludedNorms
                    LocalFolderSummary(
                        folderName = list.firstOrNull()?.folderName.orEmpty().ifBlank { "未知文件夹" },
                        folderPath = pathKey,
                        trackCount = list.size,
                        isRecordingFolder = isRec,
                        isExcluded = isManuallyExcluded || (filter.autoExcludeRecordingFolders && isRec)
                    )
                }
                .sortedWith(compareBy<LocalFolderSummary> { it.isExcluded }.thenBy { it.folderName.lowercase() })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasCompletedInitialScan = MutableStateFlow(false)
    val hasCompletedInitialScan: StateFlow<Boolean> = _hasCompletedInitialScan.asStateFlow()

    private val _minDurationMs = MutableStateFlow(DEFAULT_LOCAL_MIN_DURATION_MS)
    val minDurationMs: StateFlow<Long> = _minDurationMs.asStateFlow()

    private var hasLoadedPref = false
    private var lastObservedExtractRevision = VideoAudioExtractManager.state.value.completedRevision

    init {
        viewModelScope.launch {
            VideoAudioExtractManager.state
                .map { it.completedRevision }
                .distinctUntilChanged()
                .collect { rev ->
                    if (rev != lastObservedExtractRevision) {
                        lastObservedExtractRevision = rev
                        scan()
                    }
                }
        }
    }

    fun scan(overrideMinDurationMs: Long? = null) {
        viewModelScope.launch {
            LocalTrackCoverStore.ensureLoaded(context)
            if (!hasLoadedPref) {
                hasLoadedPref = true
                val stored = context.dataStore.data.first()[localMinDurationMsKey]
                if (stored != null) {
                    _minDurationMs.value = stored
                }
            }
            val threshold = overrideMinDurationMs ?: _minDurationMs.value
            if (overrideMinDurationMs != null && overrideMinDurationMs != _minDurationMs.value) {
                _minDurationMs.value = overrideMinDurationMs
                context.dataStore.edit { it[localMinDurationMsKey] = overrideMinDurationMs }
            }

            _isScanning.value = true
            try {
                _rawTracks.value = runCatching {
                    LocalAudioScanner.scan(context, minDurationMs = threshold)
                }.getOrDefault(emptyList())
            } finally {
                _isScanning.value = false
                _hasCompletedInitialScan.value = true
            }
        }
    }

    fun setAutoExcludeRecording(enabled: Boolean) {
        viewModelScope.launch {
            LocalMusicFilterStore.setAutoExcludeRecording(context, enabled)
        }
    }

    fun toggleFolderExcluded(folderPath: String, excluded: Boolean) {
        viewModelScope.launch {
            LocalMusicFilterStore.toggleFolderExcluded(context, folderPath, excluded)
        }
    }

    fun hideTracks(targets: Collection<LocalAudioTrack>) {
        if (targets.isEmpty()) return
        val keys = targets.map { LocalFolderFilterPolicy.trackKey(it.filePath, it.contentUri) }
        viewModelScope.launch {
            LocalMusicFilterStore.hideTracks(context, keys)
        }
    }

    fun restoreHiddenTrack(key: String) {
        viewModelScope.launch {
            LocalMusicFilterStore.restoreTrack(context, key)
        }
    }

    fun restoreAllHiddenTracks() {
        viewModelScope.launch {
            LocalMusicFilterStore.restoreAllHidden(context)
        }
    }

    fun removeDeletedByUris(deletedUris: Set<String>) {
        if (deletedUris.isEmpty()) return
        _rawTracks.value = _rawTracks.value.filterNot { it.contentUri in deletedUris }
    }

    fun hasCustomCover(track: LocalAudioTrack): Boolean =
        LocalTrackCoverStore.hasCustomCover(track.filePath, track.contentUri)

    fun setCustomCover(
        track: LocalAudioTrack,
        sourceImageUri: Uri,
        onComplete: (Result<Uri>) -> Unit
    ) {
        viewModelScope.launch {
            val key = LocalTrackCoverMath.normalizeCoverKey(track.filePath, track.contentUri)
            val result = LocalTrackCoverStore.setCustomCover(context, key, sourceImageUri)
            onComplete(result)
        }
    }

    fun clearCustomCover(
        track: LocalAudioTrack,
        onComplete: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val key = LocalTrackCoverMath.normalizeCoverKey(track.filePath, track.contentUri)
            LocalTrackCoverStore.clearCustomCover(context, key)
            if (track.contentUri.isNotBlank() && track.contentUri != key) {
                LocalTrackCoverStore.clearCustomCover(context, track.contentUri)
            }
            val fallbackArt = if (track.albumId > 0) {
                "content://media/external/audio/albumart/${track.albumId}"
            } else {
                null
            }
            onComplete(fallbackArt)
        }
    }
}
