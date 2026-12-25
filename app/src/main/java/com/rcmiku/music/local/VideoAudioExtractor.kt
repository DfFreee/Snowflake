package com.rcmiku.music.local

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

data class AudioMuxerSpec(
    val muxerFormat: Int,
    val extension: String,
    val outputMime: String,
    val displayLabel: String
)

data class VideoAudioProbe(
    val sourceDisplayName: String,
    val suggestedTitle: String,
    val audioMime: String,
    val durationUs: Long,
    val spec: AudioMuxerSpec
)

data class ExtractedAudioResult(
    val displayName: String,
    val relativePathLabel: String,
    val uri: Uri?,
    val formatLabel: String
)

/**
 * Zero-dependency lossless video-to-audio stream remuxer powered by native
 * Android MediaExtractor + MediaMuxer (no FFmpeg, +0 KB native binaries).
 */
object VideoAudioExtractor {

    private const val READ_BUFFER_BYTES = 1024 * 1024 // 1 MB buffer

    fun selectMuxerSpec(audioMime: String, apiLevel: Int = Build.VERSION.SDK_INT): AudioMuxerSpec? {
        val lower = audioMime.trim().lowercase()
        return when (lower) {
            "audio/mp4a-latm", "audio/aac", "audio/3gpp", "audio/amr-wb" -> AudioMuxerSpec(
                muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                extension = "m4a",
                outputMime = "audio/mp4",
                displayLabel = "M4A (AAC)"
            )
            "audio/mpeg" -> if (apiLevel >= Build.VERSION_CODES.Q) {
                AudioMuxerSpec(
                    muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                    extension = "m4a",
                    outputMime = "audio/mp4",
                    displayLabel = "M4A (MP3)"
                )
            } else {
                null
            }
            "audio/opus" -> if (apiLevel >= Build.VERSION_CODES.Q) {
                AudioMuxerSpec(
                    muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG,
                    extension = "ogg",
                    outputMime = "audio/ogg",
                    displayLabel = "OGG (Opus)"
                )
            } else {
                AudioMuxerSpec(
                    muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM,
                    extension = "webm",
                    outputMime = "audio/webm",
                    displayLabel = "WebM (Opus)"
                )
            }
            "audio/vorbis" -> AudioMuxerSpec(
                muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM,
                extension = "webm",
                outputMime = "audio/webm",
                displayLabel = "WebM (Vorbis)"
            )
            else -> null
        }
    }

    fun sanitizeFileName(rawTitle: String): String {
        val cleaned = rawTitle
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "extracted_audio_${System.currentTimeMillis()}" }.take(80)
    }

    suspend fun probeVideo(context: Context, videoUri: Uri): Result<VideoAudioProbe> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = queryDisplayName(context, videoUri) ?: "video"
                val suggestedTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, videoUri, null)
                    val trackInfo = findFirstAudioTrack(extractor)
                        ?: error("该视频中未检测到音轨")
                    val mime = trackInfo.second.getString(MediaFormat.KEY_MIME).orEmpty()
                    val spec = selectMuxerSpec(mime)
                        ?: error("当前视频音轨格式（${mime.ifBlank { "未知" }}）暂不支持无损直提，仅支持常见的 AAC / Opus 等音轨")
                    val durationUs = if (trackInfo.second.containsKey(MediaFormat.KEY_DURATION)) {
                        trackInfo.second.getLong(MediaFormat.KEY_DURATION)
                    } else 0L
                    VideoAudioProbe(
                        sourceDisplayName = displayName,
                        suggestedTitle = suggestedTitle,
                        audioMime = mime,
                        durationUs = durationUs.coerceAtLeast(0L),
                        spec = spec
                    )
                } finally {
                    extractor.release()
                }
            }
        }

    suspend fun extractLosslessly(
        context: Context,
        videoUri: Uri,
        outputTitle: String,
        onProgress: (Float) -> Unit
    ): Result<ExtractedAudioResult> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var insertedUri: Uri? = null
        var legacyFile: File? = null

        try {
            extractor.setDataSource(context, videoUri, null)
            val trackInfo = findFirstAudioTrack(extractor)
                ?: error("该视频中未检测到音轨")
            val (trackIndex, format) = trackInfo
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            val spec = selectMuxerSpec(mime)
                ?: error("当前视频音轨格式（${mime.ifBlank { "未知" }}）暂不支持无损直提，仅支持常见的 AAC / Opus 等音轨")
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else 0L

            extractor.selectTrack(trackIndex)

            val baseName = sanitizeFileName(outputTitle)
            val fileName = "$baseName.${spec.extension}"
            val relativeDirLabel = "Music/Snowflake"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.TITLE, baseName)
                    put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, spec.outputMime)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Snowflake")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法在音乐目录创建输出文件")
                insertedUri = uri

                val pfd = resolver.openFileDescriptor(uri, "rw")
                    ?: error("无法打开输出文件描述符")
                pfd.use { descriptor ->
                    muxer = MediaMuxer(descriptor.fileDescriptor, spec.muxerFormat)
                    val outTrack = muxer!!.addTrack(format)
                    muxer!!.start()
                    muxerStarted = true

                    remuxPackets(extractor, muxer!!, outTrack, durationUs, onProgress)

                    muxer!!.stop()
                    muxerStarted = false
                }
                val publish = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publish, null, null)
                onProgress(1f)
                Result.success(
                    ExtractedAudioResult(
                        displayName = fileName,
                        relativePathLabel = relativeDirLabel,
                        uri = uri,
                        formatLabel = spec.displayLabel
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val outDir = File(musicDir, "Snowflake").apply { if (!exists()) mkdirs() }
                val target = resolveUniqueLegacyFile(outDir, baseName, spec.extension)
                legacyFile = target

                muxer = MediaMuxer(target.absolutePath, spec.muxerFormat)
                val outTrack = muxer!!.addTrack(format)
                muxer!!.start()
                muxerStarted = true

                remuxPackets(extractor, muxer!!, outTrack, durationUs, onProgress)

                muxer!!.stop()
                muxerStarted = false

                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(target.absolutePath),
                    arrayOf(spec.outputMime),
                    null
                )
                onProgress(1f)
                Result.success(
                    ExtractedAudioResult(
                        displayName = target.name,
                        relativePathLabel = relativeDirLabel,
                        uri = Uri.fromFile(target),
                        formatLabel = spec.displayLabel
                    )
                )
            }
        } catch (t: Throwable) {
            if (insertedUri != null) {
                runCatching { context.contentResolver.delete(insertedUri!!, null, null) }
            }
            if (legacyFile != null && legacyFile!!.exists()) {
                runCatching { legacyFile!!.delete() }
            }
            Result.failure(t)
        } finally {
            runCatching {
                if (muxerStarted) muxer?.stop()
            }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun remuxPackets(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        outTrackIndex: Int,
        durationUs: Long,
        onProgress: (Float) -> Unit
    ) {
        val buffer = ByteBuffer.allocate(READ_BUFFER_BYTES)
        val bufferInfo = MediaCodec.BufferInfo()
        var lastReportedPct = -1

        while (true) {
            coroutineContext.ensureActive()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break

            bufferInfo.offset = 0
            bufferInfo.size = sampleSize
            bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
            @Suppress("WrongConstant")
            bufferInfo.flags = extractor.sampleFlags

            muxer.writeSampleData(outTrackIndex, buffer, bufferInfo)
            extractor.advance()

            if (durationUs > 0L) {
                val frac = (bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.99f)
                val pct = (frac * 100f).toInt()
                if (pct != lastReportedPct) {
                    lastReportedPct = pct
                    onProgress(frac)
                }
            }
        }
    }

    private fun findFirstAudioTrack(extractor: MediaExtractor): Pair<Int, MediaFormat>? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/", ignoreCase = true)) {
                return i to format
            }
        }
        return null
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()

    private fun resolveUniqueLegacyFile(dir: File, baseName: String, ext: String): File {
        var candidate = File(dir, "$baseName.$ext")
        var counter = 1
        while (candidate.exists() && counter < 999) {
            candidate = File(dir, "${baseName}_$counter.$ext")
            counter++
        }
        return candidate
    }
}
