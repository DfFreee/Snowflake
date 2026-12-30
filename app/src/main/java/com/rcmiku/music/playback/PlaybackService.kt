package com.rcmiku.music.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.session.CommandButton
import androidx.media3.session.CommandButton.ICON_UNDEFINED
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.alwaysSkipPreviousKey
import com.rcmiku.music.constants.audioQualityKey
import com.rcmiku.music.constants.autoResumeAfterExternalAudioKey
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.pauseOnOtherMediaAudioKey
import com.rcmiku.music.constants.systemLyricPushKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliSourceOverride
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.data.CustomLyricBinding
import com.rcmiku.music.data.CustomLyricBindingStore
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.IntelligenceHistoryStore
import com.rcmiku.music.data.LyricOffsetStore
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.removeSongAndAdvance
import com.rcmiku.music.extensions.toMediaItemList
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.network.NetworkConnectivityMonitor
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.enumPreference
import com.rcmiku.music.utils.preference
import com.rcmiku.music.widget.SnowflakeWidgetUpdater
import com.rcmiku.music.widget.WidgetActions
import com.rcmiku.music.widget.WidgetColdStartOutcome
import com.rcmiku.music.widget.WidgetColdStartPolicy
import com.rcmiku.music.widget.WidgetControlAction
import com.rcmiku.ncmapi.api.UNBLOCK_BASE_URL
import com.rcmiku.ncmapi.api.player.SongLevel
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.DebugLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Slim MediaSessionService orchestrator delegating:
 * - source routing & cache keys -> [PlaybackMediaSourceResolver]
 * - lyric fetch & overlay sync -> [PlaybackLyricCoordinator]
 * - widgets, session & listening stats -> [PlaybackWidgetAndSessionSync]
 * - scrobbling, likes & custom commands -> [PlaybackScrobbleAndCommandHelper]
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    companion object {
        private const val MEDIA_NOTIFICATION_ID = 2000
        @Volatile
        var isServiceAlive: Boolean = false
            private set
    }

    private var mediaSession: MediaSession? = null
    private var wasRestoredPausedInCurrentCreate = false
    private var favoriteSongIds: List<Long> by mutableStateOf(emptyList())
    private var biliFavoriteBvids: Set<String> = emptySet()
    private val use40DpIcon by preference(this, use40DpIconKey, false)
    private val userId by preference(this, userIdKye, 0L)
    private val audioQuality by enumPreference(this, audioQualityKey, SongLevel.STANDARD)
    private val pauseOnOtherMediaAudio = AtomicBoolean(true)
    private val autoResumeAfterExternalAudio = AtomicBoolean(true)
    private val suppressNextUserPauseClear = AtomicBoolean(false)
    private val suppressNextAutoResumeCoexist = AtomicBoolean(false)
    private val alwaysSkipPrevious = AtomicBoolean(true)
    private val autoSkipNextOnError by preference(this, autoSkipNextOnErrorKey, false)
    private val customSourcesRef = AtomicReference<Map<Long, BiliSourceOverride>>(emptyMap())
    private val sourceReloadRev = AtomicLong(0L)
    private val trackMetaCache = ConcurrentHashMap<String, Triple<String, String, Long>>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private var consecutiveFailures = 0
    private var intelligenceAppendJob: Job? = null
    private var intelLastAppendElapsedMs = 0L
    private var intelConsecutiveFailures = 0
    @Volatile private var lastOfflineToastElapsedMs = 0L
    @Volatile private var boundExoPlayer: ExoPlayer? = null

    private val scope = CoroutineScope(Dispatchers.Main) + SupervisorJob()
    private lateinit var lyricCoordinator: PlaybackLyricCoordinator
    private lateinit var widgetAndSessionSync: PlaybackWidgetAndSessionSync
    private lateinit var commandHelper: PlaybackScrobbleAndCommandHelper

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        mainHandler.post {
            val p = mediaSession?.player ?: return@post
            val wasActivelyPlaying = p.isPlaying || p.playWhenReady
            ExternalMediaAudioGuard.handleAudioFocusChange(focusChange, wasActivelyPlaying)
            if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                abandonAudioFocus()
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                mainHandler.post {
                    suppressNextUserPauseClear.set(false)
                    ExternalMediaAudioGuard.markUserManualPause()
                    abandonAudioFocus()
                    mediaSession?.player?.pause()
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val player = mediaSession?.player ?: return
            val removed = removedDevices.mapTo(HashSet()) { it.type }
            val remaining = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.mapTo(HashSet()) { it.type } ?: emptySet()
            if (AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(removed, remaining, player.isPlaying)) {
                suppressNextUserPauseClear.set(false)
                ExternalMediaAudioGuard.markUserManualPause()
                abandonAudioFocus()
                player.pause()
            }
        }
    }

    private val favoriteButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_favorite_40_dp else R.drawable.ic_favorite)
            .setDisplayName("like").setSessionCommand(MediaSessionConstants.CommandToggleLike).build()

    private val favoriteButtonOn: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_favorite_fill_40_dp else R.drawable.ic_favorite_fill)
            .setDisplayName("已喜欢").setSessionCommand(MediaSessionConstants.CommandToggleLike).build()

    private val dislikeButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_heart_broken)
            .setDisplayName("不感兴趣").setSessionCommand(MediaSessionConstants.CommandDislikeTrack).build()

    private val musicAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        isServiceAlive = true
        lyricCoordinator = PlaybackLyricCoordinator(applicationContext, scope, mainHandler) { mediaSession?.player }
        widgetAndSessionSync = PlaybackWidgetAndSessionSync(applicationContext, scope)
        commandHelper = PlaybackScrobbleAndCommandHelper(
            context = applicationContext,
            scope = scope,
            userIdProvider = { userId },
            audioQualityProvider = { audioQuality },
            customSourcesRef = customSourcesRef,
            sourceReloadRev = sourceReloadRev,
            onUpdateCustomLayout = ::updateCustomLayout,
            onCacheTrackMeta = ::cacheTrackMeta,
            onPushWidgetUpdate = ::pushWidgetUpdate,
            onSyncAudioOffload = { p, item -> commandHelper.syncAudioOffload(p, item) },
            onResetConsecutiveFailures = { consecutiveFailures = 0 }
        )
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this, { 2000 }, DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID, R.string.playback_notification_channel_name)
                .apply { setSmallIcon(R.drawable.ic_music_note) }
        )
        val audioOnlyRenderersFactory = RenderersFactory { h, _, audioListener, _, _ ->
            arrayOf<Renderer>(MediaCodecAudioRenderer(this, MediaCodecSelector.DEFAULT, h, audioListener))
        }
        val initialPause = runBlocking {
            runCatching { applicationContext.dataStore.data.first()[pauseOnOtherMediaAudioKey] ?: true }.getOrDefault(true)
        }
        val initialAutoResume = runBlocking {
            runCatching { applicationContext.dataStore.data.first()[autoResumeAfterExternalAudioKey] ?: true }.getOrDefault(true)
        }
        pauseOnOtherMediaAudio.set(initialPause)
        autoResumeAfterExternalAudio.set(initialAutoResume)

        val routingFactory = PlaybackMediaSourceResolver.buildRoutingDataSourceFactory(
            context = applicationContext,
            audioQualityProvider = { audioQuality },
            customSourcesProvider = { customSourcesRef.get() },
            metaLookup = { id -> trackMetaCache[id] ?: lookupTrackMetaOnMain(id) }
        )
        // Explicit AudioFocusRequest replaces ExoPlayer's opaque internal focus handler
        // so permanent AUDIOFOCUS_LOSS never ghost-resumes (NetEase Cloud Music behavior).
        val player = ExoPlayer.Builder(this, audioOnlyRenderersFactory)
            .setAudioAttributes(musicAudioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routingFactory))
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                    .setIsGaplessSupportRequired(false).build()
            ).build()
        boundExoPlayer = player
        player.repeatMode = REPEAT_MODE_ALL

        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun seekToPrevious() {
                when (PreviousTrackActionPolicy.resolveAction(alwaysSkipPrevious.get(), hasPreviousMediaItem(), currentPosition, maxSeekToPreviousPosition)) {
                    PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM -> seekToPreviousMediaItem()
                    PreviousTrackAction.RESTART_CURRENT_ITEM -> seekTo(0L)
                }
            }
        }
        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            ).setCallback(MediaSessionCallback())
            .setCustomLayout(ImmutableList.of(favoriteButton, dislikeButton)).build()

        observePreferences()
        attachPlayerListener(player)
        registerOutputDisconnectGuards()
        IntelligenceModeState.setOnExitListener {
            mainHandler.post { cancelIntelligenceAppendAndReset() }
        }
        ExternalMediaAudioGuard.register(
            context = this,
            isEnabled = { pauseOnOtherMediaAudio.get() },
            isAutoResumeEnabled = { autoResumeAfterExternalAudio.get() },
            isPlaying = { mediaSession?.player?.let { it.isPlaying || it.playWhenReady } == true },
            onPauseRequested = {
                mainHandler.post {
                    val p = mediaSession?.player ?: return@post
                    if (p.playWhenReady || p.isPlaying) {
                        suppressNextUserPauseClear.set(true)
                        p.pause()
                    }
                }
            },
            onResumeRequested = {
                mainHandler.post {
                    val p = mediaSession?.player ?: return@post
                    if (pauseOnOtherMediaAudio.get() && p.mediaItemCount > 0 && !p.playWhenReady && !p.isPlaying && p.playbackState != Player.STATE_ENDED) {
                        if (p.playbackState == Player.STATE_IDLE) p.prepare()
                        suppressNextAutoResumeCoexist.set(true)
                        p.play()
                    }
                }
            },
            onDuckVolumeChanged = { ducked ->
                mainHandler.post {
                    boundExoPlayer?.volume = if (ducked) 0.2f else 1.0f
                }
            },
            onCoexistModeChanged = { coexist ->
                mainHandler.post {
                    if (coexist) {
                        abandonAudioFocus()
                    } else if (mediaSession?.player?.playWhenReady == true && pauseOnOtherMediaAudio.get()) {
                        requestAudioFocusIfNeeded()
                    }
                }
            }
        )
        FloatingLyricOverlayController.init(this)
        wasRestoredPausedInCurrentCreate = widgetAndSessionSync.restorePlaybackSessionIfEmpty(sessionPlayer)
        pushWidgetUpdate(sessionPlayer)
        DynamicIslandOverlayController.bindPlaybackHost(
            service = this,
            player = sessionPlayer,
            actions = object : DynamicIslandOverlayController.PlaybackHostActions {
                override fun toggleLike(songId: Long, currentlyLiked: Boolean) = commandHelper.toggleLike(!currentlyLiked, songId)
                override fun dislikeCurrentTrack(song: Song, mediaId: String) {
                    val isIntel = IntelligenceModeState.active.value
                    scope.launch { DislikedTrackRepository.dislikeSong(applicationContext, song, isIntel) }
                    sessionPlayer.removeSongAndAdvance(mediaId)
                    updateCustomLayout()
                }
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val fromWidget = intent?.getBooleanExtra(WidgetColdStartPolicy.EXTRA_FROM_WIDGET, false) == true ||
            WidgetColdStartPolicy.isWidgetAction(action)
        if (fromWidget) {
            ensureForegroundStartedForWidget()
        }
        val controlAction = WidgetColdStartPolicy.parseAction(action)
        val player = mediaSession?.player
        if (controlAction != WidgetControlAction.NONE && player != null) {
            val restoredOnDemand = if (player.mediaItemCount == 0) {
                widgetAndSessionSync.restorePlaybackSessionIfEmpty(player)
            } else false
            val isColdStart = wasRestoredPausedInCurrentCreate || restoredOnDemand
            val outcome = WidgetColdStartPolicy.resolveOutcome(
                action = controlAction,
                hasLiveQueue = player.mediaItemCount > 0 && !isColdStart,
                isColdStartRestore = isColdStart,
                isCurrentlyPlaying = player.isPlaying,
                hasSavedSession = player.mediaItemCount > 0
            )
            wasRestoredPausedInCurrentCreate = false
            when (outcome) {
                WidgetColdStartOutcome.OPEN_APP_EMPTY_SESSION -> {
                    runCatching {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    }
                    if (fromWidget && !player.isPlaying) {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf(startId)
                    }
                }
                WidgetColdStartOutcome.RESUME_IN_PLACE -> {
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
                WidgetColdStartOutcome.TOGGLE_PAUSE_OR_PLAY -> {
                    if (player.isPlaying) player.pause() else {
                        if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
                        player.play()
                    }
                }
                WidgetColdStartOutcome.SKIP_NEXT_AND_PLAY -> {
                    player.seekToNextMediaItem()
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
                WidgetColdStartOutcome.SKIP_NEXT -> player.seekToNextMediaItem()
                WidgetColdStartOutcome.SKIP_PREV_AND_PLAY -> {
                    player.seekToPrevious()
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
                WidgetColdStartOutcome.SKIP_PREV -> player.seekToPrevious()
                WidgetColdStartOutcome.TOGGLE_LIKE -> {
                    val item = player.currentMediaItem
                    val bvid = BiliMediaId.parseBvid(item?.mediaId)
                    if (item != null && bvid != null) commandHelper.toggleBiliLike(item, bvid)
                    else LocalMediaId.parseOnlineSongId(item?.mediaId)?.let { commandHelper.toggleLike(it !in favoriteSongIds, it) }
                }
                WidgetColdStartOutcome.IGNORE -> Unit
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun ensureForegroundStartedForWidget() {
        runCatching {
            val channelId = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && nm.getNotificationChannel(channelId) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        getString(R.string.playback_notification_channel_name),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { setShowBadge(false) }
                )
            }
            val currentTitle = mediaSession?.player?.currentMediaItem?.mediaMetadata?.title?.toString()
                ?.takeIf { it.isNotBlank() } ?: "Snowflake"
            val notification = NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_music_note)
                .setContentTitle(currentTitle)
                .setContentText("正在恢复播放…")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else 0
            ServiceCompat.startForeground(this, MEDIA_NOTIFICATION_ID, notification, fgType)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DynamicIslandOverlayController.onConfigurationChanged(this, newConfig)
    }

    override fun onDestroy() {
        isServiceAlive = false
        widgetAndSessionSync.savePlaybackSessionAsync(mediaSession?.player)
        SnowflakeWidgetUpdater.markPausedPreserveVisuals(applicationContext)
        DynamicIslandOverlayController.unbindPlaybackHost(this)
        IntelligenceModeState.setOnExitListener(null)
        cancelIntelligenceAppendAndReset()
        FloatingLyricOverlayController.release()
        ExternalMediaAudioGuard.unregister()
        abandonAudioFocus()
        SystemLyricBridge.clearLyric(this)
        unregisterOutputDisconnectGuards()
        widgetAndSessionSync.stopStatsTickerAndFlush(mediaSession?.player)
        lyricCoordinator.cancelAll()
        widgetAndSessionSync.cancelAll()
        commandHelper.cancelAll()
        scope.cancel()
        boundExoPlayer = null
        mediaSession?.run { player.release(); release(); mediaSession = null }
        super.onDestroy()
    }

    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        isServiceAlive = false
        widgetAndSessionSync.savePlaybackSessionAsync(mediaSession?.player)
        SnowflakeWidgetUpdater.markPausedPreserveVisuals(applicationContext)
        pauseAllPlayersAndStopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        updateCustomLayout()
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    fun updateCustomLayout() {
        val currentMediaId = mediaSession?.player?.currentMediaItem?.mediaId
        when (PlaybackMediaSourceResolver.resolveCustomLayoutKind(currentMediaId)) {
            CustomLayoutKind.BILIBILI -> {
                val liked = BiliMediaId.parseRef(currentMediaId)
                    ?.let { BiliMediaId.favoriteKey(it.bvid, it.cid) in biliFavoriteBvids } == true
                mediaSession?.setCustomLayout(ImmutableList.of(if (liked) favoriteButtonOn else favoriteButton))
            }
            CustomLayoutKind.LOCAL -> mediaSession?.setCustomLayout(ImmutableList.of())
            CustomLayoutKind.NETEASE -> {
                val liked = LocalMediaId.parseOnlineSongId(currentMediaId)?.let { favoriteSongIds.contains(it) } == true
                mediaSession?.setCustomLayout(ImmutableList.of(if (liked) favoriteButtonOn else favoriteButton, dislikeButton))
                mediaSession?.player?.let(::pushWidgetUpdate)
            }
        }
    }

    private fun pushWidgetUpdate(player: Player) = widgetAndSessionSync.pushWidgetUpdate(player, favoriteSongIds, biliFavoriteBvids)
    private fun hasBiliOverride(songId: Long): Boolean = customSourcesRef.get().containsKey(songId)

    private fun registerOutputDisconnectGuards() {
        if (!noisyReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(this, becomingNoisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
                noisyReceiverRegistered = true
            }
        }
        audioManager = (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.also { am ->
            runCatching { am.registerAudioDeviceCallback(audioDeviceCallback, mainHandler) }
        }
    }

    private fun unregisterOutputDisconnectGuards() {
        if (noisyReceiverRegistered) { runCatching { unregisterReceiver(becomingNoisyReceiver) }; noisyReceiverRegistered = false }
        runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        audioManager = null
    }

    private fun requestAudioFocusIfNeeded(): Boolean {
        if (ExternalMediaAudioGuard.isCoexistOverrideActive()) return true
        if (!pauseOnOtherMediaAudio.get()) return true
        val am = audioManager ?: (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.also { audioManager = it }
            ?: return true
        val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(audioFocusChangeListener, mainHandler)
            .build()
            .also { audioFocusRequest = it }
        val result = runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val req = audioFocusRequest ?: return
        runCatching { audioManager?.abandonAudioFocusRequest(req) }
    }

    private fun attachPlayerListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                DebugLog.append("player error mediaId=${player.currentMediaItem?.mediaId} code=${error.errorCode} name=${error.errorCodeName}")
                val online = NetworkConnectivityMonitor.checkOnlineNow(applicationContext) && NetworkConnectivityMonitor.isOnline.value
                if (OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(online, error.errorCode, error.cause is HttpDataSource.HttpDataSourceException, LocalMediaId.isLocal(player.currentMediaItem?.mediaId))) {
                    player.playWhenReady = false; player.pause()
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastOfflineToastElapsedMs >= 3_000L) {
                        lastOfflineToastElapsedMs = now
                        DislikeFeedbackBus.showMessage("当前无网络，已缓存部分播放完毕，已暂停播放")
                    }
                    return
                }
                consecutiveFailures += 1
                if (PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(consecutiveFailures)) {
                    player.playWhenReady = false; player.pause()
                    DislikeFeedbackBus.showMessage("连续 3 首歌曲播放失败，已暂停以防无限跳过")
                    return
                }
                DislikeFeedbackBus.showMessage(if (UNBLOCK_BASE_URL.isBlank()) "该歌曲受版权或 VIP 限制暂无法播放，可尝试切换 B 站音源或在设置开启兜底" else "该版本暂无法播放，请尝试切换音源或版本")
                if (autoSkipNextOnError && player.hasNextMediaItem()) player.seekToNextMediaItem()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                for (i in 0 until minOf(player.mediaItemCount, 24)) cacheTrackMeta(player.getMediaItemAt(i))
                widgetAndSessionSync.savePlaybackSessionAsync(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    consecutiveFailures = 0
                    intelConsecutiveFailures = 0
                }
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && mediaItem?.mediaId != PlaybackSessionStore.pendingRestoredProgress.value?.first) {
                    PlaybackSessionStore.clearPendingRestoredProgress()
                }
                widgetAndSessionSync.onMediaItemTransition(player, mediaItem, ::hasBiliOverride)
                commandHelper.syncAudioOffload(player, mediaItem)
                cacheTrackMeta(mediaItem)
                widgetAndSessionSync.recordLastPlayedForItem(mediaItem)
                commandHelper.resetScrobble(player)
                updateCustomLayout()
                lyricCoordinator.loadLyricsForOverlay(mediaItem)
                widgetAndSessionSync.savePlaybackSessionAsync(player)
                handleIntelligenceTrackTransition(player, mediaItem)
                if (player.isPlaying) {
                    commandHelper.startScrobbleTicker(player)
                    widgetAndSessionSync.startStatsTicker(player, ::hasBiliOverride)
                    lyricCoordinator.startSyncTicker(player)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) {
                    wasRestoredPausedInCurrentCreate = false
                    suppressNextUserPauseClear.set(false)
                    if (suppressNextAutoResumeCoexist.getAndSet(false)) {
                        requestAudioFocusIfNeeded()
                    } else {
                        val coexist = ExternalMediaAudioGuard.markUserManualPlay()
                        if (!coexist) {
                            val granted = requestAudioFocusIfNeeded()
                            if (!granted && pauseOnOtherMediaAudio.get()) {
                                suppressNextUserPauseClear.set(false)
                                ExternalMediaAudioGuard.markUserManualPause()
                                player.pause()
                            }
                        }
                    }
                    return
                }
                suppressNextAutoResumeCoexist.set(false)
                when (ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(playWhenReady, reason, suppressNextUserPauseClear.get())) {
                    PlayWhenReadyGuardAction.CONSUME_SUPPRESSED_SELF_PAUSE -> {
                        suppressNextUserPauseClear.set(false)
                    }
                    PlayWhenReadyGuardAction.MARK_AUDIO_FOCUS_LOSS -> {
                        suppressNextUserPauseClear.set(false)
                        abandonAudioFocus()
                    }
                    PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME -> {
                        suppressNextUserPauseClear.set(false)
                        ExternalMediaAudioGuard.markUserManualPause()
                        abandonAudioFocus()
                    }
                    PlayWhenReadyGuardAction.NONE -> Unit
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                FloatingLyricOverlayController.updatePlaying(isPlaying)
                pushWidgetUpdate(player)
                if (isPlaying) {
                    consecutiveFailures = 0
                    PlaybackSessionStore.clearPendingRestoredProgress()
                    cacheTrackMeta(player.currentMediaItem)
                    widgetAndSessionSync.recordLastPlayedForItem(player.currentMediaItem)
                    commandHelper.startScrobbleTicker(player)
                    widgetAndSessionSync.startStatsTicker(player, ::hasBiliOverride)
                    lyricCoordinator.startSyncTicker(player)
                } else {
                    commandHelper.stopScrobbleTicker()
                    widgetAndSessionSync.stopStatsTickerAndFlush(player)
                    lyricCoordinator.stopSyncTickerAndClearSystemLyric()
                    widgetAndSessionSync.savePlaybackSessionAsync(player)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) { PlaybackSessionStore.clearPendingRestoredProgress(); cacheTrackMeta(player.currentMediaItem) }
                if (playbackState == Player.STATE_ENDED) { commandHelper.stopScrobbleTicker(); widgetAndSessionSync.stopStatsTickerAndFlush(player) }
            }
        })
    }

    private fun cancelIntelligenceAppendAndReset() {
        intelligenceAppendJob?.cancel()
        intelligenceAppendJob = null
        intelLastAppendElapsedMs = 0L
        intelConsecutiveFailures = 0
    }

    private fun handleIntelligenceTrackTransition(player: Player, mediaItem: MediaItem?) {
        if (!IntelligenceModeState.active.value) return
        val onlineId = LocalMediaId.parseOnlineSongId(mediaItem?.mediaId)
        if (onlineId != null) {
            scope.launch(Dispatchers.IO) {
                IntelligenceHistoryStore.recordPlayed(applicationContext, onlineId)
            }
        }
        val pid = IntelligenceModeState.playlistId ?: return
        val nowMs = SystemClock.elapsedRealtime()
        val shouldAppend = IntelligenceQueuePlanner.shouldTriggerAutoAppend(
            isActive = true,
            playlistId = pid,
            mediaItemCount = player.mediaItemCount,
            currentIndex = player.currentMediaItemIndex,
            inFlight = intelligenceAppendJob?.isActive == true,
            lastAttemptElapsedMs = intelLastAppendElapsedMs,
            nowElapsedMs = nowMs,
            consecutiveFailures = intelConsecutiveFailures
        )
        if (!shouldAppend) return

        intelLastAppendElapsedMs = nowMs
        val existingQueueIds = (0 until player.mediaItemCount)
            .mapNotNull { LocalMediaId.parseOnlineSongId(player.getMediaItemAt(it).mediaId) }
            .toSet()
        val seedPool = IntelligenceModeState.seedPoolTracks
        intelligenceAppendJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                IntelligenceModeCoordinator.fetchAppendBatch(
                    context = applicationContext,
                    playlistId = pid,
                    seedPoolTracks = seedPool,
                    existingQueueIds = existingQueueIds
                )
            }
            intelligenceAppendJob = null
            if (!IntelligenceModeState.active.value || IntelligenceModeState.playlistId != pid) {
                return@launch
            }
            result.onSuccess { nextSongs ->
                intelConsecutiveFailures = 0
                if (nextSongs.isNotEmpty()) {
                    val liveIds = (0 until player.mediaItemCount)
                        .mapNotNull { LocalMediaId.parseOnlineSongId(player.getMediaItemAt(it).mediaId) }
                        .toSet()
                    val deduped = nextSongs.filterNot { it.id in liveIds }
                    if (deduped.isNotEmpty()) {
                        player.addMediaItems(
                            deduped.toMediaItemList(
                                sourceId = pid,
                                sourceName = MediaSessionConstants.SOURCE_INTELLIGENCE
                            )
                        )
                    }
                    IntelligenceQueuePlanner.computeTrimRange(
                        mediaItemCount = player.mediaItemCount,
                        currentIndex = player.currentMediaItemIndex
                    )?.let { range ->
                        player.removeMediaItems(range.first, range.last + 1)
                    }
                    widgetAndSessionSync.savePlaybackSessionAsync(player)
                }
            }.onFailure { err ->
                intelConsecutiveFailures += 1
                DebugLog.append("intelligence auto-append failed (#$intelConsecutiveFailures): ${err.message}")
            }
        }
    }

    private fun lookupTrackMetaOnMain(songIdStr: String): Triple<String, String, Long>? {
        val p = boundExoPlayer ?: return null
        if (songIdStr.isBlank()) return null
        fun read(): Triple<String, String, Long>? {
            p.currentMediaItem?.let { cacheTrackMeta(it); trackMetaCache[songIdStr]?.let { hit -> return hit } }
            for (i in 0 until minOf(p.mediaItemCount, 60)) {
                val item = p.getMediaItemAt(i)
                if (item.mediaId.trimStart('/').substringBefore('?') == songIdStr) { cacheTrackMeta(item); return trackMetaCache[songIdStr] }
            }
            return null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) return read()
        val latch = CountDownLatch(1); var result: Triple<String, String, Long>? = null
        mainHandler.post { try { result = runCatching { read() }.getOrNull() } finally { latch.countDown() } }
        runCatching { latch.await(250L, TimeUnit.MILLISECONDS) }
        return result
    }

    private fun cacheTrackMeta(mediaItem: MediaItem?) {
        mediaItem ?: return
        val key = mediaItem.mediaId.trimStart('/').substringBefore('?')
        val title = mediaItem.mediaMetadata.title?.toString().orEmpty()
        if (key.isNotBlank() && title.isNotBlank()) {
            trackMetaCache[key] = Triple(title, mediaItem.mediaMetadata.artist?.toString().orEmpty(), mediaItem.mediaMetadata.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L)
        }
    }

    @kotlin.OptIn(FlowPreview::class)
    private fun observePreferences() {
        scope.launch { applicationContext.dataStore.data.debounce(1000).map { it[use40DpIconKey] ?: false }.distinctUntilChanged().collect { updateCustomLayout() } }
        scope.launch { applicationContext.dataStore.data.map { it[alwaysSkipPreviousKey] ?: true }.distinctUntilChanged().collect { alwaysSkipPrevious.set(it) } }
        scope.launch { CustomAudioSourceStore.observeAll(applicationContext).collect { customSourcesRef.set(it) } }
        scope.launch { BiliFavoriteStore.observeBvids(applicationContext).distinctUntilChanged().collect { biliFavoriteBvids = it; updateCustomLayout() } }
        scope.launch { applicationContext.favoriteSongIdsDatastore.data.debounce(1000).distinctUntilChanged().collect { favoriteSongIds = it.songIdsList; updateCustomLayout() } }
        scope.launch { applicationContext.dataStore.data.map { it[systemLyricPushKey] ?: false }.distinctUntilChanged().collect { lyricCoordinator.setSystemLyricPushEnabled(it) } }
        scope.launch { applicationContext.dataStore.data.map { it[floatingLyricEnabledKey] ?: false }.distinctUntilChanged().collect { lyricCoordinator.setFloatingLyricEnabled(it) } }
        scope.launch { LyricOffsetStore.observeAll(applicationContext).collect { lyricCoordinator.updateOffsets(it) } }
        scope.launch {
            var lastBinding: CustomLyricBinding? = null
            CustomLyricBindingStore.observeAll(applicationContext)
                .map { bindings -> lyricCoordinator.currentLyricMediaId.let { id -> id to (id?.let { bindings[it] }) } }
                .distinctUntilChanged()
                .collect { (id, binding) ->
                    if (id != null && binding != lastBinding) lyricCoordinator.reloadIfCurrent(id)
                    lastBinding = binding
                }
        }
        scope.launch {
            applicationContext.dataStore.data.map { it[pauseOnOtherMediaAudioKey] ?: true }.distinctUntilChanged().collect { enabled ->
                pauseOnOtherMediaAudio.set(enabled)
                if (!enabled) {
                    suppressNextUserPauseClear.set(false)
                    suppressNextAutoResumeCoexist.set(false)
                    ExternalMediaAudioGuard.markUserManualPause()
                    mainHandler.post {
                        boundExoPlayer?.volume = 1.0f
                        abandonAudioFocus()
                    }
                } else {
                    mainHandler.post {
                        if (mediaSession?.player?.playWhenReady == true && !ExternalMediaAudioGuard.isCoexistOverrideActive()) {
                            requestAudioFocusIfNeeded()
                        }
                    }
                }
            }
        }
        scope.launch {
            applicationContext.dataStore.data.map { it[autoResumeAfterExternalAudioKey] ?: true }.distinctUntilChanged().collect { enabled ->
                autoResumeAfterExternalAudio.set(enabled)
                if (!enabled) {
                    suppressNextAutoResumeCoexist.set(false)
                    ExternalMediaAudioGuard.clearPendingResume()
                }
            }
        }
    }

    private inner class MediaSessionCallback : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(MediaSessionConstants.CommandToggleLike)
                        .add(MediaSessionConstants.CommandToggleShuffle)
                        .add(MediaSessionConstants.CommandDislikeTrack)
                        .add(MediaSessionConstants.CommandApplyAudioSource)
                        .add(MediaSessionConstants.CommandUpdateLocalCover)
                        .build()
                ).build()

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> =
            if (commandHelper.handleCustomCommand(customCommand.customAction, args, session.player, favoriteSongIds)) {
                Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            } else {
                super.onCustomCommand(session, controller, customCommand, args)
            }
    }
}
