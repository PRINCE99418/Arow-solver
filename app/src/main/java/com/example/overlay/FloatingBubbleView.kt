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
    private var autoChainOn: Boolean = false
    private var chainPreviewOn: Boolean = false
    private var standbyNextLevel: Boolean = false
    private var etaText: String? = null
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
    private val etaTimerPill: HudButtonRow
    private val panelContainer: LinearLayout

    private val statsHeader: TextView
    private val btnScan: HudButtonRow
    private val btnTurbo: HudButtonRow
    private val btnAutoChain: HudButtonRow
    private val btnOverlayToggle: HudButtonRow
    private val btnAutoScan: HudButtonRow
    private val btnAutoPlay: HudButtonRow
    private val btnKeySniper: HudButtonRow
    private val btnXray: HudButtonRow
    private val btnWaveClear: HudButtonRow
    private val btnChainPreview: HudButtonRow
    private val btnEmergencyStopPanel: HudButtonRow
    private val btnColor: HudButtonRow
    private val btnGhost: HudButtonRow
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

        // Sleek compact Live ETA Timer pill right beside the Emergency Stop popup!
        etaTimerPill = createButtonRow(
            iconSizeDp = 13,
            textSizeSp = 12f,
            minHeightDp = 42,
            horizontalPaddingDp = 10,
            fullWidth = false
        ).apply {
            label.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            container.elevation = dp(10).toFloat()
            container.contentDescription = "Estimated Time Remaining"
            container.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(42)).apply {
                marginStart = dp(5)
                gravity = Gravity.CENTER_VERTICAL
            }
            container.visibility = GONE
        }

        orbHeaderRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            addView(bubbleOrb)
            addView(emergencyStopPill.container)
            addView(etaTimerPill.container)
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

        // Auto-Chain Toggle (Tool #2): auto-detects & clears next level continuously in Ultra Turbo!
        btnAutoChain = createButtonRow(iconSizeDp = 15, textSizeSp = 12.2f, minHeightDp = 42).apply {
            container.setOnClickListener { onToggleAutoChainClick() }
        }
        panelContainer.addView(btnAutoChain.container)

        btnOverlayToggle = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 42).apply {
            container.setOnClickListener { onToggleOverlayClick() }
        }
        panelContainer.addView(btnOverlayToggle.container)

        btnAutoScan = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 42).apply {
            container.setOnClickListener { onToggleAutoScanClick() }
        }
        panelContainer.addView(btnAutoScan.container)

        // Auto-Play Toggle: same button enables ON and stops in 0ms on ACTION_DOWN when ON
        btnAutoPlay = createButtonRow(iconSizeDp = 16, textSizeSp = 12.5f, minHeightDp = 42).apply {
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

        // Pro Tools 2-button Row: Key Shot (Tool #1 Best Unblocker Sniper) | X-Ray (Tool #3 Exit Lasers)
        btnKeySniper = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.8f,
            minHeightDp = 40,
            horizontalPaddingDp = 8,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onKeySniperClick() }
        }
        btnXray = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.8f,
            minHeightDp = 40,
            horizontalPaddingDp = 8,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleXrayClick() }
        }
        val proToolsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            addView(
                btnKeySniper.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
            )
            addView(
                btnXray.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3) }
            )
        }
        panelContainer.addView(proToolsRow)

        // Pro Tools Row 2: Wave Clear (1-Wave 20ms Burst) | 3-Step (Domino Chain Preview)
        btnWaveClear = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.6f,
            minHeightDp = 40,
            horizontalPaddingDp = 8,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onWaveClearClick() }
        }
        btnChainPreview = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.6f,
            minHeightDp = 40,
            horizontalPaddingDp = 8,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleChainPreviewClick() }
        }
        val specialToolsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            addView(
                btnWaveClear.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
            )
            addView(
                btnChainPreview.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3) }
            )
        }
        panelContainer.addView(specialToolsRow)

        // In-menu Emergency STOP button (visible whenever Ultra Turbo or Auto-Play is active)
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

        // Bottom 3-button utility row: Color | Ghost | Exit
        btnColor = createButtonRow(
            iconSizeDp = 13,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 5,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onQuickColorClick() }
        }
        btnGhost = createButtonRow(
            iconSizeDp = 13,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 5,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleStealthOrbClick() }
        }
        btnClose = createButtonRow(
            iconSizeDp = 12,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 5,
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
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) }
            )
            addView(
                btnGhost.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(2)
                    marginEnd = dp(2)
                }
            )
            addView(
                btnClose.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(2) }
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
        isAutoChain: Boolean,
        isChainPreview: Boolean,
        isStandbyNext: Boolean,
        liveEta: String?,
        isPaused: Boolean,
        scanning: Boolean,
        safeArrowCount: Int,
        totalRemainingCount: Int,
        settings: AppSettings
    ) {
        autoScanOn = isAutoScan
        autoTapOn = isAutoTap
        turboOn = isTurbo
        autoChainOn = isAutoChain
        chainPreviewOn = isChainPreview
        standbyNextLevel = isStandbyNext
        etaText = liveEta
        overlayPaused = isPaused
        isScanning = scanning
        safeCount = safeArrowCount
        remainingCount = totalRemainingCount
        currentSettings = settings
        applyVisualState()
    }

    /**
     * Zero-allocation fast update for the 200ms smooth ETA countdown pill beside STOP ULTRA.
     */
    fun updateEtaOnly(liveEta: String?) {
        etaText = liveEta
        val anyBotRunning = turboOn || autoTapOn || standbyNextLevel
        if (anyBotRunning && !expanded && !liveEta.isNullOrBlank()) {
            etaTimerPill.container.visibility = VISIBLE
            if (etaTimerPill.label.text.toString() != liveEta) {
                etaTimerPill.label.text = liveEta
            }
        } else {
            etaTimerPill.container.visibility = GONE
        }
    }

    private fun applyVisualState() {
        val accent = currentSettings.activeHighlightColorInt
        val isHi = currentSettings.language == AppLanguage.HINGLISH
        val amber = Color.rgb(245, 158, 11)
        val greenBright = Color.rgb(34, 197, 94)
        val redBright = Color.rgb(220, 38, 38)

        val anyBotRunning = turboOn || autoTapOn || standbyNextLevel

        val orbColor = when {
            overlayPaused -> amber
            standbyNextLevel -> amber
            anyBotRunning -> greenBright
            isScanning -> amber
            else -> accent
        }

        // Stealth Mini-Orb: shrink to unobtrusive translucent 38dp badge when collapsed
        val stealthCompact = currentSettings.stealthMiniOrbEnabled && !expanded
        val targetOrbPx = dp(if (stealthCompact) 38 else 52)
        val targetIconPx = dp(if (stealthCompact) 18 else 24)
        if (bubbleOrb.layoutParams.width != targetOrbPx) {
            bubbleOrb.layoutParams = (bubbleOrb.layoutParams as LayoutParams).apply {
                width = targetOrbPx
                height = targetOrbPx
            }
            orbSymbol.layoutParams = FrameLayout.LayoutParams(targetIconPx, targetIconPx, Gravity.CENTER)
        }
        bubbleOrb.alpha = if (stealthCompact) 0.44f else 1.0f

        bubbleOrb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(242, 11, 16, 26))
            setStroke(dp(if (autoScanOn || anyBotRunning || overlayPaused) 3 else 2), orbColor)
        }
        val activeOrbSymbol = when {
            expanded -> Symbol.CLOSE_X
            overlayPaused -> Symbol.PAUSE_BARS
            standbyNextLevel -> Symbol.CHAIN_LINK
            turboOn -> Symbol.TURBO_BOLT
            autoTapOn -> Symbol.AUTO_PLAY
            stealthCompact -> Symbol.GHOST_ORB
            else -> Symbol.ARROW_GUIDE
        }
        orbSymbol.setSymbol(activeOrbSymbol, orbColor)

        orbStatusDot.visibility = if ((autoScanOn || anyBotRunning) && !overlayPaused) VISIBLE else GONE
        orbStatusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (standbyNextLevel) amber else if (anyBotRunning) greenBright else accent)
            setStroke(dp(1), Color.rgb(11, 15, 23))
        }

        // Prominent 1-tap RED Emergency Stop pill beside the orb whenever Ultra Turbo or Auto-Play is active
        emergencyStopPill.container.visibility = if (anyBotRunning && !expanded) VISIBLE else GONE
        styleButtonRow(
            row = emergencyStopPill,
            symbol = Symbol.EMERGENCY_STOP,
            text = if (turboOn || standbyNextLevel) "STOP ULTRA" else "STOP",
            bg = Color.argb(248, 220, 38, 38),
            fg = Color.WHITE,
            border = Color.rgb(254, 202, 202),
            cornerRadiusDp = 23f,
            strokeWidthDp = 2
        )

        // Sleek compact Live ETA Timer pill right beside the Emergency Stop popup!
        val showEta = anyBotRunning && !expanded && !etaText.isNullOrBlank()
        etaTimerPill.container.visibility = if (showEta) VISIBLE else GONE
        if (showEta) {
            val timerAccent = if (standbyNextLevel) amber else greenBright
            styleButtonRow(
                row = etaTimerPill,
                symbol = Symbol.TIMER_CLOCK,
                text = etaText ?: "SCAN...",
                bg = Color.argb(244, 11, 16, 26),
                fg = timerAccent,
                border = timerAccent,
                cornerRadiusDp = 21f,
                strokeWidthDp = 2
            )
        }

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
            standbyNextLevel -> "AUTO-CHAIN | WAITING NEXT LVL"
            turboOn && remainingCount > 0 -> {
                val etaSuffix = etaText?.let { " | $it" }.orEmpty()
                "ULTRA 20ms | $safeCount/$remainingCount$etaSuffix"
            }
            turboOn -> "ULTRA TURBO 20ms"
            autoTapOn && remainingCount > 0 -> "AUTO-PLAY | $safeCount/$remainingCount"
            autoTapOn -> "AUTO-PLAY ACTIVE"
            remainingCount > 0 && isHi -> "$safeCount Safe  |  $remainingCount Baaki"
            remainingCount > 0 -> "$safeCount Safe  |  $remainingCount Left"
            isHi -> "Board par Scan dabao"
            else -> "Tap Scan on game board"
        }
        val headerColor = when {
            overlayPaused || standbyNextLevel -> amber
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

        // 3. Auto-Chain Next Level (Tool #2): ON (Full Green) / OFF (Full Gray)
        styleButtonRow(
            row = btnAutoChain,
            symbol = Symbol.CHAIN_LINK,
            text = if (autoChainOn) "Auto-Chain: ON" else "Auto-Chain: OFF",
            bg = if (autoChainOn) onGreenBg else offGrayBg,
            fg = if (autoChainOn) onGreenText else offGrayText,
            border = if (autoChainOn) onGreenBorder else offGrayBorder
        )

        // 4. Safe Overlay: ON (Full Green) / OFF (Full Gray)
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

        // 5. Auto-Scan: ON (Full Green) / OFF (Full Gray)
        styleButtonRow(
            row = btnAutoScan,
            symbol = Symbol.SYNC_RING,
            text = if (autoScanOn) "Auto-Scan: ON" else "Auto-Scan: OFF",
            bg = if (autoScanOn) onGreenBg else offGrayBg,
            fg = if (autoScanOn) onGreenText else offGrayText,
            border = if (autoScanOn) onGreenBorder else offGrayBorder
        )

        // 6. Auto-Play: ON (Full Green) / OFF (Full Gray)
        styleButtonRow(
            row = btnAutoPlay,
            symbol = Symbol.AUTO_PLAY,
            text = if (autoTapOn) "Auto-Play: ON" else "Auto-Play: OFF",
            bg = if (autoTapOn) onGreenBg else offGrayBg,
            fg = if (autoTapOn) onGreenText else offGrayText,
            border = if (autoTapOn) onGreenBorder else offGrayBorder
        )

        // 7. Pro Tools Row: Key Shot (Tool #1 Best Unblocker) | X-Ray (Tool #3 Exit Lasers + Red Blocked)
        styleButtonRow(
            row = btnKeySniper,
            symbol = Symbol.KEY_SNIPER,
            text = "Key Shot",
            bg = Color.argb(56, 245, 158, 11),
            fg = Color.rgb(253, 224, 71),
            border = Color.argb(180, 245, 158, 11)
        )

        val xrayOn = currentSettings.showExitPaths || currentSettings.showBlockedOutlines
        styleButtonRow(
            row = btnXray,
            symbol = Symbol.XRAY_BEAM,
            text = if (xrayOn) "X-Ray: ON" else "X-Ray: OFF",
            bg = if (xrayOn) onGreenBg else offGrayBg,
            fg = if (xrayOn) onGreenText else offGrayText,
            border = if (xrayOn) onGreenBorder else offGrayBorder
        )

        // 8. Special Tools Row: Wave Clear (1-Wave 20ms Burst) | 3-Step (Domino Chain Preview)
        styleButtonRow(
            row = btnWaveClear,
            symbol = Symbol.WAVE_BURST,
            text = "Wave Clear",
            bg = Color.argb(54, 56, 189, 248),
            fg = Color.rgb(125, 211, 252),
            border = Color.argb(180, 56, 189, 248)
        )

        styleButtonRow(
            row = btnChainPreview,
            symbol = Symbol.CHAIN_STEPS,
            text = if (chainPreviewOn) "3-Step: ON" else "3-Step: OFF",
            bg = if (chainPreviewOn) onGreenBg else offGrayBg,
            fg = if (chainPreviewOn) onGreenText else offGrayText,
            border = if (chainPreviewOn) onGreenBorder else offGrayBorder
        )

        // In-panel Emergency Stop button (bright red whenever Ultra Turbo or Auto-Play is active)
        btnEmergencyStopPanel.container.visibility = if (anyBotRunning) VISIBLE else GONE
        styleButtonRow(
            row = btnEmergencyStopPanel,
            symbol = Symbol.EMERGENCY_STOP,
            text = "EMERGENCY STOP",
            bg = redBright,
            fg = Color.WHITE,
            border = Color.rgb(254, 202, 202)
        )

        // Bottom row: Color | Ghost | Exit
        styleButtonRow(
            row = btnColor,
            symbol = Symbol.COLOR_RING,
            text = "Color",
            bg = withAlpha(accent, 42),
            fg = accent,
            border = withAlpha(accent, 165)
        )

        val ghostOn = currentSettings.stealthMiniOrbEnabled
        styleButtonRow(
            row = btnGhost,
            symbol = Symbol.GHOST_ORB,
            text = "Ghost",
            bg = if (ghostOn) onGreenBg else offGrayBg,
            fg = if (ghostOn) onGreenText else offGrayText,
            border = if (ghostOn) onGreenBorder else offGrayBorder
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
