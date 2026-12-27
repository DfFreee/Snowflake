package com.rcmiku.music.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.local.LocalMediaId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SavedQueueItem(
    val mediaId: String,
    val uri: String,
    val title: String = "",
    val artist: String = "",
    val albumTitle: String = "",
    val artworkUri: String = "",
    val durationMs: Long = 0L,
    val sourceId: Long = 0L,
    val sourceName: String = "",
    val isLocal: Boolean = false,
    val isBili: Boolean = false,
    val biliBvid: String = "",
    val biliAuthor: String = "",
    val biliCover: String = "",
    val biliCid: Long = 0L,
    val biliPageIndex: Int = 0,
    val biliPartTitle: String = "",
    val biliTotalPages: Int = 0,
    val localPath: String = "",
    val localFormat: String = "",
    val songJson: String = ""
)

@Serializable
data class PlaybackSessionSnapshot(
    val items: List<SavedQueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val shuffleModeEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val savedAtMs: Long = 0L
)

/**
 * Lightweight local playback queue & progress snapshot persisted to app-private JSON
 * so killing the app restores the exact queue and timestamp PAUSED (never auto-plays).
 */
object PlaybackSessionStore {

    const val MAX_SAVED_ITEMS = 200
    private const val FILE_NAME = "playback_session_v1.json"

    private val _pendingRestoredProgress = MutableStateFlow<Pair<String, Long>?>(null)
    val pendingRestoredProgress: StateFlow<Pair<String, Long>?> =
        _pendingRestoredProgress.asStateFlow()

    fun setPendingRestoredProgress(mediaId: String?, positionMs: Long) {
        if (mediaId.isNullOrBlank() || positionMs <= 0L) {
            _pendingRestoredProgress.value = null
        } else {
            _pendingRestoredProgress.value = mediaId to positionMs
        }
    }

    fun clearPendingRestoredProgress() {
        _pendingRestoredProgress.value = null
    }

    /**
     * Pure display helper ensuring restored paused queues show accurate duration & progress
     * on frame 0 (even while ExoPlayer is STATE_IDLE with duration == TIME_UNSET).
     */
    fun resolveDisplayPlaybackProgress(
        currentMediaId: String?,
        currentPositionMs: Long,
        playerDurationMs: Long,
        metadataDurationMs: Long,
        restoredProgress: Pair<String, Long>?
    ): Pair<Long, Long> {
        val resolvedDuration = if (playerDurationMs > 0L) {
            playerDurationMs
        } else {
            metadataDurationMs.coerceAtLeast(0L)
        }
        val restoredForCurrent = if (
            restoredProgress != null &&
            !currentMediaId.isNullOrBlank() &&
            restoredProgress.first == currentMediaId
        ) {
            restoredProgress.second.coerceAtLeast(0L)
        } else 0L
        val rawPos = if (currentPositionMs > 0L) currentPositionMs else restoredForCurrent
        val resolvedPos = if (resolvedDuration > 0L) {
            rawPos.coerceIn(0L, resolvedDuration)
        } else {
            rawPos.coerceAtLeast(0L)
        }
        return resolvedPos to resolvedDuration
    }

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun normalizeSnapshot(snapshot: PlaybackSessionSnapshot): PlaybackSessionSnapshot {
        val capped = snapshot.items.take(MAX_SAVED_ITEMS)
        val safeIdx = if (capped.isEmpty()) 0 else snapshot.currentIndex.coerceIn(0, capped.lastIndex)
        val safePos = snapshot.positionMs.coerceAtLeast(0L)
        val safeSpeed = snapshot.playbackSpeed.coerceIn(0.5f, 3.0f)
        return snapshot.copy(
            items = capped,
            currentIndex = safeIdx,
            positionMs = safePos,
            repeatMode = PlaybackOrderPolicy.normalizeLegacyRepeatMode(snapshot.repeatMode),
            playbackSpeed = safeSpeed
        )
    }

    fun encode(snapshot: PlaybackSessionSnapshot): String =
        jsonParser.encodeToString(normalizeSnapshot(snapshot))

    fun decode(raw: String?): PlaybackSessionSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            normalizeSnapshot(jsonParser.decodeFromString<PlaybackSessionSnapshot>(raw))
        }.getOrNull()
    }

    fun snapshotFromMediaItems(
        items: List<MediaItem>,
        currentIndex: Int,
        positionMs: Long,
        repeatMode: Int,
        shuffleModeEnabled: Boolean,
        playbackSpeed: Float,
        savedAtMs: Long = System.currentTimeMillis()
    ): PlaybackSessionSnapshot {
        val savedItems = items.take(MAX_SAVED_ITEMS).map { item ->
            val meta = item.mediaMetadata
            val extras = meta.extras
            SavedQueueItem(
                mediaId = item.mediaId,
                uri = item.localConfiguration?.uri?.toString().orEmpty(),
                title = meta.title?.toString().orEmpty(),
                artist = meta.artist?.toString().orEmpty(),
                albumTitle = meta.albumTitle?.toString().orEmpty(),
                artworkUri = meta.artworkUri?.toString().orEmpty(),
                durationMs = extras?.getLong(MediaSessionConstants.EXTRA_DURATION_MS) ?: 0L,
                sourceId = extras?.getLong(MediaSessionConstants.EXTRA_SOURCE_ID) ?: 0L,
                sourceName = extras?.getString(MediaSessionConstants.EXTRA_SOURCE_NAME).orEmpty(),
                isLocal = LocalMediaId.isLocal(item.mediaId) ||
                    (extras?.getBoolean(MediaSessionConstants.EXTRA_IS_LOCAL) == true),
                isBili = BiliMediaId.isBili(item.mediaId) ||
                    (extras?.getBoolean(MediaSessionConstants.EXTRA_IS_BILI) == true),
                biliBvid = extras?.getString(MediaSessionConstants.EXTRA_BILI_BVID)
                    ?: BiliMediaId.parseBvid(item.mediaId).orEmpty(),
                biliAuthor = extras?.getString(MediaSessionConstants.EXTRA_BILI_AUTHOR).orEmpty(),
                biliCover = extras?.getString(MediaSessionConstants.EXTRA_BILI_COVER).orEmpty(),
                biliCid = extras?.getLong(MediaSessionConstants.EXTRA_BILI_CID, 0L)
                    ?.takeIf { it > 0L } ?: (BiliMediaId.parseCid(item.mediaId) ?: 0L),
                biliPageIndex = extras?.getInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, 0) ?: 0,
                biliPartTitle = extras?.getString(MediaSessionConstants.EXTRA_BILI_PART_TITLE).orEmpty(),
                biliTotalPages = extras?.getInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, 0) ?: 0,
                localPath = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_PATH).orEmpty(),
                localFormat = extras?.getString(MediaSessionConstants.EXTRA_LOCAL_FORMAT).orEmpty(),
                songJson = extras?.getString("song").orEmpty()
            )
        }
        return normalizeSnapshot(
            PlaybackSessionSnapshot(
                items = savedItems,
                currentIndex = currentIndex,
                positionMs = positionMs,
                repeatMode = repeatMode,
                shuffleModeEnabled = shuffleModeEnabled,
                playbackSpeed = playbackSpeed,
                savedAtMs = savedAtMs
            )
        )
    }

    @AndroidxOptIn(UnstableApi::class)
    fun SavedQueueItem.toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            if (sourceId > 0L) putLong(MediaSessionConstants.EXTRA_SOURCE_ID, sourceId)
            if (sourceName.isNotBlank()) putString(MediaSessionConstants.EXTRA_SOURCE_NAME, sourceName)
            if (durationMs > 0L) putLong(MediaSessionConstants.EXTRA_DURATION_MS, durationMs)
            putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, isLocal)
            putBoolean(MediaSessionConstants.EXTRA_IS_BILI, isBili)
            if (biliBvid.isNotBlank()) putString(MediaSessionConstants.EXTRA_BILI_BVID, biliBvid)
            if (biliAuthor.isNotBlank()) putString(MediaSessionConstants.EXTRA_BILI_AUTHOR, biliAuthor)
            if (biliCover.isNotBlank()) putString(MediaSessionConstants.EXTRA_BILI_COVER, biliCover)
            if (biliCid > 0L) putLong(MediaSessionConstants.EXTRA_BILI_CID, biliCid)
            if (biliPageIndex > 0) putInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, biliPageIndex)
            if (biliPartTitle.isNotBlank()) putString(MediaSessionConstants.EXTRA_BILI_PART_TITLE, biliPartTitle)
            if (biliTotalPages > 0) putInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, biliTotalPages)
            if (localPath.isNotBlank()) putString(MediaSessionConstants.EXTRA_LOCAL_PATH, localPath)
            if (localFormat.isNotBlank()) putString(MediaSessionConstants.EXTRA_LOCAL_FORMAT, localFormat)
            if (isLocal && uri.isNotBlank()) putString(MediaSessionConstants.EXTRA_LOCAL_URI, uri)
            if (songJson.isNotBlank()) putString("song", songJson)
        }
        val builder = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(if (uri.isNotBlank()) Uri.parse(uri) else Uri.parse(mediaId))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(albumTitle.takeIf { it.isNotBlank() })
                    .setArtworkUri(artworkUri.takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .setExtras(extras)
                    .build()
            )
        if (isBili && biliBvid.isNotBlank()) {
            builder.setCustomCacheKey("bili#${biliBvid.trim().lowercase()}#v4")
        }
        return builder.build()
    }

    private fun sessionFile(context: Context): File = File(context.filesDir, FILE_NAME)

    suspend fun save(context: Context, snapshot: PlaybackSessionSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            val file = sessionFile(context)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(encode(snapshot), Charsets.UTF_8)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    fun loadSync(context: Context): PlaybackSessionSnapshot? = runCatching {
        val file = sessionFile(context)
        if (!file.isFile) return null
        decode(file.readText(Charsets.UTF_8))
    }.getOrNull()
}
