package com.rcmiku.music.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class CustomLyricFontState(
    val filePath: String = "",
    val displayName: String = "",
    val revision: Long = 0L
) {
    val isCustom: Boolean get() = filePath.isNotBlank() && displayName.isNotBlank()
}

/**
 * Pure validation helpers for imported lyric font files (JVM unit-test friendly).
 */
object CustomLyricFontValidator {

    const val MAX_FONT_BYTES: Long = 30L * 1024L * 1024L
    private val ALLOWED_EXTENSIONS = setOf("ttf", "otf", "ttc")

    fun hasAllowedExtension(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return ext in ALLOWED_EXTENSIONS
    }

    fun isSizeAllowed(byteCount: Long): Boolean = byteCount in 1L..MAX_FONT_BYTES

    /**
     * Checks common SFNT/TTC font magic headers:
     * - TrueType: `00 01 00 00` or `true` (`74 72 75 65`)
     * - OpenType CFF: `OTTO` (`4F 54 54 4F`)
     * - TrueType Collection: `ttcf` (`74 74 63 66`)
     */
    fun hasValidFontMagicHeader(header: ByteArray): Boolean {
        if (header.size < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF

        val isTtfNumeric = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val isTtfApple = b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65 // "true"
        val isOtfCff = b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F // "OTTO"
        val isTtc = b0 == 0x74 && b1 == 0x74 && b2 == 0x63 && b3 == 0x66 // "ttcf"
        return isTtfNumeric || isTtfApple || isOtfCff || isTtc
    }
}

/**
 * Safe persistent store for user-imported `.ttf` / `.otf` / `.ttc` lyric fonts.
 * Caches resolved Android [Typeface] and Compose [FontFamily] keyed by `path + revision`.
 */
object CustomLyricFontStore {

    val SAF_MIME_TYPES: Array<String> = arrayOf(
        "font/ttf",
        "font/otf",
        "application/x-font-ttf",
        "application/x-font-otf",
        "application/octet-stream",
        "*/*"
    )

    private const val FONT_DIR_NAME = "lyric_fonts"
    private val fontPathKey = stringPreferencesKey("custom_lyric_font_path")
    private val fontNameKey = stringPreferencesKey("custom_lyric_font_name")
    private val fontRevisionKey = longPreferencesKey("custom_lyric_font_revision")

    @Volatile
    private var cachedKey: String? = null
    @Volatile
    private var cachedTypeface: Typeface? = null
    @Volatile
    private var cachedBoldTypeface: Typeface? = null
    @Volatile
    private var cachedFontFamily: FontFamily? = null

    fun observeFontState(context: Context): Flow<CustomLyricFontState> =
        context.dataStore.data
            .map { prefs ->
                CustomLyricFontState(
                    filePath = prefs[fontPathKey].orEmpty(),
                    displayName = prefs[fontNameKey].orEmpty(),
                    revision = prefs[fontRevisionKey] ?: 0L
                )
            }
            .distinctUntilChanged()

    suspend fun getFontState(context: Context): CustomLyricFontState =
        observeFontState(context).first()

    fun resolveAndroidTypeface(
        context: Context,
        state: CustomLyricFontState,
        bold: Boolean = false
    ): Typeface? {
        if (!state.isCustom) return null
        ensureCache(state)
        return if (bold) cachedBoldTypeface ?: cachedTypeface else cachedTypeface
    }

    fun resolveComposeFontFamily(
        context: Context,
        state: CustomLyricFontState
    ): FontFamily? {
        if (!state.isCustom) return null
        ensureCache(state)
        return cachedFontFamily
    }

    suspend fun resolveCurrentAndroidTypeface(
        context: Context,
        bold: Boolean = false
    ): Typeface? = resolveAndroidTypeface(context, getFontState(context), bold)

    @Synchronized
    private fun ensureCache(state: CustomLyricFontState) {
        val key = "${state.filePath}#${state.revision}"
        if (cachedKey == key) return
        val file = File(state.filePath)
        if (!file.isFile || file.length() <= 0L) {
            cachedKey = key
            cachedTypeface = null
            cachedBoldTypeface = null
            cachedFontFamily = null
            return
        }
        val parsed = runCatching { Typeface.createFromFile(file) }.getOrNull()
        cachedKey = key
        cachedTypeface = parsed
        cachedBoldTypeface = parsed?.let { runCatching { Typeface.create(it, Typeface.BOLD) }.getOrNull() ?: it }
        cachedFontFamily = parsed?.let { FontFamily(it) }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<CustomLyricFontState> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val displayName = queryDisplayName(appCtx, uri).orEmpty().ifBlank { "custom_font.ttf" }
        if (!CustomLyricFontValidator.hasAllowedExtension(displayName)) {
            return@withContext Result.failure(
                IllegalArgumentException("请选择 .ttf 或 .otf 格式的字体文件")
            )
        }

        val fontDir = File(appCtx.filesDir, FONT_DIR_NAME).apply { mkdirs() }
        val tmpFile = File(fontDir, "import_tmp")
        if (tmpFile.exists()) tmpFile.delete()

        val result = runCatching {
            val input = appCtx.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("无法读取所选字体文件")
            var totalBytes = 0L
            input.use { src ->
                FileOutputStream(tmpFile).use { dst ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > CustomLyricFontValidator.MAX_FONT_BYTES) {
                            throw IllegalArgumentException("字体文件超过 30 MB 上限，请选择更轻量的字体")
                        }
                        dst.write(buffer, 0, read)
                    }
                    dst.flush()
                }
            }
            if (!CustomLyricFontValidator.isSizeAllowed(totalBytes)) {
                throw IllegalArgumentException("所选字体文件为空")
            }

            val header = ByteArray(4)
            tmpFile.inputStream().use { it.read(header) }
            if (!CustomLyricFontValidator.hasValidFontMagicHeader(header)) {
                throw IllegalArgumentException("文件不是有效的 TTF/OTF/TTC 字体")
            }

            // Real Android Typeface parse verification before swapping in.
            val verify = Typeface.createFromFile(tmpFile)
                ?: throw IllegalArgumentException("系统无法解析该字体文件")
            val verifyBold = runCatching { Typeface.create(verify, Typeface.BOLD) }.getOrNull() ?: verify

            val ext = displayName.substringAfterLast('.', "ttf").lowercase()
            val revision = System.currentTimeMillis()
            val targetFile = File(fontDir, "custom_font_$revision.$ext")
            val oldPath = getFontState(appCtx).filePath

            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }

            val newState = CustomLyricFontState(
                filePath = targetFile.absolutePath,
                displayName = displayName,
                revision = revision
            )
            synchronized(this@CustomLyricFontStore) {
                cachedKey = "${newState.filePath}#${newState.revision}"
                cachedTypeface = verify
                cachedBoldTypeface = verifyBold
                cachedFontFamily = FontFamily(verify)
            }
            appCtx.dataStore.edit { prefs ->
                prefs[fontPathKey] = newState.filePath
                prefs[fontNameKey] = newState.displayName
                prefs[fontRevisionKey] = newState.revision
            }

            // Clean up any previous font files safely after commit.
            if (oldPath.isNotBlank() && oldPath != targetFile.absolutePath) {
                runCatching { File(oldPath).delete() }
            }
            fontDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("custom_font_") && f.absolutePath != targetFile.absolutePath) {
                    runCatching { f.delete() }
                }
            }
            newState
        }

        if (result.isFailure) {
            runCatching { tmpFile.delete() }
        }
        result
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val oldPath = getFontState(appCtx).filePath
        appCtx.dataStore.edit { prefs ->
            prefs.remove(fontPathKey)
            prefs.remove(fontNameKey)
            prefs[fontRevisionKey] = System.currentTimeMillis()
        }
        synchronized(this@CustomLyricFontStore) {
            cachedKey = null
            cachedTypeface = null
            cachedBoldTypeface = null
            cachedFontFamily = null
        }
        if (oldPath.isNotBlank()) {
            runCatching { File(oldPath).delete() }
        }
        val fontDir = File(appCtx.filesDir, FONT_DIR_NAME)
        fontDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }
}
