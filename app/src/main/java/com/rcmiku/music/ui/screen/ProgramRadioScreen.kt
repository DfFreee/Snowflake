package com.rcmiku.music.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.WallpaperZone
import com.rcmiku.music.appearance.rememberAdaptiveBareTextStyle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.utils.DisplayTextSanitizer
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.setRadioPlaylist
import com.rcmiku.music.ui.components.RadioListItem
import com.rcmiku.music.ui.components.RadioThumbnailImage
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import com.rcmiku.music.ui.icons.DragHandle
import com.rcmiku.music.ui.icons.PlayArrow
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.utils.formatPlayCount
import com.rcmiku.music.viewModel.ProgramRadioScreenViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ProgramRadioScreen(
    navController: NavController,
    programRadioScreenViewModel: ProgramRadioScreenViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val radioInfo by programRadioScreenViewModel.radioInfo.collectAsState()
    val infoError by programRadioScreenViewModel.infoError.collectAsState()
    val isSubscribed by programRadioScreenViewModel.isSubscribed.collectAsState()
    val sortAsc by programRadioScreenViewModel.sortAsc.collectAsState()
    val isRefreshing by programRadioScreenViewModel.isRefreshing.collectAsState()
    val radioList = programRadioScreenViewModel.radioList.collectAsLazyPagingItems()
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
    val listState = rememberLazyListState()
    val bottomContentPadding = LocalBottomContentPadding.current

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = {
                    AdaptiveTopAppBarTitle(stringResource(R.string.voice_list))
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
    ) { padding ->
        SnowflakePullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                programRadioScreenViewModel.refreshInfo()
                radioList.refresh()
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            val info = radioInfo
            when {
                info == null && infoError != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = infoError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(onClick = {
                                programRadioScreenViewModel.refreshInfo()
                                radioList.refresh()
                            }) { Text("重试") }
                        }
                    }
                }

                info == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                else -> {
                    val subtitle = buildString {
                        append("共 ${info.data.programCount} 期")
                        if (info.data.subCount > 0L) {
                            append(" · ${formatPlayCount(info.data.subCount.toDouble())} 人订阅")
                        }
                        if (info.data.playCount > 0.0) {
                            append(" · ${formatPlayCount(info.data.playCount)} 次播放")
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    RadioThumbnailImage(url = info.data.picUrl)
                                    FilledIconButton(
                                        modifier = Modifier.size(48.dp),
                                        onClick = {
                                            radioList.itemSnapshotList.items.let { items ->
                                                if (items.isNotEmpty()) {
                                                    mediaController?.setRadioPlaylist(items)
                                                    mediaController?.playMediaAt()
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(PlayArrow, contentDescription = null)
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                val headerTitleBare = rememberAdaptiveBareTextStyle(WallpaperZone.TOP)
                                val headerDescBare = rememberAdaptiveBareTextStyle(WallpaperZone.MID)
                                val radioTitle = remember(info.data.name) { DisplayTextSanitizer.sanitize(info.data.name) }
                                val radioDesc = remember(info.data.desc) { DisplayTextSanitizer.sanitize(info.data.desc) }
                                Text(
                                    text = radioTitle,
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
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(
                                            horizontal = if (useMetaPill) 12.dp else 0.dp,
                                            vertical = if (useMetaPill) 4.dp else 0.dp
                                        )
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                if (radioDesc.isNotBlank()) {
                                    Text(
                                        text = radioDesc,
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
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isSubscribed) {
                                        SnowflakeSecondaryButton(
                                            highlighted = true,
                                            onClick = {
                                                scope.launch {
                                                    programRadioScreenViewModel.toggleSubscribe()
                                                        .onSuccess { sub ->
                                                            Toast.makeText(
                                                                context,
                                                                if (sub) "已订阅播客" else "已取消订阅",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                        .onFailure {
                                                            Toast.makeText(context, "操作失败，请先登录", Toast.LENGTH_SHORT).show()
                                                        }
                                                }
                                            }
                                        ) {
                                            Text("已订阅")
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    programRadioScreenViewModel.toggleSubscribe()
                                                        .onSuccess { sub ->
                                                            Toast.makeText(
                                                                context,
                                                                if (sub) "已订阅播客" else "已取消订阅",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                        .onFailure {
                                                            Toast.makeText(context, "操作失败，请先登录", Toast.LENGTH_SHORT).show()
                                                        }
                                                }
                                            }
                                        ) {
                                            Text("订阅")
                                        }
                                    }
                                    SnowflakeSecondaryButton(
                                        onClick = { programRadioScreenViewModel.toggleSortOrder() }
                                    ) {
                                        Icon(
                                            imageVector = DragHandle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.size(4.dp))
                                        Text(if (sortAsc) "正序" else "倒序")
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                            }
                        }

                        when (val refreshState = radioList.loadState.refresh) {
                            is LoadState.Loading -> {
                                if (radioList.itemCount == 0) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) { CircularProgressIndicator() }
                                    }
                                }
                            }

                            is LoadState.Error -> {
                                if (radioList.itemCount == 0) {
                                    item {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 32.dp, horizontal = 24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = refreshState.error.message ?: "加载节目列表失败",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Button(onClick = { radioList.retry() }) { Text("重试") }
                                        }
                                    }
                                }
                            }

                            is LoadState.NotLoading -> {
                                if (radioList.itemCount == 0) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "暂无可播放节目",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(radioList.itemCount) { index ->
                            radioList[index]?.let { item ->
                                RadioListItem(
                                    radio = item,
                                    isPlaying = isPlaying,
                                    isActive = currentMediaId == item.mainSong.id,
                                    modifier = Modifier.clickable {
                                        radioList.itemSnapshotList.items.let { items ->
                                            mediaController?.setRadioPlaylist(items)
                                            mediaController?.playMediaAtId(item.mainSong.id)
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
