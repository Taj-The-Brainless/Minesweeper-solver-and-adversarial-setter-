package cub.sdt.cads.common

/**
 * Interface for the Solver in a Minesweeper game.
 * The Solver is responsible for identifying bomb positions and making moves based on revealed information.
 */
interface Solver {
    /**
     * Determines the next move to be made by the Solver.
     */
    fun nextMove(): Move

    /**
     * Informs the Solver about the revealed state of a cell.
     */
    fun tell(pos: Pos, state: CellState)

    /**
     * Provides evidence that the state of [pos] is indeterminate.
     * Evidence consists of two valid bomb assignments: one where [pos] has a bomb, and one where it doesn't.
     */
    fun provideInsufficientInfoEvidence(pos: Pos): Evidence
}