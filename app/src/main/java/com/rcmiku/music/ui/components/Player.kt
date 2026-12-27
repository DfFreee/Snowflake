package com.rcmiku.music.ui.components

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.removeSongAndAdvance
import com.rcmiku.music.extensions.toMediaItem
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.BiliAudioFallbackClient
import com.rcmiku.music.playback.BiliCandidate
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.BiliVideoPage
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.playback.PlaybackOrderMode
import com.rcmiku.music.playback.PlaybackOrderPolicy
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.ui.designsystem.SnowflakeSlider
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.Album
import com.rcmiku.music.ui.icons.Artist
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.ChevronDown
import com.rcmiku.music.ui.icons.Cloud
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.RepeatOne
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.ui.icons.SongListAdd
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.ArtistNav
import com.rcmiku.music.utils.getItemShape
import com.rcmiku.music.utils.makeTimeString
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun Player(
    mediaMetadata: MediaMetadata,
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    onBackPressed: () -> Unit = {},
    onClick: () -> Unit = {},
    onContainerClick: () -> Unit = {},
    onPositionUpdate: (Long) -> Unit,
    navController: NavHostController
) {
    BackHandler {
        onBackPressed()
    }

    var sliderPosition by rememberSaveable { mutableStateOf<Long?>(null) }
    val playerState = LocalPlayerState.current
    val mediaController = LocalPlayerController.current.controller
    val isPlaying = playerState?.isPlaying == true
    val repeatMode = playerState?.repeatMode ?: 0
    val shuffleMode = playerState?.shuffleModeEnabled == true
    val orderMode = PlaybackOrderPolicy.fromPlayerState(repeatMode, shuffleMode)
    val orderIcon = when (orderMode) {
        PlaybackOrderMode.LIST_LOOP -> Repeat
        PlaybackOrderMode.SHUFFLE -> Shuffle
        PlaybackOrderMode.REPEAT_ONE -> RepeatOne
    }
    val mediaId = playerState?.currentMediaItem?.mediaId
    val currentExtras = playerState?.currentMediaItem?.mediaMetadata?.extras
    val isLocalTrack = LocalMediaId.isLocal(mediaId)
    val biliRef = BiliMediaId.parseRef(mediaId)
    val biliBvid = biliRef?.bvid
    val biliCid = currentExtras?.getLong(MediaSessionConstants.EXTRA_BILI_CID)?.takeIf { it > 0L }
        ?: biliRef?.cid
    val biliPageIndex = currentExtras?.getInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, 0) ?: 0
    val biliTotalPages = currentExtras?.getInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, 0) ?: 0
    val isBiliTrack = biliBvid != null
    val onlineSongId = LocalMediaId.parseOnlineSongId(mediaId)
    val isIntelligenceMode by IntelligenceModeState.active.collectAsState()
    val currentSong = remember(mediaId) {
        if (isLocalTrack || isBiliTrack) null else {
            playerState?.currentMediaItem?.mediaMetadata?.extras?.getString("song")?.let { raw ->
                runCatching { json.decodeFromString<Song>(raw) }.getOrNull()
            }
        }
    }
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var openPlayerBottomSheet by rememberSaveable { mutableStateOf(false) }
    var openAddToPlaylistSheet by rememberSaveable { mutableStateOf(false) }
    var openSourcePicker by rememberSaveable { mutableStateOf(false) }
    var partPickerCandidate by remember { mutableStateOf<BiliCandidate?>(null) }
    var partPickerPages by remember { mutableStateOf<List<BiliVideoPage>>(emptyList()) }
    var isLoadingBiliParts by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val customSources by remember { CustomAudioSourceStore.observeAll(context) }
        .collectAsState(initial = emptyMap())
    val biliFavBvids by remember { BiliFavoriteStore.observeBvids(context) }
        .collectAsState(initial = emptySet())
    val floatingLyricOn by remember {
        context.dataStore.data.map { it[floatingLyricEnabledKey] ?: false }
    }.collectAsState(initial = false)
    val floatingLyricLocked by remember {
        context.dataStore.data.map { it[floatingLyricLockedKey] ?: false }
    }.collectAsState(initial = false)
    val activeBiliOverride = onlineSongId?.let { customSources[it] }
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val songIds by remember(context) {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(emptyList())
    val isLiked = when {
        biliRef != null -> BiliMediaId.favoriteKey(biliRef.bvid, biliCid) in biliFavBvids
        onlineSongId != null -> songIds.contains(onlineSongId)
        else -> false
    }

    val openBiliPartSwitcher: () -> Unit = {
        val targetBvid = biliBvid
        if (targetBvid != null && !isLoadingBiliParts) {
            isLoadingBiliParts = true
            coroutineScope.launch {
                val pages = BiliAudioFallbackClient.fetchVideoPages(targetBvid).getOrDefault(emptyList())
                isLoadingBiliParts = false
                if (pages.size > 1) {
                    val rawTitle = mediaMetadata.title?.toString().orEmpty()
                    val baseTitle = if (rawTitle.contains(" · ")) rawTitle.substringAfter(" · ") else rawTitle
                    partPickerCandidate = BiliCandidate(
                        bvid = targetBvid,
                        title = baseTitle.ifBlank { targetBvid },
                        author = currentExtras?.getString(MediaSessionConstants.EXTRA_BILI_AUTHOR)
                            ?: mediaMetadata.artist?.toString().orEmpty(),
                        coverUrl = currentExtras?.getString(MediaSessionConstants.EXTRA_BILI_COVER)
                            ?: mediaMetadata.artworkUri?.toString().orEmpty(),
                        durationSec = ((currentExtras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L) / 1000L)
                            .toInt().coerceAtLeast(0),
                        score = 0
                    )
                    partPickerPages = pages
                } else {
                    DislikeFeedbackBus.showMessage("当前视频仅有 1 个分 P")
                }
            }
        }
    }

    val screenHeight = LocalConfiguration.current.screenHeightDp
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val swipeTrackThresholdPx = with(density) { 72.dp.toPx() }

    var verticalDragOffset by remember { mutableFloatStateOf(0f) }
    val animatedDismissY by animateFloatAsState(
        targetValue = verticalDragOffset.coerceAtLeast(0f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f),
        label = "playerDismissY"
    )
    var artDragX by remember { mutableFloatStateOf(0f) }
    val animatedArtX by animateFloatAsState(
        targetValue = artDragX.coerceIn(-220f, 220f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 650f),
        label = "playerArtDragX"
    )
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "playerPlayScale"
    )
    val likeScaleAnim = remember { Animatable(1f) }
    var prevLiked by remember(mediaId) { mutableStateOf(isLiked) }
    LaunchedEffect(isLiked, mediaId) {
        if (isLiked != prevLiked) {
            prevLiked = isLiked
            if (isLiked) {
                likeScaleAnim.snapTo(1.22f)
                likeScaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f)
                )
            } else {
                likeScaleAnim.snapTo(0.88f)
                likeScaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f)
                )
            }
        }
    }
    val likeScale = likeScaleAnim.value
    val orderScaleAnim = remember { Animatable(1f) }
    LaunchedEffect(orderMode) {
        orderScaleAnim.snapTo(1.16f)
        orderScaleAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.58f, stiffness = 680f)
        )
    }
    val orderScale = orderScaleAnim.value

    // Removed root Surface accidental clickable (onContainerClick) and added vertical swipe-down to dismiss.
    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = animatedDismissY
                alpha = (1f - (animatedDismissY / (dismissThresholdPx * 3.5f))).coerceIn(0.65f, 1f)
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragOffset = 0f },
                    onDragCancel = { verticalDragOffset = 0f },
                    onDragEnd = {
                        if (verticalDragOffset >= dismissThresholdPx) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackPressed()
                        }
                        verticalDragOffset = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f || verticalDragOffset > 0f) {
                            verticalDragOffset = (verticalDragOffset + dragAmount).coerceAtLeast(0f)
                        }
                    }
                )
            },
        color = Color.Transparent,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isDark = LocalEffectiveDarkTheme.current
            val subtleChromeBorder = BorderStroke(
                width = 1.dp,
                color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                verticalArrangement = if (screenHeight.dp < 700.dp) Arrangement.spacedBy(8.dp) else Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SnowflakeGlassSurface(
                        shape = CircleShape,
                        opacityOverride = 0.42f,
                        modifier = Modifier.size(40.dp)
                    ) {
                        IconButton(onClick = onBackPressed) {
                            Icon(
                                imageVector = ChevronDown,
                                contentDescription = "收起播放器",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (!isLocalTrack && (onlineSongId != null || isBiliTrack)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isIntelligenceMode && !isBiliTrack) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                                    border = subtleChromeBorder,
                                    shadowElevation = 2.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = FavoriteFill,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "心动",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            val usingBili = isBiliTrack || activeBiliOverride != null
                            if (isBiliTrack && biliTotalPages > 1) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                                    border = subtleChromeBorder,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = openBiliPartSwitcher)
                                ) {
                                    Text(
                                        text = "P${if (biliPageIndex > 0) biliPageIndex else 1}/$biliTotalPages ▾",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (usingBili) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
                                },
                                border = if (usingBili) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                                } else subtleChromeBorder,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { openSourcePicker = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Cloud,
                                        contentDescription = null,
                                        tint = if (usingBili) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = when {
                                            isBiliTrack -> "B站直连 · 换源 ▾"
                                            activeBiliOverride != null -> "B站音频 · 换源 ▾"
                                            else -> "网易云 · 换源 ▾"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (usingBili) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    } else if (isLocalTrack) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                            border = subtleChromeBorder,
                            shadowElevation = 2.dp
                        ) {
                            Text(
                                text = stringResource(R.string.local_track_tag),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (floatingLyricOn) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
                        },
                        border = subtleChromeBorder,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    if (floatingLyricOn && floatingLyricLocked) {
                                        FloatingLyricOverlayController.unlockFromUser(context)
                                    } else {
                                        FloatingLyricOverlayController.toggleFromUser(context)
                                    }
                                },
                                onLongClick = {
                                    if (floatingLyricLocked) {
                                        FloatingLyricOverlayController.unlockFromUser(context)
                                    } else {
                                        FloatingLyricOverlayController.toggleFromUser(context)
                                    }
                                }
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (floatingLyricOn && floatingLyricLocked) "解" else "词",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (floatingLyricOn) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }

                // Album artwork with horizontal swipe-to-skip & smooth crossfade on track change
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 400.dp)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            translationX = animatedArtX * 0.65f
                            rotationZ = (animatedArtX / 220f) * 3.5f
                        }
                        .clip(MaterialTheme.shapes.medium)
                        .pointerInput(mediaController) {
                            detectHorizontalDragGestures(
                                onDragStart = { artDragX = 0f },
                                onDragCancel = { artDragX = 0f },
                                onDragEnd = {
                                    when {
                                        artDragX <= -swipeTrackThresholdPx -> {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            mediaController?.seekToNext()
                                        }
                                        artDragX >= swipeTrackThresholdPx -> {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            mediaController?.seekToPrevious()
                                        }
                                    }
                                    artDragX = 0f
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    artDragX += dragAmount
                                }
                            )
                        }
                        .clickable { onClick() }
                ) {
                    // Shared element modifier sits on stable outer Box outside AnimatedContent
                    // so exiting & entering covers never contend for the same sharedElement key.
                    Box(
                        modifier = imageModifier
                            .fillMaxSize()
                            .clip(MaterialTheme.shapes.medium)
                    ) {
                        AnimatedContent(
                            targetState = mediaMetadata.artworkUri,
                            transitionSpec = {
                                (fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.96f)) togetherWith
                                    (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 1.02f))
                            },
                            label = "playerArtworkTransition"
                        ) { artwork ->
                            AsyncImage(
                                model = rememberCrossfadeImageRequest(artwork, durationMs = 200),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(28.dp),
                    opacityOverride = 0.42f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        verticalArrangement = if (screenHeight.dp < 700.dp) Arrangement.spacedBy(6.dp) else Arrangement.spacedBy(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(headerModifier)
                                ) {
                                    mediaMetadata.title?.let {
                                        Text(
                                            text = it.toString(),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .basicMarquee()
                                                .clickable(enabled = currentSong != null) { openBottomSheet = true }
                                        )
                                    }
                                    mediaMetadata.artist?.let {
                                        Text(
                                            text = it.toString(),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier
                                                .basicMarquee()
                                                .clickable(enabled = currentSong != null) { openBottomSheet = true }
                                        )
                                    }
                                }
                                if (!isLocalTrack) {
                                    var showDislikeChoiceDialog by remember { mutableStateOf(false) }
                                    val primaryArtist = currentSong?.ar?.firstOrNull { it.id > 0L }
                                    val dislikeAction: () -> Unit = {
                                        val target = currentSong ?: onlineSongId?.let { id ->
                                            Song(
                                                id = id,
                                                name = mediaMetadata.title?.toString().orEmpty(),
                                                ar = listOf(Artist(name = mediaMetadata.artist?.toString().orEmpty()))
                                            )
                                        }
                                        if (target != null) {
                                            val targetMediaId = mediaId ?: target.id.toString()
                                            coroutineScope.launch {
                                                DislikedTrackRepository.dislikeSong(
                                                    context = context,
                                                    song = target,
                                                    isIntelligenceOrFm = isIntelligenceMode
                                                )
                                                mediaController?.removeSongAndAdvance(targetMediaId)
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier
                                            .padding(4.dp)
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                onClick = dislikeAction,
                                                onLongClick = {
                                                    if (primaryArtist != null) {
                                                        showDislikeChoiceDialog = true
                                                    } else {
                                                        dislikeAction()
                                                    }
                                                }
                                            )
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = HeartBroken,
                                                contentDescription = stringResource(R.string.dislike),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    if (showDislikeChoiceDialog && primaryArtist != null) {
                                        AlertDialog(
                                            onDismissRequest = { showDislikeChoiceDialog = false },
                                            title = { Text("不想听什么？") },
                                            text = {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text(
                                                        text = "长按碎心可选择仅屏蔽当前歌曲，或将歌手「${primaryArtist.name}」加入屏蔽列表。",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .clickable {
                                                                showDislikeChoiceDialog = false
                                                                dislikeAction()
                                                            }
                                                    ) {
                                                        Text(
                                                            text = "仅屏蔽这首歌",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .clickable {
                                                                showDislikeChoiceDialog = false
                                                                val targetMediaId = mediaId ?: currentSong?.id?.toString()
                                                                coroutineScope.launch {
                                                                    DislikedTrackRepository.dislikeArtist(
                                                                        context = context,
                                                                        artistId = primaryArtist.id,
                                                                        artistName = primaryArtist.name
                                                                    )
                                                                    if (targetMediaId != null) {
                                                                        mediaController?.removeSongAndAdvance(targetMediaId)
                                                                    }
                                                                }
                                                            }
                                                    ) {
                                                        Text(
                                                            text = "屏蔽歌手：${primaryArtist.name}",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                                        )
                                                    }
                                                }
                                            },
                                            confirmButton = {
                                                TextButton(onClick = { showDislikeChoiceDialog = false }) {
                                                    Text("取消")
                                                }
                                            }
                                        )
                                    }
                                    FilledIconButton(
                                        onClick = {
                                            mediaController?.sendCustomCommand(
                                                MediaSessionConstants.CommandToggleLike,
                                                Bundle.EMPTY
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isLiked) FavoriteFill else Favorite,
                                            contentDescription = stringResource(R.string.like),
                                            modifier = Modifier.graphicsLayer {
                                                scaleX = likeScale
                                                scaleY = likeScale
                                            }
                                        )
                                    }
                                }
                                FilledIconButton(onClick = { openPlayerBottomSheet = true }) {
                                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = null)
                                }
                            }

                            if (screenHeight.dp > 700.dp) Spacer(Modifier.height(14.dp))

                            SnowflakeSlider(
                                value = (sliderPosition ?: position).toFloat(),
                                valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                                onValueChange = { sliderPosition = it.toLong() },
                                onValueChangeFinished = {
                                    sliderPosition?.let {
                                        mediaController?.seekTo(it)
                                        onPositionUpdate(it)
                                    }
                                    sliderPosition = null
                                }
                            )

                            Row {
                                Text(
                                    text = makeTimeString(sliderPosition ?: position),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = makeTimeString(duration),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val buttonSize = Modifier.size(48.dp)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceAround,
                            modifier = Modifier
                                .padding(horizontal = 24.dp)
                                .fillMaxWidth()
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val nextMode = PlaybackOrderPolicy.nextMode(orderMode)
                                    val (nextRepeat, nextShuffle) = PlaybackOrderPolicy.toExoState(nextMode)
                                    mediaController?.let { controller ->
                                        controller.repeatMode = nextRepeat
                                        controller.shuffleModeEnabled = nextShuffle
                                    }
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    DislikeFeedbackBus.showMessage(nextMode.label)
                                },
                                modifier = buttonSize
                            ) {
                                Icon(
                                    imageVector = orderIcon,
                                    contentDescription = orderMode.label,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = orderScale
                                        scaleY = orderScale
                                    }
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { mediaController?.seekToPrevious() },
                                modifier = buttonSize
                            ) {
                                Icon(
                                    SkipPreviousFill,
                                    contentDescription = "上一首",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            FilledTonalIconButton(
                                modifier = Modifier
                                    .size(72.dp)
                                    .graphicsLayer {
                                        scaleX = playScale
                                        scaleY = playScale
                                    },
                                onClick = { if (!isPlaying) mediaController?.play() else mediaController?.pause() }
                            ) {
                                AnimatedContent(
                                    targetState = isPlaying,
                                    transitionSpec = {
                                        (scaleIn(tween(150), initialScale = 0.75f) + fadeIn(tween(150))) togetherWith
                                            (scaleOut(tween(120), targetScale = 0.75f) + fadeOut(tween(120)))
                                    },
                                    label = "playerPlayPauseIcon"
                                ) { playing ->
                                    Icon(
                                        if (playing) PauseFill else Icons.Filled.PlayArrow,
                                        modifier = Modifier.size(48.dp),
                                        contentDescription = if (playing) "暂停" else "播放",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            FilledTonalIconButton(
                                onClick = { mediaController?.seekToNext() },
                                modifier = buttonSize
                            ) {
                                Icon(
                                    SkipNextFill,
                                    contentDescription = "下一首",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            FilledTonalIconButton(
                                onClick = onContainerClick,
                                modifier = buttonSize
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = "播放队列",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Lightweight bottom quick-action strip: Lyrics / Add to Playlist
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlayerQuickEntry(
                                icon = AudioLines,
                                label = "歌词",
                                onClick = onClick
                            )
                            if (!isLocalTrack && currentSong != null) {
                                PlayerQuickEntry(
                                    icon = SongListAdd,
                                    label = "加歌单",
                                    onClick = { openAddToPlaylistSheet = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        currentSong?.let {
            ArtistBottomSheet(
                currentSong = it,
                onClick = { artist ->
                    navController.navigate(ArtistNav(artistId = artist.id))
                    onBackPressed()
                },
                onDismiss = { openBottomSheet = false },
                openBottomSheet = openBottomSheet,
                onAlbumClick = { album ->
                    navController.navigate(AlbumNav(albumId = album.id))
                    onBackPressed()
                }
            )
            SongListBottomSheet(
                song = it,
                openBottomSheet = openAddToPlaylistSheet,
                onDismiss = { openAddToPlaylistSheet = false }
            )
        }

        PlayerMenuBottomSheet(
            currentSong = currentSong,
            onDismiss = { openPlayerBottomSheet = false },
            openBottomSheet = openPlayerBottomSheet,
            onOpenArtist = currentSong?.let { { openBottomSheet = true } },
            onOpenAlbum = currentSong?.al?.id?.takeIf { it > 0L }?.let { albumId ->
                {
                    navController.navigate(AlbumNav(albumId = albumId))
                    onBackPressed()
                }
            },
            onSwitchBiliPart = if (isBiliTrack && biliTotalPages > 1) openBiliPartSwitcher else null
        )

        if (!isLocalTrack && (onlineSongId != null || isBiliTrack)) {
            AudioSourcePickerBottomSheet(
                song = currentSong,
                songId = onlineSongId ?: 0L,
                songTitle = currentSong?.name ?: mediaMetadata.title?.toString().orEmpty(),
                artistName = currentSong?.ar?.joinToString(" / ") { it.name }
                    ?: mediaMetadata.artist?.toString().orEmpty(),
                durationMs = currentSong?.dt
                    ?: mediaMetadata.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS)
                    ?: duration.coerceAtLeast(0L),
                activeBiliBvid = biliBvid,
                onPickBiliPage = if (isBiliTrack) { candidate, page, totalPages ->
                    mediaController?.let { controller ->
                        val idx = controller.currentMediaItemIndex
                        if (idx >= 0) {
                            controller.replaceMediaItem(
                                idx,
                                candidate.toMediaItem(page = page, totalPages = totalPages)
                            )
                            controller.seekTo(idx, 0L)
                            controller.prepare()
                            controller.play()
                        }
                    }
                } else null,
                openBottomSheet = openSourcePicker,
                onDismiss = { openSourcePicker = false }
            )
        }

        partPickerCandidate?.let { pickedCandidate ->
            val total = partPickerPages.size
            BiliPartPickerBottomSheet(
                candidate = pickedCandidate,
                pages = partPickerPages,
                openBottomSheet = partPickerPages.isNotEmpty(),
                mode = BiliPartPickerMode.SWITCH_CURRENT,
                activeCid = biliCid,
                favoriteKeys = biliFavBvids,
                onPickPage = { page, pageIdx ->
                    mediaController?.let { controller ->
                        val targetId = BiliMediaId.fromBvidAndCid(pickedCandidate.bvid, page.cid)
                        val existingIdx = (0 until controller.mediaItemCount).indexOfFirst {
                            controller.getMediaItemAt(it).mediaId == targetId
                        }
                        if (existingIdx >= 0) {
                            controller.seekTo(existingIdx, 0L)
                            controller.prepare()
                            controller.play()
                        } else {
                            val items = partPickerPages.map { p ->
                                pickedCandidate.toMediaItem(page = p, totalPages = total)
                            }
                            controller.setMediaItems(items)
                            controller.playMediaAt(pageIdx.coerceIn(0, items.lastIndex))
                        }
                    }
                },
                onToggleFavoritePage = { page ->
                    coroutineScope.launch {
                        val liked = BiliFavoriteStore.toggle(
                            context = context,
                            track = BiliFavoriteTrack(
                                bvid = pickedCandidate.bvid,
                                title = if (total > 1) "P${page.page} ${page.part} · ${pickedCandidate.title}" else pickedCandidate.title,
                                author = pickedCandidate.author,
                                coverUrl = pickedCandidate.coverUrl,
                                durationSec = page.durationSec,
                                cid = page.cid,
                                pageIndex = page.page,
                                partTitle = page.part,
                                totalPages = total
                            )
                        )
                        DislikeFeedbackBus.showMessage(
                            if (liked) "已收藏 P${page.page} 至我喜欢的音乐（B站源）" else "已取消收藏 P${page.page}"
                        )
                    }
                },
                onDismiss = {
                    partPickerCandidate = null
                    partPickerPages = emptyList()
                }
            )
        }
    }
}

@Composable
private fun PlayerQuickEntry(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistBottomSheet(
    currentSong: Song,
    onClick: (Artist) -> Unit,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
    onAlbumClick: (SongAlbum) -> Unit,
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val hideThen: (() -> Unit) -> Unit = { action ->
        scope.launch {
            runCatching { bottomSheetState.hide() }
            onDismiss()
            action()
        }
    }

    if (openBottomSheet) {
        ModalBottomSheet(
            modifier = Modifier.statusBarsPadding(),
            onDismissRequest = { hideThen {} },
            sheetState = bottomSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        ) {
            LazyColumn(
                Modifier.padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(currentSong.ar) { index, artist ->
                    val shape = getItemShape(
                        prevItem = currentSong.ar.getOrNull(index - 1),
                        nextItem = currentSong.ar.getOrNull(index + 1),
                        corner = 16.dp,
                        subCorner = 4.dp,
                    )
                    Card(
                        shape = shape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable { hideThen { onClick(artist) } },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Artist,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Text(text = artist.name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable { hideThen { onAlbumClick(currentSong.al) } },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Album,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = currentSong.al.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}
