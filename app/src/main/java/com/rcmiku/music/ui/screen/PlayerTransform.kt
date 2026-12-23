package com.rcmiku.music.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaMetadata
import androidx.navigation.NavHostController
import com.rcmiku.music.constants.DURATION
import com.rcmiku.music.constants.DURATION_ENTER
import com.rcmiku.music.constants.DURATION_EXIT_SHORT
import com.rcmiku.music.constants.EmphasizedAccelerateEasing
import com.rcmiku.music.constants.EmphasizedDecelerateEasing
import com.rcmiku.music.constants.EmphasizedEasing
import com.rcmiku.music.ui.components.Lyric
import com.rcmiku.music.ui.components.MiniPlayer
import com.rcmiku.music.ui.components.Player
import com.rcmiku.music.ui.components.PlayerQueue
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalArtworkAccentColor
import com.rcmiku.music.ui.glass.LocalDisableRealtimeHaze
import com.rcmiku.music.ui.glass.PlayerFrostedBackdrop

// copy from https://gist.github.com/JunkFood02/caf2af3cee41f847c0ad0bcf4d0cf9d8
@OptIn(ExperimentalSharedTransitionApi::class)
val AlbumArtBoundsTransform = BoundsTransform { _, _ ->
    tween(easing = EmphasizedEasing, durationMillis = DURATION)
}

fun <T> tweenEnter(
    delayMillis: Int = 0,
    durationMillis: Int = DURATION_ENTER
) = tween<T>(
    delayMillis = delayMillis,
    durationMillis = durationMillis,
    easing = EmphasizedDecelerateEasing
)

fun <T> tweenExit(
    durationMillis: Int = DURATION_EXIT_SHORT,
) = tween<T>(
    durationMillis = durationMillis,
    easing = EmphasizedAccelerateEasing
)

const val FULL_PLAYER = 0
const val PLAY_QUEUE = 1
const val MINI_PLAYER = 2
const val LYRIC_VIEW = 3

private const val PLAYER_OVERLAY_COVER_KEY = "player_overlay_cover"
private const val PLAYER_OVERLAY_HEADER_KEY = "player_overlay_header"

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlayerTransform(
    onClick: () -> Unit = {},
    onBackPressed: () -> Unit = {},
    mediaMetadata: MediaMetadata,
    positionProvider: () -> Long,
    durationProvider: () -> Long,
    onPositionUpdate: (Long) -> Unit,
    navController: NavHostController,
    miniPlayerBottomPadding: Dp = 0.dp,
) {
    var show by remember { mutableIntStateOf(MINI_PLAYER) }
    var lastOverlayMode by remember { mutableIntStateOf(FULL_PLAYER) }

    // Outer Box keeps MiniPlayer completely isolated from SharedTransitionLayout
    // so dismissing back to home NEVER triggers any mid-screen pull or bounce.
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = show == MINI_PLAYER,
            enter = fadeIn(tween(durationMillis = 170)) +
                slideInVertically(
                    animationSpec = tween(durationMillis = 190, easing = EmphasizedDecelerateEasing)
                ) { it / 3 },
            exit = fadeOut(tween(durationMillis = 110)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = miniPlayerBottomPadding)
        ) {
            MiniPlayer(
                mediaMetadata = mediaMetadata,
                progressProvider = {
                    val dur = durationProvider()
                    if (dur > 0L) (positionProvider().toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                },
                onClick = {
                    lastOverlayMode = FULL_PLAYER
                    show = FULL_PLAYER
                    onClick()
                },
                onQueueClick = {
                    lastOverlayMode = PLAY_QUEUE
                    show = PLAY_QUEUE
                    onClick()
                },
            )
        }

        AnimatedVisibility(
            visible = show != MINI_PLAYER,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 240, easing = EmphasizedDecelerateEasing)
            ) { it / 3 } + fadeIn(tween(durationMillis = 180)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 200, easing = EmphasizedAccelerateEasing)
            ) { it / 3 } + fadeOut(tween(durationMillis = 160)),
            modifier = Modifier.fillMaxSize()
        ) {
            // Single shared frosted backdrop beneath SharedTransitionLayout so switching
            // Player <-> Lyric <-> Queue never cross-fades duplicate backgrounds.
            // Disable offscreen Haze RenderEffect inside this dynamic alpha + sharedBounds layer
            // to eliminate Android 16 GPU RenderNode flicker; cards smoothly use onPlaced preblurred glass.
            Box(modifier = Modifier.fillMaxSize()) {
                PlayerFrostedBackdrop(
                    settings = LocalAppearanceSettings.current,
                    accentColor = LocalArtworkAccentColor.current,
                    artworkUri = mediaMetadata.artworkUri?.toString(),
                    isLyricSurface = lastOverlayMode == LYRIC_VIEW,
                    modifier = Modifier.fillMaxSize()
                )
                CompositionLocalProvider(LocalDisableRealtimeHaze provides true) {
                    // Local SharedTransitionLayout scoped strictly to Player <-> Lyric <-> PlayerQueue
                    // so album artwork smoothly flies between full-size center and top-left thumbnail.
                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = lastOverlayMode,
                            transitionSpec = {
                                fadeIn(tween(durationMillis = 240, easing = EmphasizedDecelerateEasing)) togetherWith
                                    fadeOut(tween(durationMillis = 170, easing = EmphasizedAccelerateEasing))
                            },
                            label = "playerOverlayContent"
                        ) { mode ->
                            val sharedCoverModifier = Modifier.sharedElement(
                                state = rememberSharedContentState(key = PLAYER_OVERLAY_COVER_KEY),
                                animatedVisibilityScope = this@AnimatedContent,
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform
                            )
                            val sharedHeaderModifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(key = PLAYER_OVERLAY_HEADER_KEY),
                                animatedVisibilityScope = this@AnimatedContent,
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                                enter = fadeIn(tweenEnter(delayMillis = 0)),
                                exit = fadeOut(tweenExit(durationMillis = DURATION_EXIT_SHORT))
                            )
                            when (mode) {
                                PLAY_QUEUE -> {
                                    PlayerQueue(
                                        modifier = sharedHeaderModifier,
                                        mediaMetadata = mediaMetadata,
                                        imageModifier = sharedCoverModifier,
                                        onBackPressed = {
                                            lastOverlayMode = FULL_PLAYER
                                            show = FULL_PLAYER
                                        },
                                    )
                                }

                                LYRIC_VIEW -> {
                                    Lyric(
                                        modifier = sharedHeaderModifier,
                                        position = positionProvider(),
                                        mediaMetadata = mediaMetadata,
                                        imageModifier = sharedCoverModifier,
                                        onBackPressed = {
                                            lastOverlayMode = FULL_PLAYER
                                            show = FULL_PLAYER
                                        },
                                    )
                                }

                                else -> {
                                    Player(
                                        navController = navController,
                                        mediaMetadata = mediaMetadata,
                                        duration = durationProvider(),
                                        position = positionProvider(),
                                        headerModifier = sharedHeaderModifier,
                                        imageModifier = sharedCoverModifier,
                                        onBackPressed = {
                                            show = MINI_PLAYER
                                            onBackPressed()
                                        },
                                        onClick = {
                                            lastOverlayMode = LYRIC_VIEW
                                            show = LYRIC_VIEW
                                        },
                                        onContainerClick = {
                                            lastOverlayMode = PLAY_QUEUE
                                            show = PLAY_QUEUE
                                        },
                                        onPositionUpdate = { pos -> onPositionUpdate(pos) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
