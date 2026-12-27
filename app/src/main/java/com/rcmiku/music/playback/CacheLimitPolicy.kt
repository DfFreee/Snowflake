package com.rcmiku.music.playback

import android.os.StatFs
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

enum class CacheSizeUnit(val label: String) {
    GB("GB"),
    MB("MB")
}

sealed class CacheLimitValidation {
    data class Valid(
        val bytes: Long,
        val estimatedEvictBytes: Long,
        val exceedsFreeSpace: Boolean
    ) : CacheLimitValidation()

    data class Invalid(
        val errorMessage: String
    ) : CacheLimitValidation()
}

/**
 * Pure JVM-testable rules for custom audio cache limits (Issue #7).
 */
object CacheLimitPolicy {

    const val BYTES_PER_MB: Long = 1024L * 1024L
    const val BYTES_PER_GB: Long = 1024L * 1024L * 1024L
    const val MIN_CACHE_SIZE_BYTES: Long = 128L * BYTES_PER_MB
    const val MAX_CACHE_SIZE_BYTES: Long = 64L * BYTES_PER_GB

    val PRESET_SIZES_BYTES: List<Long> = listOf(128L, 256L, 512L, 1024L, 2048L)
        .map { it * BYTES_PER_MB }

    private val NUMERIC_PATTERN = Regex("^\\d+(\\.\\d)?$")
    private val MAX_LONG_DECIMAL = BigDecimal.valueOf(Long.MAX_VALUE)
    private val MAX_CACHE_DECIMAL = BigDecimal.valueOf(MAX_CACHE_SIZE_BYTES)

    fun isPresetSize(bytes: Long): Boolean = bytes in PRESET_SIZES_BYTES

    fun computeEvictionEstimateBytes(currentUsedBytes: Long, targetMaxBytes: Long): Long {
        if (currentUsedBytes <= 0L || targetMaxBytes <= 0L) return 0L
        return (currentUsedBytes - targetMaxBytes).coerceAtLeast(0L)
    }

    fun validateCustomLimit(
        rawInput: String,
        unit: CacheSizeUnit,
        currentUsedBytes: Long,
        availableDeviceBytes: Long?
    ): CacheLimitValidation {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return CacheLimitValidation.Invalid("请输入缓存上限数值")
        }
        if (trimmed.startsWith("-")) {
            return CacheLimitValidation.Invalid("缓存上限不能为负数")
        }
        if (!NUMERIC_PATTERN.matches(trimmed)) {
            return if (trimmed.contains('.')) {
                CacheLimitValidation.Invalid("最多支持一位小数（例如 4 或 8.5）")
            } else {
                CacheLimitValidation.Invalid("请输入有效的数字")
            }
        }

        val decimalValue = runCatching { BigDecimal(trimmed) }.getOrNull()
            ?: return CacheLimitValidation.Invalid("请输入有效的数字")
        if (decimalValue.compareTo(BigDecimal.ZERO) <= 0) {
            return CacheLimitValidation.Invalid("缓存上限必须大于 0")
        }

        val multiplier = BigDecimal.valueOf(
            when (unit) {
                CacheSizeUnit.GB -> BYTES_PER_GB
                CacheSizeUnit.MB -> BYTES_PER_MB
            }
        )
        val exactBytes = decimalValue.multiply(multiplier).setScale(0, RoundingMode.HALF_UP)
        if (exactBytes.compareTo(MAX_LONG_DECIMAL) > 0 || exactBytes.compareTo(MAX_CACHE_DECIMAL) > 0) {
            return CacheLimitValidation.Invalid("数值过大，最高支持 64 GB")
        }

        val bytes = exactBytes.longValueExact()
        if (bytes < MIN_CACHE_SIZE_BYTES) {
            return CacheLimitValidation.Invalid("缓存上限不能小于 128 MB")
        }

        val evictBytes = computeEvictionEstimateBytes(currentUsedBytes, bytes)
        val exceedsFree = availableDeviceBytes != null &&
            availableDeviceBytes > 0L &&
            bytes > availableDeviceBytes

        return CacheLimitValidation.Valid(
            bytes = bytes,
            estimatedEvictBytes = evictBytes,
            exceedsFreeSpace = exceedsFree
        )
    }

    fun formatBytes(bytes: Long): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        val megabytes = safeBytes / BYTES_PER_MB.toDouble()
        return if (megabytes >= 1024.0) {
            val gigabytes = megabytes / 1024.0
            val roundedTenths = Math.round(gigabytes * 10.0) / 10.0
            if (roundedTenths % 1.0 == 0.0) {
                "${roundedTenths.toLong()} GB"
            } else {
                String.format(Locale.US, "%.1f GB", roundedTenths)
            }
        } else {
            if (megabytes > 0.0 && megabytes < 10.0) {
                String.format(Locale.US, "%.1f MB", megabytes)
            } else {
                "${megabytes.toLong()} MB"
            }
        }
    }

    fun toInitialDraft(bytes: Long): Pair<String, CacheSizeUnit> {
        val safe = bytes.coerceAtLeast(MIN_CACHE_SIZE_BYTES)
        val gb = safe.toDouble() / BYTES_PER_GB.toDouble()
        val gbTenths = Math.round(gb * 10.0) / 10.0
        val reconstructedFromGb = Math.round(gbTenths * BYTES_PER_GB)
        return if (safe >= BYTES_PER_GB && kotlin.math.abs(reconstructedFromGb - safe) <= BYTES_PER_MB) {
            val text = if (gbTenths % 1.0 == 0.0) {
                gbTenths.toLong().toString()
            } else {
                String.format(Locale.US, "%.1f", gbTenths)
            }
            text to CacheSizeUnit.GB
        } else {
            val mb = Math.round(safe.toDouble() / BYTES_PER_MB.toDouble())
            mb.toString() to CacheSizeUnit.MB
        }
    }

    fun queryAvailableStorageBytes(dir: File): Long? {
        return runCatching {
            StatFs(dir.absolutePath).availableBytes.takeIf { it >= 0L }
        }.getOrNull()
    }
}
