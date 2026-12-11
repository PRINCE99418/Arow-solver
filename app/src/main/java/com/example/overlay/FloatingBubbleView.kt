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
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.HighlightMode
import kotlin.math.abs

/**
 * Draggable floating assistant bubble with subtle neon glow and expandable control dock:
 * Scan | Next Move | Show All Safe | Full Solution | Auto-Scan On/Off | Close.
 */
@SuppressLint("ViewConstructor")
class FloatingBubbleView(
    context: Context,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragFinished: () -> Unit,
    private val onScanClick: () -> Unit,
    private val onNextMoveClick: () -> Unit,
    private val onShowSafeClick: () -> Unit,
    private val onFullSolutionClick: () -> Unit,
    private val onToggleAutoScanClick: () -> Unit,
    private val onCloseClick: () -> Unit
) : LinearLayout(context) {

    private var expanded = false
    private var activeMode: HighlightMode = HighlightMode.SHOW_ALL_SAFE
    private var autoScanOn: Boolean = false
    private var isScanning: Boolean = false
    private var currentSettings: AppSettings = AppSettings()

    private val bubbleOrb: FrameLayout
    private val orbGlyph: TextView
    private val orbStatusDot: View
    private val panelContainer: LinearLayout

    private val btnScan: TextView
    private val btnNext: TextView
    private val btnSafe: TextView
    private val btnFull: TextView
    private val btnAuto: TextView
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

        // 1. Draggable glowing floating orb
        val orbSize = dp(56)
        bubbleOrb = FrameLayout(context).apply {
            layoutParams = LayoutParams(orbSize, orbSize)
            elevation = dp(10).toFloat()
            contentDescription = "Arrow Guide Floating Bubble"
        }

        orbGlyph = TextView(context).apply {
            text = "➤"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(Color.rgb(16, 232, 138))
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        orbStatusDot = View(context).apply {
            val dotSize = dp(12)
            layoutParams = FrameLayout.LayoutParams(dotSize, dotSize).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dp(4)
                marginEnd = dp(4)
            }
            visibility = GONE
        }

        bubbleOrb.addView(orbGlyph)
        bubbleOrb.addView(orbStatusDot)

        // 2. Expandable control dock
        panelContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LayoutParams(dp(194), LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            elevation = dp(12).toFloat()
            visibility = GONE
        }

        btnScan = createActionChip(isPrimary = true) { onScanClick() }
        btnNext = createActionChip { onNextMoveClick() }
        btnSafe = createActionChip { onShowSafeClick() }
        btnFull = createActionChip { onFullSolutionClick() }
        btnAuto = createActionChip { onToggleAutoScanClick() }
        btnClose = createActionChip(isDanger = true) { onCloseClick() }

        panelContainer.addView(btnScan)
        panelContainer.addView(btnNext)
        panelContainer.addView(btnSafe)
        panelContainer.addView(btnFull)
        panelContainer.addView(btnAuto)
        panelContainer.addView(btnClose)

        addView(bubbleOrb)
        addView(panelContainer)

        setupDragAndToggle()
        applyVisualState()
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

    fun updateState(
        mode: HighlightMode,
        isAutoScan: Boolean,
        scanning: Boolean,
        settings: AppSettings
    ) {
        activeMode = mode
        autoScanOn = isAutoScan
        isScanning = scanning
        currentSettings = settings
        applyVisualState()
    }

    private fun applyVisualState() {
        val accent = currentSettings.highlightColor.colorHex.toInt()
        val isHi = currentSettings.language == AppLanguage.HINGLISH

        // Orb glowing circle background
        bubbleOrb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(235, 15, 22, 34))
            setStroke(
                dp(if (autoScanOn || isScanning) 3 else 2),
                if (isScanning) Color.rgb(251, 191, 36) else accent
            )
        }
        orbGlyph.setTextColor(if (isScanning) Color.rgb(251, 191, 36) else accent)
        orbGlyph.text = if (expanded) "✕" else "➤"

        orbStatusDot.visibility = if (autoScanOn) VISIBLE else GONE
        orbStatusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
            setStroke(dp(1), Color.rgb(11, 15, 23))
        }

        // Translucent dark obsidian panel with crisp accent border
        panelContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.argb(238, 13, 19, 30))
            setStroke(dp(1), Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent)))
        }

        btnScan.text = when {
            isScanning && isHi -> "⏳ Scan ho raha..."
            isScanning -> "⏳ Scanning..."
            isHi -> "⚡ Scan Karo"
            else -> "⚡ Scan"
        }
        btnNext.text = if (isHi) "① Next Move" else "① Next Move"
        btnSafe.text = if (isHi) "✓ Sab Safe Dikhao" else "✓ Show All Safe"
        btnFull.text = if (isHi) "1-2-3 Full Solution" else "1-2-3 Full Solution"
        btnAuto.text = when {
            autoScanOn && isHi -> "● Auto-Scan: ON"
            autoScanOn -> "● Auto-Scan: ON"
            isHi -> "○ Auto-Scan: OFF"
            else -> "○ Auto-Scan: OFF"
        }
        btnClose.text = if (isHi) "✕ Band Karo" else "✕ Close"

        styleChip(btnScan, bg = accent, textColor = Color.rgb(10, 15, 22), border = accent)
        styleChip(
            btnNext,
            bg = if (activeMode == HighlightMode.NEXT_MOVE) withAlpha(accent, 55) else Color.argb(200, 24, 34, 50),
            textColor = if (activeMode == HighlightMode.NEXT_MOVE) accent else Color.rgb(235, 241, 248),
            border = if (activeMode == HighlightMode.NEXT_MOVE) accent else Color.argb(80, 148, 163, 184)
        )
        styleChip(
            btnSafe,
            bg = if (activeMode == HighlightMode.SHOW_ALL_SAFE) withAlpha(accent, 55) else Color.argb(200, 24, 34, 50),
            textColor = if (activeMode == HighlightMode.SHOW_ALL_SAFE) accent else Color.rgb(235, 241, 248),
            border = if (activeMode == HighlightMode.SHOW_ALL_SAFE) accent else Color.argb(80, 148, 163, 184)
        )
        styleChip(
            btnFull,
            bg = if (activeMode == HighlightMode.FULL_SOLUTION) withAlpha(accent, 55) else Color.argb(200, 24, 34, 50),
            textColor = if (activeMode == HighlightMode.FULL_SOLUTION) accent else Color.rgb(235, 241, 248),
            border = if (activeMode == HighlightMode.FULL_SOLUTION) accent else Color.argb(80, 148, 163, 184)
        )
        styleChip(
            btnAuto,
            bg = if (autoScanOn) Color.argb(60, 56, 189, 248) else Color.argb(200, 24, 34, 50),
            textColor = if (autoScanOn) Color.rgb(56, 189, 248) else Color.rgb(203, 213, 225),
            border = if (autoScanOn) Color.rgb(56, 189, 248) else Color.argb(80, 148, 163, 184)
        )
        styleChip(
            btnClose,
            bg = Color.argb(55, 239, 68, 68),
            textColor = Color.rgb(252, 165, 165),
            border = Color.argb(140, 239, 68, 68)
        )
    }

    private fun createActionChip(
        isPrimary: Boolean = false,
        isDanger: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(
                Typeface.DEFAULT,
                if (isPrimary || isDanger) Typeface.BOLD else Typeface.NORMAL
            )
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            minHeight = dp(44)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            setOnClickListener { onClick() }
        }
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
