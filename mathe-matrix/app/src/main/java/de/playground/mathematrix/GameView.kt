package de.playground.mathematrix

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Oberfläche und Bedienung: Startbildschirm, Anleitung und Spielfeld.
 * Die Regeln stecken in [Game], das Zeichnen der Bausteine in [Painter].
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context) : View(context) {

    internal enum class Screen { TITLE, HELP, GAME }

    /** Knopf mit Fläche; wird je Bild nur gezeichnet und angenommen, wenn er in [buttons] steht. */
    internal class Button(val action: () -> Unit) {
        val rect = RectF()
    }

    // ---------------------------------------------------------------- Zustand
    private val prefs = context.getSharedPreferences("mathematrix", Context.MODE_PRIVATE)
    private val sound = SoundFx(context).apply { enabled = prefs.getBoolean("sound", true) }
    private val painter = Painter()

    internal var game: Game? = Game.decode(prefs.getString("game", null))
        private set
    private var best = prefs.getInt("best", 0)
    private var newBest = false

    internal var screen = Screen.TITLE
        private set
    private var helpPage = 0
    private var helpReturn = Screen.TITLE

    // Laufende Animation des letzten Zugs
    private var last: MoveResult? = null
    private var fresh = emptyList<Int>()
    private var moveStart = 0L
    private var screenStart = SystemClock.uptimeMillis()

    // ---------------------------------------------------------------- Layout
    private var safeTop = 0
    private var safeBottom = 0
    private var colW = 1f              // Breite der Inhaltsspalte (auf Tablets schmaler als der Bildschirm)
    private var contentTop = 0f
    private var contentH = 1f
    private val frame = RectF()
    private val board = RectF()
    private var cell = 1f
    private var gap = 1f

    internal val btnClose = Button { show(Screen.TITLE) }
    internal val btnHelp = Button { openHelp(Screen.GAME) }
    internal val btnSound = Button { toggleSound() }
    internal val btnStart = Button { start() }
    internal val btnNewGame = Button { newGame() }
    internal val btnNext = Button { nextHelpPage() }
    internal val btnSkip = Button { closeHelp() }
    internal val btnOverlay = Button { confirmOverlay() }

    // ---------------------------------------------------------------- Eingabe
    private val swipeDistance = 24 * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var swiped = false
    private var pressed: Button? = null

    // ================================================================ Layout

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            safeTop = insets.displayCutout?.safeInsetTop ?: 0
            safeBottom = insets.displayCutout?.safeInsetBottom ?: 0
            layout()
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = layout()

    private fun layout() {
        if (width == 0 || height == 0) return
        val w = width.toFloat()
        val cx = w / 2
        contentTop = safeTop.toFloat()
        contentH = height - contentTop - safeBottom
        colW = min(w, contentH * 0.60f)
        val m = colW * 0.045f
        frame.set(m, contentTop + m, w - m, contentTop + contentH - m)

        val side = colW * 0.84f
        val by = contentTop + contentH * 0.54f - side / 2
        board.set(cx - side / 2, by, cx + side / 2, by + side)
        gap = side * 0.035f
        cell = (side - gap * (Game.SIZE + 1)) / Game.SIZE

        val bs = colW * 0.125f
        val bt = frame.top + m * 0.7f
        btnClose.rect.set(board.left, bt, board.left + bs, bt + bs)
        btnSound.rect.set(board.right - bs, bt, board.right, bt + bs)
        btnHelp.rect.set(board.right - bs * 2.2f, bt, board.right - bs * 1.2f, bt + bs)

        fun place(b: Button, cy: Float, bw: Float, bh: Float) =
            b.rect.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
        place(btnStart, contentTop + contentH * 0.765f, colW * 0.74f, colW * 0.14f)
        place(btnNewGame, contentTop + contentH * 0.86f, colW * 0.52f, colW * 0.12f)
        place(btnNext, contentTop + contentH * 0.80f, colW * 0.46f, colW * 0.14f)
        place(btnSkip, contentTop + contentH * 0.89f, colW * 0.46f, colW * 0.12f)
        place(btnOverlay, board.bottom - side * 0.20f, side * 0.66f, colW * 0.14f)

        // Auf Höhe des Spielfelds soll ein Wisch vom Rand nicht als „Zurück“-Geste gelten.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            systemGestureExclusionRects = listOf(Rect(0, board.top.toInt(), width, board.bottom.toInt()))
        }
        invalidate()
    }

    private fun cellX(i: Int) = board.left + gap + cell / 2 + (i % Game.SIZE) * (cell + gap)
    private fun cellY(i: Int) = board.top + gap + cell / 2 + (i / Game.SIZE) * (cell + gap)

    // ================================================================ Ablauf

    private fun show(s: Screen) {
        screen = s
        screenStart = SystemClock.uptimeMillis()
        pressed = null
        invalidate()
    }

    /** Läuft noch eine Partie, die man fortsetzen kann? */
    private fun canResume() = game.let { it != null && it.status != Status.OVER }

    private fun start() {
        if (!canResume()) newGame() else enterGame()
    }

    private fun newGame() {
        val g = Game.start()
        game = g
        newBest = false
        last = null
        fresh = g.cells.indices.filter { g.cells[it] != 0 }
        moveStart = SystemClock.uptimeMillis()
        save()
        enterGame()
    }

    private fun enterGame() {
        if (prefs.getBoolean("helpSeen", false)) show(Screen.GAME) else openHelp(Screen.GAME)
    }

    private fun openHelp(returnTo: Screen) {
        helpPage = 0
        helpReturn = returnTo
        show(Screen.HELP)
    }

    private fun nextHelpPage() {
        if (helpPage == HELP_PAGES - 1) closeHelp() else {
            helpPage++
            show(Screen.HELP)
        }
    }

    private fun closeHelp() {
        prefs.edit().putBoolean("helpSeen", true).apply()
        show(helpReturn)
    }

    private fun toggleSound() {
        sound.enabled = !sound.enabled
        prefs.edit().putBoolean("sound", sound.enabled).apply()
        invalidate()
    }

    private fun confirmOverlay() {
        val g = game ?: return
        if (g.status == Status.WON) {
            g.continueAfterWin()
            save()
            invalidate()
        } else newGame()
    }

    internal fun move(dir: Direction) {
        val g = game ?: return
        if (g.status != Status.RUNNING) return
        val result = g.move(dir) ?: return
        last = result
        fresh = listOf(result.spawned)
        moveStart = SystemClock.uptimeMillis()
        if (g.score > best) {
            best = g.score
            newBest = true
        }
        save()
        if (result.merged.isEmpty()) sound.slide() else sound.merge(result.merged.maxOf { g.cells[it] })
        when (g.status) {
            Status.WON -> {
                sound.won()
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            Status.OVER -> sound.over()
            Status.RUNNING -> Unit
        }
        invalidate()
    }

    private fun save() {
        prefs.edit().putString("game", game?.encode()).putInt("best", best).apply()
    }

    /** Zurück-Taste; liefert false, wenn die App geschlossen werden soll. */
    fun goBack(): Boolean {
        when (screen) {
            Screen.TITLE -> return false
            Screen.HELP -> closeHelp()
            Screen.GAME -> show(Screen.TITLE)
        }
        return true
    }

    fun release() = sound.release()

    /** Setzt einen Spielstand und zeigt ihn an (für Tests). */
    internal fun load(g: Game) {
        game = g
        last = null
        fresh = emptyList()
        show(Screen.GAME)
    }

    // ================================================================ Eingabe

    private fun buttons(): List<Button> = when (screen) {
        Screen.TITLE -> if (canResume()) listOf(btnStart, btnNewGame) else listOf(btnStart)
        Screen.HELP -> if (helpPage < HELP_PAGES - 1) listOf(btnNext, btnSkip) else listOf(btnNext)
        Screen.GAME -> listOf(btnClose, btnHelp, btnSound) + if (overlayAlpha() >= 1f) listOf(btnOverlay) else emptyList()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                swiped = false
                pressed = buttons().firstOrNull { it.rect.contains(e.x, e.y) }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressed?.rect?.contains(e.x, e.y) == false) {
                    pressed = null
                    invalidate()
                }
                if (!swiped && pressed == null) detectSwipe(e.x - downX, e.y - downY)
            }
            MotionEvent.ACTION_UP -> {
                val b = pressed
                pressed = null
                invalidate()
                if (b != null) {
                    b.action()
                    sound.tap()
                } else if (!swiped) {
                    detectSwipe(e.x - downX, e.y - downY)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = null
                invalidate()
            }
        }
        return true
    }

    /** Löst pro Fingerbewegung höchstens einen Zug aus – schon während des Wischens, nicht erst beim Loslassen. */
    private fun detectSwipe(dx: Float, dy: Float) {
        if (maxOf(abs(dx), abs(dy)) < swipeDistance) return
        swiped = true
        if (screen != Screen.GAME) return
        move(when {
            abs(dx) > abs(dy) -> if (dx > 0) Direction.RIGHT else Direction.LEFT
            else -> if (dy > 0) Direction.DOWN else Direction.UP
        })
    }

    // ================================================================ Zeichnen

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        painter.background(c, width.toFloat(), height.toFloat(), frame, now % HOUR / 1000f)
        when (screen) {
            Screen.TITLE -> drawTitle(c, now)
            Screen.HELP -> drawHelp(c, now)
            Screen.GAME -> drawGame(c, now)
        }
        postInvalidateOnAnimation()   // Blätter und Kacheln sind immer in Bewegung
    }

    private fun drawTitle(c: Canvas, now: Long) {
        val cx = width / 2f
        val t = (now - screenStart) / 1000f
        painter.logo(c, cx, contentTop + contentH * 0.19f, colW * 0.72f)
        painter.titleBlock(c, cx, contentTop + contentH * 0.485f, min(colW * 0.56f, contentH * 0.29f), -5f + 1.5f * sin(t * 1.6f))
        if (best > 0) {
            painter.text(c, context.getString(R.string.best, best), cx, contentTop + contentH * 0.695f,
                colW * 0.045f, Painter.INK, bold = false)
        }
        val resume = canResume()
        painter.button(c, btnStart.rect, context.getString(if (resume) R.string.resume else R.string.start),
            pressed == btnStart)
        if (resume) painter.button(c, btnNewGame.rect, context.getString(R.string.new_game),
            pressed == btnNewGame, Painter.tileColor(2))
    }

    private fun drawHelp(c: Canvas, now: Long) {
        val cx = width / 2f
        // Dasselbe Feld wie im Spiel, nach oben gerückt und auf kurzen Bildschirmen verkleinert
        val scale = min(1f, contentH * 0.44f / board.height())
        val cy = contentTop + contentH * 0.36f
        painter.text(c, context.getString(R.string.help_title), cx, cy - board.height() * scale / 2 - colW * 0.09f,
            colW * 0.075f, Painter.INK)
        c.save()
        c.translate(0f, cy - board.centerY())
        c.scale(scale, scale, board.centerX(), board.centerY())
        painter.board(c, board)
        for (i in 0 until Game.CELLS) painter.emptyCell(c, cellX(i), cellY(i), cell)
        if (helpPage == 0) drawHelpSwipe(c, now) else drawHelpMerge(c)
        c.restore()

        painter.paragraph(c, context.getString(if (helpPage == 0) R.string.help_swipe else R.string.help_merge),
            cx, contentTop + contentH * 0.635f, colW * 0.84f, colW * 0.043f, Painter.INK)
        for (p in 0 until HELP_PAGES) {
            painter.dot(c, cx + (p - (HELP_PAGES - 1) / 2f) * colW * 0.045f, contentTop + contentH * 0.72f, colW * 0.011f,
                if (p == helpPage) Painter.INK else Painter.CORAL_SOFT)
        }
        val lastPage = helpPage == HELP_PAGES - 1
        painter.button(c, btnNext.rect, context.getString(if (lastPage) R.string.help_done else R.string.help_next),
            pressed == btnNext)
        if (!lastPage) painter.text(c, context.getString(R.string.help_skip), cx, btnSkip.rect.centerY(),
            colW * 0.04f, Painter.INK_SOFT, bold = false)
    }

    /** Anleitung 1: Ein Finger wischt nach rechts, die Kacheln rutschen mit. */
    private fun drawHelpSwipe(c: Canvas, now: Long) {
        val t = ((now - screenStart) % 2200) / 2200f
        val slide = Painter.ease((t - 0.30f) / 0.18f)
        for ((from, to, value) in HELP_SLIDE) {
            painter.tile(c, value, lerp(cellX(from), cellX(to), slide), cellY(from), cell)
        }
        if (t in 0.12f..0.62f) {
            val x = lerp(cellX(0), cellX(3), Painter.ease((t - 0.22f) / 0.28f))
            painter.dot(c, x, board.centerY(), cell * 0.26f, 0x552B2A33)
            painter.dot(c, x, board.centerY(), cell * 0.17f, 0xCCFFFFFF.toInt())
        }
    }

    /** Anleitung 2: 2 » 2 ergibt 4, 4 » 4 ergibt 8. */
    private fun drawHelpMerge(c: Canvas) {
        for ((row, value) in listOf(0 to 2, 3 to 4)) {
            val i = row * Game.SIZE
            painter.tile(c, value, cellX(i), cellY(i), cell)
            painter.tile(c, value, cellX(i + 1), cellY(i + 1), cell)
            painter.tile(c, value * 2, cellX(i + 2), cellY(i + 2), cell)
            painter.chevrons(c, (cellX(i) + cellX(i + 1)) / 2, cellY(i), cell * 0.26f)
        }
    }

    private fun drawGame(c: Canvas, now: Long) {
        val g = game ?: return
        val cx = width / 2f
        painter.iconButton(c, btnClose.rect, Painter.Icon.CLOSE, pressed == btnClose)
        painter.iconButton(c, btnHelp.rect, Painter.Icon.HELP, pressed == btnHelp)
        painter.iconButton(c, btnSound.rect,
            if (sound.enabled) Painter.Icon.SOUND_ON else Painter.Icon.SOUND_OFF, pressed == btnSound)

        val scoreY = board.top - colW * 0.155f
        painter.text(c, g.score.toString(), cx, scoreY, colW * 0.105f, Painter.INK)
        painter.text(c, context.getString(R.string.best, best), cx, board.top - colW * 0.06f,
            colW * 0.04f, Painter.INK_SOFT, bold = false)

        painter.board(c, board)
        for (i in 0 until Game.CELLS) painter.emptyCell(c, cellX(i), cellY(i), cell)
        val elapsed = now - moveStart
        val move = last
        if (move != null && elapsed < SLIDE_MS) {
            val t = Painter.ease(elapsed.toFloat() / SLIDE_MS)
            for (m in move.moves) {
                painter.tile(c, m.value, lerp(cellX(m.from), cellX(m.to), t), lerp(cellY(m.from), cellY(m.to), t), cell)
            }
        } else {
            val t = ((elapsed - if (move != null) SLIDE_MS else 0).toFloat() / POP_MS).coerceIn(0f, 1f)
            for (i in 0 until Game.CELLS) {
                val v = g.cells[i]
                if (v == 0) continue
                val scale = when {
                    i in fresh -> Painter.ease(t)
                    move != null && i in move.merged -> 1f + 0.14f * sin(Math.PI.toFloat() * t)
                    else -> 1f
                }
                painter.tile(c, v, cellX(i), cellY(i), cell, scale)
            }
        }

        val alpha = overlayAlpha(now)
        if (alpha > 0f) drawOverlay(c, g, alpha)
    }

    /** Sichtbarkeit der Meldung „geschafft“/„kein Zug“: erscheint kurz nach dem letzten Zug. */
    private fun overlayAlpha(now: Long = SystemClock.uptimeMillis()): Float {
        val g = game ?: return 0f
        if (screen != Screen.GAME || g.status == Status.RUNNING) return 0f
        return ((now - moveStart - OVERLAY_DELAY_MS).toFloat() / OVERLAY_FADE_MS).coerceIn(0f, 1f)
    }

    private fun drawOverlay(c: Canvas, g: Game, alpha: Float) {
        val layer = c.saveLayerAlpha(board, (alpha * 255).toInt())
        c.drawColor((Painter.BOARD and 0xFFFFFF) or (0xF0 shl 24))
        val won = g.status == Status.WON
        val side = board.width()
        painter.paragraph(c, context.getString(if (won) R.string.won else R.string.over),
            board.centerX(), board.top + side * 0.15f, side * 0.86f, side * 0.085f, Painter.CORAL_DARK)
        painter.text(c, context.getString(R.string.points, g.score), board.centerX(), board.top + side * 0.40f,
            side * 0.10f, Painter.INK)
        if (newBest && !won) painter.text(c, context.getString(R.string.new_best), board.centerX(),
            board.top + side * 0.53f, side * 0.06f, Painter.INK, bold = false)
        painter.button(c, btnOverlay.rect, context.getString(if (won) R.string.resume else R.string.again),
            pressed == btnOverlay)
        c.restoreToCount(layer)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private companion object {
        const val SLIDE_MS = 110L
        const val POP_MS = 150L
        const val OVERLAY_DELAY_MS = 600L
        const val OVERLAY_FADE_MS = 300L
        const val HELP_PAGES = 2
        const val HOUR = 3_600_000L   // hält die Zeit klein genug für ruckelfreie Float-Rechnung
        /** Beispielkacheln der Anleitung: von Feld, nach Feld, Wert. */
        val HELP_SLIDE = listOf(Triple(0, 3, 2), Triple(5, 6, 8), Triple(7, 7, 4), Triple(12, 15, 4))
    }
}
