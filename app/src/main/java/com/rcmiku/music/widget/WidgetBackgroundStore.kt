package com.rcmiku.music.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.WallpaperAnalysis
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WidgetStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer

/**
 * Stores a single aspect-preserved high-res source image for home-screen widgets
 * (filesDir/widget_bg/custom_widget_bg.jpg, long edge <= 1280px).
 * Each widget tier crops dynamically via [WidgetImageCropMath.computeCropRect]
 * so images never stretch or lose their focal subject on resize.
 */
object WidgetBackgroundStore {
    private const val DIR_NAME = "widget_bg"
    private const val FILE_NAME = "custom_widget_bg.jpg"
    private const val MAX_EDGE_PX = 1280
    private const val MAX_IMAGE_BYTES = 25 * 1024 * 1024 // 25 MB safety cap

    fun backgroundFile(context: Context): File =
        File(File(context.filesDir, DIR_NAME), FILE_NAME)

    fun hasBackgroundFile(context: Context): Boolean {
        val f = backgroundFile(context)
        return f.isFile && f.length() > 0L
    }

    fun loadOriginalBitmap(context: Context): Bitmap? {
        val file = backgroundFile(context)
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    suspend fun importAndSave(context: Context, sourceUri: Uri): Result<WallpaperAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                val decoded = decodeScaledAllFormats(context, sourceUri, MAX_EDGE_PX)
                    ?: error("无法解码所选图片，请更换常见格式（JPEG / PNG / WebP / HEIC）")
                val finalBmp = try {
                    val (tw, th) = WidgetImageCropMath.computeDownscaledDimensions(
                        decoded.width,
                        decoded.height,
                        MAX_EDGE_PX
                    )
                    if (tw != decoded.width || th != decoded.height) {
                        Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                            if (it !== decoded && !decoded.isRecycled) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                } catch (t: Throwable) {
                    if (!decoded.isRecycled) decoded.recycle()
                    throw t
                }

                val analysis: WallpaperAnalysis
                try {
                    analysis = sampleBitmap(finalBmp)
                    val outFile = backgroundFile(context)
                    outFile.parentFile?.mkdirs()
                    val tempFile = File(outFile.parentFile, "$FILE_NAME.tmp")
                    try {
                        FileOutputStream(tempFile).use { out ->
                            check(finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                                "保存小组件背景失败"
                            }
                            out.flush()
                        }
                        if (outFile.exists()) outFile.delete()
                        if (!tempFile.renameTo(outFile)) {
                            tempFile.copyTo(outFile, overwrite = true)
                            tempFile.delete()
                        }
                    } finally {
                        if (tempFile.exists()) tempFile.delete()
                    }
                } finally {
                    if (!finalBmp.isRecycled) finalBmp.recycle()
                }

                val version = System.currentTimeMillis()
                AppearanceRepository.update(context) { current ->
                    current.copy(
                        widgetStyle = WidgetStyle.CUSTOM_IMAGE,
                        hasCustomWidgetBg = true,
                        widgetBgVersion = version,
                        widgetBgLuminance = analysis.luminance,
                        widgetBgDominantArgb = analysis.dominantArgb,
                        widgetBgScale = 1.0f,
                        widgetBgFocusX = 0.5f,
                        widgetBgFocusY = 0.5f,
                        widgetBgCrops = emptyMap()
                    )
                }
                analysis
            }
        }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        val file = backgroundFile(context)
        if (file.exists()) runCatching { file.delete() }
        val version = System.currentTimeMillis()
        AppearanceRepository.update(context) { current ->
            current.copy(
                widgetStyle = if (current.widgetStyle == WidgetStyle.CUSTOM_IMAGE) {
                    WidgetStyle.SYSTEM_GLASS
                } else {
                    current.widgetStyle
                },
                hasCustomWidgetBg = false,
                widgetBgVersion = version,
                widgetBgScale = 1.0f,
                widgetBgFocusX = 0.5f,
                widgetBgFocusY = 0.5f,
                widgetBgCrops = emptyMap()
            )
        }
    }

    private fun sampleBitmap(bitmap: Bitmap): WallpaperAnalysis {
        val sampleSize = 48
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
        val pixels = IntArray(sampleSize * sampleSize)
        scaled.getPixels(pixels, 0, sampleSize, 0, 0, sampleSize, sampleSize)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        return WallpaperReadability.analyzePixels(pixels)
    }

    private fun decodeScaledAllFormats(context: Context, uri: Uri, maxEdgePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val listener = ImageDecoder.OnHeaderDecodedListener { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val (tw, th) = WidgetImageCropMath.computeDownscaledDimensions(
                    info.size.width,
                    info.size.height,
                    maxEdgePx
                )
                decoder.setTargetSize(tw, th)
            }
            val direct = if (uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { File(it) }?.takeIf { it.isFile }?.let { file ->
                    runCatching {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file), listener)
                    }.getOrNull()
                }
            } else {
                runCatching {
                    ImageDecoder.decodeBitmap(
                        ImageDecoder.createSource(context.contentResolver, uri),
                        listener
                    )
                }.getOrNull()
            }
            if (direct != null) return direct
        }

        // Single-read bounded byte array fallback (max 25 MB)
        val bytes = readUriBytesOnce(context, uri) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val listener = ImageDecoder.OnHeaderDecodedListener { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val (tw, th) = WidgetImageCropMath.computeDownscaledDimensions(
                    info.size.width,
                    info.size.height,
                    maxEdgePx
                )
                decoder.setTargetSize(tw, th)
            }
            val fromBuf = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), listener)
            }.getOrNull()
            if (fromBuf != null) return fromBuf
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while ((longest / (sample * 2)) >= maxEdgePx) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun readUriBytesOnce(context: Context, uri: Uri): ByteArray? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.let { File(it) }?.takeIf { it.isFile } ?: return null
            return runCatching {
                FileInputStream(file).use { readAllBytesBounded(it) }
            }.getOrNull()
        }
        val fromStream = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readAllBytesBounded(it) }
        }.getOrNull()
        if (fromStream != null) return fromStream

        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { readAllBytesBounded(it) }
            }
        }.getOrNull()
    }

    private fun readAllBytesBounded(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(minOf(64 * 1024, MAX_IMAGE_BYTES))
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > MAX_IMAGE_BYTES) return null
            out.write(buf, 0, n)
        }
        return if (total == 0) null else out.toByteArray()
    }
}
