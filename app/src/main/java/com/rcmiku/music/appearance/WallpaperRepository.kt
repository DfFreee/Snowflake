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
    private const val SOURCE_BG_NAME = "custom_bg_source.webp"
    private const val CUSTOM_BG_NAME = "custom_bg.webp"
    private const val LEGACY_BLURRED_BG_NAME = "custom_bg_blur.webp"
    private const val WALLPAPER_BLURRED_BG_NAME = "custom_bg_wallpaper_blur.webp"
    private const val GLASS_BLURRED_BG_NAME = "custom_bg_glass_blur.webp"
    private const val MAX_SOURCE_EDGE_PX = 3000
    private const val MAX_FINAL_EDGE_PX = 2400

    fun sourceFile(context: Context): File =
        File(File(context.filesDir, WALLPAPER_DIR), SOURCE_BG_NAME)

    fun wallpaperFile(context: Context): File =
        File(File(context.filesDir, WALLPAPER_DIR), CUSTOM_BG_NAME)

    fun wallpaperBlurredFile(context: Context): File =
        File(File(context.filesDir, WALLPAPER_DIR), WALLPAPER_BLURRED_BG_NAME)

    fun glassBlurredFile(context: Context): File =
        File(File(context.filesDir, WALLPAPER_DIR), GLASS_BLURRED_BG_NAME)

    private fun legacyBlurredFile(context: Context): File =
        File(File(context.filesDir, WALLPAPER_DIR), LEGACY_BLURRED_BG_NAME)

    fun hasSourceWallpaper(context: Context): Boolean = sourceFile(context).isFile

    /**
     * Step 1 of interactive cropping: safely decode picked image (respecting EXIF on API 28+),
     * cap longest edge <= 3000px, and persist to custom_bg_source.webp.
     */
    suspend fun importSourceImage(context: Context, sourceUri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeScaledBitmap(context, sourceUri, MAX_SOURCE_EDGE_PX)
                val outFile = sourceFile(context)
                saveWebp(bitmap, outFile, quality = 92)
                bitmap.recycle()
                outFile
            }
        }

    /**
     * Step 2 of interactive cropping: crops custom_bg_source.webp using WallpaperCropMath,
     * saves crisp custom_bg.webp + dual downsampled blur caches (wallpaper + frosted glass),
     * and updates metadata.
     */
    suspend fun applyCroppedWallpaper(
        context: Context,
        frameWidth: Float,
        frameHeight: Float,
        userZoom: Float,
        offsetX: Float,
        offsetY: Float,
        wallpaperBlurDp: Float,
        glassBlurDp: Float
    ): Result<WallpaperAnalysis> = withContext(Dispatchers.IO) {
        runCatching {
            val src = sourceFile(context)
            check(src.isFile) { "未找到源壁纸图片" }
            val rawBitmap = BitmapFactory.decodeFile(src.absolutePath)
                ?: error("无法解码源壁纸图片")

            val cropRect = WallpaperCropMath.computeSourceCropRect(
                imageWidth = rawBitmap.width,
                imageHeight = rawBitmap.height,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                userZoom = userZoom,
                offsetX = offsetX,
                offsetY = offsetY
            )

            val croppedRaw = Bitmap.createBitmap(
                rawBitmap,
                cropRect.left,
                cropRect.top,
                cropRect.width,
                cropRect.height
            )
            if (croppedRaw !== rawBitmap) rawBitmap.recycle()

            val finalBitmap = scaleDownIfNeeded(croppedRaw, MAX_FINAL_EDGE_PX)
            if (finalBitmap !== croppedRaw) croppedRaw.recycle()

            val analysis = sampleBitmap(finalBitmap)
            saveWebp(finalBitmap, wallpaperFile(context), quality = 88)
            bakeOrClearBlur(finalBitmap, wallpaperBlurDp, wallpaperBlurredFile(context))
            bakeOrClearBlur(
                finalBitmap,
                BlurSettingsMigration.effectiveGlassCacheBlurDp(wallpaperBlurDp, glassBlurDp),
                glassBlurredFile(context)
            )
            legacyBlurredFile(context).takeIf { it.exists() }?.delete()
            finalBitmap.recycle()

            val stamp = System.currentTimeMillis()
            AppearanceRepository.update(context) { current ->
                current.copy(
                    backdropMode = BackdropMode.CUSTOM_IMAGE,
                    hasCustomWallpaper = true,
                    customWallpaperVersion = stamp,
                    customWallpaperBlurVersion = stamp,
                    customGlassBlurVersion = stamp,
                    wallpaperLuminance = analysis.luminance,
                    wallpaperTopLuminance = analysis.topLuminance,
                    wallpaperMidLuminance = analysis.midLuminance,
                    wallpaperBottomLuminance = analysis.bottomLuminance,
                    wallpaperDominantArgb = analysis.dominantArgb,
                    wallpaperScale = 1.0f,
                    wallpaperOffsetX = 0f,
                    wallpaperOffsetY = 0f
                )
            }
            analysis
        }
    }

    /**
     * Re-bakes the offline wallpaper blur cache shared by BOTH render engines.
     */
    suspend fun regenerateWallpaperBlur(context: Context, wallpaperBlurDp: Float): Boolean =
        withContext(Dispatchers.Default) {
            val crisp = wallpaperFile(context)
            if (!crisp.isFile) return@withContext false
            val bmp = BitmapFactory.decodeFile(crisp.absolutePath) ?: return@withContext false
            try {
                bakeOrClearBlur(bmp, wallpaperBlurDp, wallpaperBlurredFile(context))
                AppearanceRepository.update(context) { current ->
                    current.copy(customWallpaperBlurVersion = System.currentTimeMillis())
                }
                true
            } catch (_: Exception) {
                false
            } finally {
                bmp.recycle()
            }
        }

    /**
     * Re-bakes the offline frosted glass blur cache used by SMOOTH_PREBLURRED window-aligned cards.
     */
    suspend fun regenerateGlassBlur(
        context: Context,
        wallpaperBlurDp: Float,
        glassBlurDp: Float
    ): Boolean = withContext(Dispatchers.Default) {
        val crisp = wallpaperFile(context)
        if (!crisp.isFile) return@withContext false
        val bmp = BitmapFactory.decodeFile(crisp.absolutePath) ?: return@withContext false
        try {
            val effective = BlurSettingsMigration.effectiveGlassCacheBlurDp(wallpaperBlurDp, glassBlurDp)
            bakeOrClearBlur(bmp, effective, glassBlurredFile(context))
            AppearanceRepository.update(context) { current ->
                current.copy(customGlassBlurVersion = System.currentTimeMillis())
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Re-bakes both wallpaper and glass blur caches from a single decode of custom_bg.webp.
     */
    suspend fun regenerateAllBlurs(
        context: Context,
        wallpaperBlurDp: Float,
        glassBlurDp: Float
    ): Boolean = withContext(Dispatchers.Default) {
        val crisp = wallpaperFile(context)
        if (!crisp.isFile) return@withContext false
        val bmp = BitmapFactory.decodeFile(crisp.absolutePath) ?: return@withContext false
        try {
            bakeOrClearBlur(bmp, wallpaperBlurDp, wallpaperBlurredFile(context))
            val effective = BlurSettingsMigration.effectiveGlassCacheBlurDp(wallpaperBlurDp, glassBlurDp)
            bakeOrClearBlur(bmp, effective, glassBlurredFile(context))
            legacyBlurredFile(context).takeIf { it.exists() }?.delete()
            val stamp = System.currentTimeMillis()
            AppearanceRepository.update(context) { current ->
                current.copy(
                    customWallpaperBlurVersion = stamp,
                    customGlassBlurVersion = stamp
                )
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            bmp.recycle()
        }
    }

    suspend fun clearCustomWallpaper(context: Context) = withContext(Dispatchers.IO) {
        listOf(
            sourceFile(context),
            wallpaperFile(context),
            wallpaperBlurredFile(context),
            glassBlurredFile(context),
            legacyBlurredFile(context)
        ).forEach { f ->
            if (f.exists()) f.delete()
        }
        val stamp = System.currentTimeMillis()
        AppearanceRepository.update(context) { current ->
            current.copy(
                backdropMode = if (current.backdropMode == BackdropMode.CUSTOM_IMAGE) {
                    BackdropMode.ALBUM_FLOW
                } else {
                    current.backdropMode
                },
                hasCustomWallpaper = false,
                customWallpaperVersion = stamp,
                customWallpaperBlurVersion = stamp,
                customGlassBlurVersion = stamp
            )
        }
    }

    private fun bakeOrClearBlur(source: Bitmap, blurRadiusDp: Float, outFile: File) {
        if (blurRadiusDp <= 0.5f) {
            if (outFile.exists()) outFile.delete()
            return
        }
        generateAndSaveBlur(source, blurRadiusDp, outFile)
    }

    private fun generateAndSaveBlur(source: Bitmap, blurRadiusDp: Float, outFile: File) {
        val dims = PreblurredWallpaper.computeDownsampledSize(source.width, source.height, maxEdge = 420)
        val downsampled = Bitmap.createScaledBitmap(source, dims.width, dims.height, true)
        val pixels = IntArray(dims.width * dims.height)
        downsampled.getPixels(pixels, 0, dims.width, 0, 0, dims.width, dims.height)
        if (downsampled !== source) downsampled.recycle()

        val radius = PreblurredWallpaper.radiusForDownsampled(blurRadiusDp)
        val blurredPixels = PreblurredWallpaper.boxBlurArgb(pixels, dims.width, dims.height, radius, passes = 3)
        val outBitmap = Bitmap.createBitmap(dims.width, dims.height, Bitmap.Config.ARGB_8888)
        outBitmap.setPixels(blurredPixels, 0, dims.width, 0, 0, dims.width, dims.height)
        saveWebp(outBitmap, outFile, quality = 86)
        outBitmap.recycle()
    }

    suspend fun backfillZoneLuminancesIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val crisp = wallpaperFile(context)
        if (!crisp.isFile) return@withContext
        val bmp = BitmapFactory.decodeFile(crisp.absolutePath) ?: return@withContext
        try {
            val analysis = sampleBitmap(bmp)
            AppearanceRepository.update(context) { current ->
                current.copy(
                    wallpaperLuminance = analysis.luminance,
                    wallpaperTopLuminance = analysis.topLuminance,
                    wallpaperMidLuminance = analysis.midLuminance,
                    wallpaperBottomLuminance = analysis.bottomLuminance,
                    wallpaperDominantArgb = analysis.dominantArgb
                )
            }
        } finally {
            bmp.recycle()
        }
    }

    fun sampleBitmap(bitmap: Bitmap): WallpaperAnalysis {
        val sampleSize = 64
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
        val pixels = IntArray(sampleSize * sampleSize)
        scaled.getPixels(pixels, 0, sampleSize, 0, 0, sampleSize, sampleSize)
        if (scaled !== bitmap) scaled.recycle()
        return WallpaperReadability.analyzePixelsZoned(pixels, sampleSize, sampleSize)
    }

    private fun saveWebp(bitmap: Bitmap, outFile: File, quality: Int) {
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { stream ->
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            check(bitmap.compress(format, quality, stream)) { "压缩保存壁纸失败" }
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > maxEdge) {
                    val ratio = maxEdge.toFloat() / longest.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * ratio).toInt().coerceAtLeast(1),
                        (info.size.height * ratio).toInt().coerceAtLeast(1)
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
            while (longest / sample > maxEdge * 2) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: error("无法读取所选图片")
            scaleDownIfNeeded(raw, maxEdge).also { if (it !== raw) raw.recycle() }
        }
    }
}
