package com.rcmiku.music.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.LibraryPlaylistRules
import com.rcmiku.music.data.LocalListeningStats
import com.rcmiku.music.data.LocalListeningStatsStore
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.setIntelligencePlaylist
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.ui.components.CreatePlaylistDialog
import com.rcmiku.music.ui.components.TopBar
import com.rcmiku.music.ui.components.rememberCrossfadeImageRequest
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.Login
import com.rcmiku.music.ui.icons.VipFill
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.utils.toCoverImageUrl
import com.rcmiku.music.viewModel.LibraryScreenViewModel
import com.rcmiku.ncmapi.model.Playlist
import com.rcmiku.ncmapi.model.UserInfoBatch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryScreen(
    navController: NavHostController,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    libraryScreenViewModel: LibraryScreenViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val ncmCookie by rememberPreference(ncmCookieKey, "")
    val userInfoBatchState by libraryScreenViewModel.userInfo.collectAsState()
    val favoriteSongState by libraryScreenViewModel.favoriteSong.collectAsState()
    val userPlaylists by libraryScreenViewModel.userPlaylists.collectAsState()
    val listeningStats by remember { LocalListeningStatsStore.observe(context) }
        .collectAsState(initial = LocalListeningStats())
    val todayKey = LocalListeningStatsStore.todayDateKey()
    val statsSubtitle = remember(listeningStats, todayKey) {
        val todayStr = LocalListeningStatsStore.formatDurationZh(listeningStats.dailySeconds[todayKey] ?: 0L)
        val totalStr = LocalListeningStatsStore.formatDurationZh(listeningStats.totalSeconds)
        "今日 $todayStr · 累计 $totalStr"
    }
    val localLikedIds by remember {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(initial = emptyList())
    val lifecycleOwner = LocalLifecycleOwner.current
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val scope = rememberCoroutineScope()
    var isStartingIntel by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var playlistTab by rememberSaveable { mutableIntStateOf(0) } // 0 = created, 1 = collected
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }
    var playlistPendingUnsub by remember { mutableStateOf<Playlist?>(null) }

    LaunchedEffect(ncmCookie) {
        if (ncmCookie.isNotEmpty()) {
            libraryScreenViewModel.fetchUserInfo()
        } else {
            libraryScreenViewModel.clear()
        }
    }

    LaunchedEffect(Unit) {
        if (ncmCookie.isNotEmpty()) {
            libraryScreenViewModel.refreshIfStale()
        }
    }

    DisposableEffect(lifecycleOwner, ncmCookie) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && ncmCookie.isNotEmpty()) {
                libraryScreenViewModel.refreshIfStale()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val userId = userInfoBatchState?.account?.profile?.userId ?: 0L
    val mergedLikedIds = remember(favoriteSongState, localLikedIds) {
        val remoteIds = favoriteSongState?.ids.orEmpty()
        if (remoteIds.isNotEmpty()) remoteIds else localLikedIds
    }
    val buckets = remember(userPlaylists, userId, mergedLikedIds) {
        LibraryPlaylistRules.resolveBuckets(
            allPlaylists = userPlaylists,
            currentUserId = userId,
            likedTrackIds = mergedLikedIds
        )
    }

    val favoritePlaylist = buckets.favoritePlaylist
    val createdPlaylists = buckets.createdPlaylists
    val collectedPlaylists = buckets.collectedPlaylists
    val bottomContentPadding = LocalBottomContentPadding.current

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopBar(navController = navController, titleRes = R.string.mine)
        }
    ) { padding ->
        if (ncmCookie.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding(), bottom = bottomContentPadding)
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompactLibraryTile(
                        title = stringResource(R.string.local_music),
                        subtitle = "扫描本地无损音频",
                        icon = LibraryMusic,
                        onClick = { navController.navigate(Screen.LocalMusic.route) },
                        modifier = Modifier.weight(1f)
                    )
                    CompactLibraryTile(
                        title = "屏蔽管理",
                        subtitle = "歌曲与歌手黑名单",
                        icon = HeartBroken,
                        onClick = { navController.navigate(Screen.DislikedTracks.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
                CompactLibraryTile(
                    title = "听歌统计",
                    subtitle = statsSubtitle,
                    icon = GraphicEq,
                    onClick = { navController.navigate(Screen.ListeningStats.route) },
                    modifier = Modifier.fillMaxWidth()
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .padding(horizontal = 18.dp)
                            .fillMaxWidth()
                            .clickable { navController.navigate(Screen.Login.route) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    imageVector = Login,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.click_to_login),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "登录后同步红心、歌单与心动模式",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            SnowflakePullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    scope.launch {
                        libraryScreenViewModel.fetchUserInfo()
                        delay(800)
                        isRefreshing = false
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
            ) {
                val listState = rememberLazyListState()
                var hasSnappedToTopOnLoad by rememberSaveable { mutableStateOf(false) }
                val hasTopCabin = userInfoBatchState != null || favoritePlaylist != null
                LaunchedEffect(hasTopCabin) {
                    if (hasTopCabin && !hasSnappedToTopOnLoad && !listState.isScrollInProgress) {
                        hasSnappedToTopOnLoad = true
                        listState.scrollToItem(0)
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 8.dp,
                        bottom = bottomContentPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "library_top_anchor") {
                        Spacer(Modifier.height(0.dp))
                    }
                    userInfoBatchState?.let { userInfo ->
                        item(key = "profile_cabin") {
                            ProfileGlassCabin(
                                userInfo = userInfo,
                                likedCount = buckets.likedCount,
                                createdCount = createdPlaylists.size,
                                collectedCount = collectedPlaylists.size
                            )
                        }
                    }

                    favoritePlaylist?.let { playlist ->
                        item(key = "favorite_hero") {
                            val coverSharedModifier = with(sharedTransitionScope) {
                                Modifier.sharedElement(
                                    state = rememberSharedContentState(key = playlist.id),
                                    animatedVisibilityScope = animatedContentScope,
                                    boundsTransform = AlbumArtBoundsTransform
                                )
                            }
                            FavoriteHeroGlassCard(
                                playlist = playlist,
                                displayCount = buckets.likedCount,
                                isStartingIntel = isStartingIntel,
                                coverModifier = coverSharedModifier,
                                onOpenPlaylist = {
                                    navController.navigate(
                                        PlaylistNav(
                                            playlistId = playlist.id,
                                            noCache = true
                                        )
                                    )
                                },
                                onStartIntelligence = {
                                    if (!isStartingIntel) {
                                        isStartingIntel = true
                                        val currentSongId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
                                        scope.launch {
                                            val result = libraryScreenViewModel.loadIntelligenceFromFavorite(
                                                playlist = playlist,
                                                currentSongId = currentSongId
                                            )
                                            isStartingIntel = false
                                            result.onSuccess { launch ->
                                                mediaController?.setIntelligencePlaylist(
                                                    songs = launch.songs,
                                                    sourceId = launch.playlistId,
                                                    seedPoolTracks = launch.seedPoolTracks
                                                )
                                                mediaController?.playMediaAt(0)
                                                DislikeFeedbackBus.showMessage("已开启心动模式（${launch.songs.size} 首）")
                                            }.onFailure { err ->
                                                DislikeFeedbackBus.showMessage(err.message ?: "开启心动模式失败")
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }

                    item(key = "quick_tiles") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CompactLibraryTile(
                                    title = stringResource(R.string.local_music),
                                    subtitle = "本地音频与混播",
                                    icon = LibraryMusic,
                                    onClick = { navController.navigate(Screen.LocalMusic.route) },
                                    modifier = Modifier.weight(1f)
                                )
                                CompactLibraryTile(
                                    title = "屏蔽管理",
                                    subtitle = "歌曲与歌手黑名单",
                                    icon = HeartBroken,
                                    onClick = { navController.navigate(Screen.DislikedTracks.route) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            CompactLibraryTile(
                                title = "我的播客",
                                subtitle = "已订阅与我创建的播客电台",
                                icon = LibraryMusic,
                                onClick = { navController.navigate(Screen.PodcastLibrary.route) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            CompactLibraryTile(
                                title = "听歌统计",
                                subtitle = statsSubtitle,
                                icon = GraphicEq,
                                onClick = { navController.navigate(Screen.ListeningStats.route) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item(key = "playlist_segmented") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SnowflakeGlassSurface(
                                shape = CircleShape,
                                borderWidth = 0.75.dp,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PlaylistSegmentChip(
                                        text = "创建的歌单 (${createdPlaylists.size})",
                                        selected = playlistTab == 0,
                                        onClick = { playlistTab = 0 },
                                        modifier = Modifier.weight(1f)
                                    )
                                    PlaylistSegmentChip(
                                        text = "收藏的歌单 (${collectedPlaylists.size})",
                                        selected = playlistTab == 1,
                                        onClick = { playlistTab = 1 },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            SnowflakeGlassSurface(
                                shape = CircleShape,
                                borderWidth = 0.75.dp,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { showCreateDialog = true }
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "新建歌单",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    item(key = "playlist_tab_content") {
                        AnimatedContent(
                            targetState = playlistTab,
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(180)) { dir * it / 5 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(tween(150)) { -dir * it / 5 } + fadeOut(tween(140)))
                            },
                            label = "libraryPlaylistTab"
                        ) { tab ->
                            val list = if (tab == 0) createdPlaylists else collectedPlaylists
                            if (list.isEmpty()) {
                                SnowflakeGlassSurface(
                                    shape = RoundedCornerShape(20.dp),
                                    borderWidth = 0.6.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp, horizontal = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (tab == 0) "暂无创建的歌单" else "暂无收藏的歌单",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (tab == 0) {
                                            Button(onClick = { showCreateDialog = true }) {
                                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("新建歌单")
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    list.chunked(2).forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            row.forEach { playlist ->
                                                val isOwned = LibraryPlaylistRules.canDeletePlaylist(playlist, userId)
                                                val coverSharedModifier = with(sharedTransitionScope) {
                                                    Modifier.sharedElement(
                                                        state = rememberSharedContentState(key = playlist.id),
                                                        animatedVisibilityScope = animatedContentScope,
                                                        boundsTransform = AlbumArtBoundsTransform
                                                    )
                                                }
                                                PlaylistGridGlassCard(
                                                    playlist = playlist,
                                                    isOwned = isOwned,
                                                    coverModifier = coverSharedModifier,
                                                    onClick = {
                                                        navController.navigate(
                                                            PlaylistNav(
                                                                playlistId = playlist.id,
                                                                limit = playlist.trackCount
                                                            )
                                                        )
                                                    },
                                                    onDelete = if (isOwned) {
                                                        { playlistPendingDelete = playlist }
                                                    } else null,
                                                    onUnsubscribe = if (!isOwned && !LibraryPlaylistRules.isLikedPlaylist(playlist, userId)) {
                                                        { playlistPendingUnsub = playlist }
                                                    } else null,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (row.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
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
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, isPrivate ->
                showCreateDialog = false
                scope.launch {
                    libraryScreenViewModel.createPlaylist(name, isPrivate)
                        .onSuccess {
                            Toast.makeText(context, "已创建歌单「$name」", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "创建歌单失败", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    playlistPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistPendingDelete = null },
            title = { Text("删除歌单") },
            text = { Text("确定要删除自建歌单「${target.name}」吗？此操作无法撤销。") },
            dismissButton = {
                TextButton(onClick = { playlistPendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    playlistPendingDelete = null
                    scope.launch {
                        libraryScreenViewModel.deletePlaylist(target, userId)
                            .onSuccess {
                                Toast.makeText(context, "已删除「${target.name}」", Toast.LENGTH_SHORT).show()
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

    playlistPendingUnsub?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistPendingUnsub = null },
            title = { Text("取消收藏歌单") },
            text = { Text("确定要取消收藏「${target.name}」吗？") },
            dismissButton = {
                TextButton(onClick = { playlistPendingUnsub = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    playlistPendingUnsub = null
                    scope.launch {
                        libraryScreenViewModel.unsubscribePlaylist(target.id)
                            .onSuccess {
                                Toast.makeText(context, "已取消收藏「${target.name}」", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "取消收藏失败", Toast.LENGTH_SHORT).show()
                            }
                    }
                }) {
                    Text("取消收藏")
                }
            }
        )
    }
}

@Composable
private fun ProfileGlassCabin(
    userInfo: UserInfoBatch,
    likedCount: Int,
    createdCount: Int,
    collectedCount: Int
) {
    val profile = userInfo.account.profile
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(66.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    AsyncImage(
                        model = rememberCrossfadeImageRequest(profile.avatarUrl),
                        contentDescription = profile.nickname,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .border(
                                width = 2.5.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color(0xFFB5E6FF),
                                        MaterialTheme.colorScheme.primary
                                    )
                                ),
                                shape = CircleShape
                            )
                    )
                    if (profile.vipType != 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                .padding(4.dp)
                        ) {
                            Icon(
                                imageVector = VipFill,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = profile.nickname,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (profile.signature.isNotBlank()) {
                        Text(
                            text = profile.signature,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "听见喜欢的每一帧旋律",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
            ) {
                Text(
                    text = "红心 $likedCount 首 · 创建 $createdCount · 收藏 $collectedCount",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FavoriteHeroGlassCard(
    playlist: Playlist,
    displayCount: Int,
    isStartingIntel: Boolean,
    onOpenPlaylist: () -> Unit,
    onStartIntelligence: () -> Unit,
    coverModifier: Modifier = Modifier
) {
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlaylist)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(64.dp)) {
                AsyncImage(
                    model = rememberCrossfadeImageRequest(playlist.picUrl.toCoverImageUrl(CoverImageSize.LIST)),
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = coverModifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = FavoriteFill,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.track_count, displayCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Button(
                onClick = onStartIntelligence,
                enabled = !isStartingIntel,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (isStartingIntel) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Favorite,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "心动模式",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CompactLibraryTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(20.dp),
        borderWidth = 0.75.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PlaylistSegmentChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGridGlassCard(
    playlist: Playlist,
    isOwned: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
    onUnsubscribe: (() -> Unit)?,
    modifier: Modifier = Modifier,
    coverModifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    SnowflakeGlassSurface(
        shape = RoundedCornerShape(20.dp),
        borderWidth = 0.75.dp,
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                if (onDelete != null || onUnsubscribe != null) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuExpanded = true
                }
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                AsyncImage(
                    model = rememberCrossfadeImageRequest(playlist.picUrl.toCoverImageUrl(CoverImageSize.GRID)),
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = coverModifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.track_count, playlist.trackCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onDelete != null || onUnsubscribe != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "更多",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (isOwned && onDelete != null) {
                                DropdownMenuItem(
                                    text = { Text("删除歌单", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    }
                                )
                            }
                            if (!isOwned && onUnsubscribe != null) {
                                DropdownMenuItem(
                                    text = { Text("取消收藏") },
                                    onClick = {
                                        menuExpanded = false
                                        onUnsubscribe()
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
