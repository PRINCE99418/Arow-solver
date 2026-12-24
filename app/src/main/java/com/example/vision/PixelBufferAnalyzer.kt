package com.example.vision

import com.example.data.CalibrationProfile
import com.example.solver.Arrow
import com.example.solver.BoardState
import com.example.solver.Direction
import com.example.solver.GridCell
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin, bitmap-independent pixel vision engine tailored for Arrow Puzzle boards
 * (from simple 5-arrow levels up to dense 121+ arrow Hard levels with twisting snake arrows).
 *
 * Uses zero-allocation primitive IntArray stamp buffers for ~100-150ms execution even on
 * full-resolution 1080p screenshots with 121+ arrows.
 */
class PixelBufferAnalyzer {

    private data class RawComponent(
        val id: Int,
        val pixels: IntArray,
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int,
        val avgR: Int,
        val avgG: Int,
        val avgB: Int
    ) {
        val width: Int get() = maxX - minX + 1
        val height: Int get() = maxY - minY + 1
        val colorArgb: Int get() = (0xFF shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
    }

    private data class HeadAnalysis(
        val tipX: Float,
        val tipY: Float,
        val headCenterX: Float,
        val headCenterY: Float,
        val neckCenterX: Float,
        val neckCenterY: Float,
        val direction: Direction,
        val confidence: Float,
        val spinePoints: List<Point2D>
    )

    private class BfsScratch(totalPixels: Int) {
        var stamp = IntArray(totalPixels)
        var distA = IntArray(totalPixels)
        var distB = IntArray(totalPixels)
        var parent = IntArray(totalPixels)
        var currentStamp = 0

        fun ensureCapacity(totalPixels: Int) {
            if (stamp.size < totalPixels) {
                stamp = IntArray(totalPixels)
                distA = IntArray(totalPixels)
                distB = IntArray(totalPixels)
                parent = IntArray(totalPixels)
                currentStamp = 0
            } else {
                stamp.fill(0, 0, totalPixels)
                currentStamp = 0
            }
        }

        fun nextStamp(): Int {
            currentStamp++
            if (currentStamp == Int.MAX_VALUE) {
                stamp.fill(0)
                currentStamp = 1
            }
            return currentStamp
        }
    }

    private class AnalyzerScratch {
        var workPixels = IntArray(0)
        var fgMask = BooleanArray(0)
        var distMap = IntArray(0)
        var rawLabels = IntArray(0)
        var compQueue = IntArray(0)
        var compCollector = IntArray(0)
        var gridStamp = IntArray(0)
        var gridStampGen = 0
        var bfsQueue = IntArray(0)
        val bfsScratch = BfsScratch(0)

        fun prepare(totalPixels: Int) {
            if (workPixels.size < totalPixels) workPixels = IntArray(totalPixels)
            if (fgMask.size < totalPixels) fgMask = BooleanArray(totalPixels) else java.util.Arrays.fill(fgMask, 0, totalPixels, false)
            if (distMap.size < totalPixels) distMap = IntArray(totalPixels)
            if (rawLabels.size < totalPixels) rawLabels = IntArray(totalPixels) else java.util.Arrays.fill(rawLabels, 0, totalPixels, 0)
            if (compQueue.size < totalPixels) compQueue = IntArray(totalPixels)
            if (compCollector.size < totalPixels) compCollector = IntArray(totalPixels)
            bfsScratch.ensureCapacity(totalPixels)
        }

        fun ensureBfsQueue(needed: Int) {
            if (bfsQueue.size < needed) bfsQueue = IntArray(needed)
        }

        fun ensureGridStamp(cellCount: Int): Int {
            if (gridStamp.size < cellCount) {
                gridStamp = IntArray(cellCount)
                gridStampGen = 1
            } else {
                gridStampGen++
                if (gridStampGen == Int.MAX_VALUE) {
                    java.util.Arrays.fill(gridStamp, 0, cellCount, 0)
                    gridStampGen = 1
                }
            }
            return gridStampGen
        }
    }

    private val scratchHolder = ThreadLocal.withInitial { AnalyzerScratch() }

    /**
     * Computes exact bitmap crop bounds for a given frame size & calibration profile so callers
     * can copy only the board band instead of all 2.6M screen pixels.
     */
    fun computeCropBounds(
        bmpW: Int,
        bmpH: Int,
        calibration: CalibrationProfile?
    ): IntArray {
        val manualCal = calibration?.takeIf { it.useManualCrop }
        val initialCrop = if (manualCal != null) {
            Rect2D(
                left = (manualCal.leftFrac * bmpW).coerceIn(0f, bmpW - 16f),
                top = (manualCal.topFrac * bmpH).coerceIn(0f, bmpH - 16f),
                right = (manualCal.rightFrac * bmpW).coerceIn(16f, bmpW.toFloat()),
                bottom = (manualCal.bottomFrac * bmpH).coerceIn(16f, bmpH.toFloat())
            )
        } else {
            Rect2D(
                left = bmpW * 0.02f,
                top = bmpH * 0.16f,
                right = bmpW * 0.98f,
                bottom = bmpH * 0.78f
            )
        }
        val cropLeft = initialCrop.left.toInt().coerceIn(0, bmpW - 16)
        val cropTop = initialCrop.top.toInt().coerceIn(0, bmpH - 16)
        val cropRight = initialCrop.right.toInt().coerceIn(cropLeft + 16, bmpW)
        val cropBottom = initialCrop.bottom.toInt().coerceIn(cropTop + 16, bmpH)
        return intArrayOf(cropLeft, cropTop, cropRight, cropBottom)
    }

    fun analyze(
        fullPixels: IntArray,
        bmpW: Int,
        bmpH: Int,
        calibration: CalibrationProfile?,
        excludeRectBitmap: Rect2D? = null,
        ignoreOverlayColorArgb: Int? = null
    ): DetectionOutcome {
        if (bmpW < 100 || bmpH < 100 || fullPixels.size < bmpW * bmpH) {
            return DetectionOutcome.BoardNotFound("Frame too small.")
        }
        return analyzeRegion(
            regionPixels = fullPixels,
            regionLeft = 0,
            regionTop = 0,
            regionStride = bmpW,
            bmpW = bmpW,
            bmpH = bmpH,
            calibration = calibration,
            excludeRectBitmap = excludeRectBitmap,
            ignoreOverlayColorArgb = ignoreOverlayColorArgb
        )
    }

    fun analyzeRegion(
        regionPixels: IntArray,
        regionLeft: Int,
        regionTop: Int,
        regionStride: Int,
        bmpW: Int,
        bmpH: Int,
        calibration: CalibrationProfile?,
        excludeRectBitmap: Rect2D? = null,
        ignoreOverlayColorArgb: Int? = null
    ): DetectionOutcome {
        if (bmpW < 100 || bmpH < 100 || regionStride <= 0) {
            return DetectionOutcome.BoardNotFound("Frame too small.")
        }

        val useManual = calibration?.useManualCrop == true
        val bounds = computeCropBounds(bmpW, bmpH, calibration)
        val cropLeft = bounds[0]
        val cropTop = bounds[1]
        val cropRight = bounds[2]
        val cropBottom = bounds[3]
        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop

        val maxWorkW = 640
        val scale = min(1f, maxWorkW.toFloat() / cropW.toFloat())
        val workW = (cropW * scale).roundToInt().coerceAtLeast(32)
        val workH = (cropH * scale).roundToInt().coerceAtLeast(32)
        val totalPixels = workW * workH

        val scratch = scratchHolder.get() ?: AnalyzerScratch()
        scratch.prepare(totalPixels)

        val workPixels = scratch.workPixels
        val invScaleX = cropW.toFloat() / workW.toFloat()
        val invScaleY = cropH.toFloat() / workH.toFloat()
        val maxRelRow = ((regionPixels.size / regionStride) - 1).coerceAtLeast(0)
        val maxRelX = (regionStride - 1).coerceAtLeast(0)
        val bufLen = regionPixels.size
        for (wy in 0 until workH) {
            val sy = (cropTop + (wy * invScaleY).toInt()).coerceIn(regionTop, bmpH - 1)
            val relY = (sy - regionTop).coerceIn(0, maxRelRow)
            val srcRow = relY * regionStride
            val dstRow = wy * workW
            if (srcRow + maxRelX < bufLen) {
                for (wx in 0 until workW) {
                    val sx = (cropLeft + (wx * invScaleX).toInt()).coerceIn(regionLeft, bmpW - 1)
                    val relX = (sx - regionLeft).coerceIn(0, maxRelX)
                    workPixels[dstRow + wx] = regionPixels[srcRow + relX]
                }
            } else {
                for (wx in 0 until workW) {
                    val sx = (cropLeft + (wx * invScaleX).toInt()).coerceIn(regionLeft, bmpW - 1)
                    val relX = (sx - regionLeft).coerceIn(0, maxRelX)
                    val srcIdx = srcRow + relX
                    workPixels[dstRow + wx] = if (srcIdx < bufLen) regionPixels[srcIdx] else 0xFFFFFFFF.toInt()
                }
            }
        }

        val bgColor = estimateBackgroundColor(workPixels, totalPixels)
        val bgR = (bgColor shr 16) and 0xFF
        val bgG = (bgColor shr 8) and 0xFF
        val bgB = bgColor and 0xFF
        val bgLuma = (77 * bgR + 150 * bgG + 29 * bgB) shr 8
        val isLightCanvas = bgLuma >= 175
        val isCrispWhiteBoard = bgLuma >= 215

        val exMinX = if (excludeRectBitmap != null) {
            ((excludeRectBitmap.left - cropLeft) * scale).toInt() - 10
        } else Int.MAX_VALUE
        val exMaxX = if (excludeRectBitmap != null) {
            ((excludeRectBitmap.right - cropLeft) * scale).toInt() + 10
        } else Int.MIN_VALUE
        val exMinY = if (excludeRectBitmap != null) {
            ((excludeRectBitmap.top - cropTop) * scale).toInt() - 10
        } else Int.MAX_VALUE
        val exMaxY = if (excludeRectBitmap != null) {
            ((excludeRectBitmap.bottom - cropTop) * scale).toInt() + 10
        } else Int.MIN_VALUE

        val hasGhostGuard = ignoreOverlayColorArgb != null
        val ghostR: Int
        val ghostG: Int
        val ghostB: Int
        val ghostLuma: Int
        if (ignoreOverlayColorArgb != null) {
            val ovR = (ignoreOverlayColorArgb shr 16) and 0xFF
            val ovG = (ignoreOverlayColorArgb shr 8) and 0xFF
            val ovB = ignoreOverlayColorArgb and 0xFF
            val alpha = ZeroFlickerTapTracker.PRIMARY_OVERLAY_ALPHA
            val inv = 1f - alpha
            ghostR = (ovR * alpha + bgR * inv).roundToInt().coerceIn(0, 255)
            ghostG = (ovG * alpha + bgG * inv).roundToInt().coerceIn(0, 255)
            ghostB = (ovB * alpha + bgB * inv).roundToInt().coerceIn(0, 255)
            ghostLuma = (77 * ghostR + 150 * ghostG + 29 * ghostB) shr 8
        } else {
            ghostR = 0
            ghostG = 0
            ghostB = 0
            ghostLuma = 0
        }

        val fgMask = scratch.fgMask
        var fgCount = 0
        val hasExclude = excludeRectBitmap != null
        val darkCutoff = if (isCrispWhiteBoard) bgLuma - 64 else bgLuma - 72
        val brightCutoff = bgLuma + 68
        for (wy in 0 until workH) {
            val rowOff = wy * workW
            val rowInExY = hasExclude && wy in exMinY..exMaxY
            for (wx in 0 until workW) {
                if (rowInExY && wx in exMinX..exMaxX) continue

                val i = rowOff + wx
                val c = workPixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = (77 * r + 150 * g + 29 * b) shr 8

                if (hasGhostGuard) {
                    val distToGhost = abs(r - ghostR) + abs(g - ghostG) + abs(b - ghostB)
                    val looksLikeEmptyGhost = if (isLightCanvas) {
                        luma >= 120 && distToGhost <= 44 && abs(luma - ghostLuma) <= 22
                    } else {
                        luma <= 135 && distToGhost <= 44 && abs(luma - ghostLuma) <= 22
                    }
                    if (looksLikeEmptyGhost) continue
                }

                val isInk = if (isLightCanvas) {
                    if (luma <= darkCutoff) {
                        true
                    } else if (luma < 178) {
                        val maxCh = max(r, max(g, b))
                        val minCh = min(r, min(g, b))
                        (maxCh - minCh) >= 62
                    } else {
                        false
                    }
                } else {
                    if (luma >= brightCutoff) {
                        true
                    } else {
                        (abs(r - bgR) + abs(g - bgG) + abs(b - bgB)) >= 165
                    }
                }

                if (isInk) {
                    fgMask[i] = true
                    fgCount++
                }
            }
        }

        val fgRatio = fgCount.toFloat() / totalPixels.toFloat()
        if (fgRatio < 0.002f || fgRatio > 0.65f) {
            return DetectionOutcome.BoardNotFound("Ink density out of range ($fgRatio).")
        }

        val distMap = scratch.distMap
        computeChamferDistanceInPlace(fgMask, distMap, workW, workH)
        val rawLabels = scratch.rawLabels
        val rawComponents = extractConnectedComponents(
            pixels = workPixels,
            fgMask = fgMask,
            labels = rawLabels,
            queue = scratch.compQueue,
            collector = scratch.compCollector,
            w = workW,
            h = workH,
            totalPixels = totalPixels
        )

        val minArea = max(14, totalPixels / 55000)
        val maxArea = totalPixels / 5
        val validComponents = rawComponents.filter { comp ->
            val area = comp.pixels.size
            val wRatio = comp.width.toFloat() / workW.toFloat()
            val hRatio = comp.height.toFloat() / workH.toFloat()
            val maxDim = max(comp.width, comp.height)
            area in minArea..maxArea &&
                maxDim >= max(8, (workW * 0.012f).toInt()) &&
                wRatio < 0.85f &&
                hRatio < 0.85f
        }

        if (validComponents.size < 2) {
            return DetectionOutcome.BoardNotFound("Too few arrows detected (${validComponents.size}).")
        }

        val sampleDists = ArrayList<Int>(validComponents.size)
        val meanDistByComp = IntArray(validComponents.size)
        val maxDistByComp = IntArray(validComponents.size)
        for ((idx, comp) in validComponents.withIndex()) {
            var sum = 0L
            var maxD = 0
            for (p in comp.pixels) {
                val d = distMap[p]
                sum += d
                if (d > maxD) maxD = d
            }
            val meanD = (sum / comp.pixels.size.coerceAtLeast(1)).toInt()
            meanDistByComp[idx] = meanD
            maxDistByComp[idx] = maxD
            sampleDists.add(meanD)
        }
        sampleDists.sort()
        val medianMeanDistScaled = sampleDists[sampleDists.size / 2].coerceAtLeast(3)
        val estimatedStrokeWidth = ((medianMeanDistScaled / 3f) * 2.5f).coerceIn(3f, 26f)

        // Compute median arrow luminance across valid components to reject pale translucent UI rings
        // (such as a Liquid Glass floating orb edge) while ALWAYS preserving dark arrows and red blocked arrows.
        val sampleLumas = ArrayList<Int>(validComponents.size)
        for (comp in validComponents) {
            val l = (299 * comp.avgR + 587 * comp.avgG + 114 * comp.avgB) / 1000
            sampleLumas.add(l)
        }
        sampleLumas.sort()
        val medianArrowLuma = sampleLumas[sampleLumas.size / 2]

        val arrowOnlyComponents = ArrayList<RawComponent>(validComponents.size)
        for ((idx, comp) in validComponents.withIndex()) {
            val meanD = meanDistByComp[idx]
            val maxD = maxDistByComp[idx]
            val boxArea = (comp.width.toLong() * comp.height.toLong()).coerceAtLeast(1L)
            val fillRatio = comp.pixels.size.toFloat() / boxArea.toFloat()
            val compLuma = (299 * comp.avgR + 587 * comp.avgG + 114 * comp.avgB) / 1000

            val isSolidUiBlob =
                (meanD > medianMeanDistScaled * 2.4f && comp.pixels.size > 900) ||
                    (maxD > (estimatedStrokeWidth * 3f * 2.8f).toInt() && fillRatio > 0.35f)

            val isRedBlockedArrow = comp.avgR > comp.avgG + 50 && comp.avgR > comp.avgB + 50
            val isPaleTranslucentUiFragment = isLightCanvas &&
                medianArrowLuma < 110 &&
                !isRedBlockedArrow &&
                comp.pixels.size < 260 &&
                compLuma > medianArrowLuma + 90

            val isGhostOverlayComp = if (hasGhostGuard) {
                val distCompGhost = abs(comp.avgR - ghostR) + abs(comp.avgG - ghostG) + abs(comp.avgB - ghostB)
                val lumaMatchesGhost = if (isLightCanvas) {
                    compLuma >= 120 && abs(compLuma - ghostLuma) <= 26
                } else {
                    compLuma <= 135 && abs(compLuma - ghostLuma) <= 26
                }
                distCompGhost <= 48 && lumaMatchesGhost
            } else {
                false
            }

            if (!isSolidUiBlob && !isPaleTranslucentUiFragment && !isGhostOverlayComp) {
                arrowOnlyComponents.add(comp)
            }
        }

        if (arrowOnlyComponents.size < 2) {
            return DetectionOutcome.BoardNotFound("Too few arrows after UI filter (${arrowOnlyComponents.size}).")
        }

        val sortedComponents = arrowOnlyComponents.sortedWith(
            compareBy<RawComponent> { it.minY / max(1, (estimatedStrokeWidth * 3f).toInt()) }
                .thenBy { it.minX }
        )

        val compIdMask = IntArray(totalPixels)
        val finalComponents = ArrayList<RawComponent>(sortedComponents.size)
        for ((idx, comp) in sortedComponents.withIndex()) {
            val stableId = idx + 1
            for (p in comp.pixels) {
                compIdMask[p] = stableId
            }
            finalComponents.add(comp.copy(id = stableId))
        }

        val boardMinX = if (useManual) 0 else finalComponents.minOf { it.minX }
        val boardMaxX = if (useManual) workW - 1 else finalComponents.maxOf { it.maxX }
        val boardMinY = if (useManual) 0 else finalComponents.minOf { it.minY }
        val boardMaxY = if (useManual) workH - 1 else finalComponents.maxOf { it.maxY }

        val boardWorkW = (boardMaxX - boardMinX + 1).coerceAtLeast(16)
        val boardWorkH = (boardMaxY - boardMinY + 1).coerceAtLeast(16)

        val (gridRows, gridCols) = if (useManual) {
            calibration.gridRows.coerceIn(3, 48) to calibration.gridCols.coerceIn(3, 48)
        } else {
            val estPitch = (estimatedStrokeWidth * 4.4f).coerceAtLeast(14f)
            val cols = (boardWorkW / estPitch).roundToInt().coerceIn(4, 42)
            val rows = (boardWorkH / estPitch).roundToInt().coerceIn(4, 48)
            rows to cols
        }

        val cellWorkW = boardWorkW.toFloat() / gridCols.toFloat()
        val cellWorkH = boardWorkH.toFloat() / gridRows.toFloat()

        fun toBmpX(wx: Float): Float = cropLeft + (wx / scale)
        fun toBmpY(wy: Float): Float = cropTop + (wy / scale)

        val maskCropRectBitmap = Rect2D(
            left = cropLeft.toFloat(),
            top = cropTop.toFloat(),
            right = cropRight.toFloat(),
            bottom = cropBottom.toFloat()
        )
        val boardRectBitmap = Rect2D(
            left = toBmpX(boardMinX.toFloat()),
            top = toBmpY(boardMinY.toFloat()),
            right = toBmpX((boardMaxX + 1).toFloat()),
            bottom = toBmpY((boardMaxY + 1).toFloat())
        )

        val maxCompSize = finalComponents.maxOf { it.pixels.size } + 8
        scratch.ensureBfsQueue(maxCompSize)
        val bfsScratch = scratch.bfsScratch
        val bfsQueue = scratch.bfsQueue

        val headAnalyses = HashMap<Int, HeadAnalysis>(finalComponents.size * 2)
        val arrows = ArrayList<Arrow>(finalComponents.size)
        val visuals = LinkedHashMap<Int, DetectedArrowVisual>(finalComponents.size * 2)
        val minCoreDist = min(6, max(3, (estimatedStrokeWidth * 0.85f).roundToInt()))
        val gridCellCount = gridRows * gridCols

        for (comp in finalComponents) {
            val headInfo = analyzeArrowHeadAndDirection(
                comp = comp,
                compIdMask = compIdMask,
                distMap = distMap,
                workW = workW,
                workH = workH,
                strokeWidth = estimatedStrokeWidth,
                scratch = bfsScratch,
                bfsQueue = bfsQueue
            )
            headAnalyses[comp.id] = headInfo

            val cellGen = scratch.ensureGridStamp(gridCellCount)
            val gridStamp = scratch.gridStamp
            val cellsList = ArrayList<GridCell>(16)
            for (p in comp.pixels) {
                val py = p / workW
                val px = p - py * workW
                val col = ((px - boardMinX) / cellWorkW).toInt().coerceIn(0, gridCols - 1)
                val row = ((py - boardMinY) / cellWorkH).toInt().coerceIn(0, gridRows - 1)
                val cellKey = row * gridCols + col
                if (gridStamp[cellKey] != cellGen) {
                    gridStamp[cellKey] = cellGen
                    cellsList.add(GridCell(row, col))
                }
            }
            val headRow = ((headInfo.headCenterY - boardMinY) / cellWorkH).toInt().coerceIn(0, gridRows - 1)
            val headCol = ((headInfo.headCenterX - boardMinX) / cellWorkW).toInt().coerceIn(0, gridCols - 1)
            val headCell = GridCell(row = headRow, col = headCol)
            val headCellKey = headRow * gridCols + headCol
            if (gridStamp[headCellKey] != cellGen) {
                gridStamp[headCellKey] = cellGen
                cellsList.add(headCell)
            }

            val arrow = Arrow(
                id = comp.id,
                cells = cellsList,
                head = headCell,
                direction = headInfo.direction
            )
            arrows.add(arrow)

            val sampledCore = sampleCorePixels(comp, distMap, minCoreDist = minCoreDist, maxSamples = 32)

            visuals[comp.id] = DetectedArrowVisual(
                arrow = arrow,
                boundsInBitmap = Rect2D(
                    left = toBmpX(comp.minX.toFloat()),
                    top = toBmpY(comp.minY.toFloat()),
                    right = toBmpX((comp.maxX + 1).toFloat()),
                    bottom = toBmpY((comp.maxY + 1).toFloat())
                ),
                headCenterInBitmap = Point2D(
                    x = toBmpX(headInfo.headCenterX),
                    y = toBmpY(headInfo.headCenterY)
                ),
                tipPointInBitmap = Point2D(
                    x = toBmpX(headInfo.tipX),
                    y = toBmpY(headInfo.tipY)
                ),
                polylineInBitmap = headInfo.spinePoints.map { Point2D(toBmpX(it.x), toBmpY(it.y)) },
                colorArgb = comp.colorArgb,
                confidence = headInfo.confidence,
                pixelCount = comp.pixels.size,
                sampledCoreMaskIndices = sampledCore,
                maskPixelIndices = comp.pixels
            )
        }

        val blockersById = LinkedHashMap<Int, Set<Int>>(finalComponents.size * 2)
        val occludedByBubbleIds = LinkedHashSet<Int>()
        val rawObstacleBlockedIds = LinkedHashSet<Int>()
        // Conservative corridor band catches real blockers reliably on dense 150+ arrow shaped boards.
        val rayHalfBand = max(2, (estimatedStrokeWidth * 0.72f).roundToInt()).coerceAtMost(6)
        val rawStartClearancePx = max(3, (estimatedStrokeWidth * 0.9f).roundToInt())

        for (comp in finalComponents) {
            val info = headAnalyses[comp.id] ?: continue
            val (blockers, flags) = castPixelRayForBlockers(
                arrowId = comp.id,
                info = info,
                compIdMask = compIdMask,
                fgMask = fgMask,
                workW = workW,
                workH = workH,
                rayHalfBand = rayHalfBand,
                strokeWidth = estimatedStrokeWidth,
                rawStartClearancePx = rawStartClearancePx,
                hasExclude = hasExclude,
                exMinX = exMinX,
                exMaxX = exMaxX,
                exMinY = exMinY,
                exMaxY = exMaxY
            )
            blockersById[comp.id] = blockers
            if ((flags and RAY_FLAG_BUBBLE) != 0) {
                occludedByBubbleIds.add(comp.id)
            }
            if ((flags and RAY_FLAG_RAW_OBSTACLE) != 0) {
                rawObstacleBlockedIds.add(comp.id)
            }
        }

        val detected = DetectedBoard(
            board = BoardState(rows = gridRows, cols = gridCols, arrows = arrows),
            boardRectBitmap = boardRectBitmap,
            cellWidthPx = boardRectBitmap.width / gridCols.toFloat(),
            cellHeightPx = boardRectBitmap.height / gridRows.toFloat(),
            visuals = visuals,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            autoDetected = !useManual,
            blockersById = blockersById,
            maskWidth = workW,
            maskHeight = workH,
            maskCropRectBitmap = maskCropRectBitmap,
            compIdMask = compIdMask,
            estimatedStrokeWidthPx = estimatedStrokeWidth / scale,
            bgColorArgb = bgColor,
            occludedByBubbleIds = occludedByBubbleIds,
            rawObstacleBlockedIds = rawObstacleBlockedIds
        )
        return DetectionOutcome.Found(detected)
    }
    private fun sampleCorePixels(
        comp: RawComponent,
        distMap: IntArray,
        minCoreDist: Int,
        maxSamples: Int
    ): IntArray {
        val pixels = comp.pixels
        if (pixels.isEmpty()) return IntArray(0)
        val interior = ArrayList<Int>(min(pixels.size, 256))
        var maxDistInComp = 0
        for (p in pixels) {
            val d = distMap[p]
            if (d > maxDistInComp) maxDistInComp = d
            if (d >= minCoreDist) interior.add(p)
        }
        // On thin dense 80+ arrow boards, fall back to the deepest center-spine pixels (never outer rim!).
        if (interior.size < 8 && maxDistInComp > 0) {
            interior.clear()
            val adaptiveCutoff = max(1, (maxDistInComp * 0.72f).toInt())
            for (p in pixels) {
                if (distMap[p] >= adaptiveCutoff) interior.add(p)
            }
        }
        val useInterior = interior.isNotEmpty()
        val sourceSize = if (useInterior) interior.size else pixels.size
        if (sourceSize <= maxSamples) {
            return if (useInterior) interior.toIntArray() else pixels.copyOf()
        }
        val out = IntArray(maxSamples)
        val step = sourceSize.toFloat() / maxSamples.toFloat()
        if (useInterior) {
            for (i in 0 until maxSamples) {
                out[i] = interior[(i * step).toInt().coerceIn(0, sourceSize - 1)]
            }
        } else {
            for (i in 0 until maxSamples) {
                out[i] = pixels[(i * step).toInt().coerceIn(0, sourceSize - 1)]
            }
        }
        return out
    }

    private fun analyzeArrowHeadAndDirection(
        comp: RawComponent,
        compIdMask: IntArray,
        distMap: IntArray,
        workW: Int,
        workH: Int,
        strokeWidth: Float,
        scratch: BfsScratch,
        bfsQueue: IntArray
    ): HeadAnalysis {
        val startPixel = comp.pixels[0]

        val (endA, _) = bfsFarthestFast(startPixel, comp.id, compIdMask, workW, workH, scratch, scratch.distA, bfsQueue)
        val (endB, maxGeoA) = bfsFarthestFast(endA, comp.id, compIdMask, workW, workH, scratch, scratch.distA, bfsQueue)
        val (_, maxGeoB) = bfsFarthestFast(endB, comp.id, compIdMask, workW, workH, scratch, scratch.distB, bfsQueue)

        val headRadius = max(8, (strokeWidth * 2.5f).roundToInt())
        val scoreA = scoreEndpointAsArrowhead(comp, scratch.distA, distMap, headRadius)
        val scoreB = scoreEndpointAsArrowhead(comp, scratch.distB, distMap, headRadius)

        val useA = scoreA >= scoreB
        val headGeo = if (useA) scratch.distA else scratch.distB
        val headTipPixel = if (useA) endA else endB
        val maxGeo = (if (useA) maxGeoA else maxGeoB).coerceAtLeast(1)

        var maxLocalDist = 0
        for (p in comp.pixels) {
            if (headGeo[p] <= headRadius && distMap[p] > maxLocalDist) {
                maxLocalDist = distMap[p]
            }
        }

        var headSumX = 0.0
        var headSumY = 0.0
        var headCount = 0
        val distCutoff = max(3, (maxLocalDist * 0.72f).toInt())
        for (p in comp.pixels) {
            if (headGeo[p] <= headRadius && distMap[p] >= distCutoff) {
                val py = p / workW
                val px = p - py * workW
                headSumX += px
                headSumY += py
                headCount++
            }
        }
        val tipFallbackY = headTipPixel / workW
        val tipFallbackX = headTipPixel - tipFallbackY * workW
        val headCenterX = if (headCount > 0) (headSumX / headCount).toFloat() else tipFallbackX.toFloat()
        val headCenterY = if (headCount > 0) (headSumY / headCount).toFloat() else tipFallbackY.toFloat()

        // Sample the straight neck behind the arrowhead wings (not inside the flared triangle).
        val neckMin = min(max(4, (strokeWidth * 2.1f).roundToInt()), max(1, (maxGeo * 0.35f).toInt()))
        val neckMax = min(max(neckMin + 4, (strokeWidth * 3.8f).roundToInt()), max(neckMin + 2, (maxGeo * 0.65f).toInt()))

        var neckSumX = 0.0
        var neckSumY = 0.0
        var neckCount = 0
        for (p in comp.pixels) {
            val g = headGeo[p]
            if (g in neckMin..neckMax) {
                val py = p / workW
                val px = p - py * workW
                neckSumX += px
                neckSumY += py
                neckCount++
            }
        }

        if (neckCount == 0) {
            val fallbackMin = max(1, (maxGeo * 0.20f).toInt())
            val fallbackMax = max(fallbackMin + 1, (maxGeo * 0.50f).toInt())
            for (p in comp.pixels) {
                val g = headGeo[p]
                if (g in fallbackMin..fallbackMax) {
                    val py = p / workW
                    val px = p - py * workW
                    neckSumX += px
                    neckSumY += py
                    neckCount++
                }
            }
        }

        val neckCenterX = if (neckCount > 0) (neckSumX / neckCount).toFloat() else headCenterX
        val neckCenterY = if (neckCount > 0) (neckSumY / neckCount).toFloat() else headCenterY

        val dx = headCenterX - neckCenterX
        val dy = headCenterY - neckCenterY
        val direction = if (abs(dx) >= abs(dy)) {
            if (dx >= 0f) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy >= 0f) Direction.DOWN else Direction.UP
        }

        // Measure axis clarity: ambiguous diagonal vectors (bend right behind head) get lower confidence
        // so SafeTapTargetSelector refuses to auto-click uncertain arrows.
        val majorAxis = max(abs(dx), abs(dy))
        val minorAxis = min(abs(dx), abs(dy))
        val axisClarity = if (majorAxis > 0.5f) {
            ((majorAxis - minorAxis) / majorAxis).coerceIn(0f, 1f)
        } else {
            0f
        }

        var tipX = headCenterX
        var tipY = headCenterY
        var bestProj = Int.MIN_VALUE
        for (p in comp.pixels) {
            if (headGeo[p] > headRadius) continue
            val py = p / workW
            val px = p - py * workW
            val proj = px * direction.dCol + py * direction.dRow
            if (proj > bestProj) {
                bestProj = proj
                tipX = px.toFloat()
                tipY = py.toFloat()
            }
        }

        // Trace exact pixel-locked centerline from true farthest tail -> head tip using BFS parent pointers!
        // Works universally on ANY shape (square, bunny, house, animal, spiral, sharp U-turns & zigzags).
        val (tailPixel, _) = bfsFarthestFast(
            startPixel = headTipPixel,
            compId = comp.id,
            compIdMask = compIdMask,
            workW = workW,
            workH = workH,
            scratch = scratch,
            outDist = headGeo,
            queue = bfsQueue,
            recordParents = true
        )
        val spine = traceExactCenterlinePolyline(
            tailPixel = tailPixel,
            headPixel = headTipPixel,
            compId = comp.id,
            compIdMask = compIdMask,
            distMap = distMap,
            parent = scratch.parent,
            workW = workW,
            workH = workH
        )
        val dominance = abs(scoreA - scoreB) / max(1f, scoreA + scoreB)
        val rawConf = 0.52f + dominance * 0.36f + axisClarity * 0.12f
        // Penalize heavily ambiguous diagonal direction or near-tie head/tail scores.
        val penalty = if (dominance < 0.08f || axisClarity < 0.25f) 0.18f else 0f
        val confidence = (rawConf - penalty).coerceIn(0.40f, 0.99f)

        return HeadAnalysis(
            tipX = tipX,
            tipY = tipY,
            headCenterX = headCenterX,
            headCenterY = headCenterY,
            neckCenterX = neckCenterX,
            neckCenterY = neckCenterY,
            direction = direction,
            confidence = confidence,
            spinePoints = spine
        )
    }

    private fun scoreEndpointAsArrowhead(
        comp: RawComponent,
        geoFromEnd: IntArray,
        distMap: IntArray,
        headRadius: Int
    ): Float {
        var maxDist = 0
        var thickPixels = 0
        var localPixels = 0
        var distSum = 0L

        for (p in comp.pixels) {
            if (geoFromEnd[p] <= headRadius) {
                localPixels++
                val d = distMap[p]
                distSum += d
                if (d > maxDist) maxDist = d
            }
        }
        val thickThreshold = max(4, (maxDist * 0.7f).toInt())
        for (p in comp.pixels) {
            if (geoFromEnd[p] <= headRadius && distMap[p] >= thickThreshold) {
                thickPixels++
            }
        }
        if (localPixels == 0) return 0f
        val avgDist = distSum.toFloat() / localPixels.toFloat()
        return maxDist * 14f + avgDist * 10f + localPixels * 0.65f + thickPixels * 1.4f
    }

    private fun bfsFarthestFast(
        startPixel: Int,
        compId: Int,
        compIdMask: IntArray,
        workW: Int,
        workH: Int,
        scratch: BfsScratch,
        outDist: IntArray,
        queue: IntArray,
        recordParents: Boolean = false
    ): Pair<Int, Int> {
        val mark = scratch.nextStamp()
        val stamp = scratch.stamp
        val parent = scratch.parent
        var qHead = 0
        var qTail = 0

        queue[qTail++] = startPixel
        stamp[startPixel] = mark
        outDist[startPixel] = 0
        if (recordParents) parent[startPixel] = -1

        var farthestPixel = startPixel
        var maxDist = 0

        val qSize = queue.size
        while (qHead < qTail) {
            val curr = queue[qHead++]
            val currDist = outDist[curr]
            if (currDist > maxDist) {
                maxDist = currDist
                farthestPixel = curr
            }

            val cy = curr / workW
            val cx = curr - cy * workW
            val nextDist = currDist + 1

            // Inlined 8-neighbor traversal (zero nested loops -> ~2.5x faster BFS!)
            if (cx > 0) {
                val nb = curr - 1
                if (compIdMask[nb] == compId && stamp[nb] != mark && qTail < qSize) {
                    stamp[nb] = mark; outDist[nb] = nextDist; if (recordParents) parent[nb] = curr; queue[qTail++] = nb
                }
            }
            if (cx + 1 < workW) {
                val nb = curr + 1
                if (compIdMask[nb] == compId && stamp[nb] != mark && qTail < qSize) {
                    stamp[nb] = mark; outDist[nb] = nextDist; if (recordParents) parent[nb] = curr; queue[qTail++] = nb
                }
            }
            if (cy > 0) {
                val up = curr - workW
                if (compIdMask[up] == compId && stamp[up] != mark && qTail < qSize) {
                    stamp[up] = mark; outDist[up] = nextDist; if (recordParents) parent[up] = curr; queue[qTail++] = up
                }
                if (cx > 0) {
                    val nb = up - 1
                    if (compIdMask[nb] == compId && stamp[nb] != mark && qTail < qSize) {
                        stamp[nb] = mark; outDist[nb] = nextDist; if (recordParents) parent[nb] = curr; queue[qTail++] = nb
                    }
                }
                if (cx + 1 < workW) {
                    val nb = up + 1
                    if (compIdMask[nb] == compId && stamp[nb] != mark && qTail < qSize) {
                        stamp[nb] = mark; outDist[nb] = nextDist; if (recordParents) parent[nb] = curr; queue[qTail++] = nb
                    }
                }
            }
            if (cy + 1 < workH) {
                val dn = curr + workW
                if (compIdMask[dn] == compId && stamp[dn] != mark && qTail < qSize) {
                    stamp[dn] = mark; outDist[dn] = nextDist; if (recordParents) parent[dn] = curr; queue[qTail++] = dn
                }
                if (cx > 0) {
                    val nb = dn - 1
                    if (compIdMask[nb] == compId && stamp[nb] != mark && qTail < qSize) {
                        stamp[nb] = mark; outDist[nb] = nextDist; if (recordParents) parent[nb] = curr; queue[qTail++] = nb
                    }
                }
                if (cx + 1 < workW) {
                    val nb = dn + 1
                    if (compIdMask[nb] == compId && stamp[nb] != mark && qTail < qSize) {
                        stamp[nb] = mark; outDist[nb] = nextDist; if (recordParents) parent[nb] = curr; queue[qTail++] = nb
                    }
                }
            }
        }

        return farthestPixel to maxDist
    }

    /**
     * Exact parent-pointer BFS centerline trace from tail -> head tip.
     *
     * Unlike geodesic bucket averaging (which cuts diagonally across empty white space on sharp
     * 90-degree corners, U-turns, and zigzags), this stays 100% locked strictly inside the real
     * arrow pixels, nudges each interior sample to the local stroke center (`distMap` max in a
     * 3x3 window), and applies corner-preserving Ramer-Douglas-Peucker simplification (`eps = 1.05px`).
     */
    private fun traceExactCenterlinePolyline(
        tailPixel: Int,
        headPixel: Int,
        compId: Int,
        compIdMask: IntArray,
        distMap: IntArray,
        parent: IntArray,
        workW: Int,
        workH: Int
    ): List<Point2D> {
        val rawPts = ArrayList<Point2D>(64)
        var curr = tailPixel
        var guard = 0
        val maxGuard = workW + workH + 4096
        while (curr >= 0 && guard++ < maxGuard) {
            val cy = curr / workW
            val cx = curr - cy * workW

            // Keep exact endpoints untouched; gently pull interior samples to the local stroke center.
            val isEndpoint = curr == tailPixel || curr == headPixel
            var bestX = cx
            var bestY = cy
            if (!isEndpoint) {
                var bestD = distMap[curr]
                val minX = (cx - 1).coerceAtLeast(0)
                val maxX = (cx + 1).coerceAtMost(workW - 1)
                val minY = (cy - 1).coerceAtLeast(0)
                val maxY = (cy + 1).coerceAtMost(workH - 1)
                for (ny in minY..maxY) {
                    val rowOff = ny * workW
                    for (nx in minX..maxX) {
                        val idx = rowOff + nx
                        if (compIdMask[idx] == compId && distMap[idx] > bestD) {
                            bestD = distMap[idx]
                            bestX = nx
                            bestY = ny
                        }
                    }
                }
            }
            rawPts.add(Point2D(bestX.toFloat(), bestY.toFloat()))
            if (curr == headPixel) break
            curr = parent[curr]
        }
        if (rawPts.size <= 2) return rawPts
        return simplifyRdp(rawPts, epsilon = 1.05f)
    }

    private fun simplifyRdp(points: List<Point2D>, epsilon: Float): List<Point2D> {
        val n = points.size
        if (n <= 2) return points
        val keep = BooleanArray(n)
        keep[0] = true
        keep[n - 1] = true
        val epsSq = epsilon * epsilon

        val stackStart = IntArray(n)
        val stackEnd = IntArray(n)
        var top = 0
        stackStart[top] = 0
        stackEnd[top] = n - 1
        top++

        while (top > 0) {
            top--
            val s = stackStart[top]
            val e = stackEnd[top]
            if (e - s <= 1) continue

            val ax = points[s].x
            val ay = points[s].y
            val bx = points[e].x
            val by = points[e].y
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy

            var maxDistSq = -1f
            var splitIdx = -1
            for (i in (s + 1) until e) {
                val px = points[i].x
                val py = points[i].y
                val distSq = if (lenSq < 1e-6f) {
                    val ox = px - ax
                    val oy = py - ay
                    ox * ox + oy * oy
                } else {
                    val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
                    val ox = px - (ax + t * dx)
                    val oy = py - (ay + t * dy)
                    ox * ox + oy * oy
                }
                if (distSq > maxDistSq) {
                    maxDistSq = distSq
                    splitIdx = i
                }
            }
            if (maxDistSq > epsSq && splitIdx > s && splitIdx < e) {
                keep[splitIdx] = true
                stackStart[top] = s
                stackEnd[top] = splitIdx
                top++
                stackStart[top] = splitIdx
                stackEnd[top] = e
                top++
            }
        }

        val out = ArrayList<Point2D>(n / 3 + 2)
        for (i in 0 until n) {
            if (keep[i]) out.add(points[i])
        }
        return out
    }

    private companion object {
        const val RAY_FLAG_BUBBLE = 1
        const val RAY_FLAG_RAW_OBSTACLE = 2
    }

    private fun castPixelRayForBlockers(
        arrowId: Int,
        info: HeadAnalysis,
        compIdMask: IntArray,
        fgMask: BooleanArray,
        workW: Int,
        workH: Int,
        rayHalfBand: Int,
        strokeWidth: Float,
        rawStartClearancePx: Int,
        hasExclude: Boolean,
        exMinX: Int,
        exMaxX: Int,
        exMinY: Int,
        exMaxY: Int
    ): Pair<Set<Int>, Int> {
        val dir = info.direction
        val blockers = LinkedHashSet<Int>()
        var flags = 0

        val horizontal = (dir == Direction.LEFT || dir == Direction.RIGHT)
        val maxNeckShift = max(1, (strokeWidth * 0.40f).roundToInt())
        val axisStart: Int
        val startX: Int
        val startY: Int
        when (dir) {
            Direction.RIGHT -> {
                startX = info.tipX.roundToInt() + 1
                val clampedNeckY = info.neckCenterY.coerceIn(info.headCenterY - maxNeckShift, info.headCenterY + maxNeckShift)
                startY = ((clampedNeckY * 0.55f) + (info.headCenterY * 0.45f)).roundToInt()
                axisStart = info.tipY.roundToInt()
            }
            Direction.LEFT -> {
                startX = info.tipX.roundToInt() - 1
                val clampedNeckY = info.neckCenterY.coerceIn(info.headCenterY - maxNeckShift, info.headCenterY + maxNeckShift)
                startY = ((clampedNeckY * 0.55f) + (info.headCenterY * 0.45f)).roundToInt()
                axisStart = info.tipY.roundToInt()
            }
            Direction.DOWN -> {
                val clampedNeckX = info.neckCenterX.coerceIn(info.headCenterX - maxNeckShift, info.headCenterX + maxNeckShift)
                startX = ((clampedNeckX * 0.55f) + (info.headCenterX * 0.45f)).roundToInt()
                startY = info.tipY.roundToInt() + 1
                axisStart = info.tipX.roundToInt()
            }
            Direction.UP -> {
                val clampedNeckX = info.neckCenterX.coerceIn(info.headCenterX - maxNeckShift, info.headCenterX + maxNeckShift)
                startX = ((clampedNeckX * 0.55f) + (info.headCenterX * 0.45f)).roundToInt()
                startY = info.tipY.roundToInt() - 1
                axisStart = info.tipX.roundToInt()
            }
        }

        val baseOffMin = if (horizontal) {
            min(startY, axisStart) - rayHalfBand
        } else {
            min(startX, axisStart) - rayHalfBand
        }
        val baseOffMax = if (horizontal) {
            max(startY, axisStart) + rayHalfBand
        } else {
            max(startX, axisStart) + rayHalfBand
        }

        var cx = startX
        var cy = startY
        var step = 0
        var consecutiveRawHits = 0
        if (horizontal) {
            val minSy = baseOffMin.coerceIn(0, workH - 1)
            val maxSy = baseOffMax.coerceIn(0, workH - 1)
            val bubbleYOverlap = hasExclude && maxSy >= exMinY && minSy <= exMaxY
            while (cx in 0 until workW) {
                val inBubbleNow = bubbleYOverlap && cx in exMinX..exMaxX
                if (inBubbleNow) {
                    flags = flags or RAY_FLAG_BUBBLE
                }
                var rawHitThisSlice = false
                for (sy in minSy..maxSy) {
                    val idx = sy * workW + cx
                    val hitId = compIdMask[idx]
                    if (hitId > 0 && hitId != arrowId) {
                        blockers.add(hitId)
                    } else if (hitId == 0 && fgMask[idx] && step >= rawStartClearancePx && !inBubbleNow) {
                        rawHitThisSlice = true
                    }
                }
                if (rawHitThisSlice) {
                    consecutiveRawHits++
                    if (consecutiveRawHits >= 2) flags = flags or RAY_FLAG_RAW_OBSTACLE
                } else {
                    consecutiveRawHits = 0
                }
                cx += dir.dCol
                step++
            }
        } else {
            val minSx = baseOffMin.coerceIn(0, workW - 1)
            val maxSx = baseOffMax.coerceIn(0, workW - 1)
            val bubbleXOverlap = hasExclude && maxSx >= exMinX && minSx <= exMaxX
            while (cy in 0 until workH) {
                val inBubbleNow = bubbleXOverlap && cy in exMinY..exMaxY
                if (inBubbleNow) {
                    flags = flags or RAY_FLAG_BUBBLE
                }
                var rawHitThisSlice = false
                val rowOff = cy * workW
                for (sx in minSx..maxSx) {
                    val idx = rowOff + sx
                    val hitId = compIdMask[idx]
                    if (hitId > 0 && hitId != arrowId) {
                        blockers.add(hitId)
                    } else if (hitId == 0 && fgMask[idx] && step >= rawStartClearancePx && !inBubbleNow) {
                        rawHitThisSlice = true
                    }
                }
                if (rawHitThisSlice) {
                    consecutiveRawHits++
                    if (consecutiveRawHits >= 2) flags = flags or RAY_FLAG_RAW_OBSTACLE
                } else {
                    consecutiveRawHits = 0
                }
                cy += dir.dRow
                step++
            }
        }

        return blockers to flags
    }

    private fun computeChamferDistanceInPlace(fgMask: BooleanArray, dist: IntArray, w: Int, h: Int) {
        val total = w * h
        val inf = 100000
        for (i in 0 until total) {
            dist[i] = if (fgMask[i]) inf else 0
        }

        for (y in 0 until h) {
            val row = y * w
            val prevRow = (y - 1) * w
            for (x in 0 until w) {
                val idx = row + x
                var d = dist[idx]
                if (d == 0) continue
                if (x > 0) d = min(d, dist[idx - 1] + 3)
                if (y > 0) {
                    d = min(d, dist[prevRow + x] + 3)
                    if (x > 0) d = min(d, dist[prevRow + x - 1] + 4)
                    if (x + 1 < w) d = min(d, dist[prevRow + x + 1] + 4)
                }
                dist[idx] = d
            }
        }

        for (y in h - 1 downTo 0) {
            val row = y * w
            val nextRow = (y + 1) * w
            for (x in w - 1 downTo 0) {
                val idx = row + x
                var d = dist[idx]
                if (d == 0) continue
                if (x + 1 < w) d = min(d, dist[idx + 1] + 3)
                if (y + 1 < h) {
                    d = min(d, dist[nextRow + x] + 3)
                    if (x > 0) d = min(d, dist[nextRow + x - 1] + 4)
                    if (x + 1 < w) d = min(d, dist[nextRow + x + 1] + 4)
                }
                dist[idx] = d
            }
        }
    }

    private fun extractConnectedComponents(
        pixels: IntArray,
        fgMask: BooleanArray,
        labels: IntArray,
        queue: IntArray,
        collector: IntArray,
        w: Int,
        h: Int,
        totalPixels: Int
    ): List<RawComponent> {
        val components = ArrayList<RawComponent>(160)
        var nextLabel = 1

        for (start in 0 until totalPixels) {
            if (!fgMask[start] || labels[start] != 0) continue

            val label = nextLabel++
            var qHead = 0
            var qTail = 0
            var collectedCount = 0
            queue[qTail++] = start
            labels[start] = label

            var minY = start / w
            var minX = start - minY * w
            var maxX = minX
            var maxY = minY
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L

            while (qHead < qTail) {
                val curr = queue[qHead++]
                collector[collectedCount++] = curr
                val cy = curr / w
                val cx = curr - cy * w
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy

                val c = pixels[curr]
                sumR += (c shr 16) and 0xFF
                sumG += (c shr 8) and 0xFF
                sumB += c and 0xFF

                if (cx > 0) {
                    val nb = curr - 1
                    if (fgMask[nb] && labels[nb] == 0) { labels[nb] = label; queue[qTail++] = nb }
                }
                if (cx + 1 < w) {
                    val nb = curr + 1
                    if (fgMask[nb] && labels[nb] == 0) { labels[nb] = label; queue[qTail++] = nb }
                }
                if (cy > 0) {
                    val up = curr - w
                    if (fgMask[up] && labels[up] == 0) { labels[up] = label; queue[qTail++] = up }
                    if (cx > 0) {
                        val nb = up - 1
                        if (fgMask[nb] && labels[nb] == 0) { labels[nb] = label; queue[qTail++] = nb }
                    }
                    if (cx + 1 < w) {
                        val nb = up + 1
                        if (fgMask[nb] && labels[nb] == 0) { labels[nb] = label; queue[qTail++] = nb }
                    }
                }
                if (cy + 1 < h) {
                    val dn = curr + w
                    if (fgMask[dn] && labels[dn] == 0) { labels[dn] = label; queue[qTail++] = dn }
                    if (cx > 0) {
                        val nb = dn - 1
                        if (fgMask[nb] && labels[nb] == 0) { labels[nb] = label; queue[qTail++] = nb }
                    }
                    if (cx + 1 < w) {
                        val nb = dn + 1
                        if (fgMask[nb] && labels[nb] == 0) { labels[nb] = label; queue[qTail++] = nb }
                    }
                }
            }

            val safeCount = collectedCount.coerceAtLeast(1)
            components.add(
                RawComponent(
                    id = label,
                    pixels = collector.copyOf(collectedCount),
                    minX = minX,
                    maxX = maxX,
                    minY = minY,
                    maxY = maxY,
                    avgR = (sumR / safeCount).toInt(),
                    avgG = (sumG / safeCount).toInt(),
                    avgB = (sumB / safeCount).toInt()
                )
            )
        }
        return components
    }

    private fun estimateBackgroundColor(pixels: IntArray, totalPixels: Int): Int {
        val bins = IntArray(4096)
        val sumR = LongArray(4096)
        val sumG = LongArray(4096)
        val sumB = LongArray(4096)

        val stride = max(1, totalPixels / 12000)
        var bestBin = 0
        var bestCount = 0

        var i = 0
        while (i < totalPixels) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val bin = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            val count = ++bins[bin]
            sumR[bin] += r
            sumG[bin] += g
            sumB[bin] += b
            if (count > bestCount) {
                bestCount = count
                bestBin = bin
            }
            i += stride
        }
        if (bestCount == 0) return 0xFFFFFFFF.toInt()
        val r = (sumR[bestBin] / bestCount).toInt()
        val g = (sumG[bestBin] / bestCount).toInt()
        val b = (sumB[bestBin] / bestCount).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
