package com.rcmiku.music.ui.components

import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton

import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.OutlinedButton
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
import com.rcmiku.music.playback.BiliCandidate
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
    onPickBiliCandidate: ((BiliCandidate) -> Unit)? = null
) {
    if (!openBottomSheet || (songId <= 0L && onPickBiliCandidate == null)) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val controller = LocalPlayerController.current.controller
    val customSources by remember { CustomAudioSourceStore.observeAll(context) }
        .collectAsState(initial = emptyMap())
    val activeOverride = if (songId > 0L) customSources[songId] else null
    val highlightedBvid = activeBiliBvid ?: activeOverride?.bvid

    val defaultKeyword = remember(songTitle, artistName) {
        listOf(songTitle.trim(), artistName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
    }
    var searchKeyword by remember(songId, defaultKeyword) { mutableStateOf(defaultKeyword) }
    var searchTrigger by remember(songId) { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<BiliCandidate>>(emptyList()) }

    LaunchedEffect(openBottomSheet, songId, searchTrigger) {
        val query = searchKeyword.trim().ifBlank { defaultKeyword }
        if (query.isBlank()) {
            candidates = emptyList()
            errorMsg = "请输入关键词搜索 B 站候选"
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        errorMsg = null
        BiliAudioFallbackClient.searchCandidates(
            songTitle = songTitle.ifBlank { query },
            artistName = artistName,
            targetDurationSec = (durationMs / 1000L).toInt().coerceAtLeast(0),
            maxResults = 6,
            keywordOverride = query
        ).onSuccess { list ->
            candidates = list
            isLoading = false
        }.onFailure { err ->
            errorMsg = err.message ?: "搜索 B 站候选失败"
            isLoading = false
        }
    }

    val applySource: (BiliCandidate?) -> Unit = { candidate ->
        if (onPickBiliCandidate != null && candidate != null) {
            onPickBiliCandidate(candidate)
            Toast.makeText(context, "已切换 B 站版本：${candidate.author}", Toast.LENGTH_SHORT).show()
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
                        putInt(MediaSessionConstants.EXTRA_BILI_DURATION_SEC, candidate.durationSec)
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
                            durationSec = candidate.durationSec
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
                    text = if (activeOverride != null) {
                        "当前已使用：${activeOverride.title}"
                    } else {
                        "当前歌曲：${songTitle.ifBlank { "未知歌曲" }} · 默认网易云源"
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
                    placeholder = { Text("自定义搜索关键词（如歌名/现场版）") },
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
                            .heightIn(max = 380.dp)
                    ) {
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
                                    if (isSelected) {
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
