package com.rcmiku.music.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.data.CustomLyricFontSetState
import com.rcmiku.music.data.CustomLyricFontStore
import com.rcmiku.music.data.LyricFontSlot
import com.rcmiku.music.data.buildMultiFontAnnotatedString
import com.rcmiku.music.ui.glass.LocalUiStyleMode

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseInOutBack
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import com.rcmiku.music.constants.MediaItemHeight
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.constants.lyricFontScaleKey
import com.rcmiku.music.constants.showLyricRomajiKey
import com.rcmiku.music.constants.showLyricTranslationKey
import com.rcmiku.music.data.LibraryPlaylistRules
import com.rcmiku.music.data.LyricOffsetStore
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.map
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.SnowflakeSlider
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.utils.BiliLyricMatcher
import com.rcmiku.music.utils.LrcLineEx
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcLine
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.LyricEmptyUiState
import com.rcmiku.music.viewModel.LyricEmptyUiStatePolicy
import com.rcmiku.music.viewModel.LyricViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure helper aligning lyric tap-to-seek with the active per-track lyric offset.
 * Display computes `effective = position + offset`, so tapping a line at `lineTimeMs`
 * must seek back to `(lineTimeMs - offsetMs).coerceAtLeast(0L)`.
 */
fun computeLyricSeekPositionMs(lineTimeMs: Long, offsetMs: Long): Long =
    (lineTimeMs - offsetMs).coerceAtLeast(0L)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Lyric(
    position: Long,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    mediaMetadata: MediaMetadata,
    onBackPressed: () -> Unit = {},
    lyricViewModel: LyricViewModel = hiltViewModel()
) {
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val currentMediaItem = playerState?.currentMediaItem
    val currentMediaId = currentMediaItem?.mediaId
    val isPlaying = playerState?.isPlaying == true
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val lyric by lyricViewModel.lyric.collectAsState()
    val isLyricLoading by lyricViewModel.isLoading.collectAsState()
    val matchedLabel by lyricViewModel.matchedLabel.collectAsState()
    val searchCandidates by lyricViewModel.searchCandidates.collectAsState()
    val isSearchingLyric by lyricViewModel.isSearching.collectAsState()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var showTranslation by rememberPreference(showLyricTranslationKey, true)
    var showRomaji by rememberPreference(showLyricRomajiKey, false)
    var lyricFontScale by rememberPreference(lyricFontScaleKey, 1.0f)
    val lyricOffsets by remember { LyricOffsetStore.observeAll(context) }
        .collectAsState(initial = emptyMap())
    val floatingLyricOn by remember {
        context.dataStore.data.map { it[floatingLyricEnabledKey] ?: false }
    }.collectAsState(initial = false)
    val floatingLyricLocked by remember {
        context.dataStore.data.map { it[floatingLyricLockedKey] ?: false }
    }.collectAsState(initial = false)
    val lyricOffsetMs = currentMediaId?.let { lyricOffsets[it] } ?: 0L
    val customFontSet by remember { CustomLyricFontStore.observeFontSet(context) }
        .collectAsState(initial = CustomLyricFontSetState())
    val generalFontFamily = remember(customFontSet.general) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.GENERAL_CJK, customFontSet.general)
    }
    val latinFontFamily = remember(customFontSet.latin) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.LATIN_EN, customFontSet.latin)
    }
    val jpKrFontFamily = remember(customFontSet.jpKr) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.JP_KR, customFontSet.jpKr)
    }
    var pendingFontSlot by remember { mutableStateOf(LyricFontSlot.GENERAL_CJK) }
    var showFontSheet by remember { mutableStateOf(false) }
    val importFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val slot = pendingFontSlot
        coroutineScope.launch {
            CustomLyricFontStore.importFromUri(context, uri, slot)
                .onSuccess { state ->
                    Toast.makeText(context, "已导入「${slot.label}」字体：${state.displayName}", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "导入字体失败", Toast.LENGTH_SHORT).show()
                }
        }
    }
    var showTunePanel by remember { mutableStateOf(false) }
    var showLyricSearchSheet by remember { mutableStateOf(false) }
    val isBiliTrack = BiliMediaId.isBili(currentMediaId)
    val isLocalTrack = LocalMediaId.isLocal(currentMediaId)
    val importLrcLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val id = currentMediaId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        lyricViewModel.importLocalLrcUri(id, uri) { ok ->
            Toast.makeText(
                context,
                if (ok) "已导入本地歌词文件" else "歌词文件读取失败或为空",
                Toast.LENGTH_SHORT
            ).show()
            if (ok) showLyricSearchSheet = false
        }
    }

    val parsedLyrics = remember(lyric) {
        if (lyric == null) {
            ParsedLyrics.Empty
        } else {
            YrcParser.parse(
                yrc = lyric?.yrc?.lyric,
                ytlrc = lyric?.ytlrc?.lyric,
                yromalrc = lyric?.yromalrc?.lyric,
                lrc = lyric?.lrc?.lyric,
                tlyric = lyric?.tlyric?.lyric,
                romalrc = lyric?.romalrc?.lyric
            )
        }
    }

    var loadingElapsedMs by remember(currentMediaId) { mutableLongStateOf(0L) }
    LaunchedEffect(currentMediaId, isLyricLoading, parsedLyrics) {
        if (parsedLyrics !is ParsedLyrics.Empty || !isLyricLoading) return@LaunchedEffect
        loadingElapsedMs = 0L
        delay(LyricEmptyUiStatePolicy.BLANK_WINDOW_MS)
        loadingElapsedMs = LyricEmptyUiStatePolicy.BLANK_WINDOW_MS
        delay(LyricEmptyUiStatePolicy.LOADING_TIMEOUT_MS - LyricEmptyUiStatePolicy.BLANK_WINDOW_MS)
        loadingElapsedMs = LyricEmptyUiStatePolicy.LOADING_TIMEOUT_MS
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    var autoScrollEnabled by remember { mutableStateOf(true) }
    LaunchedEffect(lyricOffsetMs) {
        autoScrollEnabled = true
    }
    var smoothPositionMs by remember(currentMediaId) { mutableLongStateOf(position) }
    val effectiveLyricPositionMs = (smoothPositionMs + lyricOffsetMs).coerceAtLeast(0L)

    LaunchedEffect(playerState, isPlaying, currentMediaId) {
        val player = playerState?.player
        val basePos = player?.currentPosition ?: position
        val baseElapsed = SystemClock.elapsedRealtime()
        smoothPositionMs = basePos

        if (!isPlaying) return@LaunchedEffect

        var anchorPos = basePos
        var anchorElapsed = baseElapsed
        var lastSyncElapsed = baseElapsed

        while (true) {
            withFrameNanos {
                val now = SystemClock.elapsedRealtime()
                if (player != null && now - lastSyncElapsed >= 600L) {
                    val livePos = player.currentPosition
                    val predicted = anchorPos + (now - anchorElapsed)
                    if (kotlin.math.abs(livePos - predicted) > 120L) {
                        anchorPos = livePos
                        anchorElapsed = now
                    }
                    lastSyncElapsed = now
                }
                smoothPositionMs = anchorPos + (now - anchorElapsed)
            }
        }
    }

    LaunchedEffect(position, isPlaying) {
        if (!isPlaying) {
            smoothPositionMs = position
        }
    }

    // 3-second manual browse protection window driven ONLY by real user finger drags
    // (never cancelled by our own programmatic animateScrollBy / animateScrollToItem).
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            autoScrollEnabled = false
        } else if (!autoScrollEnabled) {
            delay(LibraryPlaylistRules.LYRIC_MANUAL_SCROLL_HOLD_MS)
            autoScrollEnabled = true
        }
    }

    LaunchedEffect(currentMediaId) {
        currentIndex = 0
        autoScrollEnabled = true
        if (currentMediaId.isNullOrBlank()) {
            lyricViewModel.clear()
        } else if (LocalMediaId.isLocal(currentMediaId)) {
            val extras = currentMediaItem.mediaMetadata.extras
            lyricViewModel.fetchLocalLyric(
                mediaId = currentMediaId,
                filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH),
                contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
                    ?: currentMediaItem.localConfiguration?.uri?.toString()
            )
        } else if (BiliMediaId.isBili(currentMediaId)) {
            val extras = currentMediaItem.mediaMetadata.extras
            val durationSec = ((extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L) / 1000L)
                .toInt().coerceAtLeast(0)
            lyricViewModel.fetchBiliLyric(
                mediaId = currentMediaId,
                rawTitle = mediaMetadata.title?.toString().orEmpty(),
                rawAuthor = mediaMetadata.artist?.toString().orEmpty(),
                durationSec = durationSec
            )
        } else {
            val onlineId = LocalMediaId.parseOnlineSongId(currentMediaId)
            if (onlineId != null) {
                lyricViewModel.fetchLyric(onlineId, currentMediaId)
            } else {
                lyricViewModel.clear()
            }
        }
    }

    BackHandler {
        onBackPressed()
    }

    KeepScreenOn()

    val hasTranslation = when (parsedLyrics) {
        is ParsedLyrics.Karaoke -> parsedLyrics.hasTranslation
        is ParsedLyrics.PlainLrc -> parsedLyrics.hasTranslation
        ParsedLyrics.Empty -> false
    }
    val hasRomaji = when (parsedLyrics) {
        is ParsedLyrics.Karaoke -> parsedLyrics.hasRomaji
        is ParsedLyrics.PlainLrc -> parsedLyrics.hasRomaji
        ParsedLyrics.Empty -> false
    }

    val snapToCurrentLine: () -> Unit = {
        autoScrollEnabled = true
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val firstVis = visibleItems.firstOrNull()?.index ?: 0
        val lastVis = visibleItems.lastOrNull()?.index ?: -1
        val plan = LyricScrollMath.computeSnapPlan(
            currentIndex = currentIndex,
            totalItems = listState.layoutInfo.totalItemsCount,
            firstVisibleIndex = firstVis,
            lastVisibleIndex = lastVis
        )
        if (plan != null) {
            val dampedEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
            coroutineScope.launch {
                val directInfo = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == plan.targetIndex }
                if (directInfo != null) {
                    listState.animateScrollBy(
                        directInfo.offset.toFloat(),
                        animationSpec = tween(durationMillis = plan.durationMs, easing = dampedEase)
                    )
                } else {
                    if (plan.preScrollIndex != null) {
                        listState.scrollToItem(plan.preScrollIndex)
                        withFrameNanos { }
                    }
                    val afterVisible = listState.layoutInfo.visibleItemsInfo
                    val targetAfter = afterVisible.firstOrNull { it.index == plan.targetIndex }
                    if (targetAfter != null) {
                        listState.animateScrollBy(
                            targetAfter.offset.toFloat(),
                            animationSpec = tween(durationMillis = plan.durationMs, easing = dampedEase)
                        )
                    } else if (afterVisible.isNotEmpty()) {
                        val avgItemPx = afterVisible.map { it.size }.average().toFloat()
                        val anchor = afterVisible.first()
                        val estDelta = (plan.targetIndex - anchor.index) * avgItemPx + anchor.offset
                        listState.animateScrollBy(
                            estDelta,
                            animationSpec = tween(durationMillis = plan.durationMs, easing = dampedEase)
                        )
                        val settled = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == plan.targetIndex }
                        if (settled != null && kotlin.math.abs(settled.offset) > 2) {
                            listState.animateScrollBy(
                                settled.offset.toFloat(),
                                animationSpec = tween(durationMillis = 180, easing = dampedEase)
                            )
                        }
                    }
                }
            }
        }
    }

    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxHeight(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onBackPressed() }
                ) {
                    AsyncImage(
                        model = rememberCrossfadeImageRequest(mediaMetadata.artworkUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier
                            .size(MediaItemHeight)
                            .clip(MaterialTheme.shapes.small)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(modifier)
                    ) {
                        Text(
                            text = mediaMetadata.title.toString(),
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = mediaMetadata.artist.toString(),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.basicMarquee()
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasTranslation) {
                            LyricTopBarCircleButton(
                                selected = showTranslation,
                                onClick = { showTranslation = !showTranslation },
                                contentDescription = stringResource(R.string.lyric_translation)
                            ) {
                                Text(
                                    text = stringResource(R.string.lyric_translation),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (hasRomaji) {
                            LyricTopBarCircleButton(
                                selected = showRomaji,
                                onClick = { showRomaji = !showRomaji },
                                contentDescription = stringResource(R.string.lyric_romaji)
                            ) {
                                Text(
                                    text = stringResource(R.string.lyric_romaji),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        LyricTopBarCircleButton(
                            selected = floatingLyricOn,
                            onClick = {
                                if (floatingLyricOn && floatingLyricLocked) {
                                    FloatingLyricOverlayController.unlockFromUser(context)
                                } else {
                                    FloatingLyricOverlayController.toggleFromUser(context)
                                }
                            },
                            contentDescription = "桌面悬浮歌词"
                        ) {
                            Text(
                                text = "词",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isBiliTrack || isLocalTrack || parsedLyrics is ParsedLyrics.Empty) {
                            LyricTopBarCircleButton(
                                selected = false,
                                onClick = { showLyricSearchSheet = true },
                                contentDescription = "搜歌词"
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        LyricTopBarCircleButton(
                            selected = showTunePanel,
                            onClick = { showTunePanel = !showTunePanel },
                            contentDescription = "歌词调整"
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (parsedLyrics) {
                        is ParsedLyrics.Karaoke -> {
                            val activeIndex = YrcParser.findActiveKaraokeLineIndex(
                                parsedLyrics.lines,
                                effectiveLyricPositionMs
                            )
                            LaunchedEffect(activeIndex, autoScrollEnabled, parsedLyrics.lines.size) {
                                currentIndex = activeIndex
                                val lastIndex = parsedLyrics.lines.lastIndex
                                if (autoScrollEnabled && activeIndex >= 0 && lastIndex >= 0) {
                                    val targetIndex = (activeIndex - 2).coerceIn(0, lastIndex)
                                    val visibleItem =
                                        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                                    if (visibleItem == null) {
                                        listState.scrollToItem(targetIndex)
                                    } else {
                                        listState.animateScrollBy(
                                            visibleItem.offset.toFloat(),
                                            animationSpec = tween(durationMillis = 480, easing = EaseInOutCubic)
                                        )
                                    }
                                }
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 14.dp,
                                    end = 14.dp,
                                    bottom = 96.dp
                                ),
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(count = parsedLyrics.lines.size) { index ->
                                    val line = parsedLyrics.lines[index]
                                    KaraokeLyricLineItem(
                                        line = line,
                                        isCurrent = index == currentIndex,
                                        positionMs = effectiveLyricPositionMs,
                                        fontScale = lyricFontScale.coerceIn(0.8f, 1.4f),
                                        generalFont = generalFontFamily,
                                        latinFont = latinFontFamily,
                                        jpKrFont = jpKrFontFamily,
                                        showTranslation = showTranslation,
                                        showRomaji = showRomaji,
                                        onClick = {
                                            val targetPos = computeLyricSeekPositionMs(line.startMs, lyricOffsetMs)
                                            mediaController?.seekTo(targetPos)
                                            smoothPositionMs = targetPos
                                            currentIndex = index
                                            autoScrollEnabled = true
                                        },
                                        onLongClick = {
                                            val id = currentMediaId ?: return@KaraokeLyricLineItem
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val playbackPos = mediaController?.currentPosition ?: smoothPositionMs
                                            val newOffset = LyricOffsetStore.computeAlignLineOffsetMs(
                                                lineTimeMs = line.startMs,
                                                playbackPositionMs = playbackPos
                                            )
                                            autoScrollEnabled = true
                                            coroutineScope.launch {
                                                LyricOffsetStore.setOffset(context, id, newOffset)
                                                Toast.makeText(
                                                    context,
                                                    "已对齐到该句（${String.format("%+.1fs", newOffset / 1000f)}）",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        is ParsedLyrics.PlainLrc -> {
                            val activeIndex = YrcParser.findActivePlainLineIndex(
                                parsedLyrics.lines,
                                effectiveLyricPositionMs
                            )
                            LaunchedEffect(activeIndex, autoScrollEnabled, parsedLyrics.lines.size) {
                                currentIndex = activeIndex
                                val lastIndex = parsedLyrics.lines.lastIndex
                                if (autoScrollEnabled && activeIndex >= 0 && lastIndex >= 0) {
                                    val targetIndex = (activeIndex - 2).coerceIn(0, lastIndex)
                                    val visibleItem =
                                        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                                    if (visibleItem == null) {
                                        listState.scrollToItem(targetIndex)
                                    } else {
                                        listState.animateScrollBy(
                                            visibleItem.offset.toFloat(),
                                            animationSpec = tween(durationMillis = 480, easing = EaseInOutCubic)
                                        )
                                    }
                                }
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 14.dp,
                                    end = 14.dp,
                                    bottom = 96.dp
                                ),
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(count = parsedLyrics.lines.size) { index ->
                                    val line = parsedLyrics.lines[index]
                                    PlainLyricLineItem(
                                        line = line,
                                        nextLineTime = parsedLyrics.lines.getOrNull(index + 1)?.time,
                                        isCurrent = index == currentIndex,
                                        fontScale = lyricFontScale.coerceIn(0.8f, 1.4f),
                                        generalFont = generalFontFamily,
                                        latinFont = latinFontFamily,
                                        jpKrFont = jpKrFontFamily,
                                        showTranslation = showTranslation,
                                        showRomaji = showRomaji,
                                        onClick = {
                                            val targetPos = computeLyricSeekPositionMs(line.time, lyricOffsetMs)
                                            mediaController?.seekTo(targetPos)
                                            smoothPositionMs = targetPos
                                            currentIndex = index
                                            autoScrollEnabled = true
                                        },
                                        onLongClick = {
                                            val id = currentMediaId ?: return@PlainLyricLineItem
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val playbackPos = mediaController?.currentPosition ?: smoothPositionMs
                                            val newOffset = LyricOffsetStore.computeAlignLineOffsetMs(
                                                lineTimeMs = line.time,
                                                playbackPositionMs = playbackPos
                                            )
                                            autoScrollEnabled = true
                                            coroutineScope.launch {
                                                LyricOffsetStore.setOffset(context, id, newOffset)
                                                Toast.makeText(
                                                    context,
                                                    "已对齐到该句（${String.format("%+.1fs", newOffset / 1000f)}）",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        ParsedLyrics.Empty -> {
                            val emptyState = LyricEmptyUiStatePolicy.resolve(
                                isLoading = isLyricLoading,
                                elapsedMs = loadingElapsedMs,
                                hasLyrics = false
                            )
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = emptyState,
                                    transitionSpec = {
                                        fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                                    },
                                    label = "lyricEmptyState"
                                ) { state ->
                                    when (state) {
                                        LyricEmptyUiState.HIDDEN,
                                        LyricEmptyUiState.BLANK_LOADING -> {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }

                                        LyricEmptyUiState.LOADING_HINT -> {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "正在加载歌词…",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                                )
                                            }
                                        }

                                        LyricEmptyUiState.EMPTY -> {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.lyric_empty),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (!currentMediaId.isNullOrBlank()) {
                                                        SnowflakeSecondaryButton(onClick = { showLyricSearchSheet = true }) {
                                                            Text("匹配歌词 / 导入 .lrc")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Return-to-current-line pill shown while browsing lyrics manually
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !autoScrollEnabled && parsedLyrics !is ParsedLyrics.Empty && !showTunePanel,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(150)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 78.dp)
                    ) {
                        SnowflakeGlassSurface(
                            shape = CircleShape,
                            opacityOverride = 0.44f,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = snapToCurrentLine)
                        ) {
                            Text(
                                text = "回到当前",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // Compact solid lyric adjustment bar (font scale + per-track +/-0.5s offset)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showTunePanel,
                        enter = slideInVertically(tween(200)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 76.dp)
                    ) {
                        SnowflakeGlassSurface(
                            shape = RoundedCornerShape(22.dp),
                            opacityOverride = 0.46f,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "歌词字号",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        text = "${String.format("%.1f", lyricFontScale.coerceIn(0.8f, 1.4f))}×",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                SnowflakeSlider(
                                    value = lyricFontScale.coerceIn(0.8f, 1.4f),
                                    onValueChange = { lyricFontScale = it.coerceIn(0.8f, 1.4f) },
                                    valueRange = 0.8f..1.4f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val formattedOffset = String.format("%+.1fs", lyricOffsetMs / 1000f)
                                    Text(
                                        text = "时间校准：$formattedOffset",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        TextButton(
                                            enabled = !currentMediaId.isNullOrBlank(),
                                            onClick = {
                                                val id = currentMediaId ?: return@TextButton
                                                autoScrollEnabled = true
                                                coroutineScope.launch {
                                                    LyricOffsetStore.adjustOffset(
                                                        context,
                                                        id,
                                                        -LyricOffsetStore.STEP_MS
                                                    )
                                                }
                                            }
                                        ) { Text("-0.5s") }
                                        TextButton(
                                            enabled = !currentMediaId.isNullOrBlank() && lyricOffsetMs != 0L,
                                            onClick = {
                                                val id = currentMediaId ?: return@TextButton
                                                autoScrollEnabled = true
                                                coroutineScope.launch {
                                                    LyricOffsetStore.setOffset(context, id, 0L)
                                                }
                                            }
                                        ) { Text("重置") }
                                        TextButton(
                                            enabled = !currentMediaId.isNullOrBlank(),
                                            onClick = {
                                                val id = currentMediaId ?: return@TextButton
                                                autoScrollEnabled = true
                                                coroutineScope.launch {
                                                    LyricOffsetStore.adjustOffset(
                                                        context,
                                                        id,
                                                        LyricOffsetStore.STEP_MS
                                                    )
                                                }
                                            }
                                        ) { Text("+0.5s") }
                                    }
                                }
                                Text(
                                    text = "小技巧：长按任意歌词行，可一键将该句对齐到当前播放进度",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { showFontSheet = true }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "歌词字体",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            text = if (customFontSet.anyCustom) {
                                                "已配 ${customFontSet.configuredCount} 项（中/英/日韩独立）"
                                            } else {
                                                "系统默认字体（支持中/英/日韩分槽位）"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(onClick = { showFontSheet = true }) {
                                        Text("管理")
                                    }
                                }
                            }
                        }
                    }

                    // Solid high-contrast playback capsule matching the Player control pod
                    SnowflakeGlassSurface(
                        shape = CircleShape,
                        opacityOverride = 0.44f,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            IconButton(onClick = { mediaController?.seekToPrevious() }) {
                                Icon(
                                    imageVector = SkipPreviousFill,
                                    contentDescription = "上一首",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isPlaying) mediaController?.pause() else mediaController?.play()
                                }
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) PauseFill else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "暂停" else "播放",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            IconButton(onClick = { mediaController?.seekToNext() }) {
                                Icon(
                                    imageVector = SkipNextFill,
                                    contentDescription = "下一首",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLyricSearchSheet && !currentMediaId.isNullOrBlank()) {
        val defaultQuery = remember(currentMediaId, mediaMetadata.title, mediaMetadata.artist) {
            BiliLyricMatcher.cleanSearchQuery(
                rawTitle = mediaMetadata.title?.toString().orEmpty(),
                rawAuthor = mediaMetadata.artist?.toString().orEmpty()
            ).ifBlank { mediaMetadata.title?.toString().orEmpty() }
        }
        var lyricQuery by remember(currentMediaId) { mutableStateOf(defaultQuery) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        LaunchedEffect(showLyricSearchSheet, currentMediaId) {
            if (lyricQuery.isNotBlank()) {
                lyricViewModel.searchLyricCandidates(lyricQuery)
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showLyricSearchSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "匹配歌词",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (!matchedLabel.isNullOrBlank()) {
                    Text(
                        text = matchedLabel.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = lyricQuery,
                        onValueChange = { lyricQuery = it },
                        placeholder = { Text("输入歌名或歌手搜索歌词") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    SnowflakeSecondaryButton(onClick = { lyricViewModel.searchLyricCandidates(lyricQuery) }) {
                        Text("搜索")
                    }
                }
                if (isSearchingLyric) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp))
                    }
                } else if (searchCandidates.isNotEmpty()) {
                    searchCandidates.forEach { song ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    lyricViewModel.bindNeteaseCandidate(currentMediaId, song)
                                    Toast.makeText(context, "已绑定歌词：${song.name}", Toast.LENGTH_SHORT).show()
                                    showLyricSearchSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = song.ar.joinToString(" / ") { it.name },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "%02d:%02d".format(
                                        (song.dt / 1000L) / 60L,
                                        (song.dt / 1000L) % 60L
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SnowflakeSecondaryButton(
                        onClick = { importLrcLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("导入本地 .lrc")
                    }
                    TextButton(
                        onClick = {
                            val extras = currentMediaItem?.mediaMetadata?.extras
                            lyricViewModel.clearBindingAndReload(
                                mediaId = currentMediaId,
                                isBili = isBiliTrack,
                                isLocal = isLocalTrack,
                                onlineId = LocalMediaId.parseOnlineSongId(currentMediaId),
                                rawTitle = mediaMetadata.title?.toString().orEmpty(),
                                rawAuthor = mediaMetadata.artist?.toString().orEmpty(),
                                durationSec = ((extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L) / 1000L)
                                    .toInt().coerceAtLeast(0),
                                filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH),
                                contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
                                    ?: currentMediaItem?.localConfiguration?.uri?.toString()
                            )
                            Toast.makeText(context, "已清除自定义歌词绑定", Toast.LENGTH_SHORT).show()
                            showLyricSearchSheet = false
                        }
                    ) {
                        Text("清除绑定")
                    }
                }
            }
        }
    }

    if (showFontSheet) {
        ModalBottomSheet(onDismissRequest = { showFontSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "自定义歌词字体（分语种）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "支持 .ttf / .otf / .ttc（单文件 ≤ 30 MB），实时生效并同步至悬浮歌词与灵动岛",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LyricFontSlot.entries.forEach { slot ->
                    val slotState = customFontSet.slotState(slot)
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = slot.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (slotState.isCustom) slotState.displayName else slot.hint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    pendingFontSlot = slot
                                    importFontLauncher.launch(CustomLyricFontStore.SAF_MIME_TYPES)
                                }) {
                                    Text(if (slotState.isCustom) "更换" else "导入")
                                }
                                if (slotState.isCustom) {
                                    TextButton(onClick = {
                                        coroutineScope.launch {
                                            CustomLyricFontStore.clear(context, slot)
                                            Toast.makeText(context, "已恢复「${slot.label}」默认字体", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Text("恢复") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun KaraokeLyricLineItem(
    line: YrcLine,
    isCurrent: Boolean,
    positionMs: Long,
    fontScale: Float,
    generalFont: androidx.compose.ui.text.font.FontFamily?,
    latinFont: androidx.compose.ui.text.font.FontFamily?,
    jpKrFont: androidx.compose.ui.text.font.FontFamily?,
    showTranslation: Boolean,
    showRomaji: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isCurrent) 1.04f else 0.96f,
        animationSpec = tween(durationMillis = 260, easing = EaseInOutCubic),
        label = "lyricScale"
    )
    val lineAlpha by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0.42f,
        animationSpec = tween(durationMillis = 260, easing = EaseInOutCubic),
        label = "lyricAlpha"
    )
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val hasWordJpOrKr = remember(line.fullText, jpKrFont) {
        jpKrFont != null && line.fullText.any {
            com.rcmiku.music.data.LyricScriptFontResolver.isJapaneseKana(it) ||
                com.rcmiku.music.data.LyricScriptFontResolver.isKoreanHangul(it)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = lineAlpha
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (showRomaji && !line.romaji.isNullOrBlank()) {
            val styledRomaji = remember(line.romaji, generalFont, latinFont, jpKrFont) {
                buildMultiFontAnnotatedString(
                    text = line.romaji,
                    generalFont = generalFont,
                    latinFont = latinFont,
                    jpKrFont = jpKrFont,
                    preferLatinForLine = true
                )
            }
            Text(
                text = styledRomaji,
                fontSize = (13f * fontScale).sp,
                color = if (isCurrent) activeColor.copy(alpha = 0.85f) else inactiveColor,
                lineHeight = 1.25.em
            )
        }

        if (isCurrent) {
            FlowRow(
                horizontalArrangement = Arrangement.Start,
                verticalArrangement = Arrangement.Top
            ) {
                line.words.forEach { word ->
                    val progress = YrcParser.wordProgress(word, positionMs)
                    val brush = when {
                        progress >= 1f -> Brush.horizontalGradient(listOf(activeColor, activeColor))
                        progress <= 0f -> Brush.horizontalGradient(
                            listOf(inactiveColor.copy(alpha = 0.65f), inactiveColor.copy(alpha = 0.65f))
                        )
                        else -> {
                            val softEnd = (progress + 0.08f).coerceAtMost(1f)
                            Brush.horizontalGradient(
                                0f to activeColor,
                                progress to activeColor,
                                softEnd to inactiveColor.copy(alpha = 0.65f),
                                1f to inactiveColor.copy(alpha = 0.65f)
                            )
                        }
                    }
                    val wordText = remember(word.text, generalFont, latinFont, jpKrFont, hasWordJpOrKr) {
                        val effectiveJpKr = if (hasWordJpOrKr) jpKrFont else null
                        buildMultiFontAnnotatedString(
                            text = word.text,
                            generalFont = effectiveJpKr ?: generalFont,
                            latinFont = latinFont,
                            jpKrFont = effectiveJpKr
                        )
                    }
                    Text(
                        text = wordText,
                        modifier = Modifier.alignByBaseline(),
                        style = TextStyle(
                            brush = brush,
                            fontSize = (24f * fontScale).sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 1.28.em,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                }
            }
        } else {
            val styledLine = remember(line.fullText, generalFont, latinFont, jpKrFont) {
                buildMultiFontAnnotatedString(
                    text = line.fullText,
                    generalFont = generalFont,
                    latinFont = latinFont,
                    jpKrFont = jpKrFont
                )
            }
            Text(
                text = styledLine,
                color = inactiveColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = (22f * fontScale).sp,
                lineHeight = 1.25.em
            )
        }

        if (showTranslation && !line.translation.isNullOrBlank()) {
            val styledTrans = remember(line.translation, generalFont, latinFont, jpKrFont) {
                buildMultiFontAnnotatedString(
                    text = line.translation,
                    generalFont = generalFont,
                    latinFont = latinFont,
                    jpKrFont = jpKrFont
                )
            }
            Text(
                text = styledTrans,
                fontSize = (15f * fontScale).sp,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else inactiveColor,
                lineHeight = 1.25.em
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlainLyricLineItem(
    line: LrcLineEx,
    nextLineTime: Long?,
    isCurrent: Boolean,
    fontScale: Float,
    generalFont: androidx.compose.ui.text.font.FontFamily?,
    latinFont: androidx.compose.ui.text.font.FontFamily?,
    jpKrFont: androidx.compose.ui.text.font.FontFamily?,
    showTranslation: Boolean,
    showRomaji: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    if (line.text.isEmpty()) {
        Row(modifier = Modifier.padding(horizontal = 12.dp)) {
            if (isCurrent && nextLineTime != null) {
                ThreeDotsAnimation(times = line.time to nextLineTime)
            }
        }
        return
    }

    val scale by animateFloatAsState(
        targetValue = if (isCurrent) 1.04f else 0.96f,
        animationSpec = tween(durationMillis = 260, easing = EaseInOutCubic),
        label = "plainLyricScale"
    )
    val lineAlpha by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0.45f,
        animationSpec = tween(durationMillis = 260, easing = EaseInOutCubic),
        label = "plainLyricAlpha"
    )
    val textColor by animateColorAsState(
        targetValue = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
        animationSpec = tween(durationMillis = 240, easing = EaseInOutCubic),
        label = "plainLyricColor"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = lineAlpha
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (showRomaji && !line.romaji.isNullOrBlank()) {
            val styledRomaji = remember(line.romaji, generalFont, latinFont, jpKrFont) {
                buildMultiFontAnnotatedString(
                    text = line.romaji,
                    generalFont = generalFont,
                    latinFont = latinFont,
                    jpKrFont = jpKrFont,
                    preferLatinForLine = true
                )
            }
            Text(
                text = styledRomaji,
                fontSize = (13f * fontScale).sp,
                color = if (isCurrent) textColor.copy(alpha = 0.85f) else textColor
            )
        }
        val styledMain = remember(line.text, generalFont, latinFont, jpKrFont) {
            buildMultiFontAnnotatedString(
                text = line.text,
                generalFont = generalFont,
                latinFont = latinFont,
                jpKrFont = jpKrFont
            )
        }
        Text(
            text = styledMain,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = (23f * fontScale).sp,
            lineHeight = 1.25.em
        )
        if (showTranslation && !line.translation.isNullOrBlank()) {
            val styledTrans = remember(line.translation, generalFont, latinFont, jpKrFont) {
                buildMultiFontAnnotatedString(
                    text = line.translation,
                    generalFont = generalFont,
                    latinFont = latinFont,
                    jpKrFont = jpKrFont
                )
            }
            Text(
                text = styledTrans,
                fontSize = (15f * fontScale).sp,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else textColor
            )
        }
    }
}

@Composable
private fun LyricTopBarCircleButton(
    selected: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit
) {
    val isGlass = LocalUiStyleMode.current == UiStyleMode.LIQUID_GLASS
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.58f)
    }
    val fgColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (!selected && isGlass) {
        BorderStroke(0.8.dp, Color.White.copy(alpha = 0.36f))
    } else {
        null
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = bgColor,
            contentColor = fgColor,
            border = border,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

@Composable
fun ThreeDotsAnimation(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.primary,
    dotSize: Dp = 10.dp,
    times: Pair<Long, Long>,
) {
    if (times.let { it.second - it.first } < 6000L)
        return

    val duration = times.second - times.first
    val transition = rememberInfiniteTransition(label = "dots")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3000
                1f at 0 using EaseInOutBack
                1.2f at 1500 using EaseInOutBack
                1f at 3000 using EaseInOutBack
            },
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotScale"
    )

    val alphaAnimations = List(3) { index ->
        transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = duration.toInt()
                    val start = index * (duration.toInt() / 3)
                    0.5f at start
                    1.0f at start + duration.toInt() / 6
                },
                repeatMode = RepeatMode.Restart
            ),
            label = "dotAlpha$index"
        )
    }

    Canvas(
        modifier = modifier
            .size(48.dp, 16.dp)
            .scale(scale)
    ) {
        val space = 16.dp.toPx()
        val centerY = size.height / 2
        val baseRadius = dotSize.toPx() / 2

        repeat(3) { i ->
            drawCircle(
                color = dotColor.copy(alpha = alphaAnimations[i].value),
                radius = baseRadius,
                center = Offset(
                    x = size.width / 2 - space + i * space,
                    y = centerY
                )
            )
        }
    }
}
