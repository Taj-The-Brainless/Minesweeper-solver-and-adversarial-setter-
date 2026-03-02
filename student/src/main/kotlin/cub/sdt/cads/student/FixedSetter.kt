package cub.sdt.cads.student

import cub.sdt.cads.common.*
import java.util.Random

/**
 * A [Setter] implementation that uses a fixed board configuration provided at initialization.
 */
open class FixedSetter(val config: GameConfig, val bombs: BombList) : Setter {
    protected val board = Array(config.height) { BooleanArray(config.width) }
    protected val revealed = mutableSetOf<Pos>()

    init {
        for (pos in bombs.bombs) {
            board[pos.y][pos.x] = true
        }
    }

    override fun claimBomb(pos: Pos): IsBombResponse {
        revealed.add(pos)
        return if (board[pos.y][pos.x]) {
            IsBombResponse.Confirmed
        } else {
            IsBombResponse.Denied(bombs)
        }
    }

    override fun claimSafe(pos: Pos): IsSafeResponse {
        revealed.add(pos)
        return if (!board[pos.y][pos.x]) {
            IsSafeResponse.Confirmed(calculateState(pos) as CellState.Safe)
        } else {
            IsSafeResponse.Denied(bombs)
        }
    }

    override fun claimNoLegal(): NoLegalAssignmentResponse = NoLegalAssignmentResponse(bombs)

    override fun claimInsufficientInfo(): InsufficientInformationResponse {
        for (y in 0 until config.height) {
            for (x in 0 until config.width) {
                val pos = Pos(x, y)
                if (pos !in revealed) {
                    val state = calculateState(pos)
                    revealed.add(pos)
                    return InsufficientInformationResponse.Agreed(pos, state)
                }
            }
        }
        throw IllegalStateException("No unrevealed cells")
    }

    override fun reveal(pos: Pos): CellState {
        revealed.add(pos)
        return calculateState(pos)
    }

    protected fun calculateState(pos: Pos): CellState =
        if (board[pos.y][pos.x]) {
            CellState.Bomb
        } else {
            var count = 0
            for (neighbor in config.getNeighbors(pos)) {
                if (board[neighbor.y][neighbor.x]) count++
            }
            CellState.Safe(count)
        }

    companion object {
        /**
         * Returns a random [BombList] based on the provided [config].
         */
        fun randomBombList(config: GameConfig, random: Random = Random()): BombList {
            val allPositions = (0 until config.height).flatMap { y ->
                (0 until config.width).map { x -> Pos(x, y) }
            }.toMutableList()
            allPositions.shuffle(random)
            return BombList(allPositions.take(config.bombCount))
        }

        /**
         * Returns a [FixedSetter] with a random grid based on the provided [config].
         */
        fun random(config: GameConfig, random: Random = Random()): FixedSetter {
            return FixedSetter(config, randomBombList(config, random))
        }
    }
}
