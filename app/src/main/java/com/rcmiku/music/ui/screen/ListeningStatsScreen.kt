package com.rcmiku.music.ui.screen

import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.data.ListeningStatsSortBy
import com.rcmiku.music.data.ListeningTrackStat
import com.rcmiku.music.data.LocalListeningStatsStore
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.toMediaItem
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningStatsScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaController = LocalPlayerController.current.controller
    val bottomPadding = LocalBottomContentPadding.current
    val stats by remember { LocalListeningStatsStore.observe(context) }
        .collectAsState(initial = com.rcmiku.music.data.LocalListeningStats())
    var showClearConfirm by remember { mutableStateOf(false) }
    var sortByName by rememberSaveable { mutableStateOf(ListeningStatsSortBy.DURATION.name) }
    val sortBy = remember(sortByName) {
        runCatching { ListeningStatsSortBy.valueOf(sortByName) }
            .getOrDefault(ListeningStatsSortBy.DURATION)
    }

    val todayKey = LocalListeningStatsStore.todayDateKey()
    val todaySeconds = stats.dailySeconds[todayKey] ?: 0L
    val sevenDaySeries = remember(stats, todayKey) {
        LocalListeningStatsStore.last7DaysSeries(stats, todayKey)
    }
    val weekSeconds = remember(sevenDaySeries) { sevenDaySeries.sumOf { it.second } }
    val topTracks = remember(stats, sortBy) {
        LocalListeningStatsStore.topTracks(stats, sortBy = sortBy, limit = 20)
    }

    val ncmSec = stats.sourceSeconds[LocalListeningStatsStore.SOURCE_NETEASE] ?: 0L
    val biliSec = stats.sourceSeconds[LocalListeningStatsStore.SOURCE_BILIBILI] ?: 0L
    val localSec = stats.sourceSeconds[LocalListeningStatsStore.SOURCE_LOCAL] ?: 0L
    val sourceTotal = (ncmSec + biliSec + localSec).coerceAtLeast(1L)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = { AdaptiveTopAppBarTitle("听歌统计") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = stats.totalSeconds > 0L || stats.totalPlays > 0,
                        onClick = { showClearConfirm = true }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "清空统计"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp,
                bottom = bottomPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 4-cell overview card
            item(key = "overview_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTileCard(
                            label = "今日听歌",
                            value = LocalListeningStatsStore.formatDurationZh(todaySeconds),
                            modifier = Modifier.weight(1f)
                        )
                        StatTileCard(
                            label = "近 7 天",
                            value = LocalListeningStatsStore.formatDurationZh(weekSeconds),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTileCard(
                            label = "累计总时长",
                            value = LocalListeningStatsStore.formatDurationZh(stats.totalSeconds),
                            modifier = Modifier.weight(1f)
                        )
                        StatTileCard(
                            label = "累计播放曲次",
                            value = "${stats.totalPlays} 次",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Pure Canvas 7-day bar chart
            item(key = "seven_day_chart") {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "近 7 天听歌时长",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val maxSec = (sevenDaySeries.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(60L)
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val tertiaryColor = MaterialTheme.colorScheme.tertiary
                        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sevenDaySeries.forEach { (_, sec) ->
                                val minsText = if (sec == 0L) "0" else if (sec < 60L) "<1m" else "${sec / 60}m"
                                Text(
                                    text = minsText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1
                                )
                            }
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(128.dp)
                        ) {
                            val count = sevenDaySeries.size.coerceAtLeast(1)
                            val slotWidth = size.width / count
                            val barWidth = (slotWidth * 0.52f).coerceAtLeast(10f)
                            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
                            sevenDaySeries.forEachIndexed { idx, (_, sec) ->
                                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(left, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = corner
                                )
                                val ratio = (sec.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                                val barHeight = if (sec > 0L) {
                                    (size.height * ratio).coerceAtLeast(12f)
                                } else 0f
                                if (barHeight > 0f) {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            listOf(primaryColor, tertiaryColor)
                                        ),
                                        topLeft = Offset(left, size.height - barHeight),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = corner
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sevenDaySeries.forEachIndexed { idx, (dateKey, _) ->
                                val shortLabel = if (idx == 6) {
                                    "今日"
                                } else {
                                    dateKey.takeLast(5).replace("-", "/")
                                }
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (idx == 6) FontWeight.Bold else FontWeight.Normal,
                                    color = if (idx == 6) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Source distribution bar
            item(key = "source_distribution") {
                val isDark = LocalEffectiveDarkTheme.current
                val ncmColor = if (isDark) Color(0xFFFF6B6B) else Color(0xFFE53935)
                val biliColor = if (isDark) Color(0xFF4FC3F7) else Color(0xFF0288D1)
                val localColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF2E7D32)
                val (ncmPct, biliPct, localPct) = remember(ncmSec, biliSec, localSec) {
                    computeSourcePercentages(ncmSec, biliSec, localSec)
                }
                val hasAnySourceData = ncmSec > 0L || biliSec > 0L || localSec > 0L

                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "音源分布",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasAnySourceData) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (ncmSec > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .weight(ncmSec.toFloat() / sourceTotal.toFloat())
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ncmColor)
                                    )
                                }
                                if (biliSec > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .weight(biliSec.toFloat() / sourceTotal.toFloat())
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(biliColor)
                                    )
                                }
                                if (localSec > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .weight(localSec.toFloat() / sourceTotal.toFloat())
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(localColor)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
                            )
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourceLegendRow("网易云", ncmSec, ncmPct, ncmColor)
                            SourceLegendRow("B站", biliSec, biliPct, biliColor)
                            SourceLegendRow("本地", localSec, localPct, localColor)
                        }
                    }
                }
            }

            item(key = "top_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "本地最常听 Top 20",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        borderWidth = 0.5.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SortModeChip(
                                label = "按时长",
                                selected = sortBy == ListeningStatsSortBy.DURATION,
                                onClick = { sortByName = ListeningStatsSortBy.DURATION.name }
                            )
                            SortModeChip(
                                label = "按次数",
                                selected = sortBy == ListeningStatsSortBy.PLAY_COUNT,
                                onClick = { sortByName = ListeningStatsSortBy.PLAY_COUNT.name }
                            )
                        }
                    }
                }
            }

            if (topTracks.isEmpty()) {
                item(key = "top_empty") {
                    SnowflakeGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "开始听歌后，这里会自动记录你的纯本地听歌榜单与时长（绝不上传）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(topTracks, key = { _, it -> "stat_track_${it.mediaId}" }) { idx, track ->
                    TopTrackStatRow(
                        rank = idx + 1,
                        track = track,
                        sortBy = sortBy,
                        onClick = {
                            val playTargetId = track.rawMediaId.ifBlank { track.mediaId }
                            val biliRef = BiliMediaId.parseRef(playTargetId)
                            val onlineId = LocalMediaId.parseOnlineSongId(playTargetId)
                            when {
                                biliRef != null -> {
                                    IntelligenceModeState.setActive(false)
                                    val item = BiliFavoriteTrack(
                                        bvid = biliRef.bvid,
                                        title = track.title,
                                        author = track.artist,
                                        coverUrl = track.coverUrl,
                                        cid = biliRef.cid
                                    ).toMediaItem()
                                    mediaController?.let { c ->
                                        c.setMediaItems(listOf(item))
                                        c.playMediaAt(0)
                                    }
                                }
                                onlineId != null -> {
                                    val song = Song(
                                        id = onlineId,
                                        name = track.title,
                                        ar = listOf(Artist(name = track.artist)),
                                        al = SongAlbum(picUrl = track.coverUrl)
                                    )
                                    mediaController?.addSong(song)
                                }
                                else -> {
                                    Toast.makeText(context, "请在本地音乐页播放该本地文件", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空听歌统计") },
            text = { Text("确定要清空全部纯本地听歌统计记录吗？此操作无法撤销。") },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        scope.launch {
                            LocalListeningStatsStore.clear(context)
                            Toast.makeText(context, "已清空听歌统计", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text("确定清空", color = MaterialTheme.colorScheme.error) }
            }
        )
    }
}

@Composable
private fun StatTileCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Computes integer percentages for Netease / Bilibili / Local listening seconds
 * using the Largest Remainder Method so non-empty inputs always sum to exactly 100.
 */
fun computeSourcePercentages(
    ncmSec: Long,
    biliSec: Long,
    localSec: Long
): Triple<Int, Int, Int> {
    val values = longArrayOf(
        ncmSec.coerceAtLeast(0L),
        biliSec.coerceAtLeast(0L),
        localSec.coerceAtLeast(0L)
    )
    val total = values.sum()
    if (total <= 0L) return Triple(0, 0, 0)

    val floors = IntArray(3)
    val remainders = LongArray(3)
    var floorSum = 0
    for (i in 0..2) {
        val scaled = values[i] * 100L
        val floorVal = (scaled / total).toInt()
        floors[i] = floorVal
        floorSum += floorVal
        remainders[i] = scaled % total
    }
    var remaining = 100 - floorSum
    val order = listOf(0, 1, 2).sortedWith(
        compareByDescending<Int> { remainders[it] }
            .thenByDescending { values[it] }
    )
    for (idx in order) {
        if (remaining <= 0) break
        floors[idx] += 1
        remaining--
    }
    return Triple(floors[0], floors[1], floors[2])
}

@Composable
private fun SourceLegendRow(
    label: String,
    seconds: Long,
    percent: Int,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${LocalListeningStatsStore.formatDurationZh(seconds)} ·",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SortModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fgColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1
        )
    }
}

@Composable
private fun TopTrackStatRow(
    rank: Int,
    track: ListeningTrackStat,
    sortBy: ListeningStatsSortBy,
    onClick: () -> Unit
) {
    SnowflakeGlassSurface(
        shape = RoundedCornerShape(16.dp),
        borderWidth = 0.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(24.dp)
            )
            AsyncImage(
                model = track.coverUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title.ifBlank { "未知曲目" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val badgeLabel = when (track.sourceType) {
                        LocalListeningStatsStore.SOURCE_BILIBILI -> "B站源"
                        LocalListeningStatsStore.SOURCE_LOCAL -> "本地"
                        else -> null
                    }
                    if (badgeLabel != null) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    val durationText = LocalListeningStatsStore.formatTrackDurationZh(track.totalSeconds)
                    val statsText = when (sortBy) {
                        ListeningStatsSortBy.DURATION -> "$durationText · ${track.playCount} 次"
                        ListeningStatsSortBy.PLAY_COUNT -> "${track.playCount} 次 · $durationText"
                    }
                    Text(
                        text = "${track.artist.ifBlank { "未知" }} · $statsText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
