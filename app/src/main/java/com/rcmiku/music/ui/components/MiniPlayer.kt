package com.rcmiku.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.appearance.WallpaperZone
import com.rcmiku.music.appearance.rememberAdaptiveGlassContentColors
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.ui.glass.LocalChromeHazeState
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.PlayArrow

/**
 * Floating glass MiniPlayer.
 * IMPORTANT: Intentionally keeps tap-to-expand ONLY (no vertical swipe-up gesture)
 * to avoid colliding with Android 16 system bottom home gesture.
 * Supports horizontal swipe left/right to skip next/previous track.
 */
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
    val haptics = LocalHapticFeedback.current
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    var rawDragX by remember { mutableFloatStateOf(0f) }
    val dragOffsetX by animateFloatAsState(
        targetValue = rawDragX.coerceIn(-120f, 120f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 700f),
        label = "miniPlayerSwipeOffset"
    )
    val isPlaying = playerState?.isPlaying == true
    val playIconScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "miniPlayScale"
    )

    if (showMiniPlayer) {
        val pillShape = RoundedCornerShape(24.dp)
        val adaptiveColors = rememberAdaptiveGlassContentColors(
            zone = WallpaperZone.BOTTOM,
            glassOpacityOverride = 0.34f
        )
        val progressColor = if (adaptiveColors.isLightOnDark) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        }
        val trackColor = adaptiveColors.primaryContent.copy(alpha = 0.16f)

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(MiniPlayerHeight)
                .snowflakeGlass(
                    shape = pillShape,
                    opacityOverride = 0.34f,
                    hazeStateOverride = LocalChromeHazeState.current
                )
                .pointerInput(mediaController) {
                    detectHorizontalDragGestures(
                        onDragStart = { rawDragX = 0f },
                        onDragCancel = { rawDragX = 0f },
                        onDragEnd = {
                            when {
                                rawDragX <= -swipeThresholdPx -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mediaController?.seekToNext()
                                }
                                rawDragX >= swipeThresholdPx -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mediaController?.seekToPrevious()
                                }
                            }
                            rawDragX = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            rawDragX += dragAmount
                        }
                    )
                }
                .pointerInput(Unit) {
                    // Block vertical drag bleed-through to underlying lists without interfering with tap or horizontal skip
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                    }
                }
                .clickable { onClick() }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = dragOffsetX * 0.35f }
                    .padding(start = 8.dp, end = 6.dp, bottom = 3.dp),
            ) {
                MiniMediaInfo(
                    mediaMetadata = mediaMetadata,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    imageModifier = imageModifier
                )

                IconButton(
                    onClick = {
                        if (isPlaying) {
                            mediaController?.pause()
                        } else {
                            mediaController?.play()
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Pause else PlayArrow,
                        contentDescription = null,
                        tint = adaptiveColors.iconTint,
                        modifier = Modifier.graphicsLayer {
                            scaleX = playIconScale
                            scaleY = playIconScale
                        }
                    )
                }
                IconButton(onClick = onQueueClick) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = null,
                        tint = adaptiveColors.iconTint
                    )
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
    val adaptiveColors = rememberAdaptiveGlassContentColors(
        zone = WallpaperZone.BOTTOM,
        glassOpacityOverride = 0.34f
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        // Stable outer cover container holds sharedElement modifier OUTSIDE AnimatedContent
        // so rapid track changes never spawn two nodes competing for the same key.
        Box(
            modifier = imageModifier
                .size(46.dp)
                .clip(RoundedCornerShape(ThumbnailCornerRadius))
        ) {
            Crossfade(
                targetState = mediaMetadata.artworkUri,
                animationSpec = tween(200),
                label = "miniCoverCrossfade"
            ) { artwork ->
                AsyncImage(
                    model = rememberCrossfadeImageRequest(artwork, durationMs = 180),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .clipToBounds()
        ) {
            AnimatedContent(
                targetState = mediaMetadata.title?.toString().orEmpty() to
                    mediaMetadata.artist?.toString().orEmpty(),
                transitionSpec = {
                    (slideInHorizontally(tween(200)) { it / 6 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(150)) { -it / 6 } + fadeOut(tween(150)))
                },
                label = "miniTitleTransition"
            ) { (title, artist) ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (title.isNotEmpty()) {
                        Text(
                            text = title,
                            color = adaptiveColors.primaryContent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (artist.isNotEmpty()) {
                        Text(
                            text = artist,
                            color = adaptiveColors.secondaryContent,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
