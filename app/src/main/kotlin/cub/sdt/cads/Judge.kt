package cub.sdt.cads

import cub.sdt.cads.common.*
import kotlinx.coroutines.*

/**
 * Result of a Minesweeper game.
 */
sealed interface GameResult {
    /**
     * The Solver has won the game for the given [reason].
     */
    data class SolverWins(val reason: String) : GameResult

    /**
     * The Setter has won the game for the given [reason].
     */
    data class SetterWins(val reason: String) : GameResult

    /**
     * The game is still in progress.
     */
    data object Ongoing : GameResult
}

/**
 * Manages interaction between a [Setter] and a [Solver] and enforces the game rules.
 */
class Judge(
    private val config: GameConfig,
    private val setter: Setter,
    private val solver: Solver,
    private val verbose: Boolean = false
) {
    private val revealedCells = mutableMapOf<Pos, CellState>()
    private var result: GameResult = GameResult.Ongoing
    private val metrics = mutableMapOf<String, Int>()

    private fun incrementMetric(name: String) {
        metrics[name] = metrics.getOrDefault(name, 0) + 1
    }

    fun getMetrics(): Map<String, Int> = metrics.toMap()

    private fun <T> callSolver(block: () -> T): T? {
        return try {
            runBlocking {
                withTimeout(config.timeoutMillis) {
                    val deferred = async(Dispatchers.Default) {
                        block()
                    }
                    deferred.await()
                }
            }
        } catch (_: TimeoutCancellationException) {
            result = GameResult.SetterWins("Solver timed out")
            null
        } catch (e: Exception) {
            result = GameResult.SetterWins("Solver threw an exception: ${e.message}")
            null
        }
    }

    private fun <T> callSetter(block: () -> T): T? {
        return try {
            runBlocking {
                withTimeout(config.timeoutMillis) {
                    val deferred = async(Dispatchers.Default) {
                        block()
                    }
                    deferred.await()
                }
            }
        } catch (_: TimeoutCancellationException) {
            result = GameResult.SolverWins("Setter timed out")
            null
        } catch (e: Exception) {
            result = GameResult.SolverWins("Setter threw an exception: ${e.message}")
            null
        }
    }

    fun playTurn(): GameResult {
        if (result !is GameResult.Ongoing) return result

        val move = callSolver { solver.nextMove() } ?: return result

        if (verbose) {
            println("Solver's move: $move")
        }

        result = when (move) {
            is Move.ClaimSafe -> {
                incrementMetric("ClaimSafe")
                handleClaimSafe(move)
            }
            is Move.ClaimBomb -> {
                incrementMetric("ClaimBomb")
                handleClaimBomb(move)
            }
            is Move.ClaimNoLegalBombAssignment -> {
                incrementMetric("ClaimNoLegal")
                handleClaimNoLegal()
            }
            is Move.ClaimInsufficientInfo -> {
                incrementMetric("ClaimInsufficientInfo")
                handleClaimInsufficientInfo()
            }
        }
        return result
    }

    private fun handleClaimSafe(move: Move.ClaimSafe): GameResult {
        revealedCells[move.pos]?.let { state ->
            if (state is CellState.Bomb) {
                return GameResult.SetterWins("Solver claimed safe on a known bomb at ${move.pos}")
            }
        }

        val response = callSetter { setter.claimSafe(move.pos) } ?: return result
        if (verbose) {
            println("Setter's response to ClaimSafe at ${move.pos}: $response")
        }
        return when (response) {
            is IsSafeResponse.Confirmed -> {
                incrementMetric("SafeConfirmed")
                recordAndTell(move.pos, response.state)
            }
            is IsSafeResponse.Denied -> {
                incrementMetric("SafeDenied")
                handleDenied(response.bombs, move.pos, true)
            }
        }
    }

    private fun handleClaimBomb(move: Move.ClaimBomb): GameResult {
        revealedCells[move.pos]?.let { state ->
            if (state is CellState.Safe) {
                return GameResult.SetterWins("Solver claimed bomb on a known safe cell at ${move.pos}")
            }
        }

        val response = callSetter { setter.claimBomb(move.pos) } ?: return result
        if (verbose) {
            println("Setter's response to ClaimBomb at ${move.pos}: $response")
        }
        return when (response) {
            is IsBombResponse.Confirmed -> {
                incrementMetric("BombConfirmed")
                recordAndTell(move.pos, CellState.Bomb)
            }
            is IsBombResponse.Denied -> {
                incrementMetric("BombDenied")
                handleDenied(response.bombs, move.pos, false)
            }
        }
    }

    private fun recordAndTell(pos: Pos, state: CellState): GameResult {
        if (revealedCells.containsKey(pos) && revealedCells[pos] != state) {
            return GameResult.SolverWins("Setter contradicted earlier response for $pos")
        }
        revealedCells[pos] = state
        incrementMetric("Tell")
        callSolver { solver.tell(pos, state) }
        
        if (revealedCells.size == config.width * config.height) {
            result = GameResult.SolverWins("All cells revealed")
        }
        
        return result // Might have been updated by callSolver or by the check above
    }

    private fun handleDenied(bombs: BombList, pos: Pos, shouldHaveBomb: Boolean): GameResult {
        return if (validateBombList(bombs, pos, shouldHaveBomb)) {
            GameResult.SetterWins("Setter proved $pos is ${if (shouldHaveBomb) "a bomb" else "safe"}")
        } else {
            GameResult.SolverWins("Setter provided invalid bomb list for denial at $pos")
        }
    }

    private fun handleClaimNoLegal(): GameResult {
        val response = callSetter { setter.claimNoLegal() } ?: return result
        incrementMetric("NoLegalResponse")
        if (verbose) {
            println("Setter's response to ClaimNoLegalBombAssignment: $response")
        }
        return if (validateBombList(response.bombs)) {
            GameResult.SetterWins("Setter provided a valid bomb assignment")
        } else {
            GameResult.SolverWins("Setter could not provide a valid bomb assignment")
        }
    }

    private fun handleClaimInsufficientInfo(): GameResult {
        val response = callSetter { setter.claimInsufficientInfo() } ?: return result
        if (verbose) {
            println("Setter's response to ClaimInsufficientInfo: $response")
        }
        return when (response) {
            is InsufficientInformationResponse.Agreed -> {
                incrementMetric("AgreedInsufficient")
                if (revealedCells.containsKey(response.pos)) {
                    return GameResult.SolverWins("Setter agreed to reveal a known cell at ${response.pos}")
                }
                recordAndTell(response.pos, response.state)
            }
            is InsufficientInformationResponse.Contested -> {
                incrementMetric("ContestedInsufficient")
                if (revealedCells.containsKey(response.pos)) {
                    return GameResult.SolverWins("Setter contested a known cell at ${response.pos}")
                }
                val evidence = callSolver { solver.provideInsufficientInfoEvidence(response.pos) } ?: return result
                incrementMetric("Evidence")
                if (verbose) {
                    println("Solver's evidence for ${response.pos}: $evidence")
                }
                if (validateEvidence(evidence, response.pos)) {
                    val state = callSetter { setter.reveal(response.pos) } ?: return result
                    incrementMetric("Reveal")
                    if (verbose) {
                        println("Setter's revelation at ${response.pos}: $state")
                    }
                    recordAndTell(response.pos, state)
                } else {
                    GameResult.SetterWins("Solver failed to provide valid evidence for ${response.pos}")
                }
            }
        }
    }

    private fun validateBombList(bombList: BombList, contestedPos: Pos? = null, mustHaveBomb: Boolean? = null): Boolean {
        if (bombList.bombs.size != config.bombCount) return false
        val bombSet = bombList.bombs.toSet()
        if (bombSet.size != bombList.bombs.size) return false // No duplicates permitted

        for (pos in bombList.bombs) {
            if (pos.x !in 0 until config.width || pos.y !in 0 until config.height) return false
        }

        if (contestedPos != null && mustHaveBomb != null) {
            val hasBomb = bombSet.contains(contestedPos)
            if (hasBomb != mustHaveBomb) return false
        }

        // Check against revealed cells
        for ((pos, state) in revealedCells) {
            when (state) {
                is CellState.Bomb -> {
                    if (!bombSet.contains(pos)) return false
                }
                is CellState.Safe -> {
                    if (bombSet.contains(pos)) return false

                    // Check adjacency count
                    var count = 0
                    for (neighbor in config.getNeighbors(pos)) {
                        if (bombSet.contains(neighbor)) count++
                    }
                    if (count != state.adjacent) return false
                }
            }
        }
        return true
    }

    private fun validateEvidence(evidence: Evidence, pos: Pos): Boolean {
        return validateBombList(evidence.withBomb, pos, true) &&
               validateBombList(evidence.withoutBomb, pos, false)
    }
}
