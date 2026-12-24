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
    private var highlightParams: WindowManager.LayoutParams? = null
    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var isPaused: Boolean = false

    private var screenW = context.resources.displayMetrics.widthPixels
    private var screenH = context.resources.displayMetrics.heightPixels
    private var dockedRight = false

    fun show(realWidthPx: Int, realHeightPx: Int): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        if (realWidthPx > 0) screenW = realWidthPx
        if (realHeightPx > 0) screenH = realHeightPx

        if (highlightView == null) {
            val hView = HighlightOverlayView(context)
            val hParams = WindowManager.LayoutParams(
                screenW,
                screenH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val added = runCatching {
                windowManager.addView(hView, hParams)
                highlightView = hView
                highlightParams = hParams
                true
            }.getOrDefault(false)
            if (!added) return false
        }

        if (bubbleView == null) {
            val density = context.resources.displayMetrics.density
            val edgeMargin = (10 * density).toInt()
            dockedRight = false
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
                x = edgeMargin
                // Place cleanly in the empty white margin above the board (clear of arrows & pause button!)
                y = (screenH * 0.145f).toInt().coerceAtLeast((52 * density).toInt())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            val bView = FloatingBubbleView(
                context = context,
                onDragBy = { dx, dy ->
                    val v = bubbleView ?: return@FloatingBubbleView
                    val p = bubbleParams ?: return@FloatingBubbleView
                    if (!v.isAttachedToWindow) return@FloatingBubbleView
                    val loc = IntArray(2)
                    // Switch from END gravity to START on first horizontal drag step so finger tracking is 1:1.
                    if ((p.gravity and Gravity.END) == Gravity.END) {
                        v.getLocationOnScreen(loc)
                        p.gravity = Gravity.TOP or Gravity.START
                        p.x = loc[0]
                    }
                    val maxX = (screenW - v.width.coerceAtLeast((52 * density).toInt())).coerceAtLeast(0)
                    val minY = (28 * density).toInt()
                    val maxY = (screenH - (72 * density).toInt()).coerceAtLeast(minY + 48)
                    p.x = (p.x + dx).coerceIn(0, maxX)
                    p.y = (p.y + dy).coerceIn(minY, maxY)
                    runCatching { windowManager.updateViewLayout(v, p) }
                },
                onDragFinished = {
                    val v = bubbleView ?: return@FloatingBubbleView
                    val p = bubbleParams ?: return@FloatingBubbleView
                    if (!v.isAttachedToWindow) return@FloatingBubbleView
                    val loc = IntArray(2)
                    v.getLocationOnScreen(loc)
                    val centerX = loc[0] + v.width / 2f
                    val shouldDockRight = centerX >= screenW / 2f
                    dockedRight = shouldDockRight
                    v.setDockedRight(shouldDockRight)
                    p.gravity = Gravity.TOP or if (shouldDockRight) Gravity.END else Gravity.START
                    p.x = edgeMargin
                    val minY = (28 * density).toInt()
                    val maxY = (screenH - (72 * density).toInt()).coerceAtLeast(minY + 48)
                    p.y = p.y.coerceIn(minY, maxY)
                    runCatching { windowManager.updateViewLayout(v, p) }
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
     * Temporarily skips drawing the highlight layer during an explicit full re-scan.
     * Uses View.INVISIBLE (NOT View.GONE) so WindowManager never triggers full layout passes
     * or hardware layer tear-downs twice per scan!
     */
    fun setHighlightTemporarilyHiddenForCleanScan(hidden: Boolean) {
        val targetVis = when {
            isPaused -> View.GONE
            hidden -> View.INVISIBLE
            else -> View.VISIBLE
        }
        highlightView?.let { v ->
            if (v.visibility != targetVis) {
                v.visibility = targetVis
            }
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
        val sizeChanged = (realWidthPx > 0 && realWidthPx != screenW) ||
            (realHeightPx > 0 && realHeightPx != screenH)
        if (realWidthPx > 0) screenW = realWidthPx
        if (realHeightPx > 0) screenH = realHeightPx

        highlightView?.let { v ->
            if (sizeChanged && v.isAttachedToWindow) {
                highlightParams?.let { p ->
                    p.width = screenW
                    p.height = screenH
                    runCatching { windowManager.updateViewLayout(v, p) }
                }
            }
            val targetVis = if (isOverlayPaused) View.GONE else View.VISIBLE
            if (v.visibility != targetVis) v.visibility = targetVis
            v.updateOverlayState(
                detected = detectedBoard,
                result = solveResult,
                highlightMode = mode,
                appSettings = settings,
                realScreenW = screenW,
                realScreenH = screenH
            )
        }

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
     * Sub-millisecond (<0.2ms) zero-allocation partial overlay erase for Ultra Turbo 20ms mode:
     * Drops only the just-tapped arrow's pixels and updates only text counters (NO drawable churn!).
     */
    fun eraseArrowInstant(
        arrowId: Int,
        safeCount: Int,
        remainingCount: Int,
        liveEta: String?
    ) {
        highlightView?.eraseArrowInstant(arrowId)
        bubbleView?.updateCountsOnly(
            safeArrowCount = safeCount,
            totalRemainingCount = remainingCount,
            liveEta = liveEta
        )
    }

    fun hide() {
        bubbleView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        bubbleView = null
        bubbleParams = null

        highlightView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        highlightView = null
        highlightParams = null
    }
}
