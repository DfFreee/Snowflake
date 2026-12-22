package com.rcmiku.music.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.IBinder

/**
 * Lightweight standalone compatibility host for the transient Dynamic Island overlay.
 *
 * When PlaybackService is running, it directly hosts [DynamicIslandOverlayController] as a
 * high-priority foreground media service and retires this standalone service automatically.
 * This service is only kept for idle recognition / non-playing fallback scenarios.
 */
class GlobalDynamicIslandService : Service() {

    companion object {
        private const val ACTION_START = "com.snowflake.music.action.GLOBAL_ISLAND_START"
        private const val ACTION_STOP = "com.snowflake.music.action.GLOBAL_ISLAND_STOP"

        fun canDrawOverlays(context: Context): Boolean =
            DynamicIslandOverlayController.canDrawOverlays(context)

        fun syncRunning(context: Context, shouldRun: Boolean) {
            if (!shouldRun || !canDrawOverlays(context)) {
                DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
                stop(context)
                return
            }
            if (DynamicIslandOverlayController.isPlaybackHostBound()) {
                DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
                return
            }
            runCatching {
                context.startService(
                    Intent(context, GlobalDynamicIslandService::class.java).apply {
                        action = ACTION_START
                    }
                )
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, GlobalDynamicIslandService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !canDrawOverlays(this)) {
            DynamicIslandOverlayController.unbindStandaloneHost(this)
            stopSelf()
            return START_NOT_STICKY
        }
        val accepted = DynamicIslandOverlayController.bindStandaloneHost(this)
        if (!accepted) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DynamicIslandOverlayController.onConfigurationChanged(this, newConfig)
    }

    override fun onDestroy() {
        DynamicIslandOverlayController.unbindStandaloneHost(this)
        super.onDestroy()
    }
}
