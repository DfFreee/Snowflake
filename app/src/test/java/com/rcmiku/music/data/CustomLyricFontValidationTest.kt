package com.rcmiku.music.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomLyricFontValidationTest {

    @Test
    fun acceptsOnlyAllowedFontExtensionsCaseInsensitively() {
        assertTrue(CustomLyricFontValidator.hasAllowedExtension("LXGWWenKai-Regular.ttf"))
        assertTrue(CustomLyricFontValidator.hasAllowedExtension("HarmonyOS_Sans.OTF"))
        assertTrue(CustomLyricFontValidator.hasAllowedExtension("NotoSansCJK.ttc"))
        assertFalse(CustomLyricFontValidator.hasAllowedExtension("lyrics.lrc"))
        assertFalse(CustomLyricFontValidator.hasAllowedExtension("font.zip"))
        assertFalse(CustomLyricFontValidator.hasAllowedExtension("no_extension"))
    }

    @Test
    fun enforcesNonEmptyAnd30MbSizeLimit() {
        assertFalse(CustomLyricFontValidator.isSizeAllowed(0L))
        assertFalse(CustomLyricFontValidator.isSizeAllowed(-10L))
        assertTrue(CustomLyricFontValidator.isSizeAllowed(1024L))
        assertTrue(CustomLyricFontValidator.isSizeAllowed(CustomLyricFontValidator.MAX_FONT_BYTES))
        assertFalse(CustomLyricFontValidator.isSizeAllowed(CustomLyricFontValidator.MAX_FONT_BYTES + 1L))
    }

    @Test
    fun validatesSfntAndTtcMagicHeadersAndRejectsGarbage() {
        // TrueType numeric signature: 00 01 00 00
        assertTrue(CustomLyricFontValidator.hasValidFontMagicHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
        // Apple TrueType signature: "true"
        assertTrue(CustomLyricFontValidator.hasValidFontMagicHeader("true".toByteArray(Charsets.US_ASCII)))
        // OpenType CFF signature: "OTTO"
        assertTrue(CustomLyricFontValidator.hasValidFontMagicHeader("OTTO".toByteArray(Charsets.US_ASCII)))
        // TrueType Collection signature: "ttcf"
        assertTrue(CustomLyricFontValidator.hasValidFontMagicHeader("ttcf".toByteArray(Charsets.US_ASCII)))

        // Reject ZIP, PNG, plain text, short headers
        assertFalse(CustomLyricFontValidator.hasValidFontMagicHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(CustomLyricFontValidator.hasValidFontMagicHeader(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertFalse(CustomLyricFontValidator.hasValidFontMagicHeader("abcd".toByteArray(Charsets.US_ASCII)))
        assertFalse(CustomLyricFontValidator.hasValidFontMagicHeader(byteArrayOf(0x00, 0x01)))
    }
}
