package com.rcmiku.music.ui.components

import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton

import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.BiliSourceOverride
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.playback.BiliAudioFallbackClient
import com.rcmiku.music.playback.BiliAudioMatcher
import com.rcmiku.music.playback.BiliCandidate
import com.rcmiku.music.playback.BiliVideoPage
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSourcePickerBottomSheet(
    song: Song? = null,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
    songId: Long = song?.id ?: 0L,
    songTitle: String = song?.name.orEmpty(),
    artistName: String = song?.ar?.joinToString(" / ") { it.name }.orEmpty(),
    durationMs: Long = song?.dt ?: 0L,
    activeBiliBvid: String? = null,
    onPickBiliCandidate: ((BiliCandidate) -> Unit)? = null,
    onPickBiliPage: ((BiliCandidate, BiliVideoPage?, Int) -> Unit)? = null
) {
    if (!openBottomSheet || (songId <= 0L && onPickBiliCandidate == null && onPickBiliPage == null)) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val controller = LocalPlayerController.current.controller
    val customSources by remember { CustomAudioSourceStore.observeAll(context) }
        .collectAsState(initial = emptyMap())
    val activeOverride = if (songId > 0L) customSources[songId] else null
    val highlightedBvid = activeBiliBvid ?: activeOverride?.bvid

    val defaultKeyword = remember(songTitle, artistName) {
        BiliAudioMatcher.buildCleanSearchKeyword(songTitle, artistName)
    }
    val quickChips = remember(songTitle, artistName) {
        BiliAudioMatcher.buildQuickSearchChips(songTitle, artistName)
    }
    var searchKeyword by remember(songId, defaultKeyword) { mutableStateOf(defaultKeyword) }
    var searchTrigger by remember(songId) { mutableIntStateOf(0) }
    var searchSeq by remember(songId) { mutableIntStateOf(0) }
    var activeQuery by remember(songId, defaultKeyword) { mutableStateOf(defaultKeyword) }
    var currentPage by remember(songId) { mutableIntStateOf(1) }
    var hasMorePages by remember(songId) { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<BiliCandidate>>(emptyList()) }
    var loadingPagesBvid by remember { mutableStateOf<String?>(null) }
    var partPickerCandidate by remember { mutableStateOf<BiliCandidate?>(null) }
    var partPickerPages by remember { mutableStateOf<List<BiliVideoPage>>(emptyList()) }

    val targetDurationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)

    val runSearch: (String, Int, Boolean) -> Unit = { rawQuery, page, append ->
        val query = rawQuery.trim().ifBlank { defaultKeyword }
        if (query.isBlank()) {
            candidates = emptyList()
            hasMorePages = false
            errorMsg = "请输入关键词或粘贴 BV 号搜索"
            isLoading = false
            isLoadingMore = false
        } else {
            val reqSeq = searchSeq + 1
            searchSeq = reqSeq
            val directBvid = BiliAudioMatcher.extractDirectBvid(query)
            val isCustom = !query.equals(defaultKeyword, ignoreCase = true) && directBvid == null
            if (append) {
                isLoadingMore = true
            } else {
                isLoading = true
                isLoadingMore = false
                errorMsg = null
                activeQuery = query
            }
            scope.launch {
                BiliAudioFallbackClient.searchCandidates(
                    songTitle = songTitle.ifBlank { query },
                    artistName = artistName,
                    targetDurationSec = targetDurationSec,
                    maxResults = 25,
                    keywordOverride = query,
                    page = page,
                    pageSize = 30,
                    strictDurationFilter = false,
                    isCustomKeyword = isCustom
                ).onSuccess { list ->
                    if (reqSeq != searchSeq) return@onSuccess
                    if (append) {
                        val existingKeys = candidates.map { it.bvid.lowercase() }.toSet()
                        val uniqueNew = list.filter { it.bvid.lowercase() !in existingKeys }
                        candidates = candidates + uniqueNew
                        currentPage = page
                        hasMorePages = directBvid == null && page < 5 && uniqueNew.isNotEmpty()
                        isLoadingMore = false
                    } else {
                        candidates = list
                        currentPage = 1
                        hasMorePages = directBvid == null && list.isNotEmpty()
                        isLoading = false
                    }
                }.onFailure { err ->
                    if (reqSeq != searchSeq) return@onFailure
                    if (append) {
                        isLoadingMore = false
                        Toast.makeText(context, err.message ?: "加载更多失败", Toast.LENGTH_SHORT).show()
                    } else {
                        errorMsg = err.message ?: "搜索 B 站候选失败"
                        hasMorePages = false
                        isLoading = false
                    }
                }
            }
        }
    }

    LaunchedEffect(openBottomSheet, songId, searchTrigger) {
        runSearch(searchKeyword, 1, false)
    }

    val commitSource: (BiliCandidate?, BiliVideoPage?, Int) -> Unit = { candidate, page, totalPages ->
        if (onPickBiliPage != null && candidate != null) {
            onPickBiliPage(candidate, page, totalPages)
            Toast.makeText(
                context,
                if (page != null && totalPages > 1) "已切换至 P${page.page}：${page.part}" else "已切换 B 站版本：${candidate.author}",
                Toast.LENGTH_SHORT
            ).show()
            onDismiss()
        } else if (onPickBiliCandidate != null && candidate != null) {
            val effectiveCandidate = if (page != null) {
                candidate.copy(
                    title = if (totalPages > 1) "P${page.page} ${page.part} · ${candidate.title}" else candidate.title,
                    durationSec = page.durationSec
                )
            } else candidate
            onPickBiliCandidate(effectiveCandidate)
            Toast.makeText(
                context,
                if (page != null && totalPages > 1) "已切换至 P${page.page}：${page.part}" else "已切换 B 站版本：${candidate.author}",
                Toast.LENGTH_SHORT
            ).show()
            onDismiss()
        } else scope.launch {
            val activeController = controller
            if (activeController != null) {
                val args = Bundle().apply {
                    putLong(MediaSessionConstants.EXTRA_SONG_ID, songId)
                    if (candidate != null) {
                        putString(MediaSessionConstants.EXTRA_BILI_BVID, candidate.bvid)
                        putString(MediaSessionConstants.EXTRA_BILI_TITLE, candidate.title)
                        putString(MediaSessionConstants.EXTRA_BILI_AUTHOR, candidate.author)
                        putInt(MediaSessionConstants.EXTRA_BILI_DURATION_SEC, page?.durationSec ?: candidate.durationSec)
                        if (page != null) {
                            putLong(MediaSessionConstants.EXTRA_BILI_CID, page.cid)
                            putInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, page.page)
                            putString(MediaSessionConstants.EXTRA_BILI_PART_TITLE, page.part)
                            putInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, totalPages)
                        }
                    }
                }
                activeController.sendCustomCommand(MediaSessionConstants.CommandApplyAudioSource, args)
            } else {
                // Fallback when MediaController is momentarily disconnected
                if (candidate != null) {
                    CustomAudioSourceStore.setOverride(
                        context = context,
                        songId = songId,
                        override = BiliSourceOverride(
                            bvid = candidate.bvid,
                            title = candidate.title,
                            author = candidate.author,
                            durationSec = page?.durationSec ?: candidate.durationSec,
                            cid = page?.cid,
                            pageIndex = page?.page ?: 0,
                            partTitle = page?.part.orEmpty(),
                            totalPages = if (page != null) totalPages else 0
                        )
                    )
                } else {
                    CustomAudioSourceStore.clearOverride(context, songId)
                }
            }
            val msg = if (candidate != null) {
                "已切换至 B 站音源：${candidate.author}"
            } else {
                "已恢复默认网易云源"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onDismiss()
        }
    }

    val applySource: (BiliCandidate?) -> Unit = { candidate ->
        if (candidate == null) {
            commitSource(null, null, 0)
        } else if (loadingPagesBvid == null) {
            loadingPagesBvid = candidate.bvid
            scope.launch {
                val pages = BiliAudioFallbackClient.fetchVideoPages(candidate.bvid).getOrDefault(emptyList())
                loadingPagesBvid = null
                if (pages.size > 1) {
                    partPickerCandidate = candidate
                    partPickerPages = pages
                } else {
                    commitSource(candidate, pages.firstOrNull(), pages.size)
                }
            }
        }
    }

    partPickerCandidate?.let { pickedCandidate ->
        BiliPartPickerBottomSheet(
            candidate = pickedCandidate,
            pages = partPickerPages,
            openBottomSheet = partPickerPages.isNotEmpty(),
            mode = BiliPartPickerMode.SOURCE_PICK,
            activeCid = activeOverride?.takeIf { it.bvid.equals(pickedCandidate.bvid, ignoreCase = true) }?.cid,
            onPickPage = { page, _ ->
                commitSource(pickedCandidate, page, partPickerPages.size)
            },
            onDismiss = {
                partPickerCandidate = null
                partPickerPages = emptyList()
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "切换音源（B 站公开音频）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buildString {
                        if (activeOverride != null) {
                            append("当前已使用：${activeOverride.title}")
                        } else {
                            append("当前歌曲：${songTitle.ifBlank { "未知歌曲" }} · 默认网易云源")
                        }
                        if (!isLoading && candidates.isNotEmpty()) {
                            append(" · 已匹配 ${candidates.size} 条")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchKeyword,
                    onValueChange = { searchKeyword = it },
                    placeholder = { Text("输入关键词或粘贴 BV 号搜索") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { searchTrigger += 1 }
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = { searchTrigger += 1 },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "重新搜索"
                    )
                }
            }

            if (quickChips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    quickChips.forEach { (label, kw) ->
                        val isActive = searchKeyword.trim().equals(kw, ignoreCase = true)
                        SnowflakeSecondaryButton(
                            highlighted = isActive,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            onClick = {
                                searchKeyword = kw
                                searchTrigger += 1
                            }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            if (activeOverride != null) {
                SnowflakeSecondaryButton(
                    onClick = { applySource(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("恢复默认网易云源")
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Text(
                                text = "正在匹配 B 站公开音频...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                errorMsg != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            SnowflakeSecondaryButton(onClick = { searchTrigger += 1 }) {
                                Text("重试搜索")
                            }
                        }
                    }
                }

                candidates.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "未找到合适的 B 站音频候选，试试修改关键词",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                    ) {
                        item(key = "result_count_header") {
                            Text(
                                text = "共匹配 ${candidates.size} 条结果（原曲与近时长优先）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        items(candidates, key = { it.bvid }) { item ->
                            val isSelected = highlightedBvid?.equals(item.bvid, ignoreCase = true) == true
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { applySource(item) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AsyncImage(
                                        model = item.coverUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp, 42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.author} · ${formatSeconds(item.durationSec)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (loadingPagesBvid == item.bvid) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else if (isSelected) {
                                        Text(
                                            text = "当前",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "pagination_footer") {
                            when {
                                isLoadingMore -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = "正在加载更多结果...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                hasMorePages -> {
                                    SnowflakeSecondaryButton(
                                        onClick = { runSearch(activeQuery, currentPage + 1, true) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp)
                                    ) {
                                        Text("加载更多结果", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "已显示全部结果",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(6.dp)) }
                    }
                }
            }
        }
    }
}

private fun formatSeconds(seconds: Int): String {
    if (seconds <= 0) return "--:--"
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}
