package com.example.vision

import com.example.solver.Arrow
import com.example.solver.ArrowSolver
import com.example.solver.BoardState
import com.example.solver.Direction
import com.example.solver.GridCell
import com.example.solver.SolveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionAndDiffTest {

    @Test
    fun coordinateMapper_compensatesScaleAndNotchOrigin() {
        val mapper = ScreenCoordinateMapper(
            bitmapWidth = 540,
            bitmapHeight = 1200,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            overlayOriginX = 0,
            overlayOriginY = 96 // e.g. status bar / cutout offset if overlay isn't at y=0
        )

        val pt = mapper.mapPoint(Point2D(270f, 600f))
        assertEquals(540f, pt.x, 0.01f)
        assertEquals(1104f, pt.y, 0.01f)

        val rect = mapper.mapRect(Rect2D(100f, 200f, 200f, 300f))
        assertEquals(200f, rect.left, 0.01f)
        assertEquals(304f, rect.top, 0.01f)
        assertEquals(400f, rect.right, 0.01f)
        assertEquals(504f, rect.bottom, 0.01f)
    }

    @Test
    fun boardDiffTracker_advancesWhenFreeArrowDisappears() {
        val solver = ArrowSolver()
        val tracker = BoardDiffTracker(solver)

        val a1 = Arrow(1, listOf(GridCell(2, 0), GridCell(2, 1)), GridCell(2, 1), Direction.RIGHT)
        val a2 = Arrow(2, listOf(GridCell(2, 3), GridCell(2, 4)), GridCell(2, 4), Direction.RIGHT)

        val prevBoard = makeDetectedBoard(listOf(a1, a2))
        val prevSolved = solver.solve(prevBoard.board) as SolveResult.Solved
        assertEquals(listOf(2, 1), prevSolved.orderedArrowIds)

        // User tapped arrow 2 (free), so only arrow 1 remains on screen (detected with fresh id=1)
        val nextBoard = makeDetectedBoard(listOf(a1.copy(id = 1)))

        val diff = tracker.reconcile(prevBoard, prevSolved, nextBoard)
        assertTrue(diff is BoardDiffTracker.DiffResult.Advanced)
        val advanced = diff as BoardDiffTracker.DiffResult.Advanced
        assertEquals(1, advanced.disappearedCount)
        assertEquals(listOf(1), advanced.updatedSolution.orderedArrowIds)
        assertEquals(setOf(1), advanced.updatedSolution.freeNow)
    }

    @Test
    fun boardDiffTracker_triggersResolveOnUnexpectedNewLevel() {
        val solver = ArrowSolver()
        val tracker = BoardDiffTracker(solver)

        val a1 = Arrow(1, listOf(GridCell(0, 0)), GridCell(0, 0), Direction.UP)
        val prevBoard = makeDetectedBoard(listOf(a1))
        val prevSolved = solver.solve(prevBoard.board) as SolveResult.Solved

        // Brand new level with a different arrow
        val b1 = Arrow(1, listOf(GridCell(3, 3)), GridCell(3, 3), Direction.DOWN)
        val b2 = Arrow(2, listOf(GridCell(1, 2)), GridCell(1, 2), Direction.LEFT)
        val nextBoard = makeDetectedBoard(listOf(b1, b2))

        val diff = tracker.reconcile(prevBoard, prevSolved, nextBoard)
        assertEquals(BoardDiffTracker.DiffResult.RequiresFullResolve, diff)
    }

    private fun makeDetectedBoard(arrows: List<Arrow>): DetectedBoard {
        val visuals = arrows.associate { a ->
            a.id to DetectedArrowVisual(
                arrow = a,
                boundsInBitmap = Rect2D(0f, 0f, 50f, 50f),
                headCenterInBitmap = Point2D(25f, 25f),
                tipPointInBitmap = Point2D(25f, 25f),
                polylineInBitmap = listOf(Point2D(25f, 25f)),
                colorArgb = 0xFF10E88A.toInt(),
                confidence = 0.95f
            )
        }
        return DetectedBoard(
            board = BoardState(rows = 5, cols = 5, arrows = arrows),
            boardRectBitmap = Rect2D(0f, 0f, 500f, 500f),
            cellWidthPx = 100f,
            cellHeightPx = 100f,
            visuals = visuals,
            bitmapWidth = 1080,
            bitmapHeight = 2400,
            autoDetected = true
        )
    }
}
