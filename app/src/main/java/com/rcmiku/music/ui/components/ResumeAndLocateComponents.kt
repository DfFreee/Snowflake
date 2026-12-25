package com.rcmiku.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.rcmiku.music.data.LastPlayedTrackRecord
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface

/**
 * Compact dual-UI "Continue playing: <title> - <artist>" banner mirroring
 * the Netease playlist header resume strip.
 */
@Composable
fun ResumeLastPlayedBanner(
    visible: Boolean,
    record: LastPlayedTrackRecord?,
    onResumeClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && record != null,
        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
        modifier = modifier
    ) {
        if (record == null) return@AnimatedVisibility
        SnowflakeGlassSurface(
            shape = RoundedCornerShape(14.dp),
            opacityOverride = 0.42f,
            borderWidth = 0.75.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onResumeClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                val labelText = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append("继续播放：")
                    }
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                        append(record.title)
                        if (record.artist.isNotBlank()) {
                            append(" - ")
                            append(record.artist)
                        }
                    }
                }
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "忽略继续播放提示",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Plays a crisp 1.1s double-breathing pulse strictly on the target track row
 * when locating a song, without flashing the entire screen.
 */
@Composable
fun rememberRowPulseAlpha(
    isTarget: Boolean,
    pulseNonce: Int
): Float {
    val alphaAnim = remember { Animatable(0f) }
    LaunchedEffect(isTarget, pulseNonce) {
        if (!isTarget || pulseNonce <= 0) {
            alphaAnim.snapTo(0f)
            return@LaunchedEffect
        }
        alphaAnim.snapTo(0f)
        alphaAnim.animateTo(0.42f, tween(durationMillis = 220))
        alphaAnim.animateTo(0.08f, tween(durationMillis = 220))
        alphaAnim.animateTo(0.36f, tween(durationMillis = 220))
        alphaAnim.animateTo(0f, tween(durationMillis = 440))
    }
    return alphaAnim.value
}

fun Modifier.pulseOverlayBackground(
    color: Color,
    alpha: Float
): Modifier = if (alpha <= 0.001f) {
    this
} else {
    this.drawBehind {
        drawRect(color = color.copy(alpha = alpha))
    }
}
