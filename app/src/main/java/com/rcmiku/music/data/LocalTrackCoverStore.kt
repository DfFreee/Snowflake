package com.rcmiku.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.localTrackCoversJsonKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class SquareCropRect(
    val left: Int,
    val top: Int,
    val size: Int
)

/**
 * Pure JVM-testable key normalization and square-crop sizing helpers for custom local covers.
 */
object LocalTrackCoverMath {
    const val TARGET_SIZE_PX = 512

    fun normalizeCoverKey(filePath: String?, contentUri: String?): String =
        filePath?.takeIf { it.isNotBlank() }?.replace('\\', '/')?.trim()
            ?: contentUri?.trim().orEmpty()

    fun sha256Prefix16(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                val hex = (digest[i].toInt() and 0xFF).toString(16).padStart(2, '0')
                append(hex)
            }
        }
    }

    fun computeCenterCropSquare(width: Int, height: Int): SquareCropRect {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val size = minOf(safeW, safeH)
        return SquareCropRect(
            left = (safeW - size) / 2,
            top = (safeH - size) / 2,
            size = size
        )
    }

    fun computeInSampleSize(rawWidth: Int, rawHeight: Int, targetSize: Int = TARGET_SIZE_PX): Int {
        var sample = 1
        val minEdge = minOf(rawWidth, rawHeight).coerceAtLeast(1)
        while ((minEdge / (sample * 2)) >= targetSize) {
            sample *= 2
        }
        return sample
    }
}

data class LocalCoverState(
    val covers: Map<String, String> = emptyMap(),
    val revision: Long = 0L
)

/**
 * Stores user-selected custom square JPEG covers (512px, ~40-80 KB) for local audio tracks
 * under filesDir/local_covers/ and exposes FileProvider content:// URIs so lock-screen controls,
 * notifications, widgets, and dynamic island can all render them reliably.
 */
object LocalTrackCoverStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val memoryCache = ConcurrentHashMap<String, String>()
    private val _state = MutableStateFlow(LocalCoverState())
    val state: StateFlow<LocalCoverState> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun coverDir(context: Context): File =
        File(context.filesDir, "local_covers").apply { if (!exists()) mkdirs() }

    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.dataStore.data.first()[localTrackCoversJsonKey]
        val map = decode(raw)
        memoryCache.clear()
        memoryCache.putAll(map)
        loaded = true
        _state.value = LocalCoverState(covers = map.toMap(), revision = _state.value.revision + 1L)
    }

    fun observeCovers(context: Context): Flow<LocalCoverState> =
        context.dataStore.data.map { prefs ->
            val map = decode(prefs[localTrackCoversJsonKey])
            memoryCache.clear()
            memoryCache.putAll(map)
            loaded = true
            LocalCoverState(covers = map, revision = map.entries.joinToString().hashCode().toLong())
        }

    fun resolveCoverUriString(
        context: Context,
        filePath: String?,
        contentUri: String?
    ): String? {
        val key = LocalTrackCoverMath.normalizeCoverKey(filePath, contentUri)
        if (key.isEmpty()) return null
        val path = memoryCache[key]
            ?: contentUri?.takeIf { it.isNotBlank() }?.let { memoryCache[it] }
            ?: return null
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return null
        return toFileProviderUri(context, file)?.toString()
    }

    fun toFileProviderUri(context: Context, file: File): Uri? =
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()

    fun hasCustomCover(filePath: String?, contentUri: String?): Boolean {
        val key = LocalTrackCoverMath.normalizeCoverKey(filePath, contentUri)
        val path = memoryCache[key] ?: contentUri?.let { memoryCache[it] } ?: return false
        return File(path).isFile
    }

    suspend fun setCustomCover(
        context: Context,
        trackKey: String,
        sourceImageUri: Uri
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            ensureLoaded(context)
            val normKey = trackKey.replace('\\', '/').trim()
            check(normKey.isNotEmpty()) { "无效的曲目标识" }

            val bitmap = decodeSampledCenterSquareBitmap(context, sourceImageUri)
                ?: error("无法解码所选图片")
            val dir = coverDir(context)
            val targetName = "${LocalTrackCoverMath.sha256Prefix16(normKey)}.jpg"
            val targetFile = File(dir, targetName)
            val tempFile = File(dir, "$targetName.tmp")
            try {
                FileOutputStream(tempFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    out.flush()
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
            } finally {
                bitmap.recycle()
                if (tempFile.exists()) tempFile.delete()
            }

            val updated = memoryCache.toMutableMap()
            updated[normKey] = targetFile.absolutePath
            memoryCache[normKey] = targetFile.absolutePath
            context.dataStore.edit { prefs ->
                prefs[localTrackCoversJsonKey] = json.encodeToString(updated)
            }
            _state.value = LocalCoverState(covers = updated.toMap(), revision = _state.value.revision + 1L)
            toFileProviderUri(context, targetFile) ?: Uri.fromFile(targetFile)
        }
    }

    suspend fun saveDraftBitmapAsCover(
        context: Context,
        sourceBitmap: Bitmap
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val rect = LocalTrackCoverMath.computeCenterCropSquare(sourceBitmap.width, sourceBitmap.height)
            val cropped = Bitmap.createBitmap(sourceBitmap, rect.left, rect.top, rect.size, rect.size)
            val target = LocalTrackCoverMath.TARGET_SIZE_PX
            val finalBmp = if (cropped.width != target || cropped.height != target) {
                val scaled = Bitmap.createScaledBitmap(cropped, target, target, true)
                if (scaled !== cropped) cropped.recycle()
                scaled
            } else {
                cropped
            }
            val dir = coverDir(context)
            val file = File(dir, "draft_video_frame_${System.currentTimeMillis()}.jpg")
            // Clean up older draft frame files to keep storage spotless
            dir.listFiles { f -> f.name.startsWith("draft_video_frame_") && f.name != file.name }
                ?.forEach { runCatching { it.delete() } }
            try {
                FileOutputStream(file).use { out ->
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    out.flush()
                }
            } finally {
                finalBmp.recycle()
            }
            toFileProviderUri(context, file) ?: Uri.fromFile(file)
        }
    }

    suspend fun clearCustomCover(context: Context, trackKey: String) = withContext(Dispatchers.IO) {
        ensureLoaded(context)
        val normKey = trackKey.replace('\\', '/').trim()
        val oldPath = memoryCache.remove(normKey)
        if (!oldPath.isNullOrBlank()) {
            runCatching { File(oldPath).takeIf { it.isFile }?.delete() }
        }
        val updated = memoryCache.toMap()
        context.dataStore.edit { prefs ->
            prefs[localTrackCoversJsonKey] = json.encodeToString(updated)
        }
        _state.value = LocalCoverState(covers = updated, revision = _state.value.revision + 1L)
    }

    private fun decodeSampledCenterSquareBitmap(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleOpts = BitmapFactory.Options().apply {
            inSampleSize = LocalTrackCoverMath.computeInSampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, sampleOpts)
        } ?: return null

        val rect = LocalTrackCoverMath.computeCenterCropSquare(decoded.width, decoded.height)
        val cropped = if (rect.left == 0 && rect.top == 0 && rect.size == decoded.width && rect.size == decoded.height) {
            decoded
        } else {
            val sq = Bitmap.createBitmap(decoded, rect.left, rect.top, rect.size, rect.size)
            if (sq !== decoded) decoded.recycle()
            sq
        }

        val target = LocalTrackCoverMath.TARGET_SIZE_PX
        return if (cropped.width != target || cropped.height != target) {
            val scaled = Bitmap.createScaledBitmap(cropped, target, target, true)
            if (scaled !== cropped) cropped.recycle()
            scaled
        } else {
            cropped
        }
    }

    private fun decode(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }
}
