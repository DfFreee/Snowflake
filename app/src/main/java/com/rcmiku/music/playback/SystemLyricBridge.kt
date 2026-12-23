package com.rcmiku.music.playback

import android.content.Context
import android.content.Intent

/**
 * Zero-dependency, crash-safe lyric publisher for community status-bar / system-island
 * modules (LyricGetter / SuperLyric standard broadcast protocol).
 * Strictly opt-in (default OFF) and completely silent when no receiver is installed.
 */
object SystemLyricBridge {

    const val ACTION_LYRIC_GETTER = "Lyric_Server"
    const val ACTION_SNOWFLAKE_LYRIC = "com.rcmiku.music.LYRIC_UPDATE"

    @Volatile
    private var lastSentLine: String = ""

    fun publishLyricLine(
        context: Context,
        enabled: Boolean,
        lyricText: String,
        isPlaying: Boolean
    ) {
        if (!enabled) {
            if (lastSentLine.isNotEmpty()) {
                clearLyric(context)
            }
            return
        }
        val clean = if (isPlaying) lyricText.trim() else ""
        if (clean == lastSentLine) return
        lastSentLine = clean
        sendBroadcastSafe(context, clean, isPlaying)
    }

    fun clearLyric(context: Context) {
        if (lastSentLine.isEmpty()) return
        lastSentLine = ""
        sendBroadcastSafe(context, "", isPlaying = false)
    }

    private fun sendBroadcastSafe(context: Context, lyricText: String, isPlaying: Boolean) {
        val pkg = context.packageName
        runCatching {
            val getterIntent = Intent(ACTION_LYRIC_GETTER).apply {
                putExtra("Lyric_Type", "app")
                putExtra("Lyric_Data", lyricText)
                putExtra("Lyric_PackName", pkg)
                putExtra("Lyric_UseSystemMusicActive", true)
                putExtra("Lyric_Icon", "")
                putExtra("Lyric_IsPlaying", isPlaying)
            }
            context.sendBroadcast(getterIntent)
        }
        runCatching {
            val compatIntent = Intent(ACTION_SNOWFLAKE_LYRIC).apply {
                putExtra("lyric", lyricText)
                putExtra("package", pkg)
                putExtra("playing", isPlaying)
            }
            context.sendBroadcast(compatIntent)
        }
    }
}
