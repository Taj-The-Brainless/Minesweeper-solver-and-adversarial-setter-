package cub.sdt.cads.student

import cub.sdt.cads.common.*

class TajwarSolution : Solution {
    override fun makeSolver(gameConfig: GameConfig): Solver = SmartSolver(gameConfig)
    override fun makeSetter(gameConfig: GameConfig): Setter = DynamicSetter(gameConfig)
}