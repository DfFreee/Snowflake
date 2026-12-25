package com.rcmiku.music.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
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
import com.rcmiku.music.MainActivity
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.GlobalIslandConfigRules
import com.rcmiku.music.playback.PlayerController
import com.rcmiku.music.recognize.RecognizeCaptureHub
import com.rcmiku.music.recognize.RecognizeUiState
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Host-independent singleton Dynamic Island overlay orchestrator.
 *
 * Delegates geometry/cutout math to [DynamicIslandGeometry] and Compose shell rendering
 * to [TransientDynamicIslandContent] in DynamicIslandUiRenderer.kt.
 * Driven directly by the foreground PlaybackService ExoPlayer (never killed by Android 16
 * while audio plays) and shared with AudioRecognizeForegroundService / standalone fallback.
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
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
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

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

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
                        if (isMatchedShowing) isMatchedShowing = false
                        refreshOverlayAttachment()
                    }
                }
            }
        }
    }

    private fun onHostsChanged() {
        val noHosts = playbackHostRef == null && recognizeHostRef == null && standaloneHostRef == null
        if (noHosts && !shouldCurrentlyShow()) dismissAllImmediate() else refreshOverlayAttachment()
    }

    private fun activePlayer(): Player? = boundPlayer ?: PlayerController.controller

    private fun syncTrackSnapshotFromPlayer(player: Player?) {
        val p = player ?: return
        trackMediaId = p.currentMediaItem?.mediaId
        trackTitle = p.mediaMetadata.title?.toString().orEmpty()
        trackArtist = p.mediaMetadata.artist?.toString().orEmpty()
        trackArtworkUri = p.mediaMetadata.artworkUri?.toString()
        isPlaying = p.isPlaying
    }

    private fun scheduleDebouncedTrackTransition() {
        transitionDebounceJob?.cancel()
        transitionDebounceJob = controllerScope.launch {
            delay(GlobalIslandConfigRules.TRANSITION_DEBOUNCE_MS)
            val isManual = pendingManualReplay
            pendingManualReplay = false
            evaluateAndApplyTransition(trackMediaId, trackTitle, isManual)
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
        autoHideJob?.cancel(); autoHideJob = null
        visibilityFallbackJob?.cancel(); visibilityFallbackJob = null
        if (fromRecognizeSwipe && RecognizeCaptureHub.state.value is RecognizeUiState.Listening) {
            dismissedListeningSession = true
        }
        if (overlayView == null) {
            isCardVisible = false; isExpanded = false; isTrackFlashActive = false; isMatchedShowing = false
            return
        }
        isCardVisible = false
        cancelPendingDetach()
        detachJob = controllerScope.launch {
            delay(GlobalIslandConfigRules.EXIT_ANIMATION_MS)
            isExpanded = false; isTrackFlashActive = false; isMatchedShowing = false
            detachOverlayView()
            detachJob = null
            val ctx = appContext
            if (ctx != null && standaloneHostRef != null && playbackHostRef == null && !isListeningVisible()) {
                GlobalDynamicIslandService.stop(ctx)
            }
        }
    }

    private fun dismissAllImmediate() {
        autoHideJob?.cancel(); autoHideJob = null
        visibilityFallbackJob?.cancel(); visibilityFallbackJob = null
        cancelPendingDetach()
        isCardVisible = false; isExpanded = false; isTrackFlashActive = false; isMatchedShowing = false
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
            if (!wasNull) isCardVisible = true
        } else if (overlayView != null && detachJob?.isActive != true) {
            dismissAnimated()
        }
    }

    private fun attachOverlayIfNeeded() {
        val ctx = appContext ?: return
        if (overlayView != null || !canDrawOverlays(ctx)) return
        val wm = windowManager ?: return

        isCardVisible = false
        forceVisibleNonce = 0
        attachGeneration++

        val belowCutoutTopPx = DynamicIslandGeometry.resolveBelowCutoutTopPx(ctx, wm)
        val params = WindowManager.LayoutParams(
            DynamicIslandGeometry.resolveFixedWindowWidthPx(ctx, wm),
            DynamicIslandGeometry.computeOverlayWindowHeightPx(
                belowCutoutTopPx,
                DynamicIslandGeometry.dpToPx(ctx, GlobalIslandConfigRules.windowHeightDp(isExpanded).toFloat())
            ),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            DynamicIslandGeometry.buildBaseFlags(watchOutside = isExpanded),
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
                TransientDynamicIslandContent(
                    settings = currentSettings,
                    attachGeneration = attachGeneration,
                    isCardVisible = isCardVisible,
                    forceVisibleNonce = forceVisibleNonce,
                    belowCutoutTopPx = DynamicIslandGeometry.resolveBelowCutoutTopPx(ctx, wm),
                    cutoutAnchor = DynamicIslandGeometry.resolveCutoutAnchor(ctx, wm),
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
        if (view != null) runCatching { windowManager?.removeViewImmediate(view) }
        overlayLifecycleOwner?.onDetach()
        overlayLifecycleOwner = null
    }

    private fun updateOverlayLayout(isExpandedNow: Boolean) {
        val ctx = appContext ?: return
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val nextFlags = DynamicIslandGeometry.buildBaseFlags(watchOutside = isExpandedNow)
        val nextW = DynamicIslandGeometry.resolveFixedWindowWidthPx(ctx, wm)
        val nextH = DynamicIslandGeometry.computeOverlayWindowHeightPx(
            DynamicIslandGeometry.resolveBelowCutoutTopPx(ctx, wm),
            DynamicIslandGeometry.dpToPx(ctx, GlobalIslandConfigRules.windowHeightDp(isExpandedNow).toFloat())
        )
        if (params.flags != nextFlags || params.y != 0 || params.width != nextW || params.height != nextH) {
            params.flags = nextFlags
            params.y = 0
            params.width = nextW
            params.height = nextH
            runCatching { wm.updateViewLayout(view, params) }
        }
    }
}
