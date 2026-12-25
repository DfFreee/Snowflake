package com.rcmiku.music.playback

import android.content.Context
import android.os.Handler
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.CustomLyricBindingStore
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.local.LocalAudioScanner
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.utils.ActiveLyricProgress
import com.rcmiku.music.utils.BiliLyricMatcher
import com.rcmiku.music.utils.ParsedLyrics
import com.rcmiku.music.utils.YrcParser
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.search.SearchApi
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.ncmapi.model.LyricContent
import com.rcmiku.ncmapi.model.LyricResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates lyric fetching, per-track offset sync, and pushing active lyric lines
 * to FloatingLyricOverlayController and SystemLyricBridge.
 */
internal class PlaybackLyricCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val mainHandler: Handler,
    private val playerProvider: () -> Player?
) {
    private var lyricSyncJob: Job? = null
    private var lyricFetchJob: Job? = null
    private var currentParsedLyrics: ParsedLyrics = ParsedLyrics.Empty
    @Volatile
    var currentLyricMediaId: String? = null
        private set
    private var lyricOffsetsMap: Map<String, Long> = emptyMap()
    private val systemLyricPushEnabled = AtomicBoolean(false)
    private val floatingLyricEnabled = AtomicBoolean(false)

    fun setSystemLyricPushEnabled(enabled: Boolean) {
        systemLyricPushEnabled.set(enabled)
        if (!enabled) {
            SystemLyricBridge.clearLyric(context)
        }
    }

    fun setFloatingLyricEnabled(enabled: Boolean) {
        floatingLyricEnabled.set(enabled)
        if (enabled) {
            playerProvider()?.currentMediaItem?.let(::loadLyricsForOverlay)
        }
    }

    fun updateOffsets(offsets: Map<String, Long>) {
        lyricOffsetsMap = offsets
        mainHandler.post {
            playerProvider()?.let(::pushCurrentLyricToOverlaysNow)
        }
    }

    fun reloadIfCurrent(mediaId: String) {
        mainHandler.post {
            playerProvider()?.currentMediaItem?.let { item ->
                if (item.mediaId == mediaId) {
                    loadLyricsForOverlay(item)
                }
            }
        }
    }

    fun loadLyricsForOverlay(mediaItem: MediaItem?) {
        lyricFetchJob?.cancel()
        currentParsedLyrics = ParsedLyrics.Empty
        currentLyricMediaId = mediaItem?.mediaId
        if (mediaItem == null) {
            FloatingLyricOverlayController.updateLyricProgress(
                progress = ActiveLyricProgress(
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
            val binding = CustomLyricBindingStore.get(context, mediaId)
            val resp: LyricResponse? = when {
                binding?.customLrcText != null ->
                    LyricResponse(lrc = LyricContent(lyric = binding.customLrcText))
                binding?.neteaseSongId != null ->
                    PlayerApi.lyricV1(binding.neteaseSongId).getOrNull()
                        ?: PlayerApi.songLyric(binding.neteaseSongId).getOrNull()
                LocalMediaId.isLocal(mediaId) -> {
                    val localText = LocalAudioScanner.loadLocalLyric(
                        context = context,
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
                    playerProvider()?.let(::pushCurrentLyricToOverlaysNow)
                }
            }
        }
    }

    fun pushCurrentLyricToOverlaysNow(player: Player) {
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
                context = context,
                enabled = true,
                lyricText = active.primaryText,
                isPlaying = true
            )
        }
    }

    fun startSyncTicker(player: Player) {
        if (lyricSyncJob?.isActive == true) return
        lyricSyncJob = scope.launch {
            while (isActive) {
                delay(if (floatingLyricEnabled.get()) 80L else 250L)
                if (!player.isPlaying) break
                pushCurrentLyricToOverlaysNow(player)
            }
        }
    }

    fun stopSyncTickerAndClearSystemLyric() {
        lyricSyncJob?.cancel()
        lyricSyncJob = null
        SystemLyricBridge.publishLyricLine(
            context = context,
            enabled = systemLyricPushEnabled.get(),
            lyricText = "",
            isPlaying = false
        )
    }

    fun cancelAll() {
        lyricSyncJob?.cancel()
        lyricSyncJob = null
        lyricFetchJob?.cancel()
        lyricFetchJob = null
    }
}
