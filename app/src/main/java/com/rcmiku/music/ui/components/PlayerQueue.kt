package com.rcmiku.music.ui.components

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import com.rcmiku.music.constants.MediaItemHeight
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.LibraryPlaylistRules
import com.rcmiku.music.extensions.currentMediaItems
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.removeSong
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalArtworkAccentColor
import com.rcmiku.music.ui.glass.PlayerFrostedBackdrop
import com.rcmiku.music.ui.icons.DragHandle
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.RepeatOne
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.utils.SongListUtil
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun PlayerQueue(
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    mediaMetadata: MediaMetadata,
    onBackPressed: () -> Unit = {},
) {
    val playerState = LocalPlayerState.current
    val mediaController = LocalPlayerController.current.controller
    val isPlaying = playerState?.isPlaying == true
    val repeatMode = playerState?.repeatMode ?: 0
    val shuffleMode = playerState?.shuffleModeEnabled == true
    val currentMediaItems = playerState?.player?.currentMediaItems
    val currentMediaId = playerState?.player?.currentMediaItem?.mediaId
    val currentIndex = playerState?.player?.currentMediaItemIndex
    val isIntelligenceMode by IntelligenceModeState.active.collectAsState()
    var cacheMediaItems by remember { mutableStateOf(currentMediaItems) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()
    val view = LocalView.current

    val repeatIcon = when (repeatMode) {
        0 -> Repeat
        1 -> RepeatOne
        else -> Repeat
    }

    BackHandler {
        onBackPressed()
    }

    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxHeight(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isDark = isSystemInDarkTheme()
            val headerColor = if (isDark) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
            val headerBorder = BorderStroke(
                width = 1.dp,
                color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.85f)
            )
            PlayerFrostedBackdrop(
                settings = LocalAppearanceSettings.current,
                accentColor = LocalArtworkAccentColor.current,
                artworkUri = mediaMetadata.artworkUri?.toString(),
                isLyricSurface = true,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = headerColor,
                    tonalElevation = 2.dp,
                    shadowElevation = 6.dp,
                    border = headerBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onBackPressed() }
                            .padding(10.dp)
                    ) {
                        AsyncImage(
                            model = rememberCrossfadeImageRequest(mediaMetadata.artworkUri),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = imageModifier
                                .size(MediaItemHeight)
                                .clip(MaterialTheme.shapes.small)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .then(modifier)
                        ) {
                            Text(
                                text = mediaMetadata.title.toString(),
                                maxLines = 1,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.basicMarquee()
                            )
                            Text(
                                text = mediaMetadata.artist.toString(),
                                maxLines = 1,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.basicMarquee(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 6.dp)
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.playing_list),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (isIntelligenceMode) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = FavoriteFill,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.intelligence_mode),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                        cacheMediaItems?.size?.let { size ->
                            Text(
                                text = stringResource(R.string.song_size, size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                val target = currentIndex ?: return@IconButton
                                if (target >= 0) {
                                    coroutineScope.launch {
                                        lazyListState.animateScrollToItem(target)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Place,
                                contentDescription = "定位当前歌曲",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { showClearConfirm = true },
                            enabled = !cacheMediaItems.isNullOrEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "清空队列",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                mediaController?.sendCustomCommand(
                                    MediaSessionConstants.CommandToggleShuffle,
                                    Bundle.EMPTY
                                )
                            }
                        ) {
                            Icon(
                                imageVector = Shuffle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.alpha(if (!shuffleMode) 0.4f else 1f)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                val newMode = when (repeatMode) {
                                    0 -> 2
                                    1 -> 0
                                    2 -> 1
                                    else -> 0
                                }
                                mediaController?.repeatMode = newMode
                            }
                        ) {
                            Icon(
                                imageVector = repeatIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.alpha(if (repeatMode == 0) 0.4f else 1f)
                            )
                        }
                    }
                }

                var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }

                LaunchedEffect(Unit) {
                    if (currentIndex != null && currentIndex >= 0) {
                        lazyListState.scrollToItem(currentIndex)
                    }
                }

                val reorderableLazyListState =
                    rememberReorderableLazyListState(lazyListState) { from, to ->
                        cacheMediaItems = cacheMediaItems?.toMutableList()?.apply {
                            add(to.index, removeAt(from.index))
                            val currentDragInfo = dragInfo
                            dragInfo = if (currentDragInfo == null) {
                                from.index to to.index
                            } else {
                                currentDragInfo.first to to.index
                            }
                        }
                        ViewCompat.performHapticFeedback(
                            view,
                            HapticFeedbackConstantsCompat.SEGMENT_FREQUENT_TICK
                        )
                    }

                LaunchedEffect(reorderableLazyListState.isAnyItemDragging) {
                    if (!reorderableLazyListState.isAnyItemDragging) {
                        dragInfo?.let { (from, to) ->
                            mediaController?.moveMediaItem(from, to)
                            dragInfo = null
                        }
                    }
                }

                LaunchedEffect(playerState) {
                    cacheMediaItems = currentMediaItems
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = lazyListState,
                    contentPadding = WindowInsets.navigationBars.asPaddingValues()
                ) {
                    cacheMediaItems?.let { mediaItemList ->
                        itemsIndexed(mediaItemList, key = { _, mediaItem ->
                            mediaItem.mediaId
                        }) { index, mediaItem ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                positionalThreshold = { totalDistance ->
                                    totalDistance * LibraryPlaylistRules.QUEUE_SWIPE_THRESHOLD_FRACTION
                                },
                                confirmValueChange = { dismissValue ->
                                    if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                        ViewCompat.performHapticFeedback(
                                            view,
                                            HapticFeedbackConstantsCompat.CONFIRM
                                        )
                                        cacheMediaItems = cacheMediaItems?.toMutableList()?.apply {
                                            removeIf { it.mediaId == mediaItem.mediaId }
                                        }
                                        mediaController?.removeSong(mediaItem.mediaId)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            )

                            ReorderableItem(
                                reorderableLazyListState,
                                key = mediaItem.mediaId,
                                modifier = Modifier.animateItem()
                            ) { _ ->
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    backgroundContent = {
                                        val isEndToStart = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart ||
                                            dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (isEndToStart) {
                                                        MaterialTheme.colorScheme.error.copy(alpha = 0.88f)
                                                    } else {
                                                        Color.Transparent
                                                    }
                                                )
                                                .padding(end = 20.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            if (isEndToStart) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Delete,
                                                    contentDescription = "删除",
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    MediaItemListItem(
                                        isPlaying = isPlaying,
                                        isActive = currentMediaId == mediaItem.mediaId,
                                        mediaMetadata = mediaItem.mediaMetadata,
                                        trailingContent = {
                                            IconButton(
                                                modifier = Modifier
                                                    .draggableHandle(
                                                        onDragStarted = {
                                                            ViewCompat.performHapticFeedback(
                                                                view,
                                                                HapticFeedbackConstantsCompat.GESTURE_START
                                                            )
                                                        },
                                                        onDragStopped = {
                                                            ViewCompat.performHapticFeedback(
                                                                view,
                                                                HapticFeedbackConstantsCompat.GESTURE_END
                                                            )
                                                        }
                                                    )
                                                    .padding(end = 6.dp),
                                                onClick = {},
                                            ) {
                                                Icon(DragHandle, contentDescription = null)
                                            }
                                        },
                                        modifier = Modifier.clickable {
                                            mediaController?.playMediaAt(index)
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

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空播放队列") },
            text = { Text("确定要移除当前队列中的全部歌曲吗？") },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    cacheMediaItems = emptyList()
                    mediaController?.clearMediaItems()
                    SongListUtil.saveSongList(emptyList())
                    onBackPressed()
                }) {
                    Text("清空", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}
