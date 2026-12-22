package com.rcmiku.music.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

object QrCodeUtils {
    const val NETEASE_PACKAGE_NAME = "com.netease.cloudmusic"

    fun buildQrLoginUrl(unikey: String): String =
        "https://music.163.com/login?codekey=$unikey"

    fun buildQrChainId(deviceId: String, timestampMs: Long = System.currentTimeMillis()): String =
        "v1_${deviceId}_pc_login_$timestampMs"

    fun buildQrLoginUrl(
        unikey: String,
        deviceId: String,
        timestampMs: Long = System.currentTimeMillis()
    ): String =
        "https://music.163.com/login?codekey=$unikey&chainId=${buildQrChainId(deviceId, timestampMs)}"

    fun encodeQrMatrix(content: String, size: Int = 256): BitMatrix {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
        )
        return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    }

    fun renderQrBitmap(content: String, sizePx: Int = 960): Bitmap {
        val matrix = encodeQrMatrix(content, size = 0)
        val matrixWidth = matrix.width
        val matrixHeight = matrix.height
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val quietZonePx = sizePx * 0.08f
        val drawSize = sizePx - quietZonePx * 2f
        val moduleSize = drawSize / maxOf(matrixWidth, matrixHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        val radius = moduleSize * 0.16f
        for (y in 0 until matrixHeight) {
            for (x in 0 until matrixWidth) {
                if (matrix.get(x, y)) {
                    val left = quietZonePx + x * moduleSize
                    val top = quietZonePx + y * moduleSize
                    val rect = RectF(left, top, left + moduleSize, top + moduleSize)
                    canvas.drawRoundRect(rect, radius, radius, paint)
                }
            }
        }
        return bitmap
    }

    fun saveQrToGallery(context: Context, content: String): Result<String> = runCatching {
        val bitmap = renderQrBitmap(content)
        val fileName = "Snowflake_QR_${System.currentTimeMillis()}.png"
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/Snowflake"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建相册图片")
            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        error("二维码图片编码失败")
                    }
                } ?: error("无法写入相册文件")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            "已保存到相册 Pictures/Snowflake"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "Snowflake"
            ).apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    error("二维码图片编码失败")
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, outFile.absolutePath)
            }
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            "已保存到相册 Pictures/Snowflake"
        }
    }

    fun launchNeteaseCloudMusic(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(NETEASE_PACKAGE_NAME)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launchIntent) }.isSuccess
        } else {
            false
        }
    }
}
