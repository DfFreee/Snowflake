package com.rcmiku.music.ui.screen

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.R
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.RecognizeHistoryEntry
import com.rcmiku.music.data.RecognizeHistoryRepository
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.insertToPlaylist
import com.rcmiku.music.recognize.AudioRecognizeForegroundService
import com.rcmiku.music.recognize.RecognizeCaptureHub
import com.rcmiku.music.recognize.RecognizeSourceMode
import com.rcmiku.music.recognize.RecognizeUiState
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.PlaylistInsert
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.formatTimestamp
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.utils.reportLikeFailure
import com.rcmiku.music.utils.toCoverImageUrl
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.recognize.AudioMatchCandidate
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecognizeScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaController = LocalPlayerController.current.controller
    val uiState by RecognizeCaptureHub.state.collectAsState()
    val history by remember { RecognizeHistoryRepository.observe(context) }
        .collectAsState(initial = emptyList())
    val favoriteIds by context.favoriteSongIdsDatastore.data.map { it.songIdsList }
        .collectAsState(emptyList())
    val userId by rememberPreference(userIdKye, 0L)

    var selectedMode by remember { mutableStateOf(RecognizeSourceMode.MIC) }
    var showExtraCandidates by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val startMicAfterPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Pause our own playback so MIC mode doesn't recognize Snowflake itself.
        mediaController?.pause()
        showExtraCandidates = false
        AudioRecognizeForegroundService.startMic(context)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startMicAfterPermission()
        } else {
            Toast.makeText(context, "需要麦克风权限才能进行外放识曲", Toast.LENGTH_SHORT).show()
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            showExtraCandidates = false
            AudioRecognizeForegroundService.startInternal(context, result.resultCode, data)
        } else {
            Toast.makeText(context, "已取消内录授权", Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerRecognize(mode: RecognizeSourceMode) {
        if (uiState is RecognizeUiState.Listening) {
            AudioRecognizeForegroundService.stop(context)
            return
        }
        if (mode == RecognizeSourceMode.MIC) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                startMicAfterPermission()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                Toast.makeText(context, "手机内录识曲需要 Android 10 及以上版本", Toast.LENGTH_SHORT).show()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val pm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(pm.createScreenCaptureIntent())
        }
    }

    fun toggleLikeSong(song: Song) {
        if (!CookieProvider.isLoggedIn()) {
            DislikeFeedbackBus.showMessage(
                message = "请先登录后再收藏红心",
                actionLabel = context.getString(R.string.go_login),
                onAction = { navController.navigate(Screen.Login.route) }
            )
            return
        }
        scope.launch {
            val like = song.id !in favoriteIds
            AccountApi.songLike(like, song.id, userId).onSuccess {
                if (like) {
                    FavoriteSongIdsUtil.addSongId(context, song.id)
                } else {
                    FavoriteSongIdsUtil.removeSongId(context, song.id)
                }
            }.onFailure { err ->
                reportLikeFailure(context, like, song.id, userId, err)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (RecognizeCaptureHub.state.value is RecognizeUiState.Listening) {
                AudioRecognizeForegroundService.stop(context)
            }
        }
    }

    val isListening = uiState is RecognizeUiState.Listening

    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                title = { Text(stringResource(R.string.song_recognize)) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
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
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedMode == RecognizeSourceMode.MIC,
                            onClick = {
                                if (!isListening) selectedMode = RecognizeSourceMode.MIC
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            label = { Text(stringResource(R.string.recognize_mic_mode)) }
                        )
                        SegmentedButton(
                            selected = selectedMode == RecognizeSourceMode.INTERNAL,
                            onClick = {
                                if (!isListening) selectedMode = RecognizeSourceMode.INTERNAL
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            label = { Text(stringResource(R.string.recognize_internal_mode)) }
                        )
                    }

                    AnimatedVisibility(visible = selectedMode == RecognizeSourceMode.INTERNAL) {
                        Text(
                            text = stringResource(R.string.recognize_internal_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            item {
                val listeningState = uiState as? RecognizeUiState.Listening
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    RippleRecognizeButton(
                        isListening = isListening,
                        rmsLevel = listeningState?.rmsLevel ?: 0f,
                        onClick = { triggerRecognize(selectedMode) }
                    )

                    val statusLine = when (val s = uiState) {
                        is RecognizeUiState.Idle -> if (selectedMode == RecognizeSourceMode.INTERNAL) {
                            "点击开始捕获设备内正在播放的音乐"
                        } else {
                            "点击开始聆听周围正在播放的歌曲"
                        }
                        is RecognizeUiState.Listening -> "${s.statusText}  ${"%.1f".format(s.elapsedSeconds)}s / 12s"
                        is RecognizeUiState.Matched -> "识别成功"
                        is RecognizeUiState.NoMatch -> s.message
                        is RecognizeUiState.Error -> s.message
                    }

                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (uiState is RecognizeUiState.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    if (isListening) {
                        OutlinedButton(onClick = { AudioRecognizeForegroundService.stop(context) }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            }

            if (uiState is RecognizeUiState.Matched) {
                val matched = uiState as RecognizeUiState.Matched
                val primary = matched.candidates.firstOrNull()
                if (primary != null) {
                    item {
                        RecognizeResultCard(
                            candidate = primary,
                            isLiked = primary.song.id in favoriteIds,
                            extraCandidates = matched.candidates.drop(1),
                            showExtra = showExtraCandidates,
                            onToggleExtra = { showExtraCandidates = !showExtraCandidates },
                            onPlay = { song -> mediaController?.addSong(song) },
                            onPlayNext = { song ->
                                mediaController?.insertToPlaylist(song)
                                DislikeFeedbackBus.showMessage("已添加到下一首播放")
                            },
                            onToggleLike = { song -> toggleLikeSong(song) },
                            onRecognizeAgain = {
                                RecognizeCaptureHub.reset()
                                triggerRecognize(selectedMode)
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.recognize_history),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (history.isNotEmpty()) {
                        TextButton(onClick = {
                            scope.launch { RecognizeHistoryRepository.clear(context) }
                        }) {
                            Text(stringResource(R.string.clear_all))
                        }
                    }
                }
            }

            if (history.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.recognize_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(history, key = { it.song.id }) { entry ->
                    RecognizeHistoryRow(
                        entry = entry,
                        onPlay = { mediaController?.addSong(entry.song) },
                        onDelete = {
                            scope.launch { RecognizeHistoryRepository.remove(context, entry.song.id) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RippleRecognizeButton(
    isListening: Boolean,
    rmsLevel: Float,
    onClick: () -> Unit
) {
    val animatedRms by animateFloatAsState(
        targetValue = if (isListening) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 110),
        label = "rmsRipple"
    )
    val primaryColor = MaterialTheme.colorScheme.primary
    val containerColor = if (isListening) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val iconTint = if (isListening) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Box(
        modifier = Modifier.size(196.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = 56.dp.toPx()
            val maxExtra = 40.dp.toPx()
            if (isListening) {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.14f + animatedRms * 0.12f),
                    radius = baseRadius + maxExtra * (0.35f + animatedRms * 0.65f)
                )
                drawCircle(
                    color = primaryColor.copy(alpha = 0.22f + animatedRms * 0.14f),
                    radius = baseRadius + maxExtra * (0.18f + animatedRms * 0.38f)
                )
            } else {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.10f),
                    radius = baseRadius + 16.dp.toPx()
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = containerColor,
            shadowElevation = if (isListening) 8.dp else 3.dp,
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = GraphicEq,
                    contentDescription = stringResource(R.string.song_recognize),
                    tint = iconTint,
                    modifier = Modifier.size(48.dp)
                )
            }
        }
    }
}

@Composable
private fun RecognizeResultCard(
    candidate: AudioMatchCandidate,
    isLiked: Boolean,
    extraCandidates: List<AudioMatchCandidate>,
    showExtra: Boolean,
    onToggleExtra: () -> Unit,
    onPlay: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onRecognizeAgain: () -> Unit
) {
    val song = candidate.song
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AsyncImage(
                    model = song.al.picUrl.toCoverImageUrl(CoverImageSize.DETAIL),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.ar.joinToString(" / ") { it.name }.ifBlank { "未知歌手" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (song.al.name.isNotBlank()) {
                        Text(
                            text = song.al.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilledTonalIconButton(onClick = { onToggleLike(song) }) {
                    Icon(
                        imageVector = if (isLiked) FavoriteFill else Favorite,
                        contentDescription = stringResource(R.string.like),
                        tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onPlay(song) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.play))
                }
                FilledTonalButton(
                    onClick = { onPlayNext(song) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = PlaylistInsert,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("下一首")
                }
                FilledTonalIconButton(onClick = onRecognizeAgain) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.continue_recognize)
                    )
                }
            }

            if (extraCandidates.isNotEmpty()) {
                TextButton(
                    onClick = onToggleExtra,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (showExtra) "收起其他候选" else "查看其他 ${extraCandidates.size} 个候选")
                }

                AnimatedVisibility(visible = showExtra) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider()
                        extraCandidates.forEach { other ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onPlay(other.song) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = other.song.al.picUrl.toCoverImageUrl(CoverImageSize.LIST),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = other.song.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = other.song.ar.joinToString(" / ") { it.name },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognizeHistoryRow(
    entry: RecognizeHistoryEntry,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = entry.song.al.picUrl.toCoverImageUrl(CoverImageSize.LIST),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.song.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${entry.song.ar.joinToString("/") { it.name }} · ${formatTimestamp(entry.timestamp)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.remove)
                )
            }
        }
    }
}
