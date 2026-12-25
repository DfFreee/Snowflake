package com.rcmiku.music.island

import android.content.Context
import android.os.Build
import android.view.WindowInsets
import android.view.WindowManager

/**
 * WindowManager layout flags, DisplayCutout anchoring, and safe-zone geometry helpers
 * extracted from DynamicIslandOverlayController with zero behavior change.
 */
internal object DynamicIslandGeometry {

    const val FIXED_WINDOW_WIDTH_RATIO = 0.94f
    const val COMPACT_CARD_WIDTH_RATIO = 0.84f
    const val COMPACT_CARD_HEIGHT_DP = 58f
    const val BELOW_CUTOUT_MARGIN_DP = 6f
    const val MIN_STATUS_BAR_DP = 24f
    const val FALLBACK_BELOW_CUTOUT_DP = 36f

    fun computeFixedWindowWidthPx(screenWidthPx: Int): Int =
        (screenWidthPx * FIXED_WINDOW_WIDTH_RATIO).toInt().coerceAtLeast(1)

    fun computeCompactCardWidthPx(screenWidthPx: Int): Float =
        screenWidthPx * COMPACT_CARD_WIDTH_RATIO

    fun computeBelowCutoutOffsetPx(
        statusTopPx: Int,
        cutoutTopPx: Int,
        minBarPx: Int,
        marginPx: Int
    ): Int = maxOf(statusTopPx, cutoutTopPx, minBarPx) + marginPx

    fun computeOverlayWindowHeightPx(belowCutoutTopPx: Int, windowHeightPx: Int): Int =
        belowCutoutTopPx + windowHeightPx.coerceAtLeast(0)

    fun resolveScreenWidthPx(ctx: Context, wm: WindowManager): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wm.currentWindowMetrics.bounds.width() }
                .getOrDefault(ctx.resources.displayMetrics.widthPixels)
        } else {
            ctx.resources.displayMetrics.widthPixels
        }

    fun resolveFixedWindowWidthPx(ctx: Context, wm: WindowManager): Int =
        computeFixedWindowWidthPx(resolveScreenWidthPx(ctx, wm))

    fun resolveTopCutoutRect(
        ctx: Context,
        wm: WindowManager
    ): DynamicIslandCutoutGeometry.CutoutRect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val metricsInsets = wm.currentWindowMetrics.windowInsets
            val cutout = metricsInsets.displayCutout ?: return@runCatching null
            val statusTop = metricsInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val topRect = cutout.boundingRectTop.takeIf { !it.isEmpty }
                ?: cutout.boundingRects.firstOrNull {
                    it.top <= maxOf(statusTop, dpToPx(ctx, MIN_STATUS_BAR_DP)) && it.width() > 0 && it.height() > 0
                }
            topRect?.let {
                DynamicIslandCutoutGeometry.CutoutRect(
                    left = it.left,
                    top = it.top,
                    right = it.right,
                    bottom = it.bottom
                )
            }
        }.getOrNull()
    }

    fun resolveCutoutAnchor(ctx: Context, wm: WindowManager): DynamicIslandCutoutGeometry.CutoutAnchor {
        val screenW = resolveScreenWidthPx(ctx, wm)
        val windowW = resolveFixedWindowWidthPx(ctx, wm).toFloat()
        val windowLeft = ((screenW - windowW) * 0.5f).coerceAtLeast(0f)
        val belowCutoutTopPx = resolveBelowCutoutTopPx(ctx, wm).toFloat()
        val compactCardW = computeCompactCardWidthPx(screenW)
        val compactCardH = dpToPx(ctx, COMPACT_CARD_HEIGHT_DP).toFloat()
        val cutoutRect = resolveTopCutoutRect(ctx, wm)
        return DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = belowCutoutTopPx,
            compactCardWidthPx = compactCardW,
            compactCardHeightPx = compactCardH,
            cutoutRect = cutoutRect
        )
    }

    fun buildBaseFlags(watchOutside: Boolean): Int {
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        return if (watchOutside) base or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else base
    }

    fun resolveBelowCutoutTopPx(ctx: Context, wm: WindowManager): Int {
        val marginPx = dpToPx(ctx, BELOW_CUTOUT_MARGIN_DP)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val metricsInsets = wm.currentWindowMetrics.windowInsets
                val statusTop = metricsInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                val cutoutTop = metricsInsets.displayCutout?.safeInsetTop ?: 0
                computeBelowCutoutOffsetPx(
                    statusTopPx = statusTop,
                    cutoutTopPx = cutoutTop,
                    minBarPx = dpToPx(ctx, MIN_STATUS_BAR_DP),
                    marginPx = marginPx
                )
            }.getOrDefault(dpToPx(ctx, FALLBACK_BELOW_CUTOUT_DP))
        } else {
            val resId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
            val statusBarPx = if (resId > 0) {
                ctx.resources.getDimensionPixelSize(resId)
            } else {
                dpToPx(ctx, MIN_STATUS_BAR_DP)
            }
            statusBarPx + marginPx
        }
    }

    fun dpToPx(ctx: Context, dp: Float): Int =
        (dp * ctx.resources.displayMetrics.density).toInt()
}
