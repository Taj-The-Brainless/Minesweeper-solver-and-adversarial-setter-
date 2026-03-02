package cub.sdt.cads.common

/**
 * Represents a move made by the Solver.
 */
sealed interface Move {
    /**
     * Claims that the cell at [pos] contains a bomb.
     */
    data class ClaimBomb(val pos: Pos) : Move

    /**
     * Claims that the cell at [pos] is safe.
     */
    data class ClaimSafe(val pos: Pos) : Move

    /**
     * Claims that there is no valid bomb assignment that satisfies the current revealed information.
     */
    data object ClaimNoLegalBombAssignment : Move

    /**
     * Claims that there is insufficient information to determine the state of any unrevealed cell.
     */
    data object ClaimInsufficientInfo : Move
}

/**
 * Response from the Setter after the Solver claims a bomb.
 */
sealed interface IsBombResponse {
    /**
     * The Setter confirms that the cell contains a bomb.
     */
    data object Confirmed : IsBombResponse

    /**
     * The Setter denies that the cell contains a bomb and provides a valid bomb list.
     */
    data class Denied(val bombs: BombList) : IsBombResponse
}

/**
 * Response from the Setter after the Solver claims a cell is safe.
 */
sealed interface IsSafeResponse {
    /**
     * The Setter confirms that the cell is safe and provides its state.
     */
    data class Confirmed(val state: CellState.Safe) : IsSafeResponse

    /**
     * The Setter denies that the cell is safe and provides a valid bomb list.
     */
    data class Denied(val bombs: BombList) : IsSafeResponse
}

/**
 * Response from the Setter after the Solver claims no legal bomb assignment exists.
 */
data class NoLegalAssignmentResponse(val bombs: BombList)

/**
 * Response from the Setter after the Solver claims insufficient information.
 */
sealed interface InsufficientInformationResponse {
    /**
     * The Setter agrees that there is insufficient information and reveals a cell.
     */
    data class Agreed(val pos: Pos, val state: CellState) : InsufficientInformationResponse

    /**
     * The Setter contests the claim and asks the Solver for evidence regarding [pos].
     */
    data class Contested(val pos: Pos) : InsufficientInformationResponse
}

/**
 * Evidence provided by the Solver to prove that a particular cell's state is indeterminate.
 *
 * This is returned in response to the Setter contesting an Insufficient Information claim,
 * which contains a specific position.  This position must contain a bomb in the `withBomb`
 * list and not contain a bomb in the `withoutBomb` list.
 */
data class Evidence(val withBomb: BombList, val withoutBomb: BombList)