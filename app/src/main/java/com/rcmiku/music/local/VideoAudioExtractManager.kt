package com.rcmiku.music.local

import android.content.Context
import android.net.Uri
import com.rcmiku.music.data.LocalTrackCoverStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VideoExtractPhase {
    IDLE,
    PROBING,
    READY,
    EXTRACTING,
    SUCCESS,
    CANCELLED,
    ERROR
}

data class VideoExtractManagerState(
    val phase: VideoExtractPhase = VideoExtractPhase.IDLE,
    val videoUri: Uri? = null,
    val probe: VideoAudioProbe? = null,
    val selectedTrackIndex: Int = -1,
    val outputTitle: String = "",
    val customCoverUri: Uri? = null,
    val boundCoverUris: Map<String, Uri> = emptyMap(),
    val segments: List<VideoExtractSegment> = emptyList(),
    val exportMode: MultiSegmentExportMode = MultiSegmentExportMode.MERGE_SINGLE,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val outputPathDisplay: String = "",
    val results: List<ExtractedAudioResult> = emptyList(),
    val errorMessage: String? = null,
    val coverBindWarning: String? = null,
    val completedRevision: Long = 0L
)

/**
 * Application-scoped background-resilient manager for lossless video-track extraction.
 * Leaving VideoAudioExtractorScreen NEVER cancels an active extraction job; users can
 * return at any time to see live progress or cancel cleanly with full temp-file cleanup.
 */
object VideoAudioExtractManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(VideoExtractManagerState())
    val state: StateFlow<VideoExtractManagerState> = _state.asStateFlow()

    private var probeJob: Job? = null
    private var extractJob: Job? = null
    private var nextSegmentId: Long = 1L

    fun selectVideo(context: Context, uri: Uri) {
        val appCtx = context.applicationContext
        probeJob?.cancel()
        _state.update {
            it.copy(
                phase = VideoExtractPhase.PROBING,
                videoUri = uri,
                probe = null,
                selectedTrackIndex = -1,
                segments = emptyList(),
                progress = 0f,
                stageLabel = "正在解析视频音轨…",
                results = emptyList(),
                boundCoverUris = emptyMap(),
                errorMessage = null,
                coverBindWarning = null
            )
        }
        probeJob = scope.launch {
            VideoAudioExtractor.probeVideo(appCtx, uri)
                .onSuccess { p ->
                    val defaultTrack = p.firstSupportedTrack
                    val ext = defaultTrack?.spec?.extension ?: "m4a"
                    val title = p.suggestedTitle
                    _state.update {
                        it.copy(
                            phase = VideoExtractPhase.READY,
                            probe = p,
                            selectedTrackIndex = defaultTrack?.trackIndex ?: -1,
                            outputTitle = title,
                            stageLabel = "",
                            outputPathDisplay = "Music/Snowflake/${VideoAudioExtractor.sanitizeFileName(title)}.$ext"
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) return@onFailure
                    _state.update {
                        it.copy(
                            phase = VideoExtractPhase.ERROR,
                            videoUri = null,
                            probe = null,
                            errorMessage = err.message ?: "无法解析该视频音轨"
                        )
                    }
                }
        }
    }

    fun selectTrack(trackIndex: Int) {
        _state.update { s ->
            val ext = s.probe?.tracks?.firstOrNull { it.trackIndex == trackIndex }?.spec?.extension ?: "m4a"
            val name = VideoAudioExtractor.sanitizeFileName(s.outputTitle.ifBlank { s.probe?.suggestedTitle.orEmpty() })
            s.copy(
                selectedTrackIndex = trackIndex,
                outputPathDisplay = "Music/Snowflake/$name.$ext"
            )
        }
    }

    fun updateTitle(title: String) {
        _state.update { s ->
            val ext = s.probe?.tracks?.firstOrNull { it.trackIndex == s.selectedTrackIndex }?.spec?.extension
                ?: s.probe?.firstSupportedTrack?.spec?.extension ?: "m4a"
            val clean = VideoAudioExtractor.sanitizeFileName(title)
            s.copy(
                outputTitle = title,
                outputPathDisplay = "Music/Snowflake/$clean.$ext"
            )
        }
    }

    fun setCustomCover(uri: Uri?) {
        _state.update { it.copy(customCoverUri = uri) }
    }

    fun setExportMode(mode: MultiSegmentExportMode) {
        _state.update { it.copy(exportMode = mode) }
    }

    fun addSegment(startUs: Long, endUs: Long): Boolean {
        val currentProbe = _state.value.probe ?: return false
        val safeStart = startUs.coerceAtLeast(0L)
        val safeEnd = if (currentProbe.durationUs > 0L) endUs.coerceAtMost(currentProbe.durationUs) else endUs
        if (safeEnd <= safeStart + 200_000L) return false
        val seg = VideoExtractSegment(id = nextSegmentId++, startUs = safeStart, endUs = safeEnd)
        _state.update { s ->
            val sorted = VideoMultiSegmentPolicy.normalizeAndSortSegments(
                segments = s.segments + seg,
                durationUs = currentProbe.durationUs,
                mergeOverlaps = false
            )
            s.copy(segments = sorted)
        }
        return true
    }

    fun removeSegment(id: Long) {
        _state.update { s -> s.copy(segments = s.segments.filterNot { it.id == id }) }
    }

    fun clearSegments() {
        _state.update { it.copy(segments = emptyList()) }
    }

    fun startExtraction(
        context: Context,
        overrideSingleSegment: VideoExtractSegment? = null
    ) {
        val snapshot = _state.value
        val videoUri = snapshot.videoUri ?: return
        if (snapshot.probe == null || snapshot.selectedTrackIndex < 0) return
        if (extractJob?.isActive == true) return
        val appCtx = context.applicationContext

        val safeTitle = snapshot.outputTitle.ifBlank { snapshot.probe.suggestedTitle }
        val effectiveSegments = if (snapshot.segments.isEmpty() && overrideSingleSegment != null) {
            listOf(overrideSingleSegment)
        } else {
            snapshot.segments
        }
        _state.update {
            it.copy(
                phase = VideoExtractPhase.EXTRACTING,
                progress = 0f,
                stageLabel = "正在准备高速抽取…",
                results = emptyList(),
                boundCoverUris = emptyMap(),
                errorMessage = null,
                coverBindWarning = null
            )
        }

        extractJob = scope.launch {
            try {
                val res = VideoAudioExtractor.extractSegments(
                    context = appCtx,
                    videoUri = videoUri,
                    outputTitle = safeTitle,
                    selectedTrackIndex = snapshot.selectedTrackIndex,
                    segments = effectiveSegments,
                    exportMode = snapshot.exportMode,
                    onStageChanged = { label ->
                        _state.update { it.copy(stageLabel = label) }
                    },
                    onProgress = { pct ->
                        _state.update { it.copy(progress = pct) }
                    }
                )
                res.onSuccess { list ->
                    val boundMap = mutableMapOf<String, Uri>()
                    val coverErrors = mutableListOf<String>()
                    val coverToBind = snapshot.customCoverUri
                    if (coverToBind != null) {
                        for (item in list) {
                            val bindResult = LocalTrackCoverStore.setCustomCoverForTrack(
                                context = appCtx,
                                filePath = item.filePath,
                                contentUri = item.uri?.toString(),
                                sourceImageUri = coverToBind
                            )
                            bindResult.onSuccess { boundUri ->
                                boundMap[item.displayName] = boundUri
                            }.onFailure { err ->
                                coverErrors += "${item.displayName}: ${err.message ?: "封面绑定失败"}"
                            }
                        }
                    }
                    val warning = if (coverErrors.isNotEmpty()) {
                        "音频已提取完成，但封面绑定失败（${coverErrors.first()}）"
                    } else {
                        null
                    }
                    _state.update {
                        it.copy(
                            phase = VideoExtractPhase.SUCCESS,
                            progress = 1f,
                            stageLabel = "提取完成",
                            results = list,
                            boundCoverUris = boundMap,
                            coverBindWarning = warning,
                            completedRevision = it.completedRevision + 1L
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) {
                        _state.update {
                            it.copy(
                                phase = VideoExtractPhase.CANCELLED,
                                progress = 0f,
                                stageLabel = "已取消提取并清理临时文件",
                                errorMessage = null
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                phase = VideoExtractPhase.ERROR,
                                progress = 0f,
                                stageLabel = "",
                                errorMessage = err.message ?: "提取失败"
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        phase = VideoExtractPhase.CANCELLED,
                        progress = 0f,
                        stageLabel = "已取消提取并清理临时文件",
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun cancelExtraction() {
        extractJob?.cancel()
    }

    fun resetForNextVideo() {
        if (extractJob?.isActive == true) return
        _state.value = VideoExtractManagerState(completedRevision = _state.value.completedRevision)
    }
}
