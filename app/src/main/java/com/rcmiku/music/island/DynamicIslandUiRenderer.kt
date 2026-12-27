package com.rcmiku.music.island

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.GlobalIslandConfigRules
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.CustomLyricBindingStore
import com.rcmiku.music.data.CustomLyricFontSetState
import com.rcmiku.music.data.CustomLyricFontStore
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.LyricFontSlot
import com.rcmiku.music.data.LyricOffsetStore
import com.rcmiku.music.data.buildMultiFontAnnotatedString
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.removeSongAndAdvance
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.playback.PlayerController
import com.rcmiku.music.recognize.RecognizeCaptureHub
import com.rcmiku.music.recognize.RecognizeUiState
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.utils.BiliLyricMatcher
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.search.SearchApi
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pure JVM-testable helper resolving the active lyric line for the expanded Dynamic Island.
 */
internal fun resolveDynamicIslandLyricLine(
    parsedLyrics: ParsedLyrics,
    positionMs: Long,
    offsetMs: Long
): String {
    val effectivePosMs = (positionMs + offsetMs).coerceAtLeast(0L)
    return when (parsedLyrics) {
        is ParsedLyrics.Karaoke ->
            parsedLyrics.lines.lastOrNull { it.startMs <= effectivePosMs }?.fullText?.trim().orEmpty()
        is ParsedLyrics.PlainLrc ->
            parsedLyrics.lines.lastOrNull { it.time <= effectivePosMs }?.text?.trim().orEmpty()
        ParsedLyrics.Empty -> ""
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransientDynamicIslandContent(
    settings: AppearanceSettings,
    attachGeneration: Int,
    isCardVisible: Boolean,
    forceVisibleNonce: Int,
    belowCutoutTopPx: Int,
    cutoutAnchor: DynamicIslandCutoutGeometry.CutoutAnchor,
    title: String,
    artist: String,
    artworkUri: String?,
    mediaId: String?,
    isPlaying: Boolean,
    isExpanded: Boolean,
    isListeningVisible: Boolean,
    recognizeState: RecognizeUiState,
    isMatchedShowing: Boolean,
    interactionNonce: Int,
    playerProvider: () -> Player?,
    hostActionsProvider: () -> DynamicIslandOverlayController.PlaybackHostActions?,
    onExpand: () -> Unit,
    onInteraction: () -> Unit,
    onDismiss: (fromRecognizeSwipe: Boolean) -> Unit,
    onTransparentGapTap: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val favoriteIds by remember(context) {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(initial = emptyList())
    val biliFavBvids by remember { BiliFavoriteStore.observeBvids(context) }
        .collectAsState(initial = emptySet())
    val floatingLyricEnabled by remember {
        context.dataStore.data.map { it[floatingLyricEnabledKey] ?: false }
    }.collectAsState(initial = false)
    val floatingLyricLocked by remember {
        context.dataStore.data.map { it[floatingLyricLockedKey] ?: false }
    }.collectAsState(initial = false)
    val customLyricFontSet by remember {
        CustomLyricFontStore.observeFontSet(context)
    }.collectAsState(initial = CustomLyricFontSetState())
    val generalLyricFont = remember(customLyricFontSet.general) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.GENERAL_CJK, customLyricFontSet.general)
    }
    val latinLyricFont = remember(customLyricFontSet.latin) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.LATIN_EN, customLyricFontSet.latin)
    }
    val jpKrLyricFont = remember(customLyricFontSet.jpKr) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.JP_KR, customLyricFontSet.jpKr)
    }
    val lyricOffsetsMap by remember {
        LyricOffsetStore.observeAll(context)
    }.collectAsState(initial = emptyMap())
    val currentLyricOffsetMs = mediaId?.let { lyricOffsetsMap[it] } ?: 0L
    val isIntelligence by IntelligenceModeState.active.collectAsState()

    // Guarantee enter animation runs cleanly after first composed frame, with forced fallback.
    var renderedVisible by remember(attachGeneration) { mutableStateOf(false) }
    LaunchedEffect(attachGeneration, isCardVisible, forceVisibleNonce) {
        if (isCardVisible) {
            if (!renderedVisible) {
                if (forceVisibleNonce == 0) {
                    withFrameNanos { }
                }
                renderedVisible = true
            }
        } else {
            renderedVisible = false
        }
    }

    // Symmetric two-layer GPU Enter & Exit animations anchored to hardware DisplayCutout:
    // - Shell expands/contracts smoothly between cutout pill & card with zero clipping at y=0.
    // - Inner content fades in slightly after shell widens & fades out fast before shrink.
    val shellEnterSpring = remember { spring<Float>(dampingRatio = 0.80f, stiffness = 680f) }
    val shellExitTween = remember {
        tween<Float>(
            durationMillis = 185,
            easing = FastOutLinearInEasing
        )
    }
    val cardAlpha by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else 0f,
        animationSpec = if (renderedVisible) {
            tween(durationMillis = 85)
        } else {
            tween(durationMillis = 70, delayMillis = 115, easing = FastOutLinearInEasing)
        },
        label = "islandShellAlpha"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else 0f,
        animationSpec = if (renderedVisible) {
            tween(durationMillis = 130, delayMillis = 60)
        } else {
            tween(durationMillis = 75, easing = FastOutLinearInEasing)
        },
        label = "islandContentAlpha"
    )
    val cardScaleX by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else cutoutAnchor.hiddenScaleX,
        animationSpec = if (renderedVisible) shellEnterSpring else shellExitTween,
        label = "islandScaleX"
    )
    val cardScaleY by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else cutoutAnchor.hiddenScaleY,
        animationSpec = if (renderedVisible) shellEnterSpring else shellExitTween,
        label = "islandScaleY"
    )
    val cardTranslationYPx by animateFloatAsState(
        targetValue = if (renderedVisible) 0f else cutoutAnchor.hiddenTranslationYPx,
        animationSpec = if (renderedVisible) shellEnterSpring else shellExitTween,
        label = "islandTranslateY"
    )
    val topStagePaddingDp = remember(belowCutoutTopPx, density) {
        with(density) { belowCutoutTopPx.toDp() }
    }

    val screenWidthDp = context.resources.configuration.screenWidthDp
    val targetWidth by animateDpAsState(
        targetValue = if (isExpanded) (screenWidthDp * 0.92f).dp else (screenWidthDp * 0.84f).dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 1100f),
        label = "islandWidth"
    )
    val targetCorner by animateDpAsState(
        targetValue = if (isExpanded) 28.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 1100f),
        label = "islandCorner"
    )

    val swipeThresholdPx = remember(density) {
        with(density) { GlobalIslandConfigRules.SWIPE_DISMISS_THRESHOLD_DP.dp.toPx() }
    }
    var accumulatedDragY by remember { mutableFloatStateOf(0f) }

    // Poll position gently ONLY while expanded AND playing (directly reads real ExoPlayer!)
    var positionMs by remember {
        mutableLongStateOf(playerProvider()?.currentPosition?.coerceAtLeast(0L) ?: 0L)
    }
    var durationMs by remember {
        mutableLongStateOf(playerProvider()?.duration?.coerceAtLeast(0L) ?: 0L)
    }
    LaunchedEffect(isExpanded, isPlaying, mediaId) {
        val p = playerProvider() ?: return@LaunchedEffect
        positionMs = p.currentPosition.coerceAtLeast(0L)
        durationMs = p.duration.coerceAtLeast(0L)
        if (!isExpanded || !isPlaying) return@LaunchedEffect
        while (isActive) {
            val active = playerProvider() ?: break
            positionMs = active.currentPosition.coerceAtLeast(0L)
            durationMs = active.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    var parsedLyrics by remember { mutableStateOf<ParsedLyrics>(ParsedLyrics.Empty) }
    LaunchedEffect(isExpanded, mediaId) {
        if (!isExpanded) return@LaunchedEffect
        val id = mediaId ?: run {
            parsedLyrics = ParsedLyrics.Empty
            return@LaunchedEffect
        }
        // IMPORTANT: Snapshot all Player / MediaItem fields on the MAIN thread BEFORE
        // entering Dispatchers.IO. Never touch playerProvider() or ExoPlayer off-main!
        val currentItem = runCatching { playerProvider()?.currentMediaItem }.getOrNull()
        val extras = currentItem?.mediaMetadata?.extras
        val snapshot = IslandLyricTrackSnapshot.from(
            mediaId = id,
            title = title.ifBlank { currentItem?.mediaMetadata?.title?.toString().orEmpty() },
            artist = artist.ifBlank { currentItem?.mediaMetadata?.artist?.toString().orEmpty() },
            filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH),
            contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
                ?: currentItem?.localConfiguration?.uri?.toString(),
            durationMs = (extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L)
                .takeIf { it > 0L } ?: durationMs.coerceAtLeast(0L)
        )
        parsedLyrics = ParsedLyrics.Empty
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val binding = CustomLyricBindingStore.get(context, snapshot.mediaId)
                if (!binding?.customLrcText.isNullOrBlank()) {
                    return@runCatching YrcParser.parse(yrc = null, lrc = binding!!.customLrcText)
                }
                val boundNeteaseId = binding?.neteaseSongId ?: snapshot.onlineSongId
                if (boundNeteaseId != null) {
                    val v1 = PlayerApi.lyricV1(boundNeteaseId).getOrNull()
                    val resp = if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
                        v1
                    } else {
                        PlayerApi.songLyric(boundNeteaseId).getOrNull() ?: v1
                    }
                    return@runCatching if (resp != null) {
                        YrcParser.parse(
                            yrc = resp.yrc?.lyric,
                            ytlrc = resp.ytlrc?.lyric,
                            yromalrc = resp.yromalrc?.lyric,
                            lrc = resp.lrc?.lyric,
                            tlyric = resp.tlyric?.lyric,
                            romalrc = resp.romalrc?.lyric
                        )
                    } else ParsedLyrics.Empty
                }
                when (snapshot.sourceKind) {
                    IslandLyricSourceKind.LOCAL -> {
                        val localText = LocalAudioScanner.loadLocalLyric(
                            context = context,
                            filePath = snapshot.filePath,
                            contentUri = snapshot.contentUri
                        )
                        if (!localText.isNullOrBlank()) {
                            YrcParser.parse(yrc = null, lrc = localText)
                        } else ParsedLyrics.Empty
                    }
                    IslandLyricSourceKind.BILIBILI -> {
                        val query = BiliLyricMatcher.cleanSearchQuery(snapshot.title, snapshot.artist)
                        if (query.isBlank()) return@runCatching ParsedLyrics.Empty
                        val candidates = SearchApi.search(0, 10, query, SearchType.Song)
                            .getOrNull()?.data?.resources.orEmpty().mapNotNull { it.song }
                        val best = BiliLyricMatcher.pickBestSongMatch(
                            cleanedTitle = BiliLyricMatcher.cleanTitle(snapshot.title).ifBlank { query },
                            rawAuthor = snapshot.artist,
                            targetDurationSec = (snapshot.durationMs / 1000L).toInt().coerceAtLeast(0),
                            candidates = candidates
                        ) ?: return@runCatching ParsedLyrics.Empty
                        val v1 = PlayerApi.lyricV1(best.id).getOrNull()
                        val resp = if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
                            v1
                        } else {
                            PlayerApi.songLyric(best.id).getOrNull() ?: v1
                        }
                        if (resp != null) {
                            YrcParser.parse(
                                yrc = resp.yrc?.lyric,
                                ytlrc = resp.ytlrc?.lyric,
                                yromalrc = resp.yromalrc?.lyric,
                                lrc = resp.lrc?.lyric,
                                tlyric = resp.tlyric?.lyric,
                                romalrc = resp.romalrc?.lyric
                            )
                        } else ParsedLyrics.Empty
                    }
                    IslandLyricSourceKind.NETEASE -> ParsedLyrics.Empty
                }
            }.getOrDefault(ParsedLyrics.Empty)
        }
        parsedLyrics = loaded
    }

    val currentLyricLine = remember(parsedLyrics, positionMs, currentLyricOffsetMs) {
        resolveDynamicIslandLyricLine(parsedLyrics, positionMs, currentLyricOffsetMs)
    }

    val accentColor = Color(settings.wallpaperDominantArgb)
    val rimBrush = remember(accentColor) {
        Brush.linearGradient(
            listOf(
                Color(0x99BFE8FF),
                accentColor.copy(alpha = 0.55f),
                Color(0x44FFFFFF)
            )
        )
    }
    val shape = RoundedCornerShape(targetCorner)
    val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
    val biliRef = BiliMediaId.parseRef(mediaId)
    val biliBvid = biliRef?.bvid
    val isLiked = when {
        biliRef != null -> BiliMediaId.favoriteKey(biliRef.bvid, biliRef.cid) in biliFavBvids
        onlineId != null -> favoriteIds.contains(onlineId)
        else -> false
    }
    val matchedCandidate = (recognizeState as? RecognizeUiState.Matched)?.candidates?.firstOrNull()

    val performDislike: () -> Unit = {
        val p = playerProvider()
        val idStr = mediaId ?: onlineId?.toString()
        if (onlineId != null && idStr != null) {
            val song = p?.currentMediaItem?.mediaMetadata?.extras
                ?.getString("song")
                ?.let { runCatching { json.decodeFromString<Song>(it) }.getOrNull() }
                ?: Song(
                    id = onlineId,
                    name = title,
                    ar = listOf(Artist(name = artist))
                )
            val actions = hostActionsProvider()
            if (actions != null) {
                actions.dislikeCurrentTrack(song, idStr)
            } else if (p != null) {
                scope.launch {
                    DislikedTrackRepository.dislikeSong(
                        context = context,
                        song = song,
                        isIntelligenceOrFm = isIntelligence
                    )
                    p.removeSongAndAdvance(idStr)
                }
            }
            onInteraction()
        }
    }

    val performToggleLike: () -> Unit = {
        if (biliBvid != null) {
            PlayerController.controller?.sendCustomCommand(
                MediaSessionConstants.CommandToggleLike,
                Bundle.EMPTY
            )
            onInteraction()
        } else if (onlineId != null) {
            val actions = hostActionsProvider()
            if (actions != null) {
                actions.toggleLike(onlineId, isLiked)
            } else {
                PlayerController.controller?.sendCustomCommand(
                    MediaSessionConstants.CommandToggleLike,
                    Bundle.EMPTY
                )
            }
            onInteraction()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isExpanded) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTransparentGapTap
                    )
                } else {
                    Modifier
                }
            )
            .padding(top = topStagePaddingDp),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .width(targetWidth)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(cutoutAnchor.pivotFractionX, 0f)
                    alpha = cardAlpha
                    scaleX = cardScaleX
                    scaleY = cardScaleY
                    translationY = cardTranslationYPx
                }
                .clip(shape)
                .background(Color(0xF507090F))
                .border(1.dp, rimBrush, shape)
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 1100f)
                )
                .pointerInput(isListeningVisible) {
                    detectVerticalDragGestures(
                        onDragStart = { accumulatedDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount < 0f) {
                                accumulatedDragY += -dragAmount
                            }
                        },
                        onDragEnd = {
                            if (accumulatedDragY >= swipeThresholdPx) {
                                onDismiss(isListeningVisible)
                            }
                            accumulatedDragY = 0f
                        },
                        onDragCancel = { accumulatedDragY = 0f }
                    )
                }
                .clickable(
                    enabled = isExpanded || (!isListeningVisible && !isMatchedShowing),
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (!isExpanded && !isListeningVisible && !isMatchedShowing) {
                        onExpand()
                    }
                }
                .padding(horizontal = 14.dp, vertical = if (isExpanded) 14.dp else 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentAlpha }
            ) {
                when {
                    isMatchedShowing && matchedCandidate != null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = matchedCandidate.song.al.picUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = matchedCandidate.song.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "识曲命中 · ${matchedCandidate.song.ar.joinToString("/") { it.name }}",
                                    color = Color(0xFF7CD4FF),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "播放",
                                color = Color(0xFF07090F),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF7CD4FF))
                                    .clickable {
                                        playerProvider()?.addSong(matchedCandidate.song)
                                        RecognizeCaptureHub.reset()
                                        onDismiss(false)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    isListeningVisible && recognizeState is RecognizeUiState.Listening -> {
                        val sec = recognizeState.elapsedSeconds.toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = GraphicEq,
                                contentDescription = null,
                                tint = Color(0xFF7CD4FF),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "正在听歌识曲 · ${sec}s",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "查看",
                                color = Color(0xFF7CD4FF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable(onClick = onOpenApp)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            IconButton(
                                onClick = { onDismiss(true) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "收起",
                                    tint = Color(0xFFD6E0EA),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    isExpanded -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AsyncImage(
                                    model = artworkUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClick = onOpenApp)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(onClick = onOpenApp)
                                ) {
                                    Text(
                                        text = title.ifBlank { "Snowflake" },
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isIntelligence) "心动模式 · $artist" else artist,
                                        color = Color(0xFFB8C7D9),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (currentLyricLine.isNotBlank()) {
                                        val styledLine = remember(currentLyricLine, generalLyricFont, latinLyricFont, jpKrLyricFont) {
                                            buildMultiFontAnnotatedString(
                                                text = currentLyricLine,
                                                generalFont = generalLyricFont,
                                                latinFont = latinLyricFont,
                                                jpKrFont = jpKrLyricFont
                                            )
                                        }
                                        androidx.compose.runtime.key(currentLyricLine) {
                                            Text(
                                                text = styledLine,
                                                color = Color(0xFF7CD4FF),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .basicMarquee(
                                                        iterations = Int.MAX_VALUE,
                                                        initialDelayMillis = 800,
                                                        velocity = 36.dp
                                                    )
                                            )
                                        }
                                    }
                                }
                                if (onlineId != null) {
                                    IconButton(
                                        onClick = performDislike,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = HeartBroken,
                                            contentDescription = "不感兴趣",
                                            tint = Color(0xFFFFB4C2),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                if (onlineId != null || biliBvid != null) {
                                    IconButton(
                                        onClick = performToggleLike,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isLiked) FavoriteFill else Favorite,
                                            contentDescription = "喜欢",
                                            tint = if (isLiked) Color(0xFFFF6B8B) else Color(0xFFD6E0EA),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        floatingLyricEnabled && floatingLyricLocked -> Color(0xFFFFB74D).copy(alpha = 0.28f)
                                        floatingLyricEnabled -> Color(0xFF7CD4FF).copy(alpha = 0.30f)
                                        else -> Color.White.copy(alpha = 0.14f)
                                    },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            onClick = {
                                                if (floatingLyricEnabled && floatingLyricLocked) {
                                                    FloatingLyricOverlayController.unlockFromUser(context)
                                                } else {
                                                    FloatingLyricOverlayController.toggleFromUser(context)
                                                }
                                                onInteraction()
                                            },
                                            onLongClick = {
                                                if (floatingLyricLocked) {
                                                    FloatingLyricOverlayController.unlockFromUser(context)
                                                } else {
                                                    FloatingLyricOverlayController.toggleFromUser(context)
                                                }
                                                onInteraction()
                                            }
                                        )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (floatingLyricEnabled && floatingLyricLocked) "解" else "词",
                                            color = when {
                                                floatingLyricEnabled && floatingLyricLocked -> Color(0xFFFFD180)
                                                floatingLyricEnabled -> Color(0xFF8FD9FF)
                                                else -> Color(0xFFD6E0EA)
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            val ratio = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.5.dp)
                            ) {
                                val r = CornerRadius(size.height / 2f, size.height / 2f)
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    cornerRadius = r
                                )
                                drawRoundRect(
                                    color = Color(0xFF7CD4FF),
                                    size = Size(size.width * ratio, size.height),
                                    cornerRadius = r
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    playerProvider()?.seekToPrevious()
                                    onInteraction()
                                }) {
                                    Icon(SkipPreviousFill, contentDescription = null, tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        val p = playerProvider() ?: return@IconButton
                                        if (p.isPlaying) p.pause() else p.play()
                                        onInteraction()
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) PauseFill else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    playerProvider()?.seekToNext()
                                    onInteraction()
                                }) {
                                    Icon(SkipNextFill, contentDescription = null, tint = Color.White)
                                }
                            }
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = artworkUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title.ifBlank { "Snowflake" },
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (artist.isNotBlank()) {
                                    Text(
                                        text = artist,
                                        color = Color(0xFFB8C7D9),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (onlineId != null) {
                                IconButton(
                                    onClick = performDislike,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                ) {
                                    Icon(
                                        imageVector = HeartBroken,
                                        contentDescription = "不感兴趣",
                                        tint = Color(0xFFFFB4C2),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
