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
import androidx.compose.material3.Surface
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.rcmiku.music.utils.DisplayTextSanitizer
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.insertSongsNext
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.SongListBottomSheet
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.SongMenuBottomSheet
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.rememberCrossfadeImageRequest
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.ui.icons.LibraryAdd
import com.rcmiku.music.ui.icons.LibraryAddCheck
import com.rcmiku.music.ui.navigation.ArtistNav
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.formatTimestamp
import com.rcmiku.music.utils.toCoverImageUrl
import com.rcmiku.music.viewModel.AlbumScreenViewModel
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumScreen(
    navController: NavHostController,
    albumScreenViewModel: AlbumScreenViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope
) {
    val albumDetailState by albumScreenViewModel.albumDetail.collectAsState()
    val isRefreshing by albumScreenViewModel.isRefreshing.collectAsState()
    val listState = rememberLazyListState()
    val showAlbumTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
    val albumInfoState by albumScreenViewModel.albumInfo.collectAsState()
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var selectSong by remember { mutableStateOf<Song?>(null) }
    var openBatchAddSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val songIds by remember(context) {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(emptyList())
    val bottomContentPadding = LocalBottomContentPadding.current
    val multiSelect = rememberSongMultiSelectState<Long>()

    val detail = albumDetailState?.getOrNull()
    val songs = detail?.songs.orEmpty()
    val albumTitle = remember(detail?.album?.name) { DisplayTextSanitizer.sanitize(detail?.album?.name) }
    val albumArtistName = remember(detail?.album?.artist?.name) { DisplayTextSanitizer.sanitize(detail?.album?.artist?.name) }
    val selectedSongs = remember(songs, multiSelect.selectedKeys) {
        songs.filter { it.id in multiSelect.selectedKeys }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                AnimatedContent(
                    targetState = multiSelect.isActive,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "albumTopBar"
                ) { selecting ->
                    if (selecting) {
                        SongMultiSelectTopBar(
                            selectedCount = multiSelect.selectedKeys.size,
                            allSelected = songs.isNotEmpty() && multiSelect.selectedKeys.size == songs.size,
                            onClose = { multiSelect.exit() },
                            onToggleSelectAll = { multiSelect.toggleSelectAll(songs.map { it.id }) }
                        )
                    } else {
                        TopAppBar(
                            colors = rememberAdaptiveTopAppBarColors(),
                            title = {
                                AnimatedContent(
                                    targetState = if (showAlbumTitle) albumTitle else stringResource(R.string.album),
                                    transitionSpec = {
                                        (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                            (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(140)))
                                    },
                                    label = "albumTitle"
                                ) { title ->
                                    AdaptiveTopAppBarTitle(title)
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = { navController.navigateUp() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = null
                                    )
                                }
                            },
                        )
                    }
                }
            }
        ) { padding ->
            SnowflakePullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { albumScreenViewModel.refresh() },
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
                        item(key = "album_header") {
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                with(sharedTransitionScope) {
                                    AsyncImage(
                                        model = rememberCrossfadeImageRequest(
                                            detail.album.picUrl.toCoverImageUrl(CoverImageSize.DETAIL)
                                        ),
                                        contentDescription = detail.album.name,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier
                                            .sharedElement(
                                                sharedTransitionScope.rememberSharedContentState(key = detail.album.id),
                                                animatedVisibilityScope = animatedContentScope
                                            )
                                            .size(200.dp)
                                            .clip(RoundedCornerShape(ThumbnailCornerRadius))
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                val headerTitleBare = rememberAdaptiveBareTextStyle(WallpaperZone.TOP)
                                val headerSubBare = rememberAdaptiveBareTextStyle(WallpaperZone.MID)
                                Text(
                                    text = albumTitle,
                                    style = MaterialTheme.typography.titleLarge.let {
                                        if (headerTitleBare != null) it.copy(shadow = headerTitleBare.shadow) else it
                                    },
                                    color = headerTitleBare?.color ?: MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 2,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                                Text(
                                    text = albumArtistName,
                                    style = MaterialTheme.typography.titleMedium.let {
                                        if (headerSubBare != null) it.copy(shadow = headerSubBare.shadow) else it
                                    },
                                    color = headerSubBare?.color ?: MaterialTheme.colorScheme.secondary,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 2,
                                    modifier = Modifier
                                        .clickable {
                                            navController.navigate(ArtistNav(artistId = detail.album.artist.id))
                                        }
                                        .padding(horizontal = 10.dp)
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
                                        androidx.compose.foundation.BorderStroke(
                                            0.75.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        )
                                    } else null
                                ) {
                                    Text(
                                        text = formatTimestamp(detail.album.publishTime),
                                        style = MaterialTheme.typography.labelMedium,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = if (useMetaPill) 4.dp else 0.dp)
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SnowflakeSecondaryButton(
                                        onClick = {
                                            albumInfoState?.isSub?.let { isSub ->
                                                albumScreenViewModel.albumSub(isSub = isSub)
                                            }
                                        },
                                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (albumInfoState?.isSub == true) LibraryAddCheck else LibraryAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(ButtonDefaults.IconSize)
                                        )
                                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                        Text(
                                            text = if (albumInfoState?.isSub == true) {
                                                stringResource(R.string.library_add_check)
                                            } else {
                                                stringResource(R.string.library_add)
                                            }
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            mediaController?.setPlaylist(
                                                songs,
                                                sourceId = detail.album.id,
                                                sourceName = "album"
                                            )
                                            mediaController?.playMediaAt()
                                        },
                                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(ButtonDefaults.IconSize)
                                        )
                                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                        Text(text = stringResource(R.string.play))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }

                        itemsIndexed(songs, key = { idx, song -> "alb_${song.id}_$idx" }) { index, song ->
                            val isChecked = song.id in multiSelect.selectedKeys
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .background(
                                        if (isChecked) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (multiSelect.isActive) {
                                                multiSelect.toggle(song.id)
                                            } else {
                                                mediaController?.setPlaylist(
                                                    songs,
                                                    sourceId = detail.album.id,
                                                    sourceName = "album"
                                                )
                                                mediaController?.playMediaAtId(song.id)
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
                                        isPlaying = isPlaying,
                                        isActive = currentMediaId == song.id,
                                        showLikedIcon = song.id in songIds,
                                        song = song,
                                        albumIndex = index + 1,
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
