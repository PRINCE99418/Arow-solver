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
import android.widget.ScrollView
import android.widget.TextView
import com.example.autotap.ArrowAutoTapService
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.overlay.HudSymbolView.Symbol
import kotlin.math.abs

/**
 * Clean 2-Tier Dark-Glass Floating Assistant HUD (Zero Emojis — 100% Custom Vector Symbols).
 *
 * Keeps ALL existing features while making the popup menu dramatically simpler & cleaner:
 * - Tier 1 (Primary Deck): Stats, Scan, Ultra Turbo, Auto-Play | Overlay, Auto-Scan, Tools toggle
 * - Tier 2 (Collapsible Tools Drawer, closed by default): Auto-Chain, Key Shot | X-Ray,
 *   Wave Clear | 3-Step
 * - Pinned bottom strip: Color | Ghost | Exit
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

    private class HudButtonRow(
        val container: LinearLayout,
        val icon: HudSymbolView,
        val label: TextView,
        val bgDrawable: GradientDrawable
    ) {
        var lastBg: Int = 0
        var lastFg: Int = 0
        var lastBorder: Int = 0
        var lastStrokePx: Int = -1
        var lastRadiusPx: Float = -1f
        var initialized: Boolean = false
    }

    private var expanded = false
    private var toolsDrawerExpanded = false
    private var dockedRight = false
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
    private val panelScrollView: ScrollView
    private val panelContent: LinearLayout
    private val toolsDrawerContainer: LinearLayout

    // Reusable cached drawables (zero GC allocation during rapid bursts)
    private val orbBgDrawable = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private val orbDotDrawable = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private val panelBgDrawable = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE }
    private val statsBgDrawable = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE }

    private val statsHeader: TextView
    private val btnScan: HudButtonRow
    private val btnTurbo: HudButtonRow
    private val btnAutoPlay: HudButtonRow
    private val btnOverlayToggle: HudButtonRow
    private val btnAutoScan: HudButtonRow
    private val btnToolsToggle: HudButtonRow
    private val btnAutoChain: HudButtonRow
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

    private var lastOrbStrokeColor = 0
    private var lastOrbStrokePx = -1
    private var lastDotColor = 0
    private var lastPanelBorderColor = 0
    private var lastStatsColor = 0

    init {
        orientation = VERTICAL
        gravity = Gravity.START

        // 1. Sleek corner orb with custom-drawn Canvas vector symbol
        val orbSize = dp(52)
        bubbleOrb = FrameLayout(context).apply {
            layoutParams = LayoutParams(orbSize, orbSize)
            elevation = dp(10).toFloat()
            background = orbBgDrawable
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
            background = orbDotDrawable
            visibility = GONE
        }

        bubbleOrb.addView(orbSymbol)
        bubbleOrb.addView(orbStatusDot)

        // Prominent 1-tap RED Emergency Stop pill beside the orb whenever active
        emergencyStopPill = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 12f,
            minHeightDp = 44,
            horizontalPaddingDp = 12,
            fullWidth = false
        ).apply {
            container.elevation = dp(12).toFloat()
            container.contentDescription = "Emergency Stop Ultra Turbo and Auto-Play Immediately"
            container.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(44)).apply {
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

        // Compact Live ETA Timer pill right beside the Emergency Stop popup
        etaTimerPill = createButtonRow(
            iconSizeDp = 13,
            textSizeSp = 11.6f,
            minHeightDp = 40,
            horizontalPaddingDp = 9,
            fullWidth = false
        ).apply {
            label.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            container.elevation = dp(10).toFloat()
            container.contentDescription = "Estimated Time Remaining"
            container.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(40)).apply {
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

        // 2. Clean 2-Tier Dark-Glass Control Deck
        panelBgDrawable.cornerRadius = dp(18).toFloat()
        panelBgDrawable.setColor(Color.argb(244, 11, 16, 26))

        panelContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            background = panelBgDrawable
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LayoutParams(dp(236), LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            elevation = dp(14).toFloat()
            visibility = GONE
        }

        statsBgDrawable.cornerRadius = dp(10).toFloat()
        statsHeader = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = statsBgDrawable
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(7)
            }
        }
        panelContainer.addView(statsHeader)

        panelContent = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        panelScrollView = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val maxScrollH = (resources.displayMetrics.heightPixels * 0.56f)
                    .toInt()
                    .coerceAtLeast(dp(180))
                val cappedHeightSpec = MeasureSpec.makeMeasureSpec(maxScrollH, MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, cappedHeightSpec)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            addView(panelContent)
        }
        panelContainer.addView(panelScrollView)

        // Tier 1: Primary Essentials (compact, clean, unobstructed!)
        btnScan = createButtonRow(iconSizeDp = 15, textSizeSp = 12.2f, minHeightDp = 42).apply {
            container.setOnClickListener { onScanClick() }
        }
        panelContent.addView(btnScan.container)

        btnTurbo = createButtonRow(iconSizeDp = 16, textSizeSp = 12.4f, minHeightDp = 42).apply {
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
                        if (!turboOn) v.performClick()
                        true
                    }
                    else -> false
                }
            }
            container.setOnClickListener {
                if (!turboOn) onToggleTurboClick()
            }
        }
        panelContent.addView(btnTurbo.container)

        // Compact 2-col row: Auto-Play | Overlay
        btnAutoPlay = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.4f,
            minHeightDp = 38,
            horizontalPaddingDp = 6,
            fullWidth = false
        ).apply {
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
                        if (!autoTapOn) v.performClick()
                        true
                    }
                    else -> false
                }
            }
            container.setOnClickListener {
                if (!autoTapOn) onToggleAutoTapClick()
            }
        }
        btnOverlayToggle = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.4f,
            minHeightDp = 38,
            horizontalPaddingDp = 6,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleOverlayClick() }
        }
        val corePairRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(5)
            }
            addView(
                btnAutoPlay.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
            )
            addView(
                btnOverlayToggle.container,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3) }
            )
        }
        panelContent.addView(corePairRow)

        btnAutoScan = createButtonRow(iconSizeDp = 14, textSizeSp = 11.8f, minHeightDp = 38).apply {
            container.setOnClickListener { onToggleAutoScanClick() }
        }
        panelContent.addView(btnAutoScan.container)

        // In-menu Emergency STOP button (appears only when active)
        btnEmergencyStopPanel = createButtonRow(iconSizeDp = 14, textSizeSp = 12f, minHeightDp = 40).apply {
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
        panelContent.addView(btnEmergencyStopPanel.container)

        // Tier 2: Collapsible Tools Drawer Toggle (keeps popup super clean by default!)
        btnToolsToggle = createButtonRow(iconSizeDp = 14, textSizeSp = 11.6f, minHeightDp = 36).apply {
            container.setOnClickListener {
                toolsDrawerExpanded = !toolsDrawerExpanded
                toolsDrawerContainer.visibility = if (toolsDrawerExpanded) VISIBLE else GONE
                applyVisualState()
            }
        }
        panelContent.addView(btnToolsToggle.container)

        toolsDrawerContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            visibility = GONE
        }

        btnAutoChain = createButtonRow(iconSizeDp = 14, textSizeSp = 11.8f, minHeightDp = 38).apply {
            container.setOnClickListener { onToggleAutoChainClick() }
        }
        toolsDrawerContainer.addView(btnAutoChain.container)

        btnKeySniper = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 6,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onKeySniperClick() }
        }
        btnXray = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 6,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleXrayClick() }
        }
        val proToolsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(5)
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
        toolsDrawerContainer.addView(proToolsRow)

        btnWaveClear = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 6,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onWaveClearClick() }
        }
        btnChainPreview = createButtonRow(
            iconSizeDp = 14,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 6,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleChainPreviewClick() }
        }
        val specialToolsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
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
        toolsDrawerContainer.addView(specialToolsRow)
        panelContent.addView(toolsDrawerContainer)

        // Pinned Bottom Utility Row: Color | Ghost | Exit
        btnColor = createButtonRow(
            iconSizeDp = 13,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 4,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onQuickColorClick() }
        }
        btnGhost = createButtonRow(
            iconSizeDp = 13,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 4,
            fullWidth = false
        ).apply {
            container.setOnClickListener { onToggleStealthOrbClick() }
        }
        btnClose = createButtonRow(
            iconSizeDp = 12,
            textSizeSp = 11.2f,
            minHeightDp = 38,
            horizontalPaddingDp = 4,
            fullWidth = false
        ).apply {
            container.setOnClickListener {
                ArrowAutoTapService.disarmImmediately()
                onCloseClick()
            }
        }
        val bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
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

    fun setDockedRight(right: Boolean) {
        if (dockedRight == right) return
        dockedRight = right
        gravity = if (right) Gravity.END else Gravity.START

        orbHeaderRow.removeAllViews()
        if (right) {
            (etaTimerPill.container.layoutParams as LayoutParams).apply {
                marginStart = 0
                marginEnd = dp(5)
            }
            (emergencyStopPill.container.layoutParams as LayoutParams).apply {
                marginStart = 0
                marginEnd = dp(6)
            }
            orbHeaderRow.addView(etaTimerPill.container)
            orbHeaderRow.addView(emergencyStopPill.container)
            orbHeaderRow.addView(bubbleOrb)
        } else {
            (emergencyStopPill.container.layoutParams as LayoutParams).apply {
                marginStart = dp(6)
                marginEnd = 0
            }
            (etaTimerPill.container.layoutParams as LayoutParams).apply {
                marginStart = dp(5)
                marginEnd = 0
            }
            orbHeaderRow.addView(bubbleOrb)
            orbHeaderRow.addView(emergencyStopPill.container)
            orbHeaderRow.addView(etaTimerPill.container)
        }
        requestLayout()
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
        horizontalPaddingDp: Int = 8,
        fullWidth: Boolean = true
    ): HudButtonRow {
        val iconView = HudSymbolView(context).apply {
            val px = dp(iconSizeDp)
            layoutParams = LayoutParams(px, px).apply {
                marginEnd = dp(5)
            }
        }
        val textView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
        }
        val bgDrawable = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE }
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(minHeightDp)
            background = bgDrawable
            setPadding(dp(horizontalPaddingDp), dp(5), dp(horizontalPaddingDp), dp(5))
            layoutParams = if (fullWidth) {
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(5)
                }
            } else {
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            }
            addView(iconView)
            addView(textView)
        }
        return HudButtonRow(row, iconView, textView, bgDrawable)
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

    fun updateCountsOnly(safeArrowCount: Int, totalRemainingCount: Int, liveEta: String?) {
        safeCount = safeArrowCount
        remainingCount = totalRemainingCount
        etaText = liveEta

        val anyBotRunning = turboOn || autoTapOn || standbyNextLevel
        if (expanded) {
            val nextHeader = computeHeaderText()
            if (statsHeader.text.toString() != nextHeader) {
                statsHeader.text = nextHeader
            }
        }
        if (anyBotRunning && !expanded && !liveEta.isNullOrBlank()) {
            if (etaTimerPill.container.visibility != VISIBLE) {
                etaTimerPill.container.visibility = VISIBLE
            }
            if (etaTimerPill.label.text.toString() != liveEta) {
                etaTimerPill.label.text = liveEta
            }
        } else if (etaTimerPill.container.visibility != GONE) {
            etaTimerPill.container.visibility = GONE
        }
    }

    fun updateEtaOnly(liveEta: String?) {
        etaText = liveEta
        val anyBotRunning = turboOn || autoTapOn || standbyNextLevel
        if (anyBotRunning && !expanded && !liveEta.isNullOrBlank()) {
            if (etaTimerPill.container.visibility != VISIBLE) {
                etaTimerPill.container.visibility = VISIBLE
            }
            if (etaTimerPill.label.text.toString() != liveEta) {
                etaTimerPill.label.text = liveEta
            }
        } else if (etaTimerPill.container.visibility != GONE) {
            etaTimerPill.container.visibility = GONE
        }
    }

    private fun computeHeaderText(): String {
        val isHi = currentSettings.language == AppLanguage.HINGLISH
        return when {
            overlayPaused && isHi -> "OVERLAY BAND HAI"
            overlayPaused -> "OVERLAY OFF"
            standbyNextLevel -> "AUTO-CHAIN | NEXT LVL"
            turboOn && remainingCount > 0 -> {
                val etaSuffix = etaText?.let { " | $it" }.orEmpty()
                "TURBO | $safeCount/$remainingCount$etaSuffix"
            }
            turboOn -> "ULTRA TURBO ACTIVE"
            autoTapOn && remainingCount > 0 -> "AUTO-PLAY | $safeCount/$remainingCount"
            autoTapOn -> "AUTO-PLAY ACTIVE"
            remainingCount > 0 && isHi -> "$safeCount Safe  |  $remainingCount Baaki"
            remainingCount > 0 -> "$safeCount Safe  |  $remainingCount Left"
            isHi -> "Board par Scan dabao"
            else -> "Tap Scan on game board"
        }
    }

    private fun applyVisualState() {
        val accent = NeonGlowPalette.derive(
            currentSettings.activeHighlightColorInt,
            currentSettings.glowIntensity
        ).midNeonArgb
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
        val targetAlpha = if (stealthCompact) 0.48f else 1.0f
        if (bubbleOrb.alpha != targetAlpha) {
            bubbleOrb.alpha = targetAlpha
        }

        val orbStrokePx = dp(if (autoScanOn || anyBotRunning || overlayPaused) 3 else 2)
        if (lastOrbStrokeColor != orbColor || lastOrbStrokePx != orbStrokePx) {
            lastOrbStrokeColor = orbColor
            lastOrbStrokePx = orbStrokePx
            orbBgDrawable.setColor(Color.argb(242, 11, 16, 26))
            orbBgDrawable.setStroke(orbStrokePx, orbColor)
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

        val dotVisible = (autoScanOn || anyBotRunning) && !overlayPaused
        orbStatusDot.visibility = if (dotVisible) VISIBLE else GONE
        val dotColor = if (standbyNextLevel) amber else if (anyBotRunning) greenBright else accent
        if (lastDotColor != dotColor) {
            lastDotColor = dotColor
            orbDotDrawable.setColor(dotColor)
            orbDotDrawable.setStroke(dp(1), Color.rgb(11, 15, 23))
        }

        val showStopPill = anyBotRunning && !expanded
        if (emergencyStopPill.container.visibility != (if (showStopPill) VISIBLE else GONE)) {
            emergencyStopPill.container.visibility = if (showStopPill) VISIBLE else GONE
        }
        styleButtonRow(
            row = emergencyStopPill,
            symbol = Symbol.EMERGENCY_STOP,
            text = if (turboOn || standbyNextLevel) "STOP ULTRA" else "STOP",
            bg = Color.argb(248, 220, 38, 38),
            fg = Color.WHITE,
            border = Color.rgb(254, 202, 202),
            cornerRadiusDp = 22f,
            strokeWidthDp = 2
        )

        val showEta = anyBotRunning && !expanded && !etaText.isNullOrBlank()
        if (etaTimerPill.container.visibility != (if (showEta) VISIBLE else GONE)) {
            etaTimerPill.container.visibility = if (showEta) VISIBLE else GONE
        }
        if (showEta) {
            val timerAccent = if (standbyNextLevel) amber else greenBright
            styleButtonRow(
                row = etaTimerPill,
                symbol = Symbol.TIMER_CLOCK,
                text = etaText ?: "SCAN...",
                bg = Color.argb(244, 11, 16, 26),
                fg = timerAccent,
                border = timerAccent,
                cornerRadiusDp = 20f,
                strokeWidthDp = 2
            )
        }

        val panelBorderColor = withAlpha(if (anyBotRunning) greenBright else accent, 150)
        if (lastPanelBorderColor != panelBorderColor) {
            lastPanelBorderColor = panelBorderColor
            panelBgDrawable.setStroke(dp(1), panelBorderColor)
        }

        val headerText = computeHeaderText()
        if (statsHeader.text.toString() != headerText) {
            statsHeader.text = headerText
        }
        val headerColor = when {
            overlayPaused || standbyNextLevel -> amber
            anyBotRunning -> greenBright
            else -> accent
        }
        if (lastStatsColor != headerColor) {
            lastStatsColor = headerColor
            statsHeader.setTextColor(headerColor)
            statsBgDrawable.setColor(withAlpha(headerColor, 34))
        }

        val offGrayBg = Color.rgb(51, 65, 85)
        val offGrayText = Color.rgb(226, 232, 240)
        val offGrayBorder = Color.rgb(100, 116, 139)

        val onGreenBg = Color.rgb(34, 197, 94)
        val onGreenText = Color.rgb(8, 20, 12)
        val onGreenBorder = Color.rgb(134, 239, 172)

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

        styleButtonRow(
            row = btnTurbo,
            symbol = Symbol.TURBO_BOLT,
            text = if (turboOn) "ULTRA TURBO: ON" else "ULTRA TURBO",
            bg = if (turboOn) onGreenBg else offGrayBg,
            fg = if (turboOn) onGreenText else offGrayText,
            border = if (turboOn) onGreenBorder else offGrayBorder
        )

        styleButtonRow(
            row = btnAutoPlay,
            symbol = Symbol.AUTO_PLAY,
            text = if (autoTapOn) "Auto: ON" else "Auto-Play",
            bg = if (autoTapOn) onGreenBg else offGrayBg,
            fg = if (autoTapOn) onGreenText else offGrayText,
            border = if (autoTapOn) onGreenBorder else offGrayBorder
        )

        val overlayIsOn = !overlayPaused
        styleButtonRow(
            row = btnOverlayToggle,
            symbol = if (overlayIsOn) Symbol.EYE_ON else Symbol.EYE_OFF,
            text = if (overlayIsOn) "Glow: ON" else "Glow: OFF",
            bg = if (overlayIsOn) onGreenBg else offGrayBg,
            fg = if (overlayIsOn) onGreenText else offGrayText,
            border = if (overlayIsOn) onGreenBorder else offGrayBorder
        )

        styleButtonRow(
            row = btnAutoScan,
            symbol = Symbol.SYNC_RING,
            text = if (autoScanOn) "Auto-Scan: ON" else "Auto-Scan: OFF",
            bg = if (autoScanOn) onGreenBg else offGrayBg,
            fg = if (autoScanOn) onGreenText else offGrayText,
            border = if (autoScanOn) onGreenBorder else offGrayBorder
        )

        val showStopPanel = anyBotRunning
        if (btnEmergencyStopPanel.container.visibility != (if (showStopPanel) VISIBLE else GONE)) {
            btnEmergencyStopPanel.container.visibility = if (showStopPanel) VISIBLE else GONE
        }
        styleButtonRow(
            row = btnEmergencyStopPanel,
            symbol = Symbol.EMERGENCY_STOP,
            text = "EMERGENCY STOP",
            bg = redBright,
            fg = Color.WHITE,
            border = Color.rgb(254, 202, 202)
        )

        val xrayOn = currentSettings.showExitPaths || currentSettings.showBlockedOutlines
        val activeExtrasCount = (if (autoChainOn) 1 else 0) +
            (if (xrayOn) 1 else 0) +
            (if (chainPreviewOn) 1 else 0)
        val toolsText = when {
            toolsDrawerExpanded && isHi -> "Tools Chhupao"
            toolsDrawerExpanded -> "Hide Tools"
            activeExtrasCount > 0 -> "More Tools ($activeExtrasCount ON)"
            else -> "More Tools"
        }
        styleButtonRow(
            row = btnToolsToggle,
            symbol = if (toolsDrawerExpanded) Symbol.CHEVRON_UP else Symbol.CHEVRON_DOWN,
            text = toolsText,
            bg = Color.argb(180, 30, 41, 59),
            fg = if (activeExtrasCount > 0) accent else Color.rgb(203, 213, 225),
            border = if (activeExtrasCount > 0) withAlpha(accent, 140) else Color.rgb(71, 85, 105)
        )

        // Tools drawer items
        styleButtonRow(
            row = btnAutoChain,
            symbol = Symbol.CHAIN_LINK,
            text = if (autoChainOn) "Auto-Chain: ON" else "Auto-Chain: OFF",
            bg = if (autoChainOn) onGreenBg else offGrayBg,
            fg = if (autoChainOn) onGreenText else offGrayText,
            border = if (autoChainOn) onGreenBorder else offGrayBorder
        )

        styleButtonRow(
            row = btnKeySniper,
            symbol = Symbol.KEY_SNIPER,
            text = "Key Shot",
            bg = Color.argb(56, 245, 158, 11),
            fg = Color.rgb(253, 224, 71),
            border = Color.argb(180, 245, 158, 11)
        )

        styleButtonRow(
            row = btnXray,
            symbol = Symbol.XRAY_BEAM,
            text = if (xrayOn) "X-Ray: ON" else "X-Ray",
            bg = if (xrayOn) onGreenBg else offGrayBg,
            fg = if (xrayOn) onGreenText else offGrayText,
            border = if (xrayOn) onGreenBorder else offGrayBorder
        )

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
            text = if (chainPreviewOn) "3-Step: ON" else "3-Step",
            bg = if (chainPreviewOn) onGreenBg else offGrayBg,
            fg = if (chainPreviewOn) onGreenText else offGrayText,
            border = if (chainPreviewOn) onGreenBorder else offGrayBorder
        )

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
        if (row.label.text.toString() != text) {
            row.label.text = text
        }
        if (row.lastFg != fg || !row.initialized) {
            row.label.setTextColor(fg)
        }
        val radiusPx = dp(cornerRadiusDp.toInt()).toFloat()
        val strokePx = dp(strokeWidthDp)
        if (!row.initialized || row.lastBg != bg || row.lastBorder != border ||
            row.lastStrokePx != strokePx || row.lastRadiusPx != radiusPx
        ) {
            row.initialized = true
            row.lastBg = bg
            row.lastFg = fg
            row.lastBorder = border
            row.lastStrokePx = strokePx
            row.lastRadiusPx = radiusPx
            row.bgDrawable.cornerRadius = radiusPx
            row.bgDrawable.setColor(bg)
            row.bgDrawable.setStroke(strokePx, border)
        } else {
            row.lastFg = fg
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
