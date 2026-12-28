package com.rcmiku.music.playback

import android.content.Context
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

    private var statsJob: Job? = null
    private var statsSession: ListeningStatsSession? = null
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

    fun onMediaItemTransition(mediaItem: MediaItem?, hasBiliOverride: (Long) -> Boolean) {
        flushListeningStatsAsync()
        statsSession = mediaItem?.let { buildListeningSession(it, hasBiliOverride) }
    }

    private fun buildListeningSession(
        mediaItem: MediaItem,
        hasBiliOverride: (Long) -> Boolean
    ): ListeningStatsSession {
        val mediaId = mediaItem.mediaId
        val meta = mediaItem.mediaMetadata
        val onlineId = LocalMediaId.parseOnlineSongId(mediaId)
        val sourceType = PlaybackMediaSourceResolver.resolveListeningSourceType(
            mediaId = mediaId,
            hasBiliOverride = onlineId != null && hasBiliOverride(onlineId)
        )
        return ListeningStatsSession(
            mediaId = mediaId,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            coverUrl = meta.artworkUri?.toString().orEmpty(),
            sourceType = sourceType
        )
    }

    fun startStatsTicker(player: Player, hasBiliOverride: (Long) -> Boolean) {
        val item = player.currentMediaItem ?: return
        if (statsSession?.mediaId != item.mediaId) {
            flushListeningStatsAsync()
            statsSession = buildListeningSession(item, hasBiliOverride)
        }
        if (statsJob?.isActive == true) return
        statsJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (!player.isPlaying) break
                val s = statsSession ?: player.currentMediaItem?.let {
                    buildListeningSession(it, hasBiliOverride)
                }?.also { statsSession = it } ?: continue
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
                    savePlaybackSessionAsync(player)
                }
            }
        }
    }

    fun stopStatsTickerAndFlush() {
        statsJob?.cancel()
        statsJob = null
        flushListeningStatsAsync()
    }

    fun flushListeningStatsAsync() {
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
                context = context,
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

    fun cancelAll() {
        statsJob?.cancel()
        statsJob = null
    }
}
