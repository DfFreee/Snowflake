package com.rcmiku.music.ui.screen

import android.net.Uri
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.local.MultiSegmentExportMode
import com.rcmiku.music.local.VideoAudioExtractManager
import com.rcmiku.music.local.VideoExtractPhase
import com.rcmiku.music.local.VideoMultiSegmentPolicy
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.SnowflakeSegmentedRow
import com.rcmiku.music.ui.designsystem.SnowflakeSlider
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.makeTimeString
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAudioExtractorScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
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
    var previewPlaying by remember { mutableStateOf(false) }
    var previewPosMs by remember { mutableLongStateOf(0L) }
    var previewDurationMs by remember { mutableLongStateOf(0L) }
    var isScrubbingPreview by remember { mutableStateOf(false) }
    var draftStartUs by remember(state.videoUri) { mutableLongStateOf(0L) }
    var draftEndUs by remember(state.videoUri, activeProbe?.durationUs) {
        mutableLongStateOf(activeProbe?.durationUs ?: 0L)
    }

    LaunchedEffect(state.videoUri) {
        val uri = state.videoUri
        if (uri != null) {
            previewPlayer.setMediaItem(MediaItem.fromUri(uri))
            previewPlayer.prepare()
            previewPlayer.playWhenReady = false
            previewPosMs = 0L
        } else {
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
            previewPlaying = false
            previewPosMs = 0L
            previewDurationMs = 0L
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
        }
        previewPlayer.addListener(listener)
        onDispose {
            previewPlayer.removeListener(listener)
            previewPlayer.release()
        }
    }

    LaunchedEffect(previewPlaying, isScrubbingPreview) {
        while (previewPlaying && !isScrubbingPreview) {
            previewPosMs = previewPlayer.currentPosition.coerceAtLeast(0L)
            if (previewPlayer.duration > 0L) {
                previewDurationMs = previewPlayer.duration
            }
            delay(180L)
        }
    }

    LaunchedEffect(state.phase, state.errorMessage) {
        if (state.phase == VideoExtractPhase.ERROR && !state.errorMessage.isNullOrBlank()) {
            Toast.makeText(context, state.errorMessage, Toast.LENGTH_LONG).show()
        } else if (state.phase == VideoExtractPhase.CANCELLED) {
            Toast.makeText(context, "已取消提取并清理临时文件", Toast.LENGTH_SHORT).show()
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
            VideoAudioExtractManager.setCustomCover(uri)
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
                                        "$durText · ${activeProbe.tracks.size} 条音轨 · 4MB 内存缓冲极速剥离"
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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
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
                                            previewPlayer.setVideoTextureView(tv)
                                        }
                                    },
                                    update = { tv ->
                                        previewPlayer.setVideoTextureView(tv)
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

                            val safeDurMs = (if (previewDurationMs > 0L) previewDurationMs else activeProbe.durationUs / 1000L)
                                .coerceAtLeast(1L)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (previewPlayer.isPlaying) {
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
                                    text = VideoMultiSegmentPolicy.formatUsMmSs(previewPosMs * 1000L),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SnowflakeSlider(
                                    value = previewPosMs.toFloat().coerceIn(0f, safeDurMs.toFloat()),
                                    valueRange = 0f..safeDurMs.toFloat(),
                                    onValueChange = { next ->
                                        isScrubbingPreview = true
                                        previewPosMs = next.toLong()
                                    },
                                    onValueChangeFinished = {
                                        previewPlayer.seekTo(previewPosMs)
                                        isScrubbingPreview = false
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = VideoMultiSegmentPolicy.formatUsMmSs(safeDurMs * 1000L),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = "当前卡点：起点 ${VideoMultiSegmentPolicy.formatUsMmSs(draftStartUs)} ~ 终点 ${VideoMultiSegmentPolicy.formatUsMmSs(draftEndUs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SnowflakeSecondaryButton(
                                    enabled = !isExtracting,
                                    onClick = {
                                        val curUs = previewPosMs * 1000L
                                        draftStartUs = curUs
                                        if (draftEndUs <= curUs) {
                                            draftEndUs = activeProbe.durationUs.coerceAtLeast(curUs + 1_000_000L)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("设为起点", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                                SnowflakeSecondaryButton(
                                    enabled = !isExtracting,
                                    onClick = {
                                        val curUs = previewPosMs * 1000L
                                        draftEndUs = curUs
                                        if (curUs <= draftStartUs) {
                                            draftStartUs = 0L
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("设为终点", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                                SnowflakeActionButton(
                                    enabled = !isExtracting,
                                    onClick = {
                                        val ok = VideoAudioExtractManager.addSegment(draftStartUs, draftEndUs)
                                        if (ok) {
                                            Toast.makeText(
                                                context,
                                                "已添加片段：${VideoMultiSegmentPolicy.formatUsMmSs(draftStartUs)} - ${VideoMultiSegmentPolicy.formatUsMmSs(draftEndUs)}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(context, "终点需大于起点至少 0.2 秒", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+ 添加分段", style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "片段 ${idx + 1}：${VideoMultiSegmentPolicy.formatUsMmSs(seg.startUs)} - ${VideoMultiSegmentPolicy.formatUsMmSs(seg.endUs)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f)
                                            )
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
                                        AsyncImage(
                                            model = state.customCoverUri,
                                            contentDescription = "自定义封面预览",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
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
                                val actionText = when {
                                    state.segments.isEmpty() -> "提取完整音轨（无损）"
                                    state.segments.size == 1 -> "无损提取已选片段"
                                    state.exportMode == MultiSegmentExportMode.MERGE_SINGLE -> "无损合并提取 ${state.segments.size} 段"
                                    else -> "分别无损导出 ${state.segments.size} 首"
                                }
                                SnowflakeActionButton(
                                    enabled = state.outputTitle.isNotBlank() && state.selectedTrackIndex >= 0,
                                    onClick = { VideoAudioExtractManager.startExtraction(context) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(actionText)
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
