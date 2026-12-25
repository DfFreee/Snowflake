package com.rcmiku.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class SquareCropRect(
    val left: Int,
    val top: Int,
    val size: Int
)

/**
 * Pure JVM-testable helpers for key normalization, dual-key binding,
 * cache-busting timestamped filenames, draft file matching, and safe sizing.
 */
object LocalTrackCoverMath {
    const val TARGET_SIZE_PX = 512
    const val MAX_SCALED_EDGE_PX = TARGET_SIZE_PX * 4
    const val MAX_IMAGE_BYTES = 25 * 1024 * 1024 // 25 MB safety cap
    const val DRAFT_FRAME_PREFIX = "draft_video_frame_"
    const val DRAFT_PICKED_PREFIX = "draft_picked_cover_"

    fun normalizeSingleKey(raw: String?): String =
        raw?.replace('\\', '/')?.trim().orEmpty()

    fun normalizeCoverKey(filePath: String?, contentUri: String?): String =
        normalizeSingleKey(filePath).ifEmpty { normalizeSingleKey(contentUri) }

    fun sha256Prefix16(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                val hex = (digest[i].toInt() and 0xFF).toString(16).padStart(2, '0')
                append(hex)
            }
        }
    }

    fun buildTimestampedCoverFileName(
        primaryKey: String,
        timestampMs: Long = System.currentTimeMillis()
    ): String = "${sha256Prefix16(primaryKey)}_${timestampMs}.jpg"

    fun isOldCoverFileForPrefix(
        fileName: String,
        sha16Prefix: String,
        keepFileName: String? = null
    ): Boolean {
        if (sha16Prefix.isBlank() || fileName == keepFileName) return false
        return fileName == "$sha16Prefix.jpg" ||
            (fileName.startsWith("${sha16Prefix}_") && fileName.endsWith(".jpg"))
    }

    fun isDraftCoverFileName(fileName: String): Boolean =
        (fileName.startsWith(DRAFT_FRAME_PREFIX) || fileName.startsWith(DRAFT_PICKED_PREFIX)) &&
            fileName.endsWith(".jpg")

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

    fun computeScaledTargetSize(
        rawWidth: Int,
        rawHeight: Int,
        targetSize: Int = TARGET_SIZE_PX
    ): Pair<Int, Int> {
        if (rawWidth <= 0 || rawHeight <= 0) return targetSize to targetSize
        val minEdge = minOf(rawWidth, rawHeight)
        if (minEdge <= targetSize) {
            val maxEdge = maxOf(rawWidth, rawHeight)
            return if (maxEdge > MAX_SCALED_EDGE_PX) {
                val scale = MAX_SCALED_EDGE_PX.toDouble() / maxEdge.toDouble()
                (rawWidth * scale).toInt().coerceAtLeast(1) to
                    (rawHeight * scale).toInt().coerceAtLeast(1)
            } else {
                rawWidth to rawHeight
            }
        }
        val scale = targetSize.toDouble() / minEdge.toDouble()
        var w = (rawWidth * scale).toInt().coerceAtLeast(targetSize)
        var h = (rawHeight * scale).toInt().coerceAtLeast(targetSize)
        val maxEdge = maxOf(w, h)
        if (maxEdge > MAX_SCALED_EDGE_PX) {
            val clampScale = MAX_SCALED_EDGE_PX.toDouble() / maxEdge.toDouble()
            w = (w * clampScale).toInt().coerceAtLeast(1)
            h = (h * clampScale).toInt().coerceAtLeast(1)
        }
        return w to h
    }

    fun computeInSampleSize(rawWidth: Int, rawHeight: Int, targetSize: Int = TARGET_SIZE_PX): Int {
        var sample = 1
        val minEdge = minOf(rawWidth, rawHeight).coerceAtLeast(1)
        while ((minEdge / (sample * 2)) >= targetSize) {
            sample *= 2
        }
        return sample
    }

    fun bindDualKeys(
        map: MutableMap<String, String>,
        filePath: String?,
        contentUri: String?,
        savedFilePath: String
    ): List<String> {
        val bound = mutableListOf<String>()
        val normPath = normalizeSingleKey(filePath)
        val normUri = normalizeSingleKey(contentUri)
        if (normPath.isNotEmpty()) {
            map[normPath] = savedFilePath
            bound += normPath
        }
        if (normUri.isNotEmpty() && normUri != normPath) {
            map[normUri] = savedFilePath
            bound += normUri
        }
        return bound
    }

    fun resolvePathByAnyKey(
        map: Map<String, String>,
        filePath: String?,
        contentUri: String?
    ): String? {
        val normPath = normalizeSingleKey(filePath)
        if (normPath.isNotEmpty()) {
            map[normPath]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val normUri = normalizeSingleKey(contentUri)
        if (normUri.isNotEmpty() && normUri != normPath) {
            map[normUri]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    /**
     * Removes both normalized keys and returns any stored file paths that are no longer referenced
     * by any remaining entry in [map].
     */
    fun removeDualKeys(
        map: MutableMap<String, String>,
        filePath: String?,
        contentUri: String?
    ): Set<String> {
        val candidatePaths = mutableSetOf<String>()
        val normPath = normalizeSingleKey(filePath)
        val normUri = normalizeSingleKey(contentUri)
        if (normPath.isNotEmpty()) {
            map.remove(normPath)?.takeIf { it.isNotBlank() }?.let { candidatePaths += it }
        }
        if (normUri.isNotEmpty()) {
            map.remove(normUri)?.takeIf { it.isNotBlank() }?.let { candidatePaths += it }
        }
        if (candidatePaths.isEmpty()) return emptySet()
        val stillReferenced = map.values.toSet()
        return candidatePaths.filterNot { it in stillReferenced }.toSet()
    }

    fun readAllBytesBounded(input: InputStream, maxBytes: Int = MAX_IMAGE_BYTES): ByteArray? {
        val out = ByteArrayOutputStream(minOf(64 * 1024, maxBytes))
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return if (total == 0) null else out.toByteArray()
    }

    fun hasVisiblePixelsSampled(pixels: IntArray): Boolean {
        for (px in pixels) {
            if ((px ushr 24) > 0) return true
        }
        return false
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
 *
 * Uses Android ImageDecoder (API 28+) for full HEIC/HEIF/AVIF/UltraHDR/WebP/PNG/JPEG/GIF
 * compatibility with EXIF auto-rotation, single-read bounded byte fallback for older APIs,
 * timestamped filenames to bust Coil/Media3 caches, dual filePath+contentUri keys, and
 * lossless direct copy for locally generated draft frames.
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
            val rev = map.entries
                .sortedBy { it.key }
                .joinToString("|") { "${it.key}=${it.value}" }
                .hashCode()
                .toLong()
            LocalCoverState(covers = map, revision = rev)
        }

    fun resolveCoverUriString(
        context: Context,
        filePath: String?,
        contentUri: String?
    ): String? {
        val path = LocalTrackCoverMath.resolvePathByAnyKey(memoryCache, filePath, contentUri)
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
        val path = LocalTrackCoverMath.resolvePathByAnyKey(memoryCache, filePath, contentUri)
            ?: return false
        return File(path).isFile
    }

    suspend fun setCustomCoverForTrack(
        context: Context,
        filePath: String?,
        contentUri: String?,
        sourceImageUri: Uri
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            ensureLoaded(context)
            val primaryKey = LocalTrackCoverMath.normalizeCoverKey(filePath, contentUri)
            check(primaryKey.isNotEmpty()) { "无效的曲目标识" }

            val dir = coverDir(context)
            val shaPrefix = LocalTrackCoverMath.sha256Prefix16(primaryKey)
            val targetName = LocalTrackCoverMath.buildTimestampedCoverFileName(primaryKey)
            val targetFile = File(dir, targetName)
            val tempFile = File(dir, "$targetName.tmp")

            val localDraft = resolveDraftFileIfLocal(context, sourceImageUri)
            if (localDraft != null) {
                try {
                    localDraft.copyTo(tempFile, overwrite = true)
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                } finally {
                    if (tempFile.exists()) tempFile.delete()
                }
            } else {
                val bitmap = decodeSampledCenterSquareBitmap(context, sourceImageUri)
                    ?: error("无法解码所选图片，请更换常见格式（JPEG / PNG / WebP / HEIC）")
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
                    if (!bitmap.isRecycled) bitmap.recycle()
                    if (tempFile.exists()) tempFile.delete()
                }
            }

            // Collect previous paths before replacing keys so orphaned timestamped files are deleted
            val updated = memoryCache.toMutableMap()
            val oldPathCandidate = updated[LocalTrackCoverMath.normalizeSingleKey(filePath)]
            val oldUriCandidate = updated[LocalTrackCoverMath.normalizeSingleKey(contentUri)]
            LocalTrackCoverMath.bindDualKeys(
                map = updated,
                filePath = filePath,
                contentUri = contentUri,
                savedFilePath = targetFile.absolutePath
            )
            memoryCache.clear()
            memoryCache.putAll(updated)

            // Clean old files for the same sha16 prefix + superseded explicit paths
            dir.listFiles { f ->
                LocalTrackCoverMath.isOldCoverFileForPrefix(f.name, shaPrefix, keepFileName = targetName)
            }?.forEach { runCatching { it.delete() } }

            val stillReferenced = updated.values.toSet()
            listOfNotNull(oldPathCandidate, oldUriCandidate).distinct().forEach { oldPath ->
                if (oldPath != targetFile.absolutePath && oldPath !in stillReferenced) {
                    runCatching { File(oldPath).takeIf { it.isFile }?.delete() }
                }
            }

            context.dataStore.edit { prefs ->
                prefs[localTrackCoversJsonKey] = json.encodeToString(updated)
            }
            _state.value = LocalCoverState(covers = updated.toMap(), revision = _state.value.revision + 1L)
            toFileProviderUri(context, targetFile) ?: Uri.fromFile(targetFile)
        }
    }

    suspend fun setCustomCover(
        context: Context,
        trackKey: String,
        sourceImageUri: Uri
    ): Result<Uri> = setCustomCoverForTrack(
        context = context,
        filePath = trackKey,
        contentUri = null,
        sourceImageUri = sourceImageUri
    )

    /**
     * Converts any user-picked gallery image URI (HEIC/AVIF/UltraHDR/WebP/PNG/JPEG/GIF)
     * into a normalized 512px square draft JPEG inside coverDir so the UI preview and
     * final cover binding share one 100%-compatible representation.
     */
    suspend fun saveDraftUriAsCover(
        context: Context,
        sourceImageUri: Uri
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeSampledCenterSquareBitmap(context, sourceImageUri)
                ?: error("无法解码所选图片，请更换其他图片重试")
            writeDraftBitmapFile(context, bitmap, LocalTrackCoverMath.DRAFT_PICKED_PREFIX)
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
            writeDraftBitmapFile(context, finalBmp, LocalTrackCoverMath.DRAFT_FRAME_PREFIX)
        }
    }

    private fun writeDraftBitmapFile(context: Context, bitmap: Bitmap, prefix: String): Uri {
        val dir = coverDir(context)
        val file = File(dir, "$prefix${System.currentTimeMillis()}.jpg")
        // Clean up older draft files so storage stays spotless
        dir.listFiles { f ->
            LocalTrackCoverMath.isDraftCoverFileName(f.name) && f.name != file.name
        }?.forEach { runCatching { it.delete() } }
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                out.flush()
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        return toFileProviderUri(context, file) ?: Uri.fromFile(file)
    }

    suspend fun clearCustomCoverForTrack(
        context: Context,
        filePath: String?,
        contentUri: String?
    ) = withContext(Dispatchers.IO) {
        ensureLoaded(context)
        val updated = memoryCache.toMutableMap()
        val orphanedPaths = LocalTrackCoverMath.removeDualKeys(updated, filePath, contentUri)
        memoryCache.clear()
        memoryCache.putAll(updated)
        orphanedPaths.forEach { oldPath ->
            runCatching { File(oldPath).takeIf { it.isFile }?.delete() }
        }
        // Also sweep legacy/timestamped prefix files if primary key hash exists
        val primaryKey = LocalTrackCoverMath.normalizeCoverKey(filePath, contentUri)
        if (primaryKey.isNotEmpty()) {
            val prefix = LocalTrackCoverMath.sha256Prefix16(primaryKey)
            val stillReferenced = updated.values.toSet()
            coverDir(context).listFiles { f ->
                LocalTrackCoverMath.isOldCoverFileForPrefix(f.name, prefix) && f.absolutePath !in stillReferenced
            }?.forEach { runCatching { it.delete() } }
        }
        context.dataStore.edit { prefs ->
            prefs[localTrackCoversJsonKey] = json.encodeToString(updated)
        }
        _state.value = LocalCoverState(covers = updated.toMap(), revision = _state.value.revision + 1L)
    }

    suspend fun clearCustomCover(context: Context, trackKey: String) =
        clearCustomCoverForTrack(context, filePath = trackKey, contentUri = null)

    private fun resolveDraftFileIfLocal(context: Context, uri: Uri): File? {
        val dir = coverDir(context)
        val dirCanonical = runCatching { dir.canonicalPath + File.separator }.getOrNull() ?: return null
        val candidate = when {
            uri.scheme.equals("file", ignoreCase = true) -> uri.path?.let { File(it) }
            uri.scheme.equals("content", ignoreCase = true) &&
                uri.authority == "${context.packageName}.fileprovider" -> {
                val seg = uri.lastPathSegment ?: return null
                File(dir, seg)
            }
            else -> null
        } ?: return null

        val canonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        return if (canonical.startsWith(dirCanonical) &&
            LocalTrackCoverMath.isDraftCoverFileName(candidate.name) &&
            candidate.isFile &&
            candidate.length() > 0L
        ) {
            candidate
        } else {
            null
        }
    }

    private fun decodeSampledCenterSquareBitmap(context: Context, uri: Uri): Bitmap? {
        val decoded: Bitmap = decodeRawBitmapAllFormats(context, uri) ?: return null
        return cropAndScaleSquare(decoded)
    }

    private fun decodeRawBitmapAllFormats(context: Context, uri: Uri): Bitmap? {
        // 1) Primary path on Android 9+ (API 28+): ImageDecoder handles HEIC/HEIF/AVIF/UltraHDR/WebP/PNG/JPEG/GIF + EXIF
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val headerListener = ImageDecoder.OnHeaderDecodedListener { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val (tw, th) = LocalTrackCoverMath.computeScaledTargetSize(
                    info.size.width,
                    info.size.height
                )
                decoder.setTargetSize(tw, th)
            }

            if (uri.scheme.equals("file", ignoreCase = true)) {
                val file = uri.path?.let { File(it) }?.takeIf { it.isFile }
                if (file != null) {
                    val bmp = runCatching {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file), headerListener)
                    }.getOrNull()
                    if (bmp != null) return bmp
                }
            } else {
                val directBmp = runCatching {
                    ImageDecoder.decodeBitmap(
                        ImageDecoder.createSource(context.contentResolver, uri),
                        headerListener
                    )
                }.getOrNull()
                if (directBmp != null) return directBmp
            }
        }

        // 2) Single-read bounded byte array (NEVER opens the same URI InputStream twice!)
        val bytes = readUriBytesOnce(context, uri) ?: return null

        // 2a) Retry ImageDecoder from ByteBuffer on API 28+ (covers content providers where createSource(cr, uri) failed)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val headerListener = ImageDecoder.OnHeaderDecodedListener { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val (tw, th) = LocalTrackCoverMath.computeScaledTargetSize(
                    info.size.width,
                    info.size.height
                )
                decoder.setTargetSize(tw, th)
            }
            val bufBmp = runCatching {
                ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(ByteBuffer.wrap(bytes)),
                    headerListener
                )
            }.getOrNull()
            if (bufBmp != null) return bufBmp
        }

        // 2b) Legacy BitmapFactory byte-array decode fallback (API 26-27 or non-ImageDecoder edge cases)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleOpts = BitmapFactory.Options().apply {
            inSampleSize = LocalTrackCoverMath.computeInSampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, sampleOpts)
    }

    private fun readUriBytesOnce(context: Context, uri: Uri): ByteArray? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.let { File(it) }?.takeIf { it.isFile } ?: return null
            return runCatching {
                FileInputStream(file).use { LocalTrackCoverMath.readAllBytesBounded(it) }
            }.getOrNull()
        }
        val fromStream = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                LocalTrackCoverMath.readAllBytesBounded(it)
            }
        }.getOrNull()
        if (fromStream != null) return fromStream

        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use {
                    LocalTrackCoverMath.readAllBytesBounded(it)
                }
            }
        }.getOrNull()
    }

    private fun cropAndScaleSquare(decoded: Bitmap): Bitmap {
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
