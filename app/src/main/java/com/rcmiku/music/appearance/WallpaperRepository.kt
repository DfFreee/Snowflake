package com.rcmiku.music.appearance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object WallpaperRepository {
    private const val WALLPAPER_DIR = "wallpaper"
    private const val CUSTOM_BG_NAME = "custom_bg.webp"
    private const val MAX_EDGE_PX = 2400

    fun wallpaperFile(context: Context): File =
        File(File(context.filesDir, WALLPAPER_DIR), CUSTOM_BG_NAME)

    /**
     * Decodes a picked image URI safely (respecting EXIF orientation on API 28+),
     * downscales so longest edge <= 2400px, saves to filesDir/wallpaper/custom_bg.webp,
     * and computes luminance + dominant accent color.
     */
    suspend fun saveCustomWallpaper(context: Context, sourceUri: Uri): Result<WallpaperAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeScaledBitmap(context, sourceUri)
                val analysis = sampleBitmap(bitmap)

                val outFile = wallpaperFile(context)
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { stream ->
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    check(bitmap.compress(format, 88, stream)) { "压缩保存壁纸失败" }
                }
                bitmap.recycle()

                AppearanceRepository.update(context) { current ->
                    current.copy(
                        backdropMode = BackdropMode.CUSTOM_IMAGE,
                        hasCustomWallpaper = true,
                        customWallpaperVersion = System.currentTimeMillis(),
                        wallpaperLuminance = analysis.luminance,
                        wallpaperDominantArgb = analysis.dominantArgb
                    )
                }
                analysis
            }
        }

    suspend fun clearCustomWallpaper(context: Context) = withContext(Dispatchers.IO) {
        val file = wallpaperFile(context)
        if (file.exists()) {
            file.delete()
        }
        AppearanceRepository.update(context) { current ->
            current.copy(
                backdropMode = if (current.backdropMode == BackdropMode.CUSTOM_IMAGE) {
                    BackdropMode.ALBUM_FLOW
                } else {
                    current.backdropMode
                },
                hasCustomWallpaper = false,
                customWallpaperVersion = System.currentTimeMillis()
            )
        }
    }

    fun sampleBitmap(bitmap: Bitmap): WallpaperAnalysis {
        val sampleSize = 64
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
        val pixels = IntArray(sampleSize * sampleSize)
        scaled.getPixels(pixels, 0, sampleSize, 0, 0, sampleSize, sampleSize)
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return WallpaperReadability.analyzePixels(pixels)
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                val longest = maxOf(width, height)
                if (longest > MAX_EDGE_PX) {
                    val ratio = MAX_EDGE_PX.toFloat() / longest.toFloat()
                    decoder.setTargetSize(
                        (width * ratio).toInt().coerceAtLeast(1),
                        (height * ratio).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sample > MAX_EDGE_PX * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: error("无法读取所选图片")

            val rawLongest = maxOf(raw.width, raw.height)
            if (rawLongest > MAX_EDGE_PX) {
                val ratio = MAX_EDGE_PX.toFloat() / rawLongest.toFloat()
                val resized = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * ratio).toInt().coerceAtLeast(1),
                    (raw.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (resized !== raw) raw.recycle()
                resized
            } else {
                raw
            }
        }
    }
}
