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
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import de.playground.rezepte.model.Category
import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.ShoppingItem
import de.playground.rezepte.model.WEEKDAYS
import de.playground.rezepte.model.WeekPlan
import de.playground.rezepte.parse.ShoppingCategorizer
import java.io.OutputStream
import java.net.URI

// ---------------------------------------------------------------- Dokumente

/** Rezept: Bild, Titel, Eckdaten, Zutaten, nummerierte Zubereitung, "Gut zu wissen", Quelle. */
fun writeRecipePdf(out: OutputStream, recipe: Recipe, image: Bitmap?) {
    val host = try { URI(recipe.sourceUrl).host?.removePrefix("www.") } catch (e: Exception) { null }
    PdfWriter(listOfNotNull(recipe.title.take(70), host).joinToString("  ·  ")).write(out) {
        image?.let { image(it) }
        title(recipe.title)
        space(4f)
        val meta = listOfNotNull(
            recipe.servings,
            recipe.prepTime?.let { "Vorbereitung $it" },
            recipe.cookTime?.let { "Kochen/Backen $it" },
            recipe.totalTime?.let { "Gesamt $it" },
        ).joinToString("   ·   ")
        if (meta.isNotEmpty()) meta(meta)
        recipe.description?.let { space(4f); italic(it) }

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
        space(18f)
        meta("Quelle: ${recipe.sourceUrl}")
    }
}

/** Wochenplan: Montag–Sonntag mit den Namen der Gerichte. */
fun writeWeekPdf(out: OutputStream, plan: WeekPlan, titleOf: (String) -> String?) {
    PdfWriter("Wochenplan").write(out) {
        title("Wochenplan")
        space(10f)
        WEEKDAYS.forEachIndexed { i, day -> dayRow(day, plan.days[i].mapNotNull(titleOf)) }
    }
}

/** Einkaufsliste nach Kategorien, mit Kästchen zum Abhaken und dem Gericht in kleiner Schrift. */
fun writeShoppingPdf(out: OutputStream, items: List<ShoppingItem>) {
    PdfWriter("Einkaufsliste").write(out) {
        title("Einkaufsliste")
        val dishes = items.flatMap { it.recipeTitle?.split(" · ").orEmpty() }.filter { it.isNotBlank() }.distinct()
        if (dishes.isNotEmpty()) {
            space(6f)
            meta("Für diese Gerichte:")
            space(2f)
            dishes.forEach { bullet(it) }
        }
        groupShopping(items).forEach { (cat, list) ->
            sectionHeader(cat.label)
            list.forEach { checkItem(it.text, it.recipeTitle, it.checked) }
        }
    }
}

/** Einkaufsliste nach Kategorie gruppiert, innerhalb alphabetisch nach Zutat (ohne Menge). */
fun groupShopping(items: List<ShoppingItem>): List<Pair<Category, List<ShoppingItem>>> =
    Category.entries.mapNotNull { cat ->
        items.filter { it.category == cat }
            .sortedBy { ShoppingCategorizer.nameOf(it.text).lowercase() }
            .takeIf { it.isNotEmpty() }?.let { cat to it }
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

// ---------------------------------------------------------------- Schreiber

/**
 * Einfacher A4-PDF-Schreiber (Androids eingebautes [PdfDocument]) mit Seitenumbruch:
 * lange Texte werden zeilengenau auf die nächste Seite umbrochen.
 */
class PdfWriter(private val footerLeft: String) {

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
        val LINE = Color.rgb(0xE6, 0xDD, 0xD8)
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
    private val checkPaint = textPaint(9f, ACCENT, Typeface.DEFAULT_BOLD)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = MUTED
    }

    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var pageNo = 0
    private var y = 0f
    private val canvas: Canvas get() = page!!.canvas

    /** Zeichnet den Inhalt ([body]) und schreibt das PDF nach [out]. */
    fun write(out: OutputStream, body: PdfWriter.() -> Unit) {
        try {
            newPage()
            body()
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
        val footerY = PAGE_H - MARGIN + 6f
        fill.color = ACCENT_LIGHT
        c.drawRect(MARGIN, footerY - 16f, PAGE_W - MARGIN, footerY - 15.3f, fill)
        c.drawText(footerLeft.take(80), MARGIN, footerY, metaPaint)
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

    fun title(text: String) = drawLayoutPaged(layout(text, titlePaint, contentW), MARGIN)
    fun meta(text: String) = drawLayoutPaged(layout(text, metaPaint, contentW), MARGIN)
    fun italic(text: String) = drawLayoutPaged(layout(text, italicPaint, contentW), MARGIN)
    fun space(h: Float) {
        y += h
    }

    fun image(bmp: Bitmap) {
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

    fun sectionHeader(text: String) {
        y += 16f
        val l = layout(text, headerPaint, contentW)
        ensure(l.height + 6f + 40f) // Überschrift nicht allein unten auf der Seite
        draw(l, MARGIN)
        fill.color = ACCENT
        canvas.drawRect(MARGIN, y + 2f, MARGIN + 36f, y + 4f, fill)
        y += 12f
    }

    fun subHeader(text: String) {
        y += 6f
        val l = layout(text, subPaint, contentW)
        ensure(l.height + 30f)
        draw(l, MARGIN)
        y += 3f
    }

    fun bullet(text: String) {
        val indent = 16f
        val l = layout(text, bodyPaint, contentW - indent)
        ensure(lineH(l) + 4f)
        fill.color = ACCENT
        canvas.drawCircle(MARGIN + 5f, y + lineH(l) / 2f + 0.5f, 2.2f, fill)
        drawLayoutPaged(l, MARGIN + indent)
        y += 4f
    }

    fun step(n: Int, text: String) {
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

    fun note(text: String) {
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

    /** Einkaufslisten-Zeile: Kästchen zum Abhaken, Zutat, dahinter klein und grau das Gericht. */
    fun checkItem(text: String, small: String?, done: Boolean) {
        val indent = 20f
        val full = SpannableStringBuilder(text)
        if (done) full.setSpan(StrikethroughSpan(), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (!small.isNullOrBlank()) {
            val start = full.length
            full.append("   ").append(small)
            full.setSpan(RelativeSizeSpan(0.8f), start, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            full.setSpan(ForegroundColorSpan(MUTED), start, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val l = layout(full, bodyPaint, contentW - indent)
        ensure(lineH(l) + 6f)
        val box = 9f
        val top = y + (lineH(l) - box) / 2f
        canvas.drawRoundRect(RectF(MARGIN + 1f, top, MARGIN + 1f + box, top + box), 1.5f, 1.5f, stroke)
        if (done) canvas.drawText("✓", MARGIN + 1.5f, top + box - 0.5f, checkPaint)
        drawLayoutPaged(l, MARGIN + indent)
        y += 5f
    }

    /** Wochenplan-Zeile: Tag links, Gerichte rechts, Trennlinie darunter. */
    fun dayRow(day: String, dishes: List<String>) {
        val labelW = 92f
        val text = dishes.joinToString("\n").ifEmpty { "–" }
        val l = layout(text, if (dishes.isEmpty()) metaPaint else bodyPaint, contentW - labelW)
        ensure(minOf(maxOf(l.height.toFloat(), 16f) + 16f, bottom - MARGIN))
        y += 8f
        val start = y
        canvas.drawText(day, MARGIN, y - subPaint.ascent(), subPaint)
        drawLayoutPaged(l, MARGIN + labelW)
        y = maxOf(y, start + 16f) + 8f
        fill.color = LINE
        canvas.drawRect(MARGIN, y, MARGIN + contentW, y + 0.7f, fill)
    }

    // ------------------------------------------------------------ Text-Layout

    private fun textPaint(size: Float, color: Int, tf: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = tf
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Float): StaticLayout =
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
