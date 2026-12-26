package com.rcmiku.music.ui.screen

import android.media.MediaMetadataRetriever
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.LocalTrackCoverMath
import com.rcmiku.music.data.LocalTrackCoverStore
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.local.MultiSegmentExportMode
import com.rcmiku.music.local.VideoAudioExtractManager
import com.rcmiku.music.local.VideoExtractPhase
import com.rcmiku.music.local.VideoExtractSegment
import com.rcmiku.music.local.VideoMultiSegmentPolicy
import com.rcmiku.music.local.VideoPreviewAspectMath
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.SnowflakeSegmentedRow
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.makeTimeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAudioExtractorScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaController = LocalPlayerController.current.controller
    val bottomPadding = LocalBottomContentPadding.current
    val state by VideoAudioExtractManager.state.collectAsState()

    val isExtracting = state.phase == VideoExtractPhase.EXTRACTING
    val isProbing = state.phase == VideoExtractPhase.PROBING
    val activeProbe = state.probe

    // Local preview player strictly scoped to this screen (released on dispose, zero leaks)
    val previewPlayer = remember(context) {
        ExoPlayer.Builder(context.applicationContext).build()
    }
    var previewTextureView by remember { mutableStateOf<TextureView?>(null) }
    var isCapturingCover by remember { mutableStateOf(false) }
    var previewPlaying by remember { mutableStateOf(false) }
    var previewPosMs by remember { mutableLongStateOf(0L) }
    var previewDurationMs by remember { mutableLongStateOf(0L) }
    var isScrubbingPreview by remember { mutableStateOf(false) }
    var previewStopAtUs by remember { mutableStateOf<Long?>(null) }
    var draftStartUs by remember(state.videoUri) { mutableLongStateOf(0L) }
    var draftEndUs by remember(state.videoUri, activeProbe?.durationUs) {
        mutableLongStateOf(activeProbe?.durationUs ?: 0L)
    }
    var previewAspectRatio by remember(state.videoUri) {
        mutableFloatStateOf(VideoPreviewAspectMath.DEFAULT_ASPECT_RATIO)
    }
    var hasPlayerVideoSize by remember(state.videoUri) { mutableStateOf(false) }

    LaunchedEffect(state.videoUri) {
        val uri = state.videoUri
        previewStopAtUs = null
        if (uri != null) {
            previewPlayer.setMediaItem(MediaItem.fromUri(uri))
            previewPlayer.prepare()
            previewPlayer.playWhenReady = false
            previewPosMs = 0L

            // Pre-probe true display ratio on IO so frame 0 matches before pressing Play
            val probedRatio = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    val ready = try {
                        retriever.setDataSource(context, uri)
                        true
                    } catch (_: Throwable) {
                        runCatching {
                            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                                retriever.setDataSource(pfd.fileDescriptor)
                                true
                            } ?: false
                        }.getOrDefault(false)
                    }
                    if (!ready) {
                        null
                    } else {
                        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        if (w > 0 && h > 0) {
                            VideoPreviewAspectMath.computeDisplayAspectRatio(
                                rawWidth = w,
                                rawHeight = h,
                                pixelWidthHeightRatio = 1f,
                                rotationDegrees = rot
                            )
                        } else null
                    }
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { retriever.release() }
                }
            }
            if (probedRatio != null && state.videoUri == uri && !hasPlayerVideoSize) {
                previewAspectRatio = probedRatio
            }
        } else {
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
            previewPlaying = false
            previewPosMs = 0L
            previewDurationMs = 0L
            previewAspectRatio = VideoPreviewAspectMath.DEFAULT_ASPECT_RATIO
            hasPlayerVideoSize = false
        }
    }

    DisposableEffect(previewPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                previewPlaying = isPlaying
                if (isPlaying) {
                    // Pause background music automatically while previewing video to avoid overlap
                    mediaController?.pause()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && previewPlayer.duration > 0L) {
                    previewDurationMs = previewPlayer.duration
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    @Suppress("DEPRECATION")
                    val rotation = videoSize.unappliedRotationDegrees
                    hasPlayerVideoSize = true
                    previewAspectRatio = VideoPreviewAspectMath.computeDisplayAspectRatio(
                        rawWidth = videoSize.width,
                        rawHeight = videoSize.height,
                        pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
                        rotationDegrees = rotation
                    )
                }
            }
        }
        previewPlayer.addListener(listener)
        onDispose {
            previewTextureView = null
            previewPlayer.removeListener(listener)
            previewPlayer.release()
        }
    }

    LaunchedEffect(previewPlaying, isScrubbingPreview, previewStopAtUs) {
        while (previewPlaying && !isScrubbingPreview) {
            val posMs = previewPlayer.currentPosition.coerceAtLeast(0L)
            previewPosMs = posMs
            if (previewPlayer.duration > 0L) {
                previewDurationMs = previewPlayer.duration
            }
            val stopAt = previewStopAtUs
            if (stopAt != null && posMs * 1000L >= stopAt) {
                previewPlayer.pause()
                previewStopAtUs = null
                break
            }
            delay(if (stopAt != null) 60L else 140L)
        }
    }

    LaunchedEffect(state.phase, state.errorMessage, state.coverBindWarning) {
        if (state.phase == VideoExtractPhase.ERROR && !state.errorMessage.isNullOrBlank()) {
            Toast.makeText(context, state.errorMessage, Toast.LENGTH_LONG).show()
        } else if (state.phase == VideoExtractPhase.CANCELLED) {
            Toast.makeText(context, "已取消提取并清理临时文件", Toast.LENGTH_SHORT).show()
        } else if (state.phase == VideoExtractPhase.SUCCESS && !state.coverBindWarning.isNullOrBlank()) {
            Toast.makeText(context, state.coverBindWarning, Toast.LENGTH_LONG).show()
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            VideoAudioExtractManager.selectVideo(context, uri)
        }
    }

    val pickCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isCapturingCover = true
            scope.launch {
                val res = LocalTrackCoverStore.saveDraftUriAsCover(context, uri)
                isCapturingCover = false
                res.onSuccess { draftUri ->
                    VideoAudioExtractManager.setCustomCover(draftUri)
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "无法解码所选图片", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = { AdaptiveTopAppBarTitle("提取音轨") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp,
                bottom = bottomPadding + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Video picker card
            item(key = "video_picker") {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AudioLines,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeProbe?.sourceDisplayName ?: "选择一个视频文件",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (activeProbe != null) {
                                        val durText = if (activeProbe.durationUs > 0L) makeTimeString(activeProbe.durationUs / 1000L) else "未知时长"
                                        "$durText · ${activeProbe.tracks.size} 条音轨 · 进程内 MP4 极速直剥"
                                    } else {
                                        "纯本地无损提取常见的 AAC / Opus 等音轨，支持多段合并"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isProbing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("正在高速解析视频音轨…", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        SnowflakeActionButton(
                            onClick = { pickVideoLauncher.launch(arrayOf("video/*")) },
                            enabled = !isExtracting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (activeProbe == null) "选择视频文件" else "重新选择视频")
                        }
                    }
                }
            }

            if (activeProbe != null && state.videoUri != null) {
                // Native Media3 ExoPlayer + TextureView 16:9 video preview for accurate cueing
                item(key = "video_preview") {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                val targetSize = VideoPreviewAspectMath.computeAdaptivePreviewSize(
                                    maxWidthDp = maxWidth.value,
                                    maxHeightDp = VideoPreviewAspectMath.MAX_PREVIEW_HEIGHT_DP,
                                    aspectRatio = previewAspectRatio
                                )
                                val animatedWidth by animateDpAsState(
                                    targetValue = targetSize.widthDp.dp,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "previewWidthDp"
                                )
                                val animatedHeight by animateDpAsState(
                                    targetValue = targetSize.heightDp.dp,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "previewHeightDp"
                                )

                                Box(
                                    modifier = Modifier
                                        .size(width = animatedWidth, height = animatedHeight)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Black)
                                        .clickable {
                                            if (previewPlayer.isPlaying) {
                                                previewPlayer.pause()
                                            } else {
                                                mediaController?.pause()
                                                previewPlayer.play()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            TextureView(ctx).also { tv ->
                                                previewTextureView = tv
                                                previewPlayer.setVideoTextureView(tv)
                                            }
                                        },
                                        update = { tv ->
                                            if (previewTextureView !== tv) {
                                                previewTextureView = tv
                                                previewPlayer.setVideoTextureView(tv)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (!previewPlaying) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.56f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "播放预览",
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val safeDurUs = maxOf(
                                previewDurationMs * 1000L,
                                activeProbe.durationUs,
                                1_000_000L
                            )
                            val clampedStartUs = draftStartUs.coerceIn(0L, safeDurUs)
                            val clampedEndUs = draftEndUs.coerceIn(clampedStartUs, safeDurUs)
                            val selectionSpanUs = (clampedEndUs - clampedStartUs).coerceAtLeast(0L)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (previewPlayer.isPlaying) {
                                            previewStopAtUs = null
                                            previewPlayer.pause()
                                        } else {
                                            mediaController?.pause()
                                            previewPlayer.play()
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (previewPlaying) PauseFill else Icons.Default.PlayArrow,
                                        contentDescription = if (previewPlaying) "暂停预览" else "播放预览",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "当前 ${VideoMultiSegmentPolicy.formatUsMmSs(previewPosMs * 1000L)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = "总长 ${VideoMultiSegmentPolicy.formatUsMmSs(safeDurUs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Intuitive visual dual-thumb range trim timeline with saved segment highlights
                            VisualRangeTrimTimeline(
                                durationUs = safeDurUs,
                                startUs = clampedStartUs,
                                endUs = clampedEndUs,
                                playheadUs = (previewPosMs * 1000L).coerceIn(0L, safeDurUs),
                                savedSegments = state.segments,
                                enabled = !isExtracting,
                                onDragStart = {
                                    previewStopAtUs = null
                                    isScrubbingPreview = true
                                },
                                onStartChanged = { newStartUs ->
                                    draftStartUs = newStartUs
                                    val seekMs = (newStartUs / 1000L).coerceAtLeast(0L)
                                    previewPosMs = seekMs
                                    previewPlayer.seekTo(seekMs)
                                },
                                onEndChanged = { newEndUs ->
                                    draftEndUs = newEndUs
                                    val seekMs = (newEndUs / 1000L).coerceAtLeast(0L)
                                    previewPosMs = seekMs
                                    previewPlayer.seekTo(seekMs)
                                },
                                onSeekPlayhead = { newPosUs ->
                                    val seekMs = (newPosUs / 1000L).coerceAtLeast(0L)
                                    previewPosMs = seekMs
                                    previewPlayer.seekTo(seekMs)
                                },
                                onDragEnd = {
                                    isScrubbingPreview = false
                                }
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "选区：${VideoMultiSegmentPolicy.formatUsMmSs(clampedStartUs)} ~ ${VideoMultiSegmentPolicy.formatUsMmSs(clampedEndUs)} · 共 ${VideoMultiSegmentPolicy.formatUsMmSs(selectionSpanUs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (state.segments.isNotEmpty()) {
                                    Text(
                                        text = "已标 ${state.segments.size} 段",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SnowflakeSecondaryButton(
                                    enabled = !isExtracting,
                                    onClick = {
                                        val curUs = (previewPosMs * 1000L).coerceIn(0L, safeDurUs)
                                        draftStartUs = curUs
                                        if (draftEndUs <= curUs) {
                                            draftEndUs = safeDurUs
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("起点=当前", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                                SnowflakeSecondaryButton(
                                    enabled = !isExtracting,
                                    onClick = {
                                        val curUs = (previewPosMs * 1000L).coerceIn(0L, safeDurUs)
                                        draftEndUs = curUs
                                        if (curUs <= draftStartUs) {
                                            draftStartUs = 0L
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("终点=当前", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                                SnowflakeActionButton(
                                    enabled = !isExtracting,
                                    onClick = {
                                        val addedStart = clampedStartUs
                                        val addedEnd = clampedEndUs
                                        val ok = VideoAudioExtractManager.addSegment(addedStart, addedEnd)
                                        if (ok) {
                                            Toast.makeText(
                                                context,
                                                "已保留：${VideoMultiSegmentPolicy.formatUsMmSs(addedStart)} - ${VideoMultiSegmentPolicy.formatUsMmSs(addedEnd)}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            // Auto-advance selection to make multi-segment tagging effortless
                                            if (addedEnd + 500_000L < safeDurUs) {
                                                draftStartUs = addedEnd
                                                draftEndUs = safeDurUs
                                            }
                                        } else {
                                            Toast.makeText(context, "选区长度需至少 0.2 秒", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+ 保留此段", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Multi-segment list + merge/split selector
                if (state.segments.isNotEmpty()) {
                    item(key = "segments_card") {
                        SnowflakeGlassSurface(
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "已添加片段（${state.segments.size} 段）",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(
                                        enabled = !isExtracting,
                                        onClick = { VideoAudioExtractManager.clearSegments() },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("清空", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                state.segments.forEachIndexed { idx, seg ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "片段 ${idx + 1}：${VideoMultiSegmentPolicy.formatUsMmSs(seg.startUs)} - ${VideoMultiSegmentPolicy.formatUsMmSs(seg.endUs)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                enabled = !isExtracting,
                                                onClick = {
                                                    val startMs = (seg.startUs / 1000L).coerceAtLeast(0L)
                                                    previewStopAtUs = seg.endUs
                                                    previewPosMs = startMs
                                                    mediaController?.pause()
                                                    previewPlayer.seekTo(startMs)
                                                    previewPlayer.play()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text("试听", style = MaterialTheme.typography.labelSmall)
                                            }
                                            IconButton(
                                                enabled = !isExtracting,
                                                onClick = { VideoAudioExtractManager.removeSegment(seg.id) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "删除分段",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (state.segments.size >= 2) {
                                    val modes = MultiSegmentExportMode.entries
                                    SnowflakeSegmentedRow(
                                        items = modes,
                                        selectedIndex = modes.indexOf(state.exportMode).coerceAtLeast(0),
                                        onSelectedIndexChange = { idx ->
                                            if (!isExtracting) {
                                                VideoAudioExtractManager.setExportMode(modes[idx])
                                            }
                                        },
                                        label = { it.label }
                                    )
                                }
                            }
                        }
                    }
                }

                // Multi-track selector
                if (activeProbe.tracks.size > 1) {
                    item(key = "track_selector") {
                        SnowflakeGlassSurface(
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "选择目标音轨",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                activeProbe.tracks.forEachIndexed { idx, info ->
                                    FilterChip(
                                        selected = state.selectedTrackIndex == info.trackIndex,
                                        enabled = info.supported && !isExtracting,
                                        onClick = { VideoAudioExtractManager.selectTrack(info.trackIndex) },
                                        label = {
                                            Text(
                                                text = if (info.supported) info.summaryLabel(idx) else "${info.summaryLabel(idx)}（不支持）",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Metadata: title + custom cover + save path
                item(key = "metadata_card") {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "保存信息与封面",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .clickable(enabled = !isExtracting) {
                                            pickCoverLauncher.launch(arrayOf("image/*"))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (state.customCoverUri != null) {
                                        val coverUri = state.customCoverUri
                                        key(coverUri) {
                                            val previewReq = remember(coverUri) {
                                                ImageRequest.Builder(context)
                                                    .data(coverUri)
                                                    .memoryCachePolicy(CachePolicy.DISABLED)
                                                    .diskCachePolicy(CachePolicy.DISABLED)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = previewReq,
                                                contentDescription = "自定义封面预览",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    } else {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Text(
                                                text = "配封面",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    OutlinedTextField(
                                        value = state.outputTitle,
                                        onValueChange = { VideoAudioExtractManager.updateTitle(it) },
                                        singleLine = true,
                                        enabled = !isExtracting,
                                        label = { Text("保存歌名") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (state.customCoverUri != null && !isExtracting) {
                                        TextButton(
                                            onClick = { VideoAudioExtractManager.setCustomCover(null) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text("移除所选封面", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SnowflakeSecondaryButton(
                                    enabled = !isExtracting && !isCapturingCover,
                                    onClick = {
                                        val currentUri = state.videoUri ?: return@SnowflakeSecondaryButton
                                        val targetPosMs = previewPosMs
                                        isCapturingCover = true
                                        scope.launch {
                                            // Primary: MediaMetadataRetriever on IO (never short-circuited by blank TextureView)
                                            val retrieverBmp = withContext(Dispatchers.IO) {
                                                val retriever = MediaMetadataRetriever()
                                                try {
                                                    val sourceReady = try {
                                                        retriever.setDataSource(context, currentUri)
                                                        true
                                                    } catch (_: Throwable) {
                                                        runCatching {
                                                            context.contentResolver.openFileDescriptor(currentUri, "r")?.use { pfd ->
                                                                retriever.setDataSource(pfd.fileDescriptor)
                                                                true
                                                            } ?: false
                                                        }.getOrDefault(false)
                                                    }
                                                    if (!sourceReady) {
                                                        null
                                                    } else {
                                                        val posUs = targetPosMs * 1000L
                                                        retriever.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST)
                                                            ?: retriever.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                                            ?: retriever.getFrameAtTime(-1L)
                                                    }
                                                } catch (_: Throwable) {
                                                    null
                                                } finally {
                                                    runCatching { retriever.release() }
                                                }
                                            }
                                            // Fallback: TextureView bitmap strictly on Main thread if retriever failed
                                            val finalSourceBmp = retrieverBmp ?: runCatching {
                                                previewTextureView
                                                    ?.takeIf { it.isAvailable && it.width > 0 && it.height > 0 }
                                                    ?.bitmap
                                                    ?.takeIf { bmp ->
                                                        !bmp.isRecycled && bmp.width > 0 && bmp.height > 0 && hasNonBlankSampledPixels(bmp)
                                                    }
                                            }.getOrNull()

                                            val result = if (finalSourceBmp == null) {
                                                Result.failure(IllegalStateException("未能抓取当前视频画面"))
                                            } else {
                                                try {
                                                    LocalTrackCoverStore.saveDraftBitmapAsCover(context, finalSourceBmp)
                                                } finally {
                                                    if (!finalSourceBmp.isRecycled) finalSourceBmp.recycle()
                                                }
                                            }
                                            isCapturingCover = false
                                            result.onSuccess { uri ->
                                                VideoAudioExtractManager.setCustomCover(uri)
                                                Toast.makeText(context, "已截取当前画面作封面", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "截帧失败", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (isCapturingCover) "正在截帧…" else "截当前画面作封面",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                                SnowflakeSecondaryButton(
                                    enabled = !isExtracting && !isCapturingCover,
                                    onClick = { pickCoverLauncher.launch(arrayOf("image/*")) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "从相册选封面",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (state.outputPathDisplay.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Text(
                                        text = "保存位置：${state.outputPathDisplay}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Extract action, live background progress & Cancel button
                item(key = "extract_action") {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedVisibility(
                                visible = isExtracting,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LinearProgressIndicator(
                                        progress = { state.progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = state.stageLabel.ifBlank { "正在高速提取音轨…" },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${(state.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "可随时返回继续听歌，后台会继续完成提取",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (isExtracting) {
                                SnowflakeSecondaryButton(
                                    onClick = { VideoAudioExtractManager.cancelExtraction() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(6.dp))
                                    Text("取消提取", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                val safeProbeDurUs = maxOf(previewDurationMs * 1000L, activeProbe.durationUs, 0L)
                                val hasSingleDraftRange = state.segments.isEmpty() &&
                                    safeProbeDurUs > 0L &&
                                    draftEndUs > draftStartUs + 200_000L &&
                                    (draftStartUs > 50_000L || draftEndUs < safeProbeDurUs - 50_000L)
                                val actionText = when {
                                    hasSingleDraftRange ->
                                        "提取当前选区（${VideoMultiSegmentPolicy.formatUsMmSs(draftStartUs)} - ${VideoMultiSegmentPolicy.formatUsMmSs(draftEndUs)}）"
                                    state.segments.isEmpty() -> "开始提取整段音轨"
                                    state.segments.size == 1 -> "提取已保留的 1 段"
                                    state.exportMode == MultiSegmentExportMode.MERGE_SINGLE -> "合并提取已保留的 ${state.segments.size} 段"
                                    else -> "分别导出 ${state.segments.size} 首"
                                }
                                SnowflakeActionButton(
                                    enabled = state.outputTitle.isNotBlank() && state.selectedTrackIndex >= 0,
                                    onClick = {
                                        val singleRange = if (hasSingleDraftRange) {
                                            VideoExtractSegment(id = 0L, startUs = draftStartUs, endUs = draftEndUs)
                                        } else {
                                            null
                                        }
                                        VideoAudioExtractManager.startExtraction(context, overrideSingleSegment = singleRange)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(actionText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Completion card
            if (state.phase == VideoExtractPhase.SUCCESS && state.results.isNotEmpty()) {
                val primary = state.results.first()
                item(key = "extract_done") {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (state.results.size == 1) "提取完成" else "已导出 ${state.results.size} 个音频文件",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${primary.relativePathLabel}/${primary.displayName} · ${primary.formatLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!state.coverBindWarning.isNullOrBlank()) {
                                        Text(
                                            text = state.coverBindWarning!!,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SnowflakeActionButton(
                                    onClick = {
                                        val playableItems = state.results.mapNotNull { res ->
                                            val playableUri = res.uri ?: return@mapNotNull null
                                            val boundArt = state.boundCoverUris[res.displayName]
                                            val mediaId = LocalMediaId.fromMediaStoreId(
                                                playableUri.lastPathSegment?.toLongOrNull()
                                                    ?: System.currentTimeMillis()
                                            )
                                            MediaItem.Builder()
                                                .setUri(playableUri)
                                                .setMediaId(mediaId)
                                                .setMediaMetadata(
                                                    MediaMetadata.Builder()
                                                        .setTitle(res.title)
                                                        .setArtist("音轨提取")
                                                        .setArtworkUri(boundArt)
                                                        .setExtras(android.os.Bundle().apply {
                                                            putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, true)
                                                            putString(MediaSessionConstants.EXTRA_SOURCE_NAME, MediaSessionConstants.SOURCE_LOCAL)
                                                            putString(MediaSessionConstants.EXTRA_LOCAL_URI, playableUri.toString())
                                                            res.filePath?.let { putString(MediaSessionConstants.EXTRA_LOCAL_PATH, it) }
                                                            putString(MediaSessionConstants.EXTRA_LOCAL_FORMAT, res.formatLabel)
                                                            putLong(MediaSessionConstants.EXTRA_DURATION_MS, res.durationMs)
                                                        })
                                                        .build()
                                                )
                                                .build()
                                        }
                                        if (playableItems.isNotEmpty()) {
                                            mediaController?.let { c ->
                                                c.setMediaItems(playableItems)
                                                c.playMediaAt(0)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("立即播放")
                                }
                                SnowflakeSecondaryButton(
                                    onClick = {
                                        VideoAudioExtractManager.resetForNextVideo()
                                        pickVideoLauncher.launch(arrayOf("video/*"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("继续提取下一个")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class TrimDragTarget {
    NONE,
    START,
    END,
    PLAYHEAD
}

/**
 * Custom Compose Canvas dual-thumb visual range trim timeline (zero bare system Slider/RangeSlider).
 * Displays saved segments as highlighted blocks, active draggable dual-thumb selection,
 * and live vertical playhead indicator.
 */
@Composable
private fun VisualRangeTrimTimeline(
    durationUs: Long,
    startUs: Long,
    endUs: Long,
    playheadUs: Long,
    savedSegments: List<VideoExtractSegment>,
    enabled: Boolean,
    onDragStart: () -> Unit,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onSeekPlayhead: (Long) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val railColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val savedColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
    val savedBorderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
    val activeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
    val activeBorderColor = MaterialTheme.colorScheme.primary
    val handleFill = MaterialTheme.colorScheme.primary
    val handleStroke = MaterialTheme.colorScheme.surface
    val playheadColor = MaterialTheme.colorScheme.onSurface

    val safeDur = durationUs.coerceAtLeast(1L)
    val minGapUs = minOf(200_000L, safeDur)

    val latestStart by rememberUpdatedState(startUs)
    val latestEnd by rememberUpdatedState(endUs)
    val latestDuration by rememberUpdatedState(safeDur)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnStartChanged by rememberUpdatedState(onStartChanged)
    val latestOnEndChanged by rememberUpdatedState(onEndChanged)
    val latestOnSeekPlayhead by rememberUpdatedState(onSeekPlayhead)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    if (!latestEnabled) return@awaitEachGesture
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val horizontalPadPx = 14.dp.toPx()
                    val trackWidth = (size.width - horizontalPadPx * 2f).coerceAtLeast(1f)
                    val hitSlopPx = 28.dp.toPx()

                    fun xToUs(x: Float): Long {
                        val frac = ((x - horizontalPadPx) / trackWidth).coerceIn(0f, 1f)
                        return (frac * latestDuration).toLong()
                    }

                    val startX = horizontalPadPx + (latestStart.toFloat() / latestDuration.toFloat()).coerceIn(0f, 1f) * trackWidth
                    val endX = horizontalPadPx + (latestEnd.toFloat() / latestDuration.toFloat()).coerceIn(0f, 1f) * trackWidth
                    val distStart = abs(down.position.x - startX)
                    val distEnd = abs(down.position.x - endX)

                    val target = when {
                        distStart <= hitSlopPx && distStart <= distEnd -> TrimDragTarget.START
                        distEnd <= hitSlopPx -> TrimDragTarget.END
                        else -> TrimDragTarget.PLAYHEAD
                    }

                    latestOnDragStart()
                    fun applyAt(x: Float) {
                        val us = xToUs(x)
                        val gapUs = minOf(200_000L, latestDuration)
                        when (target) {
                            TrimDragTarget.START -> {
                                val maxStart = (latestEnd - gapUs).coerceAtLeast(0L)
                                latestOnStartChanged(us.coerceIn(0L, maxStart))
                            }
                            TrimDragTarget.END -> {
                                val minEnd = (latestStart + gapUs).coerceAtMost(latestDuration)
                                latestOnEndChanged(us.coerceIn(minEnd, latestDuration))
                            }
                            TrimDragTarget.PLAYHEAD -> latestOnSeekPlayhead(us)
                            TrimDragTarget.NONE -> Unit
                        }
                    }

                    down.consume()
                    applyAt(down.position.x)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        applyAt(change.position.x)
                    }
                    latestOnDragEnd()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val hPad = 14.dp.toPx()
            val trackW = (size.width - hPad * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val railH = 14.dp.toPx()
            val railTop = centerY - railH / 2f
            val railRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())

            // Base rail
            drawRoundRect(
                color = railColor,
                topLeft = Offset(hPad, railTop),
                size = Size(trackW, railH),
                cornerRadius = railRadius
            )

            // Saved multi-segments highlight blocks
            savedSegments.forEach { seg ->
                val sx = hPad + (seg.startUs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) * trackW
                val ex = hPad + (seg.endUs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) * trackW
                val w = (ex - sx).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    color = savedColor,
                    topLeft = Offset(sx, railTop),
                    size = Size(w, railH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawRoundRect(
                    color = savedBorderColor,
                    topLeft = Offset(sx, railTop),
                    size = Size(w, railH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Active draft range highlight
            val startX = hPad + (startUs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) * trackW
            val endX = hPad + (endUs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) * trackW
            val activeW = (endX - startX).coerceAtLeast(2.dp.toPx())
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(startX, railTop - 2.dp.toPx()),
                size = Size(activeW, railH + 4.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )
            drawRoundRect(
                color = activeBorderColor,
                topLeft = Offset(startX, railTop - 2.dp.toPx()),
                size = Size(activeW, railH + 4.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )

            // Playhead vertical line
            val playX = hPad + (playheadUs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) * trackW
            drawLine(
                color = handleStroke.copy(alpha = 0.7f),
                start = Offset(playX, 4.dp.toPx()),
                end = Offset(playX, size.height - 4.dp.toPx()),
                strokeWidth = 4.dp.toPx()
            )
            drawLine(
                color = playheadColor,
                start = Offset(playX, 4.dp.toPx()),
                end = Offset(playX, size.height - 4.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )

            // Left & right circular drag thumbs
            val thumbR = 10.dp.toPx()
            val strokeW = 2.5.dp.toPx()
            drawCircle(color = handleStroke, radius = thumbR + 1.5.dp.toPx(), center = Offset(startX, centerY))
            drawCircle(color = handleFill, radius = thumbR, center = Offset(startX, centerY))
            drawCircle(color = handleStroke, radius = thumbR * 0.36f, center = Offset(startX, centerY), style = Stroke(strokeW * 0.7f))

            drawCircle(color = handleStroke, radius = thumbR + 1.5.dp.toPx(), center = Offset(endX, centerY))
            drawCircle(color = handleFill, radius = thumbR, center = Offset(endX, centerY))
            drawCircle(color = handleStroke, radius = thumbR * 0.36f, center = Offset(endX, centerY), style = Stroke(strokeW * 0.7f))
        }
    }
}

private fun hasNonBlankSampledPixels(bitmap: android.graphics.Bitmap): Boolean {
    val stepX = (bitmap.width / 8).coerceAtLeast(1)
    val stepY = (bitmap.height / 8).coerceAtLeast(1)
    val samples = ArrayList<Int>(81)
    var y = stepY / 2
    while (y < bitmap.height) {
        var x = stepX / 2
        while (x < bitmap.width) {
            samples += bitmap.getPixel(x, y)
            x += stepX
        }
        y += stepY
    }
    return LocalTrackCoverMath.hasVisiblePixelsSampled(samples.toIntArray())
}
