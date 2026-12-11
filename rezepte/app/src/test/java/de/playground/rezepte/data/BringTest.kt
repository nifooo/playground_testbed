package de.playground.rezepte.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BringTest {
    @Test
    fun buildsEncodedImportLink() {
        assertEquals(
            "https://api.getbring.com/rest/bringrecipes/deeplink" +
                "?url=https%3A%2F%2Fwww.example.de%2Frezept%3Fid%3D5%26x%3D%C3%A4" +
                "&source=web&baseQuantity=6&requestedQuantity=6",
            Bring.importLink("https://www.example.de/rezept?id=5&x=ä", "für 6 Personen"),
        )
    }

    @Test
    fun portions() {
        assertEquals(4, Bring.portionsOf("4 Portionen"))
        assertEquals(2, Bring.portionsOf("2-3 Personen"))
        assertEquals(null, Bring.portionsOf("eine Springform"))
        assertEquals(null, Bring.portionsOf(null))
        assertEquals(null, Bring.portionsOf("500 Stück"))
    }

    @Test
    fun printViewIsReplacedByArticle() {
        assertEquals(
            "https://api.getbring.com/rest/bringrecipes/deeplink?url=https%3A%2F%2Femmikochteinfach.de%2Frote-bete-salat%2F" +
                "&source=web&baseQuantity=4&requestedQuantity=4",
            Bring.importLink("https://emmikochteinfach.de/wprm_print/rote-bete-salat", null),
        )
    }
}
