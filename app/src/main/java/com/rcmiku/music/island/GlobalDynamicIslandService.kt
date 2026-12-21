package com.rcmiku.music.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.AndroidUiDispatcher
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
import androidx.media3.session.MediaController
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
import com.rcmiku.music.data.favoriteSongIdsDatastore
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * V1.1.2 Transient Global Dynamic Island overlay service.
 *
 * Key performance & animation guarantees:
 * - Constant overlay window width (`screenWidthPx * 0.94f`) eliminates per-frame WindowManager IPC
 *   relayout stalls so expand/collapse completes cleanly in ~220ms.
 * - Pure GPU `graphicsLayer` enter (`alpha 0->1, translationY -24dp->0, scale 0.88->1`) and exit
 *   (`alpha ->0, translationY ->-18dp, scale ->0.90` in 150ms, delayed 170ms before detach).
 * - Anti-race detach cancellation: new events arriving during exit cancel detach and spring back in.
 * - 100% invisible (overlay detached) when idle; pops below camera cutout / status bar.
 */
@OptIn(UnstableApi::class)
class GlobalDynamicIslandService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        private const val ACTION_START = "com.snowflake.music.action.GLOBAL_ISLAND_START"
        private const val ACTION_STOP = "com.snowflake.music.action.GLOBAL_ISLAND_STOP"

        fun canDrawOverlays(context: Context): Boolean =
            Settings.canDrawOverlays(context)

        fun syncRunning(context: Context, shouldRun: Boolean) {
            if (shouldRun && canDrawOverlays(context)) {
                runCatching {
                    context.startService(
                        Intent(context, GlobalDynamicIslandService::class.java).apply {
                            action = ACTION_START
                        }
                    )
                }
            } else {
                stop(context)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, GlobalDynamicIslandService::class.java))
            }
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var currentSettings by mutableStateOf(AppearanceSettings())
    private var isLandscape by mutableStateOf(false)

    // Reactive track snapshot driven by Player.Listener (no idle polling)
    private var trackMediaId by mutableStateOf<String?>(null)
    private var trackTitle by mutableStateOf("")
    private var trackArtist by mutableStateOf("")
    private var trackArtworkUri by mutableStateOf<String?>(null)
    private var isPlaying by mutableStateOf(false)

    // Transient state machine & GPU visibility flag
    private var isCardVisible by mutableStateOf(false)
    private var attachGeneration by mutableIntStateOf(0)
    private var isTrackFlashActive by mutableStateOf(false)
    private var isExpanded by mutableStateOf(false)
    private var isMatchedShowing by mutableStateOf(false)
    private var dismissedListeningSession by mutableStateOf(false)
    private var interactionNonce by mutableIntStateOf(0)
    private var expandedAtElapsedMs by mutableLongStateOf(0L)
    private var lastAnnouncedMediaId: String? = null
    private var lastMatchedSongId: Long? = null

    private var attachedController: MediaController? = null
    private var transitionDebounceJob: Job? = null
    private var autoHideJob: Job? = null
    private var detachJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncTrackSnapshotFromPlayer()
            scheduleDebouncedTrackTransition()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncTrackSnapshotFromPlayer()
            scheduleDebouncedTrackTransition()
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        serviceScope.launch {
            AppearanceRepository.observe(applicationContext).collect { settings ->
                currentSettings = settings
                if (!settings.globalIslandEnabled || !canDrawOverlays(applicationContext)) {
                    dismissAllImmediate()
                    stopSelf()
                } else {
                    refreshOverlayAttachment()
                }
            }
        }

        serviceScope.launch {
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

        serviceScope.launch {
            while (isActive) {
                val c = PlayerController.controller
                if (c !== attachedController) {
                    attachedController?.removeListener(playerListener)
                    attachedController = c
                    if (c != null) {
                        syncTrackSnapshotFromPlayer()
                        lastAnnouncedMediaId = trackMediaId
                        c.addListener(playerListener)
                    }
                }
                delay(if (attachedController == null) 1000L else 5000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !canDrawOverlays(this)) {
            dismissAllImmediate()
            stopSelf()
            return START_NOT_STICKY
        }
        refreshOverlayAttachment()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (isLandscape && currentSettings.islandHideInLandscape) {
            dismissAllImmediate()
        } else {
            updateOverlayLayout(isExpandedNow = isExpanded)
            refreshOverlayAttachment()
        }
    }

    private fun syncTrackSnapshotFromPlayer() {
        val c = PlayerController.controller ?: return
        val item = c.currentMediaItem
        val meta = c.mediaMetadata
        trackMediaId = item?.mediaId
        trackTitle = meta.title?.toString().orEmpty()
        trackArtist = meta.artist?.toString().orEmpty()
        trackArtworkUri = meta.artworkUri?.toString()
        isPlaying = c.isPlaying
    }

    private fun scheduleDebouncedTrackTransition() {
        transitionDebounceJob?.cancel()
        transitionDebounceJob = serviceScope.launch {
            delay(GlobalIslandConfigRules.TRANSITION_DEBOUNCE_MS)
            val newId = trackMediaId
            val newTitle = trackTitle
            if (newId.isNullOrBlank() || newTitle.isBlank()) return@launch
            if (newId == lastAnnouncedMediaId) return@launch
            lastAnnouncedMediaId = newId

            if (!currentSettings.globalIslandEnabled || !canDrawOverlays(applicationContext)) return@launch
            if (isLandscape && currentSettings.islandHideInLandscape) return@launch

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
    }

    private fun scheduleAutoHide() {
        autoHideJob?.cancel()
        val timeout = GlobalIslandConfigRules.remainingTimeoutMs(
            isExpanded = isExpanded,
            isMatchedShowing = isMatchedShowing,
            isTrackFlashActive = isTrackFlashActive
        ) ?: return
        autoHideJob = serviceScope.launch {
            delay(timeout)
            dismissAnimated()
        }
    }

    private fun isListeningVisible(): Boolean =
        RecognizeCaptureHub.state.value is RecognizeUiState.Listening && !dismissedListeningSession

    private fun shouldCurrentlyShow(): Boolean =
        GlobalIslandConfigRules.shouldShowOverlay(
            enabled = currentSettings.globalIslandEnabled,
            hasOverlayPermission = canDrawOverlays(this),
            isLandscape = isLandscape,
            hideInLandscape = currentSettings.islandHideInLandscape,
            isRecognizing = isListeningVisible(),
            isMatchedShowing = isMatchedShowing,
            isTrackFlashActive = isTrackFlashActive,
            isExpanded = isExpanded
        )

    private fun expandCard() {
        if (!isExpanded) {
            cancelPendingDetach()
            expandedAtElapsedMs = SystemClock.elapsedRealtime()
            // Allocate full expanded window height ONCE BEFORE animating so Compose runs
            // 100% inside a static 236dp canvas with ZERO per-frame WindowManager relayout IPC!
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

    /**
     * Play crisp exit animation (150ms), wait 170ms, then detach overlay cleanly.
     * Cancelled immediately if a new event arrives during exit (anti-race).
     */
    private fun dismissAnimated(fromRecognizeSwipe: Boolean = false) {
        autoHideJob?.cancel()
        autoHideJob = null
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
        detachJob = serviceScope.launch {
            delay(GlobalIslandConfigRules.EXIT_ANIMATION_MS)
            isExpanded = false
            isTrackFlashActive = false
            isMatchedShowing = false
            detachOverlayView()
            detachJob = null
        }
    }

    private fun dismissAllImmediate() {
        autoHideJob?.cancel()
        autoHideJob = null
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

    private fun resolveFixedWindowWidthPx(wm: WindowManager): Int {
        val widthPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wm.currentWindowMetrics.bounds.width() }
                .getOrDefault(resources.displayMetrics.widthPixels)
        } else {
            resources.displayMetrics.widthPixels
        }
        return (widthPx * 0.94f).toInt().coerceAtLeast(1)
    }

    private fun attachOverlayIfNeeded() {
        if (overlayView != null || !canDrawOverlays(this)) return
        val wm = windowManager ?: return

        isCardVisible = false
        attachGeneration++

        val params = WindowManager.LayoutParams(
            // Fixed width + two-tier fixed height (104dp compact / 236dp expanded):
            // ZERO WRAP_CONTENT relayout IPC stalls during spring animations!
            resolveFixedWindowWidthPx(wm),
            dpToPx(GlobalIslandConfigRules.windowHeightDp(isExpanded).toFloat()),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            buildBaseFlags(watchOutside = isExpanded),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = resolveBelowCutoutTopPx(wm)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        layoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@GlobalDynamicIslandService)
            setViewTreeViewModelStoreOwner(this@GlobalDynamicIslandService)
            setViewTreeSavedStateRegistryOwner(this@GlobalDynamicIslandService)
            setContent {
                val recognizeState by RecognizeCaptureHub.state.collectAsState()
                TransientDynamicIslandContent(
                    settings = currentSettings,
                    attachGeneration = attachGeneration,
                    isCardVisible = isCardVisible,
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
                        val launch = Intent(this@GlobalDynamicIslandService, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { startActivity(launch) }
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
            val _unused = AndroidUiDispatcher.Main
            wm.addView(view, params)
            overlayView = view
            // Mark logical visibility true; Compose waits one real frame via withFrameNanos
            // before triggering the GPU enter spring so frame 0 is NEVER skipped!
            isCardVisible = true
        }.onFailure {
            overlayView = null
        }
    }

    private fun detachOverlayView() {
        val view = overlayView ?: return
        overlayView = null
        layoutParams = null
        runCatching { windowManager?.removeViewImmediate(view) }
    }

    private fun buildBaseFlags(watchOutside: Boolean): Int {
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        return if (watchOutside) base or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else base
    }

    private fun updateOverlayLayout(isExpandedNow: Boolean) {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val nextFlags = buildBaseFlags(watchOutside = isExpandedNow)
        val nextY = resolveBelowCutoutTopPx(wm)
        val nextW = resolveFixedWindowWidthPx(wm)
        val nextH = dpToPx(GlobalIslandConfigRules.windowHeightDp(isExpandedNow).toFloat())
        if (params.flags != nextFlags || params.y != nextY || params.width != nextW || params.height != nextH) {
            params.flags = nextFlags
            params.y = nextY
            params.width = nextW
            params.height = nextH
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    private fun resolveBelowCutoutTopPx(wm: WindowManager): Int {
        val marginPx = dpToPx(6f)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val metricsInsets = wm.currentWindowMetrics.windowInsets
                val statusTop = metricsInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                val cutoutTop = metricsInsets.displayCutout?.safeInsetTop ?: 0
                maxOf(statusTop, cutoutTop, dpToPx(24f)) + marginPx
            }.getOrDefault(dpToPx(36f))
        } else {
            val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val statusBarPx = if (resId > 0) resources.getDimensionPixelSize(resId) else dpToPx(24f)
            statusBarPx + marginPx
        }
    }

    private fun dpToPx(dp: Float): Int =
        (dp * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        transitionDebounceJob?.cancel()
        autoHideJob?.cancel()
        cancelPendingDetach()
        attachedController?.removeListener(playerListener)
        attachedController = null
        detachOverlayView()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TransientDynamicIslandContent(
    settings: AppearanceSettings,
    attachGeneration: Int,
    isCardVisible: Boolean,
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
    onExpand: () -> Unit,
    onInteraction: () -> Unit,
    onDismiss: (fromRecognizeSwipe: Boolean) -> Unit,
    onTransparentGapTap: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val favoriteIds by context.favoriteSongIdsDatastore.data
        .map { it.songIdsList }
        .collectAsState(initial = emptyList())
    val isIntelligence by IntelligenceModeState.active.collectAsState()

    // Guarantee enter animation ALWAYS runs after first composed frame (never skipped)
    var renderedVisible by remember(attachGeneration) { mutableStateOf(false) }
    LaunchedEffect(attachGeneration, isCardVisible) {
        if (isCardVisible) {
            if (!renderedVisible) {
                withFrameNanos { }
                renderedVisible = true
            }
        } else {
            renderedVisible = false
        }
    }

    // Pure GPU enter / exit animation (zero WindowManager IPC churn)
    val enterSpring = remember { spring<Float>(dampingRatio = 0.84f, stiffness = 1000f) }
    val exitTween = remember {
        tween<Float>(
            durationMillis = GlobalIslandConfigRules.EXIT_TWEEN_MS,
            easing = FastOutLinearInEasing
        )
    }
    val cardAlpha by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else 0f,
        animationSpec = if (renderedVisible) enterSpring else exitTween,
        label = "islandAlpha"
    )
    val cardScale by animateFloatAsState(
        targetValue = if (renderedVisible) 1f else 0.90f,
        animationSpec = if (renderedVisible) enterSpring else exitTween,
        label = "islandScale"
    )
    val cardTranslationY by animateDpAsState(
        targetValue = if (renderedVisible) 0.dp else (-22).dp,
        animationSpec = if (renderedVisible) {
            spring(dampingRatio = 0.84f, stiffness = 1000f)
        } else {
            tween(
                durationMillis = GlobalIslandConfigRules.EXIT_TWEEN_MS,
                easing = FastOutLinearInEasing
            )
        },
        label = "islandTranslateY"
    )

    // Snappy ~180-220ms internal card width/height morph inside static 236dp overlay canvas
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

    // Poll position gently ONLY while expanded AND playing
    var positionMs by remember { mutableLongStateOf(PlayerController.controller?.currentPosition?.coerceAtLeast(0L) ?: 0L) }
    var durationMs by remember { mutableLongStateOf(PlayerController.controller?.duration?.coerceAtLeast(0L) ?: 0L) }
    LaunchedEffect(isExpanded, isPlaying, mediaId) {
        val c = PlayerController.controller ?: return@LaunchedEffect
        positionMs = c.currentPosition.coerceAtLeast(0L)
        durationMs = c.duration.coerceAtLeast(0L)
        if (!isExpanded || !isPlaying) return@LaunchedEffect
        while (isActive) {
            positionMs = c.currentPosition.coerceAtLeast(0L)
            durationMs = c.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    // Fetch live lyrics only when expanded for the current mediaId
    var parsedLyrics by remember { mutableStateOf<ParsedLyrics>(ParsedLyrics.Empty) }
    LaunchedEffect(isExpanded, mediaId) {
        if (!isExpanded) return@LaunchedEffect
        val id = mediaId ?: run {
            parsedLyrics = ParsedLyrics.Empty
            return@LaunchedEffect
        }
        parsedLyrics = ParsedLyrics.Empty
        val loaded = withContext(Dispatchers.IO) {
            val onlineId = LocalMediaId.parseOnlineSongId(id)
            if (onlineId != null) {
                val v1 = PlayerApi.lyricV1(onlineId).getOrNull()
                val resp = if (v1 != null && (!v1.yrc?.lyric.isNullOrBlank() || !v1.lrc?.lyric.isNullOrBlank())) {
                    v1
                } else {
                    PlayerApi.songLyric(onlineId).getOrNull() ?: v1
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
            } else {
                val c = PlayerController.controller
                val filePath = c?.currentMediaItem?.mediaMetadata?.extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH)
                val contentUri = c?.currentMediaItem?.localConfiguration?.uri?.toString()
                val localText = LocalAudioScanner.loadLocalLyric(
                    context = context,
                    filePath = filePath,
                    contentUri = contentUri
                )
                if (!localText.isNullOrBlank()) YrcParser.parse(yrc = null, lrc = localText) else ParsedLyrics.Empty
            }
        }
        parsedLyrics = loaded
    }

    val currentLyricLine = remember(parsedLyrics, positionMs) {
        when (val lyrics = parsedLyrics) {
            is ParsedLyrics.Karaoke -> lyrics.lines.lastOrNull { it.startMs <= positionMs }?.fullText?.trim().orEmpty()
            is ParsedLyrics.PlainLrc -> lyrics.lines.lastOrNull { it.time <= positionMs }?.text?.trim().orEmpty()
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
    val isLiked = onlineId != null && favoriteIds.contains(onlineId)
    val matchedCandidate = (recognizeState as? RecognizeUiState.Matched)?.candidates?.firstOrNull()

    val performDislike: () -> Unit = {
        val c = PlayerController.controller
        if (c != null && onlineId != null) {
            val song = c.currentMediaItem?.mediaMetadata?.extras
                ?.getString("song")
                ?.let { runCatching { json.decodeFromString<Song>(it) }.getOrNull() }
                ?: Song(
                    id = onlineId,
                    name = title,
                    ar = listOf(Artist(name = artist))
                )
            scope.launch {
                DislikedTrackRepository.dislikeSong(
                    context = context,
                    song = song,
                    isIntelligenceOrFm = isIntelligence
                )
                c.removeSongAndAdvance(mediaId ?: onlineId.toString())
            }
            onInteraction()
        }
    }

    // Full-size transparent anchor inside fixed two-tier height WindowManager canvas;
    // tapping empty gap below/beside expanded card smoothly dismisses it.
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
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .width(targetWidth)
                .graphicsLayer {
                    alpha = cardAlpha
                    scaleX = cardScale
                    scaleY = cardScale
                    translationY = cardTranslationY.toPx()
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
                                    PlayerController.controller?.addSong(matchedCandidate.song)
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
                                    Text(
                                        text = currentLyricLine,
                                        color = Color(0xFF7CD4FF),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                                IconButton(
                                    onClick = {
                                        PlayerController.controller?.sendCustomCommand(
                                            MediaSessionConstants.CommandToggleLike,
                                            Bundle.EMPTY
                                        )
                                        onInteraction()
                                    },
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
                                PlayerController.controller?.seekToPrevious()
                                onInteraction()
                            }) {
                                Icon(SkipPreviousFill, contentDescription = null, tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    val c = PlayerController.controller ?: return@IconButton
                                    if (c.isPlaying) c.pause() else c.play()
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
                                PlayerController.controller?.seekToNext()
                                onInteraction()
                            }) {
                                Icon(SkipNextFill, contentDescription = null, tint = Color.White)
                            }
                        }
                    }
                }

                else -> {
                    // 4s transient track-change card: cover + title/artist + broken-heart dislike button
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
