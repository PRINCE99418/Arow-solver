package com.example.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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

/**
 * Transparent full-screen touch-passthrough overlay canvas (TYPE_APPLICATION_OVERLAY + FLAG_NOT_TOUCHABLE).
 *
 * Exact Arrow-Shape Recolor Rendering (ZERO circles, ZERO bounding boxes!):
 * - Traces directly over each safe arrow's exact pixel mask (every shaft segment, bend, and
 *   triangular arrowhead!) so the safe arrow itself cleanly changes color on screen.
 * - Blocked arrows remain completely clean & unmarked by default (no distracting circles or boxes);
 *   if the user enables "Blocked Arrows Red Tint" in Settings, blocked arrows are softly recolored
 *   along their exact shape only.
 * - NEXT_MOVE: smoothly pulses the #1 safe arrow's exact traced shape + optional crisp "1" badge.
 * - SHOW_ALL_SAFE: recolors every currently safe arrow in vibrant highlight color along its exact shape.
 * - FULL_SOLUTION: recolors safe & upcoming arrows along their exact shapes + step numbers (1, 2, 3...).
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

    // Cached pixel-exact recolored overlay bitmaps (rebuilt only when board/mode/settings change!)
    private var primaryRecolorBitmap: Bitmap? = null
    private var secondaryRecolorBitmap: Bitmap? = null

    private val pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 950L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            pulsePhase = anim.animatedValue as Float
            if (detectedBoard != null && visibility == VISIBLE && mode == HighlightMode.NEXT_MOVE) {
                invalidate()
            }
        }
    }

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val secondaryBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Fallback spine-stroke paints if compIdMask is empty (e.g., synthetic/legacy boards)
    private val fallbackStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(235, 11, 15, 23)
        strokeWidth = dp(1.8f)
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(11, 15, 23)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = dp(10.5f)
    }

    private val destRectF = RectF()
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
        releaseRecolorBitmaps()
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
        rebuildRecolorBitmaps()
        invalidate()
    }

    private fun releaseRecolorBitmaps() {
        primaryRecolorBitmap?.recycle()
        primaryRecolorBitmap = null
        secondaryRecolorBitmap?.recycle()
        secondaryRecolorBitmap = null
    }

    /**
     * Generates pixel-exact traced arrow bitmaps from [DetectedBoard.compIdMask] with a crisp 1px
     * luminous halo expansion so each highlighted arrow cleanly replaces the game's dark stroke
     * with the user's chosen highlight color along its exact shape.
     */
    private fun rebuildRecolorBitmaps() {
        releaseRecolorBitmaps()
        val board = detectedBoard ?: return
        val result = solveResult ?: return
        if (board.maskWidth <= 0 || board.maskHeight <= 0 || board.compIdMask.isEmpty()) return

        val (freeIds, blockedIds, orderedIds) = extractRoleSets(result)
        val primaryIds = HashSet<Int>()
        val secondaryTintIds = HashSet<Int>()
        val blockedTintIds = HashSet<Int>()

        when (mode) {
            HighlightMode.NEXT_MOVE -> {
                val nextId = orderedIds.firstOrNull() ?: freeIds.firstOrNull()
                if (nextId != null) primaryIds.add(nextId)
            }
            HighlightMode.SHOW_ALL_SAFE -> {
                primaryIds.addAll(freeIds)
            }
            HighlightMode.FULL_SOLUTION -> {
                primaryIds.addAll(freeIds)
                for (id in orderedIds) {
                    if (id !in freeIds) secondaryTintIds.add(id)
                }
            }
        }

        if (settings.showBlockedOutlines) {
            for (id in blockedIds) {
                if (id !in primaryIds && id !in secondaryTintIds) {
                    blockedTintIds.add(id)
                }
            }
        }

        val w = board.maskWidth
        val h = board.maskHeight
        val mask = board.compIdMask
        val glow = settings.glowIntensity.coerceIn(0.2f, 1.0f)

        val baseColor = settings.highlightColor.colorHex.toInt()
        val coreColor = withAlpha(baseColor, (220 + 35 * glow).toInt().coerceIn(220, 255))
        val haloColor = withAlpha(baseColor, (95 * glow).toInt().coerceIn(35, 130))

        // 1. Primary safe-arrow exact-shape bitmap
        if (primaryIds.isNotEmpty()) {
            val outPixels = IntArray(w * h)
            for (i in mask.indices) {
                val id = mask[i]
                if (id > 0 && id in primaryIds) {
                    outPixels[i] = coreColor
                }
            }
            // Subtle 1px halo dilation around exact arrow pixels for smooth anti-aliased edge coverage
            applyOnePixelHalo(outPixels, w, h, coreColor, haloColor)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.setPixels(outPixels, 0, w, 0, 0, w, h)
            primaryRecolorBitmap = bmp
        }

        // 2. Secondary (upcoming full-solution tint or optional dim red blocked shape tint)
        if (secondaryTintIds.isNotEmpty() || blockedTintIds.isNotEmpty()) {
            val upcomingColor = withAlpha(baseColor, (125 * glow).toInt().coerceIn(75, 155))
            val blockedColor = Color.argb(125, 239, 68, 68)
            val secPixels = IntArray(w * h)
            for (i in mask.indices) {
                val id = mask[i]
                if (id <= 0) continue
                when {
                    id in secondaryTintIds -> secPixels[i] = upcomingColor
                    id in blockedTintIds -> secPixels[i] = blockedColor
                }
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.setPixels(secPixels, 0, w, 0, 0, w, h)
            secondaryRecolorBitmap = bmp
        }
    }

    private fun applyOnePixelHalo(
        pixels: IntArray,
        w: Int,
        h: Int,
        coreColor: Int,
        haloColor: Int
    ) {
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if (pixels[idx] == coreColor) continue
                if (pixels[idx - 1] == coreColor ||
                    pixels[idx + 1] == coreColor ||
                    pixels[idx - w] == coreColor ||
                    pixels[idx + w] == coreColor
                ) {
                    pixels[idx] = haloColor
                }
            }
        }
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

        val mappedCrop = mapper.mapRect(board.maskCropRectBitmap)
        destRectF.set(mappedCrop.left, mappedCrop.top, mappedCrop.right, mappedCrop.bottom)

        // 1. Secondary shape tint (upcoming solution steps or optional dim red blocked shape tint)
        secondaryRecolorBitmap?.let { secBmp ->
            if (!secBmp.isRecycled) {
                secondaryBitmapPaint.alpha = 255
                canvas.drawBitmap(secBmp, null, destRectF, secondaryBitmapPaint)
            }
        }

        // 2. Primary exact-shape recolored safe arrow(s)
        val priBmp = primaryRecolorBitmap
        if (priBmp != null && !priBmp.isRecycled) {
            bitmapPaint.alpha = if (mode == HighlightMode.NEXT_MOVE) {
                (175 + 80 * pulsePhase).toInt().coerceIn(170, 255)
            } else {
                255
            }
            canvas.drawBitmap(priBmp, null, destRectF, bitmapPaint)
        } else {
            drawFallbackSpineHighlight(canvas, board, result, mapper)
        }

        // 3. Optional crisp step number badges (ONLY when showStepNumbers is ON & mode uses numbers)
        if (!settings.showStepNumbers) return
        val (freeIds, _, orderedIds) = extractRoleSets(result)
        val baseColor = settings.highlightColor.colorHex.toInt()

        when (mode) {
            HighlightMode.NEXT_MOVE -> {
                val nextId = orderedIds.firstOrNull() ?: freeIds.firstOrNull() ?: return
                val visual = board.visuals[nextId] ?: return
                val head = mapper.mapPoint(visual.headCenterInBitmap)
                drawCompactBadge(canvas, head.x, head.y, "1", baseColor, emphasized = true)
            }
            HighlightMode.SHOW_ALL_SAFE -> {
                // Keep Show All Safe ultra-clean: pure exact arrow color change without circle clutter!
            }
            HighlightMode.FULL_SOLUTION -> {
                for ((index, arrowId) in orderedIds.withIndex()) {
                    val visual = board.visuals[arrowId] ?: continue
                    val head = mapper.mapPoint(visual.headCenterInBitmap)
                    drawCompactBadge(
                        canvas = canvas,
                        cx = head.x,
                        cy = head.y,
                        label = (index + 1).toString(),
                        color = if (arrowId in freeIds) baseColor else Color.argb(220, 226, 232, 240),
                        emphasized = index == 0
                    )
                }
            }
        }
    }

    private fun drawFallbackSpineHighlight(
        canvas: Canvas,
        board: DetectedBoard,
        result: SolveResult,
        mapper: ScreenCoordinateMapper
    ) {
        val (freeIds, _, orderedIds) = extractRoleSets(result)
        val targets = when (mode) {
            HighlightMode.NEXT_MOVE -> listOfNotNull(orderedIds.firstOrNull() ?: freeIds.firstOrNull())
            HighlightMode.SHOW_ALL_SAFE -> freeIds.toList()
            HighlightMode.FULL_SOLUTION -> orderedIds
        }
        val baseColor = settings.highlightColor.colorHex.toInt()
        fallbackStrokePaint.color = baseColor
        fallbackStrokePaint.strokeWidth = (board.estimatedStrokeWidthPx * mapper.scaleX).coerceIn(dp(2.5f), dp(10f))

        for (id in targets) {
            val visual = board.visuals[id] ?: continue
            val poly = mapper.mapPolyline(visual.polylineInBitmap)
            if (poly.size < 2) continue
            tempPath.reset()
            tempPath.moveTo(poly[0].x, poly[0].y)
            for (i in 1 until poly.size) {
                tempPath.lineTo(poly[i].x, poly[i].y)
            }
            canvas.drawPath(tempPath, fallbackStrokePaint)
        }
    }

    private fun drawCompactBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        label: String,
        color: Int,
        emphasized: Boolean
    ) {
        val radius = if (emphasized) dp(11f) else dp(9.5f)
        badgeBgPaint.color = color
        canvas.drawCircle(cx, cy, radius, badgeBgPaint)
        canvas.drawCircle(cx, cy, radius, badgeBorderPaint)

        badgeTextPaint.textSize = if (label.length >= 3) dp(8.5f) else if (emphasized) dp(11f) else dp(9.5f)
        val textOffset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
        canvas.drawText(label, cx, cy - textOffset, badgeTextPaint)
    }

    private fun extractRoleSets(result: SolveResult): Triple<Set<Int>, Set<Int>, List<Int>> {
        return when (result) {
            is SolveResult.Solved -> Triple(result.freeNow, result.blockedNow, result.orderedArrowIds)
            is SolveResult.NoSolution -> Triple(result.freeNow, result.blockedNow, result.partialOrder)
            SolveResult.EmptyBoard -> Triple(emptySet(), emptySet(), emptyList())
        }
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
