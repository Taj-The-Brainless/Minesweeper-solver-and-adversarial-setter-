package cub.sdt.cads.student

import cub.sdt.cads.common.*
import java.util.Random

class SmartSolver(private val config: GameConfig) : Solver {

    private val knownBombs = mutableSetOf<Pos>()
    private val knownSafe = mutableSetOf<Pos>()
    private val revealed = mutableMapOf<Pos, CellState>()
    private val moveQueue = ArrayDeque<Move>()

    private val constraints = mutableListOf<Constraint>()
    data class Constraint(val cells: Set<Pos>, val count: Int)

    override fun tell(pos: Pos, state: CellState) {
        if (pos in revealed) return
        revealed[pos] = state

        when (state) {
            is CellState.Bomb -> {
                knownBombs.add(pos)
                reduceConstraints(pos, isBomb = true)
            }
            is CellState.Safe -> {
                knownSafe.add(pos)
                reduceConstraints(pos, isBomb = false)
                
                val unrevealed = config.getNeighbors(pos)
                    .filter { it !in revealed && it !in knownBombs && it !in knownSafe }
                    .toSet()
                val knownAdj = config.getNeighbors(pos).count { it in knownBombs }
                val remaining = state.adjacent - knownAdj
                if (unrevealed.isNotEmpty() && remaining >= 0) {
                    constraints.add(Constraint(unrevealed, remaining))
                }
            }
        }
        propagate()
    }

    
    private fun reduceConstraints(pos: Pos, isBomb: Boolean) {
        val newConstraints = mutableListOf<Constraint>()
        for (c in constraints) {
            if (pos !in c.cells) {
                newConstraints.add(c)
            } else {
                val newCells = c.cells - pos
                val newCount = if (isBomb) c.count - 1 else c.count
                if (newCells.isNotEmpty()) {
                    newConstraints.add(Constraint(newCells, newCount))
                }
            }
        }
        constraints.clear()
        constraints.addAll(newConstraints)
    }

    private fun propagate() {
        val bombWorklist = ArrayDeque<Pos>()
        val safeWorklist = ArrayDeque<Pos>()

        fun flushBasicRules() {
            val snap = constraints.toList()
            for (c in snap) {
                when {
                    c.count == 0 -> {
                        for (cell in c.cells) {
                            if (cell !in knownSafe && cell !in revealed) {
                                knownSafe.add(cell)
                                moveQueue.add(Move.ClaimSafe(cell))
                                safeWorklist.add(cell)
                            }
                        }
                    }
                    c.count == c.cells.size -> {
                        for (cell in c.cells) {
                            if (cell !in knownBombs && cell !in revealed) {
                                knownBombs.add(cell)
                                moveQueue.add(Move.ClaimBomb(cell))
                                bombWorklist.add(cell)
                            }
                        }
                    }
                }
            }
        }

        // Apply subset rule once per propagate call on a fixed snapshot
        fun applySubsetRuleOnce() {
            val snap = constraints.toList()
            val toAdd = mutableListOf<Constraint>()
            val toRemove = mutableSetOf<Constraint>()

            for (a in snap) {
                for (b in snap) {
                    if (a === b) continue
                    if (a.cells.isEmpty() || b.cells.isEmpty()) continue
                    if (a.cells == b.cells) continue
                    
                    if (b.cells.containsAll(a.cells)) {
                        val diffCells = b.cells - a.cells
                        val diffCount = b.count - a.count
                        if (diffCount < 0 || diffCount > diffCells.size) continue
                        val derived = Constraint(diffCells, diffCount)
                        // Only add if new information
                        if (derived !in snap && derived !in toAdd) {
                            toRemove.add(b)
                            toAdd.add(derived)
                        }
                    }
                }
            }
            constraints.removeAll(toRemove)
            constraints.addAll(toAdd)
        }

        // Worklist loop: keep going while new cells are deduced
        var iterations = 0
        val maxIterations = config.width * config.height * 2

        flushBasicRules()

        while ((bombWorklist.isNotEmpty() || safeWorklist.isNotEmpty())
               && iterations < maxIterations) {
            iterations++

            while (bombWorklist.isNotEmpty()) {
                reduceConstraints(bombWorklist.removeFirst(), isBomb = true)
            }
            while (safeWorklist.isNotEmpty()) {
                reduceConstraints(safeWorklist.removeFirst(), isBomb = false)
            }

            flushBasicRules()
        }

        
        applySubsetRuleOnce()
        flushBasicRules()
    }

    override fun nextMove(): Move {
        while (moveQueue.isNotEmpty()) {
            val move = moveQueue.removeFirst()
            val pos = when (move) {
                is Move.ClaimSafe -> move.pos
                is Move.ClaimBomb -> move.pos
                else -> return move
            }
            if (pos !in revealed) return move
        }
        return Move.ClaimInsufficientInfo
    }

    override fun provideInsufficientInfoEvidence(pos: Pos): Evidence {
        //  fill remaining bombs randomly into unrevealed cells,
        val withBomb = findQuickAssignment(pos, mustBeBomb = true)
            ?: throw IllegalStateException("Cannot build withBomb for $pos")
        val withoutBomb = findQuickAssignment(pos, mustBeBomb = false)
            ?: throw IllegalStateException("Cannot build withoutBomb for $pos")
        return Evidence(withBomb, withoutBomb)
    }

// Sort candidates by constraint so the first attempt is likely valid,
private fun findQuickAssignment(focusPos: Pos, mustBeBomb: Boolean): BombList? {
    val bombs = mutableSetOf<Pos>().also { it.addAll(knownBombs) }
    val safe = mutableSetOf<Pos>().also { it.addAll(knownSafe) }

    if (mustBeBomb) {
        if (focusPos in safe) return null
        bombs.add(focusPos)
    } else {
        if (focusPos in bombs) return null
        safe.add(focusPos)
    }

    val candidates = allCells().filter { it !in bombs && it !in safe && it !in revealed }
    val needed = config.bombCount - bombs.size
    if (needed < 0 || needed > candidates.size) return null
    if (needed == 0) return if (validateAssignment(bombs)) BombList(bombs.toList()) else null


    val bombScore = candidates.associateWith { pos ->
        constraints.count { c -> pos in c.cells && c.count > 0 }
    }
    val safeScore = candidates.associateWith { pos ->
        constraints.count { c -> pos in c.cells && c.count == 0 }
    }

    val sortedForBomb = candidates.sortedByDescending { bombScore[it]!! - safeScore[it]!! }

    
    run {
        val tryBombs = mutableSetOf<Pos>().also { it.addAll(bombs) }
        tryBombs.addAll(sortedForBomb.take(needed))
        if (validateAssignment(tryBombs)) return BombList(tryBombs.toList())
    }

    
    val random = Random()
    repeat(50) {
        val tryBombs = mutableSetOf<Pos>().also { it.addAll(bombs) }
        tryBombs.addAll(candidates.shuffled(random).take(needed))
        if (validateAssignment(tryBombs)) return BombList(tryBombs.toList())
    }

    return null
}

    private fun validateAssignment(bombs: Set<Pos>): Boolean {
        if (bombs.size != config.bombCount) return false
        for (b in knownBombs) if (b !in bombs) return false
        for ((pos, state) in revealed) {
            when (state) {
                is CellState.Bomb -> if (pos !in bombs) return false
                is CellState.Safe -> {
                    if (pos in bombs) return false
                    val adj = config.getNeighbors(pos).count { it in bombs }
                    if (adj != state.adjacent) return false
                }
            }
        }
        return true
    }

    private fun allCells() = (0 until config.height).flatMap { y ->
        (0 until config.width).map { x -> Pos(x, y) }
    }
}