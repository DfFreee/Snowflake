package com.rcmiku.music.playback

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.local.LocalMediaId
import java.io.File
import java.util.Locale

data class RawAudioFormatSnapshot(
    val mediaId: String,
    val sampleMimeType: String? = null,
    val codecs: String? = null,
    val containerMimeType: String? = null,
    val sampleRateHz: Int = Format.NO_VALUE,
    val averageBitrateBps: Int = Format.NO_VALUE,
    val peakBitrateBps: Int = Format.NO_VALUE,
    val bitrateBps: Int = Format.NO_VALUE,
    val channelCount: Int = Format.NO_VALUE,
    val pcmEncoding: Int = Format.NO_VALUE
)

data class LocalAudioMetadataFallback(
    val mediaId: String,
    val bitrateBps: Int? = null,
    val sampleRateHz: Int? = null,
    val mimeType: String? = null,
    val durationMs: Long? = null
)

data class AudioTrackInfo(
    val mediaId: String,
    val title: String,
    val artist: String,
    val sourceLabel: String,
    val durationLabel: String,
    val codecLabel: String,
    val sampleRateLabel: String,
    val bitrateLabel: String,
    val channelLabel: String,
    val bitDepthLabel: String?
)

/**
 * Pure resolver mapping Media3 selected audio track [Format] (and optional local metadata fallback)
 * into honest, human-readable song technical info without extra network requests or stale cross-track state.
 */
object AudioTrackInfoResolver {

    const val UNKNOWN = "未知"

    @OptIn(UnstableApi::class)
    fun extractSelectedAudioFormat(mediaId: String, tracks: Tracks?): RawAudioFormatSnapshot? {
        if (tracks == null) return null
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO || !group.isSelected) continue
            for (index in 0 until group.length) {
                if (group.isTrackSelected(index)) {
                    val format = group.getTrackFormat(index)
                    return RawAudioFormatSnapshot(
                        mediaId = mediaId,
                        sampleMimeType = format.sampleMimeType,
                        codecs = format.codecs,
                        containerMimeType = format.containerMimeType,
                        sampleRateHz = format.sampleRate,
                        averageBitrateBps = format.averageBitrate,
                        peakBitrateBps = format.peakBitrate,
                        bitrateBps = format.bitrate,
                        channelCount = format.channelCount,
                        pcmEncoding = format.pcmEncoding
                    )
                }
            }
        }
        return null
    }

    fun resolve(
        mediaId: String,
        title: String,
        artist: String,
        sourceName: String?,
        hasBiliOverride: Boolean,
        durationMs: Long,
        format: RawAudioFormatSnapshot?,
        localFormatHint: String? = null,
        localFallback: LocalAudioMetadataFallback? = null
    ): AudioTrackInfo {
        // Strictly ignore snapshots belonging to a previous track to prevent stale info leaks.
        val matchingFormat = format?.takeIf { it.mediaId == mediaId }
        val matchingFallback = localFallback?.takeIf { it.mediaId == mediaId }

        val effectiveSampleRate = when {
            matchingFormat != null && matchingFormat.sampleRateHz > 0 -> matchingFormat.sampleRateHz
            matchingFallback?.sampleRateHz != null && matchingFallback.sampleRateHz > 0 -> matchingFallback.sampleRateHz
            else -> Format.NO_VALUE
        }
        val effectiveDurationMs = when {
            durationMs > 0L -> durationMs
            matchingFallback?.durationMs != null && matchingFallback.durationMs > 0L -> matchingFallback.durationMs
            else -> 0L
        }
        val bitrateLabel = resolveBitrateLabel(matchingFormat, matchingFallback)
        val codecLabel = formatCodecLabel(
            sampleMimeType = matchingFormat?.sampleMimeType ?: matchingFallback?.mimeType,
            codecs = matchingFormat?.codecs,
            containerMimeType = matchingFormat?.containerMimeType,
            fallbackHint = localFormatHint
        )

        return AudioTrackInfo(
            mediaId = mediaId,
            title = title.ifBlank { UNKNOWN },
            artist = artist.ifBlank { UNKNOWN },
            sourceLabel = resolveSourceLabel(
                mediaId = mediaId,
                sourceName = sourceName,
                hasBiliOverride = hasBiliOverride
            ),
            durationLabel = formatDurationMs(effectiveDurationMs),
            codecLabel = codecLabel,
            sampleRateLabel = formatSampleRateHz(effectiveSampleRate),
            bitrateLabel = bitrateLabel,
            channelLabel = formatChannelCount(matchingFormat?.channelCount ?: Format.NO_VALUE),
            bitDepthLabel = formatBitDepth(matchingFormat?.pcmEncoding ?: Format.NO_VALUE)
        )
    }

    fun resolveSourceLabel(
        mediaId: String?,
        sourceName: String?,
        hasBiliOverride: Boolean
    ): String {
        return when {
            LocalMediaId.isLocal(mediaId) -> "本地音乐"
            BiliMediaId.isBili(mediaId) || hasBiliOverride -> "B 站音源"
            sourceName == MediaSessionConstants.SOURCE_CLOUD -> "云盘"
            sourceName == MediaSessionConstants.SOURCE_RADIO -> "播客"
            else -> "网易云"
        }
    }

    fun formatCodecLabel(
        sampleMimeType: String?,
        codecs: String?,
        containerMimeType: String? = null,
        fallbackHint: String? = null
    ): String {
        val sample = sampleMimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val codec = codecs?.trim()?.lowercase(Locale.US).orEmpty()
        val container = containerMimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val hint = fallbackHint?.trim()?.lowercase(Locale.US).orEmpty()

        mapMimeOrCodec(sample, codec)?.let { return it }
        mapMimeOrCodec(container, codec)?.let { return it }
        if (codec.isNotEmpty()) {
            mapCodecToken(codec)?.let { return it }
        }
        if (hint.isNotEmpty()) {
            mapMimeOrCodec(hint, hint)?.let { return it }
            mapCodecToken(hint)?.let { return it }
        }
        return UNKNOWN
    }

    private fun mapMimeOrCodec(mime: String, codec: String): String? {
        if (mime.isEmpty()) return null
        return when {
            mime.contains("flac") -> "FLAC"
            mime == "audio/mpeg" || mime == "audio/mp3" || mime == "mp3" -> "MP3"
            mime == "audio/mp4a-latm" || mime == "audio/aac" || mime == "audio/aacp" || mime == "aac" -> "AAC"
            mime.contains("opus") -> "Opus"
            mime.contains("vorbis") || mime == "audio/ogg" || mime == "ogg" -> "OGG"
            mime.contains("alac") -> "ALAC"
            mime == "audio/raw" || mime == "audio/wav" || mime == "audio/x-wav" || mime == "audio/vnd.wave" || mime == "wav" -> "WAV"
            mime.contains("eac3") || mime.contains("ec-3") -> "E-AC3"
            mime.contains("ac3") -> "AC3"
            mime.contains("wma") -> "WMA"
            mime == "audio/mp4" || mime == "audio/x-m4a" || mime == "m4a" -> mapCodecToken(codec) ?: "M4A"
            mime.contains("webm") -> mapCodecToken(codec) ?: "WebM"
            else -> null
        }
    }

    private fun mapCodecToken(codec: String): String? {
        return when {
            codec.contains("flac") -> "FLAC"
            codec.contains("alac") -> "ALAC"
            codec.contains("opus") -> "Opus"
            codec.contains("vorbis") -> "OGG"
            codec.contains("mp4a") || codec.contains("aac") -> "AAC"
            codec.contains("mp3") || codec.contains("mp4a.40.34") -> "MP3"
            codec.contains("pcm") || codec.contains("wav") -> "WAV"
            else -> null
        }
    }

    fun formatSampleRateHz(sampleRateHz: Int): String {
        if (sampleRateHz <= 0) return UNKNOWN
        if (sampleRateHz % 1000 == 0) {
            return "${sampleRateHz / 1000} kHz"
        }
        val formatted = String.format(Locale.US, "%.3f", sampleRateHz / 1000.0)
            .trimEnd('0')
            .trimEnd('.')
        return "$formatted kHz"
    }

    private fun resolveBitrateLabel(
        format: RawAudioFormatSnapshot?,
        fallback: LocalAudioMetadataFallback?
    ): String {
        if (format != null) {
            val formatted = formatBitrate(
                averageBitrateBps = format.averageBitrateBps,
                peakBitrateBps = format.peakBitrateBps,
                bitrateBps = format.bitrateBps
            )
            if (formatted != UNKNOWN) return formatted
        }
        val fallbackBps = fallback?.bitrateBps ?: return UNKNOWN
        val kbps = bpsToRoundedKbps(fallbackBps) ?: return UNKNOWN
        return "约 $kbps kbps（参考）"
    }

    fun formatBitrate(
        averageBitrateBps: Int,
        peakBitrateBps: Int,
        bitrateBps: Int
    ): String {
        bpsToRoundedKbps(averageBitrateBps)?.let { return "$it kbps（平均）" }
        bpsToRoundedKbps(peakBitrateBps)?.let { return "约 $it kbps（参考）" }
        bpsToRoundedKbps(bitrateBps)?.let { return "约 $it kbps（参考）" }
        return UNKNOWN
    }

    private fun bpsToRoundedKbps(bps: Int): Long? {
        if (bps <= 0) return null
        val kbps = Math.round(bps / 1000.0)
        return kbps.takeIf { it > 0L }
    }

    fun formatChannelCount(channelCount: Int): String {
        return when {
            channelCount <= 0 -> UNKNOWN
            channelCount == 1 -> "单声道"
            channelCount == 2 -> "双声道"
            channelCount == 6 -> "5.1 声道"
            channelCount == 8 -> "7.1 声道"
            else -> "$channelCount 声道"
        }
    }

    @OptIn(UnstableApi::class)
    fun formatBitDepth(pcmEncoding: Int): String? {
        return when (pcmEncoding) {
            C.ENCODING_PCM_8BIT -> "8-bit"
            C.ENCODING_PCM_16BIT -> "16-bit"
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "24-bit"
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> "32-bit"
            C.ENCODING_PCM_FLOAT -> "32-bit float"
            else -> null
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0L) return UNKNOWN
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun needsLocalMetadataFallback(format: RawAudioFormatSnapshot?): Boolean {
        if (format == null) return true
        val hasBitrate = format.averageBitrateBps > 0 || format.peakBitrateBps > 0 || format.bitrateBps > 0
        val hasSampleRate = format.sampleRateHz > 0
        return !hasBitrate || !hasSampleRate
    }

    /**
     * Lightweight IO-only fallback for local audio files when Media3 Format omits bitrate or sample rate.
     */
    fun readLocalMetadataFallback(
        context: Context,
        mediaId: String,
        contentUri: String?,
        filePath: String?
    ): LocalAudioMetadataFallback? {
        val retriever = MediaMetadataRetriever()
        return try {
            val loaded = when {
                !filePath.isNullOrBlank() && File(filePath).canRead() -> {
                    runCatching { retriever.setDataSource(filePath) }.isSuccess
                }
                !contentUri.isNullOrBlank() -> {
                    runCatching { retriever.setDataSource(context, Uri.parse(contentUri)) }.isSuccess
                }
                else -> false
            }
            if (!loaded) return null
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.takeIf { it > 0 }
            val sampleRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toIntOrNull()?.takeIf { it > 0 }
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?.takeIf { it.isNotBlank() }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0L }
            LocalAudioMetadataFallback(
                mediaId = mediaId,
                bitrateBps = bitrate,
                sampleRateHz = sampleRate,
                mimeType = mimeType,
                durationMs = duration
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
