package com.rcmiku.music.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import com.rcmiku.music.data.BiliSourceOverride
import com.rcmiku.music.data.CustomAudioSourceStore
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.LocalListeningStatsStore
import com.rcmiku.music.extensions.resolveSmartPlaybackUri
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.network.NetworkConnectivityMonitor
import com.rcmiku.ncmapi.api.player.SongLevel
import com.rcmiku.ncmapi.utils.SafeHttpsUrl
import kotlinx.coroutines.runBlocking

internal enum class CustomLayoutKind {
    BILIBILI,
    LOCAL,
    NETEASE
}

/**
 * Pure policy helpers and Media3 routing/caching DataSource builder extracted from
 * PlaybackService with zero behavior change.
 */
@OptIn(UnstableApi::class)
internal object PlaybackMediaSourceResolver {

    fun bilibiliHeaders(): Map<String, String> = mapOf(
        "Referer" to BiliAudioFallbackClient.REFERER,
        "Origin" to BiliAudioFallbackClient.ORIGIN,
        "User-Agent" to BiliAudioFallbackClient.DESKTOP_USER_AGENT
    )

    fun resolveCustomLayoutKind(mediaId: String?): CustomLayoutKind = when {
        BiliMediaId.parseBvid(mediaId) != null -> CustomLayoutKind.BILIBILI
        LocalMediaId.parseOnlineSongId(mediaId) == null -> CustomLayoutKind.LOCAL
        else -> CustomLayoutKind.NETEASE
    }

    fun shouldDisableAudioOffload(mediaId: String?, hasBiliOverride: Boolean): Boolean =
        BiliMediaId.isBili(mediaId) || hasBiliOverride

    fun resolveScrobbleThresholdSeconds(totalSeconds: Int?): Int =
        totalSeconds?.let { if (it < 60) maxOf(5, it / 2) else 30 } ?: 30

    fun computeProgressPercent(displayPosMs: Long, displayDurMs: Long): Int =
        if (displayDurMs > 0L) ((displayPosMs * 100L) / displayDurMs).toInt().coerceIn(0, 100) else 0

    fun resolveListeningSourceType(mediaId: String?, hasBiliOverride: Boolean): String = when {
        LocalMediaId.isLocal(mediaId) -> LocalListeningStatsStore.SOURCE_LOCAL
        BiliMediaId.isBili(mediaId) || hasBiliOverride -> LocalListeningStatsStore.SOURCE_BILIBILI
        else -> LocalListeningStatsStore.SOURCE_NETEASE
    }

    fun computeCacheKey(
        uriScheme: String?,
        uriHost: String?,
        uriPath: String?,
        explicitKey: String?,
        audioQualityValue: String,
        overrideBvid: String?,
        overrideCid: Long? = null
    ): String {
        if (uriScheme.equals(BiliMediaId.URI_SCHEME, ignoreCase = true)) {
            val ref = BiliMediaId.parseUriRef(uriHost, uriPath)
            val bvid = ref?.bvid.orEmpty()
            return BiliMediaId.cacheKey(bvid, ref?.cid)
        }
        if (!explicitKey.isNullOrBlank()) {
            return explicitKey
        }
        val tag = overrideBvid?.takeIf { it.isNotBlank() } ?: "ncm"
        val cidSuffix = if (overrideCid != null && overrideCid > 0L) "#$overrideCid" else ""
        return "${uriPath.orEmpty()}#$audioQualityValue#$tag$cidSuffix#v4"
    }

    fun buildReloadedSourceMediaItem(
        currentItem: MediaItem,
        overrideBvid: String?,
        audioQuality: SongLevel,
        rev: Long,
        overrideCid: Long? = null
    ): MediaItem {
        val rawUri = currentItem.localConfiguration?.uri?.toString()
            ?: currentItem.mediaId
        val newUriStr = SourceReloadUriBuilder.buildReloadedSourceUriString(rawUri, overrideBvid, rev)
        val songKey = currentItem.mediaId.trimStart('/').substringBefore('?')
        val tag = overrideBvid?.trim()?.takeIf { it.isNotEmpty() } ?: "ncm"
        val cidSuffix = if (overrideCid != null && overrideCid > 0L) "#$overrideCid" else ""
        return currentItem.buildUpon()
            .setUri(Uri.parse(newUriStr))
            .setCustomCacheKey("$songKey#${audioQuality.value}#$tag$cidSuffix#v4")
            .build()
    }

    fun buildRoutingDataSourceFactory(
        context: Context,
        audioQualityProvider: () -> SongLevel,
        customSourcesProvider: () -> Map<Long, BiliSourceOverride>,
        metaLookup: (String) -> Triple<String, String, Long>?
    ): DataSource.Factory {
        val resolvingDataSourceFactory = ResolvingDataSource.Factory(
            DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        ) { dataSpec ->
            if (!NetworkConnectivityMonitor.checkOnlineNow(context)) {
                throw PlaybackException(
                    "当前无网络",
                    null,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                )
            }
            if (dataSpec.uri.scheme.equals(BiliMediaId.URI_SCHEME, ignoreCase = true)) {
                val ref = BiliMediaId.parseUriRef(dataSpec.uri.host, dataSpec.uri.path)
                    ?: throw PlaybackException(
                        "B 站音频解析失败",
                        null,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                    )
                val biliUrl = SafeHttpsUrl.upgradeKnownMediaUrl(
                    runBlocking { BiliAudioFallbackClient.resolveAudioUrlByBvid(ref.bvid, ref.cid) }.getOrNull()
                ) ?: throw PlaybackException(
                    "B 站音频解析失败",
                    null,
                    PlaybackException.ERROR_CODE_REMOTE_ERROR
                )
                return@Factory dataSpec.withUri(Uri.parse(biliUrl)).withRequestHeaders(bilibiliHeaders())
            }
            val rawPath = dataSpec.uri.path.orEmpty()
            val songIdStr = rawPath.trimStart('/').substringBefore('?')
            val cleanQuery = SourceReloadUriBuilder.stripSourceReloadParams(dataSpec.uri.query)
            val numericSongId = songIdStr.toLongOrNull()
            val customSources = customSourcesProvider()
            val hasManualBiliOverride = numericSongId != null && customSources.containsKey(numericSongId)
            val cachedMeta = metaLookup(songIdStr)
            val resolvedUri = runBlocking {
                resolveSmartPlaybackUri(
                    context = context,
                    path = rawPath,
                    query = cleanQuery,
                    preferredLevel = audioQualityProvider(),
                    songTitle = cachedMeta?.first.orEmpty(),
                    artistName = cachedMeta?.second.orEmpty(),
                    durationMs = cachedMeta?.third ?: 0L,
                    overrideLookup = { id ->
                        customSources[id] ?: CustomAudioSourceStore.getOverride(context, id)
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
                dataSpec.withUri(safeResolvedUri).withRequestHeaders(bilibiliHeaders())
            } else {
                dataSpec.withUri(safeResolvedUri)
            }
        }

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(AudioCache.get(context))
            .setUpstreamDataSourceFactory(resolvingDataSourceFactory)
            .setCacheKeyFactory { dataSpec ->
                val songId = dataSpec.uri.path.orEmpty().trimStart('/').substringBefore('?').toLongOrNull()
                val override = songId?.let { customSourcesProvider()[it] }
                computeCacheKey(
                    uriScheme = dataSpec.uri.scheme,
                    uriHost = dataSpec.uri.host,
                    uriPath = dataSpec.uri.path,
                    explicitKey = dataSpec.key,
                    audioQualityValue = audioQualityProvider().value,
                    overrideBvid = override?.bvid,
                    overrideCid = override?.cid
                )
            }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val localDataSourceFactory = DefaultDataSource.Factory(context)
        return DataSource.Factory {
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

                override fun getUri(): Uri? = active?.uri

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
    }
}
