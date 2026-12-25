package com.rcmiku.music.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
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
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.pauseOnOtherMediaAudioKey
import com.rcmiku.music.constants.systemLyricPushKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.data.BiliSourceOverride
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.data.CustomLyricBindingStore
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.data.LocalListeningStatsStore
import com.rcmiku.music.data.LyricOffsetStore
import com.rcmiku.music.data.LastPlayedTrackRecord
import com.rcmiku.music.data.PlaylistLastPlayedPolicy
import com.rcmiku.music.data.PlaylistLastPlayedStore
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.extensions.removeSongAndAdvance
import com.rcmiku.music.extensions.resolveSmartPlaybackUri
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.network.NetworkConnectivityMonitor
import com.rcmiku.music.utils.BiliLyricMatcher
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.enumPreference
import com.rcmiku.music.utils.preference
import com.rcmiku.music.utils.reportLikeFailure
import com.rcmiku.music.widget.SnowflakeWidgetUpdater
import com.rcmiku.music.widget.WidgetActions
import com.rcmiku.ncmapi.api.UNBLOCK_BASE_URL
import com.rcmiku.ncmapi.utils.SafeHttpsUrl
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.player.SongLevel
import com.rcmiku.ncmapi.api.search.SearchApi
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.LyricContent
import com.rcmiku.ncmapi.model.LyricResponse
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.DebugLog
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var favoriteSongIds: List<Long> by mutableStateOf(emptyList())
    private var biliFavoriteBvids: Set<String> = emptySet()
    private val use40DpIcon by preference(this, use40DpIconKey, false)
    private val userId by preference(this, userIdKye, 0L)
    private val audioQuality by enumPreference(this, audioQualityKey, SongLevel.STANDARD)
    private var scrobbleJob: Job? = null
    private var scrobbleState: ScrobbleState? = null
    private var statsJob: Job? = null
    private var statsSession: ListeningStatsSession? = null
    private var lyricSyncJob: Job? = null
    private var lyricFetchJob: Job? = null
    private var currentParsedLyrics: ParsedLyrics = ParsedLyrics.Empty
    private var currentLyricMediaId: String? = null
    private var lyricOffsetsMap: Map<String, Long> = emptyMap()
    private val systemLyricPushEnabled = AtomicBoolean(false)
    private val floatingLyricEnabled = AtomicBoolean(false)
    private val pauseOnOtherMediaAudio = AtomicBoolean(true)
    private val suppressNextUserPauseClear = AtomicBoolean(false)
    private var sessionSaveTickCounter = 0
    private var audioManager: AudioManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var noisyReceiverRegistered = false
    private val alwaysSkipPrevious = AtomicBoolean(true)
    private val autoSkipNextOnError by preference(this, autoSkipNextOnErrorKey, false)
    private val customSourcesRef = AtomicReference<Map<Long, BiliSourceOverride>>(emptyMap())
    private val sourceReloadRev = AtomicLong(0L)
    private val trackMetaCache = ConcurrentHashMap<String, Triple<String, String, Long>>()
    private var consecutiveFailures = 0
    @Volatile
    private var lastOfflineToastElapsedMs = 0L
    @Volatile
    private var boundExoPlayer: ExoPlayer? = null

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                mainHandler.post {
                    suppressNextUserPauseClear.set(false)
                    ExternalMediaAudioGuard.clearPendingResume()
                    mediaSession?.player?.pause()
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val player = mediaSession?.player ?: return
            val removedTypes = removedDevices.mapTo(HashSet()) { it.type }
            val remainingTypes = audioManager
                ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.mapTo(HashSet()) { it.type }
                ?: emptySet()
            if (AudioOutputDisconnectGuard.shouldPauseOnDevicesRemoved(
                    removedTypes = removedTypes,
                    remainingOutputTypes = remainingTypes,
                    isPlaying = player.isPlaying
                )
            ) {
                suppressNextUserPauseClear.set(false)
                ExternalMediaAudioGuard.clearPendingResume()
                player.pause()
            }
        }
    }

    private val favoriteButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_favorite_40_dp else R.drawable.ic_favorite)
            .setDisplayName("like")
            .setSessionCommand(MediaSessionConstants.CommandToggleLike)
            .build()

    private val favoriteButtonOn: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_favorite_fill_40_dp else R.drawable.ic_favorite_fill)
            .setDisplayName("已喜欢")
            .setSessionCommand(MediaSessionConstants.CommandToggleLike)
            .build()

    private val dislikeButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_heart_broken)
            .setDisplayName("不感兴趣")
            .setSessionCommand(MediaSessionConstants.CommandDislikeTrack)
            .build()

    private val shuffleButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_shuffle_40_dp else R.drawable.ic_shuffle)
            .setDisplayName("shuffle")
            .setSessionCommand(MediaSessionConstants.CommandToggleShuffle)
            .build()

    private val shuffleButtonOn: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_shuffle_on_40_dp else R.drawable.ic_shuffle_on)
            .setDisplayName("shuffle_on")
            .setSessionCommand(MediaSessionConstants.CommandToggleShuffle)
            .build()

    private val musicAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    }

    private val scope = CoroutineScope(Dispatchers.Main) + SupervisorJob()

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(
                this,
                { 2000 },
                DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID,
                R.string.playback_notification_channel_name
            ).apply {
                setSmallIcon(R.drawable.ic_music_note)
            }
        )
        val audioOnlyRenderersFactory =
            RenderersFactory {
                    handler: Handler,
                    _: VideoRendererEventListener,
                    audioListener: AudioRendererEventListener,
                    _: TextOutput,
                    _: MetadataOutput,
                ->
                arrayOf<Renderer>(
                    MediaCodecAudioRenderer(
                        this,
                        MediaCodecSelector.DEFAULT,
                        handler,
                        audioListener
                    )
                )
            }

        val initialPauseOnOtherMedia = runBlocking {
            runCatching {
                applicationContext.dataStore.data.first()[pauseOnOtherMediaAudioKey] ?: true
            }.getOrDefault(true)
        }
        pauseOnOtherMediaAudio.set(initialPauseOnOtherMedia)

        val player = ExoPlayer.Builder(this, audioOnlyRenderersFactory)
            .setAudioAttributes(musicAudioAttributes, initialPauseOnOtherMedia)
            .setHandleAudioBecomingNoisy(true)
            .apply {
                val resolvingDataSourceFactory: ResolvingDataSource.Factory = ResolvingDataSource.Factory(
                    DefaultHttpDataSource.Factory()
                        .setAllowCrossProtocolRedirects(true)
                ) { dataSpec ->
                    // 0ms short-circuit when offline so we never hang across 5 network retries.
                    // CacheDataSource wraps outside, so cached bytes still play to completion.
                    if (!NetworkConnectivityMonitor.checkOnlineNow(applicationContext)) {
                        throw PlaybackException(
                            "当前无网络",
                            null,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                        )
                    }
                    // Native Bilibili audio track: bili://<bvid>
                    if (dataSpec.uri.scheme.equals(BiliMediaId.URI_SCHEME, ignoreCase = true)) {
                        val bvid = dataSpec.uri.host?.takeIf { it.isNotBlank() }
                            ?: dataSpec.uri.path?.trimStart('/').orEmpty()
                        val biliUrl = SafeHttpsUrl.upgradeKnownMediaUrl(
                            runBlocking {
                                BiliAudioFallbackClient.resolveAudioUrlByBvid(bvid)
                            }.getOrNull()
                        ) ?: throw PlaybackException(
                            "B 站音频解析失败",
                            null,
                            PlaybackException.ERROR_CODE_REMOTE_ERROR
                        )
                        return@Factory dataSpec.withUri(Uri.parse(biliUrl)).withRequestHeaders(
                            mapOf(
                                "Referer" to BiliAudioFallbackClient.REFERER,
                                "Origin" to BiliAudioFallbackClient.ORIGIN,
                                "User-Agent" to BiliAudioFallbackClient.DESKTOP_USER_AGENT
                            )
                        )
                    }
                    val rawPath = dataSpec.uri.path.orEmpty()
                    val songIdStr = rawPath.trimStart('/').substringBefore('?')
                    val cleanQuery = SourceReloadUriBuilder.stripSourceReloadParams(dataSpec.uri.query)
                    val numericSongId = songIdStr.toLongOrNull()
                    val hasManualBiliOverride = numericSongId != null &&
                        customSourcesRef.get().containsKey(numericSongId)
                    val cachedMeta = trackMetaCache[songIdStr] ?: lookupTrackMetaOnMain(songIdStr)
                    val resolvedUri = runBlocking {
                        resolveSmartPlaybackUri(
                            context = applicationContext,
                            path = rawPath,
                            query = cleanQuery,
                            preferredLevel = audioQuality,
                            songTitle = cachedMeta?.first.orEmpty(),
                            artistName = cachedMeta?.second.orEmpty(),
                            durationMs = cachedMeta?.third ?: 0L,
                            overrideLookup = { id ->
                                customSourcesRef.get()[id]
                                    ?: CustomAudioSourceStore.getOverride(applicationContext, id)
                            },
                            onUsedBiliFallback = {
                                DislikeFeedbackBus.showMessage("已通过 B 站公开音频兜底播放")
                            }
                        )
                    } ?: throw PlaybackException(
                        null,
                        null,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                    )
                    val safeResolvedStr = SafeHttpsUrl.upgradeKnownMediaUrl(resolvedUri.toString())
                        ?: resolvedUri.toString()
                    val safeResolvedUri = Uri.parse(safeResolvedStr)
                    if (hasManualBiliOverride || PlaybackQualityFallbackPolicy.isBilibiliCdnUrl(safeResolvedStr)) {
                        dataSpec.withUri(safeResolvedUri).withRequestHeaders(
                            mapOf(
                                "Referer" to BiliAudioFallbackClient.REFERER,
                                "Origin" to BiliAudioFallbackClient.ORIGIN,
                                "User-Agent" to BiliAudioFallbackClient.DESKTOP_USER_AGENT
                            )
                        )
                    } else {
                        dataSpec.withUri(safeResolvedUri)
                    }
                }
                val cacheDataSourceFactory = CacheDataSource.Factory()
                    .setCache(AudioCache.get(this@PlaybackService))
                    .setUpstreamDataSourceFactory(resolvingDataSourceFactory)
                    .setCacheKeyFactory { dataSpec ->
                        if (dataSpec.uri.scheme.equals(BiliMediaId.URI_SCHEME, ignoreCase = true)) {
                            val bvid = dataSpec.uri.host?.takeIf { it.isNotBlank() }
                                ?: dataSpec.uri.path?.trimStart('/').orEmpty()
                            return@setCacheKeyFactory "bili#${bvid.lowercase()}#v4"
                        }
                        if (!dataSpec.key.isNullOrBlank()) {
                            return@setCacheKeyFactory dataSpec.key!!
                        }
                        val songId = dataSpec.uri.path.orEmpty().trimStart('/').substringBefore('?').toLongOrNull()
                        val overrideTag = songId?.let { customSourcesRef.get()[it]?.bvid } ?: "ncm"
                        "${dataSpec.uri.path.orEmpty()}#${audioQuality.value}#$overrideTag#v4"
                    }
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                val localDataSourceFactory = DefaultDataSource.Factory(this@PlaybackService)
                val routingDataSourceFactory = DataSource.Factory {
                    val localDs = localDataSourceFactory.createDataSource()
                    val remoteDs = cacheDataSourceFactory.createDataSource()
                    object : DataSource {
                        private var active: DataSource? = null

                        override fun addTransferListener(transferListener: TransferListener) {
                            localDs.addTransferListener(transferListener)
                            remoteDs.addTransferListener(transferListener)
                        }

                        override fun open(dataSpec: DataSpec): Long {
                            val scheme = dataSpec.uri.scheme?.lowercase()
                            val chosen = if (scheme == "content" || scheme == "file") localDs else remoteDs
                            active = chosen
                            return chosen.open(dataSpec)
                        }

                        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                            active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

                        override fun getUri(): android.net.Uri? = active?.uri

                        override fun getResponseHeaders(): Map<String, List<String>> =
                            active?.responseHeaders ?: emptyMap()

                        override fun close() {
                            try {
                                active?.close()
                            } finally {
                                active = null
                            }
                        }
                    }
                }
                setMediaSourceFactory(DefaultMediaSourceFactory(routingDataSourceFactory))
            }.build()

        val audioOffloadPreferences =
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                .setIsGaplessSupportRequired(false)
                .build()
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setAudioOffloadPreferences(audioOffloadPreferences)
                .build()
        boundExoPlayer = player
        player.repeatMode = REPEAT_MODE_ALL
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun seekToPrevious() {
                when (
                    PreviousTrackActionPolicy.resolveAction(
                        alwaysSkipPrevious = alwaysSkipPrevious.get(),
                        hasPreviousMediaItem = hasPreviousMediaItem(),
                        currentPositionMs = currentPosition,
                        restartThresholdMs = maxSeekToPreviousPosition
                    )
                ) {
                    PreviousTrackAction.SKIP_TO_PREVIOUS_ITEM -> seekToPreviousMediaItem()
                    PreviousTrackAction.RESTART_CURRENT_ITEM -> seekTo(0L)
                }
            }
        }
        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            ).setCallback(MediaSessionCallback())
            .setCustomLayout(ImmutableList.of(favoriteButton, dislikeButton)).build()
        observeIconPreference()
        observeAlwaysSkipPrevious()
        observeCustomAudioSources()
        observeBiliFavorites()
        observeFavoriteSongIds()
        observeLyricOverlayPrefs()
        observeScrobble(player)
        registerOutputDisconnectGuards()
        ExternalMediaAudioGuard.register(
            context = this,
            isEnabled = { pauseOnOtherMediaAudio.get() },
            isPlaying = { mediaSession?.player?.isPlaying == true },
            onPauseRequested = {
                mainHandler.post {
                    val p = mediaSession?.player ?: return@post
                    if (p.playWhenReady) {
                        suppressNextUserPauseClear.set(true)
                        p.pause()
                    }
                }
            },
            onResumeRequested = {
                mainHandler.post {
                    val p = mediaSession?.player ?: return@post
                    if (pauseOnOtherMediaAudio.get() &&
                        p.mediaItemCount > 0 &&
                        !p.playWhenReady &&
                        !p.isPlaying &&
                        p.playbackState != Player.STATE_ENDED
                    ) {
                        if (p.playbackState == Player.STATE_IDLE) {
                            p.prepare()
                        }
                        p.play()
                    }
                }
            }
        )
        FloatingLyricOverlayController.init(this)
        restorePlaybackSessionIfEmpty(sessionPlayer)
        pushWidgetUpdate(sessionPlayer)
        DynamicIslandOverlayController.bindPlaybackHost(
            service = this,
            player = sessionPlayer,
            actions = object : DynamicIslandOverlayController.PlaybackHostActions {
                override fun toggleLike(songId: Long, currentlyLiked: Boolean) {
                    this@PlaybackService.toggleLike(!currentlyLiked, songId)
                }

                override fun dislikeCurrentTrack(song: Song, mediaId: String) {
                    val isIntel = IntelligenceModeState.active.value
                    scope.launch {
                        DislikedTrackRepository.dislikeSong(
                            context = applicationContext,
                            song = song,
                            isIntelligenceOrFm = isIntel
                        )
                    }
                    sessionPlayer.removeSongAndAdvance(mediaId)
                    updateCustomLayout()
                }
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = mediaSession?.player
        when (intent?.action) {
            WidgetActions.ACTION_PLAY_PAUSE -> if (player != null) {
                if (player.isPlaying) {
                    player.pause()
                } else {
                    if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                        player.prepare()
                    }
                    player.play()
                }
            }
            WidgetActions.ACTION_PREV -> player?.seekToPrevious()
            WidgetActions.ACTION_NEXT -> player?.seekToNextMediaItem()
            WidgetActions.ACTION_LIKE -> if (player != null) {
                val item = player.currentMediaItem
                val bvid = BiliMediaId.parseBvid(item?.mediaId)
                if (item != null && bvid != null) {
                    toggleBiliLike(item, bvid)
                } else {
                    LocalMediaId.parseOnlineSongId(item?.mediaId)?.let {
                        toggleLike(it !in favoriteSongIds, it)
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DynamicIslandOverlayController.onConfigurationChanged(this, newConfig)
    }

    private fun registerOutputDisconnectGuards() {
        if (!noisyReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(
                    this,
                    becomingNoisyReceiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                noisyReceiverRegistered = true
            }
        }
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am
        runCatching {
            am?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }
    }

    private fun unregisterOutputDisconnectGuards() {
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        }
        audioManager = null
    }

    override fun onDestroy() {
        savePlaybackSessionAsync()
        DynamicIslandOverlayController.unbindPlaybackHost(this)
        FloatingLyricOverlayController.release()
        ExternalMediaAudioGuard.unregister()
        SystemLyricBridge.clearLyric(this)
        unregisterOutputDisconnectGuards()
        flushListeningStatsAsync()
        lyricSyncJob?.cancel()
        lyricFetchJob?.cancel()
        statsJob?.cancel()
        scrobbleJob?.cancel()
        scope.cancel()
        boundExoPlayer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        savePlaybackSessionAsync()
        pauseAllPlayersAndStopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    fun updateCustomLayout() {
        val currentMediaId = mediaSession?.player?.currentMediaItem?.mediaId
        val biliBvid = BiliMediaId.parseBvid(currentMediaId)
        if (biliBvid != null) {
            val isBiliLiked = biliBvid.lowercase() in biliFavoriteBvids
            mediaSession?.setCustomLayout(
                ImmutableList.of(if (isBiliLiked) favoriteButtonOn else favoriteButton)
            )
            return
        }
        val onlineId = LocalMediaId.parseOnlineSongId(currentMediaId)
        if (onlineId == null) {
            // Hide online-only actions (Like / Dislike) when playing local audio
            mediaSession?.setCustomLayout(ImmutableList.of())
            return
        }
        val isLiked = favoriteSongIds.contains(onlineId)
        mediaSession?.setCustomLayout(
            ImmutableList.of(
                if (isLiked) favoriteButtonOn else favoriteButton,
                dislikeButton
            )
        )
        mediaSession?.player?.let(::pushWidgetUpdate)
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        updateCustomLayout()
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    private fun toggleLike(like: Boolean, songId: Long) {
        scope.launch {
            AccountApi.songLike(like, songId, userId).onSuccess {
                if (like) {
                    FavoriteSongIdsUtil.addSongId(applicationContext, songId)
                } else {
                    FavoriteSongIdsUtil.removeSongId(applicationContext, songId)
                }
                LibraryRefreshBus.notifyChanged()
            }.onFailure { error ->
                reportLikeFailure(applicationContext, like, songId, userId, error)
            }
        }
    }

    private data class ScrobbleState(
        val mediaId: String,
        val mediaItemIndex: Int,
        var playedSeconds: Int = 0,
        var reported: Boolean = false
    )

    private data class ListeningStatsSession(
        val mediaId: String,
        val title: String,
        val artist: String,
        val coverUrl: String,
        val sourceType: String,
        var pendingSeconds: Long = 0L,
        var sessionSeconds: Long = 0L,
        var playCountRecorded: Boolean = false,
        var pendingNewPlay: Boolean = false
    )

    private fun observeScrobble(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                DebugLog.append(
                    "player error mediaId=${player.currentMediaItem?.mediaId} " +
                        "uri=${player.currentMediaItem?.localConfiguration?.uri} " +
                        "code=${error.errorCode} name=${error.errorCodeName} " +
                        "message=${error.message?.take(240)} cause=${error.cause?.javaClass?.simpleName}:" +
                        "${error.cause?.message?.take(180)}"
                )
                val onlineNow = NetworkConnectivityMonitor.checkOnlineNow(applicationContext) &&
                    NetworkConnectivityMonitor.isOnline.value
                val isHttpCause = error.cause is HttpDataSource.HttpDataSourceException
                val isLocalCurrent = LocalMediaId.isLocal(player.currentMediaItem?.mediaId)
                if (OfflinePauseGuard.shouldPauseOfflineInsteadOfSkipping(
                        isOnline = onlineNow,
                        errorCode = error.errorCode,
                        isHttpDataSourceCause = isHttpCause,
                        isLocalTrack = isLocalCurrent
                    )
                ) {
                    // Strictly pause & preserve position; NEVER auto-skip or call prepare().
                    player.playWhenReady = false
                    player.pause()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    if (nowElapsed - lastOfflineToastElapsedMs >= 3_000L) {
                        lastOfflineToastElapsedMs = nowElapsed
                        DislikeFeedbackBus.showMessage("当前无网络，已缓存部分播放完毕，已暂停播放")
                    }
                    return
                }

                consecutiveFailures += 1
                if (PlaybackQualityFallbackPolicy.shouldTripCircuitBreaker(consecutiveFailures)) {
                    player.playWhenReady = false
                    player.pause()
                    // Keep consecutiveFailures non-zero until user manually resumes/seeks
                    // or playback actually starts to prevent repeat skip loops.
                    DislikeFeedbackBus.showMessage("连续 3 首歌曲播放失败，已暂停以防无限跳过")
                    return
                }

                val notice = if (UNBLOCK_BASE_URL.isBlank()) {
                    "该歌曲受版权或 VIP 限制暂无法播放，可尝试切换 B 站音源或在设置开启兜底"
                } else {
                    "该版本暂无法播放，请尝试切换音源或版本"
                }
                DislikeFeedbackBus.showMessage(notice)
                if (autoSkipNextOnError && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                val count = minOf(player.mediaItemCount, 24)
                for (i in 0 until count) {
                    cacheTrackMeta(player.getMediaItemAt(i))
                }
                savePlaybackSessionAsync()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                DebugLog.append(
                    "media transition mediaId=${mediaItem?.mediaId} reason=$reason " +
                        "state=${player.playbackState} isPlaying=${player.isPlaying}"
                )
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    consecutiveFailures = 0
                }
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
                    mediaItem?.mediaId != PlaybackSessionStore.pendingRestoredProgress.value?.first
                ) {
                    PlaybackSessionStore.clearPendingRestoredProgress()
                }
                flushListeningStatsAsync()
                statsSession = mediaItem?.let { buildListeningSession(it) }
                syncAudioOffloadForItem(player, mediaItem)
                cacheTrackMeta(mediaItem)
                recordLastPlayedForItem(mediaItem)
                resetScrobble(player)
                updateCustomLayout()
                loadLyricsForOverlay(mediaItem)
                savePlaybackSessionAsync()
                if (player.isPlaying) {
                    startScrobbleTicker(player)
                    startStatsTicker(player)
                    startLyricSyncTicker(player)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                when (
                    ExternalMediaAudioGuard.resolvePlayWhenReadyGuardAction(
                        playWhenReady = playWhenReady,
                        reason = reason,
                        suppressNextUserPauseClear = suppressNextUserPauseClear.get()
                    )
                ) {
                    PlayWhenReadyGuardAction.CONSUME_SUPPRESSED_SELF_PAUSE -> {
                        suppressNextUserPauseClear.set(false)
                    }
                    PlayWhenReadyGuardAction.MARK_AUDIO_FOCUS_LOSS -> {
                        suppressNextUserPauseClear.set(false)
                        if (pauseOnOtherMediaAudio.get()) {
                            ExternalMediaAudioGuard.markPausedByAudioFocusLoss()
                        }
                    }
                    PlayWhenReadyGuardAction.CLEAR_PENDING_RESUME -> {
                        suppressNextUserPauseClear.set(false)
                        ExternalMediaAudioGuard.clearPendingResume()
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
                    recordLastPlayedForItem(player.currentMediaItem)
                    startScrobbleTicker(player)
                    startStatsTicker(player)
                    startLyricSyncTicker(player)
                } else {
                    stopScrobbleTicker()
                    stopStatsTickerAndFlush()
                    stopLyricSyncTicker()
                    SystemLyricBridge.publishLyricLine(
                        context = applicationContext,
                        enabled = systemLyricPushEnabled.get(),
                        lyricText = "",
                        isPlaying = false
                    )
                    savePlaybackSessionAsync()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                DebugLog.append(
                    "playback state mediaId=${player.currentMediaItem?.mediaId} " +
                        "state=$playbackState isPlaying=${player.isPlaying}"
                )
                if (playbackState == Player.STATE_READY) {
                    PlaybackSessionStore.clearPendingRestoredProgress()
                    cacheTrackMeta(player.currentMediaItem)
                }
                if (playbackState == Player.STATE_ENDED) {
                    stopScrobbleTicker()
                    stopStatsTickerAndFlush()
                }
            }
        })
    }

    private fun lookupTrackMetaOnMain(songIdStr: String): Triple<String, String, Long>? {
        if (songIdStr.isBlank()) return null
        val p = boundExoPlayer ?: return null
        fun readFromPlayer(): Triple<String, String, Long>? {
            val current = p.currentMediaItem
            if (current != null) {
                cacheTrackMeta(current)
                trackMetaCache[songIdStr]?.let { return it }
            }
            val limit = minOf(p.mediaItemCount, 60)
            for (i in 0 until limit) {
                val item = p.getMediaItemAt(i)
                val key = item.mediaId.trimStart('/').substringBefore('?')
                if (key == songIdStr) {
                    cacheTrackMeta(item)
                    return trackMetaCache[songIdStr]
                }
            }
            return null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return readFromPlayer()
        }
        val latch = CountDownLatch(1)
        var result: Triple<String, String, Long>? = null
        mainHandler.post {
            try {
                result = runCatching { readFromPlayer() }.getOrNull()
            } finally {
                latch.countDown()
            }
        }
        runCatching { latch.await(250L, TimeUnit.MILLISECONDS) }
        return result
    }

    private fun cacheTrackMeta(mediaItem: MediaItem?) {
        mediaItem ?: return
        val key = mediaItem.mediaId.trimStart('/').substringBefore('?')
        val meta = mediaItem.mediaMetadata
        val title = meta.title?.toString().orEmpty()
        val artist = meta.artist?.toString().orEmpty()
        val durationMs = meta.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L
        if (key.isNotBlank() && title.isNotBlank()) {
            trackMetaCache[key] = Triple(title, artist, durationMs)
        }
    }

    private fun resetScrobble(player: Player) {
        scrobbleState = player.currentMediaItem?.let {
            ScrobbleState(
                mediaId = it.mediaId,
                mediaItemIndex = player.currentMediaItemIndex
            )
        }
    }

    private fun startScrobbleTicker(player: Player) {
        val mediaItem = player.currentMediaItem ?: return
        if (!CookieProvider.isLoggedIn()) return
        if (mediaItem.mediaId.toLongOrNull() == null) return

        val currentState = scrobbleState
        if (currentState?.mediaId == mediaItem.mediaId &&
            currentState.mediaItemIndex == player.currentMediaItemIndex &&
            currentState.reported
        ) {
            return
        }

        if (scrobbleJob?.isActive == true) return

        scrobbleJob = scope.launch {
            while (isActive) {
                delay(1000)
                tickScrobble(player)
            }
        }
    }

    private fun stopScrobbleTicker() {
        scrobbleJob?.cancel()
        scrobbleJob = null
    }

    private fun tickScrobble(player: Player) {
        if (!CookieProvider.isLoggedIn()) {
            stopScrobbleTicker()
            return
        }

        val mediaItem = player.currentMediaItem ?: run {
            stopScrobbleTicker()
            return
        }
        val songId = mediaItem.mediaId.toLongOrNull() ?: run {
            stopScrobbleTicker()
            return
        }
        val currentState = scrobbleState
            ?.takeIf {
                it.mediaId == mediaItem.mediaId &&
                    it.mediaItemIndex == player.currentMediaItemIndex
            }
            ?: ScrobbleState(
                mediaId = mediaItem.mediaId,
                mediaItemIndex = player.currentMediaItemIndex
            ).also { scrobbleState = it }

        if (currentState.reported) {
            stopScrobbleTicker()
            return
        }

        currentState.playedSeconds += 1
        val totalSeconds = resolveTotalSeconds(player, mediaItem)
        val thresholdSeconds = totalSeconds?.let {
            if (it < 60) maxOf(5, it / 2) else 30
        } ?: 30

        if (currentState.playedSeconds >= thresholdSeconds) {
            currentState.reported = true
            submitScrobble(mediaItem, songId, currentState.playedSeconds, totalSeconds)
            stopScrobbleTicker()
        }
    }

    private fun resolveTotalSeconds(player: Player, mediaItem: MediaItem): Int? {
        val playerDuration = player.duration
            .takeIf { it != C.TIME_UNSET && it > 0 }
        val metadataDuration = mediaItem.mediaMetadata.extras
            ?.getLong(MediaSessionConstants.EXTRA_DURATION_MS)
            ?.takeIf { it > 0 }

        return (playerDuration ?: metadataDuration)
            ?.div(1000L)
            ?.toInt()
    }

    private fun submitScrobble(
        mediaItem: MediaItem,
        songId: Long,
        playedSeconds: Int,
        totalSeconds: Int?
    ) {
        if (!CookieProvider.isLoggedIn()) return

        val metadata = mediaItem.mediaMetadata
        val extras = metadata.extras
        val sourceId = extras
            ?.getLong(MediaSessionConstants.EXTRA_SOURCE_ID)
            ?.takeIf { it > 0 }
        val sourceName = extras
            ?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME)
            ?.takeIf { it.isNotBlank() }
        val currentAudioQuality = audioQuality
        val reportedSeconds = totalSeconds?.let {
            minOf(playedSeconds, it)
        } ?: playedSeconds

        scope.launch(Dispatchers.IO) {
            AccountApi.scrobble(
                songId = songId,
                time = reportedSeconds,
                total = totalSeconds,
                sourceId = sourceId,
                sourceName = sourceName,
                songName = metadata.title?.toString(),
                artistName = metadata.artist?.toString(),
                songLevel = currentAudioQuality
            )
        }
    }

    @kotlin.OptIn(FlowPreview::class)
    private fun observeIconPreference() {
        scope.launch {
            applicationContext.dataStore.data.debounce(1000)
                .map { it[use40DpIconKey] ?: false }.distinctUntilChanged().collect {
                    updateCustomLayout()
                }
        }
    }

    private fun observeAlwaysSkipPrevious() {
        scope.launch {
            applicationContext.dataStore.data
                .map { it[alwaysSkipPreviousKey] ?: true }
                .distinctUntilChanged()
                .collect { enabled ->
                    alwaysSkipPrevious.set(enabled)
                }
        }
    }

    private fun observeCustomAudioSources() {
        scope.launch {
            CustomAudioSourceStore.observeAll(applicationContext)
                .collect { map ->
                    customSourcesRef.set(map)
                }
        }
    }

    private fun observeBiliFavorites() {
        scope.launch {
            BiliFavoriteStore.observeBvids(applicationContext)
                .distinctUntilChanged()
                .collect { bvids ->
                    biliFavoriteBvids = bvids
                    updateCustomLayout()
                }
        }
    }

    private fun observeLyricOverlayPrefs() {
        scope.launch {
            applicationContext.dataStore.data
                .map { it[systemLyricPushKey] ?: false }
                .distinctUntilChanged()
                .collect { enabled ->
                    systemLyricPushEnabled.set(enabled)
                    if (!enabled) {
                        SystemLyricBridge.clearLyric(applicationContext)
                    }
                }
        }
        scope.launch {
            applicationContext.dataStore.data
                .map { it[floatingLyricEnabledKey] ?: false }
                .distinctUntilChanged()
                .collect { enabled ->
                    floatingLyricEnabled.set(enabled)
                    if (enabled) {
                        mediaSession?.player?.currentMediaItem?.let(::loadLyricsForOverlay)
                    }
                }
        }
        scope.launch {
            LyricOffsetStore.observeAll(applicationContext)
                .collect { offsets ->
                    lyricOffsetsMap = offsets
                    mainHandler.post {
                        mediaSession?.player?.let(::pushCurrentLyricToOverlaysNow)
                    }
                }
        }
        scope.launch {
            var lastCurrentBinding: com.rcmiku.music.data.CustomLyricBinding? = null
            CustomLyricBindingStore.observeAll(applicationContext)
                .map { bindings ->
                    val currentId = currentLyricMediaId
                    currentId to (currentId?.let { bindings[it] })
                }
                .distinctUntilChanged()
                .collect { (currentId, binding) ->
                    if (currentId != null && binding != lastCurrentBinding) {
                        lastCurrentBinding = binding
                        mainHandler.post {
                            mediaSession?.player?.currentMediaItem?.let { item ->
                                if (item.mediaId == currentId) {
                                    loadLyricsForOverlay(item)
                                }
                            }
                        }
                    } else {
                        lastCurrentBinding = binding
                    }
                }
        }
        scope.launch {
            applicationContext.dataStore.data
                .map { it[pauseOnOtherMediaAudioKey] ?: true }
                .distinctUntilChanged()
                .collect { enabled ->
                    pauseOnOtherMediaAudio.set(enabled)
                    if (!enabled) {
                        suppressNextUserPauseClear.set(false)
                        ExternalMediaAudioGuard.clearPendingResume()
                    }
                    mainHandler.post {
                        boundExoPlayer?.setAudioAttributes(musicAudioAttributes, enabled)
                    }
                }
        }
    }

    private fun restorePlaybackSessionIfEmpty(player: Player) {
        if (player.mediaItemCount > 0) return
        val snapshot = PlaybackSessionStore.loadSync(applicationContext) ?: return
        if (snapshot.items.isEmpty()) return
        val items = with(PlaybackSessionStore) { snapshot.items.map { it.toMediaItem() } }
        val safeIdx = snapshot.currentIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items, safeIdx, snapshot.positionMs.coerceAtLeast(0L))
        player.repeatMode = snapshot.repeatMode
        player.shuffleModeEnabled = snapshot.shuffleModeEnabled
        player.setPlaybackSpeed(snapshot.playbackSpeed.coerceIn(0.5f, 3.0f))
        player.playWhenReady = false
        PlaybackSessionStore.setPendingRestoredProgress(items[safeIdx].mediaId, snapshot.positionMs)
    }

    private fun recordLastPlayedForItem(mediaItem: MediaItem?) {
        val item = mediaItem ?: return
        val mediaId = item.mediaId
        val title = item.mediaMetadata.title?.toString().orEmpty()
        if (mediaId.isBlank() || title.isBlank()) return
        val artist = item.mediaMetadata.artist?.toString().orEmpty()
        val extras = item.mediaMetadata.extras
        val sourceId = extras?.getLong(MediaSessionConstants.EXTRA_SOURCE_ID, 0L) ?: 0L
        val sourceName = extras?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME)
        val sourceKey = when {
            LocalMediaId.isLocal(mediaId) || sourceName == MediaSessionConstants.SOURCE_LOCAL ->
                PlaylistLastPlayedPolicy.LOCAL_SOURCE_KEY
            sourceId > 0L && sourceName != MediaSessionConstants.SOURCE_RADIO && sourceName != MediaSessionConstants.SOURCE_INTELLIGENCE ->
                PlaylistLastPlayedPolicy.playlistSourceKey(sourceId)
            else -> return
        }
        val record = LastPlayedTrackRecord(
            sourceKey = sourceKey,
            mediaId = mediaId,
            title = title,
            artist = artist,
            updatedAtMs = System.currentTimeMillis()
        )
        scope.launch(Dispatchers.IO) {
            PlaylistLastPlayedStore.saveRecord(applicationContext, record)
        }
    }

    private fun savePlaybackSessionAsync() {
        val player = mediaSession?.player ?: return
        val count = player.mediaItemCount
        if (count <= 0) return
        val items = (0 until minOf(count, PlaybackSessionStore.MAX_SAVED_ITEMS))
            .map { player.getMediaItemAt(it) }
        val snapshot = PlaybackSessionStore.snapshotFromMediaItems(
            items = items,
            currentIndex = player.currentMediaItemIndex,
            positionMs = player.currentPosition,
            repeatMode = player.repeatMode,
            shuffleModeEnabled = player.shuffleModeEnabled,
            playbackSpeed = player.playbackParameters.speed
        )
        scope.launch {
            PlaybackSessionStore.save(applicationContext, snapshot)
        }
    }

    private fun pushWidgetUpdate(player: Player) {
        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val mediaId = item?.mediaId
        val biliBvid = BiliMediaId.parseBvid(mediaId)
        val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
        val showLike = biliBvid != null || onlineId != null
        val isLiked = when {
            biliBvid != null -> biliBvid.lowercase() in biliFavoriteBvids
            onlineId != null -> favoriteSongIds.contains(onlineId)
            else -> false
        }
        val metaDur = meta?.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L
        val (displayPos, displayDur) = PlaybackSessionStore.resolveDisplayPlaybackProgress(
            currentMediaId = mediaId,
            currentPositionMs = player.currentPosition.coerceAtLeast(0L),
            playerDurationMs = player.duration.takeIf { it > 0L } ?: 0L,
            metadataDurationMs = metaDur,
            restoredProgress = PlaybackSessionStore.pendingRestoredProgress.value
        )
        val pct = if (displayDur > 0L) ((displayPos * 100L) / displayDur).toInt().coerceIn(0, 100) else 0
        SnowflakeWidgetUpdater.updateAll(
            context = applicationContext,
            title = meta?.title?.toString().orEmpty(),
            artist = meta?.artist?.toString().orEmpty(),
            isPlaying = player.isPlaying,
            isLiked = isLiked,
            showLike = showLike,
            artworkUri = meta?.artworkUri?.toString(),
            progressPercent = pct
        )
    }

    private fun loadLyricsForOverlay(mediaItem: MediaItem?) {
        lyricFetchJob?.cancel()
        currentParsedLyrics = ParsedLyrics.Empty
        currentLyricMediaId = mediaItem?.mediaId
        if (mediaItem == null) {
            FloatingLyricOverlayController.updateLyricProgress(
                progress = com.rcmiku.music.utils.ActiveLyricProgress(
                    primaryText = "",
                    translation = null,
                    progressFraction = 0f,
                    lineKey = ""
                ),
                fallbackTitle = "",
                hasParsedLyrics = false
            )
            return
        }
        if (!floatingLyricEnabled.get() && !systemLyricPushEnabled.get()) return
        val mediaId = mediaItem.mediaId
        val meta = mediaItem.mediaMetadata
        val extras = meta.extras
        lyricFetchJob = scope.launch(Dispatchers.IO) {
            val binding = CustomLyricBindingStore.get(applicationContext, mediaId)
            val resp: LyricResponse? = when {
                binding?.customLrcText != null ->
                    LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                binding?.neteaseSongId != null ->
                    PlayerApi.lyricV1(binding.neteaseSongId).getOrNull()
                        ?: PlayerApi.songLyric(binding.neteaseSongId).getOrNull()
                LocalMediaId.isLocal(mediaId) -> {
                    val localText = LocalAudioScanner.loadLocalLyric(
                        context = applicationContext,
                        filePath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH),
                        contentUri = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_URI)
                            ?: mediaItem.localConfiguration?.uri?.toString()
                    )
                    localText?.takeIf { it.isNotBlank() }?.let {
                        LyricResponse(lrc = LyricContent(lyric = it))
                    }
                }
                BiliMediaId.isBili(mediaId) -> {
                    val rawTitle = meta.title?.toString().orEmpty()
                    val rawAuthor = meta.artist?.toString().orEmpty()
                    val durationSec = ((extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L) / 1000L)
                        .toInt().coerceAtLeast(0)
                    val query = BiliLyricMatcher.cleanSearchQuery(rawTitle, rawAuthor)
                    if (query.isNotBlank()) {
                        val candidates = SearchApi.search(0, 10, query, SearchType.Song)
                            .getOrNull()?.data?.resources.orEmpty().mapNotNull { it.song }
                        val best = BiliLyricMatcher.pickBestSongMatch(
                            cleanedTitle = BiliLyricMatcher.cleanTitle(rawTitle).ifBlank { query },
                            rawAuthor = rawAuthor,
                            targetDurationSec = durationSec,
                            candidates = candidates
                        )
                        best?.let {
                            PlayerApi.lyricV1(it.id).getOrNull()
                                ?: PlayerApi.songLyric(it.id).getOrNull()
                        }
                    } else null
                }
                else -> {
                    val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
                    onlineId?.let {
                        PlayerApi.lyricV1(it).getOrNull()
                            ?: PlayerApi.songLyric(it).getOrNull()
                    }
                }
            }
            if (currentLyricMediaId == mediaId) {
                currentParsedLyrics = if (resp == null) {
                    ParsedLyrics.Empty
                } else {
                    YrcParser.parse(
                        yrc = resp.yrc?.lyric,
                        ytlrc = resp.ytlrc?.lyric,
                        yromalrc = resp.yromalrc?.lyric,
                        lrc = resp.lrc?.lyric,
                        tlyric = resp.tlyric?.lyric,
                        romalrc = resp.romalrc?.lyric
                    )
                }
                mainHandler.post {
                    mediaSession?.player?.let(::pushCurrentLyricToOverlaysNow)
                }
            }
        }
    }

    private fun pushCurrentLyricToOverlaysNow(player: Player) {
        val wantFloat = floatingLyricEnabled.get()
        val wantPush = systemLyricPushEnabled.get()
        if (!wantFloat && !wantPush) return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        if (currentLyricMediaId != mediaId && lyricFetchJob?.isActive != true) {
            loadLyricsForOverlay(player.currentMediaItem)
            return
        }
        val offsetMs = lyricOffsetsMap[mediaId] ?: 0L
        val effectiveMs = (player.currentPosition + offsetMs).coerceAtLeast(0L)
        val active = YrcParser.resolveActiveLyricProgress(currentParsedLyrics, effectiveMs)
        if (wantFloat) {
            FloatingLyricOverlayController.updateLyricProgress(
                progress = active,
                fallbackTitle = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(),
                hasParsedLyrics = currentParsedLyrics !is ParsedLyrics.Empty
            )
        }
        if (wantPush && player.isPlaying) {
            SystemLyricBridge.publishLyricLine(
                context = applicationContext,
                enabled = true,
                lyricText = active.primaryText,
                isPlaying = true
            )
        }
    }

    private fun startLyricSyncTicker(player: Player) {
        if (lyricSyncJob?.isActive == true) return
        lyricSyncJob = scope.launch {
            while (isActive) {
                delay(if (floatingLyricEnabled.get()) 80L else 250L)
                if (!player.isPlaying) break
                pushCurrentLyricToOverlaysNow(player)
            }
        }
    }

    private fun stopLyricSyncTicker() {
        lyricSyncJob?.cancel()
        lyricSyncJob = null
    }

    private fun syncAudioOffloadForItem(player: Player, mediaItem: MediaItem?) {
        val mediaId = mediaItem?.mediaId
        val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
        val isBiliActive = BiliMediaId.isBili(mediaId) ||
            (onlineId != null && customSourcesRef.get().containsKey(onlineId))
        val targetMode = if (isBiliActive) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        }
        val currentParams = player.trackSelectionParameters
        if (currentParams.audioOffloadPreferences.audioOffloadMode != targetMode) {
            player.trackSelectionParameters = currentParams.buildUpon()
                .setAudioOffloadPreferences(
                    TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(targetMode)
                        .setIsGaplessSupportRequired(false)
                        .build()
                )
                .build()
        }
    }

    private fun buildListeningSession(mediaItem: MediaItem): ListeningStatsSession {
        val mediaId = mediaItem.mediaId
        val meta = mediaItem.mediaMetadata
        val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
        val sourceType = when {
            LocalMediaId.isLocal(mediaId) -> LocalListeningStatsStore.SOURCE_LOCAL
            BiliMediaId.isBili(mediaId) ||
                (onlineId != null && customSourcesRef.get().containsKey(onlineId)) ->
                LocalListeningStatsStore.SOURCE_BILIBILI
            else -> LocalListeningStatsStore.SOURCE_NETEASE
        }
        return ListeningStatsSession(
            mediaId = mediaId,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            coverUrl = meta.artworkUri?.toString().orEmpty(),
            sourceType = sourceType
        )
    }

    private fun startStatsTicker(player: Player) {
        val item = player.currentMediaItem ?: return
        if (statsSession?.mediaId != item.mediaId) {
            flushListeningStatsAsync()
            statsSession = buildListeningSession(item)
        }
        if (statsJob?.isActive == true) return
        statsJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (!player.isPlaying) break
                val s = statsSession ?: player.currentMediaItem?.let(::buildListeningSession)?.also {
                    statsSession = it
                } ?: continue
                s.pendingSeconds += 1L
                s.sessionSeconds += 1L
                if (!s.playCountRecorded && s.sessionSeconds >= 15L) {
                    s.playCountRecorded = true
                    s.pendingNewPlay = true
                }
                if (s.pendingSeconds >= 10L) {
                    flushListeningStatsAsync()
                }
                sessionSaveTickCounter += 1
                if (sessionSaveTickCounter >= 15) {
                    sessionSaveTickCounter = 0
                    savePlaybackSessionAsync()
                }
            }
        }
    }

    private fun stopStatsTickerAndFlush() {
        statsJob?.cancel()
        statsJob = null
        flushListeningStatsAsync()
    }

    private fun flushListeningStatsAsync() {
        val s = statsSession ?: return
        val delta = s.pendingSeconds
        val newPlay = s.pendingNewPlay
        if (delta <= 0L && !newPlay) return
        s.pendingSeconds = 0L
        s.pendingNewPlay = false
        val dateKey = LocalListeningStatsStore.todayDateKey()
        val nowMs = System.currentTimeMillis()
        val snapshotId = s.mediaId
        val snapshotTitle = s.title
        val snapshotArtist = s.artist
        val snapshotCover = s.coverUrl
        val snapshotSource = s.sourceType
        scope.launch(Dispatchers.IO) {
            LocalListeningStatsStore.record(
                context = applicationContext,
                dateKey = dateKey,
                mediaId = snapshotId,
                title = snapshotTitle,
                artist = snapshotArtist,
                coverUrl = snapshotCover,
                sourceType = snapshotSource,
                deltaSec = delta,
                isNewSession = newPlay,
                nowMs = nowMs
            )
        }
    }

    private fun toggleBiliLike(currentItem: MediaItem, bvid: String) {
        val meta = currentItem.mediaMetadata
        val durationSec = ((meta.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L) / 1000L)
            .toInt().coerceAtLeast(0)
        val track = BiliFavoriteTrack(
            bvid = bvid,
            title = meta.title?.toString().orEmpty(),
            author = meta.extras?.getString(MediaSessionConstants.EXTRA_BILI_AUTHOR)
                ?: meta.artist?.toString().orEmpty(),
            coverUrl = meta.extras?.getString(MediaSessionConstants.EXTRA_BILI_COVER)
                ?: meta.artworkUri?.toString().orEmpty(),
            durationSec = durationSec
        )
        scope.launch {
            val liked = BiliFavoriteStore.toggle(applicationContext, track)
            DislikeFeedbackBus.showMessage(
                if (liked) "已收藏至我喜欢的音乐（B站源）" else "已取消收藏"
            )
        }
    }

    private fun buildReloadedSourceMediaItem(
        currentItem: MediaItem,
        overrideBvid: String?,
        rev: Long
    ): MediaItem {
        val rawUri = currentItem.localConfiguration?.uri?.toString()
            ?: currentItem.mediaId
        val newUriStr = SourceReloadUriBuilder.buildReloadedSourceUriString(rawUri, overrideBvid, rev)
        val songKey = currentItem.mediaId.trimStart('/').substringBefore('?')
        val tag = overrideBvid?.trim()?.takeIf { it.isNotEmpty() } ?: "ncm"
        return currentItem.buildUpon()
            .setUri(Uri.parse(newUriStr))
            .setCustomCacheKey("$songKey#${audioQuality.value}#$tag#v4")
            .build()
    }

    @kotlin.OptIn(FlowPreview::class)
    private fun observeFavoriteSongIds() {
        scope.launch {
            applicationContext.favoriteSongIdsDatastore.data.debounce(1000).distinctUntilChanged()
                .collect { favoriteSongs ->
                    favoriteSongIds = favoriteSongs.songIdsList
                    updateCustomLayout()
                }
        }
    }

    private inner class MediaSessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(MediaSessionConstants.CommandToggleLike)
                        .add(MediaSessionConstants.CommandToggleShuffle)
                        .add(MediaSessionConstants.CommandDislikeTrack)
                        .add(MediaSessionConstants.CommandApplyAudioSource)
                        .add(MediaSessionConstants.CommandUpdateLocalCover)
                        .build()
                )
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == MediaSessionConstants.ACTION_TOGGLE_SHUFFLE) {
                session.player.shuffleModeEnabled = !session.player.shuffleModeEnabled
                updateCustomLayout()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_TOGGLE_LIKE) {
                val currentItem = session.player.currentMediaItem
                val biliBvid = BiliMediaId.parseBvid(currentItem?.mediaId)
                if (currentItem != null && biliBvid != null) {
                    toggleBiliLike(currentItem, biliBvid)
                } else {
                    LocalMediaId.parseOnlineSongId(currentItem?.mediaId)?.let {
                        toggleLike(it !in favoriteSongIds, it)
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_DISLIKE_TRACK) {
                val currentItem = session.player.currentMediaItem
                val onlineId = LocalMediaId.parseOnlineSongId(currentItem?.mediaId)
                if (currentItem != null && onlineId != null) {
                    val meta = currentItem.mediaMetadata
                    val song = meta.extras?.getString("song")
                        ?.let { runCatching { json.decodeFromString<Song>(it) }.getOrNull() }
                        ?: Song(
                            id = onlineId,
                            name = meta.title?.toString().orEmpty(),
                            ar = meta.artist?.toString()?.takeIf { it.isNotBlank() }
                                ?.let { listOf(Artist(name = it)) }
                                ?: emptyList()
                        )
                    val isIntel = IntelligenceModeState.active.value
                    scope.launch {
                        DislikedTrackRepository.dislikeSong(
                            context = applicationContext,
                            song = song,
                            isIntelligenceOrFm = isIntel
                        )
                    }
                    session.player.removeSongAndAdvance(currentItem.mediaId)
                    updateCustomLayout()
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_APPLY_AUDIO_SOURCE) {
                val songId = args.getLong(MediaSessionConstants.EXTRA_SONG_ID, 0L)
                if (songId > 0L) {
                    val bvid = args.getString(MediaSessionConstants.EXTRA_BILI_BVID)?.trim()
                    val title = args.getString(MediaSessionConstants.EXTRA_BILI_TITLE).orEmpty()
                    val author = args.getString(MediaSessionConstants.EXTRA_BILI_AUTHOR).orEmpty()
                    val durationSec = args.getInt(MediaSessionConstants.EXTRA_BILI_DURATION_SEC, 0)
                    val updatedMap = customSourcesRef.get().toMutableMap()
                    val newOverride = if (!bvid.isNullOrBlank()) {
                        BiliSourceOverride(
                            bvid = bvid,
                            title = title,
                            author = author,
                            durationSec = durationSec
                        ).also { updatedMap[songId] = it }
                    } else {
                        updatedMap.remove(songId)
                        null
                    }
                    // Update in-memory ref synchronously BEFORE replacing the MediaItem so
                    // cacheKeyFactory and ResolvingDataSource see the new source immediately.
                    customSourcesRef.set(updatedMap)
                    scope.launch {
                        if (newOverride != null) {
                            CustomAudioSourceStore.setOverride(applicationContext, songId, newOverride)
                        } else {
                            CustomAudioSourceStore.clearOverride(applicationContext, songId)
                        }
                    }
                    val currentPlayer = session.player
                    val currentItem = currentPlayer.currentMediaItem
                    val currentId = LocalMediaId.parseOnlineSongId(currentItem?.mediaId)
                    if (currentItem != null && currentId == songId) {
                        val idx = currentPlayer.currentMediaItemIndex
                        if (idx >= 0) {
                            consecutiveFailures = 0
                            val rev = sourceReloadRev.incrementAndGet()
                            val reloadedItem = buildReloadedSourceMediaItem(
                                currentItem = currentItem,
                                overrideBvid = newOverride?.bvid,
                                rev = rev
                            )
                            syncAudioOffloadForItem(currentPlayer, reloadedItem)
                            currentPlayer.replaceMediaItem(idx, reloadedItem)
                            currentPlayer.seekTo(idx, 0L)
                            currentPlayer.prepare()
                            currentPlayer.play()
                        }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_UPDATE_LOCAL_COVER) {
                val targetMediaId = args.getString(MediaSessionConstants.EXTRA_LOCAL_MEDIA_ID)?.trim().orEmpty()
                val newArtworkStr = args.getString(MediaSessionConstants.EXTRA_ARTWORK_URI)?.takeIf { it.isNotBlank() }
                if (targetMediaId.isNotEmpty()) {
                    val p = session.player
                    val newUri = newArtworkStr?.let(Uri::parse)
                    for (i in 0 until p.mediaItemCount) {
                        val item = p.getMediaItemAt(i)
                        if (item.mediaId == targetMediaId) {
                            val updatedMeta = item.mediaMetadata.buildUpon()
                                .setArtworkUri(newUri)
                                .build()
                            val updatedItem = item.buildUpon()
                                .setMediaMetadata(updatedMeta)
                                .build()
                            p.replaceMediaItem(i, updatedItem)
                        }
                    }
                    cacheTrackMeta(p.currentMediaItem)
                    updateCustomLayout()
                    pushWidgetUpdate(p)
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }
}
