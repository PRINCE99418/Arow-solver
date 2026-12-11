package com.example.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.example.data.AppSettings
import com.example.data.HighlightMode
import com.example.solver.SolveResult
import com.example.vision.DetectedBoard

/**
 * Safely manages the two WindowManager overlays:
 * 1. Full-screen touch-passthrough [HighlightOverlayView] (FLAG_NOT_TOUCHABLE)
 * 2. Draggable [FloatingBubbleView] with quick controls
 */
class OverlayController(
    private val context: Context,
    private val onScanClick: () -> Unit,
    private val onNextMoveClick: () -> Unit,
    private val onShowSafeClick: () -> Unit,
    private val onFullSolutionClick: () -> Unit,
    private val onToggleAutoScanClick: () -> Unit,
    private val onCloseClick: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var highlightView: HighlightOverlayView? = null
    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var screenW = context.resources.displayMetrics.widthPixels
    private var screenH = context.resources.displayMetrics.heightPixels

    fun show(realWidthPx: Int, realHeightPx: Int): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        if (realWidthPx > 0) screenW = realWidthPx
        if (realHeightPx > 0) screenH = realHeightPx

        // 1. Add full-screen transparent highlight overlay FIRST (so bubble stays above it).
        if (highlightView == null) {
            val hView = HighlightOverlayView(context)
            val hParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val added = runCatching {
                windowManager.addView(hView, hParams)
                highlightView = hView
                true
            }.getOrDefault(false)
            if (!added) return false
        }

        // 2. Add draggable floating bubble above the highlight layer.
        if (bubbleView == null) {
            val density = context.resources.displayMetrics.density
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (16 * density).toInt()
                y = (screenH * 0.28f).toInt()
            }

            val bView = FloatingBubbleView(
                context = context,
                onDragBy = { dx, dy ->
                    val p = bubbleParams ?: return@FloatingBubbleView
                    p.x = (p.x + dx).coerceIn(0, (screenW - (60 * density).toInt()).coerceAtLeast(0))
                    p.y = (p.y + dy).coerceIn((32 * density).toInt(), (screenH - (96 * density).toInt()).coerceAtLeast(100))
                    runCatching { windowManager.updateViewLayout(bubbleView, p) }
                },
                onDragFinished = {
                    val p = bubbleParams ?: return@FloatingBubbleView
                    val margin = (12 * density).toInt()
                    val snapRight = (screenW - (68 * density).toInt()).coerceAtLeast(margin)
                    p.x = if (p.x + (28 * density) < screenW / 2f) margin else snapRight
                    runCatching { windowManager.updateViewLayout(bubbleView, p) }
                },
                onScanClick = onScanClick,
                onNextMoveClick = onNextMoveClick,
                onShowSafeClick = onShowSafeClick,
                onFullSolutionClick = onFullSolutionClick,
                onToggleAutoScanClick = onToggleAutoScanClick,
                onCloseClick = onCloseClick
            )

            val added = runCatching {
                windowManager.addView(bView, params)
                bubbleView = bView
                bubbleParams = params
                true
            }.getOrDefault(false)
            if (!added) {
                hide()
                return false
            }
        }
        return true
    }

    /**
     * Temporarily hides our own overlays during a MediaProjection capture frame so
     * highlight strokes never interfere with board computer vision.
     */
    fun setTemporarilyHiddenForCapture(hidden: Boolean) {
        val vis = if (hidden) View.INVISIBLE else View.VISIBLE
        highlightView?.visibility = vis
        bubbleView?.visibility = vis
    }

    fun updateVisuals(
        detectedBoard: DetectedBoard?,
        solveResult: SolveResult?,
        mode: HighlightMode,
        isAutoScan: Boolean,
        isScanning: Boolean,
        settings: AppSettings,
        realWidthPx: Int,
        realHeightPx: Int
    ) {
        if (realWidthPx > 0) screenW = realWidthPx
        if (realHeightPx > 0) screenH = realHeightPx
        highlightView?.updateOverlayState(
            detected = detectedBoard,
            result = solveResult,
            highlightMode = mode,
            appSettings = settings,
            realScreenW = screenW,
            realScreenH = screenH
        )
        bubbleView?.updateState(
            mode = mode,
            isAutoScan = isAutoScan,
            scanning = isScanning,
            settings = settings
        )
    }

    fun hide() {
        bubbleView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        bubbleView = null
        bubbleParams = null

        highlightView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        highlightView = null
    }
}
