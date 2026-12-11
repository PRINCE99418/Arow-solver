package com.example.solver

import java.util.BitSet

/**
 * Pure, unit-testable solver for Arrow Puzzle boards.
 *
 * Rules enforced:
 * - Each arrow occupies one or more cells (straight or snake-like) with a head cell and direction.
 * - An arrow is FREE iff every cell in front of its head, along its direction up to the board edge,
 *   is not occupied by any OTHER remaining arrow.
 * - Removing a free arrow clears all of its occupied cells.
 * - Uses greedy prioritization (preferring moves that immediately unblock the most arrows) combined
 *   with DFS backtracking and dead-state memoization to guarantee finding a valid full order if one exists.
 */
class ArrowSolver {

    /**
     * Returns all grid cells strictly in front of [arrow.head] along [arrow.direction]
     * up to the board boundary.
     */
    fun forwardRay(arrow: Arrow, rows: Int, cols: Int): List<GridCell> {
        val ray = ArrayList<GridCell>()
        var current = arrow.head.step(arrow.direction)
        while (current.row in 0 until rows && current.col in 0 until cols) {
            ray.add(current)
            current = current.step(arrow.direction)
        }
        return ray
    }

    /**
     * Checks whether [arrow] can exit cleanly given the current [board].
     */
    fun isArrowFree(board: BoardState, arrow: Arrow): Boolean {
        val occupiedByOthers = HashSet<GridCell>()
        for (other in board.arrows) {
            if (other.id != arrow.id) {
                occupiedByOthers.addAll(other.cells)
            }
        }
        return forwardRay(arrow, board.rows, board.cols).none { it in occupiedByOthers }
    }

    /**
     * Returns all arrows that are currently safe to tap on [board].
     */
    fun computeFreeArrows(board: BoardState): List<Arrow> {
        if (board.arrows.isEmpty()) return emptyList()
        val cellOwner = HashMap<GridCell, MutableList<Int>>()
        for (arrow in board.arrows) {
            for (cell in arrow.cells) {
                cellOwner.getOrPut(cell) { ArrayList(2) }.add(arrow.id)
            }
        }
        return board.arrows.filter { arrow ->
            forwardRay(arrow, board.rows, board.cols).all { rayCell ->
                val owners = cellOwner[rayCell]
                owners == null || owners.all { it == arrow.id }
            }
        }
    }

    /**
     * Simulates tapping [arrowId]. Returns the updated [BoardState] if the arrow exists and is free,
     * or null if the move is invalid / blocked.
     */
    fun simulateRemoval(board: BoardState, arrowId: Int): BoardState? {
        val target = board.arrowById(arrowId) ?: return null
        if (!isArrowFree(board, target)) return null
        return board.copy(arrows = board.arrows.filter { it.id != arrowId })
    }

    /**
     * Computes a full ordered removal sequence solving [board].
     * Index 0 of [SolveResult.Solved.orderedArrowIds] is the recommended Next Move.
     */
    fun solve(board: BoardState): SolveResult {
        if (board.rows <= 0 || board.cols <= 0 || board.arrows.isEmpty()) {
            return SolveResult.EmptyBoard
        }

        val arrows = board.arrows
        val n = arrows.size
        val indexById = HashMap<Int, Int>(n * 2)
        for (i in arrows.indices) {
            indexById[arrows[i].id] = i
        }

        // Map each cell to the arrow indices occupying it.
        val cellOccupants = HashMap<GridCell, MutableList<Int>>()
        for (i in arrows.indices) {
            for (cell in arrows[i].cells) {
                if (board.isInside(cell)) {
                    cellOccupants.getOrPut(cell) { ArrayList(2) }.add(i)
                }
            }
        }

        // blockers[i] = indices of other arrows occupying at least one cell in front of arrow i's head.
        val blockers = Array(n) { IntArray(0) }
        val dependents = Array(n) { ArrayList<Int>() }

        for (i in arrows.indices) {
            val ray = forwardRay(arrows[i], board.rows, board.cols)
            val blockerSet = LinkedHashSet<Int>()
            for (cell in ray) {
                val owners = cellOccupants[cell] ?: continue
                for (ownerIdx in owners) {
                    if (ownerIdx != i) {
                        blockerSet.add(ownerIdx)
                    }
                }
            }
            blockers[i] = blockerSet.toIntArray()
            for (b in blockerSet) {
                dependents[b].add(i)
            }
        }

        val initialRemaining = BitSet(n).apply { set(0, n) }
        val freeNowIndices = ArrayList<Int>()
        val blockedNowIndices = ArrayList<Int>()
        for (i in 0 until n) {
            if (blockers[i].isEmpty()) {
                freeNowIndices.add(i)
            } else {
                blockedNowIndices.add(i)
            }
        }

        val freeNowIds = freeNowIndices.map { arrows[it].id }.toSet()
        val blockedNowIds = blockedNowIndices.map { arrows[it].id }.toSet()

        if (freeNowIndices.isEmpty()) {
            return SolveResult.NoSolution(
                reason = "All arrows are mutually blocked (no free starting move).",
                freeNow = freeNowIds,
                blockedNow = blockedNowIds
            )
        }

        // Memoized dead states keyed by canonical remaining-arrow BitSet copy.
        val deadStates = HashSet<BitSet>()
        val path = ArrayList<Int>(n)

        fun remainingBlockerCount(arrowIdx: Int, remaining: BitSet): Int {
            var count = 0
            for (b in blockers[arrowIdx]) {
                if (remaining.get(b)) count++
            }
            return count
        }

        fun dfs(remaining: BitSet, remainingCount: Int): Boolean {
            if (remainingCount == 0) return true
            if (deadStates.contains(remaining)) return false

            // Collect all currently free arrows in this state.
            val candidates = ArrayList<Int>()
            var idx = remaining.nextSetBit(0)
            while (idx >= 0) {
                var isFree = true
                for (b in blockers[idx]) {
                    if (remaining.get(b)) {
                        isFree = false
                        break
                    }
                }
                if (isFree) {
                    candidates.add(idx)
                }
                idx = remaining.nextSetBit(idx + 1)
            }

            if (candidates.isEmpty()) {
                deadStates.add(remaining.clone() as BitSet)
                return false
            }

            // Greedy ordering: prefer free arrows that immediately unblock the most arrows,
            // tie-breaking by total remaining dependents, then body size, then deterministic id.
            candidates.sortWith(
                compareByDescending<Int> { cand ->
                    var newlyUnblocked = 0
                    for (dep in dependents[cand]) {
                        if (remaining.get(dep) && remainingBlockerCount(dep, remaining) == 1) {
                            newlyUnblocked++
                        }
                    }
                    newlyUnblocked
                }.thenByDescending { cand ->
                    var activeDeps = 0
                    for (dep in dependents[cand]) {
                        if (remaining.get(dep)) activeDeps++
                    }
                    activeDeps
                }.thenByDescending { cand ->
                    arrows[cand].cells.size
                }.thenBy { cand ->
                    arrows[cand].id
                }
            )

            for (cand in candidates) {
                remaining.clear(cand)
                path.add(arrows[cand].id)

                if (dfs(remaining, remainingCount - 1)) {
                    return true
                }

                path.removeAt(path.lastIndex)
                remaining.set(cand)
            }

            deadStates.add(remaining.clone() as BitSet)
            return false
        }

        val solved = dfs(initialRemaining, n)
        return if (solved) {
            SolveResult.Solved(
                orderedArrowIds = path.toList(),
                freeNow = freeNowIds,
                blockedNow = blockedNowIds
            )
        } else {
            SolveResult.NoSolution(
                reason = "Detected blocking cycle among remaining arrows.",
                freeNow = freeNowIds,
                blockedNow = blockedNowIds
            )
        }
    }

    /**
     * Convenience helper: returns the single best next arrow ID to tap, or null if none.
     */
    fun nextMove(board: BoardState): Int? {
        val result = solve(board)
        return (result as? SolveResult.Solved)?.nextMoveId
    }
}
