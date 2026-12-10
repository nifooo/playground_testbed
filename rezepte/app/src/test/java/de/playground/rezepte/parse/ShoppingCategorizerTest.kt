package de.playground.rezepte.parse

import de.playground.rezepte.model.Category
import de.playground.rezepte.model.Category.DAIRY
import de.playground.rezepte.model.Category.MEAT
import de.playground.rezepte.model.Category.OTHER
import de.playground.rezepte.model.Category.PRODUCE
import org.junit.Assert.assertEquals
import org.junit.Test

class ShoppingCategorizerTest {

    private fun check(expected: Category, vararg items: String) = items.forEach {
        assertEquals(it, expected, ShoppingCategorizer.categorize(it))
    }

    @Test
    fun produce() = check(
        PRODUCE, "2 Zwiebeln", "3 Zehen Knoblauch", "500 g Kartoffeln, mehligkochend", "1 Bund Petersilie",
        "1 Butternut-Kürbis", "2 rote Paprikaschoten", "1 Bio-Zitrone", "200 g Champignons", "1/2 Limette", "200 g Preiselbeeren", "2 Zwiebeln, fein gehackt",
    )

    @Test
    fun meat() = check(MEAT, "500 g Rinderhackfleisch", "4 Hähnchenbrustfilets", "100 g Speckwürfel", "2 Lachsfilets", "400 g Hack, gemischt", "1 lb ground beef")

    @Test
    fun dairy() = check(
        DAIRY, "200 ml Sahne", "50 g Butter", "100 g geriebener Parmesan", "3 Eier", "1 Ei (Größe M)",
        "250 g Magerquark", "1 Becher Schmand", "2 Eigelb",
    )

    @Test
    fun other() = check(
        OTHER, "500 ml Gemüsebrühe", "2 EL Tomatenmark", "1 TL Paprikapulver", "400 ml Kokosmilch", "250 g Mehl",
        "Salz", "Pfeffer", "1 Dose gehackte Tomaten", "2 EL Olivenöl", "1 TL getrockneter Oregano", "250 g Spaghetti", "200 g Basmatireis",
    )

    @Test
    fun nameWithoutQuantity() {
        assertEquals("Mehl", ShoppingCategorizer.nameOf("250 g Mehl"))
        assertEquals("Knoblauch", ShoppingCategorizer.nameOf("3 Zehen Knoblauch"))
        assertEquals("Zucker", ShoppingCategorizer.nameOf("1 ½ EL Zucker"))
        assertEquals("Zwiebeln", ShoppingCategorizer.nameOf("2 Zwiebeln"))
        assertEquals("Salz", ShoppingCategorizer.nameOf("Salz"))
    }

    @Test
    fun splitsCombinedSpiceLines() {
        assertEquals(
            listOf("1/2 Chiliflocken", "Salz", "Paprika edelsüß", "etwas Cayenne"),
            ShoppingCategorizer.splitLine("Gewürze: 1/2 Chiliflocken, Salz, Paprika edelsüß, etwas Cayenne"),
        )
        assertEquals(
            listOf(
                "2 TL Taco Gewürzmischung (kann man so kaufen, oder selber machen)", "1 TL Knoblauch", "1 TL Oregano",
                "2 TL Salz", "1 EL Paprika edelsüß", "2 TL Pfeffer schwarz",
            ),
            ShoppingCategorizer.splitLine(
                "Gewürze: 2 TL Taco Gewürzmischung (kann man so kaufen, oder selber machen):1 TL Knoblauch, " +
                    "1 TL Oregano, 2 TL Salz, 1 EL Paprika edelsüß, 2 TL Pfeffer schwarz",
            ),
        )
        assertEquals(listOf("Salz", "Pfeffer"), ShoppingCategorizer.splitLine("Salz, Pfeffer"))
        assertEquals(listOf("Salz", "Pfeffer aus der Mühle"), ShoppingCategorizer.splitLine("Salz und Pfeffer aus der Mühle"))
    }

    @Test
    fun keepsNormalLinesWhole() {
        listOf(
            "500 g Kartoffeln, mehligkochend", "2 Zwiebeln, fein gehackt", "1 Ei, verquirlt",
            "2 EL Erdnusskerne (geröstet und gesalzen)", "Öl und Essig", "Zitronensaft: nach Geschmack",
        ).forEach { assertEquals(listOf(it), ShoppingCategorizer.splitLine(it)) }
    }
}
