package com.rcmiku.music.ui.screen

import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.LocalTrackCoverMath
import com.rcmiku.music.data.LocalTrackCoverStore
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.local.ExtractedAudioResult
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.local.VideoAudioExtractor
import com.rcmiku.music.local.VideoAudioProbe
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.SnowflakeSwitch
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.makeTimeString
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAudioExtractorScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaController = LocalPlayerController.current.controller
    val bottomPadding = LocalBottomContentPadding.current

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var probe by remember { mutableStateOf<VideoAudioProbe?>(null) }
    var selectedTrackIndex by remember { mutableIntStateOf(-1) }
    var outputTitle by remember { mutableStateOf("") }
    var selectedCoverUri by remember { mutableStateOf<Uri?>(null) }
    var trimEnabled by remember { mutableStateOf(false) }
    var trimStartSecText by remember { mutableStateOf("0") }
    var trimEndSecText by remember { mutableStateOf("") }

    var isProbing by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var extractProgress by remember { mutableFloatStateOf(0f) }
    var lastResult by remember { mutableStateOf<ExtractedAudioResult?>(null) }
    var lastBoundCoverUri by remember { mutableStateOf<Uri?>(null) }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        selectedVideoUri = uri
        probe = null
        lastResult = null
        lastBoundCoverUri = null
        isProbing = true
        extractProgress = 0f
        scope.launch {
            VideoAudioExtractor.probeVideo(context, uri)
                .onSuccess { p ->
                    probe = p
                    outputTitle = p.suggestedTitle
                    selectedTrackIndex = p.firstSupportedTrack?.trackIndex ?: -1
                    val durSec = (p.durationUs / 1_000_000L).coerceAtLeast(0L)
                    trimStartSecText = "0"
                    trimEndSecText = if (durSec > 0L) durSec.toString() else ""
                }
                .onFailure { err ->
                    selectedVideoUri = null
                    Toast.makeText(context, err.message ?: "无法解析该视频音轨", Toast.LENGTH_LONG).show()
                }
            isProbing = false
        }
    }

    val pickCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedCoverUri = uri
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = { AdaptiveTopAppBarTitle("从视频提取音频") },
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
                                    text = probe?.sourceDisplayName ?: "选择一个视频文件",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (probe != null) {
                                        val durText = if (probe!!.durationUs > 0L) makeTimeString(probe!!.durationUs / 1000L) else "未知时长"
                                        "$durText · 检测到 ${probe!!.tracks.size} 条音轨 · 无损直提不重编码"
                                    } else {
                                        "纯本地极速剥离常见的 AAC / Opus 等音轨，零流量消耗"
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
                                Text("正在分析视频音轨…", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        SnowflakeActionButton(
                            onClick = { pickVideoLauncher.launch(arrayOf("video/*")) },
                            enabled = !isExtracting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (probe == null) "选择视频文件" else "重新选择视频")
                        }
                    }
                }
            }

            val activeProbe = probe
            if (activeProbe != null) {
                // Multi-track selector (when >1 audio track detected)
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
                                        selected = selectedTrackIndex == info.trackIndex,
                                        enabled = info.supported && !isExtracting,
                                        onClick = { selectedTrackIndex = info.trackIndex },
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

                // Metadata: title + custom cover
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
                                    if (selectedCoverUri != null) {
                                        AsyncImage(
                                            model = selectedCoverUri,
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
                                        value = outputTitle,
                                        onValueChange = { outputTitle = it },
                                        singleLine = true,
                                        enabled = !isExtracting,
                                        label = { Text("保存歌名") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (selectedCoverUri != null && !isExtracting) {
                                        TextButton(
                                            onClick = { selectedCoverUri = null },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text("移除所选封面", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            val activeTrack = activeProbe.tracks.firstOrNull { it.trackIndex == selectedTrackIndex }
                                ?: activeProbe.firstSupportedTrack
                            activeTrack?.spec?.let { spec ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Text(
                                        text = "输出格式：${spec.displayLabel} · 将自动入库至 Music/Snowflake",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional trim range
                item(key = "trim_card") {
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "片段截取（可选）",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "关闭则完整提取整条音轨；开启可按秒数截取副歌/片段",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                SnowflakeSwitch(
                                    checked = trimEnabled,
                                    onCheckedChange = { if (!isExtracting) trimEnabled = it }
                                )
                            }
                            AnimatedVisibility(
                                visible = trimEnabled,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = trimStartSecText,
                                        onValueChange = { trimStartSecText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                        singleLine = true,
                                        enabled = !isExtracting,
                                        label = { Text("开始（秒）") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = trimEndSecText,
                                        onValueChange = { trimEndSecText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                        singleLine = true,
                                        enabled = !isExtracting,
                                        label = { Text("结束（秒，留空至结尾）") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Extract action & progress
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
                            if (isExtracting) {
                                LinearProgressIndicator(
                                    progress = { extractProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = if (extractProgress < 0.85f) {
                                        "正在高速无损封包… ${(extractProgress * 100).toInt()}%"
                                    } else {
                                        "正在高速写入音乐库… ${(extractProgress * 100).toInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SnowflakeActionButton(
                                enabled = !isExtracting && outputTitle.isNotBlank() && selectedTrackIndex >= 0,
                                onClick = {
                                    val targetUri = selectedVideoUri ?: return@SnowflakeActionButton
                                    val startUs = if (trimEnabled) {
                                        ((trimStartSecText.toDoubleOrNull() ?: 0.0) * 1_000_000.0).toLong().coerceAtLeast(0L)
                                    } else 0L
                                    val endUs = if (trimEnabled && trimEndSecText.isNotBlank()) {
                                        ((trimEndSecText.toDoubleOrNull() ?: 0.0) * 1_000_000.0).toLong().takeIf { it > 0L }
                                    } else null
                                    val coverToBind = selectedCoverUri
                                    isExtracting = true
                                    extractProgress = 0f
                                    lastResult = null
                                    lastBoundCoverUri = null
                                    scope.launch {
                                        VideoAudioExtractor.extractLosslessly(
                                            context = context,
                                            videoUri = targetUri,
                                            outputTitle = outputTitle,
                                            selectedTrackIndex = selectedTrackIndex,
                                            trimStartUs = startUs,
                                            trimEndUs = endUs,
                                            onProgress = { pct -> extractProgress = pct }
                                        ).onSuccess { res ->
                                            var boundUri: Uri? = null
                                            if (coverToBind != null) {
                                                val coverKey = LocalTrackCoverMath.normalizeCoverKey(
                                                    filePath = res.filePath,
                                                    contentUri = res.uri?.toString()
                                                )
                                                if (coverKey.isNotEmpty()) {
                                                    boundUri = LocalTrackCoverStore.setCustomCover(
                                                        context = context,
                                                        trackKey = coverKey,
                                                        sourceImageUri = coverToBind
                                                    ).getOrNull()
                                                }
                                            }
                                            lastBoundCoverUri = boundUri
                                            lastResult = res
                                            Toast.makeText(
                                                context,
                                                "已无损提取：${res.relativePathLabel}/${res.displayName}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "提取失败",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                        isExtracting = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isExtracting) "正在高速提取…" else "开始无损提取")
                            }
                        }
                    }
                }
            }

            // Completion card
            val done = lastResult
            if (done != null) {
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
                                        text = "提取完成",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${done.relativePathLabel}/${done.displayName} · ${done.formatLabel}",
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
                                        val playableUri = done.uri ?: return@SnowflakeActionButton
                                        val mediaId = LocalMediaId.fromMediaStoreId(
                                            playableUri.lastPathSegment?.toLongOrNull()
                                                ?: System.currentTimeMillis()
                                        )
                                        val item = MediaItem.Builder()
                                            .setUri(playableUri)
                                            .setMediaId(mediaId)
                                            .setMediaMetadata(
                                                MediaMetadata.Builder()
                                                    .setTitle(done.title)
                                                    .setArtist("视频提取")
                                                    .setArtworkUri(lastBoundCoverUri)
                                                    .setExtras(android.os.Bundle().apply {
                                                        putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, true)
                                                        putString(MediaSessionConstants.EXTRA_SOURCE_NAME, MediaSessionConstants.SOURCE_LOCAL)
                                                        putString(MediaSessionConstants.EXTRA_LOCAL_URI, playableUri.toString())
                                                        done.filePath?.let { putString(MediaSessionConstants.EXTRA_LOCAL_PATH, it) }
                                                        putString(MediaSessionConstants.EXTRA_LOCAL_FORMAT, done.formatLabel)
                                                        putLong(MediaSessionConstants.EXTRA_DURATION_MS, done.durationMs)
                                                    })
                                                    .build()
                                            )
                                            .build()
                                        mediaController?.let { c ->
                                            c.setMediaItems(listOf(item))
                                            c.playMediaAt(0)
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
                                        selectedVideoUri = null
                                        probe = null
                                        outputTitle = ""
                                        selectedCoverUri = null
                                        lastResult = null
                                        lastBoundCoverUri = null
                                        trimEnabled = false
                                        extractProgress = 0f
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
