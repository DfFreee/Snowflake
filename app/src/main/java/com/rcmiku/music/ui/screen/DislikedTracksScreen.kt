package com.rcmiku.music.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.rcmiku.music.data.DislikedTrack
import com.rcmiku.music.data.DislikedTrackFilter
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.DislikedTrackSortOrder
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.icons.LibraryMusic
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

    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(DislikedTrackSortOrder.RECENT) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val displayTracks = remember(allTracks, query, sortOrder) {
        DislikedTrackFilter.filterAndSort(allTracks, query, sortOrder)
    }

    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                title = {
                    Text(
                        if (multiSelectMode) "已选 ${selectedIds.size} 首" else "屏蔽歌曲管理"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (multiSelectMode) {
                            multiSelectMode = false
                            selectedIds = emptySet()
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
                    if (allTracks.isNotEmpty()) {
                        if (multiSelectMode) {
                            TextButton(onClick = {
                                selectedIds = if (selectedIds.size == displayTracks.size) {
                                    emptySet()
                                } else {
                                    displayTracks.mapTo(LinkedHashSet()) { it.songId }
                                }
                            }) {
                                Text(if (selectedIds.size == displayTracks.size) "取消全选" else "全选")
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
                                selectedIds = emptySet()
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
            if (showSearch && !multiSelectMode) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("搜索歌名或歌手") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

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
                // Summary glass card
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
                            Column {
                                Text(
                                    text = "已屏蔽 ${allTracks.size} 首歌曲",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "这些歌曲不会出现在日推与心动队列中",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (allTracks.isNotEmpty() && !multiSelectMode) {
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

                // Sort chips
                if (allTracks.isNotEmpty()) {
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
                            if (multiSelectMode && selectedIds.isNotEmpty()) {
                                Button(onClick = {
                                    val idsToRestore = selectedIds
                                    multiSelectMode = false
                                    selectedIds = emptySet()
                                    scope.launch {
                                        DislikedTrackRepository.removeBatch(context, idsToRestore)
                                        DislikeFeedbackBus.showMessage("已恢复 ${idsToRestore.size} 首歌曲")
                                    }
                                }) {
                                    Text("恢复所选 (${selectedIds.size})")
                                }
                            }
                        }
                    }
                }

                if (displayTracks.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = HeartBroken,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (allTracks.isEmpty()) "暂无已屏蔽曲目" else "未找到匹配的屏蔽歌曲",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(displayTracks, key = { it.songId }) { track ->
                        val checked = track.songId in selectedIds
                        SnowflakeGlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            borderWidth = 0.75.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (multiSelectMode) {
                                            selectedIds = if (checked) {
                                                selectedIds - track.songId
                                            } else {
                                                selectedIds + track.songId
                                            }
                                        }
                                    },
                                    onLongClick = {
                                        if (!multiSelectMode) {
                                            multiSelectMode = true
                                            selectedIds = setOf(track.songId)
                                        }
                                    }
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
                                        onCheckedChange = { isChecked ->
                                            selectedIds = if (isChecked) {
                                                selectedIds + track.songId
                                            } else {
                                                selectedIds - track.songId
                                            }
                                        }
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = HeartBroken,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.artist} · ${formatDislikeTimestamp(track.timestamp)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (!multiSelectMode) {
                                    TextButton(onClick = {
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
                                    }) {
                                        Text("恢复")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空全部屏蔽歌曲") },
            text = { Text("确定要恢复全部 ${allTracks.size} 首已屏蔽曲目吗？") },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    scope.launch {
                        DislikedTrackRepository.clear(context)
                        DislikeFeedbackBus.showMessage("已清空全部屏蔽歌曲")
                    }
                }) {
                    Text("确定清空")
                }
            }
        )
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
