package com.example.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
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
import com.example.solver.Direction
import com.example.solver.SolveResult
import com.example.vision.DetectedBoard
import com.example.vision.ScreenCoordinateMapper
import com.example.vision.ZeroFlickerTapTracker
import kotlin.math.roundToInt

/**
 * Transparent full-screen touch-passthrough overlay canvas (TYPE_APPLICATION_OVERLAY + FLAG_NOT_TOUCHABLE).
 *
 * Features:
 * - Pixel-exact arrow-shape recolor using translucent alpha (0.72) so every safe arrow cleanly
 *   changes color along its exact shape & arrowhead (ZERO circles/boxes) AND allows
 *   [ZeroFlickerTapTracker] to detect tapped arrows instantaneously without ever hiding the overlay!
 * - Supports Show All Safe, Next Move, Best Unblocker (+N impact pill), 3-Step Chain Preview,
 *   Full Solution, and optional Exit Path laser beams.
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

    private var primaryRecolorBitmap: Bitmap? = null
    private var secondaryRecolorBitmap: Bitmap? = null
    private var primaryPixelBuffer: IntArray? = null
    private var secondaryPixelBuffer: IntArray? = null
    private var hasPrimaryPixels: Boolean = false
    private var hasSecondaryPixels: Boolean = false

    private var activePrimaryIds: Set<Int> = emptySet()
    private var activeSecondaryIds: Set<Int> = emptySet()
    private var bestUnblockerId: Int? = null
    private var bestUnblockerCount: Int = 0
    private var chainStepIds: List<Int> = emptyList()

    private data class VisualRebuildKey(
        val boardRef: DetectedBoard?,
        val arrowCount: Int,
        val resultRef: SolveResult?,
        val mode: HighlightMode,
        val colorArgb: Int,
        val glowIntensity: Float,
        val showBlockedOutlines: Boolean
    )

    private var lastRebuildKey: VisualRebuildKey? = null

    private val pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 900L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            pulsePhase = anim.animatedValue as Float
            if (detectedBoard != null && visibility == VISIBLE &&
                (mode == HighlightMode.NEXT_MOVE || mode == HighlightMode.BEST_UNBLOCKER)
            ) {
                invalidate()
            }
        }
    }

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val secondaryBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val exitRayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.2f)
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(dp(8f), dp(6f)), 0f)
    }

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
        strokeWidth = dp(1.6f)
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(11, 15, 23)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = dp(10.5f)
    }

    private val destRectF = RectF()
    private val pillRectF = RectF()
    private val tempPath = Path()

    init {
        setWillNotDraw(false)
        setBackgroundColor(Color.TRANSPARENT)
    }

    fun getHighlightedPrimaryIds(): Set<Int> = activePrimaryIds
    fun getHighlightedSecondaryIds(): Set<Int> = activeSecondaryIds
    fun hasVisibleHighlights(): Boolean =
        visibility == VISIBLE && (hasPrimaryPixels || hasSecondaryPixels)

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
        val metricsChanged = (realScreenW > 0 && realScreenW != screenWidthPx) ||
            (realScreenH > 0 && realScreenH != screenHeightPx)
        detectedBoard = detected
        solveResult = result
        mode = highlightMode
        settings = appSettings
        if (realScreenW > 0) screenWidthPx = realScreenW
        if (realScreenH > 0) screenHeightPx = realScreenH

        val newKey = VisualRebuildKey(
            boardRef = detected,
            arrowCount = detected?.board?.arrows?.size ?: 0,
            resultRef = result,
            mode = highlightMode,
            colorArgb = appSettings.activeHighlightColorInt,
            glowIntensity = appSettings.glowIntensity,
            showBlockedOutlines = appSettings.showBlockedOutlines
        )
        if (newKey != lastRebuildKey) {
            lastRebuildKey = newKey
            rebuildRecolorBitmaps()
            invalidate()
        } else if (metricsChanged) {
            invalidate()
        }
    }

    /**
     * Ultra-Fast (<0.1ms) partial overlay erase for Ultra Turbo 20ms mode:
     * Erases ONLY the tapped arrow's bounding box inside the reusable ARGB bitmap and uploads
     * that tiny sub-rectangle — zero full-screen reallocation, renders on the very next VSync (<16ms)!
     */
    fun eraseArrowInstant(arrowId: Int) {
        if (arrowId !in activePrimaryIds) return
        lastRebuildKey = null
        val board = detectedBoard ?: return
        val bmp = primaryRecolorBitmap
        val buf = primaryPixelBuffer
        if (bmp == null || bmp.isRecycled || buf == null || !hasPrimaryPixels) {
            activePrimaryIds = activePrimaryIds - arrowId
            invalidate()
            return
        }

        val w = board.maskWidth
        val h = board.maskHeight
        if (w <= 0 || h <= 0 || bmp.width != w || bmp.height != h || buf.size != w * h) {
            activePrimaryIds = activePrimaryIds - arrowId
            invalidate()
            return
        }

        val remainingPrimary = activePrimaryIds - arrowId
        activePrimaryIds = remainingPrimary

        if (remainingPrimary.isEmpty()) {
            hasPrimaryPixels = false
            invalidate()
            return
        }

        val visual = board.visuals[arrowId]
        val crop = board.maskCropRectBitmap
        val minMx: Int
        val maxMx: Int
        val minMy: Int
        val maxMy: Int
        if (visual != null && crop.width > 0f && crop.height > 0f) {
            val invScaleX = w.toFloat() / crop.width
            val invScaleY = h.toFloat() / crop.height
            minMx = (((visual.boundsInBitmap.left - crop.left) * invScaleX).toInt() - 3).coerceIn(0, w - 1)
            maxMx = (((visual.boundsInBitmap.right - crop.left) * invScaleX).toInt() + 3).coerceIn(0, w - 1)
            minMy = (((visual.boundsInBitmap.top - crop.top) * invScaleY).toInt() - 3).coerceIn(0, h - 1)
            maxMy = (((visual.boundsInBitmap.bottom - crop.top) * invScaleY).toInt() + 3).coerceIn(0, h - 1)
        } else {
            minMx = 0
            maxMx = w - 1
            minMy = 0
            maxMy = h - 1
        }

        val mask = board.compIdMask
        if (mask.size != w * h) {
            invalidate()
            return
        }

        for (y in minMy..maxMy) {
            val row = y * w
            for (x in minMx..maxMx) {
                val idx = row + x
                val id = mask[idx]
                if (id == arrowId) {
                    buf[idx] = 0
                } else if (id == 0 && buf[idx] != 0) {
                    // Clear 1px halo around erased arrow unless adjacent to another still-highlighted arrow
                    val touchesOtherPrimary =
                        (x > 0 && mask[idx - 1] in remainingPrimary) ||
                        (x + 1 < w && mask[idx + 1] in remainingPrimary) ||
                        (y > 0 && mask[idx - w] in remainingPrimary) ||
                        (y + 1 < h && mask[idx + w] in remainingPrimary)
                    if (!touchesOtherPrimary) {
                        buf[idx] = 0
                    }
                }
            }
        }

        val patchW = (maxMx - minMx + 1).coerceAtLeast(1)
        val patchH = (maxMy - minMy + 1).coerceAtLeast(1)
        bmp.setPixels(buf, minMy * w + minMx, w, minMx, minMy, patchW, patchH)
        invalidate()
    }

    private fun releaseRecolorBitmaps() {
        lastRebuildKey = null
        hasPrimaryPixels = false
        hasSecondaryPixels = false
        primaryRecolorBitmap?.recycle()
        primaryRecolorBitmap = null
        secondaryRecolorBitmap?.recycle()
        secondaryRecolorBitmap = null
        primaryPixelBuffer = null
        secondaryPixelBuffer = null
    }

    private fun ensurePrimaryBitmapAndBuffer(w: Int, h: Int): Pair<Bitmap, IntArray> {
        val neededSize = w * h
        var buf = primaryPixelBuffer
        if (buf == null || buf.size != neededSize) {
            buf = IntArray(neededSize)
            primaryPixelBuffer = buf
        } else {
            java.util.Arrays.fill(buf, 0)
        }
        var bmp = primaryRecolorBitmap
        if (bmp == null || bmp.isRecycled || bmp.width != w || bmp.height != h) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            primaryRecolorBitmap = bmp
        }
        return bmp to buf
    }

    private fun ensureSecondaryBitmapAndBuffer(w: Int, h: Int): Pair<Bitmap, IntArray> {
        val neededSize = w * h
        var buf = secondaryPixelBuffer
        if (buf == null || buf.size != neededSize) {
            buf = IntArray(neededSize)
            secondaryPixelBuffer = buf
        } else {
            java.util.Arrays.fill(buf, 0)
        }
        var bmp = secondaryRecolorBitmap
        if (bmp == null || bmp.isRecycled || bmp.width != w || bmp.height != h) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            secondaryRecolorBitmap = bmp
        }
        return bmp to buf
    }

    private fun rebuildRecolorBitmaps() {
        hasPrimaryPixels = false
        hasSecondaryPixels = false
        activePrimaryIds = emptySet()
        activeSecondaryIds = emptySet()
        bestUnblockerId = null
        bestUnblockerCount = 0
        chainStepIds = emptyList()

        val board = detectedBoard ?: return
        val result = solveResult ?: return
        if (board.maskWidth <= 0 || board.maskHeight <= 0 || board.compIdMask.isEmpty()) return

        val (freeIds, blockedIds, orderedIds) = extractRoleSets(result)
        computeBestUnblocker(board, freeIds, orderedIds)

        val primaryIds = LinkedHashSet<Int>()
        val secondaryTintIds = LinkedHashSet<Int>()
        val blockedTintIds = LinkedHashSet<Int>()

        val step2Color = Color.rgb(56, 189, 248) // Electric Cyan
        val step3Color = Color.rgb(251, 191, 36) // Solar Gold
        var step2Id: Int? = null
        var step3Id: Int? = null

        when (mode) {
            HighlightMode.NEXT_MOVE -> {
                val nextId = orderedIds.firstOrNull() ?: freeIds.firstOrNull()
                if (nextId != null) primaryIds.add(nextId)
            }
            HighlightMode.BEST_UNBLOCKER -> {
                val bestId = bestUnblockerId ?: orderedIds.firstOrNull() ?: freeIds.firstOrNull()
                if (bestId != null) primaryIds.add(bestId)
            }
            HighlightMode.SHOW_ALL_SAFE -> {
                primaryIds.addAll(freeIds)
            }
            HighlightMode.CHAIN_PREVIEW -> {
                val chain = orderedIds.take(3).ifEmpty { freeIds.take(3) }
                chainStepIds = chain
                if (chain.isNotEmpty()) primaryIds.add(chain[0])
                if (chain.size >= 2) {
                    step2Id = chain[1]
                    secondaryTintIds.add(chain[1])
                }
                if (chain.size >= 3) {
                    step3Id = chain[2]
                    secondaryTintIds.add(chain[2])
                }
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

        activePrimaryIds = primaryIds
        activeSecondaryIds = secondaryTintIds

        val w = board.maskWidth
        val h = board.maskHeight
        val mask = board.compIdMask
        val glow = settings.glowIntensity.coerceIn(0.2f, 1.0f)

        val baseColor = settings.activeHighlightColorInt
        // Fixed translucent alpha (~0.72) ensures vivid arrow color replacement while leaving ~28%
        // of underlying game pixels visible for zero-flicker instant disappearance tracking!
        val primaryAlpha = (ZeroFlickerTapTracker.PRIMARY_OVERLAY_ALPHA * 255f).roundToInt()
        val coreColor = withAlpha(baseColor, primaryAlpha)
        val haloColor = withAlpha(baseColor, (78 * glow).roundToInt().coerceIn(28, 105))

        if (primaryIds.isNotEmpty()) {
            val maxPriId = primaryIds.maxOrNull() ?: 0
            val priLut = BooleanArray(maxPriId + 1)
            for (id in primaryIds) {
                if (id in 1..maxPriId) priLut[id] = true
            }
            val (bmp, outPixels) = ensurePrimaryBitmapAndBuffer(w, h)
            var minX = w
            var maxX = -1
            var minY = h
            var maxY = -1
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    val idx = row + x
                    val id = mask[idx]
                    if (id in 1..maxPriId && priLut[id]) {
                        outPixels[idx] = coreColor
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX >= minX && maxY >= minY) {
                applyOnePixelHalo(
                    pixels = outPixels,
                    w = w,
                    h = h,
                    minX = (minX - 1).coerceAtLeast(1),
                    maxX = (maxX + 1).coerceAtMost(w - 2),
                    minY = (minY - 1).coerceAtLeast(1),
                    maxY = (maxY + 1).coerceAtMost(h - 2),
                    coreColor = coreColor,
                    haloColor = haloColor
                )
            }
            bmp.setPixels(outPixels, 0, w, 0, 0, w, h)
            hasPrimaryPixels = true
        }

        if (secondaryTintIds.isNotEmpty() || blockedTintIds.isNotEmpty()) {
            val secAlpha = (ZeroFlickerTapTracker.SECONDARY_OVERLAY_ALPHA * 255f).roundToInt()
            val upcomingColor = withAlpha(baseColor, secAlpha)
            val step2Tint = withAlpha(step2Color, primaryAlpha)
            val step3Tint = withAlpha(step3Color, primaryAlpha)
            val blockedColor = Color.argb(110, 239, 68, 68)

            val maxSecId = maxOf(secondaryTintIds.maxOrNull() ?: 0, blockedTintIds.maxOrNull() ?: 0)
            val secLut = BooleanArray(maxSecId + 1)
            val blkLut = BooleanArray(maxSecId + 1)
            for (id in secondaryTintIds) if (id in 1..maxSecId) secLut[id] = true
            for (id in blockedTintIds) if (id in 1..maxSecId) blkLut[id] = true

            val (bmp, secPixels) = ensureSecondaryBitmapAndBuffer(w, h)
            for (i in mask.indices) {
                val id = mask[i]
                if (id <= 0 || id > maxSecId) continue
                when {
                    id == step2Id -> secPixels[i] = step2Tint
                    id == step3Id -> secPixels[i] = step3Tint
                    secLut[id] -> secPixels[i] = upcomingColor
                    blkLut[id] -> secPixels[i] = blockedColor
                }
            }
            bmp.setPixels(secPixels, 0, w, 0, 0, w, h)
            hasSecondaryPixels = true
        }
    }

    private fun computeBestUnblocker(
        board: DetectedBoard,
        freeIds: Set<Int>,
        orderedIds: List<Int>
    ) {
        if (freeIds.isEmpty()) return
        var bestId = orderedIds.firstOrNull() ?: freeIds.first()
        var bestImmediateUnblocks = -1
        var bestTotalDeps = -1

        for (candId in freeIds) {
            var immediate = 0
            var totalDeps = 0
            for ((otherId, blockers) in board.blockersById) {
                if (otherId == candId) continue
                if (candId in blockers) {
                    totalDeps++
                    if (blockers.size == 1) immediate++
                }
            }
            if (immediate > bestImmediateUnblocks ||
                (immediate == bestImmediateUnblocks && totalDeps > bestTotalDeps)
            ) {
                bestImmediateUnblocks = immediate
                bestTotalDeps = totalDeps
                bestId = candId
            }
        }
        bestUnblockerId = bestId
        bestUnblockerCount = bestImmediateUnblocks.coerceAtLeast(0)
    }

    private fun applyOnePixelHalo(
        pixels: IntArray,
        w: Int,
        h: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int,
        coreColor: Int,
        haloColor: Int
    ) {
        if (w < 3 || h < 3 || minX > maxX || minY > maxY) return
        for (y in minY..maxY) {
            val row = y * w
            for (x in minX..maxX) {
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

        // 1. Optional Exit Path laser beams (drawn underneath arrow highlight)
        if (settings.showExitPaths && activePrimaryIds.isNotEmpty()) {
            val mappedBoard = mapper.mapRect(board.boardRectBitmap)
            val baseColor = settings.activeHighlightColorInt
            exitRayPaint.color = withAlpha(baseColor, (150 * settings.glowIntensity).roundToInt().coerceIn(70, 190))

            for (arrowId in activePrimaryIds) {
                val visual = board.visuals[arrowId] ?: continue
                val tip = mapper.mapPoint(visual.tipPointInBitmap)
                val endX: Float
                val endY: Float
                when (visual.arrow.direction) {
                    Direction.UP -> {
                        endX = tip.x
                        endY = (mappedBoard.top - dp(12f)).coerceAtLeast(0f)
                    }
                    Direction.DOWN -> {
                        endX = tip.x
                        endY = (mappedBoard.bottom + dp(12f)).coerceAtMost(height.toFloat())
                    }
                    Direction.LEFT -> {
                        endX = (mappedBoard.left - dp(12f)).coerceAtLeast(0f)
                        endY = tip.y
                    }
                    Direction.RIGHT -> {
                        endX = (mappedBoard.right + dp(12f)).coerceAtMost(width.toFloat())
                        endY = tip.y
                    }
                }
                canvas.drawLine(tip.x, tip.y, endX, endY, exitRayPaint)
            }
        }

        // 2. Secondary exact-shape tint (Chain steps 2 & 3, Full Solution upcoming, or optional dim red blocked)
        if (hasSecondaryPixels) {
            secondaryRecolorBitmap?.let { secBmp ->
                if (!secBmp.isRecycled) {
                    secondaryBitmapPaint.alpha = 255
                    canvas.drawBitmap(secBmp, null, destRectF, secondaryBitmapPaint)
                }
            }
        }

        // 3. Primary exact-shape recolored safe arrow(s)
        val priBmp = primaryRecolorBitmap
        if (hasPrimaryPixels && priBmp != null && !priBmp.isRecycled) {
            bitmapPaint.alpha = if (mode == HighlightMode.NEXT_MOVE || mode == HighlightMode.BEST_UNBLOCKER) {
                (205 + 50 * pulsePhase).roundToInt().coerceIn(200, 255)
            } else {
                255
            }
            canvas.drawBitmap(priBmp, null, destRectF, bitmapPaint)
        } else if (activePrimaryIds.isNotEmpty()) {
            drawFallbackSpineHighlight(canvas, board, result, mapper)
        }

        // 4. Compact mode-specific badges (never cluttering Show All Safe!)
        val (freeIds, _, orderedIds) = extractRoleSets(result)
        val baseColor = settings.activeHighlightColorInt

        when (mode) {
            HighlightMode.SHOW_ALL_SAFE -> Unit

            HighlightMode.NEXT_MOVE -> {
                if (!settings.showStepNumbers) return
                val nextId = orderedIds.firstOrNull() ?: freeIds.firstOrNull() ?: return
                val visual = board.visuals[nextId] ?: return
                val head = mapper.mapPoint(visual.headCenterInBitmap)
                drawCompactBadge(canvas, head.x, head.y, "1", baseColor, emphasized = true)
            }

            HighlightMode.BEST_UNBLOCKER -> {
                val targetId = bestUnblockerId ?: return
                val visual = board.visuals[targetId] ?: return
                val head = mapper.mapPoint(visual.headCenterInBitmap)
                val label = if (bestUnblockerCount > 0) "+$bestUnblockerCount" else "KEY"
                drawPillBadge(canvas, head.x, head.y - dp(12f), label, baseColor)
            }

            HighlightMode.CHAIN_PREVIEW -> {
                val colors = listOf(baseColor, Color.rgb(56, 189, 248), Color.rgb(251, 191, 36))
                chainStepIds.forEachIndexed { idx, id ->
                    val visual = board.visuals[id] ?: return@forEachIndexed
                    val head = mapper.mapPoint(visual.headCenterInBitmap)
                    drawCompactBadge(
                        canvas = canvas,
                        cx = head.x,
                        cy = head.y,
                        label = (idx + 1).toString(),
                        color = colors.getOrElse(idx) { baseColor },
                        emphasized = idx == 0
                    )
                }
            }

            HighlightMode.FULL_SOLUTION -> {
                if (!settings.showStepNumbers) return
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
            HighlightMode.NEXT_MOVE, HighlightMode.BEST_UNBLOCKER ->
                listOfNotNull(orderedIds.firstOrNull() ?: freeIds.firstOrNull())
            HighlightMode.SHOW_ALL_SAFE -> freeIds.toList()
            HighlightMode.CHAIN_PREVIEW -> orderedIds.take(3)
            HighlightMode.FULL_SOLUTION -> orderedIds
        }
        val baseColor = settings.activeHighlightColorInt
        fallbackStrokePaint.color = withAlpha(baseColor, 184)
        fallbackStrokePaint.strokeWidth = (board.estimatedStrokeWidthPx * mapper.scaleX).coerceIn(dp(2.5f), dp(10f))

        for (id in targets) {
            val visual = board.visuals[id] ?: continue
            val poly = mapper.mapPolyline(visual.polylineInBitmap)
            if (poly.size < 2) continue
            tempPath.reset()
            tempPath.moveTo(poly[0].x, poly[0].y)
            for (i in 1 until poly.size) tempPath.lineTo(poly[i].x, poly[i].y)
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
        val radius = if (emphasized) dp(10.5f) else dp(9f)
        badgeBgPaint.color = color
        canvas.drawCircle(cx, cy, radius, badgeBgPaint)
        canvas.drawCircle(cx, cy, radius, badgeBorderPaint)

        badgeTextPaint.textSize = if (label.length >= 3) dp(8f) else if (emphasized) dp(10.5f) else dp(9f)
        val textOffset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
        canvas.drawText(label, cx, cy - textOffset, badgeTextPaint)
    }

    private fun drawPillBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        label: String,
        color: Int
    ) {
        badgeTextPaint.textSize = dp(11f)
        val textW = badgeTextPaint.measureText(label)
        val halfW = (textW * 0.5f + dp(7f)).coerceAtLeast(dp(14f))
        val halfH = dp(10.5f)
        pillRectF.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        badgeBgPaint.color = color
        canvas.drawRoundRect(pillRectF, halfH, halfH, badgeBgPaint)
        canvas.drawRoundRect(pillRectF, halfH, halfH, badgeBorderPaint)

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
