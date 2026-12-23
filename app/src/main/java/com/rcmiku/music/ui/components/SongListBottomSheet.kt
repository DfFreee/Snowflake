package com.rcmiku.music.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rcmiku.music.R
import com.rcmiku.music.ui.designsystem.SnowflakeSwitch
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.LibraryPlaylistRules
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.account.PlayManipulateType
import com.rcmiku.ncmapi.model.PlaylistV1
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.launch

@Composable
fun SongListBottomSheet(
    song: Song?,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
) {
    SongListBottomSheet(
        songs = remember(song) { listOfNotNull(song) },
        openBottomSheet = openBottomSheet,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongListBottomSheet(
    songs: List<Song>,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
    currentPlaylistId: Long? = null,
    onCompleted: (() -> Unit)? = null,
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val userId by rememberPreference(userIdKye, 0L)
    var playlists by remember { mutableStateOf<List<PlaylistV1>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var removeTargetPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isBatch = songs.size > 1
    val songIds = remember(songs) { songs.map { it.id }.filter { it > 0L }.distinct() }

    val hideAndDismiss: (Boolean) -> Unit = { notifyComplete ->
        scope.launch {
            runCatching { bottomSheetState.hide() }
            onDismiss()
            if (notifyComplete) onCompleted?.invoke()
        }
    }

    LaunchedEffect(openBottomSheet, songs) {
        if (openBottomSheet && userId > 0L) {
            isLoading = true
            val result = AccountApi.userPlaylistV1(
                userId = userId,
                trackIds = if (songIds.size == 1) songIds else emptyList()
            ).getOrNull()?.playlist.orEmpty()
            playlists = LibraryPlaylistRules.filterOwnedEditablePlaylists(result, userId)
            isLoading = false
        }
    }

    if (openBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { hideAndDismiss(false) },
            sheetState = bottomSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    text = if (isBatch) "将已选 ${songIds.size} 首歌曲添加到歌单" else "添加到歌单",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )

                // Sticky top highlight: + Create new playlist and immediately add selected song(s)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !isSubmitting) {
                            showCreateDialog = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "新建歌单并加入",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (isBatch) "创建后立刻加入 ${songIds.size} 首歌曲" else "创建后立刻收藏当前歌曲",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    playlists.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (userId <= 0L) "请先登录网易云账号" else "暂无可编辑的自建歌单，点上方新建",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(playlists, key = { it.id }) { target ->
                                val isLikedTarget = target.specialType == 5 ||
                                    (target.creator?.userId == userId && target.name.endsWith("喜欢的音乐"))
                                val isCurrentPlaylist = currentPlaylistId != null && target.id == currentPlaylistId
                                val isSystemReadOnly = target.specialType != 0 && target.specialType != 5
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isCurrentPlaylist) {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isSubmitting) {
                                            if (songIds.isEmpty()) return@clickable
                                            if (!isBatch && target.containsTracks) {
                                                removeTargetPlaylistId = target.id
                                            } else if (isLikedTarget) {
                                                isSubmitting = true
                                                scope.launch {
                                                    var okCount = 0
                                                    songIds.forEach { sid ->
                                                        AccountApi.songLike(like = true, songId = sid, userId = userId)
                                                            .onSuccess {
                                                                FavoriteSongIdsUtil.addSongId(context, sid)
                                                                okCount++
                                                            }
                                                    }
                                                    LibraryRefreshBus.notifyChanged()
                                                    val msg = if (okCount > 0) {
                                                        "已红心喜欢 $okCount 首歌曲"
                                                    } else {
                                                        "红心收藏失败，请检查登录状态"
                                                    }
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    isSubmitting = false
                                                    hideAndDismiss(okCount > 0)
                                                }
                                            } else {
                                                isSubmitting = true
                                                scope.launch {
                                                    AccountApi.playlistManipulate(
                                                        playlistId = target.id,
                                                        songIds = songIds,
                                                        manipulateType = PlayManipulateType.ADD
                                                    ).onSuccess {
                                                        LibraryRefreshBus.notifyChanged()
                                                        val msg = if (isBatch) {
                                                            "已添加 ${songIds.size} 首歌曲到「${target.name}」"
                                                        } else {
                                                            context.getString(R.string.add_success)
                                                        }
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        isSubmitting = false
                                                        hideAndDismiss(true)
                                                    }.onFailure { err ->
                                                        isSubmitting = false
                                                        Toast.makeText(
                                                            context,
                                                            err.message ?: context.getString(R.string.add_fail),
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }
                                        }
                                ) {
                                    PlaylistV1ListItem(
                                        playlist = target,
                                        trailingContent = {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isCurrentPlaylist) {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.padding(end = 2.dp)
                                                    ) { Text("当前歌单") }
                                                } else if (isSystemReadOnly) {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        modifier = Modifier.padding(end = 2.dp)
                                                    ) { Text("系统歌单") }
                                                }
                                                if (!isBatch && target.containsTracks) {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                                        modifier = Modifier.padding(end = 6.dp)
                                                    ) {
                                                        Text(text = stringResource(R.string.collected))
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = !isSubmitting,
                        onClick = { hideAndDismiss(false) }
                    ) {
                        Text(text = stringResource(R.string.cancel))
                    }
                }
            }
        }
    }

    val removePid = removeTargetPlaylistId
    if (removePid != null) {
        Dialog(
            onConfirmation = {
                removeTargetPlaylistId = null
                if (songIds.isEmpty()) return@Dialog
                isSubmitting = true
                scope.launch {
                    AccountApi.playlistManipulate(
                        playlistId = removePid,
                        songIds = songIds,
                        manipulateType = PlayManipulateType.DEL
                    ).onSuccess {
                        LibraryRefreshBus.notifyChanged()
                        Toast.makeText(context, "已从歌单移除", Toast.LENGTH_SHORT).show()
                        isSubmitting = false
                        hideAndDismiss(true)
                    }.onFailure { err ->
                        isSubmitting = false
                        Toast.makeText(context, err.message ?: "移除失败", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismissRequest = { removeTargetPlaylistId = null },
            dialogTitle = stringResource(R.string.remove_from_songList)
        )
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            title = "新建歌单并加入",
            confirmText = "创建并加入",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, isPrivate ->
                showCreateDialog = false
                if (userId <= 0L) {
                    Toast.makeText(context, "请先登录网易云账号", Toast.LENGTH_SHORT).show()
                    return@CreatePlaylistDialog
                }
                isSubmitting = true
                scope.launch {
                    AccountApi.playlistCreate(name = name, isPrivate = isPrivate)
                        .onSuccess { created ->
                            if (songIds.isNotEmpty()) {
                                AccountApi.playlistManipulate(
                                    playlistId = created.id,
                                    songIds = songIds,
                                    manipulateType = PlayManipulateType.ADD
                                ).onSuccess {
                                    LibraryRefreshBus.notifyChanged()
                                    Toast.makeText(
                                        context,
                                        "已创建并添加 ${songIds.size} 首歌曲",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    isSubmitting = false
                                    hideAndDismiss(true)
                                }.onFailure { err ->
                                    LibraryRefreshBus.notifyChanged()
                                    isSubmitting = false
                                    Toast.makeText(
                                        context,
                                        "已创建歌单，但加歌失败：${err.message.orEmpty()}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } else {
                                LibraryRefreshBus.notifyChanged()
                                Toast.makeText(context, "已创建歌单「$name」", Toast.LENGTH_SHORT).show()
                                isSubmitting = false
                                hideAndDismiss(true)
                            }
                        }
                        .onFailure { err ->
                            isSubmitting = false
                            Toast.makeText(
                                context,
                                err.message ?: "创建歌单失败",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                }
            }
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    title: String = "新建歌单",
    confirmText: String = "创建",
    onDismiss: () -> Unit,
    onConfirm: (name: String, isPrivate: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    val validName = LibraryPlaylistRules.validatePlaylistName(name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    singleLine = true,
                    placeholder = { Text("输入歌单名称") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "设为隐私歌单",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "仅自己可见",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SnowflakeSwitch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = validName != null,
                onClick = { validName?.let { onConfirm(it, isPrivate) } }
            ) {
                Text(confirmText)
            }
        }
    )
}
