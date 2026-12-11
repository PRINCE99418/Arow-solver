package com.example.vision

import com.example.solver.Arrow
import com.example.solver.ArrowSolver
import com.example.solver.BoardState
import com.example.solver.SolveResult
import kotlin.math.abs

/**
 * Compares consecutive detected boards in Auto-Scan mode.
 *
 * Matches surviving arrows by exact bitmap geometry (tip point, bounds, and direction) so it stays
 * accurate even on dense 120+ arrow Hard levels, and updates the blocker graph & free set cleanly.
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

        val prevArrows = previousBoard.board.arrows
        val newArrows = newBoard.board.arrows
        if (newArrows.size > prevArrows.size || newArrows.isEmpty()) {
            return DiffResult.RequiresFullResolve
        }

        val usePixelGeometry = previousBoard.blockersById.isNotEmpty() && newBoard.blockersById.isNotEmpty()
        if (!usePixelGeometry && (previousBoard.board.rows != newBoard.board.rows ||
                previousBoard.board.cols != newBoard.board.cols)
        ) {
            return DiffResult.RequiresFullResolve
        }

        val matchedPrevToNew = LinkedHashMap<Int, Arrow>()
        val newToPrevId = HashMap<Int, Int>(newArrows.size * 2)
        val usedPrevIds = HashSet<Int>()

        for (candidate in newArrows) {
            val match = prevArrows.firstOrNull { prev ->
                prev.id !in usedPrevIds && arrowsMatch(previousBoard, prev, newBoard, candidate, usePixelGeometry)
            } ?: return DiffResult.RequiresFullResolve

            usedPrevIds.add(match.id)
            matchedPrevToNew[match.id] = candidate
            newToPrevId[candidate.id] = match.id
        }

        if (usedPrevIds.size == prevArrows.size) {
            return DiffResult.Unchanged
        }

        val disappearedIds = prevArrows.map { it.id }.filter { it !in usedPrevIds }

        if (!usePixelGeometry) {
            var simBoard: BoardState? = previousBoard.board
            for (removedId in disappearedIds) {
                val next = simBoard?.let { solver.simulateRemoval(it, removedId) }
                if (next == null) return DiffResult.RequiresFullResolve
                simBoard = next
            }
        }

        // Remap surviving arrows, visuals, pixel mask IDs, and blocker graph onto stable previous IDs.
        val remappedArrows = ArrayList<Arrow>(matchedPrevToNew.size)
        val remappedVisuals = LinkedHashMap<Int, DetectedArrowVisual>(matchedPrevToNew.size)
        val remappedBlockers = LinkedHashMap<Int, Set<Int>>(matchedPrevToNew.size)

        for ((prevId, newArrow) in matchedPrevToNew) {
            val stableArrow = newArrow.copy(id = prevId)
            remappedArrows.add(stableArrow)
            val newVisual = newBoard.visuals[newArrow.id]
            if (newVisual != null) {
                remappedVisuals[prevId] = newVisual.copy(arrow = stableArrow)
            }
            if (usePixelGeometry) {
                val mappedBlockers = newBoard.blockersById[newArrow.id]
                    .orEmpty()
                    .mapNotNull { newToPrevId[it] }
                    .toSet()
                remappedBlockers[prevId] = mappedBlockers
            }
        }

        val remappedMask = if (newBoard.compIdMask.isNotEmpty()) {
            IntArray(newBoard.compIdMask.size) { idx ->
                val rawId = newBoard.compIdMask[idx]
                if (rawId > 0) newToPrevId[rawId] ?: 0 else 0
            }
        } else {
            newBoard.compIdMask
        }

        val survivingBoardState = BoardState(
            rows = newBoard.board.rows,
            cols = newBoard.board.cols,
            arrows = remappedArrows
        )
        val updatedDetectedBoard = newBoard.copy(
            board = survivingBoardState,
            visuals = remappedVisuals,
            blockersById = remappedBlockers,
            compIdMask = remappedMask
        )

        val remainingOrdered = previousSolution.orderedArrowIds.filter { it in matchedPrevToNew }
        val freeNow = if (usePixelGeometry) {
            remappedArrows.filter { remappedBlockers[it.id].isNullOrEmpty() }.map { it.id }.toSet()
        } else {
            solver.computeFreeArrows(survivingBoardState).map { it.id }.toSet()
        }
        val blockedNow = remappedArrows.map { it.id }.toSet() - freeNow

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

    private fun arrowsMatch(
        prevBoard: DetectedBoard,
        prev: Arrow,
        newBoard: DetectedBoard,
        cand: Arrow,
        usePixelGeometry: Boolean
    ): Boolean {
        if (prev.direction != cand.direction) return false
        if (usePixelGeometry) {
            val vA = prevBoard.visuals[prev.id] ?: return false
            val vB = newBoard.visuals[cand.id] ?: return false
            val tol = (prevBoard.estimatedStrokeWidthPx * 2.5f).coerceAtLeast(14f)
            return abs(vA.headCenterInBitmap.x - vB.headCenterInBitmap.x) <= tol &&
                abs(vA.headCenterInBitmap.y - vB.headCenterInBitmap.y) <= tol &&
                abs(vA.boundsInBitmap.centerX - vB.boundsInBitmap.centerX) <= tol &&
                abs(vA.boundsInBitmap.centerY - vB.boundsInBitmap.centerY) <= tol
        }
        if (prev.head != cand.head) return false
        val setA = prev.cells.toSet()
        val setB = cand.cells.toSet()
        val intersection = setA.intersect(setB).size
        val union = setA.union(setB).size
        return union > 0 && intersection.toFloat() / union.toFloat() >= 0.7f
    }
}
