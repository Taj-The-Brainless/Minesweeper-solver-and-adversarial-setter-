package cub.sdt.cads

import cub.sdt.cads.common.*
import cub.sdt.cads.student.FixedSetter
import cub.sdt.cads.student.SequentialSolver
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail

class JudgeTests {

    @Test
    fun testSmallGame() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        val solver = SequentialSolver(config)
        val judge = Judge(config, setter, solver)

        var result: GameResult = GameResult.Ongoing
        var turnCount = 0
        while (result is GameResult.Ongoing && turnCount < 10) {
            result = judge.playTurn()
            turnCount++
        }
        
        assertEquals(5, turnCount)
        assertTrue(result is GameResult.SetterWins)
        assertEquals("Setter proved Pos(x=1, y=1) is a bomb", (result as GameResult.SetterWins).reason)
    }

    @Test
    fun testJudgeContradiction() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        
        val lyingSetter = object : Setter by FixedSetter(config, bombs) {
            override fun claimSafe(pos: Pos): IsSafeResponse {
                if (pos == Pos(0, 0)) return IsSafeResponse.Confirmed(CellState.Safe(5)) // Lie: 5 bombs around (0,0)
                return FixedSetter(config, bombs).claimSafe(pos)
            }
        }
        
        val solver = object : Solver by SequentialSolver(config) {
            private var moveCount = 0
            override fun nextMove(): Move {
                return if (moveCount++ == 0) Move.ClaimSafe(Pos(0, 0)) else Move.ClaimSafe(Pos(1, 1))
            }
        }
        
        val judge = Judge(config, lyingSetter, solver)
        
        // Turn 1: Solver claims (0,0) is safe. Setter says 5 bombs. Judge records (0,0) -> Safe(5)
        val res1 = judge.playTurn() 
        assertEquals(GameResult.Ongoing, res1)
        
        // Turn 2: Solver claims (1,1) is safe. Setter denies and provides a BombList.
        // The BombList must be consistent with (0,0) having 5 bombs.
        // But there's only 1 bomb in total (bombCount=1).
        val result2 = judge.playTurn()
        
        assertTrue(result2 is GameResult.SolverWins)
        assertTrue((result2 as GameResult.SolverWins).reason.contains("Setter provided invalid bomb list"))
    }

    @Test
    fun testSolverClaimBombContradiction() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val solver = object : Solver by SequentialSolver(config) {
            private var moveCount = 0
            override fun nextMove(): Move {
                return when (moveCount++) {
                    0 -> Move.ClaimSafe(Pos(0, 0))
                    1 -> Move.ClaimBomb(Pos(0, 0)) // Contradiction: (0,0) is already known to be safe
                    else -> fail("Should not reach here")
                }
            }
        }
        
        val judge = Judge(config, setter, solver)
        judge.playTurn() // Turn 1: (0,0) is Safe(1)
        val result = judge.playTurn() // Turn 2: ClaimBomb(0,0)
        
        assertTrue(result is GameResult.SetterWins)
        assertTrue((result as GameResult.SetterWins).reason.contains("Solver claimed bomb on a known safe cell"))
    }

    @Test
    fun testSolverClaimSafeContradiction() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val solver = object : Solver by SequentialSolver(config) {
            private var moveCount = 0
            override fun nextMove(): Move {
                return when (moveCount++) {
                    0 -> Move.ClaimBomb(Pos(1, 1))
                    1 -> Move.ClaimSafe(Pos(1, 1)) // Contradiction: (1,1) is already known to be bomb
                    else -> fail("Should not reach here")
                }
            }
        }
        
        val judge = Judge(config, setter, solver)
        judge.playTurn() // Turn 1: (1,1) is Bomb
        val result = judge.playTurn() // Turn 2: ClaimSafe(1,1)
        
        assertTrue(result is GameResult.SetterWins)
        assertTrue((result as GameResult.SetterWins).reason.contains("Solver claimed safe on a known bomb"))
    }

    @Test
    fun testSetterContradiction() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        
        val lyingSetter = object : Setter by FixedSetter(config, bombs) {
            private var callCount = 0
            override fun claimSafe(pos: Pos): IsSafeResponse {
                return if (pos == Pos(0, 0)) {
                    if (callCount++ == 0) IsSafeResponse.Confirmed(CellState.Safe(1)) else IsSafeResponse.Confirmed(CellState.Safe(2))
                } else {
                    FixedSetter(config, bombs).claimSafe(pos)
                }
            }
        }
        
        val solver = object : Solver by SequentialSolver(config) {
            private var moveCount = 0
            override fun nextMove(): Move {
                return Move.ClaimSafe(Pos(0, 0))
            }
        }
        
        val judge = Judge(config, lyingSetter, solver)
        judge.playTurn() // Turn 1: (0,0) is Safe(1)
        val result = judge.playTurn() // Turn 2: (0,0) is Safe(2) -> CONTRADICTION
        
        assertTrue(result is GameResult.SolverWins)
        assertTrue((result as GameResult.SolverWins).reason.contains("Setter contradicted earlier response"))
    }

    @Test
    fun testClaimNoLegalAssignmentWins() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove() = Move.ClaimNoLegalBombAssignment
        }
        
        val judge = Judge(config, setter, solver)
        val result = judge.playTurn()
        
        assertTrue(result is GameResult.SetterWins)
        assertTrue((result as GameResult.SetterWins).reason.contains("Setter provided a valid bomb assignment"))
    }

    @Test
    fun testClaimNoLegalAssignmentLoses() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val lyingSetter = object : Setter by FixedSetter(config, bombs) {
            override fun claimNoLegal(): NoLegalAssignmentResponse = NoLegalAssignmentResponse(BombList(emptyList())) // Invalid: only 0 bombs, need 1
        }
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove() = Move.ClaimNoLegalBombAssignment
        }
        
        val judge = Judge(config, lyingSetter, solver)
        val result = judge.playTurn()
        
        assertTrue(result is GameResult.SolverWins)
        assertTrue((result as GameResult.SolverWins).reason.contains("Setter could not provide a valid bomb assignment"))
    }

    @Test
    fun testSolverException() {
        val config = GameConfig(3, 3, 1)
        val setter = FixedSetter(config, BombList(listOf(Pos(1, 1))))
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove() = throw RuntimeException("Solver crash")
        }
        
        val judge = Judge(config, setter, solver)
        val result = judge.playTurn()
        
        assertTrue(result is GameResult.SetterWins)
        assertTrue((result as GameResult.SetterWins).reason.contains("Solver threw an exception: Solver crash"))
    }

    @Test
    fun testInsufficientInfoAgreed() {
        val config = GameConfig(3, 3, 1)
        val setter = FixedSetter(config, BombList(listOf(Pos(1, 1))))
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove() = Move.ClaimInsufficientInfo
        }
        
        val judge = Judge(config, setter, solver)
        val result = judge.playTurn()
        
        assertEquals(GameResult.Ongoing, result)
    }

    @Test
    fun testInsufficientInfoContestedSuccess() {
        val config = GameConfig(3, 3, 1)
        val setter = object : Setter by FixedSetter(config, BombList(listOf(Pos(1, 1)))) {
            override fun claimInsufficientInfo() = InsufficientInformationResponse.Contested(Pos(0, 0))
        }
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove() = Move.ClaimInsufficientInfo
            override fun provideInsufficientInfoEvidence(pos: Pos): Evidence {
                return Evidence(
                    BombList(listOf(Pos(0, 0))), // total 1 bomb
                    BombList(listOf(Pos(1, 1)))  // total 1 bomb
                )
            }
        }
        
        val judge = Judge(config, setter, solver)
        val result = judge.playTurn()
        
        assertEquals(GameResult.Ongoing, result)
    }

    @Test
    fun testInsufficientInfoContestedFailure() {
        val config = GameConfig(3, 3, 1)
        val setter = object : Setter by FixedSetter(config, BombList(listOf(Pos(1, 1)))) {
            override fun claimInsufficientInfo() = InsufficientInformationResponse.Contested(Pos(0, 0))
        }
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove() = Move.ClaimInsufficientInfo
            override fun provideInsufficientInfoEvidence(pos: Pos): Evidence {
                return Evidence(
                    BombList(listOf(Pos(1, 1))), // without bomb at (0,0) - VALID
                    BombList(listOf(Pos(1, 1)))  // also without bomb at (0,0) - INVALID for withBomb
                )
            }
        }
        
        val judge = Judge(config, setter, solver)
        val result = judge.playTurn()
        
        assertTrue(result is GameResult.SetterWins)
        assertTrue((result as GameResult.SetterWins).reason.contains("Solver failed to provide valid evidence"))
    }

    @Test
    fun testSolverTimeout() {
        val config = GameConfig(3, 3, 1)
        val setter = FixedSetter(config, BombList(listOf(Pos(1, 1))))
        val slowSolver = object : Solver by SequentialSolver(config) {
            override fun nextMove(): Move {
                Thread.sleep(200)
                return Move.ClaimSafe(Pos(0, 0))
            }
        }
        val judge = Judge(config.copy(timeoutMillis = 100L), setter, slowSolver)
        val result = judge.playTurn()
        assertTrue(result is GameResult.SetterWins)
        assertTrue((result as GameResult.SetterWins).reason.contains("Solver timed out"))
    }

    @Test
    fun testSetterTimeout() {
        val config = GameConfig(3, 3, 1)
        val slowSetter = object : Setter by FixedSetter(config, BombList(listOf(Pos(1, 1)))) {
            override fun claimSafe(pos: Pos): IsSafeResponse {
                Thread.sleep(200)
                return IsSafeResponse.Confirmed(CellState.Safe(0))
            }
        }
        val solver = SequentialSolver(config)
        val judge = Judge(config.copy(timeoutMillis = 100L), slowSetter, solver)
        val result = judge.playTurn()
        assertTrue(result is GameResult.SolverWins)
        assertTrue((result as GameResult.SolverWins).reason.contains("Setter timed out"))
    }

    @Test
    fun testSetterException() {
        val config = GameConfig(3, 3, 1)
        val buggySetter = object : Setter by FixedSetter(config, BombList(listOf(Pos(1, 1)))) {
            override fun claimSafe(pos: Pos): IsSafeResponse {
                throw RuntimeException("Setter crashed")
            }
        }
        val solver = SequentialSolver(config)
        val judge = Judge(config, buggySetter, solver)
        val result = judge.playTurn()
        assertTrue(result is GameResult.SolverWins)
        assertTrue((result as GameResult.SolverWins).reason.contains("Setter threw an exception: Setter crashed"))
    }

    @Test
    fun testVerboseOutput() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        val solver = SequentialSolver(config)
        // This test mainly verifies that it doesn't crash with verbose = true
        // and provides coverage for the new code paths.
        val judge = Judge(config, setter, solver, verbose = true)
        judge.playTurn()
    }

    @Test
    fun testInsufficientInfoContestedKnownCell() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        
        var nextMoveToMake: Move = Move.ClaimSafe(Pos(0, 0))
        
        val setter = object : Setter by FixedSetter(config, bombs) {
            override fun claimInsufficientInfo() = InsufficientInformationResponse.Contested(Pos(0, 0))
        }
        val solver = object : Solver by SequentialSolver(config) {
            override fun nextMove(): Move = nextMoveToMake
        }
        
        val judge = Judge(config, setter, solver)
        // First turn: solver claims (0,0) is safe, setter confirms.
        var result = judge.playTurn()
        assertEquals(GameResult.Ongoing, result)
        
        // Now (0,0) is in revealedCells.
        nextMoveToMake = Move.ClaimInsufficientInfo
        
        // Second turn: solver claims insufficient info, setter contests (0,0).
        result = judge.playTurn()
        
        assertTrue(result is GameResult.SolverWins)
        assertTrue((result as GameResult.SolverWins).reason.contains("Setter contested a known cell"))
    }

    @Test
    fun testAllCellsRevealedSolverWins() {
        val config = GameConfig(1, 1, 0)
        val bombs = BombList(emptyList())
        val setter = FixedSetter(config, bombs)
        val solver = SequentialSolver(config)
        val judge = Judge(config, setter, solver)

        // On a 1x1 board with 0 bombs, claiming (0,0) safe should reveal all cells.
        val result = judge.playTurn()
        
        assertTrue(result is GameResult.SolverWins, "Result should be SolverWins, but was $result")
        assertEquals("All cells revealed", (result as GameResult.SolverWins).reason)
    }

    @Test
    fun testDuplicateBombsSetterLoses() {
        val config = GameConfig(3, 3, 2)
        // Setter provides two bombs at (1,1) but config says 2 bombs needed.
        // Even if config said 1 bomb, it should lose if duplicates are not allowed.
        val bombs = BombList(listOf(Pos(1, 1), Pos(1, 1)))
        val lyingSetter = object : Setter by FixedSetter(config, bombs) {
            override fun claimSafe(pos: Pos): IsSafeResponse {
                return IsSafeResponse.Denied(bombs)
            }
        }
        val solver = SequentialSolver(config)
        val judge = Judge(config, lyingSetter, solver)
        
        val result = judge.playTurn()
        assertTrue(result is GameResult.SolverWins)
        assertTrue((result as GameResult.SolverWins).reason.contains("Setter provided invalid bomb list"))
    }
}
