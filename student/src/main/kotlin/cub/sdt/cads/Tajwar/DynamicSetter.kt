package cub.sdt.cads.student

import cub.sdt.cads.common.*
import java.util.Random

class DynamicSetter(private val config: GameConfig) : Setter {

    private val confirmedBombs = mutableSetOf<Pos>()
    private val confirmedSafe = mutableMapOf<Pos, CellState.Safe>()
    private val random = Random()

    private data class Constraint(val cells: Set<Pos>, val count: Int)


    override fun claimSafe(pos: Pos): IsSafeResponse {
        val denial = findValidBombList(forceAt = pos, forceBomb = true)
        return if (denial != null) {
            IsSafeResponse.Denied(denial)
        } else {
            val adj = calculateAdjacentBombs(pos)
            val state = CellState.Safe(adj)
            confirmedSafe[pos] = state
            IsSafeResponse.Confirmed(state)
        }
    }

    
    override fun claimBomb(pos: Pos): IsBombResponse {
        val denial = findValidBombList(forceAt = pos, forceBomb = false)
        return if (denial != null) {
            IsBombResponse.Denied(denial)
        } else {
            confirmedBombs.add(pos)
            IsBombResponse.Confirmed
        }
    }

    
    override fun claimNoLegal(): NoLegalAssignmentResponse {
        val bombs = findValidBombList()
            ?: throw IllegalStateException("Setter has inconsistent constraints")
        return NoLegalAssignmentResponse(bombs)
    }

    
    override fun claimInsufficientInfo(): InsufficientInformationResponse {
        val deducibleCell = findDeducibleCell()
        return if (deducibleCell != null) {
            InsufficientInformationResponse.Contested(deducibleCell)
        } else {
            val toReveal = chooseCellToReveal()
            val state = calculateState(toReveal)
            when (state) {
                is CellState.Bomb -> confirmedBombs.add(toReveal)
                is CellState.Safe -> confirmedSafe[toReveal] = state
            }
            InsufficientInformationResponse.Agreed(toReveal, state)
        }
    }

    
    override fun reveal(pos: Pos): CellState {
        val asBomb = findValidBombList(forceAt = pos, forceBomb = true)
        return if (asBomb != null) {
            confirmedBombs.add(pos)
            CellState.Bomb
        } else {
            val adj = calculateAdjacentBombs(pos)
            val state = CellState.Safe(adj)
            confirmedSafe[pos] = state
            state
        }
    }


private fun findValidBombList(forceAt: Pos? = null, forceBomb: Boolean? = null): BombList? {
    val baseBombs = mutableSetOf<Pos>().also { it.addAll(confirmedBombs) }
    val baseSafe = mutableSetOf<Pos>().also { it.addAll(confirmedSafe.keys) }

    if (forceAt != null && forceBomb != null) {
        if (forceBomb) {
            if (forceAt in baseSafe) return null
            baseBombs.add(forceAt)
        } else {
            if (forceAt in baseBombs) return null
            baseSafe.add(forceAt)
        }
    }

    val needed = config.bombCount - baseBombs.size
    if (needed < 0) return null

    val allCells = mutableListOf<Pos>()
    for (y in 0 until config.height)
        for (x in 0 until config.width)
            allCells.add(Pos(x, y))

    val candidates = allCells.filter { it !in baseBombs && it !in baseSafe }
    if (needed > candidates.size) return null
    if (needed == 0) return if (validateFull(baseBombs)) BombList(baseBombs.toList()) else null

    val constraints = buildCurrentConstraints()

    val bombScore = candidates.associateWith { pos ->
        constraints.count { c -> pos in c.cells && c.count > 0 }
    }
    val safeScore = candidates.associateWith { pos ->
        constraints.count { c -> pos in c.cells && c.count == 0 }
    }

    
    val sortedForBomb = candidates.sortedByDescending { bombScore[it]!! - safeScore[it]!! }
    val sortedForSafe = candidates.sortedByDescending { safeScore[it]!! - bombScore[it]!! }

    
    run {
        val tryBombs = mutableSetOf<Pos>().also { it.addAll(baseBombs) }
        tryBombs.addAll(sortedForBomb.take(needed))
        if (validateFull(tryBombs)) return BombList(tryBombs.toList())
    }

    
    run {
        val tryBombs = mutableSetOf<Pos>().also { it.addAll(baseBombs) }
        tryBombs.addAll(sortedForSafe.takeLast(needed))
        if (validateFull(tryBombs)) return BombList(tryBombs.toList())
    }

    
    repeat(100) {
        val tryBombs = mutableSetOf<Pos>().also { it.addAll(baseBombs) }
        tryBombs.addAll(candidates.shuffled(random).take(needed))
        if (validateFull(tryBombs)) return BombList(tryBombs.toList())
    }

    return null
}

    
    private fun validateFull(bombs: Set<Pos>): Boolean {
        if (bombs.size != config.bombCount) return false
        for (b in confirmedBombs) if (b !in bombs) return false
        for ((pos, state) in confirmedSafe) {
            if (pos in bombs) return false
            val adj = config.getNeighbors(pos).count { it in bombs }
            if (adj != state.adjacent) return false
        }
        return true
    }

    
    private fun findDeducibleCell(): Pos? {
        val constraints = buildCurrentConstraints()

        for (c in constraints) {
            if (c.cells.isEmpty()) continue
            if (c.count == 0) return c.cells.first()
            if (c.count == c.cells.size) return c.cells.first()
        }

        
        for (a in constraints) {
            for (b in constraints) {
                if (a === b || a.cells.isEmpty() || a.cells == b.cells) continue
                if (b.cells.containsAll(a.cells)) {
                    val diff = b.cells - a.cells
                    val diffCount = b.count - a.count
                    if (diff.isNotEmpty() && diffCount >= 0) {
                        if (diffCount == 0) return diff.first()
                        if (diffCount == diff.size) return diff.first()
                    }
                }
            }
        }
        return null
    }

    
    private fun buildCurrentConstraints(): List<Constraint> {
        val allRevealed = mutableSetOf<Pos>()
        allRevealed.addAll(confirmedSafe.keys)
        allRevealed.addAll(confirmedBombs)

        val result = mutableListOf<Constraint>()
        for ((pos, state) in confirmedSafe) {
            val unrevealed = config.getNeighbors(pos)
                .filter { it !in allRevealed }
                .toSet()
            val knownAdj = config.getNeighbors(pos).count { it in confirmedBombs }
            val remaining = state.adjacent - knownAdj
            if (unrevealed.isNotEmpty()) {
                result.add(Constraint(unrevealed, remaining))
            }
        }
        return result
    }

    
    private fun calculateAdjacentBombs(pos: Pos): Int {
        val board = findValidBombList(forceAt = pos, forceBomb = false)
            ?: return config.getNeighbors(pos).count { it in confirmedBombs }
        val bombSet = board.bombs.toSet()
        return config.getNeighbors(pos).count { it in bombSet }
    }

    
    private fun calculateState(pos: Pos): CellState {
        return if (pos in confirmedBombs) CellState.Bomb
        else CellState.Safe(calculateAdjacentBombs(pos))
    }


    private fun chooseCellToReveal(): Pos {
        val allRevealed = mutableSetOf<Pos>()
        allRevealed.addAll(confirmedSafe.keys)
        allRevealed.addAll(confirmedBombs)

        val candidates = mutableListOf<Pos>()
        for (y in 0 until config.height)
            for (x in 0 until config.width) {
                val p = Pos(x, y)
                if (p !in allRevealed) candidates.add(p)
            }

        return candidates.minByOrNull { pos ->
            config.getNeighbors(pos).count { it in confirmedSafe }
        } ?: candidates.first()
    }
}