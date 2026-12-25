package de.playground.mathematrix

import kotlin.random.Random

enum class Direction { LEFT, RIGHT, UP, DOWN }

enum class Status { RUNNING, WON, OVER }

/** Weg einer Kachel während eines Zugs (für die Animation); [value] ist der Wert vor dem Verschmelzen. */
class TileMove(val from: Int, val to: Int, val value: Int)

/** Ergebnis eines Zugs: alle Wege, die Felder mit verschmolzenen Kacheln, die Punkte und das neue Feld. */
class MoveResult(val moves: List<TileMove>, val merged: List<Int>, val gained: Int, val spawned: Int)

/**
 * Die Spielregeln von 2048, ohne Android-Abhängigkeiten.
 *
 * Das Spielfeld ist ein 4x4-Raster, zeilenweise in [cells] abgelegt; 0 heißt leer.
 */
class Game private constructor(
    private val random: Random,
    private var grid: IntArray,
    score: Int,
    winSeen: Boolean,
) {
    val cells: IntArray get() = grid

    var score = score
        private set

    /** true, sobald die 2048-Meldung mit „Weiterspielen“ bestätigt wurde. */
    var winSeen = winSeen
        private set

    val status: Status
        get() = when {
            !winSeen && grid.any { it >= GOAL } -> Status.WON
            !canMove() -> Status.OVER
            else -> Status.RUNNING
        }

    fun continueAfterWin() {
        winSeen = true
    }

    /** Führt einen Zug aus und legt eine neue Kachel ab. Liefert null, wenn sich nichts bewegt. */
    fun move(dir: Direction): MoveResult? {
        val next = IntArray(CELLS)
        val moves = ArrayList<TileMove>()
        val merged = ArrayList<Int>()
        var gained = 0
        for (line in 0 until SIZE) {
            var free = 0          // nächster freier Platz, von der Wischseite aus gezählt
            var candidate = -1    // zuletzt abgelegte Kachel, die in diesem Zug noch verschmelzen darf
            for (step in 0 until SIZE) {
                val from = index(dir, line, step)
                val v = grid[from]
                if (v == 0) continue
                if (candidate >= 0 && next[candidate] == v) {
                    next[candidate] = 2 * v
                    gained += 2 * v
                    merged += candidate
                    moves += TileMove(from, candidate, v)
                    candidate = -1
                } else {
                    val to = index(dir, line, free++)
                    next[to] = v
                    moves += TileMove(from, to, v)
                    candidate = to
                }
            }
        }
        if (next.contentEquals(grid)) return null
        grid = next
        score += gained
        return MoveResult(moves, merged, gained, spawn())
    }

    private fun canMove(): Boolean {
        for (i in 0 until CELLS) {
            if (grid[i] == 0) return true
            if (i % SIZE < SIZE - 1 && grid[i] == grid[i + 1]) return true
            if (i + SIZE < CELLS && grid[i] == grid[i + SIZE]) return true
        }
        return false
    }

    /** Legt auf ein zufälliges leeres Feld eine 2 (90 %) oder eine 4 (10 %). */
    private fun spawn(): Int {
        val i = grid.indices.filter { grid[it] == 0 }.random(random)
        grid[i] = if (random.nextInt(10) == 0) 4 else 2
        return i
    }

    /** Spielstand als Text, z. B. für SharedPreferences. Gegenstück: [decode]. */
    fun encode(): String = "$score;$winSeen;${grid.joinToString(",")}"

    companion object {
        const val SIZE = 4
        const val CELLS = SIZE * SIZE
        const val GOAL = 2048

        fun start(random: Random = Random.Default): Game =
            Game(random, IntArray(CELLS), 0, false).apply { spawn(); spawn() }

        fun of(cells: IntArray, score: Int = 0, winSeen: Boolean = false, random: Random = Random.Default): Game {
            require(cells.size == CELLS && cells.any { it != 0 }) { "ungültiges Spielfeld" }
            require(cells.all { it == 0 || (it >= 2 && it and (it - 1) == 0) }) { "ungültige Kachel" }
            return Game(random, cells.copyOf(), score, winSeen)
        }

        /** Liest einen Spielstand; null, wenn keiner da oder er beschädigt ist. */
        fun decode(text: String?, random: Random = Random.Default): Game? {
            val parts = text?.split(';') ?: return null
            if (parts.size != 3) return null
            return try {
                of(parts[2].split(',').map { it.toInt() }.toIntArray(), parts[0].toInt(),
                    parts[1].toBooleanStrict(), random)
            } catch (_: IllegalArgumentException) {   // schließt NumberFormatException ein
                null
            }
        }

        /** Feldindex des [step]-ten Felds einer Reihe, gezählt von der Seite, zu der gewischt wird. */
        private fun index(dir: Direction, line: Int, step: Int): Int = when (dir) {
            Direction.LEFT -> line * SIZE + step
            Direction.RIGHT -> line * SIZE + (SIZE - 1 - step)
            Direction.UP -> step * SIZE + line
            Direction.DOWN -> (SIZE - 1 - step) * SIZE + line
        }
    }
}
