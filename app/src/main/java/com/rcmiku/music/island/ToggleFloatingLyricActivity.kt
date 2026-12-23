package com.rcmiku.music.island

import android.app.Activity
import android.os.Bundle

/**
 * Translucent headless activity invoked by the launcher App Shortcut
 * ("开关桌面悬浮歌词") so users can toggle floating lyrics without opening the main UI.
 */
class ToggleFloatingLyricActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FloatingLyricOverlayController.toggleFromUser(this)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
