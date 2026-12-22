package com.rcmiku.music.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedArtist
import com.rcmiku.music.data.DislikedTrack
import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.DislikedTrackSortOrder
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.Artist
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DislikedTracksScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allTracks by remember { DislikedTrackRepository.observeTracks(context) }
        .collectAsState(initial = emptyList())
    val allArtists by remember { DislikedTrackRepository.observeArtists(context) }
        .collectAsState(initial = emptyList())

    var activeTab by remember { mutableIntStateOf(0) } // 0 = songs, 1 = artists
    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(DislikedTrackSortOrder.RECENT) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedSongIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedArtistIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val displayTracks = remember(allTracks, query, sortOrder) {
        DislikedTrackFilter.filterAndSort(allTracks, query, sortOrder)
    }
    val displayArtists = remember(allArtists, query, sortOrder) {
        DislikedTrackFilter.filterAndSortArtists(allArtists, query, sortOrder)
    }

    val isSongTab = activeTab == 0
    val currentTotalCount = if (isSongTab) allTracks.size else allArtists.size
    val currentSelectedCount = if (isSongTab) selectedSongIds.size else selectedArtistIds.size
    val currentDisplayCount = if (isSongTab) displayTracks.size else displayArtists.size

    val exitMultiSelect = {
        multiSelectMode = false
        selectedSongIds = emptySet()
        selectedArtistIds = emptySet()
    }

    val bottomContentPadding = LocalBottomContentPadding.current
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                title = {
                    Text(
                        if (multiSelectMode) {
                            if (isSongTab) "已选 $currentSelectedCount 首" else "已选 $currentSelectedCount 位"
                        } else {
                            "屏蔽管理"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (multiSelectMode) {
                            exitMultiSelect()
                        } else {
                            navController.navigateUp()
                        }
                    }) {
                        Icon(
                            imageVector = if (multiSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    if (currentTotalCount > 0) {
                        if (multiSelectMode) {
                            TextButton(onClick = {
                                if (isSongTab) {
                                    selectedSongIds = if (selectedSongIds.size == displayTracks.size) {
                                        emptySet()
                                    } else {
                                        displayTracks.mapTo(LinkedHashSet()) { it.songId }
                                    }
                                } else {
                                    selectedArtistIds = if (selectedArtistIds.size == displayArtists.size) {
                                        emptySet()
                                    } else {
                                        displayArtists.mapTo(LinkedHashSet()) { it.artistId }
                                    }
                                }
                            }) {
                                Text(if (currentSelectedCount == currentDisplayCount && currentDisplayCount > 0) "取消全选" else "全选")
                            }
                        } else {
                            IconButton(onClick = {
                                showSearch = !showSearch
                                if (!showSearch) query = ""
                            }) {
                                Icon(
                                    imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = "搜索"
                                )
                            }
                            TextButton(onClick = {
                                multiSelectMode = true
                                selectedSongIds = emptySet()
                                selectedArtistIds = emptySet()
                            }) {
                                Text("多选")
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = {
                        if (activeTab != 0) {
                            activeTab = 0
                            exitMultiSelect()
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    label = { Text("屏蔽歌曲 (${allTracks.size})", maxLines = 1) }
                )
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = {
                        if (activeTab != 1) {
                            activeTab = 1
                            exitMultiSelect()
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    label = { Text("屏蔽歌手 (${allArtists.size})", maxLines = 1) }
                )
            }

            if (showSearch && !multiSelectMode) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(if (isSongTab) "搜索歌名或歌手" else "搜索歌手名") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                modifier = Modifier.weight(1f),
                label = "dislikedTabTransition"
            ) { tabSnapshot ->
                val tabIsSong = tabSnapshot == 0
                val tabTotalCount = if (tabIsSong) allTracks.size else allArtists.size
                val tabSelectedCount = if (tabIsSong) selectedSongIds.size else selectedArtistIds.size
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (tabIsSong) {
                                        "已屏蔽 ${allTracks.size} 首歌曲"
                                    } else {
                                        "已屏蔽 ${allArtists.size} 位歌手"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (tabIsSong) {
                                        "这些歌曲不会出现在日推与心动队列中"
                                    } else {
                                        "这些歌手的作品不会出现在日推与心动队列中"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (tabTotalCount > 0 && !multiSelectMode) {
                                OutlinedButton(onClick = { showClearConfirm = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("清空全部")
                                }
                            }
                        }
                    }
                }

                if (tabTotalCount > 0) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DislikedTrackSortOrder.entries.forEach { order ->
                                FilterChip(
                                    selected = sortOrder == order,
                                    onClick = { sortOrder = order },
                                    label = { Text(order.label) }
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            if (multiSelectMode && tabSelectedCount > 0) {
                                Button(onClick = {
                                    if (tabIsSong) {
                                        val idsToRestore = selectedSongIds
                                        exitMultiSelect()
                                        scope.launch {
                                            DislikedTrackRepository.removeBatch(context, idsToRestore)
                                            DislikeFeedbackBus.showMessage("已恢复 ${idsToRestore.size} 首歌曲")
                                        }
                                    } else {
                                        val idsToRestore = selectedArtistIds
                                        exitMultiSelect()
                                        scope.launch {
                                            DislikedTrackRepository.removeArtistsBatch(context, idsToRestore)
                                            DislikeFeedbackBus.showMessage("已恢复 ${idsToRestore.size} 位歌手")
                                        }
                                    }
                                }) {
                                    Text("恢复所选 ($tabSelectedCount)")
                                }
                            }
                        }
                    }
                }

                if (tabIsSong) {
                    if (displayTracks.isEmpty()) {
                        item(key = "empty_songs") {
                            EmptyDislikedState(
                                icon = HeartBroken,
                                text = if (allTracks.isEmpty()) "暂无已屏蔽曲目" else "未找到匹配的屏蔽歌曲"
                            )
                        }
                    } else {
                        items(displayTracks, key = { "song_${it.songId}" }) { track ->
                            val checked = track.songId in selectedSongIds
                            DislikedRowCard(
                                title = track.title,
                                subtitle = "${track.artist} · ${formatDislikeTimestamp(track.timestamp)}",
                                icon = HeartBroken,
                                multiSelectMode = multiSelectMode,
                                checked = checked,
                                modifier = Modifier.animateItem(),
                                onToggle = {
                                    selectedSongIds = if (checked) {
                                        selectedSongIds - track.songId
                                    } else {
                                        selectedSongIds + track.songId
                                    }
                                },
                                onLongPress = {
                                    if (!multiSelectMode) {
                                        multiSelectMode = true
                                        selectedSongIds = setOf(track.songId)
                                    }
                                },
                                onRestore = {
                                    scope.launch {
                                        DislikedTrackRepository.remove(context, track.songId)
                                        DislikeFeedbackBus.showMessage(
                                            message = "已恢复「${track.title}」",
                                            actionLabel = "撤回",
                                            onAction = {
                                                scope.launch {
                                                    DislikedTrackRepository.add(context, track)
                                                }
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                } else {
                    if (displayArtists.isEmpty()) {
                        item(key = "empty_artists") {
                            EmptyDislikedState(
                                icon = Artist,
                                text = if (allArtists.isEmpty()) "暂无已屏蔽歌手\n长按播放页碎心或歌曲菜单可屏蔽" else "未找到匹配的屏蔽歌手"
                            )
                        }
                    } else {
                        items(displayArtists, key = { "artist_${it.artistId}" }) { artist ->
                            val checked = artist.artistId in selectedArtistIds
                            DislikedRowCard(
                                title = artist.artistName,
                                subtitle = "屏蔽于 ${formatDislikeTimestamp(artist.timestamp)}",
                                icon = Artist,
                                isCircleIcon = true,
                                multiSelectMode = multiSelectMode,
                                checked = checked,
                                modifier = Modifier.animateItem(),
                                onToggle = {
                                    selectedArtistIds = if (checked) {
                                        selectedArtistIds - artist.artistId
                                    } else {
                                        selectedArtistIds + artist.artistId
                                    }
                                },
                                onLongPress = {
                                    if (!multiSelectMode) {
                                        multiSelectMode = true
                                        selectedArtistIds = setOf(artist.artistId)
                                    }
                                },
                                onRestore = {
                                    scope.launch {
                                        DislikedTrackRepository.removeArtist(context, artist.artistId)
                                        DislikeFeedbackBus.showMessage(
                                            message = "已恢复歌手「${artist.artistName}」",
                                            actionLabel = "撤回",
                                            onAction = {
                                                scope.launch {
                                                    DislikedTrackRepository.addArtist(context, artist)
                                                }
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(24.dp))
                }
            }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(if (isSongTab) "清空全部屏蔽歌曲" else "清空全部屏蔽歌手") },
            text = {
                Text(
                    if (isSongTab) {
                        "确定要恢复全部 ${allTracks.size} 首已屏蔽曲目吗？"
                    } else {
                        "确定要恢复全部 ${allArtists.size} 位已屏蔽歌手吗？"
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    scope.launch {
                        if (isSongTab) {
                            DislikedTrackRepository.clear(context)
                            DislikeFeedbackBus.showMessage("已清空全部屏蔽歌曲")
                        } else {
                            DislikedTrackRepository.clearArtists(context)
                            DislikeFeedbackBus.showMessage("已清空全部屏蔽歌手")
                        }
                    }
                }) {
                    Text("确定清空")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DislikedRowCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isCircleIcon: Boolean = false,
    multiSelectMode: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(18.dp),
        borderWidth = 0.75.dp,
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (multiSelectMode) onToggle()
                },
                onLongClick = onLongPress
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (multiSelectMode) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggle() }
                )
            } else {
                Surface(
                    shape = if (isCircleIcon) CircleShape else RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!multiSelectMode) {
                TextButton(onClick = onRestore) {
                    Text("恢复")
                }
            }
        }
    }
}

@Composable
private fun EmptyDislikedState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

private fun formatDislikeTimestamp(timestampMs: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) {
        "今天 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
    } else {
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(timestampMs))
    }
}
