package com.example.solver

import java.util.BitSet

/**
 * Pure, unit-testable solver for Arrow Puzzle boards.
 *
 * Supports TWO input modes:
 * 1. Grid-based [BoardState] (straight or snake-like arrows on a discrete grid).
 * 2. Direct pixel-ray blocker graph [solveFromBlockerGraph] for high-density boards
 *    (50 to 300+ arrows like Hard Level 43) without grid quantization drift.
 *
 * Rules enforced:
 * - An arrow is FREE iff no other remaining arrow occupies any cell/pixel along its forward ray
 *   from its arrowhead to the board boundary.
 * - Uses greedy unblock prioritization (preferring free arrows that immediately unlock the most
 *   blocked arrows) combined with DFS backtracking and dead-state memoization.
 */
class ArrowSolver {

    fun forwardRay(arrow: Arrow, rows: Int, cols: Int): List<GridCell> {
        val ray = ArrayList<GridCell>()
        var current = arrow.head.step(arrow.direction)
        while (current.row in 0 until rows && current.col in 0 until cols) {
            ray.add(current)
            current = current.step(arrow.direction)
        }
        return ray
    }

    fun isArrowFree(board: BoardState, arrow: Arrow): Boolean {
        val occupiedByOthers = HashSet<GridCell>()
        for (other in board.arrows) {
            if (other.id != arrow.id) {
                occupiedByOthers.addAll(other.cells)
            }
        }
        return forwardRay(arrow, board.rows, board.cols).none { it in occupiedByOthers }
    }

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

    fun simulateRemoval(board: BoardState, arrowId: Int): BoardState? {
        val target = board.arrowById(arrowId) ?: return null
        if (!isArrowFree(board, target)) return null
        return board.copy(arrows = board.arrows.filter { it.id != arrowId })
    }

    fun solve(board: BoardState): SolveResult {
        if (board.rows <= 0 || board.cols <= 0 || board.arrows.isEmpty()) {
            return SolveResult.EmptyBoard
        }

        val arrows = board.arrows
        val cellOccupants = HashMap<GridCell, MutableList<Int>>()
        for (arrow in arrows) {
            for (cell in arrow.cells) {
                if (board.isInside(cell)) {
                    cellOccupants.getOrPut(cell) { ArrayList(2) }.add(arrow.id)
                }
            }
        }

        val blockersById = LinkedHashMap<Int, Set<Int>>(arrows.size * 2)
        val weightById = HashMap<Int, Int>(arrows.size * 2)
        for (arrow in arrows) {
            val blockerSet = LinkedHashSet<Int>()
            for (cell in forwardRay(arrow, board.rows, board.cols)) {
                val owners = cellOccupants[cell] ?: continue
                for (ownerId in owners) {
                    if (ownerId != arrow.id) {
                        blockerSet.add(ownerId)
                    }
                }
            }
            blockersById[arrow.id] = blockerSet
            weightById[arrow.id] = arrow.cells.size
        }

        return solveFromBlockerGraph(
            arrowIds = arrows.map { it.id },
            blockersById = blockersById,
            weightById = weightById
        )
    }

    /**
     * Solves directly from a precomputed blocker dependency graph (used by both the grid solver
     * and the pixel-exact ray-casting vision engine).
     *
     * Because removing any arrow can only remove blockers (never add new blockers), a greedy
     * priority topological peeling pass + DFS backtracking with memoization solves 100-300+ arrow
     * boards in a few milliseconds and handles partial solutions gracefully if an interior cycle
     * exists from visual occlusion.
     */
    fun solveFromBlockerGraph(
        arrowIds: List<Int>,
        blockersById: Map<Int, Set<Int>>,
        weightById: Map<Int, Int> = emptyMap()
    ): SolveResult {
        if (arrowIds.isEmpty()) return SolveResult.EmptyBoard

        val n = arrowIds.size
        val indexById = HashMap<Int, Int>(n * 2)
        for (i in arrowIds.indices) {
            indexById[arrowIds[i]] = i
        }

        val blockers = Array(n) { IntArray(0) }
        val dependents = Array(n) { ArrayList<Int>() }

        for (i in arrowIds.indices) {
            val id = arrowIds[i]
            val rawBlockers = blockersById[id].orEmpty()
            val mapped = ArrayList<Int>(rawBlockers.size)
            for (bId in rawBlockers) {
                val bIdx = indexById[bId]
                if (bIdx != null && bIdx != i) {
                    mapped.add(bIdx)
                    dependents[bIdx].add(i)
                }
            }
            blockers[i] = mapped.toIntArray()
        }

        val freeNowIds = LinkedHashSet<Int>()
        val blockedNowIds = LinkedHashSet<Int>()
        for (i in 0 until n) {
            if (blockers[i].isEmpty()) {
                freeNowIds.add(arrowIds[i])
            } else {
                blockedNowIds.add(arrowIds[i])
            }
        }

        if (freeNowIds.isEmpty()) {
            return SolveResult.NoSolution(
                reason = "All arrows are mutually blocked (no free starting move).",
                freeNow = freeNowIds,
                blockedNow = blockedNowIds
            )
        }

        // Fast exact greedy-unblock peeling + DFS backtracking with dead-state memoization.
        // Because blocker removal is monotone, peeling all free arrows in greedy unblock order
        // finds a full solution in O(N^2) whenever the dependency graph is acyclic, and DFS
        // verifies any remaining subgraph safely with a step cap so large boards never hang.
        val initialRemaining = BitSet(n).apply { set(0, n) }
        val deadStates = HashSet<BitSet>()
        val path = ArrayList<Int>(n)
        var bestPartialPath = emptyList<Int>()
        var dfsSteps = 0
        val maxDfsSteps = 4000

        fun remainingBlockerCount(arrowIdx: Int, remaining: BitSet): Int {
            var count = 0
            for (b in blockers[arrowIdx]) {
                if (remaining.get(b)) count++
            }
            return count
        }

        fun dfs(remaining: BitSet, remainingCount: Int): Boolean {
            if (remainingCount == 0) return true
            if (path.size > bestPartialPath.size) {
                bestPartialPath = path.toList()
            }
            if (++dfsSteps > maxDfsSteps) return false
            if (deadStates.contains(remaining)) return false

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
                if (isFree) candidates.add(idx)
                idx = remaining.nextSetBit(idx + 1)
            }

            if (candidates.isEmpty()) {
                deadStates.add(remaining.clone() as BitSet)
                return false
            }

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
                    weightById[arrowIds[cand]] ?: 1
                }.thenBy { cand ->
                    arrowIds[cand]
                }
            )

            for (cand in candidates) {
                remaining.clear(cand)
                path.add(arrowIds[cand])
                if (dfs(remaining, remainingCount - 1)) {
                    return true
                }
                path.removeAt(path.lastIndex)
                remaining.set(cand)
                if (dfsSteps > maxDfsSteps) break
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
                reason = "Detected blocking cycle among remaining arrows (${bestPartialPath.size}/$n peeled).",
                freeNow = freeNowIds,
                blockedNow = blockedNowIds,
                partialOrder = bestPartialPath
            )
        }
    }

    fun nextMove(board: BoardState): Int? {
        val result = solve(board)
        return (result as? SolveResult.Solved)?.nextMoveId
    }
}
