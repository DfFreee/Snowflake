package com.rcmiku.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.AudioTrackInfoResolver
import com.rcmiku.music.playback.LocalAudioMetadataFallback
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongInfoBottomSheet(
    currentSong: Song? = null,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit
) {
    if (!openBottomSheet) return

    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val playerState = LocalPlayerState.current
    val uiStyle = LocalUiStyleMode.current
    val isDark = LocalEffectiveDarkTheme.current

    val currentMediaItem = playerState?.currentMediaItem
    val currentMediaId = currentMediaItem?.mediaId.orEmpty()
    val extras = currentMediaItem?.mediaMetadata?.extras
    val isLocalTrack = LocalMediaId.isLocal(currentMediaId)
    val onlineSongId = if (isLocalTrack) null else (
        LocalMediaId.parseOnlineSongId(currentMediaId) ?: currentSong?.id
    )

    val customSources by remember { CustomAudioSourceStore.observeAll(context) }
        .collectAsState(initial = emptyMap())
    val hasBiliOverride = onlineSongId != null && customSources.containsKey(onlineSongId)

    val selectedFormat = remember(currentMediaId, playerState?.tracks) {
        AudioTrackInfoResolver.extractSelectedAudioFormat(currentMediaId, playerState?.tracks)
    }

    val needsLocalFallback = isLocalTrack && AudioTrackInfoResolver.needsLocalMetadataFallback(selectedFormat)
    var localFallback by remember(currentMediaId) {
        mutableStateOf<LocalAudioMetadataFallback?>(null)
    }

    LaunchedEffect(openBottomSheet, currentMediaId, needsLocalFallback) {
        if (!openBottomSheet || !needsLocalFallback || currentMediaId.isBlank()) {
            return@LaunchedEffect
        }
        val contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
        val filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH)
        val metadata = withContext(Dispatchers.IO) {
            AudioTrackInfoResolver.readLocalMetadataFallback(
                context = context.applicationContext,
                mediaId = currentMediaId,
                contentUri = contentUri,
                filePath = filePath
            )
        }
        if (metadata != null && metadata.mediaId == currentMediaId) {
            localFallback = metadata
        }
    }

    val title = currentSong?.name
        ?: currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
    val artist = currentSong?.ar?.joinToString(" / ") { it.name }
        ?: currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()
    val durationMs = currentSong?.dt?.takeIf { it > 0L }
        ?: extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS)?.takeIf { it > 0L }
        ?: 0L
    val sourceName = extras?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME)
    val localFormatHint = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_FORMAT)

    val info = remember(
        currentMediaId,
        title,
        artist,
        sourceName,
        hasBiliOverride,
        durationMs,
        selectedFormat,
        localFormatHint,
        localFallback
    ) {
        AudioTrackInfoResolver.resolve(
            mediaId = currentMediaId,
            title = title,
            artist = artist,
            sourceName = sourceName,
            hasBiliOverride = hasBiliOverride,
            durationMs = durationMs,
            format = selectedFormat,
            localFormatHint = localFormatHint,
            localFallback = localFallback
        )
    }

    val rows = remember(info) {
        buildList {
            add("音源" to info.sourceLabel)
            add("编码格式" to info.codecLabel)
            add("采样率" to info.sampleRateLabel)
            add("码率" to info.bitrateLabel)
            add("声道" to info.channelLabel)
            info.bitDepthLabel?.let { add("位深" to it) }
            add("时长" to info.durationLabel)
        }
    }

    val sheetContainerColor = if (uiStyle == UiStyleMode.LIQUID_GLASS) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.88f else 0.92f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val dividerColor = if (uiStyle == UiStyleMode.LIQUID_GLASS) {
        if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "歌曲信息",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = info.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (uiStyle == UiStyleMode.LIQUID_GLASS) {
                SnowflakeGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    opacityOverride = if (isDark) 0.28f else 0.56f,
                    borderWidth = 0.8.dp
                ) {
                    SongInfoTable(rows = rows, dividerColor = dividerColor)
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    SongInfoTable(rows = rows, dividerColor = dividerColor)
                }
            }

            Text(
                text = "参数读取自当前实际播放的音轨；若音频流未提供某项信息则显示“未知”。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SongInfoTable(
    rows: List<Pair<String, String>>,
    dividerColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        rows.forEachIndexed { index, (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (index < rows.lastIndex) {
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
            }
        }
    }
}
