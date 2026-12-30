package com.rcmiku.music.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.constants.AlbumThumbnailSize
import com.rcmiku.music.constants.DURATION_EXIT_SHORT
import com.rcmiku.music.constants.ListItemHeight
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.insertSongsNext
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.setIntelligencePlaylist
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.ui.components.GridThumbnailImage
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.NavigationTitle
import com.rcmiku.music.ui.components.PlaylistGridItem
import com.rcmiku.music.ui.components.SongListBottomSheet
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.SongMenuBottomSheet
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.TopBar
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.appearance.WallpaperZone
import com.rcmiku.music.appearance.rememberAdaptiveGlassContentColors
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.HomeScreenViewModel
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    navController: NavHostController,
    homeScreenViewModel: HomeScreenViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope
) {
    val recommendSongsState by homeScreenViewModel.recommendSongs.collectAsState()
    val recommendPlaylistState by homeScreenViewModel.recommendPlaylist.collectAsState()
    val gridState = rememberLazyGridState()
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val ncmCookie by rememberPreference(ncmCookieKey, "")
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = LocalMediaId.parseOnlineSongId(playerState?.currentMediaItem?.mediaId)
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var selectSong by remember { mutableStateOf<Song?>(null) }
    var openBatchAddSheet by remember { mutableStateOf(false) }
    var loadingIntelligence by remember { mutableStateOf(false) }
    val multiSelect = rememberSongMultiSelectState<Long>()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dailySongs = recommendSongsState?.getOrNull()?.data?.dailySongs.orEmpty()
    val selectedSongs = remember(dailySongs, multiSelect.selectedKeys) {
        dailySongs.filter { it.id in multiSelect.selectedKeys }
    }
    val context = LocalContext.current
    val state = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    val songIds by remember(context) {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(emptyList())
    val coroutineScope = rememberCoroutineScope()

    val onRefresh: () -> Unit = {
        isRefreshing = true
        coroutineScope.launch {
            homeScreenViewModel.refresh()
            delay(1000)
            isRefreshing = false
        }
    }

    with(sharedTransitionScope) {

        val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current
        Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
            topBar = {
                AnimatedContent(
                    targetState = multiSelect.isActive,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "homeTopBar"
                ) { selecting ->
                    if (selecting) {
                        SongMultiSelectTopBar(
                            selectedCount = multiSelect.selectedKeys.size,
                            allSelected = dailySongs.isNotEmpty() && multiSelect.selectedKeys.size == dailySongs.size,
                            onClose = { multiSelect.exit() },
                            onToggleSelectAll = { multiSelect.toggleSelectAll(dailySongs.map { it.id }) }
                        )
                    } else {
                        TopBar(navController = navController, titleRes = R.string.home)
                    }
                }
            },
        ) { padding ->
            SnowflakePullToRefreshBox(
                modifier = Modifier
                    .padding(top = padding.calculateTopPadding())
                    .fillMaxSize(),
                state = state,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                indicator = {
                    Indicator(
                        modifier = Modifier.align(Alignment.TopCenter),
                        isRefreshing = isRefreshing,
                        state = state
                    )
                }
            ) {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomContentPadding)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IntelligenceQuickCard(
                                isLoading = loadingIntelligence,
                                onClick = {
                                    if (loadingIntelligence) return@IntelligenceQuickCard
                                    if (!CookieProvider.isLoggedIn() && ncmCookie.isBlank()) {
                                        DislikeFeedbackBus.showMessage(
                                            message = context.getString(R.string.intelligence_login_required),
                                            actionLabel = context.getString(R.string.go_login),
                                            onAction = { navController.navigate(Screen.Login.route) }
                                        )
                                        return@IntelligenceQuickCard
                                    }
                                    loadingIntelligence = true
                                    coroutineScope.launch {
                                        homeScreenViewModel.loadIntelligenceQueue(currentMediaId)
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
                                modifier = Modifier.weight(1f)
                            )

                            RecognizeQuickCard(
                                onClick = { navController.navigate(Screen.Recognize.route) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        recommendSongsState?.onSuccess {
                            NavigationTitle(
                                title = stringResource(R.string.recommend_songs),
                                modifier = Modifier.animateItem()
                            )
                            LazyHorizontalGrid(
                                rows = GridCells.Fixed(4),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(ListItemHeight * 4)
                                    .animateItem(),
                                flingBehavior = rememberSnapFlingBehavior(
                                    gridState,
                                    snapPosition = SnapPosition.Start
                                )
                            ) {
                                itemsIndexed(it.data.dailySongs) { _, song ->
                                    val isChecked = song.id in multiSelect.selectedKeys
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.small)
                                            .width(340.dp)
                                            .background(
                                                if (isChecked) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                                } else {
                                                    androidx.compose.ui.graphics.Color.Transparent
                                                }
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    if (multiSelect.isActive) {
                                                        multiSelect.toggle(song.id)
                                                    } else {
                                                        mediaController?.setPlaylist(it.data.dailySongs)
                                                        mediaController?.playMediaAtId(song.id)
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                    if (!multiSelect.isActive) {
                                                        multiSelect.enter(song.id)
                                                    } else {
                                                        multiSelect.toggle(song.id)
                                                    }
                                                }
                                            )
                                    ) {
                                        MultiSelectCheckbox(
                                            visible = multiSelect.isActive,
                                            checked = isChecked,
                                            onToggle = { multiSelect.toggle(song.id) }
                                        )
                                        Box(modifier = Modifier.weight(1f)) {
                                            SongListItem(
                                                isPlaying = isPlaying,
                                                isActive = currentMediaId == song.id,
                                                showLikedIcon = song.id in songIds,
                                                song = song,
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

                    item {
                        recommendPlaylistState?.onSuccess {
                            NavigationTitle(
                                title = stringResource(R.string.recommend_playlist),
                                modifier = Modifier.animateItem()
                            )
                            LazyRow {
                                items(it.result) { playlist ->

                                    PlaylistGridItem(
                                        playlist = playlist,
                                        modifier = Modifier
                                            .sharedBounds(
                                                sharedContentState = rememberSharedContentState(
                                                    key = playlist.name + playlist.id
                                                ),
                                                animatedVisibilityScope = animatedContentScope,
                                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                                boundsTransform = AlbumArtBoundsTransform,
                                                enter = fadeIn(
                                                    tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                                                ),
                                                exit = fadeOut(
                                                    tweenExit(durationMillis = DURATION_EXIT_SHORT)
                                                )
                                            )
                                            .clip(MaterialTheme.shapes.small)
                                            .width(AlbumThumbnailSize)
                                            .clickable(
                                                onClick = {
                                                    navController.navigate(
                                                        PlaylistNav(
                                                            playlistId = playlist.id,
                                                            limit = playlist.trackCount
                                                        )
                                                    )
                                                }
                                            ),
                                        thumbnailContent = {
                                            GridThumbnailImage(
                                                url = playlist.picUrl,
                                                modifier = Modifier
                                                    .sharedElement(
                                                        sharedTransitionScope.rememberSharedContentState(
                                                            key = playlist.id
                                                        ),
                                                        animatedVisibilityScope = animatedContentScope
                                                    )
                                            )
                                        }
                                    )
                                }

                            }
                        }
                    }
                }
            }
        }
        SongMultiSelectActionBar(
            visible = multiSelect.isActive,
            selectedCount = selectedSongs.size,
            bottomPadding = bottomContentPadding,
            showAddToPlaylist = true,
            showRemoveFromPlaylist = false,
            onAddToPlaylist = { openBatchAddSheet = true },
            onPlayNext = {
                mediaController?.insertSongsNext(selectedSongs)
                Toast.makeText(context, "已添加 ${selectedSongs.size} 首到下一首播放", Toast.LENGTH_SHORT).show()
                multiSelect.exit()
            },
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
        onCompleted = { multiSelect.exit() }
    )
}

@Composable
private fun IntelligenceQuickCard(
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradient = Brush.horizontalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer
        )
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .snowflakeGlass(shape = MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient.let {
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f)
                        )
                    )
                })
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = FavoriteFill,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                val cardColors = rememberAdaptiveGlassContentColors(WallpaperZone.TOP)
                Text(
                    text = stringResource(R.string.intelligence_mode),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cardColors.primaryContent,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "相似好歌推荐",
                    style = MaterialTheme.typography.labelMedium,
                    color = cardColors.secondaryContent,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecognizeQuickCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradient = Brush.horizontalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        )
    )
    Card(
        modifier = modifier
            .snowflakeGlass(shape = MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                val recColors = rememberAdaptiveGlassContentColors(WallpaperZone.TOP)
                Text(
                    text = stringResource(R.string.song_recognize),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = recColors.primaryContent,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "外放 / 内录",
                    style = MaterialTheme.typography.labelMedium,
                    color = recColors.secondaryContent,
                    maxLines = 1
                )
            }
        }
    }
}
