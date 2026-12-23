package com.rcmiku.music.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import androidx.datastore.preferences.core.Preferences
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

data class CustomLyricFontSetState(
    val general: CustomLyricFontState = CustomLyricFontState(),
    val latin: CustomLyricFontState = CustomLyricFontState(),
    val jpKr: CustomLyricFontState = CustomLyricFontState()
) {
    fun slotState(slot: LyricFontSlot): CustomLyricFontState = when (slot) {
        LyricFontSlot.GENERAL_CJK -> general
        LyricFontSlot.LATIN_EN -> latin
        LyricFontSlot.JP_KR -> jpKr
    }

    val configuredCount: Int
        get() = listOf(general, latin, jpKr).count { it.isCustom }

    val anyCustom: Boolean get() = configuredCount > 0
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
 * Safe persistent 3-slot store for user-imported `.ttf` / `.otf` / `.ttc` lyric fonts
 * (`GENERAL_CJK`, `LATIN_EN`, `JP_KR`). Auto-migrates the legacy single-font key into `GENERAL_CJK`.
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

    // Legacy single-font keys (auto-mapped into GENERAL_CJK)
    private val legacyFontPathKey = stringPreferencesKey("custom_lyric_font_path")
    private val legacyFontNameKey = stringPreferencesKey("custom_lyric_font_name")
    private val legacyFontRevisionKey = longPreferencesKey("custom_lyric_font_revision")

    private fun pathKey(slot: LyricFontSlot): Preferences.Key<String> =
        stringPreferencesKey("custom_lyric_font_${slot.storageKey}_path")

    private fun nameKey(slot: LyricFontSlot): Preferences.Key<String> =
        stringPreferencesKey("custom_lyric_font_${slot.storageKey}_name")

    private fun revisionKey(slot: LyricFontSlot): Preferences.Key<Long> =
        longPreferencesKey("custom_lyric_font_${slot.storageKey}_revision")

    private data class CachedSlotFont(
        val key: String,
        val regular: Typeface?,
        val bold: Typeface?,
        val composeFamily: FontFamily?
    )

    private val slotCache = mutableMapOf<LyricFontSlot, CachedSlotFont>()

    fun observeFontSet(context: Context): Flow<CustomLyricFontSetState> =
        context.dataStore.data
            .map { prefs -> readSetFrom(prefs) }
            .distinctUntilChanged()

    fun observeFontState(context: Context): Flow<CustomLyricFontState> =
        observeFontSet(context).map { it.general }.distinctUntilChanged()

    suspend fun getFontSet(context: Context): CustomLyricFontSetState =
        observeFontSet(context).first()

    suspend fun getFontState(context: Context): CustomLyricFontState =
        getFontSet(context).general

    private fun readSetFrom(prefs: Preferences): CustomLyricFontSetState {
        val generalPath = prefs[pathKey(LyricFontSlot.GENERAL_CJK)]
            ?: prefs[legacyFontPathKey].orEmpty()
        val generalName = prefs[nameKey(LyricFontSlot.GENERAL_CJK)]
            ?: prefs[legacyFontNameKey].orEmpty()
        val generalRev = prefs[revisionKey(LyricFontSlot.GENERAL_CJK)]
            ?: prefs[legacyFontRevisionKey] ?: 0L

        return CustomLyricFontSetState(
            general = CustomLyricFontState(generalPath, generalName, generalRev),
            latin = CustomLyricFontState(
                filePath = prefs[pathKey(LyricFontSlot.LATIN_EN)].orEmpty(),
                displayName = prefs[nameKey(LyricFontSlot.LATIN_EN)].orEmpty(),
                revision = prefs[revisionKey(LyricFontSlot.LATIN_EN)] ?: 0L
            ),
            jpKr = CustomLyricFontState(
                filePath = prefs[pathKey(LyricFontSlot.JP_KR)].orEmpty(),
                displayName = prefs[nameKey(LyricFontSlot.JP_KR)].orEmpty(),
                revision = prefs[revisionKey(LyricFontSlot.JP_KR)] ?: 0L
            )
        )
    }

    fun resolveAndroidTypeface(
        slot: LyricFontSlot,
        state: CustomLyricFontState,
        bold: Boolean = false
    ): Typeface? {
        if (!state.isCustom) return null
        val cached = ensureSlotCache(slot, state)
        return if (bold) cached.bold ?: cached.regular else cached.regular
    }

    fun resolveAndroidTypeface(
        context: Context,
        state: CustomLyricFontState,
        bold: Boolean = false
    ): Typeface? = resolveAndroidTypeface(LyricFontSlot.GENERAL_CJK, state, bold)

    fun resolveComposeFontFamily(
        slot: LyricFontSlot,
        state: CustomLyricFontState
    ): FontFamily? {
        if (!state.isCustom) return null
        return ensureSlotCache(slot, state).composeFamily
    }

    fun resolveComposeFontFamily(
        context: Context,
        state: CustomLyricFontState
    ): FontFamily? = resolveComposeFontFamily(LyricFontSlot.GENERAL_CJK, state)

    @Synchronized
    private fun ensureSlotCache(slot: LyricFontSlot, state: CustomLyricFontState): CachedSlotFont {
        val key = "${state.filePath}#${state.revision}"
        val existing = slotCache[slot]
        if (existing != null && existing.key == key) return existing

        val file = File(state.filePath)
        val parsed = if (file.isFile && file.length() > 0L) {
            runCatching { Typeface.createFromFile(file) }.getOrNull()
        } else null
        val bold = parsed?.let { runCatching { Typeface.create(it, Typeface.BOLD) }.getOrNull() ?: it }
        val family = parsed?.let { FontFamily(it) }
        return CachedSlotFont(key, parsed, bold, family).also { slotCache[slot] = it }
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        slot: LyricFontSlot = LyricFontSlot.GENERAL_CJK
    ): Result<CustomLyricFontState> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val displayName = queryDisplayName(appCtx, uri).orEmpty().ifBlank { "custom_font.ttf" }
        if (!CustomLyricFontValidator.hasAllowedExtension(displayName)) {
            return@withContext Result.failure(
                IllegalArgumentException("请选择 .ttf 或 .otf 格式的字体文件")
            )
        }

        val fontDir = File(appCtx.filesDir, FONT_DIR_NAME).apply { mkdirs() }
        val tmpFile = File(fontDir, "import_tmp_${slot.storageKey}")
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

            val verify = Typeface.createFromFile(tmpFile)
                ?: throw IllegalArgumentException("系统无法解析该字体文件")
            val verifyBold = runCatching { Typeface.create(verify, Typeface.BOLD) }.getOrNull() ?: verify

            val ext = displayName.substringAfterLast('.', "ttf").lowercase()
            val revision = System.currentTimeMillis()
            val targetFile = File(fontDir, "${slot.filePrefix}$revision.$ext")
            val oldPath = getFontSet(appCtx).slotState(slot).filePath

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
                slotCache[slot] = CachedSlotFont(
                    key = "${newState.filePath}#${newState.revision}",
                    regular = verify,
                    bold = verifyBold,
                    composeFamily = FontFamily(verify)
                )
            }
            appCtx.dataStore.edit { prefs ->
                prefs[pathKey(slot)] = newState.filePath
                prefs[nameKey(slot)] = newState.displayName
                prefs[revisionKey(slot)] = newState.revision
                if (slot == LyricFontSlot.GENERAL_CJK) {
                    prefs.remove(legacyFontPathKey)
                    prefs.remove(legacyFontNameKey)
                    prefs.remove(legacyFontRevisionKey)
                }
            }

            if (oldPath.isNotBlank() && oldPath != targetFile.absolutePath) {
                runCatching { File(oldPath).delete() }
            }
            fontDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(slot.filePrefix) && f.absolutePath != targetFile.absolutePath) {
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

    suspend fun clear(
        context: Context,
        slot: LyricFontSlot = LyricFontSlot.GENERAL_CJK
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val oldPath = getFontSet(appCtx).slotState(slot).filePath
        appCtx.dataStore.edit { prefs ->
            prefs.remove(pathKey(slot))
            prefs.remove(nameKey(slot))
            prefs[revisionKey(slot)] = System.currentTimeMillis()
            if (slot == LyricFontSlot.GENERAL_CJK) {
                prefs.remove(legacyFontPathKey)
                prefs.remove(legacyFontNameKey)
                prefs.remove(legacyFontRevisionKey)
            }
        }
        synchronized(this@CustomLyricFontStore) {
            slotCache.remove(slot)
        }
        if (oldPath.isNotBlank()) {
            runCatching { File(oldPath).delete() }
        }
        val fontDir = File(appCtx.filesDir, FONT_DIR_NAME)
        fontDir.listFiles()?.forEach { f ->
            if (f.name.startsWith(slot.filePrefix) || (slot == LyricFontSlot.GENERAL_CJK && f.name.startsWith("custom_font_"))) {
                runCatching { f.delete() }
            }
        }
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
