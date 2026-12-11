package com.example.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.data.AppSettings
import com.example.data.HighlightMode
import com.example.solver.SolveResult
import com.example.vision.DetectedBoard
import com.example.vision.ScreenCoordinateMapper
import kotlin.math.max

/**
 * Transparent full-screen touch-passthrough overlay canvas (TYPE_APPLICATION_OVERLAY + FLAG_NOT_TOUCHABLE).
 *
 * Renders:
 * - NEXT_MOVE: glowing neon pulsing ring around the #1 arrow with badge "1".
 * - SHOW_ALL_SAFE: bright highlight outline on every currently free arrow.
 * - FULL_SOLUTION: step numbers (1, 2, 3...) on every arrow in exact solving order.
 * - Optional dim red outline for blocked arrows (toggleable in Settings, ON by default).
 */
class HighlightOverlayView(context: Context) : View(context) {

    private var detectedBoard: DetectedBoard? = null
    private var solveResult: SolveResult? = null
    private var mode: HighlightMode = HighlightMode.SHOW_ALL_SAFE
    private var settings: AppSettings = AppSettings()
    private var screenWidthPx: Int = context.resources.displayMetrics.widthPixels
    private var screenHeightPx: Int = context.resources.displayMetrics.heightPixels

    private var pulsePhase: Float = 0f
    private val locationOnScreen = IntArray(2)

    private val pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1150L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            pulsePhase = anim.animatedValue as Float
            if (detectedBoard != null && visibility == VISIBLE) {
                invalidate()
            }
        }
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val blockedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(120, 239, 68, 68) // Soft dim crimson
        strokeWidth = dp(2.2f)
        pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(5f)), 0f)
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(230, 11, 15, 23)
        strokeWidth = dp(2f)
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(11, 15, 23)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = dp(13f)
    }

    private val tempRect = RectF()
    private val tempPath = Path()

    init {
        setWillNotDraw(false)
        setBackgroundColor(Color.TRANSPARENT)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!pulseAnimator.isRunning) {
            pulseAnimator.start()
        }
    }

    override fun onDetachedFromWindow() {
        pulseAnimator.cancel()
        super.onDetachedFromWindow()
    }

    fun updateOverlayState(
        detected: DetectedBoard?,
        result: SolveResult?,
        highlightMode: HighlightMode,
        appSettings: AppSettings,
        realScreenW: Int,
        realScreenH: Int
    ) {
        detectedBoard = detected
        solveResult = result
        mode = highlightMode
        settings = appSettings
        if (realScreenW > 0) screenWidthPx = realScreenW
        if (realScreenH > 0) screenHeightPx = realScreenH
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val board = detectedBoard ?: return
        val result = solveResult ?: return

        getLocationOnScreen(locationOnScreen)
        val mapper = ScreenCoordinateMapper(
            bitmapWidth = board.bitmapWidth,
            bitmapHeight = board.bitmapHeight,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            overlayOriginX = locationOnScreen[0],
            overlayOriginY = locationOnScreen[1]
        )

        val baseColor = settings.highlightColor.colorHex.toInt()
        val glowStrength = settings.glowIntensity.coerceIn(0.2f, 1.0f)

        val freeIds: Set<Int>
        val blockedIds: Set<Int>
        val orderedIds: List<Int>

        when (result) {
            is SolveResult.Solved -> {
                freeIds = result.freeNow
                blockedIds = result.blockedNow
                orderedIds = result.orderedArrowIds
            }
            is SolveResult.NoSolution -> {
                freeIds = result.freeNow
                blockedIds = result.blockedNow
                orderedIds = emptyList()
            }
            SolveResult.EmptyBoard -> return
        }

        // 1. Optional dim red outline for blocked arrows (drawn underneath safe highlights).
        if (settings.showBlockedOutlines) {
            for (arrowId in blockedIds) {
                val visual = board.visuals[arrowId] ?: continue
                val mappedRect = mapper.mapRect(visual.boundsInBitmap)
                val pad = dp(4f)
                tempRect.set(
                    mappedRect.left - pad,
                    mappedRect.top - pad,
                    mappedRect.right + pad,
                    mappedRect.bottom + pad
                )
                canvas.drawRoundRect(tempRect, dp(10f), dp(10f), blockedPaint)
            }
        }

        // 2. Mode-specific safe guidance rendering.
        when (mode) {
            HighlightMode.NEXT_MOVE -> {
                val nextId = orderedIds.firstOrNull() ?: freeIds.firstOrNull() ?: return
                val visual = board.visuals[nextId] ?: return
                drawPulsingNextMove(canvas, mapper, visual, baseColor, glowStrength)
            }

            HighlightMode.SHOW_ALL_SAFE -> {
                val nextId = orderedIds.firstOrNull()
                for (arrowId in freeIds) {
                    val visual = board.visuals[arrowId] ?: continue
                    val isTopChoice = arrowId == nextId
                    drawSafeArrowHighlight(
                        canvas = canvas,
                        mapper = mapper,
                        visual = visual,
                        color = baseColor,
                        glowStrength = glowStrength,
                        emphasized = isTopChoice,
                        badgeLabel = if (isTopChoice && settings.showStepNumbers) "1" else null
                    )
                }
            }

            HighlightMode.FULL_SOLUTION -> {
                for ((index, arrowId) in orderedIds.withIndex()) {
                    val visual = board.visuals[arrowId] ?: continue
                    val stepNum = index + 1
                    val isFreeNow = arrowId in freeIds
                    val isFirst = stepNum == 1
                    val stepColor = if (isFreeNow) baseColor else Color.argb(
                        215,
                        Color.red(baseColor),
                        Color.green(baseColor),
                        Color.blue(baseColor)
                    )
                    drawSafeArrowHighlight(
                        canvas = canvas,
                        mapper = mapper,
                        visual = visual,
                        color = stepColor,
                        glowStrength = if (isFirst) glowStrength else glowStrength * 0.5f,
                        emphasized = isFirst,
                        badgeLabel = if (settings.showStepNumbers) stepNum.toString() else null
                    )
                }
            }
        }
    }

    private fun drawPulsingNextMove(
        canvas: Canvas,
        mapper: ScreenCoordinateMapper,
        visual: com.example.vision.DetectedArrowVisual,
        color: Int,
        glowStrength: Float
    ) {
        val rect = mapper.mapRect(visual.boundsInBitmap)
        val head = mapper.mapPoint(visual.headCenterInBitmap)
        val pulseExpand = dp(4f) + dp(8f) * pulsePhase
        val pulseAlpha = ((190 - 95 * pulsePhase) * glowStrength).toInt().coerceIn(35, 220)

        // Outer breathing glow ring around bounding area
        val pad = dp(6f)
        tempRect.set(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)
        glowPaint.color = withAlpha(color, (110 * glowStrength).toInt().coerceIn(30, 170))
        glowPaint.strokeWidth = dp(9f)
        canvas.drawRoundRect(tempRect, dp(14f), dp(14f), glowPaint)

        // Crisp inner outline
        strokePaint.color = color
        strokePaint.strokeWidth = dp(3.5f)
        canvas.drawRoundRect(tempRect, dp(14f), dp(14f), strokePaint)

        // Subtle translucent fill
        fillPaint.color = withAlpha(color, (42 * glowStrength).toInt().coerceIn(18, 65))
        canvas.drawRoundRect(tempRect, dp(14f), dp(14f), fillPaint)

        // Pulsing circular radar ring centered on arrowhead
        val baseRadius = max(dp(20f), max(rect.width, rect.height) * 0.28f)
        glowPaint.color = withAlpha(color, pulseAlpha)
        glowPaint.strokeWidth = dp(3.5f)
        canvas.drawCircle(head.x, head.y, baseRadius + pulseExpand, glowPaint)

        // Crisp #1 step badge
        if (settings.showStepNumbers) {
            drawStepBadge(canvas, head.x, head.y, "1", color, emphasized = true)
        }
    }

    private fun drawSafeArrowHighlight(
        canvas: Canvas,
        mapper: ScreenCoordinateMapper,
        visual: com.example.vision.DetectedArrowVisual,
        color: Int,
        glowStrength: Float,
        emphasized: Boolean,
        badgeLabel: String?
    ) {
        val rect = mapper.mapRect(visual.boundsInBitmap)
        val pad = dp(5f)
        tempRect.set(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)

        // Subtle polyline trace for snake arrows
        val poly = mapper.mapPolyline(visual.polylineInBitmap)
        if (poly.size >= 2) {
            tempPath.reset()
            tempPath.moveTo(poly[0].x, poly[0].y)
            for (i in 1 until poly.size) {
                tempPath.lineTo(poly[i].x, poly[i].y)
            }
            glowPaint.color = withAlpha(color, (65 * glowStrength).toInt().coerceIn(20, 120))
            glowPaint.strokeWidth = dp(10f)
            canvas.drawPath(tempPath, glowPaint)
        }

        // Soft neon halo + clean rounded outline
        glowPaint.color = withAlpha(color, (90 * glowStrength).toInt().coerceIn(25, 145))
        glowPaint.strokeWidth = if (emphasized) dp(8f) else dp(5.5f)
        canvas.drawRoundRect(tempRect, dp(12f), dp(12f), glowPaint)

        fillPaint.color = withAlpha(color, (32 * glowStrength).toInt().coerceIn(12, 55))
        canvas.drawRoundRect(tempRect, dp(12f), dp(12f), fillPaint)

        strokePaint.color = color
        strokePaint.strokeWidth = if (emphasized) dp(3.2f) else dp(2.4f)
        canvas.drawRoundRect(tempRect, dp(12f), dp(12f), strokePaint)

        if (badgeLabel != null) {
            val head = mapper.mapPoint(visual.headCenterInBitmap)
            drawStepBadge(canvas, head.x, head.y, badgeLabel, color, emphasized)
        }
    }

    private fun drawStepBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        label: String,
        color: Int,
        emphasized: Boolean
    ) {
        val radius = if (emphasized) dp(14f) else dp(12f)
        badgeBgPaint.color = color
        canvas.drawCircle(cx, cy, radius, badgeBgPaint)
        canvas.drawCircle(cx, cy, radius, badgeBorderPaint)

        badgeTextPaint.textSize = if (emphasized) dp(13.5f) else dp(11.5f)
        val textOffset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
        canvas.drawText(label, cx, cy - textOffset, badgeTextPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
