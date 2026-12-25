package com.rcmiku.music.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil3.compose.AsyncImage
import com.rcmiku.music.MainActivity
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.GlobalIslandConfigRules
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.CustomLyricBindingStore
import com.rcmiku.music.data.CustomLyricFontSetState
import com.rcmiku.music.data.CustomLyricFontStore
import com.rcmiku.music.data.LyricFontSlot
import com.rcmiku.music.data.LyricOffsetStore
import com.rcmiku.music.data.buildMultiFontAnnotatedString
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.utils.BiliLyricMatcher
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.search.SearchApi
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.removeSongAndAdvance
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.playback.PlayerController
import com.rcmiku.music.recognize.RecognizeCaptureHub
import com.rcmiku.music.recognize.RecognizeUiState
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Host-independent singleton Dynamic Island overlay controller.
 *
 * Driven directly by the foreground PlaybackService ExoPlayer (never killed by Android 16
 * while audio plays) and shared with AudioRecognizeForegroundService / standalone fallback
 * when no playback session is active. Guarantees a single overlay window, two-tier fixed
 * heights (104dp / 236dp), DataStore first-frame gating, metadata-deferred flash handling,
 * and a 120ms visibility fallback so the island never stalls invisible.
 */
@OptIn(UnstableApi::class)
object DynamicIslandOverlayController {

    interface PlaybackHostActions {
        fun toggleLike(songId: Long, currentlyLiked: Boolean)
        fun dislikeCurrentTrack(song: Song, mediaId: String)
    }

    private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedState = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        fun onAttach() {
            savedState.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun onDetach() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
    }

    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var observersStarted = false
    private var settingsLoaded = false

    // Active host tokens (single window regardless of how many hosts are active)
    private var playbackHostRef: Service? = null
    private var recognizeHostRef: Service? = null
    private var standaloneHostRef: Service? = null

    private var boundPlayer: Player? = null
    private var boundActions: PlaybackHostActions? = null

    private var currentSettings by mutableStateOf(AppearanceSettings())
    private var isLandscape by mutableStateOf(false)

    // Reactive track snapshot driven directly by real ExoPlayer.Listener
    private var trackMediaId by mutableStateOf<String?>(null)
    private var trackTitle by mutableStateOf("")
    private var trackArtist by mutableStateOf("")
    private var trackArtworkUri by mutableStateOf<String?>(null)
    private var isPlaying by mutableStateOf(false)

    // Transient state machine & GPU visibility flags
    private var isCardVisible by mutableStateOf(false)
    private var forceVisibleNonce by mutableIntStateOf(0)
    private var attachGeneration by mutableIntStateOf(0)
    private var isTrackFlashActive by mutableStateOf(false)
    private var isExpanded by mutableStateOf(false)
    private var isMatchedShowing by mutableStateOf(false)
    private var dismissedListeningSession by mutableStateOf(false)
    private var interactionNonce by mutableIntStateOf(0)
    private var expandedAtElapsedMs by mutableLongStateOf(0L)

    private var lastAnnouncedMediaId: String? = null
    private var pendingTrackEvent: DynamicIslandStateGuard.PendingTrackEvent? = null
    private var pendingManualReplay = false
    private var lastMatchedSongId: Long? = null

    private var transitionDebounceJob: Job? = null
    private var autoHideJob: Job? = null
    private var detachJob: Job? = null
    private var visibilityFallbackJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncTrackSnapshotFromPlayer(boundPlayer)
            val isManualReplay = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            if (isManualReplay) {
                pendingManualReplay = true
            }
            scheduleDebouncedTrackTransition()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncTrackSnapshotFromPlayer(boundPlayer)
            scheduleDebouncedTrackTransition()
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }
    }

    fun canDrawOverlays(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun isPlaybackHostBound(): Boolean = playbackHostRef != null

    fun bindPlaybackHost(service: Service, player: Player, actions: PlaybackHostActions) {
        val ctx = service.applicationContext
        ensureInitialized(ctx)
        playbackHostRef = service
        boundActions = actions

        if (boundPlayer !== player) {
            boundPlayer?.removeListener(playerListener)
            boundPlayer = player
            syncTrackSnapshotFromPlayer(player)
            lastAnnouncedMediaId = DynamicIslandStateGuard.resolveInitialBindBaseline(
                currentMediaId = trackMediaId,
                currentTitle = trackTitle,
                isPlaying = player.isPlaying,
                existingLastAnnouncedMediaId = lastAnnouncedMediaId
            )
            player.addListener(playerListener)
        }

        // Foreground PlaybackService takes over hosting; retire redundant standalone service.
        if (standaloneHostRef != null) {
            GlobalDynamicIslandService.stop(ctx)
        }
        refreshOverlayAttachment()
    }

    fun unbindPlaybackHost(service: Service) {
        if (playbackHostRef !== service) return
        playbackHostRef = null
        boundPlayer?.removeListener(playerListener)
        boundPlayer = null
        boundActions = null
        transitionDebounceJob?.cancel()
        pendingManualReplay = false
        onHostsChanged()
    }

    fun bindRecognizeHost(service: Service) {
        ensureInitialized(service.applicationContext)
        recognizeHostRef = service
        refreshOverlayAttachment()
    }

    fun unbindRecognizeHost(service: Service) {
        if (recognizeHostRef !== service) return
        recognizeHostRef = null
        val ctx = appContext
        // If a 6s Matched card is still displaying after AudioRecognizeForegroundService stops
        // and PlaybackService isn't running, briefly hand off to the standalone fallback service.
        if (ctx != null &&
            playbackHostRef == null &&
            standaloneHostRef == null &&
            shouldCurrentlyShow()
        ) {
            GlobalDynamicIslandService.syncRunning(ctx, true)
        } else {
            onHostsChanged()
        }
    }

    /**
     * Attaches the standalone fallback service only if PlaybackService is not already hosting.
     * Returns false when the caller should stopSelf() immediately.
     */
    fun bindStandaloneHost(service: Service): Boolean {
        if (playbackHostRef != null) return false
        ensureInitialized(service.applicationContext)
        standaloneHostRef = service
        refreshOverlayAttachment()
        return true
    }

    fun unbindStandaloneHost(service: Service) {
        if (standaloneHostRef !== service) return
        standaloneHostRef = null
        onHostsChanged()
    }

    fun onConfigurationChanged(context: Context, newConfig: Configuration) {
        ensureInitialized(context.applicationContext)
        isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (isLandscape && currentSettings.islandHideInLandscape) {
            dismissAllImmediate()
        } else {
            updateOverlayLayout(isExpandedNow = isExpanded)
            refreshOverlayAttachment()
        }
    }

    fun onSettingsOrPermissionChanged(context: Context) {
        val ctx = context.applicationContext
        ensureInitialized(ctx)
        if (!canDrawOverlays(ctx) || (settingsLoaded && !currentSettings.globalIslandEnabled)) {
            dismissAllImmediate()
            if (standaloneHostRef != null) {
                GlobalDynamicIslandService.stop(ctx)
            }
            return
        }
        refreshOverlayAttachment()
        val hasRecognize = RecognizeCaptureHub.state.value is RecognizeUiState.Listening || isMatchedShowing
        if (DynamicIslandStateGuard.shouldRunStandaloneHost(
                playbackServiceBound = playbackHostRef != null,
                enabled = currentSettings.globalIslandEnabled,
                hasOverlayPermission = canDrawOverlays(ctx),
                hasActiveOverlayOrRecognize = hasRecognize
            )
        ) {
            GlobalDynamicIslandService.syncRunning(ctx, true)
        }
    }

    private fun ensureInitialized(ctx: Context) {
        if (appContext == null) {
            appContext = ctx
            windowManager = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            isLandscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        if (observersStarted) return
        observersStarted = true

        controllerScope.launch {
            AppearanceRepository.observe(ctx).collect { settings ->
                val wasLoaded = settingsLoaded
                currentSettings = settings
                settingsLoaded = true

                if (!settings.globalIslandEnabled || !canDrawOverlays(ctx)) {
                    pendingTrackEvent = null
                    dismissAllImmediate()
                    if (standaloneHostRef != null && playbackHostRef == null) {
                        GlobalDynamicIslandService.stop(ctx)
                    }
                    return@collect
                }

                if (!wasLoaded) {
                    // Replay any track transition queued before DataStore emitted its first frame.
                    pendingTrackEvent?.let { pending ->
                        pendingTrackEvent = null
                        evaluateAndApplyTransition(
                            mediaId = pending.mediaId,
                            title = pending.title,
                            isManualReplay = pending.isManualReplay
                        )
                    }
                }
                refreshOverlayAttachment()
            }
        }

        controllerScope.launch {
            RecognizeCaptureHub.state.collect { state ->
                when (state) {
                    is RecognizeUiState.Listening -> {
                        isMatchedShowing = false
                        lastMatchedSongId = null
                        refreshOverlayAttachment()
                    }

                    is RecognizeUiState.Matched -> {
                        dismissedListeningSession = false
                        val topId = state.candidates.firstOrNull()?.song?.id
                        if (topId != null && topId != lastMatchedSongId) {
                            lastMatchedSongId = topId
                            isExpanded = false
                            isTrackFlashActive = false
                            isMatchedShowing = true
                            refreshOverlayAttachment()
                            scheduleAutoHide()
                        }
                    }

                    else -> {
                        dismissedListeningSession = false
                        lastMatchedSongId = null
                        if (isMatchedShowing) {
                            isMatchedShowing = false
                        }
                        refreshOverlayAttachment()
                    }
                }
            }
        }
    }

    private fun onHostsChanged() {
        val noHosts = playbackHostRef == null && recognizeHostRef == null && standaloneHostRef == null
        if (noHosts && !shouldCurrentlyShow()) {
            dismissAllImmediate()
        } else {
            refreshOverlayAttachment()
        }
    }

    private fun activePlayer(): Player? = boundPlayer ?: PlayerController.controller

    private fun syncTrackSnapshotFromPlayer(player: Player?) {
        val p = player ?: return
        val item = p.currentMediaItem
        val meta = p.mediaMetadata
        trackMediaId = item?.mediaId
        trackTitle = meta.title?.toString().orEmpty()
        trackArtist = meta.artist?.toString().orEmpty()
        trackArtworkUri = meta.artworkUri?.toString()
        isPlaying = p.isPlaying
    }

    private fun scheduleDebouncedTrackTransition() {
        transitionDebounceJob?.cancel()
        transitionDebounceJob = controllerScope.launch {
            delay(GlobalIslandConfigRules.TRANSITION_DEBOUNCE_MS)
            val isManual = pendingManualReplay
            pendingManualReplay = false
            evaluateAndApplyTransition(
                mediaId = trackMediaId,
                title = trackTitle,
                isManualReplay = isManual
            )
        }
    }

    private fun evaluateAndApplyTransition(
        mediaId: String?,
        title: String,
        isManualReplay: Boolean
    ) {
        val ctx = appContext ?: return
        val decision = DynamicIslandStateGuard.evaluateTrackTransition(
            settingsLoaded = settingsLoaded,
            globalIslandEnabled = currentSettings.globalIslandEnabled,
            hasOverlayPermission = canDrawOverlays(ctx),
            isLandscape = isLandscape,
            hideInLandscape = currentSettings.islandHideInLandscape,
            mediaId = mediaId,
            title = title,
            lastAnnouncedMediaId = lastAnnouncedMediaId,
            isManualReplay = isManualReplay
        )
        lastAnnouncedMediaId = decision.nextLastAnnouncedMediaId
        pendingTrackEvent = decision.nextPendingEvent
        if (!decision.shouldFlash) return

        if (isExpanded) {
            cancelPendingDetach()
            isCardVisible = true
            interactionNonce++
            scheduleAutoHide()
        } else {
            isMatchedShowing = false
            isTrackFlashActive = true
            refreshOverlayAttachment()
            scheduleAutoHide()
        }
    }

    private fun scheduleAutoHide() {
        autoHideJob?.cancel()
        val timeout = GlobalIslandConfigRules.remainingTimeoutMs(
            isExpanded = isExpanded,
            isMatchedShowing = isMatchedShowing,
            isTrackFlashActive = isTrackFlashActive
        ) ?: return
        autoHideJob = controllerScope.launch {
            delay(timeout)
            dismissAnimated()
        }
    }

    private fun isListeningVisible(): Boolean =
        RecognizeCaptureHub.state.value is RecognizeUiState.Listening && !dismissedListeningSession

    private fun shouldCurrentlyShow(): Boolean {
        val ctx = appContext ?: return false
        return GlobalIslandConfigRules.shouldShowOverlay(
            enabled = currentSettings.globalIslandEnabled,
            hasOverlayPermission = canDrawOverlays(ctx),
            isLandscape = isLandscape,
            hideInLandscape = currentSettings.islandHideInLandscape,
            isRecognizing = isListeningVisible(),
            isMatchedShowing = isMatchedShowing,
            isTrackFlashActive = isTrackFlashActive,
            isExpanded = isExpanded
        )
    }

    private fun expandCard() {
        if (!isExpanded) {
            cancelPendingDetach()
            expandedAtElapsedMs = SystemClock.elapsedRealtime()
            updateOverlayLayout(isExpandedNow = true)
            isExpanded = true
            isTrackFlashActive = false
            isCardVisible = true
            interactionNonce++
            scheduleAutoHide()
        }
    }

    private fun bumpInteraction() {
        interactionNonce++
        scheduleAutoHide()
    }

    private fun cancelPendingDetach() {
        detachJob?.cancel()
        detachJob = null
    }

    private fun dismissAnimated(fromRecognizeSwipe: Boolean = false) {
        autoHideJob?.cancel()
        autoHideJob = null
        visibilityFallbackJob?.cancel()
        visibilityFallbackJob = null
        if (fromRecognizeSwipe && RecognizeCaptureHub.state.value is RecognizeUiState.Listening) {
            dismissedListeningSession = true
        }
        if (overlayView == null) {
            isCardVisible = false
            isExpanded = false
            isTrackFlashActive = false
            isMatchedShowing = false
            return
        }
        isCardVisible = false
        cancelPendingDetach()
        detachJob = controllerScope.launch {
            delay(GlobalIslandConfigRules.EXIT_ANIMATION_MS)
            isExpanded = false
            isTrackFlashActive = false
            isMatchedShowing = false
            detachOverlayView()
            detachJob = null
            // Retire standalone fallback service cleanly once overlay is detached.
            val ctx = appContext
            if (ctx != null && standaloneHostRef != null && playbackHostRef == null && !isListeningVisible()) {
                GlobalDynamicIslandService.stop(ctx)
            }
        }
    }

    private fun dismissAllImmediate() {
        autoHideJob?.cancel()
        autoHideJob = null
        visibilityFallbackJob?.cancel()
        visibilityFallbackJob = null
        cancelPendingDetach()
        isCardVisible = false
        isExpanded = false
        isTrackFlashActive = false
        isMatchedShowing = false
        detachOverlayView()
    }

    private fun refreshOverlayAttachment() {
        val shouldShow = shouldCurrentlyShow()
        if (GlobalIslandConfigRules.shouldCancelPendingDetach(detachJob?.isActive == true, shouldShow)) {
            cancelPendingDetach()
        }
        if (shouldShow) {
            val wasNull = overlayView == null
            attachOverlayIfNeeded()
            updateOverlayLayout(isExpandedNow = isExpanded)
            if (!wasNull) {
                isCardVisible = true
            }
        } else if (overlayView != null && detachJob?.isActive != true) {
            dismissAnimated()
        }
    }

    private fun resolveScreenWidthPx(ctx: Context, wm: WindowManager): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wm.currentWindowMetrics.bounds.width() }
                .getOrDefault(ctx.resources.displayMetrics.widthPixels)
        } else {
            ctx.resources.displayMetrics.widthPixels
        }

    private fun resolveFixedWindowWidthPx(ctx: Context, wm: WindowManager): Int =
        (resolveScreenWidthPx(ctx, wm) * 0.94f).toInt().coerceAtLeast(1)

    private fun resolveTopCutoutRect(
        ctx: Context,
        wm: WindowManager
    ): DynamicIslandCutoutGeometry.CutoutRect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val metricsInsets = wm.currentWindowMetrics.windowInsets
            val cutout = metricsInsets.displayCutout ?: return@runCatching null
            val statusTop = metricsInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val topRect = cutout.boundingRectTop.takeIf { !it.isEmpty }
                ?: cutout.boundingRects.firstOrNull {
                    it.top <= maxOf(statusTop, dpToPx(ctx, 24f)) && it.width() > 0 && it.height() > 0
                }
            topRect?.let {
                DynamicIslandCutoutGeometry.CutoutRect(
                    left = it.left,
                    top = it.top,
                    right = it.right,
                    bottom = it.bottom
                )
            }
        }.getOrNull()
    }

    private fun resolveCutoutAnchor(ctx: Context, wm: WindowManager): DynamicIslandCutoutGeometry.CutoutAnchor {
        val screenW = resolveScreenWidthPx(ctx, wm)
        val windowW = resolveFixedWindowWidthPx(ctx, wm).toFloat()
        val windowLeft = ((screenW - windowW) * 0.5f).coerceAtLeast(0f)
        val belowCutoutTopPx = resolveBelowCutoutTopPx(ctx, wm).toFloat()
        val compactCardW = screenW * 0.84f
        val compactCardH = dpToPx(ctx, 58f).toFloat()
        val cutoutRect = resolveTopCutoutRect(ctx, wm)
        return DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = belowCutoutTopPx,
            compactCardWidthPx = compactCardW,
            compactCardHeightPx = compactCardH,
            cutoutRect = cutoutRect
        )
    }

    private fun attachOverlayIfNeeded() {
        val ctx = appContext ?: return
        if (overlayView != null || !canDrawOverlays(ctx)) return
        val wm = windowManager ?: return

        isCardVisible = false
        forceVisibleNonce = 0
        attachGeneration++

        val belowCutoutTopPx = resolveBelowCutoutTopPx(ctx, wm)
        val params = WindowManager.LayoutParams(
            resolveFixedWindowWidthPx(ctx, wm),
            // Start window at y=0 with transparent cutout stage above the card so enter/exit
            // animations travel cleanly to/from the physical camera cutout with ZERO hard clipping!
            belowCutoutTopPx + dpToPx(ctx, GlobalIslandConfigRules.windowHeightDp(isExpanded).toFloat()),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            buildBaseFlags(watchOutside = isExpanded),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        layoutParams = params

        val owner = OverlayLifecycleOwner().also { it.onAttach() }
        overlayLifecycleOwner = owner

        val view = ComposeView(ctx).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val recognizeState by RecognizeCaptureHub.state.collectAsState()
                val liveBelowCutoutTopPx = resolveBelowCutoutTopPx(ctx, wm)
                val cutoutAnchor = resolveCutoutAnchor(ctx, wm)
                TransientDynamicIslandContent(
                    settings = currentSettings,
                    attachGeneration = attachGeneration,
                    isCardVisible = isCardVisible,
                    forceVisibleNonce = forceVisibleNonce,
                    belowCutoutTopPx = liveBelowCutoutTopPx,
                    cutoutAnchor = cutoutAnchor,
                    title = trackTitle,
                    artist = trackArtist,
                    artworkUri = trackArtworkUri,
                    mediaId = trackMediaId,
                    isPlaying = isPlaying,
                    isExpanded = isExpanded,
                    isListeningVisible = recognizeState is RecognizeUiState.Listening && !dismissedListeningSession,
                    recognizeState = recognizeState,
                    isMatchedShowing = isMatchedShowing,
                    interactionNonce = interactionNonce,
                    playerProvider = { activePlayer() },
                    hostActionsProvider = { boundActions },
                    onExpand = { expandCard() },
                    onInteraction = { bumpInteraction() },
                    onDismiss = { fromRecognize -> dismissAnimated(fromRecognize) },
                    onTransparentGapTap = {
                        if (GlobalIslandConfigRules.canDismissOnOutsideTouch(
                                isExpanded = isExpanded,
                                expandedAtElapsedMs = expandedAtElapsedMs,
                                nowElapsedMs = SystemClock.elapsedRealtime()
                            )
                        ) {
                            dismissAnimated()
                        }
                    },
                    onOpenApp = {
                        dismissAnimated()
                        val launch = Intent(ctx, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { ctx.startActivity(launch) }
                    }
                )
            }
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE &&
                    GlobalIslandConfigRules.canDismissOnOutsideTouch(
                        isExpanded = isExpanded,
                        expandedAtElapsedMs = expandedAtElapsedMs,
                        nowElapsedMs = SystemClock.elapsedRealtime()
                    )
                ) {
                    dismissAnimated()
                    true
                } else {
                    false
                }
            }
        }

        runCatching {
            wm.addView(view, params)
            overlayView = view
            isCardVisible = true
            // 120ms safety fallback: if cross-app or wake-from-screen-off stalls withFrameNanos,
            // force the card visible so it never stays stuck at alpha = 0.
            visibilityFallbackJob?.cancel()
            visibilityFallbackJob = controllerScope.launch {
                delay(120L)
                if (overlayView === view && shouldCurrentlyShow()) {
                    isCardVisible = true
                    forceVisibleNonce++
                }
            }
        }.onFailure {
            owner.onDetach()
            overlayLifecycleOwner = null
            overlayView = null
        }
    }

    private fun detachOverlayView() {
        visibilityFallbackJob?.cancel()
        visibilityFallbackJob = null
        val view = overlayView
        overlayView = null
        layoutParams = null
        if (view != null) {
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        overlayLifecycleOwner?.onDetach()
        overlayLifecycleOwner = null
    }

    private fun buildBaseFlags(watchOutside: Boolean): Int {
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        return if (watchOutside) base or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else base
    }

    private fun updateOverlayLayout(isExpandedNow: Boolean) {
        val ctx = appContext ?: return
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val nextFlags = buildBaseFlags(watchOutside = isExpandedNow)
        val nextY = 0
        val nextW = resolveFixedWindowWidthPx(ctx, wm)
        val nextH = resolveBelowCutoutTopPx(ctx, wm) +
            dpToPx(ctx, GlobalIslandConfigRules.windowHeightDp(isExpandedNow).toFloat())
        if (params.flags != nextFlags || params.y != nextY || params.width != nextW || params.height != nextH) {
            params.flags = nextFlags
            params.y = nextY
            params.width = nextW
            params.height = nextH
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    private fun resolveBelowCutoutTopPx(ctx: Context, wm: WindowManager): Int {
        val marginPx = dpToPx(ctx, 6f)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val metricsInsets = wm.currentWindowMetrics.windowInsets
                val statusTop = metricsInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                val cutoutTop = metricsInsets.displayCutout?.safeInsetTop ?: 0
                maxOf(statusTop, cutoutTop, dpToPx(ctx, 24f)) + marginPx
            }.getOrDefault(dpToPx(ctx, 36f))
        } else {
            val resId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
            val statusBarPx = if (resId > 0) ctx.resources.getDimensionPixelSize(resId) else dpToPx(ctx, 24f)
            statusBarPx + marginPx
        }
    }

    private fun dpToPx(ctx: Context, dp: Float): Int =
        (dp * ctx.resources.displayMetrics.density).toInt()
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransientDynamicIslandContent(
    settings: AppearanceSettings,
    attachGeneration: Int,
    isCardVisible: Boolean,
    forceVisibleNonce: Int,
    belowCutoutTopPx: Int,
    cutoutAnchor: DynamicIslandCutoutGeometry.CutoutAnchor,
    title: String,
    artist: String,
    artworkUri: String?,
    mediaId: String?,
    isPlaying: Boolean,
    isExpanded: Boolean,
    isListeningVisible: Boolean,
    recognizeState: RecognizeUiState,
    isMatchedShowing: Boolean,
    interactionNonce: Int,
    playerProvider: () -> Player?,
    hostActionsProvider: () -> DynamicIslandOverlayController.PlaybackHostActions?,
    onExpand: () -> Unit,
    onInteraction: () -> Unit,
    onDismiss: (fromRecognizeSwipe: Boolean) -> Unit,
    onTransparentGapTap: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val favoriteIds by remember(context) {
        context.favoriteSongIdsDatastore.data.map { it.songIdsList }
    }.collectAsState(initial = emptyList())
    val biliFavBvids by remember { BiliFavoriteStore.observeBvids(context) }
        .collectAsState(initial = emptySet())
    val floatingLyricEnabled by remember {
        context.dataStore.data.map { it[floatingLyricEnabledKey] ?: false }
    }.collectAsState(initial = false)
    val floatingLyricLocked by remember {
        context.dataStore.data.map { it[floatingLyricLockedKey] ?: false }
    }.collectAsState(initial = false)
    val customLyricFontSet by remember {
        CustomLyricFontStore.observeFontSet(context)
    }.collectAsState(initial = CustomLyricFontSetState())
    val generalLyricFont = remember(customLyricFontSet.general) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.GENERAL_CJK, customLyricFontSet.general)
    }
    val latinLyricFont = remember(customLyricFontSet.latin) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.LATIN_EN, customLyricFontSet.latin)
    }
    val jpKrLyricFont = remember(customLyricFontSet.jpKr) {
        CustomLyricFontStore.resolveComposeFontFamily(LyricFontSlot.JP_KR, customLyricFontSet.jpKr)
    }
    val lyricOffsetsMap by remember {
        LyricOffsetStore.observeAll(context)
    }.collectAsState(initial = emptyMap())
    val currentLyricOffsetMs = mediaId?.let { lyricOffsetsMap[it] } ?: 0L
    val isIntelligence by IntelligenceModeState.active.collectAsState()

    // Guarantee enter animation runs cleanly after first composed frame, with forced fallback.
    var renderedVisible by remember(attachGeneration) { mutableStateOf(false) }
    LaunchedEffect(attachGeneration, isCardVisible, forceVisibleNonce) {
        if (isCardVisible) {
            if (!renderedVisible) {
                if (forceVisibleNonce == 0) {
                    withFrameNanos { }
                }
                renderedVisible = true
            }
        } else {
            renderedVisible = false
        }
    }

    // Symmetric two-layer GPU Enter & Exit animations anchored to hardware DisplayCutout:
    // - Shell expands/contracts smoothly between cutout pill & card with zero clipping at y=0.
    // - Inner content fades in slightly after shell widens & fades out fast before shrink.
    val shellEnterSpring = remember { spring<Float>(dampingRatio = 0.80f, stiffness = 680f) }
    val shellExitTween = remember {
        tween<Float>(
            durationMillis = 185,
            easing = FastOutLinearInEasing
        )
    }
    val cardAlpha by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else 0f,
        animationSpec = if (renderedVisible) {
            tween(durationMillis = 85)
        } else {
            tween(durationMillis = 70, delayMillis = 115, easing = FastOutLinearInEasing)
        },
        label = "islandShellAlpha"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else 0f,
        animationSpec = if (renderedVisible) {
            tween(durationMillis = 130, delayMillis = 60)
        } else {
            tween(durationMillis = 75, easing = FastOutLinearInEasing)
        },
        label = "islandContentAlpha"
    )
    val cardScaleX by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else cutoutAnchor.hiddenScaleX,
        animationSpec = if (renderedVisible) shellEnterSpring else shellExitTween,
        label = "islandScaleX"
    )
    val cardScaleY by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else cutoutAnchor.hiddenScaleY,
        animationSpec = if (renderedVisible) shellEnterSpring else shellExitTween,
        label = "islandScaleY"
    )
    val cardTranslationYPx by animateFloatAsState(
        targetValue = if (renderedVisible) 0f else cutoutAnchor.hiddenTranslationYPx,
        animationSpec = if (renderedVisible) shellEnterSpring else shellExitTween,
        label = "islandTranslateY"
    )
    val topStagePaddingDp = remember(belowCutoutTopPx, density) {
        with(density) { belowCutoutTopPx.toDp() }
    }

    val screenWidthDp = context.resources.configuration.screenWidthDp
    val targetWidth by animateDpAsState(
        targetValue = if (isExpanded) (screenWidthDp * 0.92f).dp else (screenWidthDp * 0.84f).dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 1100f),
        label = "islandWidth"
    )
    val targetCorner by animateDpAsState(
        targetValue = if (isExpanded) 28.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 1100f),
        label = "islandCorner"
    )

    val swipeThresholdPx = remember(density) {
        with(density) { GlobalIslandConfigRules.SWIPE_DISMISS_THRESHOLD_DP.dp.toPx() }
    }
    var accumulatedDragY by remember { mutableFloatStateOf(0f) }

    // Poll position gently ONLY while expanded AND playing (directly reads real ExoPlayer!)
    var positionMs by remember {
        mutableLongStateOf(playerProvider()?.currentPosition?.coerceAtLeast(0L) ?: 0L)
    }
    var durationMs by remember {
        mutableLongStateOf(playerProvider()?.duration?.coerceAtLeast(0L) ?: 0L)
    }
    LaunchedEffect(isExpanded, isPlaying, mediaId) {
        val p = playerProvider() ?: return@LaunchedEffect
        positionMs = p.currentPosition.coerceAtLeast(0L)
        durationMs = p.duration.coerceAtLeast(0L)
        if (!isExpanded || !isPlaying) return@LaunchedEffect
        while (isActive) {
            val active = playerProvider() ?: break
            positionMs = active.currentPosition.coerceAtLeast(0L)
            durationMs = active.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    var parsedLyrics by remember { mutableStateOf<ParsedLyrics>(ParsedLyrics.Empty) }
    LaunchedEffect(isExpanded, mediaId) {
        if (!isExpanded) return@LaunchedEffect
        val id = mediaId ?: run {
            parsedLyrics = ParsedLyrics.Empty
            return@LaunchedEffect
        }
        // IMPORTANT: Snapshot all Player / MediaItem fields on the MAIN thread BEFORE
        // entering Dispatchers.IO. Never touch playerProvider() or ExoPlayer off-main!
        val currentItem = runCatching { playerProvider()?.currentMediaItem }.getOrNull()
        val extras = currentItem?.mediaMetadata?.extras
        val snapshot = IslandLyricTrackSnapshot.from(
            mediaId = id,
            title = title.ifBlank { currentItem?.mediaMetadata?.title?.toString().orEmpty() },
            artist = artist.ifBlank { currentItem?.mediaMetadata?.artist?.toString().orEmpty() },
            filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH),
            contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
                ?: currentItem?.localConfiguration?.uri?.toString(),
            durationMs = (extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L)
                .takeIf { it > 0L } ?: durationMs.coerceAtLeast(0L)
        )
        parsedLyrics = ParsedLyrics.Empty
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val binding = CustomLyricBindingStore.get(context, snapshot.mediaId)
                if (!binding?.customLrcText.isNullOrBlank()) {
                    return@runCatching YrcParser.parse(yrc = null, lrc = binding!!.customLrcText)
                }
                val boundNeteaseId = binding?.neteaseSongId ?: snapshot.onlineSongId
                if (boundNeteaseId != null) {
                    val v1 = PlayerApi.lyricV1(boundNeteaseId).getOrNull()
                    val resp = if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
                        v1
                    } else {
                        PlayerApi.songLyric(boundNeteaseId).getOrNull() ?: v1
                    }
                    return@runCatching if (resp != null) {
                        YrcParser.parse(
                            yrc = resp.yrc?.lyric,
                            ytlrc = resp.ytlrc?.lyric,
                            yromalrc = resp.yromalrc?.lyric,
                            lrc = resp.lrc?.lyric,
                            tlyric = resp.tlyric?.lyric,
                            romalrc = resp.romalrc?.lyric
                        )
                    } else ParsedLyrics.Empty
                }
                when (snapshot.sourceKind) {
                    IslandLyricSourceKind.LOCAL -> {
                        val localText = LocalAudioScanner.loadLocalLyric(
                            context = context,
                            filePath = snapshot.filePath,
                            contentUri = snapshot.contentUri
                        )
                        if (!localText.isNullOrBlank()) {
                            YrcParser.parse(yrc = null, lrc = localText)
                        } else ParsedLyrics.Empty
                    }
                    IslandLyricSourceKind.BILIBILI -> {
                        val query = BiliLyricMatcher.cleanSearchQuery(snapshot.title, snapshot.artist)
                        if (query.isBlank()) return@runCatching ParsedLyrics.Empty
                        val candidates = SearchApi.search(0, 10, query, SearchType.Song)
                            .getOrNull()?.data?.resources.orEmpty().mapNotNull { it.song }
                        val best = BiliLyricMatcher.pickBestSongMatch(
                            cleanedTitle = BiliLyricMatcher.cleanTitle(snapshot.title).ifBlank { query },
                            rawAuthor = snapshot.artist,
                            targetDurationSec = (snapshot.durationMs / 1000L).toInt().coerceAtLeast(0),
                            candidates = candidates
                        ) ?: return@runCatching ParsedLyrics.Empty
                        val v1 = PlayerApi.lyricV1(best.id).getOrNull()
                        val resp = if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
                            v1
                        } else {
                            PlayerApi.songLyric(best.id).getOrNull() ?: v1
                        }
                        if (resp != null) {
                            YrcParser.parse(
                                yrc = resp.yrc?.lyric,
                                ytlrc = resp.ytlrc?.lyric,
                                yromalrc = resp.yromalrc?.lyric,
                                lrc = resp.lrc?.lyric,
                                tlyric = resp.tlyric?.lyric,
                                romalrc = resp.romalrc?.lyric
                            )
                        } else ParsedLyrics.Empty
                    }
                    IslandLyricSourceKind.NETEASE -> ParsedLyrics.Empty
                }
            }.getOrDefault(ParsedLyrics.Empty)
        }
        parsedLyrics = loaded
    }

    val currentLyricLine = remember(parsedLyrics, positionMs, currentLyricOffsetMs) {
        val effectivePosMs = (positionMs + currentLyricOffsetMs).coerceAtLeast(0L)
        when (val lyrics = parsedLyrics) {
            is ParsedLyrics.Karaoke -> lyrics.lines.lastOrNull { it.startMs <= effectivePosMs }?.fullText?.trim().orEmpty()
            is ParsedLyrics.PlainLrc -> lyrics.lines.lastOrNull { it.time <= effectivePosMs }?.text?.trim().orEmpty()
            ParsedLyrics.Empty -> ""
        }
    }

    val accentColor = Color(settings.wallpaperDominantArgb)
    val rimBrush = remember(accentColor) {
        Brush.linearGradient(
            listOf(
                Color(0x99BFE8FF),
                accentColor.copy(alpha = 0.55f),
                Color(0x44FFFFFF)
            )
        )
    }
    val shape = RoundedCornerShape(targetCorner)
    val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
    val biliBvid = BiliMediaId.parseBvid(mediaId)
    val isLiked = when {
        biliBvid != null -> biliBvid.lowercase() in biliFavBvids
        onlineId != null -> favoriteIds.contains(onlineId)
        else -> false
    }
    val matchedCandidate = (recognizeState as? RecognizeUiState.Matched)?.candidates?.firstOrNull()

    val performDislike: () -> Unit = {
        val p = playerProvider()
        val idStr = mediaId ?: onlineId?.toString()
        if (onlineId != null && idStr != null) {
            val song = p?.currentMediaItem?.mediaMetadata?.extras
                ?.getString("song")
                ?.let { runCatching { json.decodeFromString<Song>(it) }.getOrNull() }
                ?: Song(
                    id = onlineId,
                    name = title,
                    ar = listOf(Artist(name = artist))
                )
            val actions = hostActionsProvider()
            if (actions != null) {
                actions.dislikeCurrentTrack(song, idStr)
            } else if (p != null) {
                scope.launch {
                    DislikedTrackRepository.dislikeSong(
                        context = context,
                        song = song,
                        isIntelligenceOrFm = isIntelligence
                    )
                    p.removeSongAndAdvance(idStr)
                }
            }
            onInteraction()
        }
    }

    val performToggleLike: () -> Unit = {
        if (biliBvid != null) {
            PlayerController.controller?.sendCustomCommand(
                MediaSessionConstants.CommandToggleLike,
                Bundle.EMPTY
            )
            onInteraction()
        } else if (onlineId != null) {
            val actions = hostActionsProvider()
            if (actions != null) {
                actions.toggleLike(onlineId, isLiked)
            } else {
                PlayerController.controller?.sendCustomCommand(
                    MediaSessionConstants.CommandToggleLike,
                    Bundle.EMPTY
                )
            }
            onInteraction()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isExpanded) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTransparentGapTap
                    )
                } else {
                    Modifier
                }
            )
            .padding(top = topStagePaddingDp),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .width(targetWidth)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(cutoutAnchor.pivotFractionX, 0f)
                    alpha = cardAlpha
                    scaleX = cardScaleX
                    scaleY = cardScaleY
                    translationY = cardTranslationYPx
                }
                .clip(shape)
                .background(Color(0xF507090F))
                .border(1.dp, rimBrush, shape)
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 1100f)
                )
                .pointerInput(isListeningVisible) {
                    detectVerticalDragGestures(
                        onDragStart = { accumulatedDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount < 0f) {
                                accumulatedDragY += -dragAmount
                            }
                        },
                        onDragEnd = {
                            if (accumulatedDragY >= swipeThresholdPx) {
                                onDismiss(isListeningVisible)
                            }
                            accumulatedDragY = 0f
                        },
                        onDragCancel = { accumulatedDragY = 0f }
                    )
                }
                .clickable(
                    enabled = isExpanded || (!isListeningVisible && !isMatchedShowing),
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (!isExpanded && !isListeningVisible && !isMatchedShowing) {
                        onExpand()
                    }
                }
                .padding(horizontal = 14.dp, vertical = if (isExpanded) 14.dp else 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentAlpha }
            ) {
            when {
                isMatchedShowing && matchedCandidate != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = matchedCandidate.song.al.picUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = matchedCandidate.song.name,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "识曲命中 · ${matchedCandidate.song.ar.joinToString("/") { it.name }}",
                                color = Color(0xFF7CD4FF),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "播放",
                            color = Color(0xFF07090F),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF7CD4FF))
                                .clickable {
                                    playerProvider()?.addSong(matchedCandidate.song)
                                    RecognizeCaptureHub.reset()
                                    onDismiss(false)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                isListeningVisible && recognizeState is RecognizeUiState.Listening -> {
                    val sec = recognizeState.elapsedSeconds.toInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = GraphicEq,
                            contentDescription = null,
                            tint = Color(0xFF7CD4FF),
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "正在听歌识曲 · ${sec}s",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "查看",
                            color = Color(0xFF7CD4FF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable(onClick = onOpenApp)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        IconButton(
                            onClick = { onDismiss(true) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "收起",
                                tint = Color(0xFFD6E0EA),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                isExpanded -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AsyncImage(
                                model = artworkUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenApp)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = onOpenApp)
                            ) {
                                Text(
                                    text = title.ifBlank { "Snowflake" },
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isIntelligence) "心动模式 · $artist" else artist,
                                    color = Color(0xFFB8C7D9),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentLyricLine.isNotBlank()) {
                                    val styledLine = remember(currentLyricLine, generalLyricFont, latinLyricFont, jpKrLyricFont) {
                                        buildMultiFontAnnotatedString(
                                            text = currentLyricLine,
                                            generalFont = generalLyricFont,
                                            latinFont = latinLyricFont,
                                            jpKrFont = jpKrLyricFont
                                        )
                                    }
                                    androidx.compose.runtime.key(currentLyricLine) {
                                        Text(
                                            text = styledLine,
                                            color = Color(0xFF7CD4FF),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .basicMarquee(
                                                    iterations = Int.MAX_VALUE,
                                                    initialDelayMillis = 800,
                                                    velocity = 36.dp
                                                )
                                        )
                                    }
                                }
                            }
                            if (onlineId != null) {
                                IconButton(
                                    onClick = performDislike,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = HeartBroken,
                                        contentDescription = "不感兴趣",
                                        tint = Color(0xFFFFB4C2),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            if (onlineId != null || biliBvid != null) {
                                IconButton(
                                    onClick = performToggleLike,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLiked) FavoriteFill else Favorite,
                                        contentDescription = "喜欢",
                                        tint = if (isLiked) Color(0xFFFF6B8B) else Color(0xFFD6E0EA),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    floatingLyricEnabled && floatingLyricLocked -> Color(0xFFFFB74D).copy(alpha = 0.28f)
                                    floatingLyricEnabled -> Color(0xFF7CD4FF).copy(alpha = 0.30f)
                                    else -> Color.White.copy(alpha = 0.14f)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        onClick = {
                                            if (floatingLyricEnabled && floatingLyricLocked) {
                                                FloatingLyricOverlayController.unlockFromUser(context)
                                            } else {
                                                FloatingLyricOverlayController.toggleFromUser(context)
                                            }
                                            onInteraction()
                                        },
                                        onLongClick = {
                                            if (floatingLyricLocked) {
                                                FloatingLyricOverlayController.unlockFromUser(context)
                                            } else {
                                                FloatingLyricOverlayController.toggleFromUser(context)
                                            }
                                            onInteraction()
                                        }
                                    )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (floatingLyricEnabled && floatingLyricLocked) "解" else "词",
                                        color = when {
                                            floatingLyricEnabled && floatingLyricLocked -> Color(0xFFFFD180)
                                            floatingLyricEnabled -> Color(0xFF8FD9FF)
                                            else -> Color(0xFFD6E0EA)
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        val ratio = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                        ) {
                            val r = CornerRadius(size.height / 2f, size.height / 2f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.22f),
                                cornerRadius = r
                            )
                            drawRoundRect(
                                color = Color(0xFF7CD4FF),
                                size = Size(size.width * ratio, size.height),
                                cornerRadius = r
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                playerProvider()?.seekToPrevious()
                                onInteraction()
                            }) {
                                Icon(SkipPreviousFill, contentDescription = null, tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    val p = playerProvider() ?: return@IconButton
                                    if (p.isPlaying) p.pause() else p.play()
                                    onInteraction()
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) PauseFill else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            IconButton(onClick = {
                                playerProvider()?.seekToNext()
                                onInteraction()
                            }) {
                                Icon(SkipNextFill, contentDescription = null, tint = Color.White)
                            }
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title.ifBlank { "Snowflake" },
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (artist.isNotBlank()) {
                                Text(
                                    text = artist,
                                    color = Color(0xFFB8C7D9),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (onlineId != null) {
                            IconButton(
                                onClick = performDislike,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Icon(
                                    imageVector = HeartBroken,
                                    contentDescription = "不感兴趣",
                                    tint = Color(0xFFFFB4C2),
                                    modifier = Modifier.size(18.dp)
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
