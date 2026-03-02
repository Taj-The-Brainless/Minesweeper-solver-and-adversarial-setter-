package cub.sdt.cads.common

/**
 * Interface for the Setter in a Minesweeper game.
 * The Setter is responsible for maintaining the board state and responding to the Solver's moves.
 * It can dynamically decide the position of bombs as long as it stays consistent with previous responses.
 */
interface Setter {
    /**
     * Responds to the Solver's claim that [pos] contains a bomb.
     */
    fun claimBomb(pos: Pos): IsBombResponse

    /**
     * Responds to the Solver's claim that [pos] is safe.
     */
    fun claimSafe(pos: Pos): IsSafeResponse

    /**
     * Responds to the Solver's claim that no legal bomb assignment exists.
     */
    fun claimNoLegal(): NoLegalAssignmentResponse

    /**
     * Responds to the Solver's claim of insufficient information.
     */
    fun claimInsufficientInfo(): InsufficientInformationResponse

    /**
     * Reveals the state of a particular cell.
     */
    fun reveal(pos: Pos): CellState
}