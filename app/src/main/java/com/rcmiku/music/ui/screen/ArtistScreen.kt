package com.rcmiku.music.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.extensions.insertSongsNext
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.ui.components.AlbumListItem
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.SongListBottomSheet
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.SongMenuBottomSheet
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.rememberCrossfadeImageRequest
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.toCoverImageUrl
import com.rcmiku.music.viewModel.ArtistScreenViewModel
import com.rcmiku.ncmapi.model.Song

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArtistScreen(
    navController: NavHostController,
    artistScreenViewModel: ArtistScreenViewModel = hiltViewModel()
) {
    val artistHeadInfoState by artistScreenViewModel.artistHeadInfo.collectAsState()
    val artistTopSongState by artistScreenViewModel.artistTopSong.collectAsState()
    val isRefreshing by artistScreenViewModel.isRefreshing.collectAsState()
    val artistAlbumList = artistScreenViewModel.artistAlbumList.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val showTopTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    var selectedTab by rememberSaveable { mutableIntStateOf(1) }
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var selectSong by remember { mutableStateOf<Song?>(null) }
    var openBatchAddSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val multiSelect = rememberSongMultiSelectState<Long>()

    val artist = artistHeadInfoState?.data?.artist
    val artistName = artist?.name.orEmpty()
    val artistCover = artist?.cover.toCoverImageUrl(CoverImageSize.DETAIL)
    val briefDesc = artist?.briefDesc?.trim().orEmpty()
    val topSongs = artistTopSongState?.songs.orEmpty()
    val selectedSongs = remember(topSongs, multiSelect.selectedKeys) {
        topSongs.filter { it.id in multiSelect.selectedKeys }
    }

    val titles = listOf(
        stringResource(R.string.home),
        stringResource(R.string.song),
        stringResource(R.string.album)
    )
    val bottomContentPadding = LocalBottomContentPadding.current

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                AnimatedContent(
                    targetState = multiSelect.isActive && selectedTab == 1,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "artistTopBar"
                ) { selecting ->
                    if (selecting) {
                        SongMultiSelectTopBar(
                            selectedCount = multiSelect.selectedKeys.size,
                            allSelected = topSongs.isNotEmpty() && multiSelect.selectedKeys.size == topSongs.size,
                            onClose = { multiSelect.exit() },
                            onToggleSelectAll = { multiSelect.toggleSelectAll(topSongs.map { it.id }) }
                        )
                    } else {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                            ),
                            title = {
                                AnimatedContent(
                                    targetState = if (showTopTitle) artistName else "",
                                    transitionSpec = {
                                        (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                            (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(140)))
                                    },
                                    label = "artistTitle"
                                ) { title ->
                                    Text(
                                        text = title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            },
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
                }
            }
        ) { padding ->
            SnowflakePullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    artistScreenViewModel.refresh()
                    artistAlbumList.refresh()
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 8.dp,
                        bottom = bottomContentPadding + if (multiSelect.isActive && selectedTab == 1) 84.dp else 0.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "artist_header") {
                        SnowflakeGlassSurface(
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.72f)
                                                )
                                            )
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = Color.White.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(20.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (artistName.isNotBlank()) {
                                        Text(
                                            text = artistName.take(1),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    if (!artist?.cover.isNullOrBlank()) {
                                        AsyncImage(
                                            model = rememberCrossfadeImageRequest(artistCover),
                                            contentDescription = artistName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = artistName.ifBlank { "加载中…" },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = briefDesc.ifBlank { stringResource(R.string.no_brief) },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (topSongs.isNotEmpty()) {
                                        Spacer(Modifier.height(2.dp))
                                        Button(
                                            onClick = {
                                                mediaController?.setPlaylist(topSongs)
                                                mediaController?.playMediaAtId(topSongs.first().id)
                                            },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "播放热门",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "artist_tabs") {
                        SnowflakeGlassSurface(
                            shape = CircleShape,
                            borderWidth = 0.75.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                titles.forEachIndexed { index, title ->
                                    val isSelected = selectedTab == index
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Transparent
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .clickable {
                                                selectedTab = index
                                                if (index != 1 && multiSelect.isActive) {
                                                    multiSelect.exit()
                                                }
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 9.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "artist_tab_body") {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(180)) { dir * it / 5 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(tween(150)) { -dir * it / 5 } + fadeOut(tween(140)))
                            },
                            label = "artistTabBody"
                        ) { tab ->
                            when (tab) {
                                0 -> {
                                    SnowflakeGlassSurface(
                                        shape = RoundedCornerShape(22.dp),
                                        borderWidth = 0.75.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.artist_info),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = briefDesc.ifBlank { stringResource(R.string.no_brief) },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                1 -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        topSongs.forEachIndexed { index, song ->
                                            val isChecked = song.id in multiSelect.selectedKeys
                                            SnowflakeGlassSurface(
                                                shape = RoundedCornerShape(16.dp),
                                                borderWidth = if (isChecked) 1.5.dp else 0.6.dp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .combinedClickable(
                                                        onClick = {
                                                            if (multiSelect.isActive) {
                                                                multiSelect.toggle(song.id)
                                                            } else {
                                                                mediaController?.setPlaylist(topSongs)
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
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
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

                                2 -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (index in 0 until artistAlbumList.itemCount) {
                                            artistAlbumList[index]?.let { album ->
                                                SnowflakeGlassSurface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    borderWidth = 0.6.dp,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    AlbumListItem(
                                                        album = album,
                                                        modifier = Modifier.clickable {
                                                            navController.navigate(AlbumNav(albumId = album.id))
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

                    item {
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }

        SongMultiSelectActionBar(
            visible = multiSelect.isActive && selectedTab == 1,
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
