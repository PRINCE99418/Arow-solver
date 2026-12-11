package com.example.vision

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.CalibrationProfile
import com.example.solver.Arrow
import com.example.solver.BoardState
import com.example.solver.Direction
import com.example.solver.GridCell
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin on-device vision pipeline for Arrow Puzzle boards.
 * Works completely offline with zero native SDK bloat.
 *
 * Pipeline:
 * 1. Extract play-area crop (either manual CalibrationProfile or automatic HUD-trimmed detection).
 * 2. Downsample crop for fast (~15-30ms) foreground/background separation against dominant canvas color.
 * 3. Run color-aware 4-connected component extraction to isolate individual straight & snake arrows.
 * 4. Estimate grid dimensions (or apply calibrated rows x cols).
 * 5. Map each arrow component to ordered GridCells, identify the arrowhead endpoint via tip width/flare
 *    and quadrant asymmetry analysis, and determine cardinal exit Direction.
 */
class BoardVisionDetector {

    private data class Component(
        val pixels: IntArray, // encoded as y * w + x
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
        val colorArgb: Int get() = Color.rgb(avgR, avgG, avgB)
    }

    fun detect(bitmap: Bitmap, calibration: CalibrationProfile?): DetectionOutcome {
        val bmpW = bitmap.width
        val bmpH = bitmap.height
        if (bmpW < 100 || bmpH < 100) {
            return DetectionOutcome.BoardNotFound("Frame too small.")
        }

        // 1. Determine initial region of interest in original bitmap coordinates.
        val useManual = calibration?.useManualCrop == true
        val initialCrop = if (useManual && calibration != null) {
            Rect2D(
                left = (calibration.leftFrac * bmpW).coerceIn(0f, bmpW - 10f),
                top = (calibration.topFrac * bmpH).coerceIn(0f, bmpH - 10f),
                right = (calibration.rightFrac * bmpW).coerceIn(10f, bmpW.toFloat()),
                bottom = (calibration.bottomFrac * bmpH).coerceIn(10f, bmpH.toFloat())
            )
        } else {
            // Default search window skips top HUD (status bar + hearts/level) and bottom HUD buttons.
            Rect2D(
                left = bmpW * 0.04f,
                top = bmpH * 0.16f,
                right = bmpW * 0.96f,
                bottom = bmpH * 0.84f
            )
        }

        val cropW = (initialCrop.right - initialCrop.left).toInt().coerceAtLeast(32)
        val cropH = (initialCrop.bottom - initialCrop.top).toInt().coerceAtLeast(32)

        // 2. Downsample working buffer to ~360px max width for fast, deterministic CPU analysis.
        val maxWorkDim = 360
        val scale = min(1f, maxWorkDim.toFloat() / max(cropW, cropH).toFloat())
        val workW = (cropW * scale).roundToInt().coerceAtLeast(32)
        val workH = (cropH * scale).roundToInt().coerceAtLeast(32)

        val workPixels = sampleCropScaled(
            bitmap = bitmap,
            cropLeft = initialCrop.left.toInt(),
            cropTop = initialCrop.top.toInt(),
            cropW = cropW,
            cropH = cropH,
            workW = workW,
            workH = workH
        )

        // 3. Estimate dominant canvas background color using coarse 3D RGB histogram.
        val bgColor = estimateBackgroundColor(workPixels)
        val bgR = Color.red(bgColor)
        val bgG = Color.green(bgColor)
        val bgB = Color.blue(bgColor)

        // Build foreground mask: pixels sufficiently distinct from background.
        val fgMask = BooleanArray(workW * workH)
        var fgCount = 0
        val colorDistThreshold = 42
        for (i in workPixels.indices) {
            val c = workPixels[i]
            val dr = abs(Color.red(c) - bgR)
            val dg = abs(Color.green(c) - bgG)
            val db = abs(Color.blue(c) - bgB)
            val dist = dr + dg + db
            if (dist > colorDistThreshold * 2) {
                fgMask[i] = true
                fgCount++
            }
        }

        val fgRatio = fgCount.toFloat() / (workW * workH).toFloat()
        if (fgRatio < 0.008f || fgRatio > 0.72f) {
            return DetectionOutcome.BoardNotFound("Foreground density outside puzzle range ($fgRatio).")
        }

        // 4. Extract connected components (color-aware so touching different-colored arrows separate).
        val rawComponents = extractComponents(workPixels, fgMask, workW, workH)
        val minArea = max(12, (workW * workH) / 2800)
        val maxArea = (workW * workH) / 4

        val arrowComponents = rawComponents.filter { comp ->
            val area = comp.pixels.size
            val boxRatio = comp.width.toFloat() / workW.toFloat()
            val heightRatio = comp.height.toFloat() / workH.toFloat()
            area in minArea..maxArea && boxRatio < 0.88f && heightRatio < 0.88f
        }

        if (arrowComponents.size < 2) {
            return DetectionOutcome.BoardNotFound("Too few arrow-like components found (${arrowComponents.size}).")
        }

        // 5. Refine board bounding box around valid arrow components (unless manual crop locked).
        val boardMinX: Int
        val boardMaxX: Int
        val boardMinY: Int
        val boardMaxY: Int

        if (useManual) {
            boardMinX = 0
            boardMaxX = workW - 1
            boardMinY = 0
            boardMaxY = workH - 1
        } else {
            val tightMinX = arrowComponents.minOf { it.minX }
            val tightMaxX = arrowComponents.maxOf { it.maxX }
            val tightMinY = arrowComponents.minOf { it.minY }
            val tightMaxY = arrowComponents.maxOf { it.maxY }
            val padX = ((tightMaxX - tightMinX) * 0.03f).roundToInt()
            val padY = ((tightMaxY - tightMinY) * 0.03f).roundToInt()
            boardMinX = (tightMinX - padX).coerceAtLeast(0)
            boardMaxX = (tightMaxX + padX).coerceAtMost(workW - 1)
            boardMinY = (tightMinY - padY).coerceAtLeast(0)
            boardMaxY = (tightMaxY + padY).coerceAtMost(workH - 1)
        }

        val boardWorkW = (boardMaxX - boardMinX + 1).coerceAtLeast(16)
        val boardWorkH = (boardMaxY - boardMinY + 1).coerceAtLeast(16)

        // 6. Determine grid rows & columns.
        val (gridRows, gridCols) = if (useManual && calibration != null) {
            calibration.gridRows.coerceIn(3, 14) to calibration.gridCols.coerceIn(3, 14)
        } else {
            estimateGridDimensions(
                components = arrowComponents,
                boardWorkW = boardWorkW,
                boardWorkH = boardWorkH,
                fallbackRows = calibration?.gridRows ?: 7,
                fallbackCols = calibration?.gridCols ?: 7
            )
        }

        val cellWorkW = boardWorkW.toFloat() / gridCols.toFloat()
        val cellWorkH = boardWorkH.toFloat() / gridRows.toFloat()

        // Helper to convert work coordinates back to original bitmap pixels.
        fun toBitmapX(wx: Float): Float = initialCrop.left + (wx / scale)
        fun toBitmapY(wy: Float): Float = initialCrop.top + (wy / scale)

        val boardRectBitmap = Rect2D(
            left = toBitmapX(boardMinX.toFloat()),
            top = toBitmapY(boardMinY.toFloat()),
            right = toBitmapX((boardMaxX + 1).toFloat()),
            bottom = toBitmapY((boardMaxY + 1).toFloat())
        )

        // 7. Convert each component into an Arrow(id, cells, head, direction) + visual metadata.
        val arrows = ArrayList<Arrow>()
        val visuals = LinkedHashMap<Int, DetectedArrowVisual>()
        var nextId = 1

        // Sort deterministically top-to-bottom, left-to-right so IDs are stable across frames.
        val sortedComponents = arrowComponents.sortedWith(
            compareBy<Component> { ((it.minY + it.maxY) / 2) / max(1, cellWorkH.roundToInt()) }
                .thenBy { (it.minX + it.maxX) / 2 }
        )

        for (comp in sortedComponents) {
            val cellCounts = HashMap<GridCell, Int>()
            for (encoded in comp.pixels) {
                val px = encoded % workW
                val py = encoded / workW
                val col = (((px - boardMinX) / cellWorkW).toInt()).coerceIn(0, gridCols - 1)
                val row = (((py - boardMinY) / cellWorkH).toInt()).coerceIn(0, gridRows - 1)
                val cell = GridCell(row, col)
                cellCounts[cell] = (cellCounts[cell] ?: 0) + 1
            }

            val cellThreshold = max(4, (cellWorkW * cellWorkH * 0.045f).roundToInt())
            val occupiedCells: Set<GridCell> = cellCounts
                .filterValues { it >= cellThreshold }
                .keys
                .ifEmpty {
                    // Keep at least the strongest cell if the stroke is very thin.
                    setOfNotNull(cellCounts.maxByOrNull { it.value }?.key)
                }

            if (occupiedCells.isEmpty()) continue

            val orderedPath = orderCellsAsChain(occupiedCells)
            val (headCell, direction, confidence) = inferHeadAndDirection(
                comp = comp,
                orderedPath = orderedPath,
                workW = workW,
                boardMinX = boardMinX,
                boardMinY = boardMinY,
                cellWorkW = cellWorkW,
                cellWorkH = cellWorkH
            )

            // Ensure headCell is the last element of ordered cells for clean polyline rendering.
            val finalCells = if (orderedPath.first() == headCell && orderedPath.size > 1) {
                orderedPath.reversed()
            } else {
                orderedPath
            }

            val arrowId = nextId++
            val arrow = Arrow(
                id = arrowId,
                cells = finalCells,
                head = headCell,
                direction = direction
            )
            arrows.add(arrow)

            val boundsBmp = Rect2D(
                left = toBitmapX(comp.minX.toFloat()),
                top = toBitmapY(comp.minY.toFloat()),
                right = toBitmapX((comp.maxX + 1).toFloat()),
                bottom = toBitmapY((comp.maxY + 1).toFloat())
            )
            val headCenterBmp = Point2D(
                x = toBitmapX(boardMinX + (headCell.col + 0.5f) * cellWorkW),
                y = toBitmapY(boardMinY + (headCell.row + 0.5f) * cellWorkH)
            )
            val polylineBmp = finalCells.map { cell ->
                Point2D(
                    x = toBitmapX(boardMinX + (cell.col + 0.5f) * cellWorkW),
                    y = toBitmapY(boardMinY + (cell.row + 0.5f) * cellWorkH)
                )
            }

            visuals[arrowId] = DetectedArrowVisual(
                arrow = arrow,
                boundsInBitmap = boundsBmp,
                headCenterInBitmap = headCenterBmp,
                polylineInBitmap = polylineBmp,
                colorArgb = comp.colorArgb,
                confidence = confidence
            )
        }

        if (arrows.isEmpty()) {
            return DetectionOutcome.BoardNotFound("No arrows mapped onto grid.")
        }

        val detected = DetectedBoard(
            board = BoardState(rows = gridRows, cols = gridCols, arrows = arrows),
            boardRectBitmap = boardRectBitmap,
            cellWidthPx = boardRectBitmap.width / gridCols.toFloat(),
            cellHeightPx = boardRectBitmap.height / gridRows.toFloat(),
            visuals = visuals,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            autoDetected = !useManual
        )
        return DetectionOutcome.Found(detected)
    }

    private fun sampleCropScaled(
        bitmap: Bitmap,
        cropLeft: Int,
        cropTop: Int,
        cropW: Int,
        cropH: Int,
        workW: Int,
        workH: Int
    ): IntArray {
        val result = IntArray(workW * workH)
        val stepX = cropW.toFloat() / workW.toFloat()
        val stepY = cropH.toFloat() / workH.toFloat()
        val rowBuf = IntArray(cropW)
        val bmpW = bitmap.width
        val bmpH = bitmap.height

        val safeLeft = cropLeft.coerceIn(0, bmpW - 1)
        val safeW = cropW.coerceAtMost(bmpW - safeLeft)

        for (wy in 0 until workH) {
            val sy = (cropTop + (wy * stepY).toInt()).coerceIn(0, bmpH - 1)
            bitmap.getPixels(rowBuf, 0, safeW, safeLeft, sy, safeW, 1)
            val rowOffset = wy * workW
            for (wx in 0 until workW) {
                val sx = (wx * stepX).toInt().coerceIn(0, safeW - 1)
                result[rowOffset + wx] = rowBuf[sx]
            }
        }
        return result
    }

    private fun estimateBackgroundColor(pixels: IntArray): Int {
        // Quantize RGB into 16x16x16 bins (4096 bins) to find dominant flat canvas color.
        val bins = IntArray(4096)
        val sumR = LongArray(4096)
        val sumG = LongArray(4096)
        val sumB = LongArray(4096)

        val stride = max(1, pixels.size / 12000)
        var bestBin = 0
        var bestCount = 0

        var i = 0
        while (i < pixels.size) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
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

        if (bestCount == 0) return Color.WHITE
        return Color.rgb(
            (sumR[bestBin] / bestCount).toInt(),
            (sumG[bestBin] / bestCount).toInt(),
            (sumB[bestBin] / bestCount).toInt()
        )
    }

    private fun extractComponents(
        pixels: IntArray,
        fgMask: BooleanArray,
        w: Int,
        h: Int
    ): List<Component> {
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val components = ArrayList<Component>()
        val sameColorTol = 95 // sum of |dR|+|dG|+|dB|

        for (start in fgMask.indices) {
            if (!fgMask[start] || visited[start]) continue

            var qHead = 0
            var qTail = 0
            queue[qTail++] = start
            visited[start] = true

            val startColor = pixels[start]
            val sr = Color.red(startColor)
            val sg = Color.green(startColor)
            val sb = Color.blue(startColor)

            var minX = start % w
            var maxX = minX
            var minY = start / w
            var maxY = minY
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L

            val collected = ArrayList<Int>(64)

            while (qHead < qTail) {
                val curr = queue[qHead++]
                collected.add(curr)
                val cx = curr % w
                val cy = curr / w
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy

                val c = pixels[curr]
                sumR += Color.red(c)
                sumG += Color.green(c)
                sumB += Color.blue(c)

                // 4-neighbors
                if (cx > 0) {
                    val nb = curr - 1
                    if (fgMask[nb] && !visited[nb] && colorClose(pixels[nb], sr, sg, sb, sameColorTol)) {
                        visited[nb] = true
                        queue[qTail++] = nb
                    }
                }
                if (cx + 1 < w) {
                    val nb = curr + 1
                    if (fgMask[nb] && !visited[nb] && colorClose(pixels[nb], sr, sg, sb, sameColorTol)) {
                        visited[nb] = true
                        queue[qTail++] = nb
                    }
                }
                if (cy > 0) {
                    val nb = curr - w
                    if (fgMask[nb] && !visited[nb] && colorClose(pixels[nb], sr, sg, sb, sameColorTol)) {
                        visited[nb] = true
                        queue[qTail++] = nb
                    }
                }
                if (cy + 1 < h) {
                    val nb = curr + w
                    if (fgMask[nb] && !visited[nb] && colorClose(pixels[nb], sr, sg, sb, sameColorTol)) {
                        visited[nb] = true
                        queue[qTail++] = nb
                    }
                }
            }

            val count = collected.size.coerceAtLeast(1)
            components.add(
                Component(
                    pixels = collected.toIntArray(),
                    minX = minX,
                    maxX = maxX,
                    minY = minY,
                    maxY = maxY,
                    avgR = (sumR / count).toInt(),
                    avgG = (sumG / count).toInt(),
                    avgB = (sumB / count).toInt()
                )
            )
        }
        return components
    }

    private fun colorClose(argb: Int, r: Int, g: Int, b: Int, tol: Int): Boolean {
        val diff = abs(Color.red(argb) - r) + abs(Color.green(argb) - g) + abs(Color.blue(argb) - b)
        return diff <= tol
    }

    private fun estimateGridDimensions(
        components: List<Component>,
        boardWorkW: Int,
        boardWorkH: Int,
        fallbackRows: Int,
        fallbackCols: Int
    ): Pair<Int, Int> {
        // Estimate typical single-track arrow thickness from the smaller dimension of each component.
        val minDims = components.map { min(it.width, it.height) }.sorted()
        if (minDims.isEmpty()) return fallbackRows to fallbackCols

        val medianTrack = minDims[minDims.size / 2].coerceAtLeast(8)
        // In Arrow Puzzle, each cell is roughly 1.35x to 1.65x the arrow head/track span.
        val estCellSize = (medianTrack * 1.48f).coerceAtLeast(14f)
        val estCols = (boardWorkW / estCellSize).roundToInt().coerceIn(4, 12)
        val estRows = (boardWorkH / estCellSize).roundToInt().coerceIn(4, 12)
        return estRows to estCols
    }

    /**
     * Orders an arrow's occupied cells into a connected chain from one endpoint to the other
     * so snake-like paths (L, U, S shapes) preserve exact neighbor transitions.
     */
    private fun orderCellsAsChain(cells: Set<GridCell>): List<GridCell> {
        if (cells.size <= 1) return cells.toList()

        val neighbors = HashMap<GridCell, MutableList<GridCell>>()
        for (c in cells) {
            val nbs = ArrayList<GridCell>(4)
            for (dir in Direction.entries) {
                val nb = c.step(dir)
                if (nb in cells) nbs.add(nb)
            }
            neighbors[c] = nbs
        }

        // Start from a degree-1 endpoint (or lowest degree cell if a loop/thick cluster).
        val start = cells.minWith(
            compareBy<GridCell> { neighbors[it]?.size ?: 0 }
                .thenBy { it.row }
                .thenBy { it.col }
        )

        val ordered = ArrayList<GridCell>(cells.size)
        val visited = HashSet<GridCell>()
        var current: GridCell? = start

        while (current != null) {
            ordered.add(current)
            visited.add(current)
            val next = neighbors[current]?.firstOrNull { it !in visited }
            current = next
        }

        // Append any unvisited cells (e.g. slight corner diagonal) sorted by proximity.
        if (ordered.size < cells.size) {
            for (c in cells) {
                if (c !in visited) ordered.add(c)
            }
        }
        return ordered
    }

    /**
     * Determines which end of the arrow is the arrowhead and which cardinal direction it points.
     *
     * For multi-cell arrows: compares arrowhead flare/width & pixel mass at the two chain endpoints;
     * the arrowhead has wider perpendicular spread (triangular barbs) than the flat shaft tail.
     * For single-cell arrows: checks directional bounding symmetry and perpendicular taper.
     */
    private fun inferHeadAndDirection(
        comp: Component,
        orderedPath: List<GridCell>,
        workW: Int,
        boardMinX: Int,
        boardMinY: Int,
        cellWorkW: Float,
        cellWorkH: Float
    ): Triple<GridCell, Direction, Float> {
        if (orderedPath.size >= 2) {
            val endA = orderedPath.first()
            val prevA = orderedPath[1]
            val dirA = directionFromTo(prevA, endA)

            val endB = orderedPath.last()
            val prevB = orderedPath[orderedPath.size - 2]
            val dirB = directionFromTo(prevB, endB)

            val scoreA = arrowheadEndpointScore(
                comp, endA, dirA, workW, boardMinX, boardMinY, cellWorkW, cellWorkH
            )
            val scoreB = arrowheadEndpointScore(
                comp, endB, dirB, workW, boardMinX, boardMinY, cellWorkW, cellWorkH
            )

            return if (scoreA >= scoreB) {
                val conf = (0.55f + 0.45f * (abs(scoreA - scoreB) / max(1f, scoreA + scoreB))).coerceIn(0.55f, 0.99f)
                Triple(endA, dirA, conf)
            } else {
                val conf = (0.55f + 0.45f * (abs(scoreB - scoreA) / max(1f, scoreA + scoreB))).coerceIn(0.55f, 0.99f)
                Triple(endB, dirB, conf)
            }
        }

        // Single-cell arrow: inspect pixel distribution along horizontal vs vertical axes.
        val cell = orderedPath.first()
        val dir = inferSingleCellDirection(comp, workW)
        return Triple(cell, dir, 0.65f)
    }

    private fun directionFromTo(from: GridCell, to: GridCell): Direction {
        val dr = to.row - from.row
        val dc = to.col - from.col
        return when {
            abs(dr) >= abs(dc) && dr < 0 -> Direction.UP
            abs(dr) >= abs(dc) && dr > 0 -> Direction.DOWN
            dc < 0 -> Direction.LEFT
            else -> Direction.RIGHT
        }
    }

    /**
     * Measures how strongly [cell] looks like an arrowhead pointing in [dir].
     * Arrowheads exhibit:
     * 1. Wider perpendicular span (barb shoulders) than the shaft.
     * 2. Narrower tip at the extreme leading edge (triangle taper from base to point).
     */
    private fun arrowheadEndpointScore(
        comp: Component,
        cell: GridCell,
        dir: Direction,
        workW: Int,
        boardMinX: Int,
        boardMinY: Int,
        cellWorkW: Float,
        cellWorkH: Float
    ): Float {
        val cellLeft = boardMinX + cell.col * cellWorkW
        val cellTop = boardMinY + cell.row * cellWorkH
        val cellRight = cellLeft + cellWorkW
        val cellBottom = cellTop + cellWorkH

        var count = 0
        var minPerp = Float.MAX_VALUE
        var maxPerp = -Float.MAX_VALUE
        var tipPixels = 0
        var shoulderPixels = 0

        for (encoded in comp.pixels) {
            val px = (encoded % workW).toFloat()
            val py = (encoded / workW).toFloat()
            if (px < cellLeft || px > cellRight || py < cellTop || py > cellBottom) continue
            count++

            val normX = ((px - cellLeft) / cellWorkW).coerceIn(0f, 1f)
            val normY = ((py - cellTop) / cellWorkH).coerceIn(0f, 1f)

            val along = when (dir) {
                Direction.RIGHT -> normX
                Direction.LEFT -> 1f - normX
                Direction.DOWN -> normY
                Direction.UP -> 1f - normY
            }
            val perp = when (dir) {
                Direction.RIGHT, Direction.LEFT -> normY
                Direction.UP, Direction.DOWN -> normX
            }

            if (perp < minPerp) minPerp = perp
            if (perp > maxPerp) maxPerp = perp

            if (along >= 0.72f) {
                tipPixels++
            } else if (along in 0.25f..0.72f) {
                shoulderPixels++
            }
        }

        if (count == 0) return 0f
        val perpSpread = (maxPerp - minPerp).coerceAtLeast(0f)
        // An arrowhead has wide barb shoulders followed by a narrower pointed tip.
        val taperBonus = if (shoulderPixels > tipPixels * 1.15f && tipPixels > 0) 0.45f else 0f
        return perpSpread * 2.2f + taperBonus + (sqrt(count.toFloat()) * 0.02f)
    }

    private fun inferSingleCellDirection(comp: Component, workW: Int): Direction {
        val horizontal = comp.width >= comp.height
        val midX = (comp.minX + comp.maxX) * 0.5f
        val midY = (comp.minY + comp.maxY) * 0.5f

        return if (horizontal) {
            // Compare perpendicular spread (height) on left half vs right half.
            // The arrowhead tip narrows on the pointing side while barb shoulders sit just behind center.
            var leftSpreadMin = Int.MAX_VALUE
            var leftSpreadMax = Int.MIN_VALUE
            var rightSpreadMin = Int.MAX_VALUE
            var rightSpreadMax = Int.MIN_VALUE
            var leftExtremeCount = 0
            var rightExtremeCount = 0
            val leftQuarter = comp.minX + comp.width * 0.25f
            val rightQuarter = comp.maxX - comp.width * 0.25f

            for (encoded in comp.pixels) {
                val px = encoded % workW
                val py = encoded / workW
                if (px < midX) {
                    if (py < leftSpreadMin) leftSpreadMin = py
                    if (py > leftSpreadMax) leftSpreadMax = py
                } else {
                    if (py < rightSpreadMin) rightSpreadMin = py
                    if (py > rightSpreadMax) rightSpreadMax = py
                }
                if (px <= leftQuarter) leftExtremeCount++
                if (px >= rightQuarter) rightExtremeCount++
            }
            val leftSpan = (leftSpreadMax - leftSpreadMin).coerceAtLeast(0)
            val rightSpan = (rightSpreadMax - rightSpreadMin).coerceAtLeast(0)
            if (rightSpan > leftSpan || (rightSpan == leftSpan && rightExtremeCount <= leftExtremeCount)) {
                Direction.RIGHT
            } else {
                Direction.LEFT
            }
        } else {
            var topSpreadMin = Int.MAX_VALUE
            var topSpreadMax = Int.MIN_VALUE
            var bottomSpreadMin = Int.MAX_VALUE
            var bottomSpreadMax = Int.MIN_VALUE
            var topExtremeCount = 0
            var bottomExtremeCount = 0
            val topQuarter = comp.minY + comp.height * 0.25f
            val bottomQuarter = comp.maxY - comp.height * 0.25f

            for (encoded in comp.pixels) {
                val px = encoded % workW
                val py = encoded / workW
                if (py < midY) {
                    if (px < topSpreadMin) topSpreadMin = px
                    if (px > topSpreadMax) topSpreadMax = px
                } else {
                    if (px < bottomSpreadMin) bottomSpreadMin = px
                    if (px > bottomSpreadMax) bottomSpreadMax = px
                }
                if (py <= topQuarter) topExtremeCount++
                if (py >= bottomQuarter) bottomExtremeCount++
            }
            val topSpan = (topSpreadMax - topSpreadMin).coerceAtLeast(0)
            val bottomSpan = (bottomSpreadMax - bottomSpreadMin).coerceAtLeast(0)
            if (bottomSpan > topSpan || (bottomSpan == topSpan && bottomExtremeCount <= topExtremeCount)) {
                Direction.DOWN
            } else {
                Direction.UP
            }
        }
    }
}
