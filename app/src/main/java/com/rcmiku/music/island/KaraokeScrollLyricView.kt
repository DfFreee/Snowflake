package com.rcmiku.music.island

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import com.rcmiku.music.data.LyricFontSegment
import com.rcmiku.music.data.LyricFontSlot
import com.rcmiku.music.data.LyricScriptFontResolver
import kotlin.math.abs

/**
 * Lightweight native Canvas lyric line view featuring:
 * - True vocal-tracking horizontal scroll driven by [progressFraction] (0f..1f)
 * - Automatic idle stop once settled (zero idle frame churn / battery drain)
 * - Instant reset when [lineKey] changes (no backward snap animation)
 * - Multi-script font rendering across GENERAL_CJK / LATIN_EN / JP_KR slots
 * - Soft horizontal fading edges ONLY when text overflows the viewport width
 */
class KaraokeScrollLyricView(
    context: Context,
    private val isBold: Boolean
) : View(context) {

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isBold) Color.WHITE else Color.argb(240, 232, 242, 255)
        typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        textSize = spToPx(if (isBold) 16f else 13f)
        setShadowLayer(
            if (isBold) 7f else 6f,
            0f,
            1.5f,
            Color.argb(if (isBold) 235 else 225, 0, 0, 0)
        )
    }

    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }

    private var generalTypeface: Typeface? = null
    private var latinTypeface: Typeface? = null
    private var jpKrTypeface: Typeface? = null

    private var text: String = ""
    private var lineKey: String = ""
    private var progressFraction: Float = 0f
    private var segments: List<LyricFontSegment> = emptyList()
    private var segmentWidths: FloatArray = FloatArray(0)
    private var totalTextWidth: Float = 0f

    private var currentScrollX: Float = 0f
    private var targetScrollX: Float = 0f
    private var animScheduled: Boolean = false

    private var cachedFadeWidth: Int = -1
    private var cachedLeftFade: Boolean = false
    private var cachedRightFade: Boolean = false
    private val fadeEdgePx: Float = dpToPx(20f)

    private val animateStep = object : Runnable {
        override fun run() {
            animScheduled = false
            val next = FloatingLyricScrollMath.stepSmoothScrollX(currentScrollX, targetScrollX)
            val changed = abs(next - currentScrollX) >= 0.1f
            currentScrollX = next
            invalidate()
            if (changed && abs(targetScrollX - currentScrollX) >= 0.5f && isAttachedToWindow) {
                animScheduled = true
                postOnAnimation(this)
            }
        }
    }

    fun setTypefaces(
        general: Typeface?,
        latin: Typeface?,
        jpKr: Typeface?
    ) {
        if (generalTypeface === general && latinTypeface === latin && jpKrTypeface === jpKr) return
        generalTypeface = general
        latinTypeface = latin
        jpKrTypeface = jpKr
        remeasure()
        updateTargetScroll(immediate = false)
        invalidate()
    }

    fun setTextSizeSp(sp: Float) {
        val px = spToPx(sp.coerceAtLeast(10f))
        if (abs(basePaint.textSize - px) < 0.25f) return
        basePaint.textSize = px
        requestLayout()
        remeasure()
        updateTargetScroll(immediate = false)
        invalidate()
    }

    fun updateLyric(
        newText: String,
        newLineKey: String,
        newProgressFraction: Float
    ) {
        val textChanged = newText != text
        val keyChanged = newLineKey != lineKey && newLineKey.isNotEmpty()
        text = newText
        lineKey = newLineKey
        progressFraction = newProgressFraction.coerceIn(0f, 1f)

        if (textChanged) {
            remeasure()
        }
        val shouldReset = keyChanged || textChanged
        updateTargetScroll(immediate = shouldReset)
        if (shouldReset) {
            currentScrollX = targetScrollX
            invalidate()
        } else {
            ensureAnimating()
        }
    }

    private fun resolveTypefaceFor(slot: LyricFontSlot): Typeface = when (slot) {
        LyricFontSlot.LATIN_EN -> latinTypeface ?: generalTypeface
            ?: if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        LyricFontSlot.JP_KR -> jpKrTypeface ?: generalTypeface
            ?: if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        LyricFontSlot.GENERAL_CJK -> generalTypeface
            ?: if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun remeasure() {
        if (text.isEmpty()) {
            segments = emptyList()
            segmentWidths = FloatArray(0)
            totalTextWidth = 0f
            return
        }
        val segs = LyricScriptFontResolver.segmentByScript(
            text = text,
            hasLatinFont = latinTypeface != null,
            hasJpKrFont = jpKrTypeface != null
        )
        segments = segs
        val widths = FloatArray(segs.size)
        var sum = 0f
        for (i in segs.indices) {
            basePaint.typeface = resolveTypefaceFor(segs[i].slot)
            val w = basePaint.measureText(segs[i].text)
            widths[i] = w
            sum += w
        }
        segmentWidths = widths
        totalTextWidth = sum
    }

    private fun updateTargetScroll(immediate: Boolean) {
        val viewportW = (width - paddingLeft - paddingRight).toFloat().coerceAtLeast(0f)
        targetScrollX = FloatingLyricScrollMath.computeTargetScrollX(
            textWidthPx = totalTextWidth,
            viewportWidthPx = viewportW,
            progressFraction = progressFraction
        )
        if (immediate) {
            currentScrollX = targetScrollX
        } else {
            ensureAnimating()
        }
    }

    private fun ensureAnimating() {
        if (abs(targetScrollX - currentScrollX) < 0.5f) {
            if (currentScrollX != targetScrollX) {
                currentScrollX = targetScrollX
                invalidate()
            }
            return
        }
        if (!animScheduled && isAttachedToWindow) {
            animScheduled = true
            postOnAnimation(animateStep)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cachedFadeWidth = -1
        updateTargetScroll(immediate = true)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = MeasureSpec.getSize(widthMeasureSpec)
        val fm = basePaint.fontMetrics
        val shadowPad = dpToPx(6f).toInt()
        val desiredH = (fm.descent - fm.ascent + paddingTop + paddingBottom + shadowPad).toInt()
            .coerceAtLeast(dpToPx(22f).toInt())
        setMeasuredDimension(
            resolveSize(desiredW, widthMeasureSpec),
            resolveSize(desiredH, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (text.isEmpty() || segments.isEmpty()) return

        val viewportW = (width - paddingLeft - paddingRight).toFloat()
        if (viewportW <= 1f) return

        val fm = basePaint.fontMetrics
        val baselineY = (height - (fm.descent + fm.ascent)) * 0.5f
        val overflows = totalTextWidth > viewportW + 0.5f

        val startX = if (overflows) {
            paddingLeft - currentScrollX
        } else {
            paddingLeft + (viewportW - totalTextWidth) * 0.5f
        }

        val showLeftFade = overflows && currentScrollX > 2f
        val showRightFade = overflows && currentScrollX < (totalTextWidth - viewportW - 2f)
        val saveCount = if (showLeftFade || showRightFade) {
            canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        } else {
            canvas.save()
        }

        var cursorX = startX
        for (i in segments.indices) {
            basePaint.typeface = resolveTypefaceFor(segments[i].slot)
            canvas.drawText(segments[i].text, cursorX, baselineY, basePaint)
            cursorX += segmentWidths[i]
        }

        if (showLeftFade || showRightFade) {
            updateFadeShaderIfNeeded(width, showLeftFade, showRightFade)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)
        }
        canvas.restoreToCount(saveCount)
    }

    private fun updateFadeShaderIfNeeded(w: Int, leftFade: Boolean, rightFade: Boolean) {
        if (w <= 0) return
        if (cachedFadeWidth == w && cachedLeftFade == leftFade && cachedRightFade == rightFade) return
        cachedFadeWidth = w
        cachedLeftFade = leftFade
        cachedRightFade = rightFade
        val edgeFrac = (fadeEdgePx / w.toFloat()).coerceIn(0.02f, 0.25f)
        val leftColor = if (leftFade) Color.TRANSPARENT else Color.BLACK
        val rightColor = if (rightFade) Color.TRANSPARENT else Color.BLACK
        fadePaint.shader = LinearGradient(
            0f,
            0f,
            w.toFloat(),
            0f,
            intArrayOf(leftColor, Color.BLACK, Color.BLACK, rightColor),
            floatArrayOf(0f, edgeFrac, 1f - edgeFrac, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(animateStep)
        animScheduled = false
        super.onDetachedFromWindow()
    }

    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
}
