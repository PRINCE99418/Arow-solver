package com.example.solver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrowSolverTest {

    private val solver = ArrowSolver()

    @Test
    fun emptyBoard_returnsEmptyResult() {
        val board = BoardState(rows = 5, cols = 5, arrows = emptyList())
        assertEquals(SolveResult.EmptyBoard, solver.solve(board))
    }

    @Test
    fun straightArrows_chainDependency_solvesInStrictOrder() {
        // Row 2:
        // Arrow 1 at (2,0)-(2,1) pointing RIGHT -> blocked by Arrow 2
        // Arrow 2 at (2,2)-(2,3) pointing RIGHT -> blocked by Arrow 3
        // Arrow 3 at (2,4) pointing RIGHT -> FREE
        val a1 = Arrow(1, listOf(GridCell(2, 0), GridCell(2, 1)), GridCell(2, 1), Direction.RIGHT)
        val a2 = Arrow(2, listOf(GridCell(2, 2), GridCell(2, 3)), GridCell(2, 3), Direction.RIGHT)
        val a3 = Arrow(3, listOf(GridCell(2, 4)), GridCell(2, 4), Direction.RIGHT)
        val board = BoardState(rows = 5, cols = 5, arrows = listOf(a1, a2, a3))

        val result = solver.solve(board)
        assertTrue(result is SolveResult.Solved)
        val solved = result as SolveResult.Solved

        assertEquals(setOf(3), solved.freeNow)
        assertEquals(setOf(1, 2), solved.blockedNow)
        assertEquals(listOf(3, 2, 1), solved.orderedArrowIds)
        assertEquals(3, solved.nextMoveId)
    }

    @Test
    fun snakeLikeArrows_interlockingBoard_solvesCompletely() {
        // 5x5 board with L-shaped / U-shaped snake arrows:
        // Arrow 10 (snake): (0,0)->(0,1)->(1,1) head=(1,1) pointing DOWN -> blocked by Arrow 20 at (3,1)
        // Arrow 20 (snake): (3,0)->(3,1)->(3,2)->(2,2) head=(2,2) pointing RIGHT -> blocked by Arrow 30 at (2,4)
        // Arrow 30 (snake): (1,4)->(2,4)->(3,4) head=(1,4) pointing UP -> FREE (row 0 col 4 is empty!)
        // Arrow 40 (straight): (4,0)->(4,1) head=(4,0) pointing LEFT -> FREE (edge immediately to left)
        val a10 = Arrow(
            id = 10,
            cells = listOf(GridCell(0, 0), GridCell(0, 1), GridCell(1, 1)),
            head = GridCell(1, 1),
            direction = Direction.DOWN
        )
        val a20 = Arrow(
            id = 20,
            cells = listOf(GridCell(3, 0), GridCell(3, 1), GridCell(3, 2), GridCell(2, 2)),
            head = GridCell(2, 2),
            direction = Direction.RIGHT
        )
        val a30 = Arrow(
            id = 30,
            cells = listOf(GridCell(3, 4), GridCell(2, 4), GridCell(1, 4)),
            head = GridCell(1, 4),
            direction = Direction.UP
        )
        val a40 = Arrow(
            id = 40,
            cells = listOf(GridCell(4, 1), GridCell(4, 0)),
            head = GridCell(4, 0),
            direction = Direction.LEFT
        )

        val board = BoardState(rows = 5, cols = 5, arrows = listOf(a10, a20, a30, a40))
        val result = solver.solve(board)
        assertTrue(result is SolveResult.Solved)
        val solved = result as SolveResult.Solved

        // Both 30 and 40 are free initially, but 30 immediately unblocks 20 whereas 40 unblocks 0 arrows.
        // Greedy unblock heuristic must prefer 30 as Next Move!
        assertEquals(setOf(30, 40), solved.freeNow)
        assertEquals(30, solved.nextMoveId)
        assertEquals(4, solved.orderedArrowIds.size)

        // Verify simulated playback succeeds step by step with zero blocked moves.
        var simBoard: BoardState? = board
        for (stepId in solved.orderedArrowIds) {
            assertNotNull("Expected valid simulation step for arrow $stepId", simBoard)
            simBoard = solver.simulateRemoval(simBoard!!, stepId)
            assertNotNull("Arrow $stepId was blocked during replay!", simBoard)
        }
        assertTrue(simBoard!!.arrows.isEmpty())
    }

    @Test
    fun greedyHeuristic_prefersArrowThatUnblocksMostOthers() {
        // Arrow 1 (vertical wall at col 3, rows 0..3) pointing UP -> FREE, unblocks arrows 2, 3, and 4!
        // Arrow 5 at (4,4) pointing RIGHT -> FREE, unblocks 0 arrows.
        val a1 = Arrow(
            id = 1,
            cells = listOf(GridCell(3, 3), GridCell(2, 3), GridCell(1, 3), GridCell(0, 3)),
            head = GridCell(0, 3),
            direction = Direction.UP
        )
        val a2 = Arrow(2, listOf(GridCell(1, 0), GridCell(1, 1)), GridCell(1, 1), Direction.RIGHT)
        val a3 = Arrow(3, listOf(GridCell(2, 0), GridCell(2, 1)), GridCell(2, 1), Direction.RIGHT)
        val a4 = Arrow(4, listOf(GridCell(3, 0), GridCell(3, 1)), GridCell(3, 1), Direction.RIGHT)
        val a5 = Arrow(5, listOf(GridCell(4, 4)), GridCell(4, 4), Direction.RIGHT)

        val board = BoardState(rows = 5, cols = 5, arrows = listOf(a1, a2, a3, a4, a5))
        val solved = solver.solve(board) as SolveResult.Solved

        assertEquals(1, solved.nextMoveId)
        assertEquals(setOf(1, 5), solved.freeNow)
        assertEquals(5, solved.orderedArrowIds.size)
    }

    @Test
    fun mutualDeadlockCycle_returnsNoSolution() {
        // 4-arrow pinwheel deadlock:
        // A1 at (1,1) pointing RIGHT -> blocked by A2 at (1,2)
        // A2 at (1,2) pointing DOWN  -> blocked by A3 at (2,2)
        // A3 at (2,2) pointing LEFT  -> blocked by A4 at (2,1)
        // A4 at (2,1) pointing UP    -> blocked by A1 at (1,1)
        val a1 = Arrow(1, listOf(GridCell(1, 1)), GridCell(1, 1), Direction.RIGHT)
        val a2 = Arrow(2, listOf(GridCell(1, 2)), GridCell(1, 2), Direction.DOWN)
        val a3 = Arrow(3, listOf(GridCell(2, 2)), GridCell(2, 2), Direction.LEFT)
        val a4 = Arrow(4, listOf(GridCell(2, 1)), GridCell(2, 1), Direction.UP)

        val board = BoardState(rows = 4, cols = 4, arrows = listOf(a1, a2, a3, a4))
        val result = solver.solve(board)
        assertTrue(result is SolveResult.NoSolution)
        assertNull(solver.simulateRemoval(board, 1))
    }

    @Test
    fun partialDeadlockWithOneFreeArrow_detectsUnsolvableCycle() {
        // Free arrow 99 can leave, leaving behind a 2-arrow mutual cycle (1 <-> 2).
        val a1 = Arrow(1, listOf(GridCell(2, 1)), GridCell(2, 1), Direction.RIGHT)
        val a2 = Arrow(2, listOf(GridCell(2, 3)), GridCell(2, 3), Direction.LEFT)
        val a99 = Arrow(99, listOf(GridCell(0, 0)), GridCell(0, 0), Direction.UP)

        val board = BoardState(rows = 4, cols = 4, arrows = listOf(a1, a2, a99))
        val result = solver.solve(board)
        assertTrue(result is SolveResult.NoSolution)
        val noSol = result as SolveResult.NoSolution
        assertEquals(setOf(99), noSol.freeNow)
        assertEquals(setOf(1, 2), noSol.blockedNow)
    }

    @Test
    fun largerComplexBoard_solvesQuicklyAndEveryMoveIsValid() {
        // 7x7 board with 10 mixed straight & snake arrows
        val arrows = listOf(
            Arrow(1, listOf(GridCell(0, 0), GridCell(0, 1)), GridCell(0, 1), Direction.RIGHT), // blocked by 2
            Arrow(2, listOf(GridCell(0, 4), GridCell(1, 4), GridCell(2, 4)), GridCell(0, 4), Direction.UP), // FREE
            Arrow(3, listOf(GridCell(2, 1), GridCell(2, 2), GridCell(1, 2)), GridCell(1, 2), Direction.RIGHT), // blocked by 2
            Arrow(4, listOf(GridCell(3, 0), GridCell(3, 1), GridCell(3, 2)), GridCell(3, 0), Direction.LEFT), // FREE
            Arrow(5, listOf(GridCell(4, 2), GridCell(4, 3), GridCell(3, 3)), GridCell(3, 3), Direction.UP), // blocked by 2? no col 3! FREE
            Arrow(6, listOf(GridCell(5, 1), GridCell(5, 2), GridCell(5, 3), GridCell(5, 4)), GridCell(5, 4), Direction.RIGHT), // blocked by 7
            Arrow(7, listOf(GridCell(4, 5), GridCell(5, 5), GridCell(6, 5)), GridCell(6, 5), Direction.DOWN), // FREE
            Arrow(8, listOf(GridCell(6, 1), GridCell(6, 2)), GridCell(6, 1), Direction.UP), // blocked by 6,4,3
            Arrow(9, listOf(GridCell(1, 6), GridCell(2, 6)), GridCell(2, 6), Direction.DOWN), // FREE
            Arrow(10, listOf(GridCell(4, 0), GridCell(5, 0), GridCell(6, 0)), GridCell(4, 0), Direction.UP) // blocked by 4,1
        )
        val board = BoardState(rows = 7, cols = 7, arrows = arrows)
        val result = solver.solve(board)
        assertTrue("Expected complex 10-arrow board to be solvable", result is SolveResult.Solved)
        val solved = result as SolveResult.Solved
        assertEquals(10, solved.orderedArrowIds.size)
        assertEquals(arrows.map { it.id }.toSet(), solved.orderedArrowIds.toSet())

        // Replay full sequence
        var current: BoardState? = board
        for (id in solved.orderedArrowIds) {
            assertFalse(current!!.arrows.isEmpty())
            current = solver.simulateRemoval(current, id)
            assertNotNull("Move $id should be unblocked at its turn", current)
        }
        assertTrue(current!!.arrows.isEmpty())
    }
}
