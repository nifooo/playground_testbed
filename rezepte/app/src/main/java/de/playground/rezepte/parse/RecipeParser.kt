package de.playground.rezepte.parse

import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.Section
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Holt ein Rezept aus dem HTML einer Webseite.
 *
 * Reihenfolge:
 *  1. schema.org-Recipe als JSON-LD (haben fast alle Rezeptseiten, z. B. Chefkoch, WordPress-Plugins)
 *  2. schema.org-Microdata (itemprop="recipeIngredient" …)
 *  3. Heuristik über Überschriften wie "Zutaten" / "Zubereitung"
 *
 * Zusätzlich werden Bilder und Hinweise/Tipps ("Sidenotes") eingesammelt.
 */
object RecipeParser {

    class NoRecipeFound : Exception("Auf dieser Seite wurde kein Rezept gefunden.")

    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    fun parse(html: String, url: String): Recipe = parse(Jsoup.parse(html, url), url)

    fun parse(doc: Document, url: String): Recipe {
        val node = findJsonLdRecipe(doc)
        // Kopie ohne Navigation, Kommentare usw. für die Heuristiken
        val content = doc.clone().also {
            it.select("script, style, noscript, nav, footer, header, form, #comments, .comments, .comment, " +
                "[class*=comment-], .sidebar, #sidebar, .widget, .related, [class*=related-]").remove()
        }
        val tips = mutableListOf<String>()

        var title: String? = null
        var description: String? = null
        var ingredients: List<Section> = emptyList()
        var steps: List<Section> = emptyList()
        var servings: String? = null
        var prep: String? = null
        var cook: String? = null
        var total: String? = null
        val ldImages = mutableListOf<String>()

        if (node != null) {
            title = node.str("name")
            description = node.str("description")
            val ing = node.strings("recipeIngredient").ifEmpty { node.strings("ingredients") }
            if (ing.isNotEmpty()) ingredients = listOf(Section(null, ing))
            steps = parseInstructions(node["recipeInstructions"], tips, ldImages)
            servings = parseYield(node["recipeYield"])
            prep = node.str("prepTime")?.let(::formatDuration)
            cook = node.str("cookTime")?.let(::formatDuration)
            total = node.str("totalTime")?.let(::formatDuration)
            ldImages.addAll(0, imageUrls(node["image"]))
        }

        // Microdata
        val micro = doc.selectFirst("[itemtype~=(?i)schema.org/Recipe]")
        if (micro != null) {
            if (title == null) title = micro.selectFirst("[itemprop=name]")?.let { it.attr("content").ifBlank { it.text() } }
            if (ingredients.isEmpty()) {
                val ing = micro.select("[itemprop=recipeIngredient], [itemprop=ingredients]").map { clean(it.text()) }.filter { it.isNotEmpty() }
                if (ing.isNotEmpty()) ingredients = listOf(Section(null, ing))
            }
            if (steps.isEmpty()) {
                val items = micro.select("[itemprop=recipeInstructions]").flatMap { el ->
                    val sub = el.select("li, p").filter { it.select("li, p").size == 1 }
                    if (sub.isNotEmpty()) sub.map { it.text() } else listOf(el.wholeText())
                }
                steps = toSteps(items)
            }
            micro.select("[itemprop=image]").forEach { el ->
                val u = el.absUrl("src").ifBlank { el.absUrl("content") }.ifBlank { el.absUrl("href") }
                if (u.isNotBlank()) ldImages.add(u)
            }
        }

        // Bessere Zutatengruppen aus bekannten Rezept-Plugins (WP Recipe Maker, Tasty Recipes)
        pluginIngredientGroups(doc)?.let { groups ->
            if (groups.size > 1 || ingredients.isEmpty()) ingredients = groups
        }

        // Heuristik
        if (ingredients.isEmpty()) {
            findHeading(content, INGREDIENT_HEADING)?.let { h ->
                val items = collectAfter(h, preferLists = true)
                if (items.isNotEmpty()) ingredients = listOf(Section(null, items))
            }
        }
        if (steps.isEmpty()) {
            findHeading(content, STEP_HEADING)?.let { h -> steps = toSteps(collectAfter(h, preferLists = false)) }
        }
        // Letzter Versuch: Klassennamen wie "ingredients-line" / "step-content" (eigene Seiten-Layouts)
        if (ingredients.isEmpty()) {
            classItems(content, INGREDIENT_CLASS, minLength = 2).takeIf { it.size >= 2 }?.let { ingredients = listOf(Section(null, it)) }
        }
        if (steps.isEmpty()) {
            classItems(content, STEP_CLASS, minLength = 15).takeIf { it.isNotEmpty() }?.let { steps = toSteps(it) }
        }
        if (servings == null && node == null) {
            SERVINGS_TEXT.find(content.body()?.text().orEmpty())?.let { m -> servings = "${m.groupValues[1]} ${m.groupValues[2]}" }
        }
        if (total == null && prep == null && cook == null && node == null) {
            total = content.select("[class~=(?i)(^|-)(total-?)?time$]").map { clean(it.text()) }
                .firstOrNull { it.length in 3..40 && it.any(Char::isDigit) }
        }

        if (ingredients.isEmpty() && steps.isEmpty()) throw NoRecipeFound()

        if (title.isNullOrBlank()) {
            title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf { it.isNotBlank() }
                ?: doc.title()
            // " - Seitenname" am Ende weglassen
            val site = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim().orEmpty()
            if (site.isNotEmpty()) title = title.removeSuffix(site).trimEnd().removeSuffix("-").removeSuffix("|").removeSuffix("–").trimEnd()
        }

        val notes = dedupe(tips + extractNotes(content), exclude = steps.flatMap { it.items })

        return Recipe(
            title = clean(title ?: "").ifEmpty { "Rezept" },
            sourceUrl = url,
            description = description?.let(::clean)?.takeIf { it.isNotEmpty() },
            imageCandidates = collectImages(doc, ldImages),
            ingredients = regroup(ingredients, stripSymbols = true),
            steps = splitIntoBulletPoints(regroup(steps)),
            notes = notes,
            servings = servings,
            prepTime = prep,
            cookTime = cook,
            totalTime = total,
            structured = node != null,
        )
    }

    // ---------------------------------------------------------------- Druckansicht → Original

    private val PRINT_PATH = Regex("/(wprm_print|print|drucken)(/|$)|[?&](print|wprm_print)=", RegexOption.IGNORE_CASE)
    private val WPRM_PRINT_SLUG = Regex("^(https?://[^/]+)/wprm_print/([a-z0-9-]*[a-z][a-z0-9-]*)/?(\\?.*)?$", RegexOption.IGNORE_CASE)

    fun isPrintUrl(url: String) = PRINT_PATH.containsMatchIn(url)

    /** "https://x.de/wprm_print/rote-bete-salat" → "https://x.de/rote-bete-salat/" (übliche WordPress-Adresse). */
    fun guessOriginalFromPrintUrl(url: String): String? =
        WPRM_PRINT_SLUG.find(url)?.let { "${it.groupValues[1]}/${it.groupValues[2]}/" }

    /**
     * Mögliche Adressen des Original-Artikels zu einer Druckansicht – die Druckseite hat oft
     * kein Rezept im Standardformat, der Artikel schon.
     */
    fun originalArticleCandidates(doc: Document, url: String): List<String> {
        if (!isPrintUrl(url)) return emptyList()
        val host = try { java.net.URI(url).host } catch (e: Exception) { null } ?: return emptyList()
        val found = listOfNotNull(
            doc.selectFirst("link[rel=canonical]")?.absUrl("href"),
            doc.selectFirst("meta[property=og:url]")?.absUrl("content"),
        ) + doc.select("a[href]").filter {
            // WP Recipe Maker: "Zurück"-Link zum Artikel
            it.id().contains("back", true) || it.className().contains("back", true)
        }.map { it.absUrl("href") } + listOfNotNull(guessOriginalFromPrintUrl(url))
        return found.filter { u ->
            u.startsWith("http") && !isPrintUrl(u) && u.trimEnd('/') != url.trimEnd('/') &&
                (try { java.net.URI(u).host } catch (e: Exception) { null }) == host
        }.distinct().take(3)
    }

    // ---------------------------------------------------------------- JSON-LD

    fun findJsonLdRecipe(doc: Document): JsonObject? {
        for (script in doc.select("script[type=application/ld+json]")) {
            val raw = script.data().replace(Regex("[\\r\\n\\t]+"), " ").trim()
            if (raw.isEmpty()) continue
            val el = try {
                json.parseToJsonElement(raw)
            } catch (e: Exception) {
                continue
            }
            findRecipeNode(el, 0)?.let { return it }
        }
        return null
    }

    private fun findRecipeNode(el: JsonElement, depth: Int): JsonObject? {
        if (depth > 6) return null
        return when (el) {
            is JsonArray -> el.firstNotNullOfOrNull { findRecipeNode(it, depth + 1) }
            is JsonObject -> when {
                isType(el, "Recipe") -> el
                else -> el["@graph"]?.let { findRecipeNode(it, depth + 1) }
                    ?: el["mainEntity"]?.let { findRecipeNode(it, depth + 1) }
                    ?: el["mainEntityOfPage"]?.let { findRecipeNode(it, depth + 1) }
            }
            else -> null
        }
    }

    private fun isType(o: JsonObject, type: String): Boolean {
        fun match(s: String) = s.equals(type, true) || s.endsWith("/$type", true)
        return when (val t = o["@type"]) {
            is JsonPrimitive -> match(t.content)
            is JsonArray -> t.any { it is JsonPrimitive && match(it.content) }
            else -> false
        }
    }

    private fun JsonObject.str(key: String): String? = when (val v = this[key]) {
        is JsonPrimitive -> if (v is JsonNull) null else v.content.takeIf { it.isNotBlank() }
        is JsonArray -> v.firstNotNullOfOrNull { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }
        else -> null
    }

    private fun JsonObject.strings(key: String): List<String> = when (val v = this[key]) {
        is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content }
        is JsonPrimitive -> if (v is JsonNull) emptyList() else v.content.split('\n')
        else -> emptyList()
    }.map(::clean).filter { it.isNotEmpty() }

    private fun parseInstructions(el: JsonElement?, tips: MutableList<String>, images: MutableList<String>): List<Section> {
        val sections = mutableListOf<Section>()
        val loose = mutableListOf<String>()

        fun flushLoose() {
            if (loose.isNotEmpty()) {
                sections.add(Section(null, loose.toList()))
                loose.clear()
            }
        }

        fun collectSteps(e: JsonElement?, out: MutableList<String>) {
            when (e) {
                null, is JsonNull -> {}
                is JsonPrimitive -> out.addAll(htmlToLines(e.content))
                is JsonArray -> e.forEach { collectSteps(it, out) }
                is JsonObject -> when {
                    isType(e, "HowToTip") -> e.str("text")?.let { tips.add(clean(it)) }
                    isType(e, "HowToSection") -> collectSteps(e["itemListElement"], out)
                    else -> {
                        imageUrls(e["image"]).let(images::addAll)
                        val text = e.str("text") ?: e.str("description") ?: e.str("name")
                        if (text != null) out.addAll(htmlToLines(text))
                        else collectSteps(e["itemListElement"], out)
                    }
                }
            }
        }

        when (el) {
            null, is JsonNull -> {}
            is JsonPrimitive -> loose.addAll(htmlToLines(el.content))
            is JsonObject -> if (isType(el, "HowToSection")) {
                val items = mutableListOf<String>()
                collectSteps(el["itemListElement"], items)
                sections.add(Section(el.str("name")?.let(::clean), items))
            } else collectSteps(el, loose)
            is JsonArray -> el.forEach { item ->
                if (item is JsonObject && isType(item, "HowToSection")) {
                    flushLoose()
                    val items = mutableListOf<String>()
                    collectSteps(item["itemListElement"], items)
                    if (items.isNotEmpty()) sections.add(Section(item.str("name")?.let(::clean), items))
                } else collectSteps(item, loose)
            }
        }
        flushLoose()
        return sections.map { s -> s.copy(items = s.items.map(::stripNumbering).filter { it.isNotEmpty() }) }
            .filter { it.items.isNotEmpty() }
    }

    private fun parseYield(el: JsonElement?): String? {
        val values = when (el) {
            is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.content }
            is JsonPrimitive -> if (el is JsonNull) emptyList() else listOf(el.content)
            else -> emptyList()
        }.map(::clean).filter { it.isNotEmpty() }
        // Lieber "4 Portionen" als nur "4"
        val best = values.firstOrNull { it.any(Char::isLetter) } ?: values.firstOrNull() ?: return null
        return if (best.all { it.isDigit() }) "$best Portionen" else best
    }

    private fun imageUrls(el: JsonElement?): List<String> = when (el) {
        null, is JsonNull -> emptyList()
        is JsonPrimitive -> listOf(el.content)
        is JsonArray -> el.flatMap { imageUrls(it) }
        is JsonObject -> listOfNotNull(el.str("url") ?: el.str("contentUrl"))
    }.filter { it.isNotBlank() }

    /** ISO-8601-Dauer (PT1H30M) → "1 Std. 30 Min." */
    fun formatDuration(iso: String): String? {
        val m = Regex("^P(?:(\\d+)D)?(?:T(?:(\\d+(?:\\.\\d+)?)H)?(?:(\\d+(?:\\.\\d+)?)M)?(?:(\\d+(?:\\.\\d+)?)S)?)?$", RegexOption.IGNORE_CASE)
            .find(iso.trim()) ?: return clean(iso).takeIf { it.isNotEmpty() }
        val days = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val hours = m.groupValues[2].toDoubleOrNull() ?: 0.0
        val mins = m.groupValues[3].toDoubleOrNull() ?: 0.0
        val totalMin = Math.round(days * 1440 + hours * 60 + mins).toInt()
        if (totalMin <= 0) return null
        val d = totalMin / 1440
        val h = (totalMin % 1440) / 60
        val mm = totalMin % 60
        return buildList {
            if (d > 0) add(if (d == 1) "1 Tag" else "$d Tage")
            if (h > 0) add("$h Std.")
            if (mm > 0) add("$mm Min.")
        }.joinToString(" ")
    }

    // ---------------------------------------------------------------- Plugins

    private fun pluginIngredientGroups(doc: Document): List<Section>? {
        val wprm = doc.select(".wprm-recipe-ingredient-group")
        if (wprm.isNotEmpty()) {
            return wprm.mapNotNull { g ->
                val items = g.select(".wprm-recipe-ingredient").map { clean(it.text()) }.filter { it.isNotEmpty() }
                if (items.isEmpty()) null
                else Section(g.selectFirst(".wprm-recipe-group-name")?.text()?.let(::clean)?.takeIf { it.isNotEmpty() }, items)
            }.ifEmpty { null }
        }
        val tasty = doc.selectFirst(".tasty-recipes-ingredients, .tasty-recipes-ingredients-body")
        if (tasty != null) {
            val groups = mutableListOf<Section>()
            var currentTitle: String? = null
            for (el in tasty.select("h3, h4, h5, p > strong, ul, ol")) {
                if (el.tagName() == "ul" || el.tagName() == "ol") {
                    val items = el.select("li").map { clean(it.text()) }.filter { it.isNotEmpty() }
                    if (items.isNotEmpty()) groups.add(Section(currentTitle, items))
                    currentTitle = null
                } else currentTitle = clean(el.text()).trimEnd(':').takeIf { it.isNotEmpty() }
            }
            return groups.ifEmpty { null }
        }
        return null
    }

    // ---------------------------------------------------------------- Hinweise / Tipps

    private val NOTE_SELECTORS = listOf(
        ".wprm-recipe-notes",
        ".tasty-recipes-notes-body", ".tasty-recipes-notes",
        ".mv-create-notes-content", ".mv-create-notes",
        ".recipe-notes", ".recipe-tips", ".recipe__tips", ".recipe-note",
        "[itemprop=recipeNotes]",
    )

    private val NOTE_HEADING = Regex(
        "^(\\W*)(tipps?|tips?|hinweise?|notiz(en)?|notes?|recipe notes|rezept-?notizen|anmerkung(en)?|gut zu wissen|" +
            "wissenswertes|variation(en)?|varianten?|abwandlung(en)?|aufbewahrung|lagerung|haltbarkeit|storage|" +
            "make[- ]ahead|vorbereiten|serviervorschlag|serving suggestions?|substitution(s)?|austausch|" +
            "(mein|meine|unser|unsere|profi|koch|back)-?\\s?tipps?|tipps? (und|&) tricks|good to know)\\b",
        RegexOption.IGNORE_CASE,
    )

    private fun extractNotes(doc: Document): List<String> {
        val body = doc.body() ?: return emptyList()

        val notes = mutableListOf<String>()
        for (sel in NOTE_SELECTORS) {
            val box = body.selectFirst(sel) ?: continue
            val c = box.clone()
            c.select("h1, h2, h3, h4, h5, h6, .wprm-recipe-header, .tasty-recipes-notes-title").remove()
            val blocks = leafBlocks(c)
            if (blocks.isNotEmpty()) notes.addAll(blocks) else notes.addAll(htmlToLines(c.html()))
            if (notes.isNotEmpty()) break
        }

        // Überschriften wie "Tipps", "Hinweis", "Aufbewahrung" … im Artikel
        val headings = body.select("h2, h3, h4, h5, h6, p > strong:only-child, p > b:only-child")
        for (h in headings) {
            if (notes.size >= MAX_NOTES) break
            val text = clean(h.text())
            if (text.length > 70 || !NOTE_HEADING.containsMatchIn(text)) continue
            val anchor = if (h.tagName() == "strong" || h.tagName() == "b") h.parent()!! else h
            val items = collectAfter(anchor, preferLists = false, maxItems = 6)
            if (items.isEmpty()) continue
            val label = text.trimEnd(':', ' ')
            if (items.size == 1) notes.add("$label: ${items[0]}") else notes.addAll(items)
        }
        return notes.filter { it.length in 3..800 }.take(MAX_NOTES)
    }

    private fun dedupe(items: List<String>, exclude: List<String>): List<String> {
        val seen = exclude.map(::normKey).toMutableSet()
        return items.map(::clean).filter { item ->
            val withoutLabel = normKey(item.substringAfter(": ", item))
            val full = normKey(item)
            if (item.isEmpty() || full in seen || withoutLabel in seen) false
            else { seen.add(full); seen.add(withoutLabel); true }
        }
    }

    private fun normKey(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "").take(120)

    // ---------------------------------------------------------------- Heuristik

    private val INGREDIENT_HEADING = Regex("^\\W*(zutaten|ingredients|einkaufsliste|du brauchst|ihr braucht|was du brauchst)\\b", RegexOption.IGNORE_CASE)
    private val STEP_HEADING = Regex("^\\W*(zubereitung|anleitung|zubereitungsschritte|(und )?so (einfach )?geht'?s|so wird'?s gemacht|arbeitsschritte|instructions|directions|method|preparation)\\b", RegexOption.IGNORE_CASE)
    private const val MAX_NOTES = 15

    /** Einzelne Zutatenzeilen, z. B. class="recipe-ingredients-desktop-line" oder "ingredient-item". */
    private val INGREDIENT_CLASS = Regex("(?i)ingredients?-(.*-)?(line|item|row|entry)$")
    /** Schritt-Inhalte, z. B. class="step-content-td", "instruction-text", "step-description". */
    private val STEP_CLASS = Regex("(?i)(step|instruction)s?-(.*-)?(content|text|description|item|body)(-|$)")
    private val SERVINGS_TEXT = Regex("(?i)\\bfür\\s+(\\d{1,2})\\s+(Personen|Portionen|Stück)")

    /**
     * Elemente, deren Klasse zu [re] passt, in Dokument-Reihenfolge – ohne Duplikate
     * (viele Seiten haben Mobil- und Desktop-Fassung). Verschachtelte Treffer zählen einmal.
     */
    private fun classItems(doc: Document, re: Regex, minLength: Int): List<String> {
        val hits = doc.getElementsByAttribute("class").filter { el -> el.classNames().any { re.containsMatchIn(it) } }
        val outer = hits.filter { el -> el.parents().none { p -> p in hits } }
        val seen = HashSet<String>()
        return outer.map { clean(it.text()) }
            .filter { it.length >= minLength && it.length < 600 && seen.add(normKey(it)) }
            .take(60)
    }

    private fun findHeading(doc: Document, re: Regex): Element? =
        doc.select("h1, h2, h3, h4, h5, h6, p > strong:only-child, p > b:only-child")
            .firstOrNull { it.text().length < 60 && re.containsMatchIn(clean(it.text())) }
            ?.let { if (it.tagName() == "strong" || it.tagName() == "b") it.parent() else it }

    /**
     * Sammelt Textblöcke (li / p) in Dokument-Reihenfolge nach [start], bis die nächste
     * Überschrift kommt.
     */
    private fun collectAfter(start: Element, preferLists: Boolean, maxItems: Int = 60): List<String> {
        val all = start.ownerDocument()?.allElements ?: return emptyList()
        val idx = all.indexOf(start)
        if (idx < 0) return emptyList()
        val startLevel = headingLevel(start) ?: 6
        val result = mutableListOf<String>()
        var scanned = 0
        for (i in idx + 1 until all.size) {
            val el = all[i]
            if (el.parents().contains(start)) continue
            if (++scanned > 600 || result.size >= maxItems) break
            val lvl = headingLevel(el)
            if (lvl != null && lvl <= maxOf(startLevel, 3)) break
            if (lvl != null && result.isNotEmpty()) break
            if (isBoldHeadingParagraph(el) && result.isNotEmpty()) break
            val tag = el.tagName()
            val isBlock = tag == "li" || (!preferLists && tag == "p")
            if (isBlock && el.select("li, p").size == 1) {
                val t = clean(el.text())
                if (t.isNotEmpty()) result.add(t)
            } else if (preferLists && tag == "p" && result.isEmpty()) {
                // manche Seiten schreiben Zutaten als <p> mit <br>
                val lines = htmlToLines(el.html())
                if (lines.size >= 3) result.addAll(lines)
            }
        }
        return result
    }

    private fun headingLevel(el: Element): Int? =
        el.tagName().let { if (it.length == 2 && it[0] == 'h' && it[1] in '1'..'6') it[1] - '0' else null }

    private fun isBoldHeadingParagraph(el: Element): Boolean =
        el.tagName() == "p" && el.children().size == 1 && el.child(0).tagName() in setOf("strong", "b") &&
            clean(el.child(0).text()) == clean(el.text()) && el.text().length < 60

    private fun leafBlocks(root: Element): List<String> =
        root.select("li, p").filter { it.select("li, p").size == 1 }.map { clean(it.text()) }.filter { it.isNotEmpty() }

    // ---------------------------------------------------------------- Gruppen-Überschriften

    private val FUER_HEADER = Regex("^(für|for)\\s+(den|die|das|dem|the)\\s+\\S", RegexOption.IGNORE_CASE)

    /**
     * Viele Seiten schreiben Gruppen-Überschriften wie "Für den Blumenkohl:" mitten in die
     * Zutatenliste. Solche Einträge sind keine Zutat.
     */
    fun isGroupHeader(text: String): Boolean {
        val t = text.trim()
        if (t.length < 2 || t.length > 60 || t.any { it.isDigit() }) return false
        if (t.endsWith(":")) return true
        return FUER_HEADER.containsMatchIn(t) && t.split(Regex("\\s+")).size <= 4
    }

    /** Macht aus Überschriften-Einträgen echte Abschnitte (mit Titel). */
    fun regroup(sections: List<Section>, stripSymbols: Boolean = false): List<Section> {
        val out = mutableListOf<Section>()
        for (s in sections) {
            var title = s.title
            var items = mutableListOf<String>()
            for (raw in s.items) {
                val item = if (stripSymbols) stripPictographs(raw) else raw
                if (isGroupHeader(item)) {
                    if (items.isNotEmpty()) out.add(Section(title, items))
                    title = item.trim().trimEnd(':', ' ')
                    items = mutableListOf()
                } else if (item.isNotEmpty()) items.add(item)
            }
            if (items.isNotEmpty()) out.add(Section(title, items))
        }
        return out
    }

    private val PICTOGRAPHS = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]")

    /** Entfernt Emojis wie "🛒" (Einkaufslinks auf manchen Seiten). */
    fun stripPictographs(text: String): String = text.replace(PICTOGRAPHS, "").replace(Regex("\\s+"), " ").trim()

    // ---------------------------------------------------------------- Schritte als Stichpunkte

    private fun toSteps(items: List<String>): List<Section> {
        val lines = items.flatMap { htmlToLines(it) }.map(::stripNumbering)
            .filter { line -> line.any { it.isLetter() } } // reine Zähler wie "1", "2." (Bildergalerien) weg
        return if (lines.isEmpty()) emptyList() else listOf(Section(null, lines))
    }

    /**
     * Steht die ganze Zubereitung in einem einzigen langen Textblock (häufig!),
     * wird sie in Sätze zerlegt, damit eine nummerierte Stichpunktliste entsteht.
     */
    fun splitIntoBulletPoints(sections: List<Section>): List<Section> {
        val total = sections.sumOf { it.items.size }
        val longText = sections.sumOf { s -> s.items.sumOf { it.length } }
        if (total > 2 || longText < 250) return sections
        return sections.map { s -> s.copy(items = s.items.flatMap { splitSentences(it) }) }
    }

    private val ABBREVIATIONS = setOf(
        "ca", "bzw", "evtl", "ggf", "inkl", "max", "min", "mind", "std", "sek", "el", "tl", "msp", "pkg", "pck",
        "gr", "stk", "z", "b", "u", "a", "d", "h", "o", "ä", "s", "v", "vgl", "etc", "usw", "nr", "approx", "tbsp", "tsp", "oz", "lb",
    )

    fun splitSentences(text: String): List<String> {
        val parts = text.split(Regex("(?<=[.!?])\\s+(?=[\\p{Lu}\\d\"„(])"))
        val out = mutableListOf<String>()
        for (p in parts) {
            val prev = out.lastOrNull()
            val lastWord = prev?.trimEnd('.')?.substringAfterLast(' ')?.lowercase()
            if (prev != null && (lastWord in ABBREVIATIONS || prev.length < 25 || lastWord?.all { it.isDigit() } == true)) {
                out[out.lastIndex] = "$prev $p"
            } else out.add(p)
        }
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private val NUMBERING = Regex("^(?:(?:schritt|step)\\s*)?\\d{1,2}\\s*[.):]\\s+|^(?:schritt|step)\\s*\\d{1,2}\\s*", RegexOption.IGNORE_CASE)

    private fun stripNumbering(s: String) = clean(s).replace(NUMBERING, "").trim()

    // ---------------------------------------------------------------- Bilder

    /** Grafiken des Seiten-Designs (Punkte, Rahmen …), keine Rezeptfotos. */
    private val THEME_IMAGE = Regex("/wp-content/themes/|/themes/[^/]+/(img|images|assets)/", RegexOption.IGNORE_CASE)
    private val BAD_IMAGE = Regex(
        "(logo|icon|avatar|gravatar|sprite|pixel|emoji|spinner|placeholder|blank\\.gif|loader|badge|banner|/ads?/|" +
            "doubleclick|facebook\\.com|1x1|spacer|tracking|share|social|pinterest|whatsapp|button|rating|star)",
        RegexOption.IGNORE_CASE,
    )

    fun collectImages(doc: Document, preferred: List<String>): List<String> {
        val urls = mutableListOf<String>()
        val base = doc.location()
        fun abs(u: String): String? {
            val s = u.trim()
            if (s.isEmpty() || s.startsWith("data:")) return null
            return try {
                java.net.URI(base).resolve(s.replace(" ", "%20")).toString()
            } catch (e: Exception) {
                if (s.startsWith("http")) s else null
            }
        }

        preferred.mapNotNullTo(urls, ::abs)
        doc.select("meta[property=og:image], meta[property=og:image:secure_url], meta[name=twitter:image], meta[property=twitter:image]")
            .mapNotNullTo(urls) { abs(it.attr("content")) }
        doc.select("link[rel=image_src]").mapNotNullTo(urls) { abs(it.attr("href")) }

        val body = doc.body()?.clone()
        body?.select("nav, footer, header, #comments, .comments, .comment, .sidebar, #sidebar, .widget, aside[class*=related], .related")?.remove()
        body?.select("img, picture source")?.forEach { img ->
            val w = img.attr("width").toIntOrNull()
            val h = img.attr("height").toIntOrNull()
            if ((w != null && w < 150) || (h != null && h < 150)) return@forEach
            val candidate = largestFromSrcset(img.attr("data-srcset").ifBlank { img.attr("srcset") })
                ?: listOf("data-lazy-src", "data-src", "data-original", "data-pin-media", "src")
                    .map { img.attr(it) }.firstOrNull { it.isNotBlank() && !it.startsWith("data:") }
            candidate?.let(::abs)?.let(urls::add)
        }

        val seen = mutableSetOf<String>()
        return urls.filter { u ->
            (u.startsWith("http://") || u.startsWith("https://")) &&
                !u.substringBefore('?').endsWith(".svg", true) &&
                !u.substringBefore('?').endsWith(".gif", true) &&
                !BAD_IMAGE.containsMatchIn(u.substringAfterLast('/')) &&
                !THEME_IMAGE.containsMatchIn(u) &&
                seen.add(imageKey(u))
        }.take(40)
    }

    private fun imageKey(u: String) = u.substringBefore('?').replace(Regex("-\\d{2,4}x\\d{2,4}(?=\\.\\w+$)"), "").lowercase()

    private fun largestFromSrcset(srcset: String): String? {
        if (srcset.isBlank()) return null
        return srcset.split(Regex(",\\s+")).mapNotNull { part ->
            val bits = part.trim().split(Regex("\\s+"))
            val url = bits.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val size = bits.getOrNull(1)?.dropLast(1)?.toDoubleOrNull() ?: 1.0
            url to size
        }.maxByOrNull { it.second }?.first
    }

    // ---------------------------------------------------------------- Text

    /** HTML-Fragment oder Text mit Zeilenumbrüchen → einzelne Zeilen. */
    fun htmlToLines(s: String): List<String> {
        if (!s.contains('<')) return s.split(Regex("\\n+|\\r+")).map(::clean).filter { it.isNotEmpty() }
        val frag = Jsoup.parseBodyFragment(s).body()
        val blocks = frag.select("li, p").filter { it.select("li, p").size == 1 }
        if (blocks.isNotEmpty()) return blocks.map { clean(it.text()) }.filter { it.isNotEmpty() }
        frag.select("br").forEach { it.after("\n") }
        return frag.wholeText().split('\n').map(::clean).filter { it.isNotEmpty() }
    }

    fun clean(s: String): String {
        val t = if (s.contains('<') || s.contains('&')) Jsoup.parseBodyFragment(s).text() else s
        return t.replace(' ', ' ').replace(Regex("\\s+"), " ").trim()
    }
}
