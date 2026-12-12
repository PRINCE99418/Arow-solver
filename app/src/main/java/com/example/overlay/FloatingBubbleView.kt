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
import kotlin.math.abs

/**
 * Clean, Clutter-Free Dark-Glass Floating Assistant HUD.
 *
 * Keeps ONLY the 4 essential working controls + Color + Exit:
 * 1. Scan Now         — real-time clean scan of any level
 * 2. Safe Overlay     — same button toggles ON / OFF cleanly
 * 3. Auto-Scan        — same button toggles live zero-flicker tracking ON / OFF
 * 4. Auto-Play        — same button toggles Wave-Verified Safe Auto-Tap ON / OFF (0ms stop!)
 * Plus compact bottom row: Color | Exit, and a 1-tap red STOP pill beside the orb while Auto-Play runs.
 */
@SuppressLint("ViewConstructor")
class FloatingBubbleView(
    context: Context,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragFinished: () -> Unit,
    private val onScanClick: () -> Unit,
    private val onToggleOverlayClick: () -> Unit,
    private val onToggleAutoScanClick: () -> Unit,
    private val onToggleAutoTapClick: () -> Unit,
    private val onQuickColorClick: () -> Unit,
    private val onCloseClick: () -> Unit,
    private val onPhysicalTouchOutside: () -> Unit = {}
) : LinearLayout(context) {

    private var expanded = false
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
    private val btnOverlayToggle: TextView
    private val btnAutoScan: TextView
    private val btnAutoPlay: TextView
    private val btnColor: TextView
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

        // 1. Sleek docked corner orb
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

        // Compact 1-tap instant red STOP pill shown beside the orb whenever Auto-Play is active
        quickStopAutoTapPill = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(44)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            elevation = dp(10).toFloat()
            contentDescription = "Stop Safe Auto-Play Immediately"
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(44)).apply {
                marginStart = dp(6)
                gravity = Gravity.CENTER_VERTICAL
            }
            visibility = GONE
            // Instant ACTION_DOWN kill-switch (0ms latency — cannot be swallowed!)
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

        // 2. Clean Compact Dark-Glass Control Deck (ONLY 4 core controls + Color/Exit)
        panelContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LayoutParams(dp(216), LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            elevation = dp(14).toFloat()
            visibility = GONE
        }

        statsHeader = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        panelContainer.addView(statsHeader)

        btnScan = createFullWidthButton { onScanClick() }
        panelContainer.addView(btnScan)

        btnOverlayToggle = createFullWidthButton { onToggleOverlayClick() }
        panelContainer.addView(btnOverlayToggle)

        btnAutoScan = createFullWidthButton { onToggleAutoScanClick() }
        panelContainer.addView(btnAutoScan)

        // Same button enables Auto-Play on tap AND immediately stops on ACTION_DOWN (0ms!) when ON.
        btnAutoPlay = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(44)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(7)
            }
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
        panelContainer.addView(btnAutoPlay)

        // Bottom 2-button utility row: Color | Exit
        btnColor = createSmallUtilityChip { onQuickColorClick() }
        btnClose = createSmallUtilityChip {
            ArrowAutoTapService.disarmImmediately()
            onCloseClick()
        }
        val bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            addView(
                btnColor,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
            )
            addView(
                btnClose,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3) }
            )
        }
        panelContainer.addView(bottomRow)

        addView(orbHeaderRow)
        addView(panelContainer)

        setupDragAndToggle()
        applyVisualState()
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            // Detect genuine physical user touches anywhere else on the screen so Auto-Play yields immediately!
            if (autoTapOn && !ArrowAutoTapService.isWithinSyntheticTapWindow()) {
                onPhysicalTouchOutside()
            }
            return false
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun createFullWidthButton(onClick: () -> Unit): TextView {
        return TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(44)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            maxLines = 1
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createSmallUtilityChip(onClick: () -> Unit): TextView {
        return TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setPadding(dp(8), dp(6), dp(8), dp(6))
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

    fun isPanelExpanded(): Boolean = expanded

    fun collapsePanel() {
        if (expanded) {
            expanded = false
            panelContainer.visibility = GONE
            applyVisualState()
        }
    }

    fun updateState(
        isAutoScan: Boolean,
        isAutoTap: Boolean,
        isPaused: Boolean,
        scanning: Boolean,
        safeArrowCount: Int,
        totalRemainingCount: Int,
        settings: AppSettings
    ) {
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
        val red = Color.rgb(239, 68, 68)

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

        // Show compact 1-tap red STOP pill beside the orb whenever Auto-Play is active
        quickStopAutoTapPill.visibility = if (autoTapOn && !expanded) VISIBLE else GONE
        quickStopAutoTapPill.text = "⏹ STOP"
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
            setStroke(dp(1), withAlpha(if (autoTapOn) violet else accent, 130))
        }

        // Live progress header
        statsHeader.text = when {
            overlayPaused && isHi -> "⏸ OVERLAY BAND HAI"
            overlayPaused -> "⏸ OVERLAY OFF"
            autoTapOn && remainingCount > 0 -> "⚡ AUTO-PLAY • $safeCount Safe / $remainingCount"
            autoTapOn -> "⚡ SAFE AUTO-PLAY ON"
            remainingCount > 0 && isHi -> "✓ $safeCount Safe  •  $remainingCount Baaki"
            remainingCount > 0 -> "✓ $safeCount Safe  •  $remainingCount Left"
            isHi -> "⚡ Board par Scan dabao"
            else -> "⚡ Tap Scan on game board"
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

        val offGrayBg = Color.rgb(71, 85, 105)
        val offGrayText = Color.rgb(226, 232, 240)
        val offGrayBorder = Color.rgb(100, 116, 139)

        val onGreenBg = Color.rgb(34, 197, 94)
        val onGreenText = Color.rgb(8, 20, 12)
        val onGreenBorder = Color.rgb(134, 239, 172)

        // 1. Scan Now
        btnScan.text = when {
            isScanning -> "⏳ Scanning..."
            isHi -> "⚡ Scan Karo"
            else -> "⚡ Scan Now"
        }
        styleChip(btnScan, bg = accent, textColor = Color.rgb(8, 12, 20), border = accent)

        // 2. Safe Overlay: ON (Full Green) / OFF (Full Gray)
        val overlayIsOn = !overlayPaused
        btnOverlayToggle.text = when {
            overlayIsOn && isHi -> "👁 Overlay: ON"
            overlayIsOn -> "👁 Safe Overlay: ON"
            isHi -> "👁 Overlay: OFF"
            else -> "👁 Safe Overlay: OFF"
        }
        styleChip(
            btnOverlayToggle,
            bg = if (overlayIsOn) onGreenBg else offGrayBg,
            textColor = if (overlayIsOn) onGreenText else offGrayText,
            border = if (overlayIsOn) onGreenBorder else offGrayBorder
        )

        // 3. Auto-Scan: ON (Full Green) / OFF (Full Gray)
        btnAutoScan.text = if (autoScanOn) "🔄 Auto-Scan: ON" else "🔄 Auto-Scan: OFF"
        styleChip(
            btnAutoScan,
            bg = if (autoScanOn) onGreenBg else offGrayBg,
            textColor = if (autoScanOn) onGreenText else offGrayText,
            border = if (autoScanOn) onGreenBorder else offGrayBorder
        )

        // 4. Safe Auto-Play: ON (Full Green, 0ms instant stop!) / OFF (Full Gray)
        btnAutoPlay.text = when {
            autoTapOn && isHi -> "🤖 Auto-Play: ON"
            autoTapOn -> "🤖 Auto-Play: ON"
            else -> "🤖 Auto-Play: OFF"
        }
        styleChip(
            btnAutoPlay,
            bg = if (autoTapOn) onGreenBg else offGrayBg,
            textColor = if (autoTapOn) onGreenText else offGrayText,
            border = if (autoTapOn) onGreenBorder else offGrayBorder
        )

        // Bottom row: Color | Exit
        btnColor.text = "🎨 Color"
        styleChip(btnColor, bg = withAlpha(accent, 42), textColor = accent, border = withAlpha(accent, 165))

        btnClose.text = if (isHi) "✕ Band" else "✕ Exit"
        styleChip(
            btnClose,
            bg = Color.argb(52, 239, 68, 68),
            textColor = Color.rgb(252, 165, 165),
            border = Color.argb(145, 239, 68, 68)
        )
    }

    private fun styleChip(view: TextView, bg: Int, textColor: Int, border: Int) {
        view.setTextColor(textColor)
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(bg)
            setStroke(dp(1), border)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
