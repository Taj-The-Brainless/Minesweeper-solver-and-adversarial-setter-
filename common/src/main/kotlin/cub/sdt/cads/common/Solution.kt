package cub.sdt.cads.common

interface Solution {
    fun makeSolver(gameConfig: GameConfig): Solver
    fun makeSetter(gameConfig: GameConfig): Setter
}