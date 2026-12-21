package com.rcmiku.music.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.WallpaperRepository
import com.rcmiku.music.constants.BottomNavigationHeight
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.currentPlayMediaIdKey
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.island.InAppIslandBus
import com.rcmiku.music.island.InAppIslandEvent
import com.rcmiku.music.island.LiveIslandNotificationController
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.recognize.RecognizeCaptureHub
import com.rcmiku.music.recognize.RecognizeUiState
import com.rcmiku.music.ui.components.InAppDynamicIsland
import com.rcmiku.music.ui.components.tabs
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalArtworkAccentColor
import com.rcmiku.music.ui.glass.LocalHazeState
import com.rcmiku.music.ui.glass.SnowflakeBackdropLayer
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.NavGraph
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.ui.theme.JetMeloTheme
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MainScreen() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showNavigationBar =
        currentDestination?.hierarchy?.any { tabs.any { tab -> it.route == tab.route } } == true
    val isOnRecognizeScreen = currentDestination?.route == Screen.Recognize.route
    val ncmCookie by rememberPreference(ncmCookieKey, "")
    var userId by rememberPreference(userIdKye, 0)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appearance by remember { AppearanceRepository.observe(context) }
        .collectAsState(initial = AppearanceSettings())
    val recognizeState by RecognizeCaptureHub.state.collectAsState()
    val isIntelligenceMode by IntelligenceModeState.active.collectAsState()
    val hazeState = remember { HazeState() }

    val playerState = LocalPlayerState.current
    var position by rememberSaveable(playerState) {
        mutableLongStateOf(playerState?.player?.currentPosition ?: 0)
    }
    var duration by rememberSaveable(playerState) {
        mutableLongStateOf(playerState?.player?.duration ?: 0)
    }
    val isPlaying = playerState?.isPlaying == true
    val lifecycleOwner = LocalLifecycleOwner.current
    val showMiniPlayer = (playerState?.player?.mediaItemCount ?: 0) != 0
    val currentMediaId = playerState?.currentMediaItem?.mediaId
    val currentArtworkUri = playerState?.mediaMetadata?.artworkUri?.toString()
    val currentTitle = playerState?.mediaMetadata?.title?.toString().orEmpty()
    val currentArtist = playerState?.mediaMetadata?.artist?.toString().orEmpty()
    var currentPlayMediaId by rememberPreference(currentPlayMediaIdKey, 0)

    // Sample album artwork dominant accent color asynchronously when playing
    var artworkAccentColor by remember {
        mutableStateOf(Color(AppearanceSettings.DEFAULT_DOMINANT_ARGB))
    }
    LaunchedEffect(currentArtworkUri, appearance.backdropMode, appearance.wallpaperDominantArgb) {
        if (appearance.backdropMode == BackdropMode.CUSTOM_IMAGE && appearance.hasCustomWallpaper) {
            artworkAccentColor = Color(appearance.wallpaperDominantArgb)
        } else if (!currentArtworkUri.isNullOrBlank()) {
            val sampled = withContext(Dispatchers.IO) {
                runCatching {
                    val loader = SingletonImageLoader.get(context)
                    val request = ImageRequest.Builder(context)
                        .data(currentArtworkUri)
                        .size(64, 64)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(request)
                    if (result is SuccessResult) {
                        val bmp = result.image.toBitmap()
                        WallpaperRepository.sampleBitmap(bmp).dominantArgb
                    } else null
                }.getOrNull()
            }
            if (sampled != null) {
                artworkAccentColor = Color(sampled)
            }
        }
    }

    // Bridge dislike & message events into the unified In-App Liquid Glass Dynamic Island
    LaunchedEffect(Unit) {
        launch {
            DislikeFeedbackBus.events.collect { event ->
                InAppIslandBus.emit(InAppIslandEvent.DislikedUndo(event.songId, event.title))
            }
        }
        launch {
            DislikeFeedbackBus.snackbarEvents.collect { event ->
                InAppIslandBus.emit(
                    InAppIslandEvent.Notice(
                        message = event.message,
                        actionLabel = event.actionLabel,
                        onAction = event.onAction
                    )
                )
            }
        }
    }

    // Emit track change capsule subtly (skip first empty mount)
    var lastAnnouncedMediaId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentMediaId, currentTitle) {
        if (currentMediaId != null && currentMediaId != lastAnnouncedMediaId) {
            if (lastAnnouncedMediaId != null && currentTitle.isNotBlank()) {
                InAppIslandBus.emit(
                    InAppIslandEvent.TrackChanged(
                        title = currentTitle,
                        artist = currentArtist,
                        artworkUri = currentArtworkUri
                    )
                )
            }
            lastAnnouncedMediaId = currentMediaId
        }
    }

    // Emit Intelligence Mode toggle capsule
    var lastIntelState by remember { mutableStateOf(false) }
    LaunchedEffect(isIntelligenceMode) {
        if (isIntelligenceMode != lastIntelState) {
            lastIntelState = isIntelligenceMode
            InAppIslandBus.emit(InAppIslandEvent.IntelligenceToggled(isIntelligenceMode))
        }
    }

    // Drive Android 16 promoted Live Updates companion notification
    LaunchedEffect(recognizeState, appearance.liveIslandEnabled) {
        val listening = recognizeState as? RecognizeUiState.Listening
        if (listening != null) {
            LiveIslandNotificationController.updateRecognizing(
                context = context,
                enabled = appearance.liveIslandEnabled,
                elapsedSeconds = listening.elapsedSeconds
            )
        } else if (!isPlaying) {
            LiveIslandNotificationController.dismiss(context)
        }
    }

    LaunchedEffect(playerState, isPlaying, lifecycleOwner, appearance.liveIslandEnabled, currentTitle) {
        val player = playerState?.player ?: return@LaunchedEffect
        position = player.currentPosition
        duration = player.duration
        if (recognizeState !is RecognizeUiState.Listening) {
            LiveIslandNotificationController.updatePlayback(
                context = context,
                enabled = appearance.liveIslandEnabled,
                isPlaying = isPlaying,
                title = currentTitle,
                artist = currentArtist,
                positionMs = position,
                durationMs = duration,
                accentColorArgb = artworkAccentColor.toArgb(),
                force = true
            )
        }
        if (!isPlaying) return@LaunchedEffect

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                position = player.currentPosition
                duration = player.duration
                if (recognizeState !is RecognizeUiState.Listening) {
                    LiveIslandNotificationController.updatePlayback(
                        context = context,
                        enabled = appearance.liveIslandEnabled,
                        isPlaying = true,
                        title = currentTitle,
                        artist = currentArtist,
                        positionMs = position,
                        durationMs = duration,
                        accentColorArgb = artworkAccentColor.toArgb()
                    )
                }
                delay(1000)
            }
        }
    }

    LaunchedEffect(currentMediaId) {
        position = 0L
        currentMediaId?.toLongOrNull()?.let {
            currentPlayMediaId = it
        }
    }

    var showPlayer by remember { mutableStateOf(false) }

    LaunchedEffect(ncmCookie) {
        if (ncmCookie.isNotEmpty()) {
            CookieProvider.init(json.decodeFromString(ncmCookie))
            AccountApi.account().getOrNull()?.profile?.userId?.let {
                userId = it
            }
        }
    }

    val dynamicAccentSeed = if (appearance.followArtworkColor && appearance.backdropMode != BackdropMode.SOLID_M3) {
        artworkAccentColor
    } else {
        null
    }

    JetMeloTheme(customAccentSeed = dynamicAccentSeed) {
        CompositionLocalProvider(
            LocalHazeState provides hazeState,
            LocalAppearanceSettings provides appearance,
            LocalArtworkAccentColor provides artworkAccentColor
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Global backdrop source blurred by every floating glass surface
                SnowflakeBackdropLayer(
                    settings = appearance,
                    hazeState = hazeState,
                    accentColor = artworkAccentColor,
                    artworkUri = currentArtworkUri
                )

                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showNavigationBar && !showPlayer,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                SnowflakeGlassSurface(
                                    shape = CircleShape,
                                    opacityOverride = 0.36f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        tabs.forEach { item ->
                                            val selected = currentDestination?.hierarchy?.any {
                                                it.route == item.route
                                            } == true
                                            IconButton(
                                                onClick = {
                                                    navController.navigate(item.route) {
                                                        popUpTo(navController.graph.findStartDestination().id) {
                                                            saveState = true
                                                        }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = item.icon,
                                                    contentDescription = stringResource(id = item.titleRes),
                                                    tint = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                                    },
                                                    modifier = Modifier.size(if (selected) 28.dp else 25.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    content = { padding ->
                        var bottomPadding = if (!showPlayer) {
                            padding.calculateBottomPadding()
                        } else {
                            0.dp
                        }

                        if (!showPlayer && !showNavigationBar && showMiniPlayer) {
                            bottomPadding =
                                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        }

                        Box(
                            contentAlignment = Alignment.BottomCenter,
                            modifier = Modifier
                                .zIndex(1f)
                                .fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = MiniPlayerHeight)
                                    .windowInsetsPadding(WindowInsets(bottom = bottomPadding)),
                            ) {
                                playerState?.mediaMetadata?.let {
                                    PlayerTransform(
                                        mediaMetadata = it,
                                        position = position,
                                        duration = duration,
                                        onBackPressed = { showPlayer = false },
                                        onClick = { showPlayer = true },
                                        onPositionUpdate = { updatePosition ->
                                            position = updatePosition
                                        },
                                        navController = navController
                                    )
                                }
                            }
                        }

                        NavGraph(
                            navController = navController,
                            bottomPadding = bottomPadding + if (showNavigationBar && !showPlayer) 8.dp else 0.dp,
                            showMiniPlayer = showMiniPlayer
                        )
                    }
                )

                // In-app Liquid Glass Dynamic Island capsule at top safe area
                InAppDynamicIsland(
                    recognizeState = recognizeState,
                    isOnRecognizeScreen = isOnRecognizeScreen,
                    onOpenRecognize = { navController.navigate(Screen.Recognize.route) },
                    onUndoDislike = { songId ->
                        scope.launch { DislikedTrackRepository.remove(context, songId) }
                    },
                    modifier = Modifier.zIndex(10f)
                )
            }
        }
    }
}
