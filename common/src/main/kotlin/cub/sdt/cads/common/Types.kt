package cub.sdt.cads.common

/**
 * Represents a position on the Minesweeper board.
 */
data class Pos(val x: Int, val y: Int)

/**
 * Represents the state of a revealed cell.
 */
sealed interface CellState {
    /**
     * The cell contains a bomb.
     */
    data object Bomb : CellState

    /**
     * The cell is safe and contains the number of adjacent bombs.
     */
    data class Safe(val adjacent: Int): CellState
}

/**
 * A list of bomb positions, used to represent a complete board configuration.
 */
data class BombList(val bombs: List<Pos>)

/**
 * Configuration for the Minesweeper game.
 */
data class GameConfig(val width: Int, val height: Int, val bombCount: Int, val timeoutMillis: Long = 1000L) {
    /**
     * Returns a list of valid neighbor positions for the given [pos].
     */
    fun getNeighbors(pos: Pos): List<Pos> {
        val neighbors = mutableListOf<Pos>()
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = pos.x + dx
                val ny = pos.y + dy
                if (nx in 0 until width && ny in 0 until height) {
                    neighbors.add(Pos(nx, ny))
                }
            }
        }
        return neighbors
    }
}


