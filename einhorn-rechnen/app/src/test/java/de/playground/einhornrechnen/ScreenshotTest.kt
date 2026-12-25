package de.playground.einhornrechnen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Rendert das Spiel in verschiedenen Zuständen als PNG (zur Sichtprüfung). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
class ScreenshotTest {

    private val outDir = File(System.getProperty("shotDir") ?: "build/shots").apply { mkdirs() }

    private fun shot(v: View, name: String) {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) {
        // Uhr in kleinen Schritten vorstellen, damit Animationen und postDelayed laufen
        var left = ms
        while (left > 0) { ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS); left -= 16 }
    }

    private fun touch(v: View, action: Int, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, action, x, y, 0))
    }

    private fun drag(v: View, fx: Float, fy: Float, tx: Float, ty: Float) {
        touch(v, MotionEvent.ACTION_DOWN, fx, fy)
        for (i in 1..10) touch(v, MotionEvent.ACTION_MOVE, fx + (tx - fx) * i / 10, fy + (ty - fy) * i / 10)
        touch(v, MotionEvent.ACTION_UP, tx, ty)
        advance(300)
    }

    @Test
    fun screenshots() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val v = activity.window.decorView.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as GameView
        advance(1500)
        shot(v, "1_start")

        val w = v.width.toFloat(); val h = v.height.toFloat()
        // Haus liegt unter Feld 2, Feld 2 ist in der Mitte
        val houseX = w * 0.5f; val houseY = h * 0.82f
        val f2x = w * 0.5f; val f2y = h * 0.4f
        drag(v, houseX, houseY, f2x, f2y)
        drag(v, houseX, houseY, f2x - 40, f2y + 30)
        // halber Zug: Einhorn in der Hand
        touch(v, MotionEvent.ACTION_DOWN, houseX, houseY)
        touch(v, MotionEvent.ACTION_MOVE, w * 0.45f, h * 0.6f)
        advance(50)
        shot(v, "2_ziehen")
        touch(v, MotionEvent.ACTION_UP, w * 0.5f, h * 0.4f)
        advance(400)

        // Zahlen einschalten (Button links unten)
        touch(v, MotionEvent.ACTION_DOWN, w * 0.06f, h * 0.83f)
        advance(100)
        shot(v, "3_zahlen")

        // Play
        touch(v, MotionEvent.ACTION_DOWN, w * 0.83f, h * 0.83f)
        advance(800)
        shot(v, "4_flug")
        advance(1000)
        shot(v, "5_falsch")
        advance(3000)

        // Richtige Anzahl herstellen und nochmal spielen
        val b = GameView::class.java.getDeclaredField("b").apply { isAccessible = true }.getInt(v)
        val f2 = (GameView::class.java.getDeclaredField("field2").apply { isAccessible = true }.get(v) as List<*>)
        while (f2.size < b) drag(v, houseX, houseY, f2x, f2y)
        while (f2.size > b) {
            val sp = f2.last()!!
            val sx = sp.javaClass.getDeclaredField("x").apply { isAccessible = true }.getFloat(sp)
            val sy = sp.javaClass.getDeclaredField("y").apply { isAccessible = true }.getFloat(sp)
            drag(v, sx, sy, w * 0.5f, h * 0.95f)
        }
        advance(400)
        shot(v, "6_richtig_vorher")
        touch(v, MotionEvent.ACTION_DOWN, w * 0.80f, h * 0.83f)
        advance(2400)
        shot(v, "7_geschafft")
    }

    /** Für jedes Symbol: Aufgabe richtig lösen und vorher/nachher fotografieren. */
    @Test
    fun themes() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val v = activity.window.decorView.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as GameView
        val w = v.width.toFloat(); val h = v.height.toFloat()
        val cls = GameView::class.java
        val themeField = cls.getDeclaredField("theme").apply { isAccessible = true }
        val newTask = cls.getDeclaredMethod("newTask").apply { isAccessible = true }
        for (t in Theme.entries) {
            themeField.set(v, t)
            newTask.invoke(v)
            advance(1500)
            val b = cls.getDeclaredField("b").apply { isAccessible = true }.getInt(v)
            repeat(b) { drag(v, w * 0.5f, h * 0.82f, w * 0.5f, h * 0.4f) }
            advance(400)
            shot(v, "theme_${t.name.lowercase()}_a")
            touch(v, MotionEvent.ACTION_DOWN, w * 0.80f, h * 0.83f)
            advance(2600)
            shot(v, "theme_${t.name.lowercase()}_b")
        }
    }
}
