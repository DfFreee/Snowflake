package com.rcmiku.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheLimitPolicyTest {

    @Test
    fun validatesMbAndGbIncludingOneDecimalAndValuesAboveTwoGb() {
        val gb4 = CacheLimitPolicy.validateCustomLimit(
            rawInput = "4",
            unit = CacheSizeUnit.GB,
            currentUsedBytes = 512L * CacheLimitPolicy.BYTES_PER_MB,
            availableDeviceBytes = 20L * CacheLimitPolicy.BYTES_PER_GB
        )
        assertTrue(gb4 is CacheLimitValidation.Valid)
        gb4 as CacheLimitValidation.Valid
        assertEquals(4L * CacheLimitPolicy.BYTES_PER_GB, gb4.bytes)
        assertEquals(0L, gb4.estimatedEvictBytes)
        assertFalse(gb4.exceedsFreeSpace)

        val gb85 = CacheLimitPolicy.validateCustomLimit(
            rawInput = "8.5",
            unit = CacheSizeUnit.GB,
            currentUsedBytes = 0L,
            availableDeviceBytes = 5L * CacheLimitPolicy.BYTES_PER_GB
        )
        assertTrue(gb85 is CacheLimitValidation.Valid)
        gb85 as CacheLimitValidation.Valid
        assertEquals((8.5 * CacheLimitPolicy.BYTES_PER_GB).toLong(), gb85.bytes)
        assertTrue(gb85.exceedsFreeSpace)

        val mb128 = CacheLimitPolicy.validateCustomLimit(
            rawInput = "128",
            unit = CacheSizeUnit.MB,
            currentUsedBytes = 300L * CacheLimitPolicy.BYTES_PER_MB,
            availableDeviceBytes = 10L * CacheLimitPolicy.BYTES_PER_GB
        )
        assertTrue(mb128 is CacheLimitValidation.Valid)
        mb128 as CacheLimitValidation.Valid
        assertEquals(CacheLimitPolicy.MIN_CACHE_SIZE_BYTES, mb128.bytes)
        assertEquals(172L * CacheLimitPolicy.BYTES_PER_MB, mb128.estimatedEvictBytes)
    }

    @Test
    fun rejectsBlankLettersNegativeZeroBelowMinTooManyDecimalsAndOverflow() {
        val invalidCases = listOf(
            "" to CacheSizeUnit.GB,
            "   " to CacheSizeUnit.MB,
            "abc" to CacheSizeUnit.GB,
            "-4" to CacheSizeUnit.GB,
            "0" to CacheSizeUnit.GB,
            "0.0" to CacheSizeUnit.GB,
            "127" to CacheSizeUnit.MB,
            "0.1" to CacheSizeUnit.GB,
            "1.25" to CacheSizeUnit.GB,
            "65" to CacheSizeUnit.GB,
            "99999999999999999999" to CacheSizeUnit.GB
        )
        invalidCases.forEach { (raw, unit) ->
            val result = CacheLimitPolicy.validateCustomLimit(
                rawInput = raw,
                unit = unit,
                currentUsedBytes = 0L,
                availableDeviceBytes = 100L * CacheLimitPolicy.BYTES_PER_GB
            )
            assertTrue("Expected invalid for '$raw' $unit, got $result", result is CacheLimitValidation.Invalid)
        }
    }

    @Test
    fun formatsAndEstimatesEvictionAndInitialDraftCleanly() {
        assertEquals("4 GB", CacheLimitPolicy.formatBytes(4L * CacheLimitPolicy.BYTES_PER_GB))
        assertEquals("8.5 GB", CacheLimitPolicy.formatBytes((8.5 * CacheLimitPolicy.BYTES_PER_GB).toLong()))
        assertEquals("1.5 GB", CacheLimitPolicy.formatBytes((1.5 * CacheLimitPolicy.BYTES_PER_GB).toLong()))
        assertEquals("512 MB", CacheLimitPolicy.formatBytes(512L * CacheLimitPolicy.BYTES_PER_MB))
        assertEquals("0 MB", CacheLimitPolicy.formatBytes(0L))

        assertEquals(
            200L * CacheLimitPolicy.BYTES_PER_MB,
            CacheLimitPolicy.computeEvictionEstimateBytes(
                currentUsedBytes = 500L * CacheLimitPolicy.BYTES_PER_MB,
                targetMaxBytes = 300L * CacheLimitPolicy.BYTES_PER_MB
            )
        )
        assertEquals(
            0L,
            CacheLimitPolicy.computeEvictionEstimateBytes(
                currentUsedBytes = 300L * CacheLimitPolicy.BYTES_PER_MB,
                targetMaxBytes = 500L * CacheLimitPolicy.BYTES_PER_MB
            )
        )

        assertEquals("8.5" to CacheSizeUnit.GB, CacheLimitPolicy.toInitialDraft((8.5 * CacheLimitPolicy.BYTES_PER_GB).toLong()))
        assertEquals("512" to CacheSizeUnit.MB, CacheLimitPolicy.toInitialDraft(512L * CacheLimitPolicy.BYTES_PER_MB))
        assertFalse(CacheLimitPolicy.isPresetSize(4L * CacheLimitPolicy.BYTES_PER_GB))
        assertTrue(CacheLimitPolicy.isPresetSize(2L * CacheLimitPolicy.BYTES_PER_GB))
    }
}
