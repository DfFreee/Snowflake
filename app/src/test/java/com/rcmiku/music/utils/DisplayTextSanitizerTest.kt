package com.rcmiku.music.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayTextSanitizerTest {

    @Test
    fun stripsObjectReplacementPrivateUseBomAndControls() {
        val dirty = "\uFEFFPhonk\uFFFC 是一种结合了嘻哈\uE001和电子音乐\uF8FF元素\u0000\u0007\u001F\u007F\u0085...\n" +
            "Jazz\uDB80\uDC00、Blues\uDBBF\uDFFD、Soul\uDBC0\uDC00\uDBFF\uDFFD"
        val cleaned = DisplayTextSanitizer.sanitize(dirty)
        assertEquals("Phonk 是一种结合了嘻哈和电子音乐元素...\nJazz、Blues、Soul", cleaned)

        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0xFFFC))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0xFEFF))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0xE000))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0xF8FF))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0xF0000))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0xFFFFD))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0x100000))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0x10FFFD))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0x0B))
        assertTrue(DisplayTextSanitizer.shouldStripCodePoint(0x9F))
    }

    @Test
    fun preservesMultilingualTextNewlinesTabsAndCompositeEmoji() {
        val familyEmoji = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66"
        val heartEmoji = "❤️"
        val sample = "中文\tEnglish\n日本語・한국어\r\nПривет мир $familyEmoji $heartEmoji ❄\uFE0F"
        assertEquals(sample, DisplayTextSanitizer.sanitize(sample))

        assertFalse(DisplayTextSanitizer.shouldStripCodePoint('\n'.code))
        assertFalse(DisplayTextSanitizer.shouldStripCodePoint('\r'.code))
        assertFalse(DisplayTextSanitizer.shouldStripCodePoint('\t'.code))
        assertFalse(DisplayTextSanitizer.shouldStripCodePoint(0x200D)) // ZWJ
        assertFalse(DisplayTextSanitizer.shouldStripCodePoint(0xFE0F)) // Variation selector-16
    }

    @Test
    fun handlesNullAndEmptyGracefully() {
        assertEquals("", DisplayTextSanitizer.sanitize(null))
        assertEquals("", DisplayTextSanitizer.sanitize(""))
        assertEquals("", DisplayTextSanitizer.sanitize("\uFFFC\uE010\uFEFF"))
    }
}
