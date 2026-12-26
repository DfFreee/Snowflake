package com.rcmiku.music.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import com.rcmiku.music.constants.EmphasizedAccelerateEasing
import com.rcmiku.music.constants.EmphasizedDecelerateEasing
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.autoCheckUpdateKey
import com.rcmiku.music.constants.currentPlayMediaIdKey
import com.rcmiku.music.constants.lastSeenChangelogVersionCodeKey
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.island.InAppIslandBus
import com.rcmiku.music.island.InAppIslandEvent
import com.rcmiku.music.network.NetworkConnectivityMonitor
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.recognize.RecognizeCaptureHub
import com.rcmiku.music.ui.components.AppUpdateDialog
import com.rcmiku.music.ui.components.InAppDynamicIsland
import com.rcmiku.music.ui.components.ReleaseNotesDialog
import com.rcmiku.music.ui.components.tabs
import com.rcmiku.music.update.AppUpdateManager
import com.rcmiku.music.update.AvailableUpdate
import com.rcmiku.music.update.ReleaseNotesCatalog
import com.rcmiku.music.utils.dataStore
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.rcmiku.music.appearance.AdaptiveWallpaperContrast
import com.rcmiku.music.appearance.GlassRenderMode
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WallpaperZone
import com.rcmiku.music.appearance.rememberAdaptiveGlassContentColors
import com.rcmiku.music.playback.PlaybackSessionStore
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalArtworkAccentColor
import com.rcmiku.music.ui.glass.LocalChromeHazeState
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.LocalHazeState
import com.rcmiku.music.ui.glass.LocalPreblurredGlassBackdrop
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.PreblurredBackdropBounds
import com.rcmiku.music.ui.glass.PreblurredGlassBackdrop
import com.rcmiku.music.ui.glass.SnowflakeBackdropLayer
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.NavGraph
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.ui.theme.SnowflakeTheme
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showNavigationBar =
        currentDestination?.hierarchy?.any { tabs.any { tab -> it.route == tab.route } } == true
    val isOnRecognizeScreen = currentDestination?.route == Screen.Recognize.route
    val isOnCropScreen = currentDestination?.route == Screen.WallpaperCrop.route
    val ncmCookie by rememberPreference(ncmCookieKey, "")
    var userId by rememberPreference(userIdKye, 0)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appearance by remember { AppearanceRepository.observe(context) }
        .collectAsState(initial = AppearanceSettings())
    val recognizeState by RecognizeCaptureHub.state.collectAsState()
    val isIntelligenceMode by IntelligenceModeState.active.collectAsState()
    val isOnline by NetworkConnectivityMonitor.isOnline.collectAsState()
    val autoCheckUpdate by rememberPreference(autoCheckUpdateKey, true)
    var pendingUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val prefs = context.dataStore.data.first()
        val lastSeen = prefs[lastSeenChangelogVersionCodeKey] ?: -1
        val pkgInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val firstInstall = pkgInfo?.firstInstallTime ?: 0L
        val lastUpdate = pkgInfo?.lastUpdateTime ?: 0L
        val hasExistingData = (prefs[ncmCookieKey]?.isNotEmpty() == true) ||
            (prefs[currentPlayMediaIdKey] ?: 0L) > 0L ||
            appearance.hasCustomWallpaper
        val shouldShow = ReleaseNotesCatalog.shouldShowWhatsNewDialog(
            currentVersionCode = ReleaseNotesCatalog.CURRENT_VERSION_CODE,
            lastSeenVersionCode = lastSeen,
            firstInstallTimeMs = firstInstall,
            lastUpdateTimeMs = lastUpdate,
            hasExistingUserData = hasExistingData
        )
        if (shouldShow) {
            showWhatsNewDialog = true
        } else if (lastSeen < ReleaseNotesCatalog.CURRENT_VERSION_CODE) {
            context.dataStore.edit {
                it[lastSeenChangelogVersionCodeKey] = ReleaseNotesCatalog.CURRENT_VERSION_CODE
            }
        }
    }

    LaunchedEffect(autoCheckUpdate) {
        if (!autoCheckUpdate) return@LaunchedEffect
        delay(2_500L)
        if (!NetworkConnectivityMonitor.isOnline.value) return@LaunchedEffect
        AppUpdateManager.checkForUpdate(context, silent = true)
            .getOrNull()?.let { pendingUpdate = it }
    }
    val hazeState = remember { HazeState() }
    val chromeHazeState = remember { HazeState() }
    val rootBackdropBounds = remember { PreblurredBackdropBounds() }
    var glassBackdropBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    // Lazily backfill 3-zone wallpaper luminance for upgraded users
    LaunchedEffect(appearance.hasCustomWallpaper, appearance.customWallpaperVersion) {
        if (appearance.hasCustomWallpaper &&
            appearance.wallpaperTopLuminance == appearance.wallpaperLuminance &&
            appearance.wallpaperMidLuminance == appearance.wallpaperLuminance &&
            appearance.wallpaperBottomLuminance == appearance.wallpaperLuminance
        ) {
            WallpaperRepository.backfillZoneLuminancesIfNeeded(context)
        }
    }

    // Lazily ensure V1.2.4 split blur caches exist for upgraded users and decode glass blur on IO
    LaunchedEffect(
        appearance.backdropMode,
        appearance.hasCustomWallpaper,
        appearance.customWallpaperVersion,
        appearance.customWallpaperBlurVersion,
        appearance.customGlassBlurVersion,
        appearance.wallpaperBlurDp,
        appearance.glassBlurDp,
        appearance.glassRenderMode
    ) {
        if (!appearance.hasCustomWallpaper || appearance.backdropMode != BackdropMode.CUSTOM_IMAGE) {
            glassBackdropBitmap = null
            return@LaunchedEffect
        }
        val crispExists = withContext(Dispatchers.IO) { WallpaperRepository.wallpaperFile(context).isFile }
        if (!crispExists) {
            glassBackdropBitmap = null
            return@LaunchedEffect
        }
        val missingWallpaperBlur = appearance.wallpaperBlurDp > 0.5f &&
            withContext(Dispatchers.IO) { !WallpaperRepository.wallpaperBlurredFile(context).isFile }
        val glassBlurNeeded = maxOf(appearance.wallpaperBlurDp, appearance.glassBlurDp) > 0.5f
        val missingGlassBlur = glassBlurNeeded &&
            withContext(Dispatchers.IO) { !WallpaperRepository.glassBlurredFile(context).isFile }
        if (missingWallpaperBlur || missingGlassBlur) {
            WallpaperRepository.regenerateAllBlurs(
                context = context,
                wallpaperBlurDp = appearance.wallpaperBlurDp,
                glassBlurDp = appearance.glassBlurDp
            )
            return@LaunchedEffect
        }
        // Also decode the lightweight 1/4-res frosted wallpaper bitmap in REALTIME_HAZE mode
        // so the Player/Lyric/Queue overlay (which disables offscreen Haze to prevent GPU flicker)
        // still displays crisp window-aligned frosted glass.
        if (appearance.glassBlurDp > 0.5f) {
            val decoded = withContext(Dispatchers.IO) {
                val file = WallpaperRepository.glassBlurredFile(context)
                if (file.isFile) {
                    runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
                } else null
            }
            glassBackdropBitmap = decoded
        } else {
            glassBackdropBitmap = null
        }
    }

    val playerState = LocalPlayerState.current
    // Stored in mutableLongStateOf and passed as lambdas to leaf Canvas nodes
    // so progress ticks NEVER recompose MainScreen, backdrop, or lists!
    val positionState = rememberSaveable(playerState) {
        mutableLongStateOf(playerState?.player?.currentPosition ?: 0L)
    }
    val durationState = rememberSaveable(playerState) {
        mutableLongStateOf(playerState?.player?.duration ?: 0L)
    }
    val isPlaying = playerState?.isPlaying == true
    val restoredProgress by PlaybackSessionStore.pendingRestoredProgress.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val showMiniPlayer = !isOnCropScreen && ((playerState?.player?.mediaItemCount ?: 0) != 0)
    val currentMediaId = playerState?.currentMediaItem?.mediaId
    val currentArtworkUri = playerState?.mediaMetadata?.artworkUri?.toString()
    val currentTitle = playerState?.mediaMetadata?.title?.toString().orEmpty()
    val currentArtist = playerState?.mediaMetadata?.artist?.toString().orEmpty()
    var currentPlayMediaId by rememberPreference(currentPlayMediaIdKey, 0)

    // Keep Dynamic Island overlay controller synced immediately on setting changes
    LaunchedEffect(appearance.globalIslandEnabled) {
        DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
    }
    val globalIslandActive = appearance.globalIslandEnabled &&
        DynamicIslandOverlayController.canDrawOverlays(context)

    // Sample album artwork dominant accent color asynchronously when track changes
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
                        WallpaperRepository.sampleBitmap(result.image.toBitmap()).dominantArgb
                    } else null
                }.getOrNull()
            }
            if (sampled != null) {
                artworkAccentColor = Color(sampled)
            }
        }
    }

    // Bridge dislike & message events into the in-app Dynamic Island capsule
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

    var lastAnnouncedMediaId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentMediaId, currentTitle) {
        if (currentMediaId != null && currentMediaId != lastAnnouncedMediaId) {
            if (lastAnnouncedMediaId != null && currentTitle.isNotBlank() && !globalIslandActive) {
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

    var lastIntelState by remember { mutableStateOf(false) }
    LaunchedEffect(isIntelligenceMode) {
        if (isIntelligenceMode != lastIntelState) {
            lastIntelState = isIntelligenceMode
            InAppIslandBus.emit(InAppIslandEvent.IntelligenceToggled(isIntelligenceMode))
        }
    }

    // High-efficiency progress poller updating state objects without triggering MainScreen recomposition
    LaunchedEffect(playerState, isPlaying, lifecycleOwner) {
        val player = playerState?.player ?: return@LaunchedEffect
        positionState.longValue = player.currentPosition
        durationState.longValue = player.duration
        if (!isPlaying) return@LaunchedEffect

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                positionState.longValue = player.currentPosition
                durationState.longValue = player.duration
                delay(500L)
            }
        }
    }

    LaunchedEffect(currentMediaId) {
        positionState.longValue = 0L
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

    // Keep home-screen widgets synchronized whenever theme mode, wallpaper, or accent changes.
    LaunchedEffect(
        appearance.uiStyleMode,
        appearance.backdropMode,
        appearance.hasCustomWallpaper,
        appearance.wallpaperDominantArgb,
        appearance.followArtworkColor,
        appearance.widgetStyle,
        appearance.widgetOpacity,
        appearance.hasCustomWidgetBg,
        appearance.widgetBgVersion,
        appearance.widgetBgScale,
        appearance.widgetBgFocusX,
        appearance.widgetBgFocusY,
        appearance.widgetBgCrops,
        appearance.widgetBgBlurDp
    ) {
        com.rcmiku.music.widget.SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }

    val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val resolvedScrimAlpha = remember(appearance.manualScrimAlpha, appearance.wallpaperLuminance, isSystemDark) {
        WallpaperReadability.resolveScrimAlpha(appearance, isSystemDark)
    }
    val effectiveDarkTheme = remember(isSystemDark, appearance, resolvedScrimAlpha) {
        AdaptiveWallpaperContrast.shouldUseDarkColorScheme(
            isSystemDark = isSystemDark,
            settings = appearance,
            scrimAlpha = resolvedScrimAlpha
        )
    }
    val preblurredGlassBackdrop = remember(
        glassBackdropBitmap,
        rootBackdropBounds,
        appearance.wallpaperScale,
        appearance.wallpaperOffsetX,
        appearance.wallpaperOffsetY,
        resolvedScrimAlpha,
        isSystemDark
    ) {
        PreblurredGlassBackdrop(
            bitmap = glassBackdropBitmap,
            bounds = rootBackdropBounds,
            wallpaperScale = appearance.wallpaperScale,
            wallpaperOffsetX = appearance.wallpaperOffsetX,
            wallpaperOffsetY = appearance.wallpaperOffsetY,
            scrimAlpha = resolvedScrimAlpha,
            isDark = isSystemDark
        )
    }
    val useRealtimeChromeHaze = appearance.uiStyleMode == UiStyleMode.LIQUID_GLASS &&
        appearance.glassRenderMode == GlassRenderMode.REALTIME_HAZE &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    SnowflakeTheme(
        darkThemeOverride = effectiveDarkTheme,
        customAccentSeed = dynamicAccentSeed
    ) {
        CompositionLocalProvider(
            LocalHazeState provides hazeState,
            LocalChromeHazeState provides chromeHazeState,
            LocalAppearanceSettings provides appearance,
            LocalArtworkAccentColor provides artworkAccentColor,
            LocalPreblurredGlassBackdrop provides preblurredGlassBackdrop,
            LocalEffectiveDarkTheme provides effectiveDarkTheme,
            LocalUiStyleMode provides appearance.uiStyleMode
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        rootBackdropBounds.rootOffsetInWindow = coords.positionInWindow()
                        rootBackdropBounds.rootSize = coords.size
                    }
            ) {
                // Full-bleed edge-to-edge backdrop behind status bar & bottom gesture pill
                SnowflakeBackdropLayer(
                    settings = appearance,
                    hazeState = hazeState,
                    chromeHazeState = chromeHazeState,
                    accentColor = artworkAccentColor,
                    artworkUri = currentArtworkUri
                )

                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showNavigationBar && !showPlayer && !isOnCropScreen,
                            enter = expandVertically(
                                animationSpec = tween(durationMillis = 200, easing = EmphasizedDecelerateEasing)
                            ) + fadeIn(
                                animationSpec = tween(durationMillis = 180, easing = EmphasizedDecelerateEasing)
                            ),
                            exit = shrinkVertically(
                                animationSpec = tween(durationMillis = 160, easing = EmphasizedAccelerateEasing)
                            ) + fadeOut(
                                animationSpec = tween(durationMillis = 140, easing = EmphasizedAccelerateEasing)
                            )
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
                                    hazeStateOverride = LocalChromeHazeState.current,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                ) {
                                    val navColors = rememberAdaptiveGlassContentColors(
                                        zone = WallpaperZone.BOTTOM,
                                        glassOpacityOverride = 0.36f
                                    )
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        // Consume taps & drags on capsule blank/edge space so they never bleed through
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            awaitPointerEvent(PointerEventPass.Main)
                                                                .changes
                                                                .forEach { it.consume() }
                                                        }
                                                    }
                                                }
                                        )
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
                                                            if (navColors.isLightOnDark) {
                                                                Color(0xFF9CD8FF)
                                                            } else {
                                                                MaterialTheme.colorScheme.primary
                                                            }
                                                        } else {
                                                            navColors.secondaryContent
                                                        },
                                                        modifier = Modifier.size(if (selected) 28.dp else 25.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    content = { padding ->
                        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val stableMiniPlayerBottom = navBarBottom + if (showNavigationBar) 80.dp else 8.dp
                        val tabBottomPadding = navBarBottom + 80.dp + if (showMiniPlayer) MiniPlayerHeight + 16.dp else 16.dp
                        val secondaryBottomPadding = navBarBottom + if (showMiniPlayer) MiniPlayerHeight + 24.dp else 16.dp

                        if (!isOnCropScreen) {
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .zIndex(1f)
                                    .fillMaxSize()
                            ) {
                                playerState?.mediaMetadata?.let { meta ->
                                    val metaDuration = meta.extras?.getLong(
                                        com.rcmiku.music.constants.MediaSessionConstants.EXTRA_DURATION_MS
                                    ) ?: 0L
                                    PlayerTransform(
                                        mediaMetadata = meta,
                                        positionProvider = {
                                            PlaybackSessionStore.resolveDisplayPlaybackProgress(
                                                currentMediaId = currentMediaId,
                                                currentPositionMs = positionState.longValue,
                                                playerDurationMs = durationState.longValue,
                                                metadataDurationMs = metaDuration,
                                                restoredProgress = restoredProgress
                                            ).first
                                        },
                                        durationProvider = {
                                            PlaybackSessionStore.resolveDisplayPlaybackProgress(
                                                currentMediaId = currentMediaId,
                                                currentPositionMs = positionState.longValue,
                                                playerDurationMs = durationState.longValue,
                                                metadataDurationMs = metaDuration,
                                                restoredProgress = restoredProgress
                                            ).second
                                        },
                                        onBackPressed = { showPlayer = false },
                                        onClick = { showPlayer = true },
                                        onPositionUpdate = { updatePosition ->
                                            positionState.longValue = updatePosition
                                        },
                                        navController = navController,
                                        miniPlayerBottomPadding = stableMiniPlayerBottom
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .let { m ->
                                    if (useRealtimeChromeHaze) {
                                        m.hazeSource(state = chromeHazeState, zIndex = 1f)
                                    } else m
                                }
                        ) {
                            NavGraph(
                                navController = navController,
                                tabBottomPadding = tabBottomPadding,
                                secondaryBottomPadding = secondaryBottomPadding
                            )
                        }
                    }
                )

                // Subtle non-intrusive offline indicator (never forces switching to local music)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isOnline && !showPlayer && !isOnCropScreen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 6.dp, start = 16.dp, end = 16.dp)
                        .zIndex(9f)
                ) {
                    androidx.compose.material3.Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            androidx.compose.material3.Text(
                                text = "当前处于离线状态",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            androidx.compose.material3.Text(
                                text = "查看本地音乐",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    navController.navigate(Screen.LocalMusic.route)
                                }
                            )
                        }
                    }
                }

                // Always mount in-app capsule for dislike undo / intelligence feedback,
                // suppressing duplicate track-change & recognize pills when global island is active.
                if (!isOnCropScreen) {
                    InAppDynamicIsland(
                        recognizeState = recognizeState,
                        isOnRecognizeScreen = isOnRecognizeScreen,
                        suppressGlobalDuplicates = globalIslandActive,
                        onOpenRecognize = { navController.navigate(Screen.Recognize.route) },
                        onUndoDislike = { songId ->
                            scope.launch { DislikedTrackRepository.remove(context, songId) }
                        },
                        modifier = Modifier.zIndex(10f)
                    )
                }

                pendingUpdate?.let { update ->
                    AppUpdateDialog(
                        update = update,
                        onDismiss = { pendingUpdate = null }
                    )
                }

                if (showWhatsNewDialog) {
                    ReleaseNotesDialog(
                        entry = ReleaseNotesCatalog.currentNotes,
                        onDismiss = {
                            showWhatsNewDialog = false
                            scope.launch {
                                context.dataStore.edit {
                                    it[lastSeenChangelogVersionCodeKey] = ReleaseNotesCatalog.CURRENT_VERSION_CODE
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
