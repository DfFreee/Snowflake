package com.rcmiku.music.island

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.MainActivity
import com.rcmiku.music.constants.floatingLyricAlphaKey
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricFontSizeSpKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.constants.floatingLyricShowTranslationKey
import com.rcmiku.music.constants.floatingLyricYOffsetPxKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Ultra-lightweight native WindowManager desktop floating lyric overlay (zero extra deps,
 * zero extra permissions — reuses SYSTEM_ALERT_WINDOW and PlaybackService lifecycle).
 */
object FloatingLyricOverlayController {

    private data class FloatingLyricConfig(
        val enabled: Boolean = false,
        val fontSizeSp: Float = 16f,
        val alpha: Float = 0.88f,
        val showTranslation: Boolean = true,
        val locked: Boolean = false,
        val yOffsetPx: Int = 220
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile
    private var initialized = false
    @Volatile
    private var config = FloatingLyricConfig()
    @Volatile
    private var isPlaying = false
    @Volatile
    private var currentPrimaryLine = ""
    @Volatile
    private var currentTranslationLine: String? = null
    @Volatile
    private var appContext: Context? = null

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var primaryTextView: TextView? = null
    private var translationTextView: TextView? = null
    private var miniControlsRow: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var hideRunnable: Runnable? = null
    private var hideControlsRunnable: Runnable? = null
    private var attached = false

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (windowManager == null) {
            windowManager = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        }
        if (initialized) return
        initialized = true
        scope.launch {
            ctx.dataStore.data
                .map { prefs ->
                    FloatingLyricConfig(
                        enabled = prefs[floatingLyricEnabledKey] ?: false,
                        fontSizeSp = (prefs[floatingLyricFontSizeSpKey] ?: 16f).coerceIn(12f, 26f),
                        alpha = (prefs[floatingLyricAlphaKey] ?: 0.88f).coerceIn(0.4f, 1.0f),
                        showTranslation = prefs[floatingLyricShowTranslationKey] ?: true,
                        locked = prefs[floatingLyricLockedKey] ?: false,
                        yOffsetPx = prefs[floatingLyricYOffsetPxKey] ?: dpToPx(ctx, 120f)
                    )
                }
                .distinctUntilChanged()
                .collect { next ->
                    config = next
                    mainHandler.post { applyStateAndRender() }
                }
        }
    }

    fun onSettingsOrPermissionChanged(context: Context) {
        init(context)
        mainHandler.post { applyStateAndRender() }
    }

    fun updatePlaying(playing: Boolean) {
        isPlaying = playing
        mainHandler.post {
            hideRunnable?.let(mainHandler::removeCallbacks)
            hideRunnable = null
            if (playing) {
                applyStateAndRender()
            } else {
                // Auto-hide 5s after pause to stay unobtrusive
                val r = Runnable { detachView() }
                hideRunnable = r
                mainHandler.postDelayed(r, 5_000L)
            }
        }
    }

    fun updateLyricLine(primary: String, translation: String?) {
        currentPrimaryLine = primary.trim()
        currentTranslationLine = translation?.trim()?.takeIf { it.isNotEmpty() }
        mainHandler.post {
            if (attached) {
                renderTexts()
            } else if (shouldShow()) {
                applyStateAndRender()
            }
        }
    }

    fun release() {
        mainHandler.post {
            hideRunnable?.let(mainHandler::removeCallbacks)
            hideControlsRunnable?.let(mainHandler::removeCallbacks)
            detachView()
        }
    }

    private fun shouldShow(): Boolean {
        val ctx = appContext ?: return false
        return config.enabled && Settings.canDrawOverlays(ctx) && isPlaying
    }

    private fun applyStateAndRender() {
        val ctx = appContext ?: return
        if (!config.enabled || !Settings.canDrawOverlays(ctx)) {
            detachView()
            return
        }
        if (!isPlaying && !attached) return
        ensureView(ctx)
        updateLayoutParams()
        renderTexts()
        if (!attached) {
            runCatching {
                windowManager?.addView(rootView, layoutParams)
                attached = true
            }
        } else {
            runCatching {
                windowManager?.updateViewLayout(rootView, layoutParams)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureView(ctx: Context) {
        if (rootView != null) return

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(ctx, 18f).toFloat()
            setColor(Color.argb(170, 14, 22, 36))
            setStroke(dpToPx(ctx, 0.8f), Color.argb(72, 255, 255, 255))
        }

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = bg
            val padH = dpToPx(ctx, 16f)
            val padV = dpToPx(ctx, 8f)
            setPadding(padH, padV, padH, padV)
        }

        val primaryTv = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            setShadowLayer(4f, 0f, 1f, Color.argb(180, 0, 0, 0))
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val translationTv = TextView(ctx).apply {
            setTextColor(Color.argb(220, 214, 232, 250))
            setShadowLayer(3f, 0f, 1f, Color.argb(160, 0, 0, 0))
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dpToPx(ctx, 2f), 0, 0)
        }

        val controlsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, dpToPx(ctx, 6f), 0, 0)

            fun makeChip(label: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
                text = label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(ctx, 12f).toFloat()
                    setColor(Color.argb(95, 130, 198, 255))
                }
                val ch = dpToPx(ctx, 10f)
                val cv = dpToPx(ctx, 4f)
                setPadding(ch, cv, ch, cv)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dpToPx(ctx, 4f)
                    marginEnd = dpToPx(ctx, 4f)
                }
                setOnClickListener { onClick() }
            }

            addView(makeChip("锁定穿透") {
                scope.launch {
                    ctx.dataStore.edit { it[floatingLyricLockedKey] = true }
                }
                visibility = View.GONE
            })
            addView(makeChip("打开") {
                runCatching {
                    val intent = Intent(ctx, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    ctx.startActivity(intent)
                }
                visibility = View.GONE
            })
            addView(makeChip("关闭") {
                scope.launch {
                    ctx.dataStore.edit { it[floatingLyricEnabledKey] = false }
                }
                visibility = View.GONE
            })
        }

        container.addView(primaryTv)
        container.addView(translationTv)
        container.addView(controlsRow)

        var downY = 0f
        var startOffsetY = 0
        var dragged = false

        container.setOnTouchListener { _, event ->
            if (config.locked) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    startOffsetY = layoutParams?.y ?: config.yOffsetPx
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - downY
                    if (abs(dy) > 10f) dragged = true
                    if (dragged) {
                        val nextY = (startOffsetY + dy.toInt()).coerceAtLeast(dpToPx(ctx, 36f))
                        layoutParams?.y = nextY
                        runCatching { windowManager?.updateViewLayout(container, layoutParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragged) {
                        val finalY = layoutParams?.y ?: config.yOffsetPx
                        scope.launch {
                            ctx.dataStore.edit { it[floatingLyricYOffsetPxKey] = finalY }
                        }
                    } else {
                        controlsRow.visibility = if (controlsRow.visibility == View.VISIBLE) {
                            View.GONE
                        } else {
                            View.VISIBLE
                        }
                        hideControlsRunnable?.let(mainHandler::removeCallbacks)
                        if (controlsRow.visibility == View.VISIBLE) {
                            val r = Runnable { controlsRow.visibility = View.GONE }
                            hideControlsRunnable = r
                            mainHandler.postDelayed(r, 3_500L)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            buildFlags(config.locked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = config.yOffsetPx
        }

        rootView = container
        primaryTextView = primaryTv
        translationTextView = translationTv
        miniControlsRow = controlsRow
        layoutParams = params
    }

    private fun buildFlags(locked: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (locked) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun updateLayoutParams() {
        val params = layoutParams ?: return
        params.flags = buildFlags(config.locked)
        params.y = config.yOffsetPx
        rootView?.alpha = config.alpha
        if (config.locked) {
            miniControlsRow?.visibility = View.GONE
        }
    }

    private fun renderTexts() {
        val pTv = primaryTextView ?: return
        val tTv = translationTextView ?: return
        val display = currentPrimaryLine.ifBlank { "♪" }
        pTv.text = display
        pTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, config.fontSizeSp)

        val trans = currentTranslationLine
        if (config.showTranslation && !trans.isNullOrBlank()) {
            tTv.text = trans
            tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, (config.fontSizeSp - 3f).coerceAtLeast(10f))
            tTv.visibility = View.VISIBLE
        } else {
            tTv.visibility = View.GONE
        }
    }

    private fun detachView() {
        if (attached && rootView != null) {
            runCatching { windowManager?.removeView(rootView) }
        }
        attached = false
    }

    private fun dpToPx(context: Context, dp: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics
        ).toInt()
}
