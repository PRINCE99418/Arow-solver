package com.example.autotap

import com.example.solver.Arrow
import com.example.solver.BoardState
import com.example.solver.Direction
import com.example.solver.GridCell
import com.example.solver.SolveResult
import com.example.vision.DetectedArrowVisual
import com.example.vision.DetectedBoard
import com.example.vision.Point2D
import com.example.vision.Rect2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeTapTargetSelectorTest {

    private fun buildSyntheticBoard(): Pair<DetectedBoard, SolveResult.Solved> {
        val maskW = 100
        val maskH = 100
        val compMask = IntArray(maskW * maskH)

        // Arrow 1 (SAFE, highlighted): vertical bar at x=20, y=20..60 AND right branch y=60, x=20..60
        for (y in 20..60) compMask[y * maskW + 20] = 1
        for (x in 20..60) compMask[60 * maskW + x] = 1

        // Arrow 2 (BLOCKED): tucked RIGHT NEXT to Arrow 1's vertical leg at x=22, y=22..35
        for (y in 22..35) compMask[y * maskW + 22] = 2

        val arrow1 = Arrow(1, listOf(GridCell(2, 2)), GridCell(2, 2), Direction.RIGHT)
        val arrow2 = Arrow(2, listOf(GridCell(2, 3)), GridCell(2, 3), Direction.UP)

        val visual1 = DetectedArrowVisual(
            arrow = arrow1,
            boundsInBitmap = Rect2D(200f, 400f, 600f, 800f),
            headCenterInBitmap = Point2D(600f, 800f),
            tipPointInBitmap = Point2D(600f, 800f),
            polylineInBitmap = listOf(Point2D(200f, 400f), Point2D(200f, 800f), Point2D(600f, 800f)),
            colorArgb = 0xFF19243C.toInt(),
            confidence = 0.99f,
            pixelCount = 81,
            sampledCoreMaskIndices = intArrayOf(
                25 * maskW + 20, // VERY close to foreign Arrow 2 (distance = 2px)
                60 * maskW + 50  // FAR from Arrow 2 (distance > 10px!)
            )
        )
        val visual2 = DetectedArrowVisual(
            arrow = arrow2,
            boundsInBitmap = Rect2D(220f, 420f, 230f, 550f),
            headCenterInBitmap = Point2D(220f, 420f),
            tipPointInBitmap = Point2D(220f, 420f),
            polylineInBitmap = listOf(Point2D(220f, 550f), Point2D(220f, 420f)),
            colorArgb = 0xFF19243C.toInt(),
            confidence = 0.99f,
            pixelCount = 14,
            sampledCoreMaskIndices = intArrayOf(28 * maskW + 22)
        )

        val board = DetectedBoard(
            board = BoardState(rows = 5, cols = 5, arrows = listOf(arrow1, arrow2)),
            boardRectBitmap = Rect2D(0f, 200f, 1000f, 1200f),
            cellWidthPx = 200f,
            cellHeightPx = 200f,
            visuals = mapOf(1 to visual1, 2 to visual2),
            bitmapWidth = 1000,
            bitmapHeight = 2000,
            autoDetected = true,
            blockersById = mapOf(1 to emptySet(), 2 to setOf(1)),
            maskWidth = maskW,
            maskHeight = maskH,
            maskCropRectBitmap = Rect2D(0f, 200f, 1000f, 1200f),
            compIdMask = compMask,
            bgColorArgb = 0xFFFFFFFF.toInt()
        )

        val solution = SolveResult.Solved(
            orderedArrowIds = listOf(1, 2),
            freeNow = setOf(1),
            blockedNow = setOf(2)
        )
        return board to solution
    }

    @Test
    fun selectsOnlySafeHighlightedArrowAndPicksMostIsolatedPixel() {
        val (board, solution) = buildSyntheticBoard()
        val selector = SafeTapTargetSelector()

        // Even if someone passes a blocked arrow ID (2) in highlightedPrimaryIds, it MUST NEVER be selected!
        val blockedOnly = selector.selectNextSafeTarget(
            detectedBoard = board,
            solveResult = solution,
            highlightedPrimaryIds = setOf(2),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNull("Blocked arrow must NEVER be selected for auto-tap", blockedOnly)

        // When Arrow 1 is highlighted & safe, it MUST pick the isolated pixel (x=50, y=60) rather than (x=20, y=25)!
        val target = selector.selectNextSafeTarget(
            detectedBoard = board,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNotNull(target)
        assertEquals(1, target!!.arrowId)
        assertTrue("Expected high clearance from neighboring arrow, got ${target.maskClearancePx}", target.maskClearancePx >= 10)
        // mx=50 -> screenX ~ 505, my=60 -> screenY ~ 200 + 605 = 805
        assertTrue("Expected tap on isolated horizontal leg near x=505, got ${target.screenX}", target.screenX in 495f..515f)
        assertTrue("Expected tap on isolated horizontal leg near y=805, got ${target.screenY}", target.screenY in 795f..815f)
        assertEquals(1, target.unblockImpact)
    }

    @Test
    fun neverTapsUnhighlightedSafeArrows() {
        val (board, solution) = buildSyntheticBoard()
        val selector = SafeTapTargetSelector()

        val result = selector.selectNextSafeTarget(
            detectedBoard = board,
            solveResult = solution,
            highlightedPrimaryIds = emptySet(),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNull("Must not tap when no arrow is actively highlighted", result)
    }

    @Test
    fun prefersInteriorCoreOverOuterRimTouchingGlow() {
        val maskW = 100
        val maskH = 100
        val compMask = IntArray(maskW * maskH)

        // Thick 7x7 safe arrow body covering x=30..36, y=40..46
        for (y in 40..46) {
            for (x in 30..36) {
                compMask[y * maskW + x] = 1
            }
        }
        // Neighboring blocked arrow at x=25, y=40..46 (foreign clearance from center x=33 is 8, from outer rim x=36 is 11)
        for (y in 40..46) compMask[y * maskW + 25] = 2

        val arrow1 = Arrow(1, listOf(GridCell(2, 2)), GridCell(2, 2), Direction.RIGHT)
        val arrow2 = Arrow(2, listOf(GridCell(2, 1)), GridCell(2, 1), Direction.UP)

        val outerRimIdx = 43 * maskW + 36 // selfDepth == 1 (border rim touching glow), foreignClearance == 11
        val coreIdx = 43 * maskW + 33     // selfDepth == 4 (dead-center core), foreignClearance == 8

        val visual1 = DetectedArrowVisual(
            arrow = arrow1,
            boundsInBitmap = Rect2D(300f, 600f, 370f, 670f),
            headCenterInBitmap = Point2D(365f, 635f), // rim is even closer to head!
            tipPointInBitmap = Point2D(365f, 635f),
            polylineInBitmap = listOf(Point2D(300f, 635f), Point2D(365f, 635f)),
            colorArgb = 0xFF19243C.toInt(),
            confidence = 0.99f,
            pixelCount = 49,
            sampledCoreMaskIndices = intArrayOf(outerRimIdx, coreIdx)
        )
        val visual2 = DetectedArrowVisual(
            arrow = arrow2,
            boundsInBitmap = Rect2D(250f, 600f, 260f, 670f),
            headCenterInBitmap = Point2D(255f, 605f),
            tipPointInBitmap = Point2D(255f, 605f),
            polylineInBitmap = listOf(Point2D(255f, 665f), Point2D(255f, 605f)),
            colorArgb = 0xFF19243C.toInt(),
            confidence = 0.99f,
            pixelCount = 7,
            sampledCoreMaskIndices = intArrayOf(43 * maskW + 25)
        )

        val board = DetectedBoard(
            board = BoardState(rows = 5, cols = 5, arrows = listOf(arrow1, arrow2)),
            boardRectBitmap = Rect2D(0f, 200f, 1000f, 1200f),
            cellWidthPx = 200f,
            cellHeightPx = 200f,
            visuals = mapOf(1 to visual1, 2 to visual2),
            bitmapWidth = 1000,
            bitmapHeight = 2000,
            autoDetected = true,
            blockersById = mapOf(1 to emptySet(), 2 to setOf(1)),
            maskWidth = maskW,
            maskHeight = maskH,
            maskCropRectBitmap = Rect2D(0f, 200f, 1000f, 1200f),
            compIdMask = compMask,
            bgColorArgb = 0xFFFFFFFF.toInt()
        )
        val solution = SolveResult.Solved(
            orderedArrowIds = listOf(1, 2),
            freeNow = setOf(1),
            blockedNow = setOf(2)
        )

        val selector = SafeTapTargetSelector()
        assertEquals(1, selector.computeSelfInteriorDepth(compMask, maskW, maskH, 36, 43, 1, 5))
        assertEquals(4, selector.computeSelfInteriorDepth(compMask, maskW, maskH, 33, 43, 1, 5))

        val target = selector.selectNextSafeTarget(
            detectedBoard = board,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNotNull(target)
        // mx=33 -> bmpX=(33+0.5)*10=335; rim mx=36 -> 365
        assertTrue("Expected interior core tap near x=335 (not outer rim 365), got ${target!!.screenX}", target.screenX in 328f..342f)
    }

    @Test
    fun noSolutionBoardReturnsEmptyAndNullByDefault() {
        val (board, _) = buildSyntheticBoard()
        val selector = SafeTapTargetSelector()
        val cycleResult = SolveResult.NoSolution(
            reason = "Detected cycle in synthetic board",
            freeNow = setOf(1),
            blockedNow = setOf(2)
        )

        val single = selector.selectNextSafeTarget(
            detectedBoard = board,
            solveResult = cycleResult,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNull("NoSolution board must NOT be auto-tapped by default", single)

        val wave = selector.selectWaveTargets(
            detectedBoard = board,
            solveResult = cycleResult,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertTrue("NoSolution board must return empty wave by default", wave.isEmpty())
    }

    @Test
    fun bubbleOccludedArrowIsNeverSelected() {
        val (baseBoard, solution) = buildSyntheticBoard()
        val occludedBoard = baseBoard.copy(occludedByBubbleIds = setOf(1))
        val selector = SafeTapTargetSelector()

        val single = selector.selectNextSafeTarget(
            detectedBoard = occludedBoard,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNull("Arrow whose exit path crosses the bubble must NEVER be tapped", single)

        val wave = selector.selectWaveTargets(
            detectedBoard = occludedBoard,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertTrue("Bubble-occluded arrow must be excluded from safe wave", wave.isEmpty())
    }

    @Test
    fun lowConfidenceArrowIsNeverSelected() {
        val (baseBoard, solution) = buildSyntheticBoard()
        val origVisual1 = baseBoard.visuals[1]!!
        val uncertainVisual1 = origVisual1.copy(
            confidence = SafeTapTargetSelector.MIN_SAFE_TAP_CONFIDENCE - 0.05f
        )
        val uncertainBoard = baseBoard.copy(
            visuals = baseBoard.visuals + (1 to uncertainVisual1)
        )
        val selector = SafeTapTargetSelector()

        val single = selector.selectNextSafeTarget(
            detectedBoard = uncertainBoard,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNull("Low-confidence arrow must NEVER be auto-tapped", single)

        val wave = selector.selectWaveTargets(
            detectedBoard = uncertainBoard,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertTrue("Low-confidence arrow must be excluded from safe wave", wave.isEmpty())
    }

    @Test
    fun rawObstacleBlockedArrowIsNeverSelected() {
        val (baseBoard, solution) = buildSyntheticBoard()
        val blockedBoard = baseBoard.copy(rawObstacleBlockedIds = setOf(1))
        val selector = SafeTapTargetSelector()

        val single = selector.selectNextSafeTarget(
            detectedBoard = blockedBoard,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertNull("Arrow blocked by raw fgMask obstacle must NEVER be auto-tapped", single)

        val wave = selector.selectWaveTargets(
            detectedBoard = blockedBoard,
            solveResult = solution,
            highlightedPrimaryIds = setOf(1),
            realScreenW = 1000,
            realScreenH = 2000
        )
        assertTrue("Arrow blocked by raw fgMask obstacle must be excluded from safe wave", wave.isEmpty())
    }
}
