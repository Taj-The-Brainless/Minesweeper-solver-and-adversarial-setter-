package cub.sdt.cads.student

import cub.sdt.cads.common.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.RepeatedTest

class MinesweeperTests {

    private val std = GameConfig(10, 10, 10, 100L)
    private val small = GameConfig(5, 5, 3, 100L)

    // MINI JUDGE
    // A self-contained game runner so we don't need the app module.
    // Returns "solver" or "setter" depending on who wins, or "draw" if max turns hit.

    sealed interface Result {
        object SolverWins : Result
        data class SetterWins(val reason: String) : Result
        object Draw : Result
    }

    private fun playGame(config: GameConfig, setter: Setter, solver: Solver): Result {
        val revealed = mutableMapOf<Pos, CellState>()
        val maxTurns = config.width * config.height * 2

        fun validateBombList(bombs: BombList, forceAt: Pos? = null, mustBeBomb: Boolean? = null): Boolean {
            if (bombs.bombs.size != config.bombCount) return false
            val bombSet = bombs.bombs.toSet()
            if (bombSet.size != bombs.bombs.size) return false
            for (pos in bombs.bombs) {
                if (pos.x !in 0 until config.width || pos.y !in 0 until config.height) return false
            }
            if (forceAt != null && mustBeBomb != null) {
                if (bombSet.contains(forceAt) != mustBeBomb) return false
            }
            for ((pos, state) in revealed) {
                when (state) {
                    is CellState.Bomb -> if (!bombSet.contains(pos)) return false
                    is CellState.Safe -> {
                        if (bombSet.contains(pos)) return false
                        val adj = config.getNeighbors(pos).count { it in bombSet }
                        if (adj != state.adjacent) return false
                    }
                }
            }
            return true
        }

        fun recordAndTell(pos: Pos, state: CellState): Result? {
            if (revealed.containsKey(pos) && revealed[pos] != state)
                return Result.SolverWins // setter contradicted itself
            revealed[pos] = state
            solver.tell(pos, state)
            if (revealed.size == config.width * config.height)
                return Result.SolverWins
            return null
        }

        repeat(maxTurns) {
            val move = solver.nextMove()

            val turnResult: Result? = when (move) {
                is Move.ClaimSafe -> {
                    val response = setter.claimSafe(move.pos)
                    when (response) {
                        is IsSafeResponse.Confirmed -> recordAndTell(move.pos, response.state)
                        is IsSafeResponse.Denied ->
                            if (validateBombList(response.bombs, move.pos, true))
                                Result.SetterWins("Setter proved ${move.pos} is a bomb")
                            else Result.SolverWins // setter gave invalid proof
                    }
                }
                is Move.ClaimBomb -> {
                    val response = setter.claimBomb(move.pos)
                    when (response) {
                        is IsBombResponse.Confirmed -> recordAndTell(move.pos, CellState.Bomb)
                        is IsBombResponse.Denied ->
                            if (validateBombList(response.bombs, move.pos, false))
                                Result.SetterWins("Setter proved ${move.pos} is safe")
                            else Result.SolverWins
                    }
                }
                is Move.ClaimNoLegalBombAssignment -> {
                    val response = setter.claimNoLegal()
                    if (validateBombList(response.bombs))
                        Result.SetterWins("Setter provided valid bomb list")
                    else Result.SolverWins
                }
                is Move.ClaimInsufficientInfo -> {
                    val response = setter.claimInsufficientInfo()
                    when (response) {
                        is InsufficientInformationResponse.Agreed ->
                            recordAndTell(response.pos, response.state)
                        is InsufficientInformationResponse.Contested -> {
                            val evidence = solver.provideInsufficientInfoEvidence(response.pos)
                            val valid = validateBombList(evidence.withBomb, response.pos, true) &&
                                        validateBombList(evidence.withoutBomb, response.pos, false)
                            if (valid) {
                                val state = setter.reveal(response.pos)
                                recordAndTell(response.pos, state)
                            } else {
                                Result.SetterWins("Solver failed to prove ${response.pos} is ambiguous")
                            }
                        }
                    }
                }
            }

            if (turnResult != null) return turnResult
        }
        return Result.Draw
    }


    // INTEGRATION: full games

    @RepeatedTest(20)
    fun `solver wins against fixed setter on random board`() {
        val setter = FixedSetter.random(std)
        val solver = SmartSolver(std)
        assertTrue(playGame(std, setter, solver) is Result.SolverWins)
    }

    @RepeatedTest(10)
    fun `solver wins against dynamic setter`() {
        val setter = DynamicSetter(std)
        val solver = SmartSolver(std)
        assertTrue(playGame(std, setter, solver) is Result.SolverWins)
    }

    @Test
    fun `sequential solver loses against dynamic setter`() {
        val setter = DynamicSetter(std)
        val solver = SequentialSolver(std)
        assertTrue(playGame(std, setter, solver) is Result.SetterWins)
    }

    @RepeatedTest(10)
    fun `solver wins on small 5x5 board`() {
        val setter = FixedSetter.random(small)
        val solver = SmartSolver(small)
        assertTrue(playGame(small, setter, solver) is Result.SolverWins)
    }

    // UNIT: SmartSolver constraint logic

    @Test
    fun `solver claims insufficient info on fresh board`() {
        val solver = SmartSolver(std)
        assertTrue(solver.nextMove() is Move.ClaimInsufficientInfo)
    }

    @Test
    fun `solver deduces all neighbors safe when cell is zero`() {
        val solver = SmartSolver(small)
        solver.tell(Pos(2, 2), CellState.Safe(0))

        val expected = setOf(
            Pos(1,1), Pos(2,1), Pos(3,1),
            Pos(1,2),           Pos(3,2),
            Pos(1,3), Pos(2,3), Pos(3,3)
        )
        val claimed = mutableSetOf<Pos>()
        repeat(8) {
            val move = solver.nextMove()
            assertTrue(move is Move.ClaimSafe, "Expected ClaimSafe but got $move")
            claimed.add((move as Move.ClaimSafe).pos)
        }
        assertEquals(expected, claimed)
    }

    @Test
    fun `solver deduces bombs when count equals unrevealed neighbor count`() {
        val config = GameConfig(3, 3, 2, 100L)
        val solver = SmartSolver(config)

        solver.tell(Pos(2, 2), CellState.Safe(0))
        solver.tell(Pos(0, 0), CellState.Safe(2))

        // Drain safe moves from the zero cell first
        val moves = mutableListOf<Move>()
        repeat(config.width * config.height) {
            val m = solver.nextMove()
            moves.add(m)
            if (m is Move.ClaimSafe) solver.tell(m.pos, CellState.Safe(0))
            if (m is Move.ClaimInsufficientInfo) return@repeat
        }

        assertTrue(moves.any { it is Move.ClaimBomb },
            "Solver should deduce bombs via count==size rule")
    }

    @Test
    fun `solver applies subset rule`() {
        val config = GameConfig(5, 5, 2, 100L)
        val solver = SmartSolver(config)
        // (0,1)=Safe(1) neighbors: (0,0),(1,0),(1,1),(0,2),(1,2)
        // (0,0)=Safe(1) neighbors (after (0,1) revealed): (1,0),(1,1)
        // Subset {(1,0),(1,1)} ⊆ {(0,0),(1,0),(1,1),(0,2),(1,2)}
        // Diff = {(0,0),(0,2),(1,2)}, diff count = 0 → all safe
        solver.tell(Pos(0, 1), CellState.Safe(1))
        solver.tell(Pos(0, 0), CellState.Safe(1))
        val move = solver.nextMove()
        assertFalse(move is Move.ClaimInsufficientInfo,
            "Solver should deduce via subset rule instead of claiming insufficient info")
    }

    // UNIT: DynamicSetter behavior


    @Test
    fun `dynamic setter denies claim safe on fresh board`() {
        val setter = DynamicSetter(std)
        assertTrue(setter.claimSafe(Pos(5, 5)) is IsSafeResponse.Denied,
            "Fresh board: setter can always put a bomb anywhere")
    }

    @Test
    fun `dynamic setter denies claim bomb on fresh board`() {
        val setter = DynamicSetter(std)
        assertTrue(setter.claimBomb(Pos(5, 5)) is IsBombResponse.Denied,
            "Fresh board: setter can always avoid any single cell")
    }

    @Test
    fun `denied bomb list from setter is structurally valid`() {
        val setter = DynamicSetter(std)
        val response = setter.claimSafe(Pos(0, 0))
        assertTrue(response is IsSafeResponse.Denied)
        val bombs = (response as IsSafeResponse.Denied).bombs
        assertEquals(std.bombCount, bombs.bombs.size)
        assertEquals(bombs.bombs.toSet().size, bombs.bombs.size) // no duplicates
        for (pos in bombs.bombs) {
            assertTrue(pos.x in 0 until std.width && pos.y in 0 until std.height)
        }
    }

    @Test
    fun `dynamic setter contests insufficient info when deduction exists`() {
        val config = GameConfig(5, 5, 1, 100L)
        val setter = DynamicSetter(config)
        
        val solver = SmartSolver(config)
        val result = playGame(config, setter, solver)
        assertTrue(result is Result.SolverWins,
            "5x5 with 1 bomb is always solvable — setter contesting should not prevent this")
    }

    
    // EDGE CASES

    @RepeatedTest(5)
    fun `solver wins on minimal 2x2 board`() {
        val config = GameConfig(2, 2, 1, 100L)
        assertTrue(playGame(config, FixedSetter.random(config), SmartSolver(config)) is Result.SolverWins)
    }

    @RepeatedTest(5)
    fun `solver handles board with almost all bombs`() {
        val config = GameConfig(5, 5, 24, 100L)
        assertTrue(playGame(config, FixedSetter.random(config), SmartSolver(config)) is Result.SolverWins)
    }

    @Test
    fun `solver wins on zero bomb board`() {
        val config = GameConfig(5, 5, 0, 100L)
        val setter = FixedSetter(config, BombList(emptyList()))
        assertTrue(playGame(config, setter, SmartSolver(config)) is Result.SolverWins)
    }

    @RepeatedTest(3)
    fun `solver wins on 3x3 with 1 bomb`() {
        val config = GameConfig(3, 3, 1, 100L)
        assertTrue(playGame(config, DynamicSetter(config), SmartSolver(config)) is Result.SolverWins)
    }
}