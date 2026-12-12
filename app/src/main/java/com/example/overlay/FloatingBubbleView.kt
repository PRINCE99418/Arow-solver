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
import com.example.overlay.HudSymbolView.Symbol
import kotlin.math.abs

/**
 * Clean, Custom-Designed Dark-Glass Floating Assistant HUD (Zero Emojis — 100% Custom Vector Symbols!).
 *
 * Full-button toggle styling:
 * - OFF -> Solid Gray button
 * - ON  -> Solid Green button
 *
 * Controls:
 * 1. Scan Now         - real-time clean scan of any level
 * 2. ULTRA TURBO      - 1-tap turns ON 20ms Ultra Turbo + Auto-Scan + Auto-Play (10-20s clear)
 * 3. Safe Overlay     - same button toggles ON / OFF cleanly
 * 4. Auto-Scan        - same button toggles live zero-flicker tracking ON / OFF
 * 5. Auto-Play        - same button toggles Safe Auto-Tap ON / OFF
 * 6. Emergency STOP   - bright red 0ms ACTION_DOWN kill-switch beside the orb AND inside menu
 * Plus compact bottom row: Color | Exit
 */
@SuppressLint("ViewConstructor")
class FloatingBubbleView(
    context: Context,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragFinished: () -> Unit,
    private val onScanClick: () -> Unit,
    private val onToggleTurboClick: () -> Unit,
    private val onToggleOverlayClick: () -> Unit,
    private val onToggleAutoScanClick: () -> Unit,
    private val onToggleAutoTapClick: () -> Unit,
    private val onEmergencyStopClick: () -> Unit,
    private val onQuickColorClick: () -> Unit,
    private val onCloseClick: () -> Unit,
    private val onPhysicalTouchOutside: () -> Unit = {}
) : LinearLayout(context) {

    private data class HudButtonRow(
        val container: LinearLayout,
        val icon: HudSymbolView,
        val label: TextView
    )

    private var expanded = false
    private var autoScanOn: Boolean = false
    private var autoTapOn: Boolean = false
    private var turboOn: Boolean = false
    private var overlayPaused: Boolean = false
    private var isScanning: Boolean = false
    private var safeCount: Int = 0
    private var remainingCount: Int = 0
    private var currentSettings: AppSettings = AppSettings()

    private val orbHeaderRow: LinearLayout
    private val bubbleOrb: FrameLayout
    private val orbSymbol: HudSymbolView
    private val orbStatusDot: View
    private val emergencyStopPill: HudButtonRow
    private val panelContainer: LinearLayout

    private val statsHeader: TextView
    private val btnScan: HudButtonRow
    private val btnTurbo: HudButtonRow
    private val btnOverlayToggle: HudButtonRow
    private val btnAutoScan: HudButtonRow
    private val btnAutoPlay: HudButtonRow
    private val btnEmergencyStopPanel: HudButtonRow
    private val btnColor: HudButtonRow
    private val btnClose: HudButtonRow

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragging = false

    init {
        orientation = VERTICAL
        gravity = Gravity.START

        // 1. Sleek docked corner orb with custom-drawn Canvas symbol
        val orbSize = dp(52)
        bubbleOrb = FrameLayout(context).apply {
            layoutParams = LayoutParams(orbSize, orbSize)
            elevation = dp(10).toFloat()
            contentDescription = "Arrow Guide Floating Bubble"
        }

        val orbIconSize = dp(24)
        orbSymbol = HudSymbolView(context).apply {
            layoutParams = FrameLayout.LayoutParams(orbIconSize, orbIconSize, Gravity.CENTER)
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

        bubbleOrb.addView(orbSymbol)
        bubbleOrb.addView(orbStatusDot)

        // Prominent 1-tap RED Emergency Stop pill beside the orb whenever Turbo or Auto-Play is active
        emergencyStopPill = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 12.5f,
            minHeightDp = 46,
            horizontalPaddingDp = 14,
            fullWidth = false
        ).apply {
            container.elevation = dp(12).toFloat()
            container.contentDescription = "Emergency Stop Ultra Turbo and Auto-Play Immediately"
            container.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(46)).apply {
                marginStart = dp(6)
                gravity = Gravity.CENTER_VERTICAL
            }
            container.visibility = GONE
            container.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    ArrowAutoTapService.disarmImmediately()
                    onEmergencyStopClick()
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
            addView(emergencyStopPill.container)
        }

        // 2. Clean Compact Dark-Glass Control Deck
        panelContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LayoutParams(dp(238), LayoutParams.WRAP_CONTENT).apply {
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

        btnScan = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 44).apply {
            container.setOnClickListener { onScanClick() }
        }
        panelContainer.addView(btnScan.container)

        // TURBO Toggle: 1-tap turns ON Turbo + Auto-Scan + Auto-Play; 2nd tap stops in 0ms
        btnTurbo = createButtonRow(iconSizeDp = 17, textSizeSp = 13f, minHeightDp = 46).apply {
            container.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (turboOn) {
                            ArrowAutoTapService.disarmImmediately()
                            onToggleTurboClick()
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!turboOn) {
                            v.performClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            container.setOnClickListener {
                if (!turboOn) {
                    onToggleTurboClick()
                }
            }
        }
        panelContainer.addView(btnTurbo.container)

        btnOverlayToggle = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 44).apply {
            container.setOnClickListener { onToggleOverlayClick() }
        }
        panelContainer.addView(btnOverlayToggle.container)

        btnAutoScan = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 44).apply {
            container.setOnClickListener { onToggleAutoScanClick() }
        }
        panelContainer.addView(btnAutoScan.container)

        // Auto-Play Toggle: same button enables ON and stops in 0ms on ACTION_DOWN when ON
        btnAutoPlay = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 44).apply {
            container.setOnTouchListener { v, event ->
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
            container.setOnClickListener {
                if (!autoTapOn) {
                    onToggleAutoTapClick()
                }
            }
        }
        panelContainer.addView(btnAutoPlay.container)

        // In-menu Emergency STOP button (visible whenever Turbo or Auto-Play is active)
        btnEmergencyStopPanel = createButtonRow(iconSizeDp = 15, textSizeSp = 12.5f, minHeightDp = 44).apply {
            container.visibility = GONE
            container.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    ArrowAutoTapService.disarmImmediately()
                    onEmergencyStopClick()
                    true
                } else {
                    true
                }
            }
        }
        panelContainer.addView(btnEmergencyStopPanel.container)

        // Bottom 2-button utility row: Color | Exit
        btnColor = createButtonRow(
            iconSizeDp = 15,
            textSizeSp = 12f,
            minHeightDp = 40,
            horizontalPaddingDp = 8,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onQuickColorClick() }
        }
        btnClose = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 12f,
            minHeightDp = 40,
            horizontalPaddingDp = 8,
            fullWidth = false
        ).apply {
            container.setOnClickListener {
                ArrowAutoTapService.disarmImmediately()
                onCloseClick()
            }
        }
        val bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            addView(
                btnColor.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
            )
            addView(
                btnClose.container,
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
            if ((autoTapOn || turboOn) && !ArrowAutoTapService.isWithinSyntheticTapWindow()) {
                onPhysicalTouchOutside()
            }
            return false
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun createButtonRow(
        iconSizeDp: Int,
        textSizeSp: Float,
        minHeightDp: Int,
        horizontalPaddingDp: Int = 10,
        fullWidth: Boolean = true
    ): HudButtonRow {
        val iconView = HudSymbolView(context).apply {
            val px = dp(iconSizeDp)
            layoutParams = LayoutParams(px, px).apply {
                marginEnd = dp(7)
            }
        }
        val textView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
        }
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(minHeightDp)
            setPadding(dp(horizontalPaddingDp), dp(6), dp(horizontalPaddingDp), dp(6))
            layoutParams = if (fullWidth) {
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            } else {
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            }
            addView(iconView)
            addView(textView)
        }
        return HudButtonRow(row, iconView, textView)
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
        isTurbo: Boolean,
        isPaused: Boolean,
        scanning: Boolean,
        safeArrowCount: Int,
        totalRemainingCount: Int,
        settings: AppSettings
    ) {
        autoScanOn = isAutoScan
        autoTapOn = isAutoTap
        turboOn = isTurbo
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
        val greenBright = Color.rgb(34, 197, 94)
        val redBright = Color.rgb(220, 38, 38)

        val anyBotRunning = turboOn || autoTapOn

        val orbColor = when {
            overlayPaused -> amber
            anyBotRunning -> greenBright
            isScanning -> amber
            else -> accent
        }

        bubbleOrb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(242, 11, 16, 26))
            setStroke(dp(if (autoScanOn || anyBotRunning || overlayPaused) 3 else 2), orbColor)
        }
        val activeOrbSymbol = when {
            expanded -> Symbol.CLOSE_X
            overlayPaused -> Symbol.PAUSE_BARS
            turboOn -> Symbol.TURBO_BOLT
            autoTapOn -> Symbol.AUTO_PLAY
            else -> Symbol.ARROW_GUIDE
        }
        orbSymbol.setSymbol(activeOrbSymbol, orbColor)

        orbStatusDot.visibility = if ((autoScanOn || anyBotRunning) && !overlayPaused) VISIBLE else GONE
        orbStatusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (anyBotRunning) greenBright else accent)
            setStroke(dp(1), Color.rgb(11, 15, 23))
        }

        // Prominent 1-tap RED Emergency Stop pill beside the orb whenever Ultra Turbo or Auto-Play is active
        emergencyStopPill.container.visibility = if (anyBotRunning && !expanded) VISIBLE else GONE
        styleButtonRow(
            row = emergencyStopPill,
            symbol = Symbol.EMERGENCY_STOP,
            text = if (turboOn) "STOP ULTRA" else "STOP",
            bg = Color.argb(248, 220, 38, 38),
            fg = Color.WHITE,
            border = Color.rgb(254, 202, 202),
            cornerRadiusDp = 23f,
            strokeWidthDp = 2
        )

        panelContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.argb(244, 11, 16, 26))
            setStroke(dp(1), withAlpha(if (anyBotRunning) greenBright else accent, 140))
        }

        // Clean plain-text status header (zero emojis)
        statsHeader.text = when {
            overlayPaused && isHi -> "OVERLAY BAND HAI"
            overlayPaused -> "OVERLAY OFF"
            turboOn && remainingCount > 0 -> "ULTRA 20ms | $safeCount Safe / $remainingCount"
            turboOn -> "ULTRA TURBO 20ms"
            autoTapOn && remainingCount > 0 -> "AUTO-PLAY  |  $safeCount Safe / $remainingCount"
            autoTapOn -> "AUTO-PLAY ACTIVE"
            remainingCount > 0 && isHi -> "$safeCount Safe  |  $remainingCount Baaki"
            remainingCount > 0 -> "$safeCount Safe  |  $remainingCount Left"
            isHi -> "Board par Scan dabao"
            else -> "Tap Scan on game board"
        }
        val headerColor = when {
            overlayPaused -> amber
            anyBotRunning -> greenBright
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
        styleButtonRow(
            row = btnScan,
            symbol = Symbol.SCAN_RETICLE,
            text = when {
                isScanning -> "Scanning..."
                isHi -> "Scan Karo"
                else -> "Scan Now"
            },
            bg = accent,
            fg = Color.rgb(8, 12, 20),
            border = accent
        )

        // 2. ULTRA TURBO (20ms): ON (Full Green) / OFF (Full Gray)
        styleButtonRow(
            row = btnTurbo,
            symbol = Symbol.TURBO_BOLT,
            text = if (turboOn) "ULTRA TURBO: ON" else "ULTRA TURBO: OFF",
            bg = if (turboOn) onGreenBg else offGrayBg,
            fg = if (turboOn) onGreenText else offGrayText,
            border = if (turboOn) onGreenBorder else offGrayBorder
        )

        // 3. Safe Overlay: ON (Full Green) / OFF (Full Gray)
        val overlayIsOn = !overlayPaused
        styleButtonRow(
            row = btnOverlayToggle,
            symbol = if (overlayIsOn) Symbol.EYE_ON else Symbol.EYE_OFF,
            text = when {
                overlayIsOn && isHi -> "Overlay: ON"
                overlayIsOn -> "Safe Overlay: ON"
                isHi -> "Overlay: OFF"
                else -> "Safe Overlay: OFF"
            },
            bg = if (overlayIsOn) onGreenBg else offGrayBg,
            fg = if (overlayIsOn) onGreenText else offGrayText,
            border = if (overlayIsOn) onGreenBorder else offGrayBorder
        )

        // 4. Auto-Scan: ON (Full Green) / OFF (Full Gray)
        styleButtonRow(
            row = btnAutoScan,
            symbol = Symbol.SYNC_RING,
            text = if (autoScanOn) "Auto-Scan: ON" else "Auto-Scan: OFF",
            bg = if (autoScanOn) onGreenBg else offGrayBg,
            fg = if (autoScanOn) onGreenText else offGrayText,
            border = if (autoScanOn) onGreenBorder else offGrayBorder
        )

        // 5. Auto-Play: ON (Full Green) / OFF (Full Gray)
        styleButtonRow(
            row = btnAutoPlay,
            symbol = Symbol.AUTO_PLAY,
            text = if (autoTapOn) "Auto-Play: ON" else "Auto-Play: OFF",
            bg = if (autoTapOn) onGreenBg else offGrayBg,
            fg = if (autoTapOn) onGreenText else offGrayText,
            border = if (autoTapOn) onGreenBorder else offGrayBorder
        )

        // In-panel Emergency Stop button (bright red whenever Turbo or Auto-Play is active)
        btnEmergencyStopPanel.container.visibility = if (anyBotRunning) VISIBLE else GONE
        styleButtonRow(
            row = btnEmergencyStopPanel,
            symbol = Symbol.EMERGENCY_STOP,
            text = "EMERGENCY STOP",
            bg = redBright,
            fg = Color.WHITE,
            border = Color.rgb(254, 202, 202)
        )

        // Bottom row: Color | Exit
        styleButtonRow(
            row = btnColor,
            symbol = Symbol.COLOR_RING,
            text = "Color",
            bg = withAlpha(accent, 42),
            fg = accent,
            border = withAlpha(accent, 165)
        )

        styleButtonRow(
            row = btnClose,
            symbol = Symbol.CLOSE_X,
            text = if (isHi) "Band" else "Exit",
            bg = Color.argb(52, 239, 68, 68),
            fg = Color.rgb(252, 165, 165),
            border = Color.argb(145, 239, 68, 68)
        )
    }

    private fun styleButtonRow(
        row: HudButtonRow,
        symbol: Symbol,
        text: String,
        bg: Int,
        fg: Int,
        border: Int,
        cornerRadiusDp: Float = 12f,
        strokeWidthDp: Int = 1
    ) {
        row.icon.setSymbol(symbol, fg)
        row.label.text = text
        row.label.setTextColor(fg)
        row.container.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(cornerRadiusDp.toInt()).toFloat()
            setColor(bg)
            setStroke(dp(strokeWidthDp), border)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
