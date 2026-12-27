package com.rcmiku.music.extensions

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaMetadata
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.biliAudioFallbackKey
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.data.BiliSourceOverride
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.BiliAudioFallbackClient
import com.rcmiku.music.playback.BiliCandidate
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.BiliVideoPage
import com.rcmiku.music.playback.PlaybackQualityFallbackPolicy
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.toCoverImageUrl
import com.rcmiku.ncmapi.api.UNBLOCK_BASE_URL
import com.rcmiku.ncmapi.utils.SafeHttpsUrl
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.flow.first
import com.rcmiku.ncmapi.model.CloudSong
import com.rcmiku.ncmapi.model.Radio
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.json

private fun Song.encodeUri(): String {
    return buildString {
        append(id)
        append("?fee=")
        append(fee)
        privilege?.let {
            append("&pl=")
            append(it.pl)
            append("&dl=")
            append(it.dl)
            append("&fl=")
            append(it.fl)
            append("&st=")
            append(it.st)
        }
    }
}

fun Song.toMediaItem(
    sourceId: Long = 0L,
    sourceName: String = MediaSessionConstants.SOURCE_LIST
) = MediaItem.Builder()
    .setUri(this.encodeUri())
    .setMediaId(this.id.toString())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setArtist(this.ar.joinToString("/") { it.name })
            .setTitle(this.name)
            .setArtworkUri(this.al.picUrl.toCoverImageUrl(CoverImageSize.DETAIL)?.toUri())
            .setExtras(Bundle().apply {
                putString(
                    "song",
                    json.encodeToString(this@toMediaItem)
                )
                putLong(MediaSessionConstants.EXTRA_SOURCE_ID, sourceId)
                putString(MediaSessionConstants.EXTRA_SOURCE_NAME, sourceName)
                putLong(MediaSessionConstants.EXTRA_DURATION_MS, dt)
                putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, false)
            })
            .build()
    )
    .build()

fun List<Song>.toMediaItemList(
    sourceId: Long = 0L,
    sourceName: String = MediaSessionConstants.SOURCE_LIST
) = this.map { song -> song.toMediaItem(sourceId = sourceId, sourceName = sourceName) }

fun LocalAudioTrack.toMediaItem(
    sourceName: String = MediaSessionConstants.SOURCE_LOCAL
) = MediaItem.Builder()
    .setUri(contentUri)
    .setMediaId(LocalMediaId.fromMediaStoreId(mediaStoreId))
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri?.toUri())
            .setExtras(Bundle().apply {
                putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, true)
                putString(MediaSessionConstants.EXTRA_SOURCE_NAME, sourceName)
                putString(MediaSessionConstants.EXTRA_LOCAL_URI, contentUri)
                putString(MediaSessionConstants.EXTRA_LOCAL_PATH, filePath)
                putString(MediaSessionConstants.EXTRA_LOCAL_FORMAT, format)
                putLong(MediaSessionConstants.EXTRA_DURATION_MS, durationMs)
            })
            .build()
    )
    .build()

fun List<LocalAudioTrack>.toLocalMediaItemList() =
    this.map { it.toMediaItem() }

@AndroidxOptIn(UnstableApi::class)
fun BiliCandidate.toMediaItem(
    sourceName: String = MediaSessionConstants.SOURCE_BILIBILI,
    page: BiliVideoPage? = null,
    totalPages: Int = 1
): MediaItem {
    val cleanBvid = bvid.trim()
    val partCid = page?.cid?.takeIf { it > 0L }
    val safeTotal = if (totalPages > 1) totalPages else if (page != null) 1 else 0
    val displayTitle = when {
        page != null && safeTotal > 1 -> "P${page.page} ${page.part} · $title"
        else -> title
    }
    val effectiveDurationSec = (page?.durationSec ?: durationSec).coerceAtLeast(0)
    return MediaItem.Builder()
        .setUri(BiliMediaId.fromUri(cleanBvid, partCid))
        .setMediaId(BiliMediaId.fromBvidAndCid(cleanBvid, partCid))
        .setCustomCacheKey(BiliMediaId.cacheKey(cleanBvid, partCid))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(displayTitle)
                .setArtist(author)
                .setArtworkUri(coverUrl.takeIf { it.isNotBlank() }?.toUri())
                .setExtras(Bundle().apply {
                    putBoolean(MediaSessionConstants.EXTRA_IS_BILI, true)
                    putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, false)
                    putString(MediaSessionConstants.EXTRA_SOURCE_NAME, sourceName)
                    putString(MediaSessionConstants.EXTRA_BILI_BVID, cleanBvid)
                    putString(MediaSessionConstants.EXTRA_BILI_AUTHOR, author)
                    putString(MediaSessionConstants.EXTRA_BILI_COVER, coverUrl)
                    putLong(MediaSessionConstants.EXTRA_DURATION_MS, effectiveDurationSec * 1000L)
                    if (partCid != null) putLong(MediaSessionConstants.EXTRA_BILI_CID, partCid)
                    if (page != null) {
                        putInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, page.page)
                        putString(MediaSessionConstants.EXTRA_BILI_PART_TITLE, page.part)
                    }
                    if (safeTotal > 0) putInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, safeTotal)
                })
                .build()
        )
        .build()
}

@AndroidxOptIn(UnstableApi::class)
fun BiliFavoriteTrack.toMediaItem(
    sourceName: String = MediaSessionConstants.SOURCE_BILIBILI
): MediaItem {
    val cleanBvid = bvid.trim()
    val partCid = cid?.takeIf { it > 0L }
    return MediaItem.Builder()
        .setUri(BiliMediaId.fromUri(cleanBvid, partCid))
        .setMediaId(BiliMediaId.fromBvidAndCid(cleanBvid, partCid))
        .setCustomCacheKey(BiliMediaId.cacheKey(cleanBvid, partCid))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(author)
                .setArtworkUri(coverUrl.takeIf { it.isNotBlank() }?.toUri())
                .setExtras(Bundle().apply {
                    putBoolean(MediaSessionConstants.EXTRA_IS_BILI, true)
                    putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, false)
                    putString(MediaSessionConstants.EXTRA_SOURCE_NAME, sourceName)
                    putString(MediaSessionConstants.EXTRA_BILI_BVID, cleanBvid)
                    putString(MediaSessionConstants.EXTRA_BILI_AUTHOR, author)
                    putString(MediaSessionConstants.EXTRA_BILI_COVER, coverUrl)
                    putLong(MediaSessionConstants.EXTRA_DURATION_MS, durationSec.coerceAtLeast(0) * 1000L)
                    if (partCid != null) putLong(MediaSessionConstants.EXTRA_BILI_CID, partCid)
                    if (pageIndex > 0) putInt(MediaSessionConstants.EXTRA_BILI_PAGE_INDEX, pageIndex)
                    if (partTitle.isNotBlank()) putString(MediaSessionConstants.EXTRA_BILI_PART_TITLE, partTitle)
                    if (totalPages > 0) putInt(MediaSessionConstants.EXTRA_BILI_TOTAL_PAGES, totalPages)
                })
                .build()
        )
        .build()
}

fun List<BiliCandidate>.toBiliMediaItemList(): List<MediaItem> =
    this.map { it.toMediaItem() }

fun List<BiliFavoriteTrack>.toBiliFavoriteMediaItemList(): List<MediaItem> =
    this.map { it.toMediaItem() }

fun List<CloudSong>.toCloudSongMediaItemList(uid: Long) =
    this.map { cloudSong ->
        MediaItem.Builder()
            .setUri("${cloudSong.simpleSong.id}_$uid")
            .setMediaId(cloudSong.simpleSong.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setArtist(cloudSong.artist)
                    .setTitle(cloudSong.simpleSong.name)
                    .setArtworkUri(
                        cloudSong.simpleSong.al?.picUrl.toCoverImageUrl(CoverImageSize.DETAIL)?.toUri()
                    )
                    .setExtras(Bundle().apply {
                        putString(MediaSessionConstants.EXTRA_SOURCE_NAME, MediaSessionConstants.SOURCE_CLOUD)
                        putLong(MediaSessionConstants.EXTRA_DURATION_MS, cloudSong.simpleSong.dt)
                        putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, false)
                    })
                    .build()
            )
            .build()
    }

fun List<Radio>.toRadioMediaItemList() =
    this.map { radio ->
        MediaItem.Builder()
            .setUri(radio.mainSong.id.toString())
            .setMediaId(radio.mainSong.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setArtist(radio.mainSong.artists.joinToString { it.name })
                    .setTitle(radio.mainSong.name)
                    .setArtworkUri(radio.coverUrl.toCoverImageUrl(CoverImageSize.DETAIL)?.toUri())
                    .setExtras(Bundle().apply {
                        putLong(MediaSessionConstants.EXTRA_SOURCE_ID, radio.id)
                        putString(MediaSessionConstants.EXTRA_SOURCE_NAME, MediaSessionConstants.SOURCE_RADIO)
                        putLong(MediaSessionConstants.EXTRA_DURATION_MS, radio.mainSong.duration)
                        putBoolean(MediaSessionConstants.EXTRA_IS_LOCAL, false)
                    })
                    .build()
            )
            .build()
    }

suspend fun updateMediaItemUri(path: String, query: String?, songLevel: SongLevel): Uri? {
    val songId = if (query != null) "$path?$query" else path
    return SafeHttpsUrl.upgradeKnownMediaUrl(
        PlayerApi.songPlayUrlV1(songId, songLevel = songLevel)
            .getOrNull()?.data?.firstOrNull()?.url
    )?.toUri()
}

/**
 * Full V1.3.0 smart resolution chain:
 * 1) Manual Bilibili override for this songId (CustomAudioSourceStore)
 * 2) Netease official URL walking down quality ladder (HIRES -> LOSSLESS -> EXHIGH -> HIGHER -> STANDARD)
 * 3) Optional self-hosted UNBLOCK_BASE_URL (only when user explicitly configured it)
 * 4) Optional public Bilibili DASH audio-only fallback (when biliAudioFallbackKey is enabled)
 */
suspend fun resolveSmartPlaybackUri(
    context: Context,
    path: String,
    query: String?,
    preferredLevel: SongLevel,
    songTitle: String,
    artistName: String,
    durationMs: Long,
    overrideLookup: (suspend (Long) -> BiliSourceOverride?)? = null,
    onUsedBiliFallback: () -> Unit = {}
): Uri? {
    val songIdRaw = if (query != null) "$path?$query" else path
    val numericId = path.trimStart('/').substringBefore('?').toLongOrNull()

    // 1) Manual Bilibili source override
    if (numericId != null) {
        val override = if (overrideLookup != null) {
            overrideLookup(numericId)
        } else {
            CustomAudioSourceStore.getOverride(context, numericId)
        }
        if (override != null) {
            val overriddenUrl = SafeHttpsUrl.upgradeKnownMediaUrl(
                BiliAudioFallbackClient.resolveAudioUrlByBvid(override.bvid, override.cid).getOrNull()
            )
            if (!overriddenUrl.isNullOrBlank()) {
                return overriddenUrl.toUri()
            }
        }
    }

    // 2) Netease quality degradation ladder (skips 30s trial segments automatically)
    for (level in PlaybackQualityFallbackPolicy.qualityLadder(preferredLevel)) {
        val resp = PlayerApi.songPlayUrlOfficialOnly(songIdRaw, songLevel = level).getOrNull()
        if (PlayerApi.isPlayableFullResponse(resp)) {
            val url = SafeHttpsUrl.upgradeKnownMediaUrl(
                resp?.data?.firstOrNull { !it.url.isNullOrBlank() }?.url
            )
            if (!url.isNullOrBlank()) return url.toUri()
        }
    }

    // 3) User-configured unblock server (strictly skipped when blank)
    if (UNBLOCK_BASE_URL.isNotBlank()) {
        val unblocked = PlayerApi.songPlayUrlUnblockOnly(songIdRaw).getOrNull()
        val url = SafeHttpsUrl.upgradeKnownMediaUrl(
            unblocked?.data?.firstOrNull { !it.url.isNullOrBlank() }?.url
        )
        if (!url.isNullOrBlank()) return url.toUri()
    }

    // 4) Optional public Bilibili DASH audio-only fallback
    val biliEnabled = context.dataStore.data.first()[biliAudioFallbackKey] ?: false
    if (biliEnabled && songTitle.isNotBlank()) {
        val biliUrl = SafeHttpsUrl.upgradeKnownMediaUrl(
            BiliAudioFallbackClient.resolveBestAudio(
                songTitle = songTitle,
                artistName = artistName,
                targetDurationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
            ).getOrNull()?.second
        )
        if (!biliUrl.isNullOrBlank()) {
            onUsedBiliFallback()
            return biliUrl.toUri()
        }
    }

    return null
}
