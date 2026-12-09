package de.playground.einhornrechnen

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** Farbschema eines Symbols (Körper, Mähne, Umriss). */
/** Die wählbaren Symbole. Variante 0 = Feld 1, Variante 1 = Feld 2 / Haus. */
enum class Theme { UNICORN, APPLE, STAR, FAIRY, LADYBUG, FLOWER }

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
    fun house(c: Canvas, r: RectF, theme: Theme, highlight: Float) {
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
        symbol(c, theme, 1, door.centerX(), door.bottom - s * 0.48f, s)
    }

    // ================================================================ weitere Symbole

    /** Zeichnet das Symbol eines Themas in Variante 0 (Feld 1) oder 1 (Feld 2). */
    fun symbol(c: Canvas, theme: Theme, variant: Int, cx: Float, cy: Float, size: Float,
               alpha: Int = 255, angle: Float = 0f) {
        if (theme == Theme.UNICORN) {
            unicorn(c, cx, cy, size, if (variant == 0) PURPLE else GREEN, alpha, angle)
            return
        }
        val save = if (alpha < 255) c.saveLayerAlpha(cx - size, cy - size, cx + size, cy + size, alpha) else c.save()
        c.translate(cx, cy)
        c.rotate(angle)
        c.scale(size, size)
        stroke.strokeWidth = 0.028f
        when (theme) {
            Theme.APPLE -> apple(c, variant)
            Theme.STAR -> starFace(c, variant)
            Theme.FAIRY -> fairy(c, variant)
            Theme.LADYBUG -> ladybug(c, variant)
            Theme.FLOWER -> flower(c, variant)
            Theme.UNICORN -> {}
        }
        c.restoreToCount(save)
    }

    /** Helle Tönung für die Platzhalter-Kreise in Feld 3. */
    fun tint(theme: Theme, variant: Int): Int = when (theme) {
        Theme.UNICORN -> if (variant == 0) PURPLE.snout else GREEN.snout
        Theme.APPLE -> if (variant == 0) col("#FFCDD2") else col("#DCEDC8")
        Theme.STAR -> if (variant == 0) col("#FFF59D") else col("#B3E5FC")
        Theme.FAIRY -> if (variant == 0) col("#F8BBD0") else col("#BBDEFB")
        Theme.LADYBUG -> if (variant == 0) col("#FFCDD2") else col("#FFF9C4")
        Theme.FLOWER -> if (variant == 0) col("#F8BBD0") else col("#C5CAE9")
    }

    private fun col(hex: String) = Color.parseColor(hex)

    private fun face(cv: Canvas, x: Float, y: Float, s: Float, dark: Int) {
        fill.color = dark
        cv.drawCircle(x - 0.09f * s, y, 0.035f * s, fill)
        cv.drawCircle(x + 0.09f * s, y, 0.035f * s, fill)
        fill.color = Color.WHITE
        cv.drawCircle(x - 0.08f * s, y - 0.012f * s, 0.012f * s, fill)
        cv.drawCircle(x + 0.10f * s, y - 0.012f * s, 0.012f * s, fill)
        stroke.color = dark
        val w = stroke.strokeWidth
        stroke.strokeWidth = 0.025f * s
        cv.drawArc(x - 0.07f * s, y - 0.02f * s, x + 0.07f * s, y + 0.1f * s, 20f, 140f, false, stroke)
        stroke.strokeWidth = w
        fill.color = Color.argb(110, 255, 110, 150)
        cv.drawCircle(x - 0.15f * s, y + 0.06f * s, 0.035f * s, fill)
        cv.drawCircle(x + 0.15f * s, y + 0.06f * s, 0.035f * s, fill)
    }

    private fun apple(cv: Canvas, v: Int) {
        val body = if (v == 0) col("#E53935") else col("#8BC34A")
        val dark = if (v == 0) col("#8E1B1B") else col("#33691E")
        val path = Path().apply {
            moveTo(0f, -0.24f)
            cubicTo(0.22f, -0.42f, 0.50f, -0.26f, 0.42f, 0.06f)
            cubicTo(0.36f, 0.34f, 0.18f, 0.46f, 0f, 0.38f)
            cubicTo(-0.18f, 0.46f, -0.36f, 0.34f, -0.42f, 0.06f)
            cubicTo(-0.50f, -0.26f, -0.22f, -0.42f, 0f, -0.24f)
            close()
        }
        fs(cv, body, dark) { cv.drawPath(path, it) }
        // Stiel und Blatt
        stroke.color = col("#6D4C41"); stroke.strokeWidth = 0.05f
        cv.drawLine(0f, -0.24f, 0.05f, -0.45f, stroke)
        stroke.strokeWidth = 0.028f
        cv.save(); cv.rotate(-30f, 0.18f, -0.38f)
        fs(cv, col("#66BB6A"), col("#2E7D32")) { cv.drawOval(0.06f, -0.44f, 0.32f, -0.32f, it) }
        cv.restore()
        // Glanzpunkt
        fill.color = Color.argb(150, 255, 255, 255)
        cv.drawOval(-0.30f, -0.18f, -0.16f, 0.02f, fill)
        face(cv, 0f, 0.06f, 1f, dark)
    }

    private fun starFace(cv: Canvas, v: Int) {
        val body = if (v == 0) col("#FFD54F") else col("#4FC3F7")
        val dark = if (v == 0) col("#B8860B") else col("#01579B")
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) 0.48f else 0.22f
            val a = Math.toRadians((i * 36 - 90).toDouble())
            val x = (r * kotlin.math.cos(a)).toFloat()
            val y = (r * kotlin.math.sin(a)).toFloat() + 0.04f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fs(cv, body, dark) { cv.drawPath(path, it) }
        fill.color = Color.argb(120, 255, 255, 255)
        cv.drawCircle(-0.06f, -0.12f, 0.05f, fill)
        face(cv, 0f, 0.06f, 0.9f, dark)
    }

    private fun fairy(cv: Canvas, v: Int) {
        val dress = if (v == 0) col("#F06292") else col("#64B5F6")
        val dark = if (v == 0) col("#880E4F") else col("#0D47A1")
        val hair = if (v == 0) col("#FFCA28") else col("#8D6E63")
        // Flügel (durchscheinend)
        fill.color = Color.argb(150, 225, 245, 255)
        stroke.color = col("#81D4FA")
        for (sx in floatArrayOf(-1f, 1f)) {
            cv.save(); cv.scale(sx, 1f)
            cv.drawOval(0.04f, -0.22f, 0.44f, 0.04f, fill); cv.drawOval(0.04f, -0.22f, 0.44f, 0.04f, stroke)
            cv.drawOval(0.04f, -0.02f, 0.34f, 0.20f, fill); cv.drawOval(0.04f, -0.02f, 0.34f, 0.20f, stroke)
            cv.restore()
        }
        // Beine
        stroke.color = col("#5D4037"); stroke.strokeWidth = 0.04f
        cv.drawLine(-0.06f, 0.30f, -0.07f, 0.44f, stroke)
        cv.drawLine(0.06f, 0.30f, 0.07f, 0.44f, stroke)
        stroke.strokeWidth = 0.028f
        // Kleid
        val d = Path().apply {
            moveTo(-0.07f, -0.10f); lineTo(0.07f, -0.10f); lineTo(0.22f, 0.32f)
            quadTo(0f, 0.38f, -0.22f, 0.32f); close()
        }
        fs(cv, dress, dark) { cv.drawPath(d, it) }
        // Zauberstab
        stroke.color = col("#8D6E63"); stroke.strokeWidth = 0.03f
        cv.drawLine(0.12f, 0.02f, 0.32f, -0.22f, stroke)
        stroke.strokeWidth = 0.028f
        star(cv, 0.33f, -0.24f, 0.08f, col("#FFD54F"), 0f, fill)
        // Kopf mit Haaren
        fs(cv, hair, dark) { cv.drawCircle(0f, -0.25f, 0.17f, it) }
        fs(cv, col("#FFE0C2"), col("#A1887F")) { cv.drawCircle(0f, -0.22f, 0.13f, it) }
        fill.color = hair
        cv.drawArc(-0.15f, -0.40f, 0.15f, -0.14f, 180f, 180f, true, fill)
        face(cv, 0f, -0.22f, 0.7f, col("#4E342E"))
    }

    private fun ladybug(cv: Canvas, v: Int) {
        val body = if (v == 0) col("#E53935") else col("#FDD835")
        val dark = col("#212121")
        // Fühler
        stroke.color = dark; stroke.strokeWidth = 0.03f
        cv.drawLine(-0.06f, -0.36f, -0.16f, -0.50f, stroke)
        cv.drawLine(0.06f, -0.36f, 0.16f, -0.50f, stroke)
        fill.color = dark
        cv.drawCircle(-0.16f, -0.50f, 0.03f, fill); cv.drawCircle(0.16f, -0.50f, 0.03f, fill)
        // Beinchen
        for (y in floatArrayOf(-0.05f, 0.12f, 0.28f)) {
            cv.drawLine(-0.36f, y, -0.46f, y + 0.06f, stroke)
            cv.drawLine(0.36f, y, 0.46f, y + 0.06f, stroke)
        }
        stroke.strokeWidth = 0.028f
        // Kopf
        fs(cv, dark, dark) { cv.drawCircle(0f, -0.26f, 0.17f, it) }
        // Körper
        fs(cv, body, dark) { cv.drawCircle(0f, 0.08f, 0.37f, it) }
        stroke.color = dark
        cv.drawLine(0f, -0.28f, 0f, 0.45f, stroke)
        fill.color = dark
        for (p in arrayOf(floatArrayOf(-0.18f, -0.06f, 0.07f), floatArrayOf(0.18f, -0.06f, 0.07f),
                floatArrayOf(-0.22f, 0.18f, 0.06f), floatArrayOf(0.22f, 0.18f, 0.06f),
                floatArrayOf(-0.09f, 0.32f, 0.05f), floatArrayOf(0.09f, 0.32f, 0.05f))) {
            cv.drawCircle(p[0], p[1], p[2], fill)
        }
        fill.color = Color.argb(110, 255, 255, 255)
        cv.drawOval(-0.26f, -0.18f, -0.12f, -0.08f, fill)
        // Augen
        fill.color = Color.WHITE
        cv.drawCircle(-0.07f, -0.30f, 0.045f, fill); cv.drawCircle(0.07f, -0.30f, 0.045f, fill)
        fill.color = dark
        cv.drawCircle(-0.065f, -0.295f, 0.02f, fill); cv.drawCircle(0.075f, -0.295f, 0.02f, fill)
    }

    private fun flower(cv: Canvas, v: Int) {
        val petal = if (v == 0) col("#F06292") else col("#7986CB")
        val dark = if (v == 0) col("#880E4F") else col("#1A237E")
        // Stiel und Blätter
        stroke.color = col("#2E7D32"); stroke.strokeWidth = 0.05f
        cv.drawLine(0f, 0.05f, 0f, 0.46f, stroke)
        stroke.strokeWidth = 0.028f
        cv.save(); cv.rotate(-35f, 0.12f, 0.30f)
        fs(cv, col("#66BB6A"), col("#2E7D32")) { cv.drawOval(0.0f, 0.24f, 0.26f, 0.36f, it) }
        cv.restore()
        cv.save(); cv.rotate(35f, -0.12f, 0.36f)
        fs(cv, col("#66BB6A"), col("#2E7D32")) { cv.drawOval(-0.26f, 0.30f, 0.0f, 0.42f, it) }
        cv.restore()
        // Blütenblätter
        val cy = -0.12f
        for (k in 0 until 6) {
            val a = Math.toRadians(k * 60.0)
            val x = (0.2f * kotlin.math.cos(a)).toFloat()
            val y = cy + (0.2f * kotlin.math.sin(a)).toFloat()
            fs(cv, petal, dark) { cv.drawCircle(x, y, 0.14f, it) }
        }
        fs(cv, col("#FFD54F"), col("#F57F17")) { cv.drawCircle(0f, cy, 0.15f, it) }
        face(cv, 0f, cy - 0.01f, 0.75f, col("#5D4037"))
    }
}
