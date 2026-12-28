package com.rcmiku.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.extensions.init
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.playback.PlaybackService
import com.rcmiku.music.playback.PlayerController
import com.rcmiku.music.playback.PlayerState
import com.rcmiku.music.playback.state
import com.rcmiku.music.ui.screen.MainScreen
import com.rcmiku.music.ui.theme.SnowflakeTheme
import com.rcmiku.music.widget.WidgetColdStartPolicy
import dagger.hilt.android.AndroidEntryPoint

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        private const val NOTIFICATION_PERMISSION_REQUEST_CODE = 1001
        const val ACTION_TOGGLE_FLOATING_LYRIC = "com.snowflake.music.action.TOGGLE_FLOATING_LYRIC"

        fun isToggleFloatingLyricShortcutAction(action: String?): Boolean =
            action == ACTION_TOGGLE_FLOATING_LYRIC
    }

    private lateinit var playerController: PlayerController
    private var playerState by mutableStateOf<PlayerState?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (handleShortcutIntentIfNeeded(intent, coldStart = true)) {
            return
        }
        forwardPendingWidgetActionIfNeeded(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        requestNotificationPermissionIfNeeded()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        playerController = PlayerController
        setContent {
            playerController.controller?.run {
                if (playerState?.player !== this) {
                    playerState?.dispose()
                    init(applicationContext)
                    playerState = state(applicationContext)
                }
            }
            SnowflakeTheme {
                CompositionLocalProvider(
                    LocalPlayerController provides playerController,
                    LocalPlayerState provides playerState
                ) {
                    MainScreen()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!handleShortcutIntentIfNeeded(intent, coldStart = false)) {
            forwardPendingWidgetActionIfNeeded(intent)
        }
    }

    private fun forwardPendingWidgetActionIfNeeded(incomingIntent: Intent?) {
        val pendingAction = incomingIntent?.getStringExtra(WidgetColdStartPolicy.EXTRA_PENDING_WIDGET_ACTION)
            ?.takeIf { WidgetColdStartPolicy.isWidgetAction(it) } ?: return
        incomingIntent.removeExtra(WidgetColdStartPolicy.EXTRA_PENDING_WIDGET_ACTION)
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, PlaybackService::class.java).apply {
                    action = pendingAction
                    putExtra(WidgetColdStartPolicy.EXTRA_FROM_WIDGET, true)
                }
            )
        }
    }

    private fun handleShortcutIntentIfNeeded(incomingIntent: Intent?, coldStart: Boolean): Boolean {
        if (!isToggleFloatingLyricShortcutAction(incomingIntent?.action)) return false
        incomingIntent?.action = null
        FloatingLyricOverlayController.toggleFromUser(this)
        if (coldStart) {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        } else {
            moveTaskToBack(true)
        }
        return true
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST_CODE
            )
        }
    }

    override fun onDestroy() {
        playerState?.dispose()
        playerState = null
        super.onDestroy()
    }

}

val LocalPlayerController = staticCompositionLocalOf<PlayerController> {
    error("No PlayerController provided")
}

val LocalPlayerState = staticCompositionLocalOf<PlayerState?> {
    error("No PlayerState provided")
}
