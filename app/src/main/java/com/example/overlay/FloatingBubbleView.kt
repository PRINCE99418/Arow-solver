package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.autotap.ArrowAutoTapService
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.HighlightMode
import kotlin.math.abs

/**
 * Pro Dark-Glass Floating Assistant HUD.
 *
 * Compact 2-column control deck designed to stay out of the puzzle board's way:
 * - Live counter badge: Safe count & remaining arrows
 * - Primary row: Scan | Pause/Hide Overlay (temporarily hides all highlights cleanly!)
 * - 2x3 Mode & Helper Grid:
 *     Show All Safe  |  Next Move (#1)
 *     Best Unblocker |  3-Step Chain
 *     Full Solution  |  Exit Path Beam (ON/OFF)
 * - Fast Controls Row: Auto-Scan (zero-flicker) | Quick Color Switch
 * - Exit Guide button
 */
@SuppressLint("ViewConstructor")
class FloatingBubbleView(
    context: Context,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragFinished: () -> Unit,
    private val onScanClick: () -> Unit,
    private val onTogglePauseOverlayClick: () -> Unit,
    private val onShowSafeClick: () -> Unit,
    private val onNextMoveClick: () -> Unit,
    private val onBestUnblockerClick: () -> Unit,
    private val onChainPreviewClick: () -> Unit,
    private val onFullSolutionClick: () -> Unit,
    private val onToggleExitPathsClick: () -> Unit,
    private val onToggleAutoScanClick: () -> Unit,
    private val onToggleAutoTapClick: () -> Unit,
    private val onQuickColorClick: () -> Unit,
    private val onCloseClick: () -> Unit,
    private val onPhysicalTouchOutside: () -> Unit = {}
) : LinearLayout(context) {

    private var expanded = false
    private var activeMode: HighlightMode = HighlightMode.SHOW_ALL_SAFE
    private var autoScanOn: Boolean = false
    private var autoTapOn: Boolean = false
    private var overlayPaused: Boolean = false
    private var isScanning: Boolean = false
    private var safeCount: Int = 0
    private var remainingCount: Int = 0
    private var currentSettings: AppSettings = AppSettings()

    private val orbHeaderRow: LinearLayout
    private val bubbleOrb: FrameLayout
    private val orbGlyph: TextView
    private val orbStatusDot: View
    private val quickStopAutoTapPill: TextView
    private val panelContainer: LinearLayout

    private val statsHeader: TextView
    private val btnScan: TextView
    private val btnPauseHide: TextView
    private val btnSafe: TextView
    private val btnNext: TextView
    private val btnBestUnblocker: TextView
    private val btnChain: TextView
    private val btnFull: TextView
    private val btnExitRay: TextView
    private val btnAuto: TextView
    private val btnColor: TextView
    private val btnAutoTap: TextView
    private val btnClose: TextView

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragging = false

    init {
        orientation = VERTICAL
        gravity = Gravity.START

        // 1. Sleek docked glowing orb
        val orbSize = dp(52)
        bubbleOrb = FrameLayout(context).apply {
            layoutParams = LayoutParams(orbSize, orbSize)
            elevation = dp(10).toFloat()
            contentDescription = "Arrow Guide Floating Bubble"
        }

        orbGlyph = TextView(context).apply {
            text = "➤"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        orbStatusDot = View(context).apply {
            val dotSize = dp(11)
            layoutParams = FrameLayout.LayoutParams(dotSize, dotSize).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dp(4)
                marginEnd = dp(4)
            }
            visibility = GONE
        }

        bubbleOrb.addView(orbGlyph)
        bubbleOrb.addView(orbStatusDot)

        // Compact 1-tap instant red STOP pill shown beside the orb whenever Safe Auto-Tap is active
        quickStopAutoTapPill = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(44)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(10).toFloat()
            contentDescription = "Stop Safe Auto-Tap Immediately"
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(44)).apply {
                marginStart = dp(6)
                gravity = Gravity.CENTER_VERTICAL
            }
            visibility = GONE
            // Instant ACTION_DOWN kill-switch (0ms latency — cannot be swallowed by any gesture!)
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    ArrowAutoTapService.disarmImmediately()
                    if (autoTapOn) {
                        onToggleAutoTapClick()
                    }
                    true
                } else {
                    true
                }
            }
        }

        orbHeaderRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            addView(bubbleOrb)
            addView(quickStopAutoTapPill)
        }

        // 2. Compact Dark-Glass Control Deck
        panelContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(8))
            layoutParams = LayoutParams(dp(236), LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            elevation = dp(14).toFloat()
            visibility = GONE
        }

        statsHeader = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        panelContainer.addView(statsHeader)

        btnScan = createGridChip(bold = true) { onScanClick() }
        btnPauseHide = createGridChip(bold = true) { onTogglePauseOverlayClick() }
        panelContainer.addView(twoColumnRow(btnScan, btnPauseHide))

        btnSafe = createGridChip { onShowSafeClick() }
        btnNext = createGridChip { onNextMoveClick() }
        panelContainer.addView(twoColumnRow(btnSafe, btnNext))

        btnBestUnblocker = createGridChip { onBestUnblockerClick() }
        btnChain = createGridChip { onChainPreviewClick() }
        panelContainer.addView(twoColumnRow(btnBestUnblocker, btnChain))

        btnFull = createGridChip { onFullSolutionClick() }
        btnExitRay = createGridChip { onToggleExitPathsClick() }
        panelContainer.addView(twoColumnRow(btnFull, btnExitRay))

        btnAuto = createGridChip(bold = true) { onToggleAutoScanClick() }
        btnColor = createGridChip { onQuickColorClick() }
        panelContainer.addView(twoColumnRow(btnAuto, btnColor))

        btnAutoTap = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(42)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            // Instant ACTION_DOWN stop when ON (same button turns OFF in 0ms!), normal tap to turn ON.
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (autoTapOn) {
                            ArrowAutoTapService.disarmImmediately()
                            onToggleAutoTapClick()
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!autoTapOn) {
                            v.performClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            setOnClickListener {
                if (!autoTapOn) {
                    onToggleAutoTapClick()
                }
            }
        }
        panelContainer.addView(btnAutoTap)

        btnClose = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(38)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
            setOnClickListener {
                ArrowAutoTapService.disarmImmediately()
                onCloseClick()
            }
        }
        panelContainer.addView(btnClose)

        addView(orbHeaderRow)
        addView(panelContainer)

        setupDragAndToggle()
        applyVisualState()
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            // Detect genuine physical user touches anywhere else on the phone so Auto-Tap yields immediately!
            if (autoTapOn && !ArrowAutoTapService.isWithinSyntheticTapWindow()) {
                onPhysicalTouchOutside()
            }
            return false
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun twoColumnRow(left: View, right: View): LinearLayout {
        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            val leftParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(3)
            }
            val rightParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3)
            }
            addView(left, leftParams)
            addView(right, rightParams)
        }
    }

    private fun createGridChip(bold: Boolean = false, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            maxLines = 1
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragAndToggle() {
        bubbleOrb.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val totalDx = event.rawX - downRawX
                    val totalDy = event.rawY - downRawY
                    if (!dragging && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val stepDx = (event.rawX - lastRawX).toInt()
                        val stepDy = (event.rawY - lastRawY).toInt()
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        onDragBy(stepDx, stepDy)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        onDragFinished()
                    } else {
                        expanded = !expanded
                        panelContainer.visibility = if (expanded) VISIBLE else GONE
                        applyVisualState()
                    }
                    dragging = false
                    true
                }

                else -> false
            }
        }
    }

    fun collapsePanel() {
        if (expanded) {
            expanded = false
            panelContainer.visibility = GONE
            applyVisualState()
        }
    }

    fun updateState(
        mode: HighlightMode,
        isAutoScan: Boolean,
        isAutoTap: Boolean,
        isPaused: Boolean,
        scanning: Boolean,
        safeArrowCount: Int,
        totalRemainingCount: Int,
        settings: AppSettings
    ) {
        activeMode = mode
        autoScanOn = isAutoScan
        autoTapOn = isAutoTap
        overlayPaused = isPaused
        isScanning = scanning
        safeCount = safeArrowCount
        remainingCount = totalRemainingCount
        currentSettings = settings
        applyVisualState()
    }

    private fun applyVisualState() {
        val accent = currentSettings.activeHighlightColorInt
        val isHi = currentSettings.language == AppLanguage.HINGLISH
        val amber = Color.rgb(245, 158, 11)
        val cyan = Color.rgb(56, 189, 248)
        val violet = Color.rgb(168, 85, 247)

        val orbColor = when {
            overlayPaused -> amber
            autoTapOn -> violet
            isScanning -> amber
            else -> accent
        }

        bubbleOrb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(242, 11, 16, 26))
            setStroke(dp(if (autoScanOn || autoTapOn || overlayPaused) 3 else 2), orbColor)
        }
        orbGlyph.setTextColor(orbColor)
        orbGlyph.text = when {
            expanded -> "✕"
            overlayPaused -> "⏸"
            autoTapOn -> "⚡"
            else -> "➤"
        }

        orbStatusDot.visibility = if ((autoScanOn || autoTapOn) && !overlayPaused) VISIBLE else GONE
        orbStatusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (autoTapOn) violet else accent)
            setStroke(dp(1), Color.rgb(11, 15, 23))
        }

        // Show compact 1-tap red STOP pill beside the orb whenever Auto-Tap is actively running
        quickStopAutoTapPill.visibility = if (autoTapOn && !expanded) VISIBLE else GONE
        quickStopAutoTapPill.text = if (isHi) "⏹ STOP" else "⏹ STOP"
        quickStopAutoTapPill.setTextColor(Color.WHITE)
        quickStopAutoTapPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22).toFloat()
            setColor(Color.argb(242, 220, 38, 38))
            setStroke(dp(2), Color.rgb(254, 202, 202))
        }

        panelContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.argb(242, 11, 16, 26))
            setStroke(dp(1), withAlpha(if (autoTapOn) violet else accent, 125))
        }

        // Live progress header
        statsHeader.text = when {
            overlayPaused && isHi -> "⏸ OVERLAY RUKA HUA HAI"
            overlayPaused -> "⏸ OVERLAY HIDDEN"
            autoTapOn && remainingCount > 0 -> "⚡ AUTO-TAP • $safeCount Safe / $remainingCount"
            autoTapOn -> "⚡ SAFE AUTO-TAP ACTIVE"
            remainingCount > 0 && isHi -> "✓ $safeCount Safe  •  $remainingCount Baaki"
            remainingCount > 0 -> "✓ $safeCount Safe  •  $remainingCount Left"
            isHi -> "⚡ Scan dabao board padhne ko"
            else -> "⚡ Tap Scan over game board"
        }
        val headerColor = when {
            overlayPaused -> amber
            autoTapOn -> violet
            else -> accent
        }
        statsHeader.setTextColor(headerColor)
        statsHeader.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(withAlpha(headerColor, 34))
        }

        btnScan.text = when {
            isScanning -> "⏳ ..."
            isHi -> "⚡ Scan"
            else -> "⚡ Scan"
        }
        btnPauseHide.text = when {
            overlayPaused && isHi -> "▶ Chalu Karo"
            overlayPaused -> "▶ Resume"
            isHi -> "⏸ Hide Karo"
            else -> "⏸ Hide"
        }
        btnSafe.text = if (isHi) "✓ All Safe" else "✓ All Safe"
        btnNext.text = "① Next"
        btnBestUnblocker.text = if (isHi) "🔥 Best Key" else "🔥 Best Key"
        btnChain.text = if (isHi) "🔗 3-Step" else "🔗 3-Step"
        btnFull.text = "1-2-3 All"
        btnExitRay.text = if (currentSettings.showExitPaths) "📏 Ray: ON" else "📏 Ray: OFF"
        btnAuto.text = if (autoScanOn) "● Auto: ON" else "○ Auto: OFF"
        btnColor.text = if (isHi) "🎨 Color" else "🎨 Color"
        btnAutoTap.text = when {
            autoTapOn && isHi -> "⚡ Safe Auto-Tap: ON (Roko)"
            autoTapOn -> "⚡ Safe Auto-Tap: ON (Stop)"
            isHi -> "🤖 Safe Auto-Tap: OFF"
            else -> "🤖 Safe Auto-Tap: OFF"
        }
        btnClose.text = if (isHi) "✕ Guide Band Karo" else "✕ Exit Guide"

        val idleBg = Color.argb(215, 22, 31, 46)
        val idleText = Color.rgb(226, 232, 240)
        val idleBorder = Color.argb(85, 148, 163, 184)

        styleChip(btnScan, bg = accent, textColor = Color.rgb(8, 12, 20), border = accent)
        styleChip(
            btnPauseHide,
            bg = if (overlayPaused) amber else Color.argb(65, 245, 158, 11),
            textColor = if (overlayPaused) Color.rgb(15, 18, 24) else Color.rgb(253, 224, 71),
            border = amber
        )
        styleModeChip(btnSafe, activeMode == HighlightMode.SHOW_ALL_SAFE, accent, idleBg, idleText, idleBorder)
        styleModeChip(btnNext, activeMode == HighlightMode.NEXT_MOVE, accent, idleBg, idleText, idleBorder)
        styleModeChip(btnBestUnblocker, activeMode == HighlightMode.BEST_UNBLOCKER, accent, idleBg, idleText, idleBorder)
        styleModeChip(btnChain, activeMode == HighlightMode.CHAIN_PREVIEW, accent, idleBg, idleText, idleBorder)
        styleModeChip(btnFull, activeMode == HighlightMode.FULL_SOLUTION, accent, idleBg, idleText, idleBorder)
        styleModeChip(btnExitRay, currentSettings.showExitPaths, cyan, idleBg, idleText, idleBorder)
        styleModeChip(btnAuto, autoScanOn, cyan, idleBg, idleText, idleBorder)
        styleChip(btnColor, bg = withAlpha(accent, 45), textColor = accent, border = withAlpha(accent, 170))
        styleChip(
            btnAutoTap,
            bg = if (autoTapOn) violet else Color.argb(58, 168, 85, 247),
            textColor = if (autoTapOn) Color.WHITE else Color.rgb(216, 180, 254),
            border = violet
        )
        styleChip(
            btnClose,
            bg = Color.argb(55, 239, 68, 68),
            textColor = Color.rgb(252, 165, 165),
            border = Color.argb(145, 239, 68, 68)
        )
    }

    private fun styleModeChip(
        view: TextView,
        selected: Boolean,
        accent: Int,
        idleBg: Int,
        idleText: Int,
        idleBorder: Int
    ) {
        styleChip(
            view,
            bg = if (selected) withAlpha(accent, 52) else idleBg,
            textColor = if (selected) accent else idleText,
            border = if (selected) accent else idleBorder
        )
    }

    private fun styleChip(view: TextView, bg: Int, textColor: Int, border: Int) {
        view.setTextColor(textColor)
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(11).toFloat()
            setColor(bg)
            setStroke(dp(1), border)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
