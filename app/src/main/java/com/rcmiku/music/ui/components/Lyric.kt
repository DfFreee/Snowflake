package com.rcmiku.music.ui.components

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.EaseInOutBack
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.constants.MediaItemHeight
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.showLyricRomajiKey
import com.rcmiku.music.constants.showLyricTranslationKey
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.utils.LrcLineEx
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcLine
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.LyricViewModel
import kotlinx.coroutines.launch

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
    var showTranslation by rememberPreference(showLyricTranslationKey, true)
    var showRomaji by rememberPreference(showLyricRomajiKey, false)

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

    var currentIndex by remember { mutableIntStateOf(0) }
    var autoScrollEnabled by remember { mutableStateOf(true) }

    // Frame-rate smooth interpolated clock anchored to Media3 + elapsedRealtime
    var smoothPositionMs by remember(currentMediaId) { mutableLongStateOf(position) }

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
                // Periodically re-anchor against Media3 to eliminate drift after seeks/buffers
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

    // Immediate snap when external slider/position jumps significantly while paused
    LaunchedEffect(position, isPlaying) {
        if (!isPlaying) {
            smoothPositionMs = position
        }
    }

    LaunchedEffect(currentMediaId) {
        currentIndex = 0
        if (currentMediaId.isNullOrBlank()) {
            lyricViewModel.clear()
        } else if (LocalMediaId.isLocal(currentMediaId)) {
            val extras = currentMediaItem.mediaMetadata.extras
            lyricViewModel.fetchLocalLyric(
                filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH),
                contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
                    ?: currentMediaItem.localConfiguration?.uri?.toString()
            )
        } else {
            val onlineId = LocalMediaId.parseOnlineSongId(currentMediaId)
            if (onlineId != null) {
                lyricViewModel.fetchLyric(onlineId)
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

    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxHeight(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            com.rcmiku.music.ui.glass.SnowflakeBackdropLayer(
                settings = com.rcmiku.music.ui.glass.LocalAppearanceSettings.current.copy(
                    backdropMode = com.rcmiku.music.appearance.BackdropMode.ALBUM_FLOW
                ),
                hazeState = null,
                accentColor = com.rcmiku.music.ui.glass.LocalArtworkAccentColor.current,
                artworkUri = mediaMetadata.artworkUri?.toString(),
                modifier = Modifier.fillMaxSize()
            )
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
                    model = mediaMetadata.artworkUri,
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

                if (hasTranslation || hasRomaji) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hasTranslation) {
                            FilterChip(
                                selected = showTranslation,
                                onClick = { showTranslation = !showTranslation },
                                label = { Text(stringResource(R.string.lyric_translation)) }
                            )
                        }
                        if (hasRomaji) {
                            FilterChip(
                                selected = showRomaji,
                                onClick = { showRomaji = !showRomaji },
                                label = { Text(stringResource(R.string.lyric_romaji)) }
                            )
                        }
                    }
                }
            }

            LaunchedEffect(listState.isScrollInProgress) {
                autoScrollEnabled = !listState.isScrollInProgress
            }

            when (parsedLyrics) {
                is ParsedLyrics.Karaoke -> {
                    val activeIndex = YrcParser.findActiveKaraokeLineIndex(
                        parsedLyrics.lines,
                        smoothPositionMs
                    )
                    LaunchedEffect(activeIndex) {
                        if (activeIndex != currentIndex) {
                            currentIndex = activeIndex
                            if (autoScrollEnabled && activeIndex > 0) {
                                val targetIndex = maxOf(activeIndex - 2, 0)
                                val visibleItem =
                                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                                if (visibleItem == null) {
                                    listState.scrollToItem(targetIndex)
                                } else {
                                    listState.animateScrollBy(
                                        visibleItem.offset.toFloat(),
                                        animationSpec = tween(
                                            durationMillis = 480,
                                            easing = EaseInOutCubic
                                        )
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(count = parsedLyrics.lines.size) { index ->
                            val line = parsedLyrics.lines[index]
                            val isCurrent = index == currentIndex
                            KaraokeLyricLineItem(
                                line = line,
                                isCurrent = isCurrent,
                                positionMs = smoothPositionMs,
                                showTranslation = showTranslation,
                                showRomaji = showRomaji,
                                onClick = {
                                    mediaController?.seekTo(line.startMs)
                                    smoothPositionMs = line.startMs
                                    coroutineScope.launch { currentIndex = index }
                                }
                            )
                        }
                        item {
                            Spacer(Modifier.padding(vertical = 36.dp))
                        }
                    }
                }

                is ParsedLyrics.PlainLrc -> {
                    val activeIndex = YrcParser.findActivePlainLineIndex(
                        parsedLyrics.lines,
                        smoothPositionMs
                    )
                    LaunchedEffect(activeIndex) {
                        if (activeIndex != currentIndex) {
                            currentIndex = activeIndex
                            if (autoScrollEnabled && activeIndex > 0) {
                                val targetIndex = maxOf(activeIndex - 2, 0)
                                val visibleItem =
                                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                                if (visibleItem == null) {
                                    listState.scrollToItem(targetIndex)
                                } else {
                                    listState.animateScrollBy(
                                        visibleItem.offset.toFloat(),
                                        animationSpec = tween(
                                            durationMillis = 480,
                                            easing = EaseInOutCubic
                                        )
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(count = parsedLyrics.lines.size) { index ->
                            val line = parsedLyrics.lines[index]
                            val isCurrent = index == currentIndex
                            PlainLyricLineItem(
                                line = line,
                                nextLineTime = parsedLyrics.lines.getOrNull(index + 1)?.time,
                                isCurrent = isCurrent,
                                showTranslation = showTranslation,
                                showRomaji = showRomaji,
                                onClick = {
                                    mediaController?.seekTo(line.time)
                                    smoothPositionMs = line.time
                                    coroutineScope.launch { currentIndex = index }
                                }
                            )
                        }
                        item {
                            Spacer(Modifier.padding(vertical = 36.dp))
                        }
                    }
                }

                ParsedLyrics.Empty -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.lyric_empty),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KaraokeLyricLineItem(
    line: YrcLine,
    isCurrent: Boolean,
    positionMs: Long,
    showTranslation: Boolean,
    showRomaji: Boolean,
    onClick: () -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = lineAlpha
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
            }
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (showRomaji && !line.romaji.isNullOrBlank()) {
            Text(
                text = line.romaji,
                fontSize = 13.sp,
                color = if (isCurrent) activeColor.copy(alpha = 0.85f) else inactiveColor,
                lineHeight = 1.25.em
            )
        }

        if (isCurrent) {
            FlowRow(
                horizontalArrangement = Arrangement.Start,
                verticalArrangement = Arrangement.Center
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
                    Text(
                        text = word.text,
                        style = TextStyle(
                            brush = brush,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 1.28.em
                        )
                    )
                }
            }
        } else {
            Text(
                text = line.fullText,
                color = inactiveColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 1.25.em
            )
        }

        if (showTranslation && !line.translation.isNullOrBlank()) {
            Text(
                text = line.translation,
                fontSize = 15.sp,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else inactiveColor,
                lineHeight = 1.25.em
            )
        }
    }
}

@Composable
private fun PlainLyricLineItem(
    line: LrcLineEx,
    nextLineTime: Long?,
    isCurrent: Boolean,
    showTranslation: Boolean,
    showRomaji: Boolean,
    onClick: () -> Unit
) {
    if (line.text.isEmpty()) {
        Row(modifier = Modifier.padding(horizontal = 12.dp)) {
            if (isCurrent && nextLineTime != null) {
                ThreeDotsAnimation(times = line.time to nextLineTime)
            }
        }
        return
    }

    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .alpha(if (isCurrent) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (showRomaji && !line.romaji.isNullOrBlank()) {
            Text(
                text = line.romaji,
                fontSize = 13.sp,
                color = if (isCurrent) activeColor.copy(alpha = 0.85f) else inactiveColor
            )
        }
        Text(
            text = line.text,
            color = if (isCurrent) activeColor else inactiveColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (isCurrent) 24.sp else 22.sp,
            lineHeight = 1.25.em
        )
        if (showTranslation && !line.translation.isNullOrBlank()) {
            Text(
                text = line.translation,
                fontSize = 15.sp,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else inactiveColor
            )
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
