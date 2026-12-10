package de.playground.rezepte.parse

import de.playground.rezepte.model.Category

/**
 * Ordnet Zutaten grob einer Einkaufs-Kategorie zu – per Stichwortliste (Deutsch + etwas Englisch).
 * Absichtlich einfach: lieber "Sonstiges" als falsch.
 */
object ShoppingCategorizer {

    /** Verarbeitetes / Vorrat – gewinnt immer (z. B. "Gemüsebrühe", "Tomatenmark", "Paprikapulver"). */
    private val PANTRY = listOf(
        "brühe", "bouillon", "fond", "tomatenmark", "passierte", "passata", "pulver", "getrocknet", "gemahlen",
        "dose", "konserve", "gewürz", "essig", "stärke", "zucker", "sirup", "honig",
        "kokosmilch", "mandelmilch", "hafermilch", "sojamilch", "reismilch", "nussbutter", "erdnussbutter",
        "saucenbinder", "ketchup", "senf", "mayonnaise", "sojasauce", "sojasoße", "pesto", "paste", "marmelade",
        "konfitüre", "nudel", "pasta", "spaghetti", "linsen", "kichererbsen", "rosinen", "chips", "flocken",
        "backpulver", "hefe", "vanille", "schokolade", "kakao", "tiefkühl", "tk-", "stock", "powder", "dried", "canned",
    )

    /** Nur am Wortende: "Olivenöl", "Mehl", "Basmatireis" – aber nicht "mehligkochend", "Preiselbeeren". */
    private val PANTRY_WORD_END = Regex("(öl|mehl|reis|glas)(?!\\p{L})")

    private val MEAT = listOf(
        "fleisch", "rind", "schwein", "kalb", "lamm", "hähnchen", "hühnchen", "huhn", "hühner", "geflügel",
        "pute", "truthahn", "ente", "gans", "hirsch", "speck", "bacon", "schinken", "wurst", "salami",
        "chorizo", "filet", "steak", "schnitzel", "kotelett", "gulasch", "braten", "keule", "brust",
        "fisch", "lachs", "thunfisch", "kabeljau", "seelachs", "forelle", "dorade", "zander", "hering", "sardelle",
        "garnele", "shrimp", "scampi", "krabbe", "muschel", "tintenfisch", "calamari",
    )

    /** Englische Kurzwörter nur als ganzes Wort ("ham" steckt sonst in "Champignons"); "Hack" nicht in "gehackt". */
    private val MEAT_WORDS = Regex(
        "\\b(chicken|beef|pork|lamb|turkey|sausages?|ham|salmon|tuna|fish|prawns?|shrimps?)\\b|(?<!ge)hack(?!t)|(?<!\\p{L})mett",
    )

    private val PRODUCE = listOf(
        "apfel", "äpfel", "birne", "banane", "zitrone", "limette", "orange", "mandarine", "grapefruit", "beere",
        "kirsch", "pflaume", "zwetschge", "mango", "ananas", "avocado", "traube", "melone", "kiwi", "pfirsich",
        "aprikose", "nektarine", "feige", "granatapfel", "rhabarber", "physalis", "datteln",
        "tomate", "gurke", "paprika", "zwiebel", "schalotte", "lauchzwiebel", "knoblauch", "karotte", "möhre",
        "kartoffel", "süßkartoffel", "salat", "rucola", "spinat", "mangold", "brokkoli", "broccoli", "blumenkohl",
        "kohl", "wirsing", "lauch", "porree", "zucchini", "aubergine", "pilz", "champignon", "sellerie", "kürbis",
        "ingwer", "chili", "peperoni", "jalapeño", "radieschen", "rettich", "rote bete", "spargel", "erbse", "bohne",
        "mais", "fenchel", "pastinake", "rübe", "artischocke", "okra", "pak choi", "sprossen",
        "petersilie", "basilikum", "schnittlauch", "koriander", "dill", "minze", "rosmarin", "thymian", "salbei",
        "oregano", "estragon", "kerbel", "zitronengras", "kräuter",
        "apple", "lemon", "lime", "onion", "garlic", "tomato", "potato", "carrot", "lettuce", "spinach", "cucumber",
        "mushroom", "ginger", "parsley", "cilantro", "basil", "zucchini", "celery", "berries",
    )

    private val DAIRY = listOf(
        "milch", "sahne", "butter", "käse", "quark", "joghurt", "jogurt", "schmand", "crème fraîche", "creme fraiche",
        "crème fraiche", "saure sahne", "schlagsahne", "mascarpone", "mozzarella", "parmesan", "pecorino", "feta",
        "ricotta", "gouda", "emmentaler", "cheddar", "burrata", "halloumi", "kefir", "skyr", "frischkäse",
        "milk", "cream", "cheese", "yogurt", "yoghurt",
    )

    private val EGG = Regex("(^|[^\\p{L}])(ei|eier|eigelb|eiweiß|eiklar|eggs?)([^\\p{L}]|$)")

    /** Kräuter und Zwiebeln, die z. B. "getrocknet" oder als "Pulver" vorkommen, sind trotzdem Vorrat. */
    fun categorize(ingredient: String): Category {
        val t = " " + ingredient.lowercase() + " "
        // "Butternut-Kürbis", "Buttermilch" usw. – Butternut ist Gemüse
        if ("butternut" in t) return Category.PRODUCE
        if (PANTRY.any { it in t } || PANTRY_WORD_END.containsMatchIn(t)) return Category.OTHER
        if (MEAT.any { it in t } || MEAT_WORDS.containsMatchIn(t)) return Category.MEAT
        if (EGG.containsMatchIn(t)) return Category.DAIRY
        if (DAIRY.any { it in t }) return Category.DAIRY
        if (PRODUCE.any { it in t }) return Category.PRODUCE
        return Category.OTHER
    }

    // ------------------------------------------------------------ Zeilen aufteilen

    private val SPICES = listOf(
        "salz", "pfeffer", "muskat", "zimt", "chili", "paprika", "kreuzkümmel", "kümmel", "curry", "oregano",
        "thymian", "majoran", "rosmarin", "basilikum", "petersilie", "koriander", "kurkuma", "ingwer", "nelke",
        "lorbeer", "piment", "vanille", "cayenne", "knoblauch", "zwiebelpulver", "garam masala", "ras el hanout",
        "zucker", "senf", "dill", "schnittlauch", "minze", "salbei", "sumach", "harissa", "sesam", "gewürz",
        "salt", "pepper", "cumin", "cinnamon",
    )

    private val STARTS_WITH_QUANTITY =
        Regex("^(\\d|[½¼¾⅓⅔⅛]|etwas\\b|eine?\\b|prise|n\\.\\s?b\\.|nach geschmack|wenig\\b|viel\\b)", RegexOption.IGNORE_CASE)

    private val LABEL = Regex("^([^\\d:()]{2,25}):\\s*(.+)$")

    private fun isSpice(p: String) = p.length <= 40 && SPICES.any { it in p.lowercase() }
    private fun looksLikeIngredient(p: String) = STARTS_WITH_QUANTITY.containsMatchIn(p) || isSpice(p)

    /**
     * Teilt Sammel-Zeilen in einzelne Einkaufs-Einträge:
     *  - "Gewürze: 1/2 TL Chiliflocken, Salz, etwas Cayenne" → 3 Einträge
     *  - "Salz und Pfeffer" → "Salz", "Pfeffer"
     * Zeilen wie "500 g Kartoffeln, mehligkochend" bleiben ganz.
     */
    fun splitLine(text: String): List<String> {
        val original = text.trim()
        var t = original
        var labeled = false
        LABEL.find(t)?.let {
            t = it.groupValues[2].trim()
            labeled = true
        }
        val parts = splitTopLevel(t)
        val pieces = when {
            parts.size >= 2 && (labeled || parts.all(::looksLikeIngredient)) -> parts
            else -> listOf(original)
        }
        return pieces.flatMap { p ->
            val und = p.split(Regex("\\s+(und|&|sowie)\\s+"))
            if (und.size >= 2 && und.all { isSpice(it) && it.none(Char::isDigit) }) und.map(String::trim) else listOf(p)
        }.filter { it.isNotBlank() }
    }

    /** Trennt an Komma, Semikolon und Doppelpunkt – aber nicht innerhalb von Klammern. */
    private fun splitTopLevel(t: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var depth = 0
        for (c in t) {
            when {
                c == '(' || c == '[' -> { depth++; cur.append(c) }
                c == ')' || c == ']' -> { depth = maxOf(0, depth - 1); cur.append(c) }
                depth == 0 && (c == ',' || c == ';' || c == ':') -> { out.add(cur.toString()); cur.clear() }
                else -> cur.append(c)
            }
        }
        out.add(cur.toString())
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private val QUANTITY = Regex(
        "^[\\s\\d½¼¾⅓⅔⅛.,/\\-–~ca]*\\s*" +
            "(kg|g|gr|mg|l|ml|cl|dl|el|tl|msp|prise[n]?|stk\\.?|stück|pck\\.?|päckchen|packung(en)?|dose[n]?|bund|" +
            "zehe[n]?|scheibe[n]?|becher|tasse[n]?|glas|gläser|handvoll|etwas|cups?|tbsp|tsp|oz|lb)?\\.?\\s+",
        RegexOption.IGNORE_CASE,
    )

    /** Zutat ohne Mengenangabe – zum Sortieren, damit gleiche Zutaten untereinander stehen. */
    fun nameOf(ingredient: String): String = ingredient.replace(QUANTITY, "").trim().ifEmpty { ingredient }
}
