package com.example.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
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
 * 2. Draggable [FloatingBubbleView] with TURBO, clean Gray/Green toggles, and Emergency Stop
 */
class OverlayController(
    private val context: Context,
    private val onScanClick: () -> Unit,
    private val onToggleTurboClick: () -> Unit,
    private val onToggleAutoChainClick: () -> Unit,
    private val onToggleOverlayClick: () -> Unit,
    private val onToggleAutoScanClick: () -> Unit,
    private val onToggleAutoTapClick: () -> Unit,
    private val onKeySniperClick: () -> Unit,
    private val onToggleXrayClick: () -> Unit,
    private val onWaveClearClick: () -> Unit,
    private val onToggleChainPreviewClick: () -> Unit,
    private val onToggleStealthOrbClick: () -> Unit,
    private val onEmergencyStopClick: () -> Unit,
    private val onQuickColorClick: () -> Unit,
    private val onCloseClick: () -> Unit,
    private val onPhysicalTouchOutside: () -> Unit = {}
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var highlightView: HighlightOverlayView? = null
    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var isPaused: Boolean = false

    private var screenW = context.resources.displayMetrics.widthPixels
    private var screenH = context.resources.displayMetrics.heightPixels

    fun show(realWidthPx: Int, realHeightPx: Int): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        if (realWidthPx > 0) screenW = realWidthPx
        if (realHeightPx > 0) screenH = realHeightPx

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

        if (bubbleView == null) {
            val density = context.resources.displayMetrics.density
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (12 * density).toInt()
                y = (screenH * 0.24f).toInt()
            }

            val bView = FloatingBubbleView(
                context = context,
                onDragBy = { dx, dy ->
                    val p = bubbleParams ?: return@FloatingBubbleView
                    p.x = (p.x + dx).coerceIn(0, (screenW - (56 * density).toInt()).coerceAtLeast(0))
                    p.y = (p.y + dy).coerceIn((28 * density).toInt(), (screenH - (96 * density).toInt()).coerceAtLeast(100))
                    runCatching { windowManager.updateViewLayout(bubbleView, p) }
                },
                onDragFinished = {
                    val p = bubbleParams ?: return@FloatingBubbleView
                    val margin = (10 * density).toInt()
                    val snapRight = (screenW - (62 * density).toInt()).coerceAtLeast(margin)
                    p.x = if (p.x + (26 * density) < screenW / 2f) margin else snapRight
                    runCatching { windowManager.updateViewLayout(bubbleView, p) }
                },
                onScanClick = onScanClick,
                onToggleTurboClick = onToggleTurboClick,
                onToggleAutoChainClick = onToggleAutoChainClick,
                onToggleOverlayClick = onToggleOverlayClick,
                onToggleAutoScanClick = onToggleAutoScanClick,
                onToggleAutoTapClick = onToggleAutoTapClick,
                onKeySniperClick = onKeySniperClick,
                onToggleXrayClick = onToggleXrayClick,
                onWaveClearClick = onWaveClearClick,
                onToggleChainPreviewClick = onToggleChainPreviewClick,
                onToggleStealthOrbClick = onToggleStealthOrbClick,
                onEmergencyStopClick = onEmergencyStopClick,
                onQuickColorClick = onQuickColorClick,
                onCloseClick = onCloseClick,
                onPhysicalTouchOutside = onPhysicalTouchOutside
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
     * Temporarily hides ONLY the highlight layer during an explicit full re-scan.
     * NEVER hides the floating menu bubble, completely eliminating menu flicker!
     */
    fun setHighlightTemporarilyHiddenForCleanScan(hidden: Boolean) {
        highlightView?.visibility = when {
            hidden || isPaused -> View.GONE
            else -> View.VISIBLE
        }
    }

    fun setOverlayPaused(paused: Boolean) {
        isPaused = paused
        highlightView?.visibility = if (paused) View.GONE else View.VISIBLE
    }

    fun isMenuExpanded(): Boolean = bubbleView?.isPanelExpanded() == true

    fun collapseMenu() {
        bubbleView?.collapsePanel()
    }

    fun getHighlightedPrimaryIds(): Set<Int> = highlightView?.getHighlightedPrimaryIds().orEmpty()
    fun getHighlightedSecondaryIds(): Set<Int> = highlightView?.getHighlightedSecondaryIds().orEmpty()
    fun hasVisibleHighlights(): Boolean = highlightView?.hasVisibleHighlights() == true

    /**
     * Returns the current screen bounds of the floating bubble / expanded menu so BOTH
     * PixelBufferAnalyzer (clean scan) and ZeroFlickerTapTracker skip pixels underneath the HUD!
     */
    fun getBubbleScreenRect(): Rect? {
        val view = bubbleView ?: return null
        if (view.visibility != View.VISIBLE || view.width <= 0 || view.height <= 0) return null
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + view.width, loc[1] + view.height)
    }

    fun updateVisuals(
        detectedBoard: DetectedBoard?,
        solveResult: SolveResult?,
        mode: HighlightMode,
        isAutoScan: Boolean,
        isAutoTap: Boolean,
        isTurbo: Boolean,
        isAutoChain: Boolean,
        isStandbyNext: Boolean,
        liveEta: String?,
        isOverlayPaused: Boolean,
        isScanning: Boolean,
        settings: AppSettings,
        realWidthPx: Int,
        realHeightPx: Int
    ) {
        isPaused = isOverlayPaused
        if (realWidthPx > 0) screenW = realWidthPx
        if (realHeightPx > 0) screenH = realHeightPx

        highlightView?.visibility = if (isOverlayPaused) View.GONE else View.VISIBLE
        highlightView?.updateOverlayState(
            detected = detectedBoard,
            result = solveResult,
            highlightMode = mode,
            appSettings = settings,
            realScreenW = screenW,
            realScreenH = screenH
        )

        val safeCount = when (solveResult) {
            is SolveResult.Solved -> solveResult.freeNow.size
            is SolveResult.NoSolution -> solveResult.freeNow.size
            else -> 0
        }
        val remainingCount = detectedBoard?.board?.arrows?.size ?: 0

        bubbleView?.updateState(
            isAutoScan = isAutoScan,
            isAutoTap = isAutoTap,
            isTurbo = isTurbo,
            isAutoChain = isAutoChain,
            isChainPreview = mode == HighlightMode.CHAIN_PREVIEW,
            isStandbyNext = isStandbyNext,
            liveEta = liveEta,
            isPaused = isOverlayPaused,
            scanning = isScanning,
            safeArrowCount = safeCount,
            totalRemainingCount = remainingCount,
            settings = settings
        )
    }

    /**
     * Zero-allocation live ETA timer tick for the popup pill beside STOP ULTRA.
     */
    fun updateEtaOnly(liveEta: String?) {
        bubbleView?.updateEtaOnly(liveEta)
    }

    /**
     * Sub-millisecond (<0.2ms) partial overlay erase for Ultra Turbo 20ms mode:
     * Drops only the just-tapped arrow's pixels without reallocating or rebuilding the whole board!
     */
    fun eraseArrowInstant(
        arrowId: Int,
        safeCount: Int,
        remainingCount: Int,
        isAutoScan: Boolean,
        isAutoTap: Boolean,
        isTurbo: Boolean,
        isAutoChain: Boolean,
        liveEta: String?,
        settings: AppSettings
    ) {
        highlightView?.eraseArrowInstant(arrowId)
        bubbleView?.updateState(
            isAutoScan = isAutoScan,
            isAutoTap = isAutoTap,
            isTurbo = isTurbo,
            isAutoChain = isAutoChain,
            isChainPreview = false,
            isStandbyNext = false,
            liveEta = liveEta,
            isPaused = isPaused,
            scanning = false,
            safeArrowCount = safeCount,
            totalRemainingCount = remainingCount,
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
