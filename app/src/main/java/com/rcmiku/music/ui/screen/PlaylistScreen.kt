package com.rcmiku.music.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.LastPlayedTrackRecord
import com.rcmiku.music.data.PlaylistLastPlayedPolicy
import com.rcmiku.music.data.PlaylistLastPlayedStore
import com.rcmiku.music.ui.components.ResumeLastPlayedBanner
import com.rcmiku.music.ui.components.pulseOverlayBackground
import com.rcmiku.music.ui.components.rememberRowPulseAlpha
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.DisplayTextSanitizer
import com.rcmiku.music.utils.LocateCrossPlaylistResolver
import com.rcmiku.music.utils.LocateJumpTarget
import com.rcmiku.music.utils.PendingLocateBus
import kotlinx.coroutines.delay
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.WallpaperZone
import com.rcmiku.music.appearance.rememberAdaptiveBareTextStyle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.snowflakeListRowContainer
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.insertSongsNext
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.playMediaAtMediaId
import com.rcmiku.music.extensions.setIntelligencePlaylist
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.extensions.toBiliFavoriteMediaItemList
import com.rcmiku.music.extensions.toMediaItemList
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.PlaylistThumbnailImage
import com.rcmiku.music.ui.components.SongListBottomSheet
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.SongMenuBottomSheet
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.LibraryAdd
import com.rcmiku.music.ui.icons.LibraryAddCheck
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.LocateTrackIndexResolver
import com.rcmiku.music.utils.LikedPlaylistEntry
import com.rcmiku.music.utils.TrackFilterAndSort
import com.rcmiku.music.utils.TrackSortMode
import com.rcmiku.music.utils.formatPlayCount
import com.rcmiku.music.utils.formatTimestamp
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.PlaylistScreenViewModel
import com.rcmiku.music.viewModel.isLikedMusicPlaylist
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistScreen(
    navController: NavHostController,
    playlistScreenViewModel: PlaylistScreenViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope
) {
    val playlistDetailState by playlistScreenViewModel.playlistDetail.collectAsState()
    val isRefreshing by playlistScreenViewModel.isRefreshing.collectAsState()
    val listState = rememberLazyListState()
    val showPlaylistTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = LocalMediaId.parseOnlineSongId(playerState?.currentMediaItem?.mediaId)
    val currentRawMediaId = playerState?.currentMediaItem?.mediaId
    val playlistInfoState by playlistScreenViewModel.playlistInfo.collectAsState()
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var selectSong by remember { mutableStateOf<Song?>(null) }
    var openBatchAddSheet by remember { mutableStateOf(false) }
    var showDeletePlaylistConfirm by remember { mutableStateOf(false) }
    var showRemoveSelectedConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val density = LocalDensity.current
    val locateTopOffsetPx = with(density) { 64.dp.roundToPx() }
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var loadingIntelligence by remember { mutableStateOf(false) }
    var pendingLocateAfterClear by remember { mutableStateOf(false) }
    var pulseTargetMediaId by remember { mutableStateOf<String?>(null) }
    var pulseNonce by remember { mutableStateOf(0) }
    var crossJumpTarget by remember { mutableStateOf<LocateJumpTarget>(LocateJumpTarget.None) }
    LaunchedEffect(crossJumpTarget) {
        if (crossJumpTarget !is LocateJumpTarget.None) {
            delay(4_500L)
            crossJumpTarget = LocateJumpTarget.None
        }
    }
    val songIds by remember(context) {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(emptyList())
    val currentUserId by rememberPreference(userIdKye, 0L)
    val bottomContentPadding = LocalBottomContentPadding.current
    val multiSelect = rememberSongMultiSelectState<Long>()
    var selectedBiliBvids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(TrackSortMode.DEFAULT) }
    var showSortMenu by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val detail = playlistDetailState?.playlist
    val tracks = detail?.tracks.orEmpty()
    val playlistSourceKey = detail?.id?.let(PlaylistLastPlayedPolicy::playlistSourceKey).orEmpty()
    val lastPlayedRecord by remember(playlistSourceKey) {
        if (playlistSourceKey.isNotEmpty()) {
            PlaylistLastPlayedStore.observeRecord(context, playlistSourceKey)
        } else {
            kotlinx.coroutines.flow.flowOf(null)
        }
    }.collectAsState(initial = null)
    val playlistTitle = remember(detail?.name) { DisplayTextSanitizer.sanitize(detail?.name) }
    val playlistDescription = remember(detail?.description) { DisplayTextSanitizer.sanitize(detail?.description) }
    val isLikedPlaylist = remember(detail, currentUserId, playlistScreenViewModel.isNoCacheLiked) {
        isLikedMusicPlaylist(
            noCache = playlistScreenViewModel.isNoCacheLiked,
            specialType = detail?.specialType,
            creatorUserId = detail?.creator?.userId,
            currentUserId = currentUserId,
            playlistName = detail?.name
        )
    }
    val biliFavoritesAll by remember { BiliFavoriteStore.observeAll(context) }
        .collectAsState(initial = emptyList())
    val biliFavorites = if (isLikedPlaylist) biliFavoritesAll else emptyList()
    val trackAddedAtMap = remember(detail) {
        detail?.trackAddedAtMap().orEmpty()
    }
    val allMergedLikedEntries = remember(tracks, trackAddedAtMap, biliFavorites, isLikedPlaylist) {
        if (isLikedPlaylist) {
            TrackFilterAndSort.mergeAndSortLikedEntries(
                songs = tracks,
                trackAddedAtMap = trackAddedAtMap,
                biliFavorites = biliFavorites,
                query = "",
                sortMode = TrackSortMode.DEFAULT
            )
        } else {
            emptyList()
        }
    }
    val displayedLikedEntries = remember(tracks, trackAddedAtMap, biliFavorites, filterQuery, sortMode, isLikedPlaylist) {
        if (isLikedPlaylist) {
            TrackFilterAndSort.mergeAndSortLikedEntries(
                songs = tracks,
                trackAddedAtMap = trackAddedAtMap,
                biliFavorites = biliFavorites,
                query = filterQuery,
                sortMode = sortMode
            )
        } else {
            emptyList()
        }
    }
    val displayedTracks = remember(tracks, filterQuery, sortMode) {
        TrackFilterAndSort.filterAndSortSongs(tracks, filterQuery, sortMode)
    }
    suspend fun scrollAndPulseRow(targetListIdx: Int, targetMediaId: String) {
        val lazyIdx = targetListIdx + 1
        val alreadyVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == lazyIdx && it.offset >= 0 }
        if (!alreadyVisible) {
            val currentFirst = listState.firstVisibleItemIndex
            if (kotlin.math.abs(lazyIdx - currentFirst) <= 18) {
                listState.animateScrollToItem(index = lazyIdx, scrollOffset = -locateTopOffsetPx)
            } else {
                // Single direct jump avoids double-hop full-screen flashing
                listState.scrollToItem(index = lazyIdx, scrollOffset = -locateTopOffsetPx)
            }
        }
        androidx.compose.runtime.withFrameNanos { }
        pulseTargetMediaId = targetMediaId
        pulseNonce++
    }

    LaunchedEffect(detail?.id, displayedTracks.size, displayedLikedEntries.size) {
        val d = detail ?: return@LaunchedEffect
        val listNotEmpty = if (isLikedPlaylist) displayedLikedEntries.isNotEmpty() else displayedTracks.isNotEmpty()
        if (!listNotEmpty) return@LaunchedEffect
        if (PendingLocateBus.consumePlaylistLocate(d.id)) {
            val targetIdx = if (isLikedPlaylist) {
                LocateTrackIndexResolver.findInLikedEntries(
                    entries = displayedLikedEntries,
                    currentOnlineId = currentMediaId,
                    currentRawMediaId = currentRawMediaId
                )
            } else {
                LocateTrackIndexResolver.findInSongs(displayedTracks, currentMediaId)
            }
            val keyId = currentRawMediaId ?: currentMediaId?.toString()
            if (targetIdx >= 0 && keyId != null) {
                scrollAndPulseRow(targetIdx, keyId)
            }
        }
    }

    LaunchedEffect(pendingLocateAfterClear, filterQuery, displayedTracks, displayedLikedEntries) {
        if (!pendingLocateAfterClear || filterQuery.isNotEmpty()) return@LaunchedEffect
        pendingLocateAfterClear = false
        val targetIdx = if (isLikedPlaylist) {
            LocateTrackIndexResolver.findInLikedEntries(
                entries = displayedLikedEntries,
                currentOnlineId = currentMediaId,
                currentRawMediaId = currentRawMediaId
            )
        } else {
            LocateTrackIndexResolver.findInSongs(displayedTracks, currentMediaId)
        }
        val keyId = currentRawMediaId ?: currentMediaId?.toString()
        if (targetIdx >= 0 && keyId != null) {
            scrollAndPulseRow(targetIdx, keyId)
        } else {
            val extras = playerState?.currentMediaItem?.mediaMetadata?.extras
            val jump = LocateCrossPlaylistResolver.resolveTarget(
                currentRawMediaId = currentRawMediaId,
                currentPlaylistId = detail?.id ?: 0L,
                sourceId = extras?.getLong(MediaSessionConstants.EXTRA_SOURCE_ID, 0L) ?: 0L,
                sourceName = extras?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME)
            )
            if (jump !is LocateJumpTarget.None) {
                crossJumpTarget = jump
            } else {
                Toast.makeText(context, "当前播放歌曲不在本歌单中", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val isOwner = remember(detail, currentUserId, isLikedPlaylist) {
        isLikedPlaylist || (currentUserId > 0L && detail?.creator?.userId == currentUserId)
    }
    val selectedSongs = remember(tracks, multiSelect.selectedKeys) {
        tracks.filter { it.id in multiSelect.selectedKeys }
    }
    val totalSelectedCount = selectedSongs.size + if (isLikedPlaylist) selectedBiliBvids.size else 0
    val totalLikedItemCount = tracks.size + biliFavorites.size

    val playMergedLikedQueue: (String?) -> Unit = { targetMediaId ->
        val controller = mediaController
        val d = detail
        if (controller != null && d != null) {
            if (isLikedPlaylist && biliFavorites.isNotEmpty()) {
                IntelligenceModeState.setActive(false)
                val merged = allMergedLikedEntries.map { entry ->
                    when (entry) {
                        is LikedPlaylistEntry.Netease -> listOf(entry.song).toMediaItemList(sourceId = d.id).first()
                        is LikedPlaylistEntry.Bili -> listOf(entry.track).toBiliFavoriteMediaItemList().first()
                    }
                }
                controller.setMediaItems(merged)
                if (targetMediaId != null) {
                    controller.playMediaAtMediaId(targetMediaId)
                } else {
                    controller.playMediaAt(0)
                }
            } else {
                controller.setPlaylist(tracks, sourceId = d.id)
                if (targetMediaId != null) {
                    controller.playMediaAtMediaId(targetMediaId)
                } else {
                    controller.playMediaAt()
                }
            }
        }
    }

    val exitAllMultiSelect: () -> Unit = {
        multiSelect.exit()
        selectedBiliBvids = emptySet()
    }

    with(sharedTransitionScope) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0),
                topBar = {
                    AnimatedContent(
                        targetState = multiSelect.isActive,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                        label = "playlistTopBar"
                    ) { selecting ->
                        if (selecting) {
                            SongMultiSelectTopBar(
                                selectedCount = totalSelectedCount,
                                allSelected = totalLikedItemCount > 0 && totalSelectedCount == totalLikedItemCount,
                                onClose = exitAllMultiSelect,
                                onToggleSelectAll = {
                                    val allSelected = totalLikedItemCount > 0 &&
                                        totalSelectedCount == totalLikedItemCount
                                    if (allSelected) {
                                        multiSelect.toggleSelectAll(emptyList())
                                        selectedBiliBvids = emptySet()
                                    } else {
                                        multiSelect.toggleSelectAll(tracks.map { it.id })
                                        selectedBiliBvids = biliFavorites.mapTo(HashSet()) { it.favoriteKey }
                                    }
                                }
                            )
                        } else {
                            val topBarBare = rememberAdaptiveBareTextStyle(WallpaperZone.TOP)
                            val topBarTextColor = topBarBare?.color ?: MaterialTheme.colorScheme.onSurface
                            val topBarHintColor = topBarTextColor.copy(alpha = 0.72f)
                            TopAppBar(
                                colors = rememberAdaptiveTopAppBarColors(),
                                title = {
                                    if (showSearchBar) {
                                        BasicTextField(
                                            value = filterQuery,
                                            onValueChange = { filterQuery = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                                color = topBarTextColor,
                                                shadow = topBarBare?.shadow
                                            ),
                                            cursorBrush = SolidColor(topBarTextColor),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(searchFocusRequester),
                                            decorationBox = { inner ->
                                                Box(contentAlignment = Alignment.CenterStart) {
                                                    if (filterQuery.isEmpty()) {
                                                        Text(
                                                            text = "搜索本歌单歌曲或歌手…",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = topBarHintColor,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    inner()
                                                }
                                            }
                                        )
                                    } else {
                                        AnimatedContent(
                                            targetState = if (showPlaylistTitle) playlistTitle else stringResource(R.string.playlist),
                                            transitionSpec = {
                                                (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                                    (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(140)))
                                            },
                                            label = "playlistTitle"
                                        ) { title ->
                                            AdaptiveTopAppBarTitle(title)
                                        }
                                    }
                                },
                                navigationIcon = {
                                    IconButton(onClick = {
                                        if (showSearchBar) {
                                            showSearchBar = false
                                            filterQuery = ""
                                        } else {
                                            navController.navigateUp()
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = null
                                        )
                                    }
                                },
                                actions = {
                                    if (detail != null) {
                                        if (currentMediaId != null || BiliMediaId.isBili(currentRawMediaId) || LocalMediaId.isLocal(currentRawMediaId)) {
                                            IconButton(onClick = {
                                                val targetIdx = if (isLikedPlaylist) {
                                                    LocateTrackIndexResolver.findInLikedEntries(
                                                        entries = displayedLikedEntries,
                                                        currentOnlineId = currentMediaId,
                                                        currentRawMediaId = currentRawMediaId
                                                    )
                                                } else {
                                                    LocateTrackIndexResolver.findInSongs(displayedTracks, currentMediaId)
                                                }
                                                val keyId = currentRawMediaId ?: currentMediaId?.toString()
                                                when {
                                                    targetIdx >= 0 && keyId != null -> {
                                                        coroutineScope.launch {
                                                            scrollAndPulseRow(targetIdx, keyId)
                                                        }
                                                    }
                                                    filterQuery.isNotEmpty() -> {
                                                        filterQuery = ""
                                                        showSearchBar = false
                                                        pendingLocateAfterClear = true
                                                    }
                                                    else -> {
                                                        val extras = playerState?.currentMediaItem?.mediaMetadata?.extras
                                                        val jump = LocateCrossPlaylistResolver.resolveTarget(
                                                            currentRawMediaId = currentRawMediaId,
                                                            currentPlaylistId = detail.id,
                                                            sourceId = extras?.getLong(MediaSessionConstants.EXTRA_SOURCE_ID, 0L) ?: 0L,
                                                            sourceName = extras?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME)
                                                        )
                                                        if (jump !is LocateJumpTarget.None) {
                                                            crossJumpTarget = jump
                                                        } else {
                                                            Toast.makeText(context, "当前播放歌曲不在本歌单中", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Place,
                                                    contentDescription = "定位当前歌曲",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        IconButton(onClick = {
                                            showSearchBar = !showSearchBar
                                            if (!showSearchBar) filterQuery = ""
                                        }) {
                                            Icon(
                                                imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                                                contentDescription = "歌单内搜歌"
                                            )
                                        }
                                        Box {
                                            IconButton(onClick = { showSortMenu = true }) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "排序"
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showSortMenu,
                                                onDismissRequest = { showSortMenu = false }
                                            ) {
                                                TrackSortMode.entries.forEach { mode ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(if (sortMode == mode) "✓ ${mode.label}" else mode.label)
                                                        },
                                                        onClick = {
                                                            sortMode = mode
                                                            showSortMenu = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (isOwner && !isLikedPlaylist && detail != null) {
                                        IconButton(onClick = { showDeletePlaylistConfirm = true }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = "删除歌单",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            ) { padding ->
                SnowflakePullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { playlistScreenViewModel.refresh() },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding())
                ) {
                    if (detail == null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                bottom = bottomContentPadding + if (multiSelect.isActive) 84.dp else 0.dp
                            ),
                            state = listState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "playlist_header") {
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp)
                                        .fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    PlaylistThumbnailImage(
                                        url = detail.coverImgUrl,
                                        modifier = Modifier.sharedElement(
                                            sharedTransitionScope.rememberSharedContentState(key = detail.id),
                                            animatedVisibilityScope = animatedContentScope,
                                            placeHolderSize = { contentSize: IntSize, animatedSize: IntSize ->
                                                IntSize(contentSize.width, animatedSize.height)
                                            },
                                            boundsTransform = AlbumArtBoundsTransform,
                                        )
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    val headerTitleBare = rememberAdaptiveBareTextStyle(WallpaperZone.TOP)
                                    val headerDescBare = rememberAdaptiveBareTextStyle(WallpaperZone.MID)
                                    Text(
                                        text = playlistTitle,
                                        style = MaterialTheme.typography.titleLarge.let {
                                            if (headerTitleBare != null) it.copy(shadow = headerTitleBare.shadow) else it
                                        },
                                        color = headerTitleBare?.color ?: MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 2,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    val appearance = LocalAppearanceSettings.current
                                    val useMetaPill = appearance.backdropMode == BackdropMode.CUSTOM_IMAGE &&
                                        appearance.hasCustomWallpaper
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (useMetaPill) {
                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)
                                        } else Color.Transparent,
                                        border = if (useMetaPill) {
                                            BorderStroke(
                                                0.75.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                            )
                                        } else null
                                    ) {
                                        Text(
                                            text = if (isLikedPlaylist && biliFavorites.isNotEmpty()) {
                                                "共 $totalLikedItemCount 首（含 ${biliFavorites.size} 首 B站源）"
                                            } else {
                                                stringResource(
                                                    R.string.total_play_count,
                                                    formatPlayCount(detail.playCount)
                                                ) + " " + formatTimestamp(detail.trackUpdateTime)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(
                                                horizontal = if (useMetaPill) 12.dp else 0.dp,
                                                vertical = if (useMetaPill) 4.dp else 0.dp
                                            )
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    if (playlistDescription.isNotBlank()) {
                                        Text(
                                            text = playlistDescription,
                                            textAlign = TextAlign.Center,
                                            color = headerDescBare?.color ?: Color.Unspecified,
                                            style = MaterialTheme.typography.labelMedium.let {
                                                if (headerDescBare != null) it.copy(shadow = headerDescBare.shadow) else it
                                            },
                                            overflow = TextOverflow.Ellipsis,
                                            maxLines = 4,
                                            modifier = Modifier.padding(horizontal = 20.dp)
                                        )
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (isOwner) {
                                            SnowflakeSecondaryButton(
                                                onClick = { multiSelect.enter() },
                                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(ButtonDefaults.IconSize)
                                                )
                                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                                Text("多选")
                                            }
                                        } else {
                                            SnowflakeSecondaryButton(
                                                onClick = {
                                                    val currentSub = playlistInfoState?.subscribed ?: false
                                                    playlistScreenViewModel.playlistSub(isSub = !currentSub)
                                                },
                                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (playlistInfoState?.subscribed == true) LibraryAddCheck else LibraryAdd,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(ButtonDefaults.IconSize)
                                                )
                                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                                Text(
                                                    text = if (playlistInfoState?.subscribed == true) {
                                                        stringResource(R.string.library_add_check)
                                                    } else {
                                                        stringResource(R.string.library_add)
                                                    }
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = { playMergedLikedQueue(null) },
                                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Outlined.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(ButtonDefaults.IconSize)
                                            )
                                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                            Text(text = stringResource(R.string.play))
                                        }
                                    }
                                    if (isLikedPlaylist) {
                                        Spacer(Modifier.height(8.dp))
                                        SnowflakeActionButton(
                                            onClick = {
                                                if (loadingIntelligence) return@SnowflakeActionButton
                                                loadingIntelligence = true
                                                coroutineScope.launch {
                                                    playlistScreenViewModel.loadIntelligenceSongs(currentMediaId)
                                                        .onSuccess { launch ->
                                                            mediaController?.setIntelligencePlaylist(
                                                                songs = launch.songs,
                                                                sourceId = launch.playlistId,
                                                                seedPoolTracks = launch.seedPoolTracks
                                                            )
                                                            mediaController?.playMediaAt(0)
                                                        }
                                                        .onFailure { err ->
                                                            DislikeFeedbackBus.showMessage(
                                                                err.message ?: "开启心动模式失败"
                                                            )
                                                        }
                                                    loadingIntelligence = false
                                                }
                                            },
                                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (loadingIntelligence) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = FavoriteFill,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(ButtonDefaults.IconSize)
                                                )
                                            }
                                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                            Text(stringResource(R.string.intelligence_mode))
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    val resumeExistsInList = remember(lastPlayedRecord, tracks, biliFavorites, isLikedPlaylist) {
                                        val rec = lastPlayedRecord ?: return@remember false
                                        if (isLikedPlaylist) {
                                            val onlineId = LocalMediaId.parseOnlineSongId(rec.mediaId)
                                            LocateTrackIndexResolver.findInLikedEntries(allMergedLikedEntries, onlineId, rec.mediaId) >= 0
                                        } else {
                                            val onlineId = LocalMediaId.parseOnlineSongId(rec.mediaId)
                                            LocateTrackIndexResolver.findInSongs(tracks, onlineId) >= 0
                                        }
                                    }
                                    val showResume = PlaylistLastPlayedPolicy.shouldShowResumeBanner(
                                        record = lastPlayedRecord,
                                        currentPlayingRawMediaId = currentRawMediaId,
                                        trackExistsInList = resumeExistsInList
                                    )
                                    ResumeLastPlayedBanner(
                                        visible = showResume,
                                        record = lastPlayedRecord,
                                        onResumeClick = {
                                            val rec = lastPlayedRecord ?: return@ResumeLastPlayedBanner
                                            if (filterQuery.isNotEmpty()) {
                                                filterQuery = ""
                                                showSearchBar = false
                                            }
                                            val targetIdx = if (isLikedPlaylist) {
                                                val onlineId = LocalMediaId.parseOnlineSongId(rec.mediaId)
                                                LocateTrackIndexResolver.findInLikedEntries(allMergedLikedEntries, onlineId, rec.mediaId)
                                            } else {
                                                val onlineId = LocalMediaId.parseOnlineSongId(rec.mediaId)
                                                LocateTrackIndexResolver.findInSongs(tracks, onlineId)
                                            }
                                            if (targetIdx >= 0) {
                                                coroutineScope.launch {
                                                    scrollAndPulseRow(targetIdx, rec.mediaId)
                                                    // Stagger playback start + banner collapse after row lands to avoid same-frame flash
                                                    delay(90L)
                                                    playMergedLikedQueue(rec.mediaId)
                                                }
                                            } else {
                                                playMergedLikedQueue(rec.mediaId)
                                            }
                                        },
                                        onDismissClick = {
                                            if (playlistSourceKey.isNotEmpty()) {
                                                coroutineScope.launch {
                                                    PlaylistLastPlayedStore.clearRecord(context, playlistSourceKey)
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            if (isLikedPlaylist) {
                                itemsIndexed(displayedLikedEntries, key = { _, entry -> entry.stableKey }) { index, entry ->
                                    when (entry) {
                                        is LikedPlaylistEntry.Bili -> {
                                            val biliTrack = entry.track
                                            val biliKey = biliTrack.favoriteKey
                                            val isBiliChecked = biliKey in selectedBiliBvids
                                            val isBiliActive = currentRawMediaId == biliTrack.mediaId
                                            BiliFavoriteRow(
                                                track = biliTrack,
                                                isActive = isBiliActive,
                                                multiSelectActive = multiSelect.isActive,
                                                checked = isBiliChecked,
                                                onClick = {
                                                    if (multiSelect.isActive) {
                                                        selectedBiliBvids = if (isBiliChecked) {
                                                            selectedBiliBvids - biliKey
                                                        } else {
                                                            selectedBiliBvids + biliKey
                                                        }
                                                    } else {
                                                        playMergedLikedQueue(biliTrack.mediaId)
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (!multiSelect.isActive) {
                                                        multiSelect.enter()
                                                        selectedBiliBvids = setOf(biliKey)
                                                    } else {
                                                        selectedBiliBvids = if (isBiliChecked) {
                                                            selectedBiliBvids - biliKey
                                                        } else {
                                                            selectedBiliBvids + biliKey
                                                        }
                                                    }
                                                },
                                                onUnlike = {
                                                    coroutineScope.launch {
                                                        BiliFavoriteStore.removeBvids(context, listOf(biliKey))
                                                        Toast.makeText(context, "已取消收藏", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            )
                                        }

                                        is LikedPlaylistEntry.Netease -> {
                                            val song = entry.song
                                            val isChecked = song.id in multiSelect.selectedKeys
                                            val isRowActive = currentMediaId == song.id
                                            val pulseAlpha = rememberRowPulseAlpha(
                                                isTarget = pulseTargetMediaId == song.id.toString(),
                                                pulseNonce = pulseNonce
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .animateItem()
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        when {
                                                            isChecked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                                            isRowActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .pulseOverlayBackground(
                                                        color = MaterialTheme.colorScheme.primary,
                                                        alpha = pulseAlpha
                                                    )
                                                    .combinedClickable(
                                                        onClick = {
                                                            if (multiSelect.isActive) {
                                                                multiSelect.toggle(song.id)
                                                            } else {
                                                                playMergedLikedQueue(song.id.toString())
                                                            }
                                                        },
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            if (!multiSelect.isActive) {
                                                                multiSelect.enter(song.id)
                                                            } else {
                                                                multiSelect.toggle(song.id)
                                                            }
                                                        }
                                                    )
                                                    .padding(start = if (multiSelect.isActive) 8.dp else 0.dp)
                                            ) {
                                                MultiSelectCheckbox(
                                                    visible = multiSelect.isActive,
                                                    checked = isChecked,
                                                    onToggle = { multiSelect.toggle(song.id) }
                                                )
                                                Box(modifier = Modifier.weight(1f)) {
                                                    SongListItem(
                                                        song = song,
                                                        isPlaying = isPlaying,
                                                        showLikedIcon = song.id in songIds,
                                                        isActive = currentMediaId == song.id,
                                                        songIndex = index + 1,
                                                        trailingContent = {
                                                            if (!multiSelect.isActive) {
                                                                IconButton(onClick = {
                                                                    selectSong = song
                                                                    openBottomSheet = true
                                                                }) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.MoreVert,
                                                                        contentDescription = stringResource(R.string.more)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(displayedTracks, key = { idx, song -> "pl_${song.id}_$idx" }) { index, song ->
                                    val isChecked = song.id in multiSelect.selectedKeys
                                    val isRowActive = currentMediaId == song.id
                                    val pulseAlpha = rememberRowPulseAlpha(
                                        isTarget = pulseTargetMediaId == song.id.toString(),
                                        pulseNonce = pulseNonce
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem()
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                when {
                                                    isChecked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                                    isRowActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .pulseOverlayBackground(
                                                color = MaterialTheme.colorScheme.primary,
                                                alpha = pulseAlpha
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    if (multiSelect.isActive) {
                                                        multiSelect.toggle(song.id)
                                                    } else {
                                                        playMergedLikedQueue(song.id.toString())
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (!multiSelect.isActive) {
                                                        multiSelect.enter(song.id)
                                                    } else {
                                                        multiSelect.toggle(song.id)
                                                    }
                                                }
                                            )
                                            .padding(start = if (multiSelect.isActive) 8.dp else 0.dp)
                                    ) {
                                        MultiSelectCheckbox(
                                            visible = multiSelect.isActive,
                                            checked = isChecked,
                                            onToggle = { multiSelect.toggle(song.id) }
                                        )
                                        Box(modifier = Modifier.weight(1f)) {
                                            SongListItem(
                                                song = song,
                                                isPlaying = isPlaying,
                                                showLikedIcon = song.id in songIds,
                                                isActive = currentMediaId == song.id,
                                                songIndex = index + 1,
                                                trailingContent = {
                                                    if (!multiSelect.isActive) {
                                                        IconButton(onClick = {
                                                            selectSong = song
                                                            openBottomSheet = true
                                                        }) {
                                                            Icon(
                                                                imageVector = Icons.Default.MoreVert,
                                                                contentDescription = stringResource(R.string.more)
                                                            )
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = crossJumpTarget !is LocateJumpTarget.None && !multiSelect.isActive,
                enter = androidx.compose.animation.slideInVertically(tween(200)) { it / 2 } + fadeIn(tween(180)),
                exit = androidx.compose.animation.slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = bottomContentPadding + 10.dp)
            ) {
                val target = crossJumpTarget
                val label = when (target) {
                    LocateJumpTarget.LocalMusic -> "前往本地音乐 →"
                    is LocateJumpTarget.Playlist -> "前往所在歌单 →"
                    LocateJumpTarget.None -> ""
                }
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(50),
                    opacityOverride = 0.78f,
                    borderWidth = 1.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Text(
                            text = "当前歌曲不在本歌单",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(onClick = {
                            crossJumpTarget = LocateJumpTarget.None
                            when (target) {
                                LocateJumpTarget.LocalMusic -> {
                                    PendingLocateBus.requestLocalMusicLocate()
                                    navController.navigate(Screen.LocalMusic.route)
                                }
                                is LocateJumpTarget.Playlist -> {
                                    PendingLocateBus.requestPlaylistLocate(target.playlistId)
                                    navController.navigate(
                                        com.rcmiku.music.ui.navigation.PlaylistNav(
                                            playlistId = target.playlistId
                                        )
                                    )
                                }
                                LocateJumpTarget.None -> Unit
                            }
                        }) {
                            Text(label, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            SongMultiSelectActionBar(
                visible = multiSelect.isActive,
                selectedCount = totalSelectedCount,
                bottomPadding = bottomContentPadding,
                showAddToPlaylist = selectedSongs.isNotEmpty(),
                showRemoveFromPlaylist = isOwner,
                removeFromPlaylistLabel = if (isLikedPlaylist) "取消红心" else "移出歌单",
                onAddToPlaylist = { openBatchAddSheet = true },
                onPlayNext = {
                    mediaController?.insertSongsNext(selectedSongs)
                    Toast.makeText(context, "已添加 ${selectedSongs.size} 首到下一首播放", Toast.LENGTH_SHORT).show()
                    exitAllMultiSelect()
                },
                onRemoveFromPlaylist = { showRemoveSelectedConfirm = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    SongMenuBottomSheet(
        navController = navController,
        song = selectSong,
        onDismiss = { openBottomSheet = false },
        openBottomSheet = openBottomSheet
    )

    SongListBottomSheet(
        songs = selectedSongs,
        openBottomSheet = openBatchAddSheet,
        onDismiss = { openBatchAddSheet = false },
        currentPlaylistId = detail?.id,
        onCompleted = { multiSelect.exit() }
    )

    if (showDeletePlaylistConfirm && detail != null) {
        AlertDialog(
            onDismissRequest = { showDeletePlaylistConfirm = false },
            title = { Text("删除歌单") },
            text = { Text("确定要删除自建歌单「$playlistTitle」吗？此操作无法撤销。") },
            dismissButton = {
                TextButton(onClick = { showDeletePlaylistConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeletePlaylistConfirm = false
                    coroutineScope.launch {
                        playlistScreenViewModel.deletePlaylist(currentUserId)
                            .onSuccess {
                                Toast.makeText(context, "已删除歌单", Toast.LENGTH_SHORT).show()
                                navController.navigateUp()
                            }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "删除失败", Toast.LENGTH_SHORT).show()
                            }
                    }
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    if (showRemoveSelectedConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveSelectedConfirm = false },
            title = { Text(if (isLikedPlaylist) "取消红心" else "移出歌单") },
            text = {
                Text(
                    if (isLikedPlaylist) {
                        "确定取消红心所选 $totalSelectedCount 首歌曲吗？"
                    } else {
                        "确定将所选 ${selectedSongs.size} 首歌曲移出当前歌单吗？"
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showRemoveSelectedConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveSelectedConfirm = false
                    val ids = selectedSongs.map { it.id }
                    val bvids = selectedBiliBvids.toList()
                    coroutineScope.launch {
                        if (isLikedPlaylist) {
                            var removedCount = 0
                            if (bvids.isNotEmpty()) {
                                BiliFavoriteStore.removeBvids(context, bvids)
                                removedCount += bvids.size
                            }
                            if (ids.isNotEmpty()) {
                                playlistScreenViewModel.unlikeTracks(ids, currentUserId)
                                    .onSuccess { count -> removedCount += count }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "部分取消红心失败", Toast.LENGTH_SHORT).show()
                                    }
                            }
                            if (removedCount > 0) {
                                Toast.makeText(context, "已取消红心 $removedCount 首歌曲", Toast.LENGTH_SHORT).show()
                            }
                            exitAllMultiSelect()
                        } else {
                            playlistScreenViewModel.removeTracks(ids)
                                .onSuccess {
                                    Toast.makeText(context, "已移出 ${ids.size} 首歌曲", Toast.LENGTH_SHORT).show()
                                    exitAllMultiSelect()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "移出失败", Toast.LENGTH_SHORT).show()
                                }
                        }
                    }
                }) {
                    Text(
                        if (isLikedPlaylist) "确定取消" else "确定移出",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BiliFavoriteRow(
    track: BiliFavoriteTrack,
    isActive: Boolean,
    multiSelectActive: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUnlike: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .snowflakeListRowContainer()
            .background(
                when {
                    checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                    isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
                    else -> Color.Transparent
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(
                start = if (multiSelectActive) 8.dp else 12.dp,
                end = 4.dp,
                top = 8.dp,
                bottom = 8.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MultiSelectCheckbox(
            visible = multiSelectActive,
            checked = checked,
            onToggle = onClick
        )
        AsyncImage(
            model = track.coverUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "B站源",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                val durStr = if (track.durationSec > 0) {
                    " · %02d:%02d".format(track.durationSec / 60, track.durationSec % 60)
                } else ""
                Text(
                    text = "${track.author}$durStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!multiSelectActive) {
            IconButton(onClick = onUnlike) {
                Icon(
                    imageVector = FavoriteFill,
                    contentDescription = "取消红心",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
