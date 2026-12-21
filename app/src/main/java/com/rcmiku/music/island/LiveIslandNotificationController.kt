package com.rcmiku.music.island

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.core.net.toUri
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R

/**
 * Clean-room Android 16 (API 36) Live Updates companion notification controller.
 *
 * Keeps Media3's standard MediaStyle notification completely untouched for lock screen,
 * Bluetooth, and system media controls, while posting an optional promoted ongoing
 * ProgressStyle notification satisfying Android 16 promotion requirements:
 * - Dedicated silent channel (IMPORTANCE_DEFAULT with null sound & no vibration)
 * - setOngoing(true) + extra "android.requestPromotedOngoing" = true
 * - setContentTitle(...) + setShortCriticalText(...) (<= 7 chars)
 * - Native Notification.ProgressStyle (no RemoteViews / no group summary)
 */
object LiveIslandNotificationController {
    private const val CHANNEL_ID = "snowflake_live_island"
    private const val NOTIFICATION_ID = 4201
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val PROGRESS_THROTTLE_MS = 2000L

    private var lastUpdateElapsedMs: Long = 0L
    private var lastTitle: String = ""

    fun isAndroid16Supported(): Boolean = Build.VERSION.SDK_INT >= 36

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
    }

    fun openPromotionSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= 36) {
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun updatePlayback(
        context: Context,
        enabled: Boolean,
        isPlaying: Boolean,
        title: String,
        artist: String,
        positionMs: Long,
        durationMs: Long,
        accentColorArgb: Int = Color.parseColor("#56B4E9"),
        force: Boolean = false
    ) {
        if (!enabled || !isPlaying || title.isBlank() || Build.VERSION.SDK_INT < 36) {
            if (!enabled || !isPlaying) dismiss(context)
            return
        }

        val now = SystemClock.elapsedRealtime()
        val trackChanged = title != lastTitle
        if (!force && !trackChanged && (now - lastUpdateElapsedMs) < PROGRESS_THROTTLE_MS) {
            return
        }
        lastUpdateElapsedMs = now
        lastTitle = title

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        val progress = LiveIslandTextFormatter.normalizeProgress(positionMs, durationMs)
        val shortText = LiveIslandTextFormatter.formatPlaybackCapsule(title)

        val launchIntent = PendingIntent.getActivity(
            context,
            42,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val progressStyle = Notification.ProgressStyle()
            .setStyledByProgress(false)
            .addProgressSegment(
                Notification.ProgressStyle.Segment(LiveIslandTextFormatter.MAX_PROGRESS)
                    .setColor(accentColorArgb)
            )
            .setProgress(progress)

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(title)
            .setContentText(artist.ifBlank { "Snowflake" })
            .setContentIntent(launchIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShortCriticalText(shortText)
            .setStyle(progressStyle)
            .addExtras(Bundle().apply {
                putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
            })
            .build()

        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    fun updateRecognizing(
        context: Context,
        enabled: Boolean,
        elapsedSeconds: Float
    ) {
        if (!enabled || Build.VERSION.SDK_INT < 36) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        val shortText = LiveIslandTextFormatter.formatRecognizeCapsule(elapsedSeconds)
        val launchIntent = PendingIntent.getActivity(
            context,
            43,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val progressStyle = Notification.ProgressStyle()
            .setProgressIndeterminate(true)

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle("正在听歌识曲")
            .setContentText("已聆听 ${elapsedSeconds.toInt()} 秒")
            .setContentIntent(launchIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShortCriticalText(shortText)
            .setStyle(progressStyle)
            .addExtras(Bundle().apply {
                putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
            })
            .build()

        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss(context: Context) {
        lastTitle = ""
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.cancel(NOTIFICATION_ID) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            nm.getNotificationChannel(CHANNEL_ID) == null
        ) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Snowflake 实况灵动岛",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "用于在状态栏展示精简播放进度与听歌识曲状态"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
