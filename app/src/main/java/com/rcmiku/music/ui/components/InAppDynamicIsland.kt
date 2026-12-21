package com.rcmiku.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.rcmiku.music.constants.EmphasizedAccelerateEasing
import com.rcmiku.music.island.InAppIslandBus
import com.rcmiku.music.island.InAppIslandEvent
import com.rcmiku.music.recognize.RecognizeUiState
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.HeartBroken
import kotlinx.coroutines.delay

/**
 * In-app spring-animated Liquid Glass Dynamic Island capsule rendered below the status bar.
 * Displays transient events (track changes, intelligence toggle, 3s dislike undo) or persists
 * gently while background song recognition is active outside RecognizeScreen.
 */
@Composable
fun InAppDynamicIsland(
    recognizeState: RecognizeUiState,
    isOnRecognizeScreen: Boolean,
    suppressGlobalDuplicates: Boolean = false,
    onOpenRecognize: () -> Unit,
    onUndoDislike: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeEvent by remember { mutableStateOf<InAppIslandEvent?>(null) }

    LaunchedEffect(suppressGlobalDuplicates) {
        InAppIslandBus.events.collect { event ->
            if (suppressGlobalDuplicates && event is InAppIslandEvent.TrackChanged) {
                return@collect
            }
            activeEvent = event
        }
    }

    LaunchedEffect(activeEvent) {
        val current = activeEvent ?: return@LaunchedEffect
        val timeoutMs = when (current) {
            is InAppIslandEvent.DislikedUndo -> 3200L
            is InAppIslandEvent.TrackChanged -> 2500L
            is InAppIslandEvent.IntelligenceToggled -> 2000L
            is InAppIslandEvent.Notice -> 2800L
        }
        delay(timeoutMs)
        if (activeEvent === current) {
            activeEvent = null
        }
    }

    val listeningOutside = !suppressGlobalDuplicates &&
        recognizeState is RecognizeUiState.Listening &&
        !isOnRecognizeScreen
    val showCapsule = activeEvent != null || listeningOutside

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = showCapsule,
            enter = fadeIn(tween(durationMillis = 160)) +
                slideInVertically(
                    initialOffsetY = { -it },
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = 950f
                    )
                ) +
                scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 950f)
                ),
            exit = fadeOut(tween(durationMillis = 140, easing = EmphasizedAccelerateEasing)) +
                slideOutVertically(
                    targetOffsetY = { -it },
                    animationSpec = tween(durationMillis = 150, easing = EmphasizedAccelerateEasing)
                ) +
                scaleOut(
                    targetScale = 0.92f,
                    animationSpec = tween(durationMillis = 150, easing = EmphasizedAccelerateEasing)
                )
        ) {
            val event = activeEvent
            val onCapsuleClick: () -> Unit = {
                when {
                    event == null && listeningOutside -> onOpenRecognize()
                    event is InAppIslandEvent.Notice && event.onAction != null -> {
                        event.onAction.invoke()
                        activeEvent = null
                    }
                }
            }

            SnowflakeGlassSurface(
                shape = CircleShape,
                opacityOverride = 0.42f,
                modifier = Modifier
                    .widthIn(min = 168.dp, max = 360.dp)
                    .clickable(enabled = event == null && listeningOutside) { onCapsuleClick() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        event is InAppIslandEvent.DislikedUndo -> {
                            Icon(
                                imageVector = HeartBroken,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "已屏蔽「${event.title}」",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable {
                                    onUndoDislike(event.songId)
                                    activeEvent = null
                                }
                            ) {
                                Text(
                                    text = "撤销",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        event is InAppIslandEvent.TrackChanged -> {
                            AsyncImage(
                                model = event.artworkUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (event.artist.isNotBlank()) {
                                    Text(
                                        text = event.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            PlayingIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                barWidth = 2.5.dp,
                                bars = 3,
                                modifier = Modifier.height(14.dp)
                            )
                        }

                        event is InAppIslandEvent.IntelligenceToggled -> {
                            Icon(
                                imageVector = FavoriteFill,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (event.enabled) "心动模式已开启" else "已切回普通播放",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        event is InAppIslandEvent.Notice -> {
                            Text(
                                text = event.message,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (event.actionLabel != null && event.onAction != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        event.onAction.invoke()
                                        activeEvent = null
                                    }
                                ) {
                                    Text(
                                        text = event.actionLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        listeningOutside -> {
                            val listening = recognizeState as RecognizeUiState.Listening
                            Icon(
                                imageVector = GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "听歌识曲 ${listening.elapsedSeconds.toInt()}s · 点此返回",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
