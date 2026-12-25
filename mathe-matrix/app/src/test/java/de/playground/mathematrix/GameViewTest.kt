package de.playground.mathematrix

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Bedient die App per Touch und legt dabei Screenshots zur Sichtprüfung ab. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-port-xhdpi")
class GameViewTest {

    private val outDir = File(System.getProperty("shotDir") ?: "build/shots").apply { mkdirs() }

    private fun launch(): GameView {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        return (activity.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0) as GameView
    }

    private fun advance(ms: Long) {
        repeat((ms / 16).toInt() + 1) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
    }

    private fun shot(v: GameView, name: String) {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun touch(v: GameView, action: Int, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, action, x, y, 0))
    }

    private fun tap(v: GameView, b: GameView.Button) {
        touch(v, MotionEvent.ACTION_DOWN, b.rect.centerX(), b.rect.centerY())
        touch(v, MotionEvent.ACTION_UP, b.rect.centerX(), b.rect.centerY())
    }

    private fun swipe(v: GameView, dx: Float, dy: Float) {
        val x = v.width / 2f
        val y = v.height / 2f
        touch(v, MotionEvent.ACTION_DOWN, x, y)
        for (i in 1..8) touch(v, MotionEvent.ACTION_MOVE, x + dx * i / 8, y + dy * i / 8)
        touch(v, MotionEvent.ACTION_UP, x + dx, y + dy)
    }

    private fun cells(vararg v: Int) = v

    /** Stand aus der Vorlage: 504 Punkte. */
    private val sample = cells(
        2, 32, 0, 2,
        8, 8, 0, 0,
        4, 2, 2, 0,
        2, 8, 4, 2)

    @Test fun firstStartLeadsThroughHelpIntoGame() {
        val v = launch()
        advance(300)
        shot(v, "1_start")
        tap(v, v.btnStart)
        assertEquals(GameView.Screen.HELP, v.screen)
        advance(900)
        shot(v, "2_anleitung_wischen")
        tap(v, v.btnNext)
        advance(100)
        shot(v, "3_anleitung_verschmelzen")
        tap(v, v.btnNext)
        assertEquals(GameView.Screen.GAME, v.screen)
        advance(600)
        shot(v, "4_neues_spiel")
        assertEquals(2, v.game!!.cells.count { it != 0 })
    }

    @Test fun swipesMoveTilesOncePerGesture() {
        val v = launch()
        for ((dx, dy, dir) in listOf(
            Triple(-400f, 30f, Direction.LEFT), Triple(400f, -30f, Direction.RIGHT),
            Triple(20f, -400f, Direction.UP), Triple(-20f, 400f, Direction.DOWN))) {
            v.load(Game.of(sample, 504, random = Random(1)))
            val expected = Game.of(sample, 504, random = Random(1)).also { it.move(dir) }
            swipe(v, dx, dy)
            assertEquals("$dir", expected.cells.toList(), v.game!!.cells.toList())
            assertEquals(expected.score, v.game!!.score)
        }
        // Eine winzige Bewegung ist kein Zug
        v.load(Game.of(sample, 504))
        swipe(v, 10f, 0f)
        assertEquals(sample.toList(), v.game!!.cells.toList())
    }

    @Test fun animationFrames() {
        val v = launch()
        v.load(Game.of(sample, 504, random = Random(1)))
        advance(1000)
        shot(v, "5_spiel")
        swipe(v, -400f, 0f)
        advance(40)
        shot(v, "6_rutschen")
        advance(110)
        shot(v, "7_verschmelzen")
        v.load(Game.of(cells(2, 4, 8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768, 65536), 1, true))
        advance(100)
        shot(v, "8_alle_kacheln")
    }

    @Test fun wonGameCanBeContinued() {
        val v = launch()
        v.load(Game.of(cells(1024, 1024, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 18000))
        swipe(v, -400f, 0f)
        advance(1000)
        shot(v, "9_geschafft")
        val before = v.game!!.cells.toList()
        swipe(v, 400f, 0f)
        assertEquals("Solange die Meldung steht, ist kein Zug möglich", before, v.game!!.cells.toList())
        tap(v, v.btnOverlay)
        assertEquals(Status.RUNNING, v.game!!.status)
        swipe(v, 400f, 0f)
        assertFalse(before == v.game!!.cells.toList())
    }

    @Test fun lostGameStartsOver() {
        val v = launch()
        // Nach dem Zug nach links ist rechts unten genau ein Feld frei; jede neue Kachel (2 oder 4) blockiert.
        v.load(Game.of(cells(8, 16, 32, 64, 16, 32, 64, 128, 32, 64, 128, 256, 0, 128, 256, 512), 3000))
        swipe(v, -400f, 0f)
        assertEquals(Status.OVER, v.game!!.status)
        // Die Meldung ist noch nicht da, also darf ihr Knopf noch nicht reagieren
        tap(v, v.btnOverlay)
        assertEquals(Status.OVER, v.game!!.status)
        advance(1000)
        shot(v, "10_kein_zug")
        tap(v, v.btnOverlay)
        assertEquals(Status.RUNNING, v.game!!.status)
        assertEquals(0, v.game!!.score)
    }

    @Test fun gameIsRestoredAfterRestart() {
        val prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("mathematrix", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("helpSeen", true).commit()
        val first = launch()
        first.load(Game.of(sample, 504))
        swipe(first, -400f, 0f)
        val saved = first.game!!.cells.toList()

        val second = launch()
        assertEquals(GameView.Screen.TITLE, second.screen)
        advance(100)
        shot(second, "11_start_mit_spielstand")
        tap(second, second.btnStart)
        assertEquals(GameView.Screen.GAME, second.screen)
        assertEquals(saved, second.game!!.cells.toList())

        // Zurück führt zum Start und beendet erst dort die App
        assertTrue(second.goBack())
        assertEquals(GameView.Screen.TITLE, second.screen)
        assertFalse(second.goBack())
        tap(second, second.btnNewGame)
        assertEquals(0, second.game!!.score)
    }

    @Test @Config(qualifiers = "w800dp-h1280dp-port-mdpi") fun tablet() {
        val v = launch()
        shot(v, "tablet_start")
        v.load(Game.of(sample, 504))
        shot(v, "tablet_spiel")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi") fun smallPhone() {
        val v = launch()
        v.load(Game.of(sample, 504))
        shot(v, "klein_spiel")
        swipe(v, -400f, 0f)   // setzt einen Rekord, der auf dem Startbildschirm Platz braucht
        tap(v, v.btnHelp)
        shot(v, "klein_anleitung")
        v.goBack()
        v.goBack()
        shot(v, "klein_start")
    }

    @Test fun soundsAreValidWavFiles() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        SoundFx(ctx).release()
        val files = File(ctx.cacheDir, "sfx_v1").listFiles()!!
        assertEquals(16, files.size)
        for (f in files) {
            val b = f.readBytes()
            assertTrue(f.name, f.name.endsWith(".wav") && String(b, 0, 4) == "RIFF" && b.size > 2000)
            val peak = (44 until b.size - 1 step 2).maxOf {
                kotlin.math.abs(((b[it].toInt() and 0xFF) or (b[it + 1].toInt() shl 8)).toShort().toInt())
            }
            assertTrue("${f.name}: Pegel $peak", peak in 3000..32766)
        }
    }
}
