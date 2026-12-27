package com.rcmiku.music.ui.components

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.ui.icons.Album
import com.rcmiku.music.ui.icons.Artist
import com.rcmiku.music.ui.icons.Cloud
import com.rcmiku.music.ui.icons.SongListAdd
import com.rcmiku.music.ui.icons.Timelapse
import com.rcmiku.music.ui.icons.Timer
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.launch
import kotlin.time.DurationUnit
import kotlin.time.toDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerMenuBottomSheet(
    currentSong: Song? = null,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
    onSwitchBiliPart: (() -> Unit)? = null,
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var timePicker by rememberSaveable { mutableStateOf(false) }
    val playerState = LocalPlayerState.current
    val isSleepTimerSet = playerState?.isSleepTimerSet == true
    val context = LocalContext.current
    var cancelSleepTimer by rememberSaveable { mutableStateOf(false) }
    var openSongListBottomSheet by rememberSaveable { mutableStateOf(false) }
    var openSourcePicker by rememberSaveable { mutableStateOf(false) }
    var openSongInfoSheet by rememberSaveable { mutableStateOf(false) }
    val controller = LocalPlayerController.current.controller
    val currentMediaItem = playerState?.currentMediaItem
    val currentMediaId = currentMediaItem?.mediaId
    val biliPageIndex = currentMediaItem?.mediaMetadata?.extras?.getInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, 0) ?: 0
    val biliTotalPages = currentMediaItem?.mediaMetadata?.extras?.getInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, 0) ?: 0
    val isLocalTrack = LocalMediaId.isLocal(currentMediaId)
    val onlineSongId = if (isLocalTrack) null else (
        LocalMediaId.parseOnlineSongId(currentMediaId) ?: currentSong?.id
    )
    val fallbackTitle = currentSong?.name
        ?: currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
    val fallbackArtist = currentSong?.ar?.joinToString(" / ") { it.name }
        ?: currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()
    val fallbackDurationMs = currentSong?.dt
        ?: currentMediaItem?.mediaMetadata?.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS)
        ?: 0L
    val customSources by remember { CustomAudioSourceStore.observeAll(context) }
        .collectAsState(initial = emptyMap())
    val activeOverride = onlineSongId?.let { customSources[it] }
    var playbackSpeed by remember(openBottomSheet) {
        mutableFloatStateOf(controller?.playbackParameters?.speed ?: 1.0f)
    }
    val scope = rememberCoroutineScope()

    val hideThen: (() -> Unit) -> Unit = { action ->
        scope.launch {
            runCatching { bottomSheetState.hide() }
            onDismiss()
            action()
        }
    }

    if (openBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { hideThen {} },
            sheetState = bottomSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        ) {
            LazyColumn(
                Modifier.padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = 8.dp,
                            bottomEnd = 8.dp
                        ),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable {
                                    if (isSleepTimerSet) cancelSleepTimer = true else timePicker = true
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSleepTimerSet) Timelapse else Timer,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = stringResource(if (isSleepTimerSet) R.string.remaining_time else R.string.sleep_timer),
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (isSleepTimerSet) {
                                playerState?.remainingTime?.let {
                                    Text(
                                        text = " " + it.toDuration(DurationUnit.SECONDS)
                                            .toComponents { hours, minutes, seconds, _ ->
                                                if (hours > 0) {
                                                    "%02dh:%02dm:%02ds".format(hours, minutes, seconds)
                                                } else {
                                                    "%02dm:%02ds".format(minutes, seconds)
                                                }
                                            },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }
                }

                if (onSwitchBiliPart != null && biliTotalPages > 1) {
                    item {
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .clickable { hideThen { onSwitchBiliPart() } },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Cloud,
                                    contentDescription = null,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Text(
                                    text = "切换分 P（P${if (biliPageIndex > 0) biliPageIndex else 1} / $biliTotalPages）",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }

                if (onlineSongId != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (activeOverride != null) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .clickable { hideThen { openSourcePicker = true } },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Cloud,
                                    contentDescription = null,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Text(
                                    text = "切换音源（当前：${if (activeOverride != null) "B 站音频" else "网易云"}）",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }

                if (currentSong != null && onOpenArtist != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .clickable { hideThen { onOpenArtist() } },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Artist,
                                    contentDescription = null,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.view_artist),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }

                if (currentSong != null && currentSong.al.id > 0L && onOpenAlbum != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .clickable { hideThen { onOpenAlbum() } },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Album,
                                    contentDescription = null,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.view_album),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable { hideThen { openSongInfoSheet = true } },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "歌曲信息",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "播放倍速",
                                style = MaterialTheme.typography.titleMedium
                            )
                            val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                speeds.forEach { speed ->
                                    val selected = kotlin.math.abs(playbackSpeed - speed) < 0.01f
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .clickable {
                                                playbackSpeed = speed
                                                controller?.setPlaybackSpeed(speed)
                                            }
                                    ) {
                                        Text(
                                            text = "${if (speed == 1.0f) "1.0" else if (speed == 2.0f) "2.0" else speed}×",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.padding(vertical = 7.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable { hideThen { openSongListBottomSheet = true } },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = SongListAdd,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = stringResource(R.string.add_to_songList),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(
                            topStart = 8.dp,
                            topEnd = 8.dp,
                            bottomStart = 16.dp,
                            bottomEnd = 16.dp
                        ),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable {
                                    currentSong?.id?.let { songId ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "https://music.163.com/#/song?id=$songId"
                                            )
                                        }
                                        hideThen {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    shareIntent,
                                                    context.getString(R.string.share_link)
                                                )
                                            )
                                        }
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = stringResource(R.string.share),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (timePicker) {
                TimePickerDialog(
                    onDismiss = { timePicker = false },
                    onTimeSet = {
                        playerState?.startTimer(it)
                        timePicker = false
                    }
                )
            }

            if (cancelSleepTimer) {
                Dialog(
                    onConfirmation = {
                        playerState?.cancelTimer()
                        cancelSleepTimer = false
                    },
                    onDismissRequest = { cancelSleepTimer = false },
                    dialogTitle = stringResource(R.string.sleep_timer_cancel),
                )
            }
        }
    }

    SongListBottomSheet(
        song = currentSong,
        onDismiss = { openSongListBottomSheet = false },
        openBottomSheet = openSongListBottomSheet
    )

    SongInfoBottomSheet(
        currentSong = currentSong,
        openBottomSheet = openSongInfoSheet,
        onDismiss = { openSongInfoSheet = false }
    )

    if (onlineSongId != null) {
        AudioSourcePickerBottomSheet(
            song = currentSong,
            songId = onlineSongId,
            songTitle = fallbackTitle,
            artistName = fallbackArtist,
            durationMs = fallbackDurationMs,
            openBottomSheet = openSourcePicker,
            onDismiss = { openSourcePicker = false }
        )
    }
}
