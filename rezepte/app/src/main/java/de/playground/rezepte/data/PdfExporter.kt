package de.playground.rezepte.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import de.playground.rezepte.model.Recipe
import java.io.OutputStream
import java.net.URI

/**
 * Schreibt ein Rezept als A4-PDF: Bild, Titel, Eckdaten, Zutaten, nummerierte Zubereitung,
 * "Gut zu wissen" und Quelle. Lange Texte werden zeilengenau auf Folgeseiten umbrochen.
 */
class PdfExporter(private val recipe: Recipe, private val image: Bitmap?) {

    private companion object {
        const val PAGE_W = 595 // A4 in Punkt (1/72 Zoll)
        const val PAGE_H = 842
        const val MARGIN = 48f
        const val FOOTER = 28f
        val ACCENT = Color.rgb(0xB4, 0x44, 0x1C)
        val ACCENT_LIGHT = Color.rgb(0xFF, 0xDB, 0xCF)
        val TEXT = Color.rgb(0x22, 0x1A, 0x16)
        val MUTED = Color.rgb(0x6E, 0x60, 0x58)
        val NOTE_BG = Color.rgb(0xEE, 0xF5, 0xE4)
    }

    private val contentW = PAGE_W - 2 * MARGIN
    private val bottom = PAGE_H - MARGIN - FOOTER

    private val titlePaint = textPaint(22f, TEXT, Typeface.DEFAULT_BOLD)
    private val headerPaint = textPaint(15f, ACCENT, Typeface.DEFAULT_BOLD)
    private val subPaint = textPaint(11.5f, TEXT, Typeface.DEFAULT_BOLD)
    private val bodyPaint = textPaint(11f, TEXT, Typeface.DEFAULT)
    private val metaPaint = textPaint(10f, MUTED, Typeface.DEFAULT)
    private val italicPaint = textPaint(10.5f, MUTED, Typeface.create(Typeface.DEFAULT, Typeface.ITALIC))
    private val numberPaint = textPaint(10f, ACCENT, Typeface.DEFAULT_BOLD).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var pageNo = 0
    private var y = 0f
    private val canvas: Canvas get() = page!!.canvas

    fun writeTo(out: OutputStream) {
        try {
            newPage()
            drawImage()
            drawText(recipe.title, titlePaint, MARGIN, contentW)
            y += 4f
            val meta = listOfNotNull(
                recipe.servings,
                recipe.prepTime?.let { "Vorbereitung $it" },
                recipe.cookTime?.let { "Kochen/Backen $it" },
                recipe.totalTime?.let { "Gesamt $it" },
            ).joinToString("   ·   ")
            if (meta.isNotEmpty()) drawText(meta, metaPaint, MARGIN, contentW)
            recipe.description?.let { y += 4f; drawText(it, italicPaint, MARGIN, contentW) }

            if (recipe.ingredients.isNotEmpty()) {
                sectionHeader("Zutaten")
                recipe.ingredients.forEach { s ->
                    s.title?.let { subHeader(it) }
                    s.items.forEach { bullet(it) }
                }
            }

            if (recipe.steps.isNotEmpty()) {
                sectionHeader("Zubereitung")
                var n = 0
                recipe.steps.forEach { s ->
                    s.title?.let { subHeader(it) }
                    s.items.forEach { step(++n, it) }
                }
            }

            if (recipe.notes.isNotEmpty()) {
                sectionHeader("Gut zu wissen")
                recipe.notes.forEach { note(it) }
            }

            y += 18f
            drawText("Quelle: ${recipe.sourceUrl}", metaPaint, MARGIN, contentW)
            finishPage()
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    // ------------------------------------------------------------ Seiten

    private fun newPage() {
        finishPage()
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        y = MARGIN
    }

    private fun finishPage() {
        val p = page ?: return
        val c = p.canvas
        val host = try { URI(recipe.sourceUrl).host?.removePrefix("www.") } catch (e: Exception) { null }
        val footerY = PAGE_H - MARGIN + 6f
        fill.color = ACCENT_LIGHT
        c.drawRect(MARGIN, footerY - 16f, PAGE_W - MARGIN, footerY - 15.3f, fill)
        c.drawText(listOfNotNull(recipe.title.take(70), host).joinToString("  ·  "), MARGIN, footerY, metaPaint)
        val right = TextPaint(metaPaint).apply { textAlign = Paint.Align.RIGHT }
        c.drawText("Seite $pageNo", PAGE_W - MARGIN, footerY, right)
        doc.finishPage(p)
        page = null
    }

    /** Sorgt dafür, dass noch [h] Punkt Platz sind – sonst neue Seite. */
    private fun ensure(h: Float) {
        if (y + h > bottom) newPage()
    }

    // ------------------------------------------------------------ Bausteine

    private fun drawImage() {
        val bmp = image ?: return
        val maxH = 300f
        val targetRatio = contentW / maxH
        val srcRatio = bmp.width.toFloat() / bmp.height
        // Mittig zuschneiden, falls das Bild zu hoch ist
        val src = if (srcRatio < targetRatio) {
            val h = (bmp.width / targetRatio).toInt()
            Rect(0, (bmp.height - h) / 2, bmp.width, (bmp.height + h) / 2)
        } else Rect(0, 0, bmp.width, bmp.height)
        val drawH = contentW * src.height() / src.width()
        canvas.drawBitmap(bmp, src, RectF(MARGIN, y, MARGIN + contentW, y + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
        y += drawH + 18f
    }

    private fun sectionHeader(text: String) {
        y += 16f
        val l = layout(text, headerPaint, contentW)
        ensure(l.height + 6f + 40f) // Überschrift nicht allein unten auf der Seite
        draw(l, MARGIN)
        fill.color = ACCENT
        canvas.drawRect(MARGIN, y + 2f, MARGIN + 36f, y + 4f, fill)
        y += 12f
    }

    private fun subHeader(text: String) {
        y += 6f
        val l = layout(text, subPaint, contentW)
        ensure(l.height + 30f)
        draw(l, MARGIN)
        y += 3f
    }

    private fun bullet(text: String) {
        val indent = 16f
        val l = layout(text, bodyPaint, contentW - indent)
        ensure(minOf(l.height.toFloat(), lineH(l)) + 4f)
        fill.color = ACCENT
        canvas.drawCircle(MARGIN + 5f, y + lineH(l) / 2f + 0.5f, 2.2f, fill)
        drawLayoutPaged(l, MARGIN + indent)
        y += 4f
    }

    private fun step(n: Int, text: String) {
        val indent = 30f
        val l = layout(text, bodyPaint, contentW - indent)
        y += 3f
        ensure(maxOf(20f, lineH(l)) + 4f)
        val r = 9f
        val cy = y + maxOf(r, lineH(l) / 2f)
        fill.color = ACCENT_LIGHT
        canvas.drawCircle(MARGIN + r, cy, r, fill)
        canvas.drawText("$n", MARGIN + r, cy - (numberPaint.descent() + numberPaint.ascent()) / 2f, numberPaint)
        val start = y
        val startPage = pageNo
        drawLayoutPaged(l, MARGIN + indent, topPad = maxOf(0f, cy - lineH(l) / 2f - start))
        if (pageNo == startPage) y = maxOf(y, start + 2 * r)
        y += 6f
    }

    private fun note(text: String) {
        val pad = 8f
        val l = layout(text, bodyPaint, contentW - 2 * pad - 6f)
        val h = l.height + 2 * pad
        if (h <= bottom - MARGIN) {
            ensure(h)
            fill.color = NOTE_BG
            canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + contentW, y + h), 6f, 6f, fill)
            fill.color = Color.rgb(0x7A, 0x9A, 0x4E)
            canvas.drawRect(MARGIN, y + 3f, MARGIN + 3f, y + h - 3f, fill)
            y += pad
            draw(l, MARGIN + pad + 6f)
            y += pad + 6f
        } else {
            drawLayoutPaged(l, MARGIN + pad)
            y += 6f
        }
    }

    private fun drawText(text: String, paint: TextPaint, x: Float, width: Float) =
        drawLayoutPaged(layout(text, paint, width), x)

    // ------------------------------------------------------------ Text-Layout

    private fun textPaint(size: Float, color: Int, tf: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = tf
    }

    private fun layout(text: String, paint: TextPaint, width: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1f)
            .setIncludePad(false)
            .build()

    private fun lineH(l: StaticLayout) = (l.getLineBottom(0) - l.getLineTop(0)).toFloat()

    private fun draw(l: StaticLayout, x: Float) {
        canvas.save()
        canvas.translate(x, y)
        l.draw(canvas)
        canvas.restore()
        y += l.height
    }

    /** Zeichnet ein Layout und bricht zeilengenau auf die nächste Seite um, wenn es nicht passt. */
    private fun drawLayoutPaged(l: StaticLayout, x: Float, topPad: Float = 0f) {
        y += topPad
        var line = 0
        while (line < l.lineCount) {
            val top = l.getLineTop(line)
            var last = line
            while (last + 1 < l.lineCount && y + (l.getLineBottom(last + 1) - top) <= bottom) last++
            if (y + (l.getLineBottom(last) - top) > bottom && line == last && y > MARGIN) {
                newPage()
                continue
            }
            val h = (l.getLineBottom(last) - top).toFloat()
            canvas.save()
            canvas.translate(x, y - top)
            canvas.clipRect(0f, top.toFloat(), l.width.toFloat(), top + h)
            l.draw(canvas)
            canvas.restore()
            y += h
            line = last + 1
            if (line < l.lineCount) newPage()
        }
    }
}

/** Lädt ein Bild verkleinert (spart Speicher und PDF-Größe). */
fun decodeScaled(bytes: ByteArray, maxSide: Int = 1400): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    if (o.outWidth <= 0) return null
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}
