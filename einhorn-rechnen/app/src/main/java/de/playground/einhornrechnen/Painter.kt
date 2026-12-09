package de.playground.einhornrechnen

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** Farbschema eines Symbols (Körper, Mähne, Umriss). */
data class Palette(val body: Int, val mane: Int, val outline: Int, val snout: Int)

val PURPLE = Palette(
    body = Color.parseColor("#C9A3EE"),
    mane = Color.parseColor("#9B4FD0"),
    outline = Color.parseColor("#5E2785"),
    snout = Color.parseColor("#E2CCF7"),
)
val GREEN = Palette(
    body = Color.parseColor("#93DD7E"),
    mane = Color.parseColor("#3E9E44"),
    outline = Color.parseColor("#235E27"),
    snout = Color.parseColor("#C5F0B8"),
)

/**
 * Zeichnet alle Figuren mit Canvas-Primitiven, damit die App ohne Bilddateien auskommt.
 * Ein Einhorn wird in einer Einheitsbox (ca. -0.5..0.5) gezeichnet und per Canvas skaliert.
 */
object Painter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val tail = Path().apply {
        moveTo(-0.32f, -0.06f)
        cubicTo(-0.58f, -0.12f, -0.60f, 0.20f, -0.46f, 0.32f)
        cubicTo(-0.44f, 0.16f, -0.38f, 0.06f, -0.30f, 0.06f)
        close()
    }
    private val neck = Path().apply {
        moveTo(0.06f, -0.02f)
        lineTo(0.17f, -0.30f)
        lineTo(0.33f, -0.24f)
        lineTo(0.27f, 0.06f)
        close()
    }
    private val ear = Path().apply {
        moveTo(0.17f, -0.37f)
        lineTo(0.19f, -0.52f)
        lineTo(0.26f, -0.40f)
        close()
    }
    private val horn = Path().apply {
        moveTo(0.24f, -0.41f)
        lineTo(0.32f, -0.42f)
        lineTo(0.35f, -0.66f)
        close()
    }
    private val bodyOval = RectF(-0.36f, -0.12f, 0.28f, 0.24f)
    private val headOval = RectF(0.11f, -0.43f, 0.41f, -0.20f)
    private val snoutOval = RectF(0.27f, -0.34f, 0.50f, -0.15f)
    private val legs = floatArrayOf(-0.27f, -0.14f, 0.04f, 0.16f)
    private val maneDots = arrayOf(
        floatArrayOf(0.16f, -0.39f, 0.065f),
        floatArrayOf(0.12f, -0.29f, 0.07f),
        floatArrayOf(0.09f, -0.19f, 0.065f),
        floatArrayOf(0.07f, -0.09f, 0.06f),
    )
    private val tmp = RectF()

    private fun fs(c: Canvas, color: Int, outline: Int, draw: (Paint) -> Unit) {
        fill.color = color
        draw(fill)
        stroke.color = outline
        draw(stroke)
    }

    /**
     * @param size Kantenlänge der Box in Pixeln
     * @param alpha 0..255; < 255 zeichnet in eine Ebene, damit Überlappungen nicht durchscheinen
     * @param angle Drehung in Grad (zum Wackeln)
     */
    fun unicorn(c: Canvas, cx: Float, cy: Float, size: Float, p: Palette, alpha: Int = 255, angle: Float = 0f) {
        val save = if (alpha < 255) {
            c.saveLayerAlpha(cx - size, cy - size, cx + size, cy + size, alpha)
        } else c.save()
        c.translate(cx, cy)
        c.rotate(angle)
        c.scale(size, size)
        c.translate(0.03f, 0.11f)
        stroke.strokeWidth = 0.028f

        // Schweif
        fs(c, p.mane, p.outline) { c.drawPath(tail, it) }
        // Beine mit Hufen
        for (x in legs) {
            tmp.set(x, 0.08f, x + 0.09f, 0.43f)
            fs(c, p.body, p.outline) { c.drawRoundRect(tmp, 0.03f, 0.03f, it) }
            tmp.set(x, 0.36f, x + 0.09f, 0.43f)
            fs(c, p.outline, p.outline) { c.drawRoundRect(tmp, 0.02f, 0.02f, it) }
        }
        // Körper, Hals, Ohr, Kopf
        fs(c, p.body, p.outline) { c.drawOval(bodyOval, it) }
        fs(c, p.body, p.outline) { c.drawPath(neck, it) }
        fill.color = p.body
        c.drawOval(bodyOval.left + 0.32f, bodyOval.top + 0.03f, bodyOval.right - 0.03f, bodyOval.bottom - 0.05f, fill)
        fs(c, p.body, p.outline) { c.drawPath(ear, it) }
        fs(c, p.body, p.outline) { c.drawOval(headOval, it) }
        fs(c, p.snout, p.outline) { c.drawOval(snoutOval, it) }
        // Horn (gold)
        fs(c, Color.parseColor("#FFD54F"), Color.parseColor("#B8860B")) { c.drawPath(horn, it) }
        stroke.color = Color.parseColor("#B8860B")
        c.drawLine(0.26f, -0.47f, 0.32f, -0.48f, stroke)
        c.drawLine(0.28f, -0.54f, 0.33f, -0.55f, stroke)
        // Mähne
        stroke.strokeWidth = 0.028f
        for (d in maneDots) fs(c, p.mane, p.outline) { c.drawCircle(d[0], d[1], d[2], it) }
        fill.color = p.mane
        for (d in maneDots) c.drawCircle(d[0], d[1], d[2] - 0.016f, fill)
        // Gesicht
        fill.color = Color.parseColor("#2B1B3A")
        c.drawCircle(0.29f, -0.32f, 0.035f, fill)
        fill.color = Color.WHITE
        c.drawCircle(0.30f, -0.335f, 0.012f, fill)
        fill.color = Color.argb(110, 255, 120, 160)
        c.drawCircle(0.34f, -0.24f, 0.03f, fill)
        fill.color = p.outline
        c.drawCircle(0.46f, -0.23f, 0.012f, fill)

        c.restoreToCount(save)
    }

    fun star(c: Canvas, cx: Float, cy: Float, r: Float, color: Int, rot: Float, paint: Paint) {
        val path = Path()
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * 0.45f
            val a = Math.toRadians((rot + i * 36 - 90).toDouble())
            val x = cx + (rr * cos(a)).toFloat()
            val y = cy + (rr * sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        c.drawPath(path, paint)
    }

    /** Haus mit Einhorn-Schild darauf (Quelle für Feld 2). */
    fun house(c: Canvas, r: RectF, p: Palette, highlight: Float) {
        val w = r.width()
        val h = r.height()
        stroke.strokeWidth = w * 0.025f
        val roofBottom = r.top + h * 0.40f
        val base = RectF(r.left + w * 0.10f, roofBottom - h * 0.02f, r.right - w * 0.10f, r.bottom)
        // Schornstein
        fs(c, Color.parseColor("#B0573B"), Color.parseColor("#6D2E1C")) {
            c.drawRect(r.left + w * 0.66f, r.top + h * 0.08f, r.left + w * 0.78f, r.top + h * 0.30f, it)
        }
        // Wand
        fs(c, Color.parseColor("#FBE7C6"), Color.parseColor("#8D5A2B")) { c.drawRect(base, it) }
        // Dach
        val roof = Path().apply {
            moveTo(r.left, roofBottom)
            lineTo(r.centerX(), r.top)
            lineTo(r.right, roofBottom)
            close()
        }
        fs(c, Color.parseColor("#E8665A"), Color.parseColor("#8E2A22")) { c.drawPath(roof, it) }
        // Torbogen, aus dem die Einhörner kommen
        val door = RectF(base.left + base.width() * 0.12f, base.top + base.height() * 0.12f,
            base.right - base.width() * 0.12f, base.bottom + 1f)
        val arch = Path().apply {
            moveTo(door.left, door.bottom)
            lineTo(door.left, door.top + door.width() * 0.35f)
            quadTo(door.centerX(), door.top - door.width() * 0.15f, door.right, door.top + door.width() * 0.35f)
            lineTo(door.right, door.bottom)
            close()
        }
        val glow = (200 + 55 * highlight).toInt().coerceIn(0, 255)
        fs(c, Color.rgb(255, glow, 200 - (40 * highlight).toInt()), Color.parseColor("#8D5A2B")) { c.drawPath(arch, it) }
        val s = minOf(door.width(), door.height()) * 0.95f
        unicorn(c, door.centerX(), door.bottom - s * 0.48f, s, p)
    }
}
