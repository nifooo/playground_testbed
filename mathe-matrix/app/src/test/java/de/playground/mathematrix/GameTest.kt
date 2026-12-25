package de.playground.mathematrix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameTest {

    private fun board(vararg rows: String) =
        rows.flatMap { r -> r.trim().split(Regex("\\s+")).map { it.toInt() } }.toIntArray()

    /** Spielfeld nach dem Zug, ohne die neu gelegte Kachel. */
    private fun after(g: Game, dir: Direction): List<Int> {
        val r = g.move(dir)!!
        return g.cells.toMutableList().also { it[r.spawned] = 0 }
    }

    private val sample = board(
        "2 0 2 4",
        "0 0 0 2",
        "4 4 4 4",
        "2 2 2 0",
    )

    @Test fun left() = assertEquals(
        board("4 4 0 0", "2 0 0 0", "8 8 0 0", "4 2 0 0").toList(), after(Game.of(sample), Direction.LEFT))

    @Test fun right() = assertEquals(
        board("0 0 4 4", "0 0 0 2", "0 0 8 8", "0 0 2 4").toList(), after(Game.of(sample), Direction.RIGHT))

    @Test fun up() = assertEquals(
        board("2 4 2 4", "4 2 4 2", "2 0 2 4", "0 0 0 0").toList(), after(Game.of(sample), Direction.UP))

    @Test fun down() = assertEquals(
        board("0 0 0 0", "2 0 2 4", "4 4 4 2", "2 2 2 4").toList(), after(Game.of(sample), Direction.DOWN))

    @Test fun mergedTileDoesNotMergeAgain() {
        val g = Game.of(board("2 2 4 8", "0 0 0 0", "0 0 0 0", "0 0 0 0"))
        assertEquals(listOf(4, 4, 8, 0), after(g, Direction.LEFT).take(4))
    }

    @Test fun scoreIsSumOfMergedTiles() {
        val g = Game.of(sample, score = 100)
        val r = g.move(Direction.LEFT)!!
        assertEquals(4 + 8 + 8 + 4, r.gained)
        assertEquals(124, g.score)
        assertEquals(4, r.merged.size)
    }

    @Test fun impossibleMoveChangesNothing() {
        val cells = board("2 4 0 0", "8 0 0 0", "0 0 0 0", "0 0 0 0")
        val g = Game.of(cells, score = 8)
        assertNull(g.move(Direction.LEFT))
        assertEquals(cells.toList(), g.cells.toList())
        assertEquals(8, g.score)
    }

    @Test fun startHasTwoTiles() = repeat(50) {
        val tiles = Game.start(Random(it)).cells.filter { v -> v != 0 }
        assertEquals(2, tiles.size)
        assertTrue(tiles.all { v -> v == 2 || v == 4 })
    }

    @Test fun overOnlyWhenNoMoveIsLeft() {
        val full = board("2 4 2 4", "4 2 4 2", "2 4 2 4", "4 2 4 2")
        assertEquals(Status.OVER, Game.of(full).status)
        // Volles Feld, aber noch ein Paar (waagerecht bzw. senkrecht)
        assertEquals(Status.RUNNING, Game.of(full.copyOf().also { it[15] = 4 }).status)
        assertEquals(Status.RUNNING, Game.of(full.copyOf().also { it[3] = 2 }).status)
    }

    @Test fun winIsReportedOnce() {
        val g = Game.of(board("1024 1024 0 0", "0 0 0 0", "0 0 0 0", "0 0 0 0"))
        g.move(Direction.LEFT)
        assertEquals(Status.WON, g.status)
        g.continueAfterWin()
        assertEquals(Status.RUNNING, g.status)
        assertEquals(Status.RUNNING, Game.decode(g.encode())!!.status)
    }

    @Test fun savedGameSurvivesRoundTrip() {
        val g = Game.of(sample, score = 504)
        val copy = Game.decode(g.encode())!!
        assertEquals(sample.toList(), copy.cells.toList())
        assertEquals(504, copy.score)
    }

    @Test fun damagedSaveIsIgnored() {
        assertNull(Game.decode(null))
        assertNull(Game.decode(""))
        assertNull(Game.decode("1;false;2,2"))
        assertNull(Game.decode("x;false;" + sample.joinToString(",")))
        assertNull(Game.decode("1;vielleicht;" + sample.joinToString(",")))
        assertNull(Game.decode("1;false;" + List(16) { 3 }.joinToString(",")))
        assertNull(Game.decode("1;false;" + List(16) { 0 }.joinToString(",")))
    }

    /** Zufällige Partien bis zum Ende: Kachelsumme und Kachelwege müssen in jedem Zug stimmen. */
    @Test fun randomGamesStayConsistent() = repeat(200) { seed ->
        val rnd = Random(seed)
        val g = Game.start(rnd)
        while (g.status != Status.OVER) {
            if (g.status == Status.WON) g.continueAfterWin()
            val before = g.cells.copyOf()
            val r = Direction.entries.shuffled(rnd).firstNotNullOfOrNull { g.move(it) }
            assertNotNull("Status sagt spielbar, aber kein Zug geht", r)
            assertEquals(before.sum() + g.cells[r!!.spawned], g.cells.sum())
            assertEquals(before.count { it != 0 }, r.moves.size)
            r.moves.forEach { assertEquals(before[it.from], it.value) }
        }
        assertTrue(Direction.entries.all { g.move(it) == null })
    }
}
