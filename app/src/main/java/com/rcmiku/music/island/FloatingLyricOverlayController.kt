package com.rcmiku.music.island

import android.annotation.SuppressLint
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.media3.common.util.UnstableApi
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.constants.floatingLyricAlphaKey
import com.rcmiku.music.constants.floatingLyricBgAlphaKey
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricFontSizeSpKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.constants.floatingLyricShowTranslationKey
import com.rcmiku.music.constants.floatingLyricYOffsetPxKey
import com.rcmiku.music.data.CustomLyricFontSetState
import com.rcmiku.music.data.CustomLyricFontStore
import com.rcmiku.music.data.LyricFontSlot
import com.rcmiku.music.utils.ActiveLyricProgress
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Pure JVM-testable marquee reset rule for floating lyric overlay lines.
 */
object FloatingLyricMarqueePolicy {
    fun shouldResetMarquee(previousText: String, nextText: String): Boolean =
        previousText != nextText
}

/**
 * Lightweight native WindowManager desktop floating lyric overlay:
 * - Fixed comfortable width (88% of screen) so short lines or collapsing controls never shrink it.
 * - Pure transparent borderless default (`bgAlpha = 0f`) with crisp dark halo shadow.
 * - Drag cancels auto-hide timers cleanly; tap reveals mini controls (lock, bg toggle, open, close).
 */
object FloatingLyricOverlayController {

    private data class FloatingLyricConfig(
        val enabled: Boolean = false,
        val fontSizeSp: Float = 16f,
        val alpha: Float = 0.92f,
        val bgAlpha: Float = 0.0f,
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
    private var fontSetState = CustomLyricFontSetState()
    @Volatile
    private var isPlaying = false
    @Volatile
    private var currentPrimaryLine = ""
    @Volatile
    private var currentTranslationLine: String? = null
    @Volatile
    private var currentProgressFraction = 0f
    @Volatile
    private var currentLineKey = ""
    @Volatile
    private var currentHasParsedLyrics = false
    @Volatile
    private var appContext: Context? = null

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var primaryLyricView: KaraokeScrollLyricView? = null
    private var translationLyricView: KaraokeScrollLyricView? = null
    private var miniControlsRow: LinearLayout? = null
    private var bgButtonView: ImageView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var hideControlsRunnable: Runnable? = null
    private var attached = false
    private var isDragging = false
    private var lastTargetAlpha = -1f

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
                        alpha = (prefs[floatingLyricAlphaKey] ?: 0.92f).coerceIn(0.4f, 1.0f),
                        bgAlpha = (prefs[floatingLyricBgAlphaKey] ?: 0.0f).coerceIn(0.0f, 0.80f),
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
        scope.launch {
            CustomLyricFontStore.observeFontSet(ctx).collect { nextSet ->
                fontSetState = nextSet
                mainHandler.post {
                    applyTypefaces()
                    renderTexts()
                }
            }
        }
    }

    fun toggleFromUser(context: Context) {
        val ctx = context.applicationContext
        init(ctx)
        if (!Settings.canDrawOverlays(ctx)) {
            Toast.makeText(ctx, "请先开启“显示在其他应用上层”权限", Toast.LENGTH_SHORT).show()
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${ctx.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                ctx.startActivity(intent)
            }
            return
        }
        scope.launch {
            val prefs = ctx.dataStore.data.first()
            val cur = prefs[floatingLyricEnabledKey] ?: false
            val next = !cur
            ctx.dataStore.edit { it[floatingLyricEnabledKey] = next }
            mainHandler.post {
                Toast.makeText(
                    ctx,
                    if (next) "已开启桌面悬浮歌词" else "已关闭桌面悬浮歌词",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun unlockFromUser(context: Context) {
        val ctx = context.applicationContext
        init(ctx)
        scope.launch {
            ctx.dataStore.edit { it[floatingLyricLockedKey] = false }
            mainHandler.post {
                Toast.makeText(ctx, "已解锁悬浮歌词，现在可拖动", Toast.LENGTH_SHORT).show()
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
            if (attached) {
                applyViewAlpha(animated = true)
            } else if (shouldShow()) {
                applyStateAndRender()
            }
        }
    }

    fun updateLyricProgress(
        progress: ActiveLyricProgress,
        fallbackTitle: String = "",
        hasParsedLyrics: Boolean = currentHasParsedLyrics
    ) {
        currentPrimaryLine = progress.primaryText.trim().ifBlank { fallbackTitle.trim() }
        currentTranslationLine = progress.translation?.trim()?.takeIf { it.isNotEmpty() }
        currentProgressFraction = progress.progressFraction.coerceIn(0f, 1f)
        currentLineKey = progress.lineKey
        currentHasParsedLyrics = hasParsedLyrics
        mainHandler.post {
            if (currentPrimaryLine.isBlank()) {
                detachView()
            } else if (attached) {
                renderTexts()
                applyViewAlpha(animated = true)
            } else if (shouldShow()) {
                applyStateAndRender()
            }
        }
    }

    fun updateLyricLine(primary: String, translation: String?) {
        updateLyricProgress(
            progress = ActiveLyricProgress(
                primaryText = primary,
                translation = translation,
                progressFraction = 0f,
                lineKey = primary
            ),
            hasParsedLyrics = primary.isNotBlank()
        )
    }

    fun release() {
        mainHandler.post {
            hideControlsRunnable?.let(mainHandler::removeCallbacks)
            detachView()
        }
    }

    private fun shouldShow(): Boolean {
        val ctx = appContext ?: return false
        return config.enabled && Settings.canDrawOverlays(ctx) && currentPrimaryLine.isNotBlank()
    }

    private fun applyStateAndRender() {
        val ctx = appContext ?: return
        if (!config.enabled || !Settings.canDrawOverlays(ctx) || currentPrimaryLine.isBlank()) {
            detachView()
            return
        }
        ensureView(ctx)
        updateLayoutParams(ctx)
        renderContainerBackground(ctx)
        renderTexts()
        if (!attached) {
            lastTargetAlpha = -1f
            applyViewAlpha(animated = false)
            runCatching {
                windowManager?.addView(rootView, layoutParams)
                attached = true
            }
        } else {
            applyViewAlpha(animated = true)
            runCatching {
                windowManager?.updateViewLayout(rootView, layoutParams)
            }
        }
    }

    @AndroidxOptIn(UnstableApi::class)
    @SuppressLint("ClickableViewAccessibility")
    private fun ensureView(ctx: Context) {
        if (rootView != null) return

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val padH = dpToPx(ctx, 16f)
            val padV = dpToPx(ctx, 8f)
            setPadding(padH, padV, padH, padV)
        }

        val primaryView = KaraokeScrollLyricView(ctx, isBold = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val translationView = KaraokeScrollLyricView(ctx, isBold = false).apply {
            setPadding(0, dpToPx(ctx, 2f), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        fun makeIconBtn(
            iconRes: Int,
            description: String,
            onClick: () -> Unit
        ): ImageView = ImageView(ctx).apply {
            setImageResource(iconRes)
            contentDescription = description
            scaleType = ImageView.ScaleType.FIT_CENTER
            val btnSize = dpToPx(ctx, 34f)
            val iconPad = dpToPx(ctx, 8f)
            setPadding(iconPad, iconPad, iconPad, iconPad)
            setColorFilter(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(66, 255, 255, 255))
                setStroke(dpToPx(ctx, 1f).coerceAtLeast(1), Color.argb(96, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                val gap = dpToPx(ctx, 5f)
                marginStart = gap
                marginEnd = gap
            }
            setOnClickListener { onClick() }
        }

        val controlsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, dpToPx(ctx, 8f), 0, 0)
        }

        val lockBtn = makeIconBtn(R.drawable.ic_lyric_lock, "锁定穿透") {
            scope.launch { ctx.dataStore.edit { it[floatingLyricLockedKey] = true } }
            Toast.makeText(ctx, "已锁定穿透，可在灵动岛或播放页解锁", Toast.LENGTH_SHORT).show()
            controlsRow.visibility = View.GONE
            renderContainerBackground(ctx)
            applyViewAlpha(animated = true)
        }
        val bgBtn = makeIconBtn(R.drawable.ic_lyric_bg_toggle, "切换底色") {
            scope.launch {
                val nextBg = if (config.bgAlpha <= 0.05f) 0.45f else 0.0f
                ctx.dataStore.edit { it[floatingLyricBgAlphaKey] = nextBg }
            }
            Toast.makeText(ctx, "已切换悬浮词背景", Toast.LENGTH_SHORT).show()
            scheduleHideControls(ctx)
        }
        val openBtn = makeIconBtn(R.drawable.ic_lyric_open, "回到播放器") {
            runCatching {
                val intent = Intent(ctx, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                ctx.startActivity(intent)
            }
            controlsRow.visibility = View.GONE
            renderContainerBackground(ctx)
            applyViewAlpha(animated = true)
        }
        val closeBtn = makeIconBtn(R.drawable.ic_lyric_close, "关闭悬浮歌词") {
            scope.launch { ctx.dataStore.edit { it[floatingLyricEnabledKey] = false } }
            controlsRow.visibility = View.GONE
        }

        controlsRow.addView(lockBtn)
        controlsRow.addView(bgBtn)
        controlsRow.addView(openBtn)
        controlsRow.addView(closeBtn)

        container.addView(primaryView)
        container.addView(translationView)
        container.addView(controlsRow)

        var downY = 0f
        var startOffsetY = 0
        var dragged = false

        container.setOnTouchListener { _, event ->
            if (config.locked) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    // Immediately cancel pending hide timer so dragging never shrinks mid-gesture!
                    hideControlsRunnable?.let(mainHandler::removeCallbacks)
                    hideControlsRunnable = null
                    downY = event.rawY
                    startOffsetY = layoutParams?.y ?: config.yOffsetPx
                    dragged = false
                    isDragging = true
                    renderContainerBackground(ctx)
                    applyViewAlpha(animated = true)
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
                    isDragging = false
                    if (dragged) {
                        val finalY = layoutParams?.y ?: config.yOffsetPx
                        scope.launch {
                            ctx.dataStore.edit { it[floatingLyricYOffsetPxKey] = finalY }
                        }
                        if (controlsRow.visibility == View.VISIBLE) {
                            scheduleHideControls(ctx)
                        }
                    } else {
                        controlsRow.visibility = if (controlsRow.visibility == View.VISIBLE) {
                            View.GONE
                        } else {
                            View.VISIBLE
                        }
                        if (controlsRow.visibility == View.VISIBLE) {
                            scheduleHideControls(ctx)
                        }
                    }
                    renderContainerBackground(ctx)
                    applyViewAlpha(animated = true)
                    true
                }
                else -> false
            }
        }

        val fixedWidth = computeFixedWidthPx(ctx)
        val params = WindowManager.LayoutParams(
            fixedWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            buildFlags(config.locked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = config.yOffsetPx
        }

        rootView = container
        primaryLyricView = primaryView
        translationLyricView = translationView
        applyTypefaces()
        miniControlsRow = controlsRow
        bgButtonView = bgBtn
        layoutParams = params
    }

    private fun scheduleHideControls(ctx: Context) {
        hideControlsRunnable?.let(mainHandler::removeCallbacks)
        val r = Runnable {
            miniControlsRow?.visibility = View.GONE
            renderContainerBackground(ctx)
            applyViewAlpha(animated = true)
        }
        hideControlsRunnable = r
        mainHandler.postDelayed(r, 3_500L)
    }

    private fun applyViewAlpha(animated: Boolean = true) {
        val container = rootView ?: return
        val controlsShowing = miniControlsRow?.visibility == View.VISIBLE
        val isInstrumentalOrNoLyric = FloatingLyricAlphaPolicy.isInstrumentalOrEmptyLyric(
            primaryText = currentPrimaryLine,
            hasParsedLyrics = currentHasParsedLyrics
        )
        val targetAlpha = FloatingLyricAlphaPolicy.resolveEffectiveAlpha(
            baseAlpha = config.alpha,
            isPlaying = isPlaying,
            isInstrumentalOrNoLyric = isInstrumentalOrNoLyric,
            isInteracting = isDragging || controlsShowing
        )
        if (abs(targetAlpha - lastTargetAlpha) < 0.005f) return
        lastTargetAlpha = targetAlpha
        container.animate().cancel()
        if (animated && attached) {
            container.animate()
                .alpha(targetAlpha)
                .setDuration(260L)
                .start()
        } else {
            container.alpha = targetAlpha
        }
    }

    private fun computeFixedWidthPx(ctx: Context): Int {
        val screenWidth = ctx.resources.displayMetrics.widthPixels
        return (screenWidth * 0.88f).toInt().coerceAtLeast(dpToPx(ctx, 240f))
    }

    private fun buildFlags(locked: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (locked) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun renderContainerBackground(ctx: Context) {
        val container = rootView ?: return
        val controlsShowing = miniControlsRow?.visibility == View.VISIBLE
        val effectiveBgAlpha = when {
            isDragging || controlsShowing -> maxOf(config.bgAlpha, 0.50f)
            else -> config.bgAlpha
        }.coerceIn(0f, 0.85f)

        val bgActive = config.bgAlpha > 0.05f
        bgButtonView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (bgActive) {
                setColor(Color.argb(215, 72, 146, 224))
                setStroke(dpToPx(ctx, 1f).coerceAtLeast(1), Color.argb(180, 220, 240, 255))
            } else {
                setColor(Color.argb(66, 255, 255, 255))
                setStroke(dpToPx(ctx, 1f).coerceAtLeast(1), Color.argb(96, 255, 255, 255))
            }
        }

        if (effectiveBgAlpha <= 0.01f) {
            container.background = null
        } else {
            val alphaByte = (effectiveBgAlpha * 255f).toInt().coerceIn(0, 220)
            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(ctx, 18f).toFloat()
                setColor(Color.argb(alphaByte, 14, 22, 36))
                setStroke(dpToPx(ctx, 0.8f), Color.argb((alphaByte * 0.45f).toInt(), 255, 255, 255))
            }
        }
    }

    private fun updateLayoutParams(ctx: Context) {
        val params = layoutParams ?: return
        params.width = computeFixedWidthPx(ctx)
        params.flags = buildFlags(config.locked)
        params.y = config.yOffsetPx
        primaryLyricView?.alpha = 1f
        translationLyricView?.alpha = 1f
        if (config.locked) {
            miniControlsRow?.visibility = View.GONE
        }
    }

    private fun applyTypefaces() {
        val genBold = CustomLyricFontStore.resolveAndroidTypeface(LyricFontSlot.GENERAL_CJK, fontSetState.general, bold = true)
        val latBold = CustomLyricFontStore.resolveAndroidTypeface(LyricFontSlot.LATIN_EN, fontSetState.latin, bold = true)
        val jpBold = CustomLyricFontStore.resolveAndroidTypeface(LyricFontSlot.JP_KR, fontSetState.jpKr, bold = true)
        primaryLyricView?.setTypefaces(genBold, latBold, jpBold)

        val genReg = CustomLyricFontStore.resolveAndroidTypeface(LyricFontSlot.GENERAL_CJK, fontSetState.general, bold = false)
        val latReg = CustomLyricFontStore.resolveAndroidTypeface(LyricFontSlot.LATIN_EN, fontSetState.latin, bold = false)
        val jpReg = CustomLyricFontStore.resolveAndroidTypeface(LyricFontSlot.JP_KR, fontSetState.jpKr, bold = false)
        translationLyricView?.setTypefaces(genReg, latReg, jpReg)
    }

    private fun renderTexts() {
        val pView = primaryLyricView ?: return
        val tView = translationLyricView ?: return
        val display = currentPrimaryLine.ifBlank { "♪" }
        pView.setTextSizeSp(config.fontSizeSp)
        pView.updateLyric(display, currentLineKey.ifBlank { display }, currentProgressFraction)

        val trans = currentTranslationLine
        if (config.showTranslation && !trans.isNullOrBlank()) {
            tView.setTextSizeSp((config.fontSizeSp - 3f).coerceAtLeast(10f))
            tView.updateLyric(trans, currentLineKey.ifBlank { trans }, currentProgressFraction)
            tView.visibility = View.VISIBLE
        } else {
            tView.visibility = View.GONE
        }
    }

    private fun detachView() {
        rootView?.animate()?.cancel()
        lastTargetAlpha = -1f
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
