package de.playground.einhornrechnen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Das ganze Spiel: drei Wiesen  [Feld 1] + [Feld 2] = [Feld 3].
 *
 * Feld 1 zeigt a lila Einhörner. Das Kind zieht grüne Einhörner aus dem Haus unter Feld 2
 * in Feld 2. Feld 3 zeigt a + b Platzhalter (a lila, b grün). Mit „Play“ laufen alle
 * Einhörner auf ihre Plätze in Feld 3; passt die Anzahl, gibt es Sterne.
 */
class GameView(context: Context) : View(context) {

    // ---------------------------------------------------------------- Einstellungen
    private val prefs = context.getSharedPreferences("einhorn", Context.MODE_PRIVATE)
    private var showNumbers = prefs.getBoolean("numbers", false)
    private var maxSum = prefs.getInt("maxSum", 10)
    private var theme = Theme.entries.getOrElse(prefs.getInt("theme", 0)) { Theme.UNICORN }
    private val sound = SoundFx(context).apply { enabled = prefs.getBoolean("sound", true) }

    // ---------------------------------------------------------------- Figuren
    private class Sprite(val variant: Int, var x: Float, var y: Float, var size: Float) {
        private var fx = 0f; private var fy = 0f; private var fs = 0f
        private var tx = 0f; private var ty = 0f; private var ts = 0f
        private var t0 = 0L; private var dur = 1L; private var hop = 0f
        var animating = false; private set
        var onArrive: (() -> Unit)? = null

        fun moveTo(x: Float, y: Float, size: Float, now: Long, duration: Long, delay: Long = 0, hop: Float = 0f) {
            fx = this.x; fy = this.y; fs = this.size
            tx = x; ty = y; ts = size
            t0 = now + delay; dur = duration.coerceAtLeast(1); this.hop = hop
            animating = true
        }

        fun update(now: Long) {
            if (!animating) return
            if (now < t0) return
            val t = ((now - t0).toFloat() / dur).coerceIn(0f, 1f)
            val e = if (t < 0.5f) 2 * t * t else 1 - (-2 * t + 2) * (-2 * t + 2) / 2
            x = fx + (tx - fx) * e
            y = fy + (ty - fy) * e - hop * sin(PI.toFloat() * t)
            size = fs + (ts - fs) * e
            if (t >= 1f) {
                animating = false
                onArrive?.invoke(); onArrive = null
            }
        }
    }

    private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float,
                           val r: Float, val color: Int, var rot: Float, val vr: Float, var life: Float)

    private enum class Phase { EDIT, PLAYING, SUCCESS, FAIL }

    private var phase = Phase.EDIT
    private var a = 0
    private var b = 0
    private val field1 = mutableListOf<Sprite>()
    private val field2 = mutableListOf<Sprite>()
    private val leaving = mutableListOf<Sprite>()
    private var dragging: Sprite? = null
    private var dragDx = 0f
    private var dragDy = 0f
    private val particles = mutableListOf<Particle>()
    private var phaseStart = 0L
    private var generation = 0
    private var lastFrame = 0L
    private var lastTask = Pair(0, 0)

    // ---------------------------------------------------------------- Layout
    private var W = 1f
    private var H = 1f
    private val r1 = RectF()
    private val r2 = RectF()
    private val r3 = RectF()
    private val houseRect = RectF()
    private val playCenter = PointF()
    private var playRadius = 1f
    private val btnNumbers = RectF()
    private val btnLevel = RectF()
    private val btnNew = RectF()
    private val btnTheme = RectF()
    private val btnSound = RectF()
    private var cell = 1f        // Symbolgröße in Feld 1/2
    private var cell3 = 1f       // Symbolgröße in Feld 3
    private var labelY = 0f
    private val slots3 = mutableListOf<PointF>()
    private val decoration = mutableListOf<FloatArray>() // x, y, Typ, Farbe

    // ---------------------------------------------------------------- Farben/Paints
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val skyPaint = Paint()
    private val starColors = intArrayOf(
        Color.parseColor("#FFD54F"), Color.parseColor("#FF8A80"), Color.parseColor("#B388FF"),
        Color.parseColor("#80D8FF"), Color.parseColor("#CCFF90"), Color.parseColor("#FFFFFF")
    )

    init {
        isHapticFeedbackEnabled = true
    }

    // ================================================================ Layout

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        W = w.toFloat(); H = h.toFloat()
        val m = W * 0.03f
        val gap = W * 0.065f
        val unit = (W - 2 * m - 2 * gap) / 3.4f
        val top = H * 0.17f
        val fh = min(H * 0.47f, unit * 1.05f)
        r1.set(m, top, m + unit, top + fh)
        r2.set(r1.right + gap, top, r1.right + gap + unit, top + fh)
        r3.set(r2.right + gap, top, W - m, top + fh)
        labelY = top * 0.62f

        val bottomTop = r1.bottom + H * 0.04f
        val bottomH = H - bottomTop - H * 0.03f
        val hs = min(bottomH, unit * 0.75f)
        houseRect.set(r2.centerX() - hs * 0.55f, bottomTop, r2.centerX() + hs * 0.55f, bottomTop + hs)
        playRadius = min(bottomH * 0.38f, unit * 0.22f)
        playCenter.set(r3.centerX(), bottomTop + bottomH * 0.5f)

        val bs = min(bottomH * 0.55f, unit * 0.22f)
        val by = bottomTop + (bottomH - bs) / 2
        val bgap = (unit - 4 * bs) / 3
        btnNumbers.set(r1.left, by, r1.left + bs, by + bs)
        btnLevel.set(btnNumbers.right + bgap, by, btnNumbers.right + bgap + bs, by + bs)
        btnTheme.set(btnLevel.right + bgap, by, btnLevel.right + bgap + bs, by + bs)
        btnNew.set(r1.right - bs, by, r1.right, by + bs)
        val ss = top * 0.62f
        btnSound.set(m * 0.6f, (top - ss) / 2.6f, m * 0.6f + ss, (top - ss) / 2.6f + ss)

        cell = min(r1.width(), r1.height()) / 3f
        cell3 = min(r3.width() / 5.3f, r3.height() / 2.15f)

        val rnd = Random(7)
        decoration.clear()
        for (r in listOf(r1, r2, r3)) {
            repeat(14) {
                decoration.add(floatArrayOf(
                    r.left + r.width() * (0.06f + 0.88f * rnd.nextFloat()),
                    r.top + r.height() * (0.06f + 0.88f * rnd.nextFloat()),
                    if (rnd.nextFloat() < 0.3f) 1f else 0f,
                    rnd.nextInt(3).toFloat()
                ))
            }
        }
        skyPaint.shader = LinearGradient(0f, 0f, 0f, H,
            Color.parseColor("#8FD3F4"), Color.parseColor("#E3F6FF"), Shader.TileMode.CLAMP)

        if (a == 0) newTask() else relayout()
    }

    /** Würfelbild-Positionen (3x3-Raster) für 1..6, sonst ein Raster. */
    private fun fieldPositions(n: Int, r: RectF): Pair<List<PointF>, Float> {
        val dice = when (n) {
            1 -> listOf(1 to 1)
            2 -> listOf(0 to 0, 2 to 2)
            3 -> listOf(0 to 0, 1 to 1, 2 to 2)
            4 -> listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2)
            5 -> listOf(0 to 0, 2 to 0, 1 to 1, 0 to 2, 2 to 2)
            6 -> listOf(0 to 0, 0 to 1, 0 to 2, 2 to 0, 2 to 1, 2 to 2)
            else -> null
        }
        val side = min(r.width(), r.height())
        val ox = r.centerX() - side / 2
        val oy = r.centerY() - side / 2
        if (dice != null) {
            val c = side / 3f
            return dice.map { (col, row) -> PointF(ox + c * (col + 0.5f), oy + c * (row + 0.5f)) } to c * 0.95f
        }
        val cols = ceil(sqrt(n.toFloat())).toInt()
        val rows = ceil(n / cols.toFloat()).toInt()
        val c = min(r.width() / cols, r.height() / rows)
        val gy = r.centerY() - c * rows / 2
        val list = (0 until n).map { i ->
            val row = i / cols
            val inRow = if (row == rows - 1) n - row * cols else cols
            val rx = r.centerX() - c * inRow / 2
            PointF(rx + c * (i % cols + 0.5f), gy + c * (row + 0.5f))
        }
        return list to c * 0.95f
    }

    /** Feld 3 als Zehnerfeld: 2 Reihen à 5. */
    private fun computeSlots3() {
        slots3.clear()
        val total = a + b
        val cols = 5
        val rows = if (total > 5) 2 else 1
        val gy = r3.centerY() - cell3 * rows / 2
        val gx = r3.centerX() - cell3 * cols / 2
        for (i in 0 until total) {
            slots3.add(PointF(gx + cell3 * (i % cols + 0.5f), gy + cell3 * (i / cols + 0.5f)))
        }
    }

    private fun relayout() {
        computeSlots3()
        val now = SystemClock.uptimeMillis()
        val (p1, s1) = fieldPositions(field1.size, r1)
        field1.forEachIndexed { i, s -> s.moveTo(p1[i].x, p1[i].y, s1, now, 1) }
        reflowField2(now, 1)
        invalidate()
    }

    private fun reflowField2(now: Long, duration: Long = 220) {
        if (field2.isEmpty()) return
        val (p, s) = fieldPositions(field2.size, r2)
        field2.forEachIndexed { i, sp -> sp.moveTo(p[i].x, p[i].y, s, now, duration) }
    }

    // ================================================================ Spielablauf

    private fun newTask() {
        generation++
        particles.clear()
        leaving.clear()
        field1.clear()
        field2.clear()
        dragging = null
        var na: Int
        var nb: Int
        do {
            if (maxSum <= 5) {
                na = Random.nextInt(1, 5)
                nb = Random.nextInt(1, 6 - na)
            } else {
                na = Random.nextInt(1, 6)
                nb = Random.nextInt(1, 6)
            }
        } while (na to nb == lastTask)
        a = na; b = nb
        lastTask = na to nb
        computeSlots3()

        val now = SystemClock.uptimeMillis()
        val (p1, s1) = fieldPositions(a, r1)
        for (i in 0 until a) {
            val sp = Sprite(0, p1[i].x, -cell, s1)
            sp.moveTo(p1[i].x, p1[i].y, s1, now, 600, delay = i * 120L)
            sp.onArrive = { sound.land() }
            field1.add(sp)
        }
        phase = Phase.EDIT
        phaseStart = now
        invalidate()
    }

    private fun play() {
        if (phase != Phase.EDIT) return
        phase = Phase.PLAYING
        val now = SystemClock.uptimeMillis()
        phaseStart = now
        val gen = generation
        var delay = 0L
        field1.forEachIndexed { i, s ->
            val t = slots3[i]
            s.moveTo(t.x, t.y, cell3 * 0.92f, now, 700, delay, hop = cell * 0.8f)
            s.onArrive = { sound.note(i) }
            delay += 140
        }
        field2.forEachIndexed { j, s ->
            if (j < b) {
                val t = slots3[a + j]
                s.moveTo(t.x, t.y, cell3 * 0.92f, now, 700, delay, hop = cell * 0.8f)
                s.onArrive = { sound.note(a + j) }
                delay += 140
            }
        }
        postDelayed({
            if (gen != generation) return@postDelayed
            if (field2.size == b) success() else fail()
        }, delay + 750)
        invalidate()
    }

    private fun success() {
        phase = Phase.SUCCESS
        phaseStart = SystemClock.uptimeMillis()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        sound.success()
        burst(r3.centerX(), r3.centerY(), 50)
        invalidate()
    }

    private fun fail() {
        phase = Phase.FAIL
        phaseStart = SystemClock.uptimeMillis()
        sound.fail()
        val gen = generation
        postDelayed({
            if (gen != generation) return@postDelayed
            // Alle wieder zurück auf ihre Wiesen
            val now = SystemClock.uptimeMillis()
            val (p1, s1) = fieldPositions(field1.size, r1)
            field1.forEachIndexed { i, s -> s.moveTo(p1[i].x, p1[i].y, s1, now, 600, i * 60L, cell * 0.5f) }
            reflowField2(now, 600)
            sound.back()
            phase = Phase.EDIT
            phaseStart = now
            invalidate()
        }, 2200)
        invalidate()
    }

    private fun burst(x: Float, y: Float, n: Int) {
        repeat(n) {
            val ang = Random.nextFloat() * 2 * PI.toFloat()
            val sp = H * (0.4f + Random.nextFloat() * 0.9f)
            particles.add(Particle(x, y, sp * kotlin.math.cos(ang), sp * sin(ang) - H * 0.4f,
                H * (0.015f + Random.nextFloat() * 0.025f), starColors.random(),
                Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 720f, 1.6f + Random.nextFloat()))
        }
    }

    // ================================================================ Touch

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x
        val y = e.y
        val now = SystemClock.uptimeMillis()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (btnSound.contains(x, y)) {
                    sound.enabled = !sound.enabled
                    prefs.edit().putBoolean("sound", sound.enabled).apply()
                    click(); invalidate(); return true
                }
                if (btnNumbers.contains(x, y)) {
                    showNumbers = !showNumbers
                    prefs.edit().putBoolean("numbers", showNumbers).apply()
                    click(); invalidate(); return true
                }
                if (btnLevel.contains(x, y)) {
                    maxSum = if (maxSum == 10) 5 else 10
                    prefs.edit().putInt("maxSum", maxSum).apply()
                    click(); newTask(); return true
                }
                if (btnTheme.contains(x, y)) {
                    theme = Theme.entries[(theme.ordinal + 1) % Theme.entries.size]
                    prefs.edit().putInt("theme", theme.ordinal).apply()
                    click(); newTask(); return true
                }
                if (btnNew.contains(x, y)) {
                    click(); newTask(); return true
                }
                if (hypot(x - playCenter.x, y - playCenter.y) < playRadius * 1.2f) {
                    when (phase) {
                        Phase.EDIT -> { click(); play() }
                        Phase.SUCCESS -> { click(); newTask() }
                        else -> {}
                    }
                    return true
                }
                if (phase == Phase.SUCCESS) {
                    return true
                }
                if (phase != Phase.EDIT) return true

                // Einhorn in Feld 2 anfassen?
                for (i in field2.indices.reversed()) {
                    val s = field2[i]
                    if (abs(x - s.x) < s.size * 0.5f && abs(y - s.y) < s.size * 0.5f) {
                        field2.removeAt(i)
                        sound.pickup()
                        startDrag(s, x, y)
                        reflowField2(now)
                        return true
                    }
                }
                // Neues Einhorn aus dem Haus holen
                if (houseRect.contains(x, y) && field2.size < 10) {
                    val s = Sprite(1, x, y, cell * 0.95f)
                    startDrag(s, x, y)
                    s.y = y - cell * 0.35f
                    dragDy = -cell * 0.35f
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    sound.pickup()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                dragging?.let {
                    it.x = x + dragDx
                    it.y = y + dragDy
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val s = dragging ?: return true
                dragging = null
                val pad = cell * 0.4f
                val inField = s.x > r2.left - pad && s.x < r2.right + pad && s.y > r2.top - pad && s.y < r2.bottom + pad
                if (inField && phase == Phase.EDIT && field2.size < 10) {
                    field2.add(s)
                    reflowField2(now)
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    sound.drop()
                } else {
                    // zurück ins Haus
                    sound.back()
                    leaving.add(s)
                    s.onArrive = { leaving.remove(s) }
                    s.moveTo(houseRect.centerX(), houseRect.bottom - houseRect.height() * 0.25f, cell * 0.3f, now, 350)
                }
                invalidate()
            }
        }
        return true
    }

    private fun startDrag(s: Sprite, x: Float, y: Float) {
        dragging = s
        dragDx = s.x - x
        dragDy = s.y - y
        invalidate()
    }

    private fun click() {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        sound.tap()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        sound.release()
    }

    // ================================================================ Zeichnen

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1000f).coerceAtMost(0.05f)
        lastFrame = now
        var animating = false
        for (s in field1) { s.update(now); animating = animating or s.animating }
        for (s in field2) { s.update(now); animating = animating or s.animating }
        for (s in leaving.toList()) { s.update(now); animating = true }

        drawBackground(c)
        drawField(c, r1); drawField(c, r2); drawField(c, r3)
        drawOperators(c)
        drawSlots(c, now)
        Painter.house(c, houseRect, theme,
            if (phase == Phase.EDIT && field2.isEmpty()) (0.5f + 0.5f * sin(now / 300f)) else 0f)
        drawPlayButton(c, now)
        drawButtons(c)
        if (showNumbers) drawNumbers(c)

        val t = (now - phaseStart) / 1000f
        field1.forEachIndexed { i, s ->
            var dy = 0f
            if (phase == Phase.SUCCESS) dy = -abs(sin(t * 6f + i * 0.7f)) * cell3 * 0.18f
            Painter.symbol(c, theme, s.variant, s.x, s.y + dy, s.size)
        }
        field2.forEachIndexed { j, s ->
            var dy = 0f
            var ang = 0f
            if (phase == Phase.SUCCESS) dy = -abs(sin(t * 6f + (a + j) * 0.7f)) * cell3 * 0.18f
            if (phase == Phase.FAIL && j >= b) ang = sin(t * 18f) * 14f   // zu viele: wackeln
            Painter.symbol(c, theme, s.variant, s.x, s.y + dy, s.size, angle = ang)
        }
        for (s in leaving) Painter.symbol(c, theme, s.variant, s.x, s.y, s.size)
        dragging?.let { Painter.symbol(c, theme, it.variant, it.x, it.y, it.size * 1.1f) }

        if (particles.isNotEmpty()) {
            val g = H * 1.4f
            val it = particles.iterator()
            while (it.hasNext()) {
                val p = it.next()
                p.vy += g * dt
                p.x += p.vx * dt; p.y += p.vy * dt
                p.rot += p.vr * dt
                p.life -= dt
                if (p.life <= 0 || p.y > H + p.r) it.remove()
                else Painter.star(c, p.x, p.y, p.r, p.color, p.rot, paint)
            }
            animating = true
        }
        if (phase == Phase.SUCCESS && now - phaseStart < 1800 && Random.nextFloat() < 0.25f) {
            burst(r3.left + Random.nextFloat() * r3.width(), r3.top + Random.nextFloat() * r3.height() * 0.5f, 6)
        }

        // Weiterzeichnen, solange sich etwas bewegt (Haus leuchtet, Hüpfen, Wackeln, Flug)
        val busy = animating || dragging != null || phase != Phase.EDIT || field2.isEmpty()
        if (busy) postInvalidateOnAnimation()
    }

    private fun drawBackground(c: Canvas) {
        c.drawRect(0f, 0f, W, H, skyPaint)
        // Sonne
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#FFE082")
        c.drawCircle(W * 0.95f, H * 0.06f, H * 0.11f, paint)
        // Hügel im Hintergrund
        paint.color = Color.parseColor("#A5D98F")
        val hill = Path().apply {
            moveTo(0f, H * 0.55f)
            quadTo(W * 0.25f, H * 0.38f, W * 0.5f, H * 0.52f)
            quadTo(W * 0.75f, H * 0.36f, W, H * 0.5f)
            lineTo(W, H); lineTo(0f, H); close()
        }
        c.drawPath(hill, paint)
        paint.color = Color.parseColor("#8BCB73")
        c.drawRect(0f, r1.bottom + H * 0.02f, W, H, paint)
    }

    private fun drawField(c: Canvas, r: RectF) {
        val rad = r.width() * 0.08f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(60, 0, 60, 0)
        c.drawRoundRect(r.left + rad * 0.15f, r.top + rad * 0.25f, r.right + rad * 0.15f, r.bottom + rad * 0.25f, rad, rad, paint)
        paint.color = Color.WHITE
        paint.shader = LinearGradient(0f, r.top, 0f, r.bottom,
            Color.parseColor("#7ED66B"), Color.parseColor("#4FAE45"), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rad, rad, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = rad * 0.12f
        paint.color = Color.parseColor("#2F7D2A")
        c.drawRoundRect(r, rad, rad, paint)

        // Grasbüschel und Blümchen
        paint.strokeCap = Paint.Cap.ROUND
        val u = r.width() * 0.018f
        for (d in decoration) {
            if (!r.contains(d[0], d[1])) continue
            if (d[2] == 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = u * 0.45f
                paint.color = Color.parseColor("#3E9A37")
                c.drawLine(d[0], d[1], d[0] - u, d[1] - u * 2.2f, paint)
                c.drawLine(d[0], d[1], d[0], d[1] - u * 2.8f, paint)
                c.drawLine(d[0], d[1], d[0] + u, d[1] - u * 2.2f, paint)
            } else {
                paint.style = Paint.Style.FILL
                paint.color = when (d[3].toInt()) { 0 -> Color.WHITE; 1 -> Color.parseColor("#FFF59D"); else -> Color.parseColor("#F8BBD0") }
                for (k in 0 until 5) {
                    val ang = k * 2 * PI / 5
                    c.drawCircle(d[0] + (u * kotlin.math.cos(ang)).toFloat(), d[1] + (u * sin(ang)).toFloat(), u * 0.75f, paint)
                }
                paint.color = Color.parseColor("#FFB300")
                c.drawCircle(d[0], d[1], u * 0.6f, paint)
            }
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawOperators(c: Canvas) {
        val y = r1.centerY()
        val len = (r2.left - r1.right) * 0.32f
        val th = len * 0.45f
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        fun bar(x0: Float, y0: Float, x1: Float, y1: Float) {
            paint.color = Color.parseColor("#2F5D2A"); paint.strokeWidth = th * 1.45f
            c.drawLine(x0, y0, x1, y1, paint)
            paint.color = Color.WHITE; paint.strokeWidth = th
            c.drawLine(x0, y0, x1, y1, paint)
        }
        // Plus
        val px = (r1.right + r2.left) / 2
        bar(px - len, y, px + len, y)
        bar(px, y - len, px, y + len)
        paint.color = Color.WHITE; paint.strokeWidth = th
        c.drawLine(px - len, y, px + len, y, paint)
        // Gleich
        val ex = (r2.right + r3.left) / 2
        bar(ex - len, y - len * 0.5f, ex + len, y - len * 0.5f)
        bar(ex - len, y + len * 0.5f, ex + len, y + len * 0.5f)
        paint.style = Paint.Style.FILL
    }

    /** Platzhalter in Feld 3: a lila, b grün (blass). */
    private fun drawSlots(c: Canvas, now: Long) {
        for (i in slots3.indices) {
            val p = slots3[i]
            val variant = if (i < a) 0 else 1
            var scale = 1f
            if (phase == Phase.FAIL && i >= a + field2.size) {
                scale = 1f + 0.12f * sin((now - phaseStart) / 110f)   // fehlende Plätze pulsieren
            }
            paint.style = Paint.Style.FILL
            paint.color = (Painter.tint(theme, variant) and 0x00FFFFFF) or (150 shl 24)
            c.drawCircle(p.x, p.y, cell3 * 0.46f * scale, paint)
            Painter.symbol(c, theme, variant, p.x, p.y, cell3 * 0.88f * scale, alpha = 120)
        }
    }

    private fun drawPlayButton(c: Canvas, now: Long) {
        val cx = playCenter.x
        val cy = playCenter.y
        val r = playRadius
        val enabled = phase == Phase.EDIT || phase == Phase.SUCCESS
        val pulse = if (phase == Phase.SUCCESS) 1f + 0.06f * sin(now / 180f) else 1f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(60, 0, 50, 0)
        c.drawCircle(cx + r * 0.05f, cy + r * 0.08f, r * pulse, paint)
        paint.color = if (!enabled) Color.parseColor("#9E9E9E")
        else if (phase == Phase.SUCCESS) Color.parseColor("#FFB300") else Color.parseColor("#2E9E3E")
        c.drawCircle(cx, cy, r * pulse, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.08f
        paint.color = Color.WHITE
        c.drawCircle(cx, cy, r * pulse * 0.96f, paint)
        paint.style = Paint.Style.FILL
        val path = Path()
        if (phase == Phase.SUCCESS) {
            // Pfeil -> nächste Aufgabe
            val s = r * 0.5f
            path.moveTo(cx - s, cy - s * 0.25f); path.lineTo(cx + s * 0.1f, cy - s * 0.25f)
            path.lineTo(cx + s * 0.1f, cy - s * 0.7f); path.lineTo(cx + s * 0.85f, cy)
            path.lineTo(cx + s * 0.1f, cy + s * 0.7f); path.lineTo(cx + s * 0.1f, cy + s * 0.25f)
            path.lineTo(cx - s, cy + s * 0.25f); path.close()
        } else {
            path.moveTo(cx - r * 0.3f, cy - r * 0.45f)
            path.lineTo(cx + r * 0.5f, cy)
            path.lineTo(cx - r * 0.3f, cy + r * 0.45f)
            path.close()
        }
        c.drawPath(path, paint)
    }

    private fun drawButtons(c: Canvas) {
        fun base(r: RectF, active: Boolean) {
            val rad = r.width() * 0.22f
            paint.style = Paint.Style.FILL
            paint.color = if (active) Color.parseColor("#FFF3C4") else Color.argb(200, 255, 255, 255)
            c.drawRoundRect(r, rad, rad, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = r.width() * 0.05f
            paint.color = if (active) Color.parseColor("#FFB300") else Color.parseColor("#5D8A55")
            c.drawRoundRect(r, rad, rad, paint)
            paint.style = Paint.Style.FILL
        }
        // Lautsprecher – Ton an/aus
        base(btnSound, false)
        run {
            val r = btnSound
            val u = r.width()
            val cx = r.left + u * 0.38f; val cy = r.centerY()
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#2E7D32")
            val sp = Path().apply {
                moveTo(cx - u * 0.2f, cy - u * 0.09f); lineTo(cx - u * 0.07f, cy - u * 0.09f)
                lineTo(cx + u * 0.08f, cy - u * 0.22f); lineTo(cx + u * 0.08f, cy + u * 0.22f)
                lineTo(cx - u * 0.07f, cy + u * 0.09f); lineTo(cx - u * 0.2f, cy + u * 0.09f); close()
            }
            c.drawPath(sp, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = u * 0.06f
            paint.strokeCap = Paint.Cap.ROUND
            if (sound.enabled) {
                for (k in 1..2) {
                    val rr = u * (0.1f + 0.1f * k)
                    c.drawArc(cx + u * 0.08f - rr, cy - rr, cx + u * 0.08f + rr, cy + rr, -45f, 90f, false, paint)
                }
            } else {
                paint.color = Color.parseColor("#D84315")
                val x0 = cx + u * 0.16f; val d = u * 0.11f
                c.drawLine(x0, cy - d, x0 + 2 * d, cy + d, paint)
                c.drawLine(x0, cy + d, x0 + 2 * d, cy - d, paint)
            }
            paint.style = Paint.Style.FILL
        }

        // 1 2 3 – Zahlen an/aus
        base(btnNumbers, showNumbers)
        text.textSize = btnNumbers.height() * 0.38f
        text.color = if (showNumbers) Color.parseColor("#5E2785") else Color.parseColor("#9E9E9E")
        c.drawText("123", btnNumbers.centerX(), btnNumbers.centerY() + text.textSize * 0.35f, text)

        // Zahlenraum 5 / 10
        base(btnLevel, false)
        text.textSize = btnLevel.height() * 0.42f
        text.color = Color.parseColor("#2E7D32")
        c.drawText("≤$maxSum", btnLevel.centerX(), btnLevel.centerY() + text.textSize * 0.35f, text)

        // Symbol wechseln: zeigt das aktuelle Symbol
        base(btnTheme, false)
        Painter.symbol(c, theme, 0, btnTheme.centerX(), btnTheme.centerY(), btnTheme.width() * 0.78f)

        // Neue Aufgabe (Kreispfeil)
        base(btnNew, false)
        val cx = btnNew.centerX(); val cy = btnNew.centerY(); val rr = btnNew.width() * 0.25f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = btnNew.width() * 0.09f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.parseColor("#2E7D32")
        c.drawArc(cx - rr, cy - rr, cx + rr, cy + rr, -60f, 290f, false, paint)
        paint.style = Paint.Style.FILL
        val ang = Math.toRadians(-60.0)
        val hx = cx + (rr * kotlin.math.cos(ang)).toFloat()
        val hy = cy + (rr * sin(ang)).toFloat()
        val hs = btnNew.width() * 0.16f
        val head = Path().apply {
            moveTo(hx - hs, hy - hs * 0.6f)
            lineTo(hx + hs * 0.6f, hy - hs * 0.9f)
            lineTo(hx + hs * 0.2f, hy + hs * 0.8f)
            close()
        }
        c.drawPath(head, paint)
    }

    private fun drawNumbers(c: Canvas) {
        val values = listOf(r1 to a, r2 to field2.size, r3 to a + b)
        text.textSize = H * 0.12f
        for ((r, v) in values) {
            text.style = Paint.Style.STROKE
            text.strokeWidth = text.textSize * 0.12f
            text.strokeJoin = Paint.Join.ROUND
            text.color = Color.parseColor("#2F5D2A")
            c.drawText(v.toString(), r.centerX(), labelY + text.textSize * 0.35f, text)
            text.style = Paint.Style.FILL
            text.color = Color.WHITE
            c.drawText(v.toString(), r.centerX(), labelY + text.textSize * 0.35f, text)
        }
    }
}
