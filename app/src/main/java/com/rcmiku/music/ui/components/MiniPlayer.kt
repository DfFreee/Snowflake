package com.rcmiku.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.PlayArrow

@Composable
fun MiniPlayer(
    mediaMetadata: MediaMetadata,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onQueueClick: () -> Unit = {},
) {
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val showMiniPlayer = (playerState?.player?.mediaItemCount ?: 0) != 0

    if (showMiniPlayer) {
        val pillShape = RoundedCornerShape(24.dp)
        val progressColor = MaterialTheme.colorScheme.primary
        val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(MiniPlayerHeight)
                .snowflakeGlass(shape = pillShape, opacityOverride = 0.34f)
                .clickable { onClick() }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 8.dp, end = 6.dp, bottom = 3.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    MiniMediaInfo(
                        mediaMetadata = mediaMetadata,
                        modifier = Modifier.padding(horizontal = 4.dp),
                        imageModifier = imageModifier
                    )
                }

                IconButton(
                    onClick = {
                        if (playerState?.isPlaying == true) {
                            mediaController?.pause()
                        } else {
                            mediaController?.play()
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (playerState?.isPlaying == true) Pause else PlayArrow,
                        contentDescription = null
                    )
                }
                IconButton(onClick = onQueueClick) {
                    Icon(imageVector = Icons.Filled.Menu, contentDescription = null)
                }
            }

            // Custom rounded-cap progress track inset past capsule corners (no M3 stop dot!)
            // Reads progressProvider exclusively inside Draw phase to eliminate recomposition.
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
            ) {
                val p = progressProvider().coerceIn(0f, 1f)
                val cr = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(
                    color = trackColor,
                    cornerRadius = cr
                )
                if (p > 0f) {
                    drawRoundRect(
                        color = progressColor,
                        size = Size(width = (size.width * p).coerceAtLeast(size.height), height = size.height),
                        cornerRadius = cr
                    )
                }
            }
        }
    }
}

@Composable
fun MiniMediaInfo(
    mediaMetadata: MediaMetadata,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        AsyncImage(
            model = mediaMetadata.artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = imageModifier
                .size(46.dp)
                .clip(RoundedCornerShape(ThumbnailCornerRadius))
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        ) {
            mediaMetadata.title?.let {
                Text(
                    text = it.toString(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            mediaMetadata.artist?.let {
                Text(
                    text = it.toString(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
