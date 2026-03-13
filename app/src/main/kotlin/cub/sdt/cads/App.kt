package cub.sdt.cads

import cub.sdt.cads.common.*
import cub.sdt.cads.student.FixedSetter
import cub.sdt.cads.student.SequentialSolver
import cub.sdt.cads.student.SmartSolver
import cub.sdt.cads.student.DynamicSetter
import java.util.Random

fun main() {
    val random = Random()
    val width = 10
    val height = 10
    val bombCount = 10
    val timeoutMillis = 100L
    val config = GameConfig(width, height, bombCount, timeoutMillis)

    val setter = DynamicSetter(config)
    val solver = SmartSolver(config)

    val verbose = false
    val judge = Judge(config, setter, solver, verbose)
    
    if (verbose) {
        println("Starting Minesweeper game...")
        println("Board size: ${config.width}x${config.height}, Bomb count: ${config.bombCount}")
        println("Random bombs generated.")
    }

    var turn = 1
    while (true) {
        when (val result = judge.playTurn()) {
            is GameResult.Ongoing -> {
                if (verbose) {
                    println("Turn $turn completed.")
                }
            }
            is GameResult.SolverWins -> {
                println("Game over! Solver wins: ${result.reason}")
                break
            }
            is GameResult.SetterWins -> {
                println("Game over! Setter wins: ${result.reason}")
                break
            }
        }
        turn++
        if (turn > config.width * config.height * 2) {
            println("Game timed out!")
            break
        }
    }

    println("\nGame Metrics:")
    val metrics = judge.getMetrics()
    metrics.entries.sortedBy { it.key }.forEach { (name, count) ->
        println("  $name: $count")
    }
}