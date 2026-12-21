package com.rcmiku.music.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

object LocalAudioScanner {

    suspend fun scan(
        context: Context,
        minDurationMs: Long = DEFAULT_LOCAL_MIN_DURATION_MS
    ): List<LocalAudioTrack> = withContext(Dispatchers.IO) {
        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE
        )

        val tracks = mutableListOf<LocalAudioTrack>()
        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val filePath = cursor.getString(dataCol).orEmpty()
                val displayName = cursor.getString(nameCol).orEmpty()
                val durationMs = cursor.getLong(durationCol)
                val candidateName = filePath.ifBlank { displayName }

                if (!LocalAudioFilter.shouldIncludeTrack(candidateName, durationMs, minDurationMs)) {
                    continue
                }

                val ext = LocalAudioFilter.extractExtension(candidateName).uppercase()
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.').ifBlank { "未知歌曲" }
                val rawArtist = cursor.getString(artistCol).orEmpty()
                val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "未知歌手" else rawArtist
                val rawAlbum = cursor.getString(albumCol).orEmpty()
                val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "未知专辑" else rawAlbum
                val albumId = cursor.getLong(albumIdCol)
                val sizeBytes = cursor.getLong(sizeCol)

                val contentUri = ContentUris.withAppendedId(collection, id).toString()
                val albumArtUri = if (albumId > 0) {
                    "content://media/external/audio/albumart/$albumId"
                } else {
                    null
                }
                val parentFile = filePath.takeIf { it.isNotBlank() }?.let { File(it).parentFile }
                val folderPath = parentFile?.absolutePath.orEmpty()
                val folderName = parentFile?.name?.takeIf { it.isNotBlank() } ?: "未知文件夹"

                tracks += LocalAudioTrack(
                    mediaStoreId = id,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = albumId,
                    durationMs = durationMs,
                    contentUri = contentUri,
                    filePath = filePath,
                    folderName = folderName,
                    folderPath = folderPath,
                    format = ext.ifBlank { "AUDIO" },
                    sizeBytes = sizeBytes,
                    albumArtUri = albumArtUri
                )
            }
        }
        tracks
    }

    suspend fun loadLocalLyric(
        context: Context,
        filePath: String?,
        contentUri: String?
    ): String? = withContext(Dispatchers.IO) {
        if (!filePath.isNullOrBlank()) {
            LocalAudioFilter.deriveSidecarLrcPath(filePath)?.let { lrcPath ->
                val lrcFile = File(lrcPath)
                if (lrcFile.isFile && lrcFile.canRead() && lrcFile.length() in 1..2_000_000L) {
                    runCatching { LocalAudioFilter.decodeLrcBytes(lrcFile.readBytes()) }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { return@withContext it }
                }
            }
        }

        if (!contentUri.isNullOrBlank()) {
            val ext = filePath?.let { LocalAudioFilter.extractExtension(it) }.orEmpty()
            runCatching {
                context.contentResolver.openInputStream(contentUri.toUri())?.use { stream ->
                    when (ext) {
                        "flac" -> readFlacEmbeddedLyrics(stream)
                        "mp3" -> readId3v2UsltLyrics(stream)
                        else -> readId3v2UsltLyrics(stream)
                    }
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        }

        null
    }

    private fun readFlacEmbeddedLyrics(stream: InputStream): String? {
        val magic = ByteArray(4)
        if (stream.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "fLaC") return null

        while (true) {
            val header = ByteArray(4)
            if (readFully(stream, header) != 4) return null
            val isLast = (header[0].toInt() and 0x80) != 0
            val blockType = header[0].toInt() and 0x7F
            val blockLen = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            if (blockLen < 0 || blockLen > 4_000_000) return null

            if (blockType == 4) { // VORBIS_COMMENT
                val data = ByteArray(blockLen)
                if (readFully(stream, data) != blockLen) return null
                return parseVorbisCommentLyrics(data)
            } else {
                skipFully(stream, blockLen.toLong())
            }
            if (isLast) return null
        }
    }

    private fun parseVorbisCommentLyrics(data: ByteArray): String? {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.remaining() < 4) return null
        val vendorLen = buf.int
        if (vendorLen < 0 || vendorLen > buf.remaining()) return null
        buf.position(buf.position() + vendorLen)
        if (buf.remaining() < 4) return null
        val count = buf.int
        repeat(count.coerceAtMost(512)) {
            if (buf.remaining() < 4) return null
            val len = buf.int
            if (len < 0 || len > buf.remaining()) return null
            val strBytes = ByteArray(len)
            buf.get(strBytes)
            val entry = String(strBytes, Charsets.UTF_8)
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq).uppercase()
                if (key == "LYRICS" || key == "UNSYNCEDLYRICS" || key == "SYNCEDLYRICS") {
                    return entry.substring(eq + 1).takeIf { it.isNotBlank() }
                }
            }
        }
        return null
    }

    private fun readId3v2UsltLyrics(stream: InputStream): String? {
        val header = ByteArray(10)
        if (readFully(stream, header) != 10) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = header[3].toInt() and 0xFF
        if (majorVersion !in 3..4) return null
        val tagSize = decodeSyncSafeInt(header, 6)
        if (tagSize <= 0 || tagSize > 4_000_000) return null
        val tagBytes = ByteArray(tagSize)
        if (readFully(stream, tagBytes) != tagSize) return null

        var pos = 0
        while (pos + 10 <= tagBytes.size) {
            val frameId = String(tagBytes, pos, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (majorVersion == 4) {
                decodeSyncSafeInt(tagBytes, pos + 4)
            } else {
                ByteBuffer.wrap(tagBytes, pos + 4, 4).order(ByteOrder.BIG_ENDIAN).int
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > tagBytes.size) break
            if (frameId == "USLT" && frameSize > 4) {
                return parseUsltFrame(tagBytes, pos, frameSize)
            }
            pos += frameSize
        }
        return null
    }

    private fun parseUsltFrame(data: ByteArray, offset: Int, size: Int): String? {
        val encodingByte = data[offset].toInt() and 0xFF
        val charset: Charset = when (encodingByte) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val isTwoByte = encodingByte == 1 || encodingByte == 2
        var idx = offset + 4 // encoding(1) + language(3)
        val end = offset + size
        if (isTwoByte) {
            while (idx + 1 < end) {
                if (data[idx] == 0.toByte() && data[idx + 1] == 0.toByte()) {
                    idx += 2
                    break
                }
                idx += 2
            }
        } else {
            while (idx < end) {
                if (data[idx] == 0.toByte()) {
                    idx += 1
                    break
                }
                idx += 1
            }
        }
        if (idx >= end) return null
        return String(data, idx, end - idx, charset).trim().takeIf { it.isNotBlank() }
    }

    private fun decodeSyncSafeInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)

    private fun readFully(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = stream.read(buffer, total, buffer.size - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun skipFully(stream: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (stream.read() == -1) return
                remaining--
            }
        }
    }
}
