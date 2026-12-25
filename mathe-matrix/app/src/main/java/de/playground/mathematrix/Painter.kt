package de.playground.mathematrix

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Zeichnet alle Bausteine der Oberfläche: Hintergrund, Logo, Kacheln, Knöpfe, Symbole. */
class Painter {

    enum class Icon { CLOSE, HELP, SOUND_ON, SOUND_OFF }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val black = Typeface.create("sans-serif-black", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val font = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val path = Path()

    // ---------------------------------------------------------------- Hintergrund

    fun background(c: Canvas, w: Float, h: Float, frame: RectF, seconds: Float) {
        c.drawColor(CREAM)
        val u = min(w, h)
        fill.color = Color.WHITE
        cloud(c, w * 0.02f, h * 0.135f, u * 0.17f)
        cloud(c, w * 0.80f, h * 0.175f, u * 0.27f)
        // Wolkenbank unten, zwei Schichten
        fill.color = CLOUD_BACK
        bank(c, w, h, u * 0.40f, 0.6f)
        fill.color = Color.WHITE
        bank(c, w, h, u * 0.26f, 0f)

        line.color = CORAL
        line.strokeWidth = u * 0.007f
        c.drawRect(frame, line)

        for (i in 0 until LEAVES) leaf(c, w, h, u, i, seconds)
    }

    private fun cloud(c: Canvas, x: Float, y: Float, s: Float) {
        c.drawCircle(x + s * 0.30f, y, s * 0.16f, fill)
        c.drawCircle(x + s * 0.55f, y - s * 0.07f, s * 0.23f, fill)
        c.drawCircle(x + s * 0.78f, y + s * 0.02f, s * 0.14f, fill)
        rect.set(x, y, x + s, y + s * 0.16f)
        c.drawRoundRect(rect, s * 0.08f, s * 0.08f, fill)
    }

    private fun bank(c: Canvas, w: Float, h: Float, height: Float, shift: Float) {
        val n = 7
        val step = w / (n - 1)
        val top = h - height * 0.55f
        for (i in 0 until n) {
            // Außen höher als in der Mitte, dazu etwas Unregelmäßigkeit
            val x = i * step
            val edge = kotlin.math.abs(x / w - 0.5f) * 2
            val r = step * (0.62f + 0.18f * sin(i * 2.4f + shift * 9))
            c.drawCircle(x + shift * step, top - height * 0.35f * edge + r * 0.4f, r, fill)
        }
        c.drawRect(0f, top + step * 0.1f, w, h, fill)
    }

    /** Ein vom Wind getragenes Blatt; die Position ergibt sich allein aus der Zeit. */
    private fun leaf(c: Canvas, w: Float, h: Float, u: Float, i: Int, seconds: Float) {
        val size = u * (0.035f + 0.008f * (i % 3))
        val travel = (seconds * (0.020f + 0.006f * (i % 4)) + i * 0.37f) % 1f
        val sway = sin(seconds * 0.8f + i * 1.7f)
        val x = w * ((i * 0.29f + travel * 0.55f) % 1f) + sway * u * 0.04f
        val y = travel * (h + 2 * size) - size
        c.save()
        c.translate(x, y)
        c.rotate(-20f + 35f * sway + i * 40f)
        path.rewind()
        path.moveTo(-size, 0f)
        path.quadTo(-size * 0.1f, -size * 0.55f, size, 0f)
        path.quadTo(-size * 0.1f, size * 0.40f, -size, 0f)
        fill.color = LEAF_COLORS[i % LEAF_COLORS.size]
        c.drawPath(path, fill)
        c.restore()
    }

    // ---------------------------------------------------------------- Titel

    /** Zweizeiliger Schriftzug mit weißer Kontur und dunkler Unterkante; [cx], [cy] = Mitte. */
    fun logo(c: Canvas, cx: Float, cy: Float, width: Float) {
        logoWord(c, "MATHE", cx - width * 0.02f, cy - width * 0.03f, width * 0.80f, CORAL_STRONG, CORAL_DARK, 0)
        logoWord(c, "MATRIX", cx, cy + width * 0.24f, width * 0.96f, tileColor(2), darker(tileColor(2)), 3)
    }

    private fun logoWord(c: Canvas, word: String, cx: Float, base: Float, width: Float, face: Int, edge: Int, seed: Int) {
        font.typeface = black
        font.textSize = 100f
        val spacing = 0.97f
        val size = 100f * width / (font.measureText(word) * spacing)
        font.textSize = size
        val depth = size * 0.07f
        for (pass in 0..2) {
            var x = cx - width / 2
            for ((i, ch) in word.withIndex()) {
                val s = ch.toString()
                val adv = font.measureText(s) * spacing
                val k = i + seed
                c.save()
                c.translate(x + adv / 2, base + size * 0.045f * LOGO_JUMP[k % LOGO_JUMP.size])
                c.rotate(LOGO_TILT[k % LOGO_TILT.size], 0f, -size * 0.35f)
                when (pass) {
                    0 -> {   // weiße Kontur um Buchstabe und Unterkante
                        font.style = Paint.Style.FILL_AND_STROKE
                        font.strokeJoin = Paint.Join.ROUND
                        font.strokeWidth = size * 0.20f
                        font.color = Color.WHITE
                        c.drawText(s, 0f, 0f, font)
                        c.drawText(s, 0f, depth, font)
                        font.style = Paint.Style.FILL
                    }
                    1 -> {
                        font.color = edge
                        for (d in 4 downTo 1) c.drawText(s, 0f, depth * d / 4, font)
                    }
                    else -> {
                        font.color = face
                        c.drawText(s, 0f, 0f, font)
                    }
                }
                c.restore()
                x += adv
            }
        }
    }

    /** Großer 2-0-4-8-Block des Startbildschirms. */
    fun titleBlock(c: Canvas, cx: Float, cy: Float, side: Float, tilt: Float) {
        val h = side / 2
        c.save()
        c.translate(cx, cy)
        c.rotate(tilt)
        for (i in 0..3) {
            val x = if (i % 2 == 0) -h else 0f
            val y = if (i < 2) -h else 0f
            val color = tileColor(TITLE_COLORS[i])
            if (i >= 2) {
                fill.color = darker(color)
                rect.set(x, y + h * 0.5f, x + h, y + h * 1.10f)
                c.drawRoundRect(rect, h * 0.05f, h * 0.05f, fill)
            }
            fill.color = color
            rect.set(x, y, x + h, y + h)
            c.drawRoundRect(rect, h * 0.05f, h * 0.05f, fill)
            text(c, "2048"[i].toString(), x + h / 2, y + h / 2, h * 0.86f, Color.WHITE)
        }
        c.restore()
    }

    // ---------------------------------------------------------------- Spielfeld

    fun board(c: Canvas, r: RectF) {
        fill.color = BOARD
        val rad = r.width() * 0.015f
        c.drawRoundRect(r, rad, rad, fill)
    }

    fun emptyCell(c: Canvas, cx: Float, cy: Float, size: Float) {
        val s = size / 2 * 0.95f
        rect.set(cx - s, cy - s, cx + s, cy + s)
        fill.color = CELL
        c.drawRect(rect, fill)
        line.color = Color.WHITE
        line.strokeWidth = size * 0.035f
        c.drawRect(rect, line)
    }

    fun tile(c: Canvas, value: Int, cx: Float, cy: Float, size: Float, scale: Float = 1f) {
        val s = size * scale
        if (s <= 0f) return
        val depth = s * 0.075f
        val rad = s * 0.07f
        val color = tileColor(value)
        rect.set(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2)
        fill.color = darker(color)
        c.drawRoundRect(rect, rad, rad, fill)
        rect.bottom -= depth
        fill.color = color
        c.drawRoundRect(rect, rad, rad, fill)
        val label = value.toString()
        val textSize = s * TEXT_SCALE[label.length.coerceAtMost(TEXT_SCALE.size) - 1]
        val my = rect.centerY()
        text(c, label, cx, my + textSize * 0.05f, textSize, darker(color))
        text(c, label, cx, my, textSize, Color.WHITE)
    }

    // ---------------------------------------------------------------- Knöpfe und Text

    fun button(c: Canvas, r: RectF, label: String, pressed: Boolean, color: Int = CORAL_SOFT) {
        val dy = plate(c, r, r.height() * 0.28f, pressed, color)
        var size = r.height() * 0.46f
        font.typeface = black
        font.textSize = size
        size *= min(1f, r.width() * 0.88f / font.measureText(label))
        text(c, label, r.centerX(), r.centerY() + dy, size, Color.WHITE)
    }

    fun iconButton(c: Canvas, r: RectF, icon: Icon, pressed: Boolean) {
        val dy = plate(c, r, r.height() * 0.16f, pressed, CORAL_SOFT)
        val s = r.width()
        val x = r.centerX()
        val y = r.centerY() + dy
        line.color = Color.WHITE
        line.strokeWidth = s * 0.11f
        when (icon) {
            Icon.CLOSE -> {
                val d = s * 0.17f
                c.drawLine(x - d, y - d, x + d, y + d, line)
                c.drawLine(x - d, y + d, x + d, y - d, line)
            }
            Icon.HELP -> text(c, "?", x, y, s * 0.66f, Color.WHITE)
            Icon.SOUND_ON, Icon.SOUND_OFF -> {
                path.rewind()
                path.moveTo(x - s * 0.30f, y - s * 0.09f)
                path.lineTo(x - s * 0.19f, y - s * 0.09f)
                path.lineTo(x - s * 0.02f, y - s * 0.24f)
                path.lineTo(x - s * 0.02f, y + s * 0.24f)
                path.lineTo(x - s * 0.19f, y + s * 0.09f)
                path.lineTo(x - s * 0.30f, y + s * 0.09f)
                path.close()
                fill.color = Color.WHITE
                c.drawPath(path, fill)
                line.strokeWidth = s * 0.06f
                if (icon == Icon.SOUND_ON) {
                    for (k in 1..2) {
                        val q = s * 0.12f * k
                        rect.set(x + s * 0.03f - q, y - q, x + s * 0.03f + q, y + q)
                        c.drawArc(rect, -48f, 96f, false, line)
                    }
                } else {
                    val d = s * 0.09f
                    val mx = x + s * 0.19f
                    c.drawLine(mx - d, y - d, mx + d, y + d, line)
                    c.drawLine(mx - d, y + d, mx + d, y - d, line)
                }
            }
        }
    }

    /** Knopffläche mit dunkler Unterkante; liefert den senkrechten Versatz für den Inhalt. */
    private fun plate(c: Canvas, r: RectF, rad: Float, pressed: Boolean, color: Int): Float {
        val depth = r.height() * 0.07f
        fill.color = darker(color)
        c.drawRoundRect(r, rad, rad, fill)
        rect.set(r)
        if (pressed) rect.top += depth else rect.bottom -= depth
        fill.color = color
        c.drawRoundRect(rect, rad, rad, fill)
        return if (pressed) depth / 2 else -depth / 2
    }

    /** Text, waagerecht und senkrecht um ([cx], [cy]) zentriert (bezogen auf Großbuchstaben und Ziffern). */
    fun text(c: Canvas, s: String, cx: Float, cy: Float, size: Float, color: Int, bold: Boolean = true) {
        font.typeface = if (bold) black else medium
        font.textSize = size
        font.color = color
        c.drawText(s, cx, cy + size * 0.355f, font)
    }

    /** Mehrzeiliger Text, bei Bedarf so verkleinert, dass er in [width] passt. */
    fun paragraph(c: Canvas, s: String, cx: Float, top: Float, width: Float, size: Float, color: Int) {
        val lines = s.split('\n')
        font.typeface = medium
        font.textSize = size
        val fit = size * min(1f, width / lines.maxOf { font.measureText(it) })
        lines.forEachIndexed { i, l -> text(c, l, cx, top + fit * 1.45f * (i + 0.5f), fit, color, bold = false) }
    }

    /** Doppelpfeil „»“ zwischen zwei Kacheln (Anleitung). */
    fun chevrons(c: Canvas, cx: Float, cy: Float, size: Float) {
        for (pass in 0..1) {
            line.color = if (pass == 0) INK else Color.WHITE
            line.strokeWidth = size * if (pass == 0) 0.34f else 0.16f
            for (k in 0..1) {
                val x = cx + size * (k * 0.5f - 0.40f)
                path.rewind()
                path.moveTo(x, cy - size * 0.4f)
                path.lineTo(x + size * 0.32f, cy)
                path.lineTo(x, cy + size * 0.4f)
                c.drawPath(path, line)
            }
        }
    }

    fun dot(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.color = color
        c.drawCircle(x, y, r, fill)
    }

    companion object {
        val INK = Color.parseColor("#2B2A33")
        val INK_SOFT = Color.parseColor("#7A6A5C")
        val BOARD = Color.parseColor("#D3E7EB")
        val CORAL_STRONG = Color.parseColor("#EA6054")
        val CORAL_DARK = Color.parseColor("#A93A35")
        val CORAL_SOFT = Color.parseColor("#EC7A70")
        private val CREAM = Color.parseColor("#FFE7C2")
        private val CLOUD_BACK = Color.parseColor("#FFF3DE")
        private val CORAL = Color.parseColor("#E8695E")
        private val CELL = Color.parseColor("#DCECEE")

        private const val LEAVES = 6
        private val LEAF_COLORS = intArrayOf(
            Color.parseColor("#D98A1F"), Color.parseColor("#B8402B"), Color.parseColor("#C9651E"))
        private val LOGO_TILT = floatArrayOf(-7f, 4f, -3f, 6f, -4f, 5f, -5f, 3f, 7f)
        private val LOGO_JUMP = floatArrayOf(1f, -1f, 0.6f, -0.6f, 1f, -1f, 0.4f, -0.8f, 0.8f)
        private val TITLE_COLORS = intArrayOf(2, 4, 8, 32)
        /** Schriftgröße relativ zur Kachel, je nach Stellenzahl. */
        private val TEXT_SCALE = floatArrayOf(0.52f, 0.48f, 0.40f, 0.32f, 0.26f, 0.22f)

        private val TILE_COLORS = arrayOf(
            "#4A5BA9", "#EA6054", "#40A366", "#E98A2E", "#BBA637", "#8A5BB5",   // 2 … 64
            "#2C98A6", "#D4548C", "#97623F", "#3E5674", "#D99A12",              // 128 … 2048
        ).map { Color.parseColor(it) }
        private val TILE_BEYOND = Color.parseColor("#3A3942")

        fun tileColor(value: Int): Int =
            TILE_COLORS.getOrElse(Integer.numberOfTrailingZeros(value) - 1) { TILE_BEYOND }

        fun darker(color: Int): Int = Color.rgb(
            (Color.red(color) * 0.70f).toInt(), (Color.green(color) * 0.70f).toInt(), (Color.blue(color) * 0.70f).toInt())

        /** Weiches Anfahren und Abbremsen, 0..1 → 0..1. */
        fun ease(t: Float): Float = 0.5f - 0.5f * kotlin.math.cos(PI.toFloat() * t.coerceIn(0f, 1f))
    }
}
