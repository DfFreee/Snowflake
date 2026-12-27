package com.rcmiku.music.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.data.BiliSourceOverride
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.LibraryRefreshBus
import com.rcmiku.music.extensions.removeSongAndAdvance
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.reportLikeFailure
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.player.SongLevel
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Encapsulates NetEase play-record scrobbling, like/dislike actions, and custom
 * MediaSession command handling extracted from PlaybackService with zero behavior change.
 */
internal class PlaybackScrobbleAndCommandHelper(
    private val context: Context,
    private val scope: CoroutineScope,
    private val userIdProvider: () -> Long,
    private val audioQualityProvider: () -> SongLevel,
    private val customSourcesRef: AtomicReference<Map<Long, BiliSourceOverride>>,
    private val sourceReloadRev: AtomicLong,
    private val onUpdateCustomLayout: () -> Unit,
    private val onCacheTrackMeta: (MediaItem?) -> Unit,
    private val onPushWidgetUpdate: (Player) -> Unit,
    private val onSyncAudioOffload: (Player, MediaItem?) -> Unit,
    private val onResetConsecutiveFailures: () -> Unit
) {
    private data class ScrobbleState(
        val mediaId: String,
        val mediaItemIndex: Int,
        var playedSeconds: Int = 0,
        var reported: Boolean = false
    )

    private var scrobbleJob: Job? = null
    private var scrobbleState: ScrobbleState? = null

    fun resetScrobble(player: Player) {
        scrobbleState = player.currentMediaItem?.let {
            ScrobbleState(it.mediaId, player.currentMediaItemIndex)
        }
    }

    fun startScrobbleTicker(player: Player) {
        val mediaItem = player.currentMediaItem ?: return
        if (!CookieProvider.isLoggedIn() || mediaItem.mediaId.toLongOrNull() == null) return
        val cur = scrobbleState
        if (cur?.mediaId == mediaItem.mediaId && cur.mediaItemIndex == player.currentMediaItemIndex && cur.reported) return
        if (scrobbleJob?.isActive == true) return
        scrobbleJob = scope.launch {
            while (isActive) {
                delay(1000L)
                tickScrobble(player)
            }
        }
    }

    fun stopScrobbleTicker() {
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
        val cur = scrobbleState
            ?.takeIf { it.mediaId == mediaItem.mediaId && it.mediaItemIndex == player.currentMediaItemIndex }
            ?: ScrobbleState(mediaItem.mediaId, player.currentMediaItemIndex).also { scrobbleState = it }
        if (cur.reported) {
            stopScrobbleTicker()
            return
        }
        cur.playedSeconds += 1
        val totalSeconds = (
            player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                ?: mediaItem.mediaMetadata.extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS)?.takeIf { it > 0 }
            )?.div(1000L)?.toInt()
        if (cur.playedSeconds >= PlaybackMediaSourceResolver.resolveScrobbleThresholdSeconds(totalSeconds)) {
            cur.reported = true
            val meta = mediaItem.mediaMetadata
            val quality = audioQualityProvider()
            val reported = totalSeconds?.let { minOf(cur.playedSeconds, it) } ?: cur.playedSeconds
            scope.launch(Dispatchers.IO) {
                AccountApi.scrobble(
                    songId = songId,
                    time = reported,
                    total = totalSeconds,
                    sourceId = meta.extras?.getLong(MediaSessionConstants.EXTRA_SOURCE_ID)?.takeIf { it > 0 },
                    sourceName = meta.extras?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME)?.takeIf { it.isNotBlank() },
                    songName = meta.title?.toString(),
                    artistName = meta.artist?.toString(),
                    songLevel = quality
                )
            }
            stopScrobbleTicker()
        }
    }

    fun toggleLike(like: Boolean, songId: Long) {
        val uid = userIdProvider()
        scope.launch {
            AccountApi.songLike(like, songId, uid).onSuccess {
                if (like) FavoriteSongIdsUtil.addSongId(context, songId)
                else FavoriteSongIdsUtil.removeSongId(context, songId)
                LibraryRefreshBus.notifyChanged()
            }.onFailure { reportLikeFailure(context, like, songId, uid, it) }
        }
    }

    fun toggleBiliLike(currentItem: MediaItem, bvid: String) {
        val meta = currentItem.mediaMetadata
        val extras = meta.extras
        val cid = extras?.getLong(MediaSessionConstants.EXTRA_BILI_CID)?.takeIf { it > 0L }
            ?: BiliMediaId.parseCid(currentItem.mediaId)
        val pageIndex = extras?.getInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, 0) ?: 0
        val partTitle = extras?.getString(MediaSessionConstants.EXTRA_BILI_PART_TITLE).orEmpty()
        val totalPages = extras?.getInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, 0) ?: 0
        val track = BiliFavoriteTrack(
            bvid = bvid,
            title = meta.title?.toString().orEmpty(),
            author = extras?.getString(MediaSessionConstants.EXTRA_BILI_AUTHOR)
                ?: meta.artist?.toString().orEmpty(),
            coverUrl = extras?.getString(MediaSessionConstants.EXTRA_BILI_COVER)
                ?: meta.artworkUri?.toString().orEmpty(),
            durationSec = ((extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L) / 1000L)
                .toInt().coerceAtLeast(0),
            cid = cid,
            pageIndex = pageIndex,
            partTitle = partTitle,
            totalPages = totalPages
        )
        scope.launch {
            val liked = BiliFavoriteStore.toggle(context, track)
            DislikeFeedbackBus.showMessage(if (liked) "已收藏至我喜欢的音乐（B站源）" else "已取消收藏")
        }
    }

    fun handleCustomCommand(
        action: String,
        args: Bundle,
        player: Player,
        favoriteSongIds: List<Long>
    ): Boolean {
        when (action) {
            MediaSessionConstants.ACTION_TOGGLE_SHUFFLE -> {
                player.shuffleModeEnabled = !player.shuffleModeEnabled
                onUpdateCustomLayout()
                return true
            }
            MediaSessionConstants.ACTION_TOGGLE_LIKE -> {
                val item = player.currentMediaItem
                val bvid = BiliMediaId.parseBvid(item?.mediaId)
                if (item != null && bvid != null) toggleBiliLike(item, bvid)
                else LocalMediaId.parseOnlineSongId(item?.mediaId)?.let { toggleLike(it !in favoriteSongIds, it) }
                return true
            }
            MediaSessionConstants.ACTION_DISLIKE_TRACK -> {
                val item = player.currentMediaItem
                val onlineId = LocalMediaId.parseOnlineSongId(item?.mediaId)
                if (item != null && onlineId != null) {
                    val meta = item.mediaMetadata
                    val song = meta.extras?.getString("song")
                        ?.let { runCatching { json.decodeFromString<Song>(it) }.getOrNull() }
                        ?: Song(
                            id = onlineId,
                            name = meta.title?.toString().orEmpty(),
                            ar = meta.artist?.toString()?.takeIf { it.isNotBlank() }
                                ?.let { listOf(Artist(name = it)) }.orEmpty()
                        )
                    val isIntel = IntelligenceModeState.active.value
                    scope.launch { DislikedTrackRepository.dislikeSong(context, song, isIntel) }
                    player.removeSongAndAdvance(item.mediaId)
                    onUpdateCustomLayout()
                }
                return true
            }
            MediaSessionConstants.ACTION_APPLY_AUDIO_SOURCE -> {
                val songId = args.getLong(MediaSessionConstants.EXTRA_SONG_ID, 0L)
                if (songId > 0L) {
                    val bvid = args.getString(MediaSessionConstants.EXTRA_BILI_BVID)?.trim()
                    val updatedMap = customSourcesRef.get().toMutableMap()
                    val newOverride = if (!bvid.isNullOrBlank()) {
                        val cid = args.getLong(MediaSessionConstants.EXTRA_BILI_CID, 0L).takeIf { it > 0L }
                        BiliSourceOverride(
                            bvid = bvid,
                            title = args.getString(MediaSessionConstants.EXTRA_BILI_TITLE).orEmpty(),
                            author = args.getString(MediaSessionConstants.EXTRA_BILI_AUTHOR).orEmpty(),
                            durationSec = args.getInt(MediaSessionConstants.EXTRA_BILI_DURATION_SEC, 0),
                            cid = cid,
                            pageIndex = args.getInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, 0),
                            partTitle = args.getString(MediaSessionConstants.EXTRA_BILI_PART_TITLE).orEmpty(),
                            totalPages = args.getInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, 0)
                        ).also { updatedMap[songId] = it }
                    } else {
                        updatedMap.remove(songId)
                        null
                    }
                    customSourcesRef.set(updatedMap)
                    scope.launch {
                        if (newOverride != null) CustomAudioSourceStore.setOverride(context, songId, newOverride)
                        else CustomAudioSourceStore.clearOverride(context, songId)
                    }
                    val cur = player.currentMediaItem
                    if (cur != null && LocalMediaId.parseOnlineSongId(cur.mediaId) == songId && player.currentMediaItemIndex >= 0) {
                        onResetConsecutiveFailures()
                        val reloaded = PlaybackMediaSourceResolver.buildReloadedSourceMediaItem(
                            cur,
                            newOverride?.bvid,
                            audioQualityProvider(),
                            sourceReloadRev.incrementAndGet(),
                            overrideCid = newOverride?.cid
                        )
                        onSyncAudioOffload(player, reloaded)
                        player.replaceMediaItem(player.currentMediaItemIndex, reloaded)
                        player.seekTo(player.currentMediaItemIndex, 0L)
                        player.prepare()
                        player.play()
                    }
                }
                return true
            }
            MediaSessionConstants.ACTION_UPDATE_LOCAL_COVER -> {
                val targetId = args.getString(MediaSessionConstants.EXTRA_LOCAL_MEDIA_ID)?.trim().orEmpty()
                val newUri = args.getString(MediaSessionConstants.EXTRA_ARTWORK_URI)?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                if (targetId.isNotEmpty()) {
                    for (i in 0 until player.mediaItemCount) {
                        val item = player.getMediaItemAt(i)
                        if (item.mediaId == targetId) {
                            player.replaceMediaItem(
                                i,
                                item.buildUpon()
                                    .setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(newUri).build())
                                    .build()
                            )
                        }
                    }
                    onCacheTrackMeta(player.currentMediaItem)
                    onUpdateCustomLayout()
                    onPushWidgetUpdate(player)
                }
                return true
            }
            else -> return false
        }
    }

    @AndroidxOptIn(UnstableApi::class)
    fun syncAudioOffload(player: Player, mediaItem: MediaItem?) {
        val onlineId = LocalMediaId.parseOnlineSongId(mediaItem?.mediaId)
        val disable = PlaybackMediaSourceResolver.shouldDisableAudioOffload(
            mediaId = mediaItem?.mediaId,
            hasBiliOverride = onlineId != null && customSourcesRef.get().containsKey(onlineId)
        )
        val targetMode = if (disable) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        }
        val params = player.trackSelectionParameters
        if (params.audioOffloadPreferences.audioOffloadMode != targetMode) {
            player.trackSelectionParameters = params.buildUpon()
                .setAudioOffloadPreferences(
                    TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(targetMode)
                        .setIsGaplessSupportRequired(false)
                        .build()
                ).build()
        }
    }

    fun cancelAll() {
        stopScrobbleTicker()
    }
}
