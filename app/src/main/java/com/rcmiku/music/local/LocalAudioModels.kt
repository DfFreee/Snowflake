package com.rcmiku.music.local

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object LocalMediaId {
    const val PREFIX = "local:"

    fun fromMediaStoreId(id: Long): String = "$PREFIX$id"

    fun isLocal(mediaId: String?): Boolean =
        mediaId != null && mediaId.startsWith(PREFIX)

    fun parseMediaStoreId(mediaId: String?): Long? {
        if (!isLocal(mediaId)) return null
        return mediaId!!.removePrefix(PREFIX).toLongOrNull()
    }

    fun parseOnlineSongId(mediaId: String?): Long? {
        if (mediaId == null || isLocal(mediaId)) return null
        return mediaId.toLongOrNull()
    }
}

val SUPPORTED_AUDIO_EXTENSIONS: Set<String> = setOf(
    "flac", "wav", "mp3", "aac", "m4a", "ogg", "opus"
)

const val DEFAULT_LOCAL_MIN_DURATION_MS: Long = 30_000L

data class LocalAudioTrack(
    val mediaStoreId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val contentUri: String,
    val filePath: String,
    val folderName: String,
    val folderPath: String,
    val format: String,
    val sizeBytes: Long,
    val albumArtUri: String?
) {
    val mediaId: String get() = LocalMediaId.fromMediaStoreId(mediaStoreId)
}

object LocalAudioFilter {
    fun extractExtension(pathOrName: String): String {
        val fileName = pathOrName.substringAfterLast('/').substringAfterLast('\\')
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex == fileName.lastIndex) return ""
        return fileName.substring(dotIndex + 1).lowercase()
    }

    fun isSupportedAudioFile(pathOrName: String): Boolean =
        extractExtension(pathOrName) in SUPPORTED_AUDIO_EXTENSIONS

    fun meetsDurationThreshold(durationMs: Long, minDurationMs: Long = DEFAULT_LOCAL_MIN_DURATION_MS): Boolean =
        durationMs >= minDurationMs

    fun shouldIncludeTrack(
        pathOrName: String,
        durationMs: Long,
        minDurationMs: Long = DEFAULT_LOCAL_MIN_DURATION_MS
    ): Boolean = isSupportedAudioFile(pathOrName) && meetsDurationThreshold(durationMs, minDurationMs)

    fun deriveSidecarLrcPath(audioPath: String): String? {
        if (audioPath.isBlank()) return null
        val sepIndex = maxOf(audioPath.lastIndexOf('/'), audioPath.lastIndexOf('\\'))
        val dotIndex = audioPath.lastIndexOf('.')
        return if (dotIndex > sepIndex && dotIndex > 0) {
            audioPath.substring(0, dotIndex) + ".lrc"
        } else {
            "$audioPath.lrc"
        }
    }

    fun decodeLrcBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val content = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        } else {
            bytes
        }

        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8Decoder.decode(ByteBuffer.wrap(content)).toString()
        } catch (_: Exception) {
            val gbk = runCatching { Charset.forName("GBK") }.getOrDefault(Charsets.ISO_8859_1)
            String(content, gbk)
        }
    }
}
