package de.playground.rezepte.data

import de.playground.rezepte.model.Category
import de.playground.rezepte.model.ShoppingItem
import org.junit.Assert.assertEquals
import org.junit.Test

class BringClientTest {

    @Test
    fun splitsNameAndSpecification() {
        assertEquals("Möhren" to "150 g", BringClient.split("150 g Möhren"))
        assertEquals("Blumenkohl" to "1/2", BringClient.split("1/2 Blumenkohl"))
        assertEquals("Salz" to "", BringClient.split("Salz"))
        assertEquals("Möhrensaft" to "330 ml, ungesüßt", BringClient.split("330 ml Möhrensaft (ungesüßt)"))
        assertEquals("Kartoffeln" to "500 g, mehligkochend", BringClient.split("500 g Kartoffeln, mehligkochend"))
        assertEquals("Frischer Ingwer" to "10 g", BringClient.split("10 g frischer Ingwer"))
        assertEquals("Knoblauch" to "3 Zehen", BringClient.split("3 Zehen Knoblauch"))
    }

    @Test
    fun mergesSameItemsAndSkipsChecked() {
        fun item(t: String, checked: Boolean = false) = ShoppingItem(t, t, Category.OTHER, checked = checked)
        assertEquals(
            listOf("Salz" to "1 Prise + 2 TL", "Möhren" to "150 g"),
            BringClient.toBringItems(
                listOf(item("1 Prise Salz"), item("150 g Möhren"), item("2 TL Salz"), item("Salz"), item("1 Ei", checked = true)),
            ),
        )
    }
}
