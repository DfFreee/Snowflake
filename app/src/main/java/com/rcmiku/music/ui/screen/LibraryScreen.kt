package com.rcmiku.music.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.ui.components.TopBar
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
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
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    navController: NavHostController,
    libraryScreenViewModel: LibraryScreenViewModel = hiltViewModel()
) {
    val ncmCookie by rememberPreference(ncmCookieKey, "")
    val userInfoBatchState by libraryScreenViewModel.userInfo.collectAsState()
    val favoriteSongState by libraryScreenViewModel.favoriteSong.collectAsState()
    val userPlaylists by libraryScreenViewModel.userPlaylists.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val scope = rememberCoroutineScope()
    var isStartingIntel by remember { mutableStateOf(false) }
    var playlistTab by rememberSaveable { mutableIntStateOf(0) } // 0 = created, 1 = collected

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
    val favoritePlaylistId = favoriteSongState?.data?.id
    val favoritePlaylist = userPlaylists.firstOrNull { it.id == favoritePlaylistId }
    val normalPlaylists = userPlaylists.filterNot { it.id == favoritePlaylistId }
    val createdPlaylists = normalPlaylists.filter { it.creator?.userId == userId }
    val collectedPlaylists = normalPlaylists.filter { it.creator?.userId != userId }

    val activePlaylists = remember(playlistTab, createdPlaylists, collectedPlaylists) {
        if (playlistTab == 0) createdPlaylists else collectedPlaylists
    }
    val playlistRows = remember(activePlaylists) { activePlaylists.chunked(2) }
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Frosted glass profile cabin
                userInfoBatchState?.let { userInfo ->
                    item(key = "profile_cabin") {
                        ProfileGlassCabin(
                            userInfo = userInfo,
                            likedCount = favoritePlaylist?.trackCount ?: 0,
                            createdCount = createdPlaylists.size,
                            collectedCount = collectedPlaylists.size
                        )
                    }
                }

                // 2. C-position Hero Favorite Playlist card with direct Intelligence Mode pill
                favoritePlaylist?.let { playlist ->
                    item(key = "favorite_hero") {
                        FavoriteHeroGlassCard(
                            playlist = playlist,
                            isStartingIntel = isStartingIntel,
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
                                        result.onSuccess { songs ->
                                            IntelligenceModeState.setActive(true)
                                            mediaController?.setPlaylist(songs)
                                            mediaController?.playMediaAt(0)
                                            DislikeFeedbackBus.showMessage("已开启心动模式（${songs.size} 首）")
                                        }.onFailure { err ->
                                            DislikeFeedbackBus.showMessage(err.message ?: "开启心动模式失败")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                // 3. Compact 2-column quick tiles
                item(key = "quick_tiles") {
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
                }

                // 4. Glass segmented toggle for playlists
                if (createdPlaylists.isNotEmpty() || collectedPlaylists.isNotEmpty()) {
                    item(key = "playlist_segmented") {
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
                    }

                    if (playlistRows.isEmpty()) {
                        item(key = "playlist_empty") {
                            SnowflakeGlassSurface(
                                shape = RoundedCornerShape(20.dp),
                                borderWidth = 0.6.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (playlistTab == 0) "暂无创建的歌单" else "暂无收藏的歌单",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = playlistRows,
                            key = { row -> "row_${playlistTab}_${row.first().id}" }
                        ) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                row.forEach { playlist ->
                                    PlaylistGridGlassCard(
                                        playlist = playlist,
                                        onClick = {
                                            navController.navigate(
                                                PlaylistNav(
                                                    playlistId = playlist.id,
                                                    limit = playlist.trackCount
                                                )
                                            )
                                        },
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

                item {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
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
                        model = profile.avatarUrl,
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
    isStartingIntel: Boolean,
    onOpenPlaylist: () -> Unit,
    onStartIntelligence: () -> Unit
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
                    model = playlist.picUrl.toCoverImageUrl(CoverImageSize.LIST),
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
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
                    text = stringResource(R.string.track_count, playlist.trackCount),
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
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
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

@Composable
private fun PlaylistGridGlassCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(20.dp),
        borderWidth = 0.75.dp,
        modifier = modifier.clickable(onClick = onClick)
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
                    model = playlist.picUrl.toCoverImageUrl(CoverImageSize.GRID),
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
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
            Column(
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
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
        }
    }
}
