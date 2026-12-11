package com.example.vision

import com.example.solver.Arrow
import com.example.solver.ArrowSolver
import com.example.solver.BoardState
import com.example.solver.SolveResult

/**
 * Compares consecutive detected boards in Auto-Scan mode.
 *
 * When the user taps a free arrow and it disappears, matches surviving arrows back to the
 * previous solved board to advance the highlight smoothly without unnecessary re-solving.
 * If the board diverged (new level, missed detection, zoom shift), requests a full re-solve.
 */
class BoardDiffTracker(private val solver: ArrowSolver = ArrowSolver()) {

    sealed class DiffResult {
        data object Unchanged : DiffResult()
        data class Advanced(
            val matchedBoard: DetectedBoard,
            val updatedSolution: SolveResult.Solved,
            val disappearedCount: Int
        ) : DiffResult()

        data object RequiresFullResolve : DiffResult()
    }

    fun reconcile(
        previousBoard: DetectedBoard?,
        previousSolution: SolveResult.Solved?,
        newBoard: DetectedBoard
    ): DiffResult {
        if (previousBoard == null || previousSolution == null) {
            return DiffResult.RequiresFullResolve
        }
        if (previousBoard.board.rows != newBoard.board.rows ||
            previousBoard.board.cols != newBoard.board.cols
        ) {
            return DiffResult.RequiresFullResolve
        }

        val prevArrows = previousBoard.board.arrows
        val newArrows = newBoard.board.arrows

        // If new board has MORE arrows than before, a new level or pan happened.
        if (newArrows.size > prevArrows.size) {
            return DiffResult.RequiresFullResolve
        }

        // Match each new arrow to an identical (or tightly overlapping) previous arrow.
        val matchedPrevToNew = LinkedHashMap<Int, Arrow>()
        val usedPrevIds = HashSet<Int>()

        for (candidate in newArrows) {
            val match = prevArrows.firstOrNull { prev ->
                prev.id !in usedPrevIds && arrowsMatch(prev, candidate)
            } ?: return DiffResult.RequiresFullResolve

            usedPrevIds.add(match.id)
            matchedPrevToNew[match.id] = candidate
        }

        // Exact same set of arrows still on screen -> no user tap yet.
        if (usedPrevIds.size == prevArrows.size) {
            return DiffResult.Unchanged
        }

        val disappearedIds = prevArrows.map { it.id }.filter { it !in usedPrevIds }
        // Verify that disappeared arrows were actually valid free removals (or cascade of free moves).
        var simBoard: BoardState? = previousBoard.board
        for (removedId in disappearedIds) {
            val next = simBoard?.let { solver.simulateRemoval(it, removedId) }
            if (next == null) {
                return DiffResult.RequiresFullResolve
            }
            simBoard = next
        }

        // Remap the surviving arrows onto the previous stable IDs so step numbers & tracking stay smooth!
        val remappedArrows = ArrayList<Arrow>(matchedPrevToNew.size)
        val remappedVisuals = LinkedHashMap<Int, DetectedArrowVisual>(matchedPrevToNew.size)

        for ((prevId, newArrow) in matchedPrevToNew) {
            val stableArrow = newArrow.copy(id = prevId)
            remappedArrows.add(stableArrow)
            val newVisual = newBoard.visuals[newArrow.id]
            if (newVisual != null) {
                remappedVisuals[prevId] = newVisual.copy(arrow = stableArrow)
            }
        }

        val survivingBoardState = BoardState(
            rows = newBoard.board.rows,
            cols = newBoard.board.cols,
            arrows = remappedArrows
        )
        val updatedDetectedBoard = newBoard.copy(
            board = survivingBoardState,
            visuals = remappedVisuals
        )

        val remainingOrdered = previousSolution.orderedArrowIds.filter { it in matchedPrevToNew }
        val freeNow = solver.computeFreeArrows(survivingBoardState).map { it.id }.toSet()
        val blockedNow = remappedArrows.map { it.id }.toSet() - freeNow

        // Ensure the next scheduled arrow in our cached sequence is indeed free right now;
        // otherwise fall back to full re-solve.
        val nextScheduled = remainingOrdered.firstOrNull()
        if (nextScheduled != null && nextScheduled !in freeNow) {
            return DiffResult.RequiresFullResolve
        }

        return DiffResult.Advanced(
            matchedBoard = updatedDetectedBoard,
            updatedSolution = SolveResult.Solved(
                orderedArrowIds = remainingOrdered,
                freeNow = freeNow,
                blockedNow = blockedNow
            ),
            disappearedCount = disappearedIds.size
        )
    }

    private fun arrowsMatch(a: Arrow, b: Arrow): Boolean {
        if (a.direction != b.direction) return false
        if (a.head != b.head) return false
        val setA = a.cells.toSet()
        val setB = b.cells.toSet()
        val intersection = setA.intersect(setB).size
        val union = setA.union(setB).size
        return union > 0 && intersection.toFloat() / union.toFloat() >= 0.7f
    }
}
