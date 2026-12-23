package com.rcmiku.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.playback.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

object WidgetActions {
    const val ACTION_PLAY_PAUSE = "com.snowflake.music.widget.PLAY_PAUSE"
    const val ACTION_PREV = "com.snowflake.music.widget.PREV"
    const val ACTION_NEXT = "com.snowflake.music.widget.NEXT"
    const val ACTION_LIKE = "com.snowflake.music.widget.LIKE"
}

class SnowflakeCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }
}

class SnowflakeCardWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        SnowflakeWidgetUpdater.pushLastSnapshot(context)
    }
}

/**
 * Pure native Android AppWidget updater (zero extra libraries, bounded <= 220px
 * rounded artwork bitmaps to prevent RemoteViews Binder TransactionTooLargeException).
 */
object SnowflakeWidgetUpdater {

    data class Snapshot(
        val title: String = "Snowflake",
        val artist: String = "轻点进入播放器",
        val isPlaying: Boolean = false,
        val isLiked: Boolean = false,
        val showLike: Boolean = false,
        val artworkUri: String? = null
    )

    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile
    private var lastSnapshot = Snapshot()
    @Volatile
    private var cachedArtworkUri: String? = null
    @Volatile
    private var cachedArtworkBitmap: Bitmap? = null

    fun pushLastSnapshot(context: Context) {
        renderAll(context.applicationContext, lastSnapshot, cachedArtworkBitmap)
    }

    fun updateAll(
        context: Context,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isLiked: Boolean,
        showLike: Boolean,
        artworkUri: String?
    ) {
        val ctx = context.applicationContext
        val snap = Snapshot(
            title = title.ifBlank { "Snowflake" },
            artist = artist.ifBlank { "轻点进入播放器" },
            isPlaying = isPlaying,
            isLiked = isLiked,
            showLike = showLike,
            artworkUri = artworkUri?.takeIf { it.isNotBlank() }
        )
        lastSnapshot = snap

        val manager = AppWidgetManager.getInstance(ctx)
        val hasCompact = manager.getAppWidgetIds(
            ComponentName(ctx, SnowflakeCompactWidgetProvider::class.java)
        ).isNotEmpty()
        val hasCard = manager.getAppWidgetIds(
            ComponentName(ctx, SnowflakeCardWidgetProvider::class.java)
        ).isNotEmpty()
        if (!hasCompact && !hasCard) return

        val immediateArt = if (snap.artworkUri == cachedArtworkUri) cachedArtworkBitmap else null
        renderAll(ctx, snap, immediateArt)

        if (snap.artworkUri != null && snap.artworkUri != cachedArtworkUri) {
            val targetUri = snap.artworkUri
            ioScope.launch {
                val bmp = loadBoundedRoundedBitmap(ctx, targetUri, targetPx = 192, cornerPx = 28f)
                if (bmp != null) {
                    cachedArtworkUri = targetUri
                    cachedArtworkBitmap = bmp
                    if (lastSnapshot.artworkUri == targetUri) {
                        renderAll(ctx, lastSnapshot, bmp)
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun renderAll(context: Context, snap: Snapshot, artwork: Bitmap?) {
        val manager = AppWidgetManager.getInstance(context)
        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun servicePi(action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        val playIcon = if (snap.isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }

        // 4×1 compact bar
        val compactIds = manager.getAppWidgetIds(
            ComponentName(context, SnowflakeCompactWidgetProvider::class.java)
        )
        if (compactIds.isNotEmpty()) {
            val rv = RemoteViews(context.packageName, R.layout.widget_compact).apply {
                setTextViewText(R.id.widget_title, snap.title)
                setTextViewText(R.id.widget_artist, snap.artist)
                setImageViewResource(R.id.widget_play_pause, playIcon)
                if (artwork != null) {
                    setImageViewBitmap(R.id.widget_cover, artwork)
                } else {
                    setImageViewResource(R.id.widget_cover, R.drawable.ic_music_note)
                }
                setOnClickPendingIntent(R.id.widget_cover, openAppPi)
                setOnClickPendingIntent(R.id.widget_text_area, openAppPi)
                setOnClickPendingIntent(R.id.widget_prev, servicePi(WidgetActions.ACTION_PREV, 101))
                setOnClickPendingIntent(R.id.widget_play_pause, servicePi(WidgetActions.ACTION_PLAY_PAUSE, 102))
                setOnClickPendingIntent(R.id.widget_next, servicePi(WidgetActions.ACTION_NEXT, 103))
            }
            manager.updateAppWidget(compactIds, rv)
        }

        // 4×2 cover card
        val cardIds = manager.getAppWidgetIds(
            ComponentName(context, SnowflakeCardWidgetProvider::class.java)
        )
        if (cardIds.isNotEmpty()) {
            val rv = RemoteViews(context.packageName, R.layout.widget_card).apply {
                setTextViewText(R.id.widget_title, snap.title)
                setTextViewText(R.id.widget_artist, snap.artist)
                setImageViewResource(R.id.widget_play_pause, playIcon)
                if (artwork != null) {
                    setImageViewBitmap(R.id.widget_cover, artwork)
                } else {
                    setImageViewResource(R.id.widget_cover, R.drawable.ic_music_note)
                }
                setViewVisibility(R.id.widget_like, if (snap.showLike) View.VISIBLE else View.GONE)
                setImageViewResource(
                    R.id.widget_like,
                    if (snap.isLiked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite
                )
                setOnClickPendingIntent(R.id.widget_cover, openAppPi)
                setOnClickPendingIntent(R.id.widget_text_area, openAppPi)
                setOnClickPendingIntent(R.id.widget_like, servicePi(WidgetActions.ACTION_LIKE, 104))
                setOnClickPendingIntent(R.id.widget_prev, servicePi(WidgetActions.ACTION_PREV, 105))
                setOnClickPendingIntent(R.id.widget_play_pause, servicePi(WidgetActions.ACTION_PLAY_PAUSE, 106))
                setOnClickPendingIntent(R.id.widget_next, servicePi(WidgetActions.ACTION_NEXT, 107))
            }
            manager.updateAppWidget(cardIds, rv)
        }
    }

    private fun loadBoundedRoundedBitmap(
        context: Context,
        uriStr: String,
        targetPx: Int,
        cornerPx: Float
    ): Bitmap? = runCatching {
        val rawBytes = if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
            val conn = (URL(uriStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 6_000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        } else {
            context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { it.readBytes() }
                ?: return@runCatching null
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        var sample = 1
        while (boundsOpts.outWidth / sample > targetPx * 2 &&
            boundsOpts.outHeight / sample > targetPx * 2
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return@runCatching null

        val scaled = Bitmap.createScaledBitmap(decoded, targetPx, targetPx, true)
        if (scaled !== decoded) decoded.recycle()

        val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat()), cornerPx, cornerPx, paint)
        scaled.recycle()
        output
    }.getOrNull()
}
