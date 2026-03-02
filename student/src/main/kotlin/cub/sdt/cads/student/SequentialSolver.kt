package cub.sdt.cads.student

import cub.sdt.cads.common.*

/**
 * A simple [Solver] implementation that scans the board sequentially from top-left to bottom-right.
 * It always claims cells as safe without performing any logic.
 */
class SequentialSolver(private val config: GameConfig) : Solver {
    private var index = 0

    override fun nextMove() = Move.ClaimSafe(Pos(index % config.width, index / config.width))

    override fun tell(pos: Pos, state: CellState) { index++ }

    override fun provideInsufficientInfoEvidence(pos: Pos) =
        throw NotImplementedError("SequentialSolver does not support providing evidence")
}
