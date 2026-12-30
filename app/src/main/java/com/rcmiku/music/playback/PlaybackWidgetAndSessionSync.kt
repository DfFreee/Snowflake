package com.rcmiku.music.playback

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.LastPlayedTrackRecord
import com.rcmiku.music.data.LocalListeningStatsStore
import com.rcmiku.music.data.PlaylistLastPlayedPolicy
import com.rcmiku.music.data.PlaylistLastPlayedStore
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.widget.SnowflakeWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates desktop widget pushes, session snapshot restore/persistence,
 * playlist last-played markers, and local listening time statistics.
 */
internal class PlaybackWidgetAndSessionSync(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? by lazy {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    // Independent short-lived IO scope so onDestroy's final stats flush is never cancelled by service scope cancellation.
    private val statsPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val statsAccumulator = ListeningDurationAccumulator()

    private var statsJob: Job? = null
    private var sessionSaveTickCounter = 0

    fun restorePlaybackSessionIfEmpty(player: Player): Boolean {
        if (player.mediaItemCount > 0) return false
        val snapshot = PlaybackSessionStore.loadSync(context) ?: return false
        if (snapshot.items.isEmpty()) return false
        val items = with(PlaybackSessionStore) { snapshot.items.map { it.toMediaItem() } }
        val safeIdx = snapshot.currentIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items, safeIdx, snapshot.positionMs.coerceAtLeast(0L))
        player.repeatMode = snapshot.repeatMode
        player.shuffleModeEnabled = snapshot.shuffleModeEnabled
        player.setPlaybackSpeed(snapshot.playbackSpeed.coerceIn(0.5f, 3.0f))
        player.playWhenReady = false
        PlaybackSessionStore.setPendingRestoredProgress(items[safeIdx].mediaId, snapshot.positionMs)
        return true
    }

    fun recordLastPlayedForItem(mediaItem: MediaItem?) {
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
            PlaylistLastPlayedStore.saveRecord(context, record)
        }
    }

    fun savePlaybackSessionAsync(player: Player?) {
        player ?: return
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
            PlaybackSessionStore.save(context, snapshot)
        }
    }

    fun pushWidgetUpdate(
        player: Player,
        favoriteSongIds: List<Long>,
        biliFavoriteBvids: Set<String>
    ) {
        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val mediaId = item?.mediaId
        val biliRef = BiliMediaId.parseRef(mediaId)
        val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
        val showLike = biliRef != null || onlineId != null
        val isLiked = when {
            biliRef != null -> BiliMediaId.favoriteKey(biliRef.bvid, biliRef.cid) in biliFavoriteBvids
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
        val pct = PlaybackMediaSourceResolver.computeProgressPercent(displayPos, displayDur)
        SnowflakeWidgetUpdater.updateAll(
            context = context,
            title = meta?.title?.toString().orEmpty(),
            artist = meta?.artist?.toString().orEmpty(),
            isPlaying = player.isPlaying,
            isLiked = isLiked,
            showLike = showLike,
            artworkUri = meta?.artworkUri?.toString(),
            progressPercent = pct
        )
    }

    private fun isAudible(player: Player): Boolean {
        if (player.volume <= 0f) return false
        val streamVol = runCatching {
            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1
        }.getOrDefault(1)
        return streamVol > 0
    }

    private fun buildTrackMeta(
        mediaItem: MediaItem,
        hasBiliOverride: (Long) -> Boolean
    ): ListeningTrackMeta {
        val mediaId = mediaItem.mediaId
        val meta = mediaItem.mediaMetadata
        val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
        val sourceType = PlaybackMediaSourceResolver.resolveListeningSourceType(
            mediaId = mediaId,
            hasBiliOverride = onlineId != null && hasBiliOverride(onlineId)
        )
        return ListeningTrackMeta(
            mediaId = mediaId,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            coverUrl = meta.artworkUri?.toString().orEmpty(),
            sourceType = sourceType
        )
    }

    fun onMediaItemTransition(
        player: Player?,
        mediaItem: MediaItem?,
        hasBiliOverride: (Long) -> Boolean
    ) {
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val audible = player != null && isAudible(player)
        val nextMeta = mediaItem?.let { buildTrackMeta(it, hasBiliOverride) }
        statsAccumulator.onTrackTransition(
            nowElapsedMs = nowElapsedMs,
            newMeta = nextMeta,
            settlePreviousElapsed = audible && statsAccumulator.isSegmentRunning
        )?.let(::persistFlushPayload)
    }

    fun startStatsTicker(player: Player, hasBiliOverride: (Long) -> Boolean) {
        val item = player.currentMediaItem ?: return
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val meta = buildTrackMeta(item, hasBiliOverride)
        statsAccumulator.update(
            nowElapsedMs = nowElapsedMs,
            isPlaying = player.isPlaying,
            currentMeta = meta,
            isAudible = isAudible(player)
        ).forEach(::persistFlushPayload)

        if (statsJob?.isActive == true) return
        statsJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (!player.isPlaying) break
                val currentItem = player.currentMediaItem
                val currentMeta = currentItem?.let { buildTrackMeta(it, hasBiliOverride) }
                statsAccumulator.update(
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    isPlaying = player.isPlaying,
                    currentMeta = currentMeta,
                    isAudible = isAudible(player)
                ).forEach(::persistFlushPayload)
                sessionSaveTickCounter += 1
                if (sessionSaveTickCounter >= 15) {
                    sessionSaveTickCounter = 0
                    savePlaybackSessionAsync(player)
                }
            }
        }
    }

    fun stopStatsTickerAndFlush(player: Player? = null) {
        statsJob?.cancel()
        statsJob = null
        val audible = player != null && isAudible(player)
        statsAccumulator.pauseAndFlush(
            nowElapsedMs = SystemClock.elapsedRealtime(),
            settleCurrentElapsed = audible && statsAccumulator.isSegmentRunning
        )?.let(::persistFlushPayload)
    }

    private fun persistFlushPayload(payload: ListeningFlushPayload) {
        val dateKey = LocalListeningStatsStore.todayDateKey()
        val nowMs = System.currentTimeMillis()
        statsPersistScope.launch {
            LocalListeningStatsStore.record(
                context = appContext,
                dateKey = dateKey,
                mediaId = payload.mediaId,
                title = payload.title,
                artist = payload.artist,
                coverUrl = payload.coverUrl,
                sourceType = payload.sourceType,
                deltaSec = payload.deltaSec,
                isNewSession = payload.isNewSession,
                nowMs = nowMs
            )
        }
    }

    fun cancelAll() {
        statsJob?.cancel()
        statsJob = null
    }
}
