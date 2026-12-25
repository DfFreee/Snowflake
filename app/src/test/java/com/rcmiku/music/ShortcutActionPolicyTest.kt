package com.rcmiku.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutActionPolicyTest {

    @Test
    fun matchesOnlyDedicatedToggleFloatingLyricAction() {
        assertTrue(MainActivity.isToggleFloatingLyricShortcutAction(MainActivity.ACTION_TOGGLE_FLOATING_LYRIC))
        assertFalse(MainActivity.isToggleFloatingLyricShortcutAction("android.intent.action.MAIN"))
        assertFalse(MainActivity.isToggleFloatingLyricShortcutAction("android.intent.action.VIEW"))
        assertFalse(MainActivity.isToggleFloatingLyricShortcutAction(null))
        assertFalse(MainActivity.isToggleFloatingLyricShortcutAction(""))
    }
}
