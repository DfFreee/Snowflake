package com.rcmiku.music.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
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
import com.rcmiku.music.constants.userIdKye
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
import com.rcmiku.music.ui.components.PlayingIndicator
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rootless camera-cutout global Dynamic Island overlay service using TYPE_APPLICATION_OVERLAY
 * + ComposeView with full custom Lifecycle/ViewModelStore/SavedStateRegistry ownership.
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

    private var isLandscape by mutableStateOf(false)
    private var isExpanded by mutableStateOf(false)
    private var currentSettings by mutableStateOf(AppearanceSettings())
    private var lastBaseYOffsetPx: Int = 0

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
                updateWindowPosition(settings)
                if (!settings.globalIslandEnabled || !canDrawOverlays(applicationContext)) {
                    stopSelf()
                }
            }
        }

        attachOverlayIfNeeded()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        attachOverlayIfNeeded()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (isLandscape && currentSettings.islandHideInLandscape) {
            isExpanded = false
        }
        updateWindowPosition(currentSettings)
    }

    private fun attachOverlayIfNeeded() {
        if (overlayView != null || !canDrawOverlays(this)) return
        val wm = windowManager ?: return

        val topInsetPx = resolveCutoutTopPx(wm)
        lastBaseYOffsetPx = topInsetPx

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dpToPx(currentSettings.islandOffsetXdp)
            y = (topInsetPx + dpToPx(currentSettings.islandOffsetYdp)).coerceAtLeast(0)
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
                GlobalDynamicIslandOverlayContent(
                    settings = currentSettings,
                    isLandscape = isLandscape,
                    isExpanded = isExpanded,
                    onExpandedChange = { expanded ->
                        isExpanded = expanded
                        updateWindowFlags(expanded)
                    },
                    onOpenApp = {
                        isExpanded = false
                        updateWindowFlags(false)
                        val launch = Intent(this@GlobalDynamicIslandService, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { startActivity(launch) }
                    }
                )
            }
            setOnTouchListener { _, event ->
                if (isExpanded && event.action == MotionEvent.ACTION_OUTSIDE) {
                    isExpanded = false
                    updateWindowFlags(false)
                    true
                } else {
                    false
                }
            }
        }

        // Attach AndroidUiDispatcher safely for Compose recomposition inside Service
        runCatching {
            val _unused = AndroidUiDispatcher.Main
            wm.addView(view, params)
            overlayView = view
        }.onFailure {
            stopSelf()
        }
    }

    private fun updateWindowPosition(settings: AppearanceSettings) {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val baseTop = resolveCutoutTopPx(wm)
        lastBaseYOffsetPx = baseTop
        params.x = dpToPx(settings.islandOffsetXdp)
        params.y = (baseTop + dpToPx(settings.islandOffsetYdp)).coerceAtLeast(0)
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun updateWindowFlags(expanded: Boolean) {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        params.flags = if (expanded) {
            baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            baseFlags
        }
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun resolveCutoutTopPx(wm: WindowManager): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val cutout = wm.currentWindowMetrics.windowInsets.displayCutout
                val top = cutout?.safeInsetTop ?: 0
                // Center a 32dp capsule neatly around typical top punch-hole camera
                if (top > dpToPx(24f)) (top - dpToPx(32f)).coerceAtLeast(dpToPx(6f)) else dpToPx(8f)
            }.getOrDefault(dpToPx(8f))
        } else {
            dpToPx(8f)
        }
    }

    private fun dpToPx(dp: Float): Int =
        (dp * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        overlayView?.let { v ->
            runCatching { windowManager?.removeViewImmediate(v) }
        }
        overlayView = null
        layoutParams = null
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun GlobalDynamicIslandOverlayContent(
    settings: AppearanceSettings,
    isLandscape: Boolean,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenApp: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = PlayerController.controller
    val recognizeState by RecognizeCaptureHub.state.collectAsState()
    val isIntelligence by IntelligenceModeState.active.collectAsState()
    val favoriteIds by context.favoriteSongIdsDatastore.data
        .map { it.songIdsList }
        .collectAsState(initial = emptyList())
    val userId by context.dataStore.data
        .map { it[userIdKye] ?: 0L }
        .collectAsState(initial = 0L)

    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var artworkUri by remember { mutableStateOf<String?>(null) }
    var mediaId by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var pausedSinceMs by remember { mutableLongStateOf(0L) }
    var showTrackFlash by remember { mutableStateOf(false) }
    var parsedLyrics by remember { mutableStateOf<ParsedLyrics>(ParsedLyrics.Empty) }

    LaunchedEffect(mediaId) {
        parsedLyrics = ParsedLyrics.Empty
        val id = mediaId ?: return@LaunchedEffect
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
                } else {
                    ParsedLyrics.Empty
                }
            } else {
                val c = PlayerController.controller
                val filePath = c?.currentMediaItem?.mediaMetadata?.extras?.getString("localPath")
                val contentUri = c?.currentMediaItem?.localConfiguration?.uri?.toString()
                val localText = LocalAudioScanner.loadLocalLyric(
                    context = context,
                    filePath = filePath,
                    contentUri = contentUri
                )
                if (!localText.isNullOrBlank()) {
                    YrcParser.parse(yrc = null, lrc = localText)
                } else {
                    ParsedLyrics.Empty
                }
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

    LaunchedEffect(controller) {
        var lastId: String? = null
        while (isActive) {
            val c = PlayerController.controller
            if (c != null) {
                val item = c.currentMediaItem
                val newId = item?.mediaId
                val meta = c.mediaMetadata
                title = meta.title?.toString().orEmpty()
                artist = meta.artist?.toString().orEmpty()
                artworkUri = meta.artworkUri?.toString()
                val playing = c.isPlaying
                if (!playing && isPlaying) {
                    pausedSinceMs = SystemClock.elapsedRealtime()
                } else if (playing) {
                    pausedSinceMs = 0L
                }
                isPlaying = playing
                positionMs = c.currentPosition.coerceAtLeast(0L)
                durationMs = c.duration.coerceAtLeast(0L)
                if (newId != null && newId != lastId) {
                    if (lastId != null && title.isNotBlank()) {
                        showTrackFlash = true
                    }
                    lastId = newId
                }
                mediaId = newId
            }
            delay(500L)
        }
    }

    LaunchedEffect(showTrackFlash) {
        if (showTrackFlash) {
            delay(2500L)
            showTrackFlash = false
        }
    }

    // Auto-collapse expanded card after 6s idle
    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            delay(6000L)
            onExpandedChange(false)
        }
    }

    val isRecognizing = recognizeState is RecognizeUiState.Listening
    val matchedCandidate = (recognizeState as? RecognizeUiState.Matched)?.candidates?.firstOrNull()
    val pausedDuration = if (!isPlaying && pausedSinceMs > 0L) {
        (SystemClock.elapsedRealtime() - pausedSinceMs).coerceAtLeast(0L)
    } else 0L

    val shouldShow = GlobalIslandConfigRules.shouldShowOverlay(
        enabled = settings.globalIslandEnabled,
        hasOverlayPermission = Settings.canDrawOverlays(context),
        isLandscape = isLandscape,
        hideInLandscape = settings.islandHideInLandscape,
        isRecognizing = isRecognizing || matchedCandidate != null,
        hasActiveTrack = !mediaId.isNullOrBlank() && title.isNotBlank(),
        isPlaying = isPlaying,
        pausedDurationMs = pausedDuration,
        autoHideOnPause = settings.islandAutoHideOnPause
    )

    if (!shouldShow) return

    val accentColor = Color(settings.wallpaperDominantArgb)
    val rimBrush = Brush.linearGradient(
        listOf(
            Color(0x99BFE8FF),
            accentColor.copy(alpha = 0.55f),
            Color(0x44FFFFFF)
        )
    )

    AnimatedContent(
        targetState = when {
            isExpanded -> 2
            showTrackFlash || matchedCandidate != null -> 1
            else -> 0
        },
        transitionSpec = {
            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + scaleIn(initialScale = 0.88f)) togetherWith
                (fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(targetScale = 0.90f))
        },
        label = "globalIslandState"
    ) { mode ->
        when (mode) {
            2 -> {
                // Expanded centered black island card
                val screenWidthDp = context.resources.configuration.screenWidthDp
                val cardWidth = (screenWidthDp * 0.92f).dp
                val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
                val isLiked = onlineId != null && favoriteIds.contains(onlineId)

                Box(
                    modifier = Modifier
                        .width(cardWidth)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xF507090F))
                        .border(1.dp, rimBrush, RoundedCornerShape(28.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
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
                                    onClick = {
                                        val c = PlayerController.controller ?: return@IconButton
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
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "不感兴趣",
                                        tint = Color(0xFFD6E0EA),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        PlayerController.controller?.sendCustomCommand(
                                            MediaSessionConstants.CommandToggleLike,
                                            android.os.Bundle.EMPTY
                                        )
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLiked) FavoriteFill else Favorite,
                                        contentDescription = "喜欢",
                                        tint = if (isLiked) Color(0xFFFF6B8B) else Color(0xFFD6E0EA),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Sleek rounded capsule progress bar
                        val ratio = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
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
                            IconButton(onClick = { PlayerController.controller?.seekToPrevious() }) {
                                Icon(SkipPreviousFill, contentDescription = null, tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    val c = PlayerController.controller ?: return@IconButton
                                    if (c.isPlaying) c.pause() else c.play()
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
                            IconButton(onClick = { PlayerController.controller?.seekToNext() }) {
                                Icon(SkipNextFill, contentDescription = null, tint = Color.White)
                            }
                        }
                    }
                }
            }

            1 -> {
                // Transient flash pill for track change or recognize hit
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xF507090F))
                        .border(1.dp, rimBrush, CircleShape)
                        .clickable { onExpandedChange(true) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (matchedCandidate != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(GraphicEq, contentDescription = null, tint = Color(0xFF7CD4FF), modifier = Modifier.size(16.dp))
                            Text(
                                text = matchedCandidate.song.name,
                                color = Color.White,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "播放",
                                color = Color(0xFF7CD4FF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    PlayerController.controller?.addSong(matchedCandidate.song)
                                    RecognizeCaptureHub.reset()
                                }
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AsyncImage(
                                model = artworkUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                            )
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            else -> {
                // Collapsed mini black capsule wrapping center camera cutout
                val widthDp = settings.islandWidthDp.dp
                Box(
                    modifier = Modifier
                        .width(widthDp)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(0.8.dp, rimBrush, CircleShape)
                        .clickable { onExpandedChange(true) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (isRecognizing) {
                            val sec = (recognizeState as RecognizeUiState.Listening).elapsedSeconds.toInt()
                            Icon(GraphicEq, contentDescription = null, tint = Color(0xFF7CD4FF), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(24.dp))
                            Text(
                                text = "${sec}s",
                                color = Color(0xFF7CD4FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            AsyncImage(
                                model = artworkUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                            )
                            // Center reserved for punch-hole camera
                            Spacer(Modifier.width(28.dp))
                            if (isPlaying) {
                                PlayingIndicator(
                                    color = Color(0xFF7CD4FF),
                                    bars = 3,
                                    barWidth = 2.dp,
                                    modifier = Modifier.height(12.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.45f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
