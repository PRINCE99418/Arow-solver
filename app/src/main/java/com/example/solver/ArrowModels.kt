package com.example.solver

enum class Direction(val dRow: Int, val dCol: Int, val symbol: String) {
    UP(dRow = -1, dCol = 0, symbol = "↑"),
    DOWN(dRow = 1, dCol = 0, symbol = "↓"),
    LEFT(dRow = 0, dCol = -1, symbol = "←"),
    RIGHT(dRow = 0, dCol = 1, symbol = "→");

    fun opposite(): Direction = when (this) {
        UP -> DOWN
        DOWN -> UP
        LEFT -> RIGHT
        RIGHT -> LEFT
    }
}

data class GridCell(
    val row: Int,
    val col: Int
) {
    fun step(direction: Direction): GridCell = GridCell(row + direction.dRow, col + direction.dCol)
}

/**
 * Models a single straight or snake-like arrow on the puzzle board.
 *
 * @property id Unique identifier for the arrow within a board snapshot.
 * @property cells All grid cells occupied by the arrow (body + head).
 * @property head The tip/head cell from which exit clearance is checked.
 * @property direction Cardinal exit direction of the arrow head.
 */
data class Arrow(
    val id: Int,
    val cells: List<GridCell>,
    val head: GridCell,
    val direction: Direction
)

data class BoardState(
    val rows: Int,
    val cols: Int,
    val arrows: List<Arrow>
) {
    fun isInside(cell: GridCell): Boolean = cell.row in 0 until rows && cell.col in 0 until cols

    fun arrowById(id: Int): Arrow? = arrows.firstOrNull { it.id == id }
}

sealed class SolveResult {
    data class Solved(
        val orderedArrowIds: List<Int>,
        val freeNow: Set<Int>,
        val blockedNow: Set<Int>
    ) : SolveResult() {
        val nextMoveId: Int? get() = orderedArrowIds.firstOrNull()
    }

    data class NoSolution(
        val reason: String,
        val freeNow: Set<Int> = emptySet(),
        val blockedNow: Set<Int> = emptySet(),
        val partialOrder: List<Int> = emptyList()
    ) : SolveResult()

    data object EmptyBoard : SolveResult()
}
