package de.playground.rezepte.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeParserTest {

    @Test
    fun jsonLdWithGraphSectionsTipsAndImages() {
        val html = """
            <html><head>
            <meta property="og:image" content="https://example.com/og.jpg">
            <script type="application/ld+json">
            {"@context":"https://schema.org","@graph":[
              {"@type":"WebPage","name":"Seite"},
              {"@type":["Recipe"],"name":"Apfelkuchen &amp; Streusel","description":"Lecker
               und einfach",
               "image":[{"@type":"ImageObject","url":"/img/kuchen.jpg"},"https://example.com/kuchen-2.jpg"],
               "recipeYield":["8","8 Stücke"],"prepTime":"PT20M","cookTime":"PT45M","totalTime":"PT1H5M",
               "recipeIngredient":["200 g Mehl","100 g Butter","3 Äpfel"],
               "recipeInstructions":[
                 {"@type":"HowToSection","name":"Teig","itemListElement":[
                   {"@type":"HowToStep","text":"1. Mehl und Butter verkneten."},
                   {"@type":"HowToStep","text":"Teig kalt stellen.","image":"https://example.com/step.jpg"}]},
                 {"@type":"HowToSection","name":"Belag","itemListElement":[
                   {"@type":"HowToStep","text":"Äpfel schälen und schneiden."},
                   {"@type":"HowToTip","text":"Säuerliche Äpfel wie Boskoop eignen sich am besten."}]}
               ]}
            ]}
            </script></head><body><h1>Apfelkuchen</h1>
            <img src="/img/logo.png" width="300"><img src="/img/tiny.jpg" width="40" height="40">
            <img data-src="/img/inhalt.jpg" src="data:image/gif;base64,xx">
            </body></html>
        """.trimIndent()
        val r = RecipeParser.parse(html, "https://example.com/rezept")
        assertEquals("Apfelkuchen & Streusel", r.title)
        assertEquals("Lecker und einfach", r.description)
        assertEquals(listOf("200 g Mehl", "100 g Butter", "3 Äpfel"), r.ingredients.single().items)
        assertEquals(listOf("Teig", "Belag"), r.steps.map { it.title })
        assertEquals("Mehl und Butter verkneten.", r.steps[0].items[0])
        assertEquals(listOf("Äpfel schälen und schneiden."), r.steps[1].items)
        assertEquals(listOf("Säuerliche Äpfel wie Boskoop eignen sich am besten."), r.notes)
        assertEquals("8 Stücke", r.servings)
        assertEquals("20 Min.", r.prepTime)
        assertEquals("1 Std. 5 Min.", r.totalTime)
        assertEquals(
            listOf(
                "https://example.com/img/kuchen.jpg",
                "https://example.com/kuchen-2.jpg",
                "https://example.com/step.jpg",
                "https://example.com/og.jpg",
                "https://example.com/img/inhalt.jpg",
            ),
            r.imageCandidates,
        )
    }

    @Test
    fun wprmGroupsAndNotes() {
        val html = """
            <html><head><script type="application/ld+json">
            {"@type":"Recipe","name":"Lasagne","recipeIngredient":["500 g Hack","1 Zwiebel","50 g Butter","50 g Mehl"],
             "recipeInstructions":[{"@type":"HowToStep","text":"Sauce kochen."},{"@type":"HowToStep","text":"Schichten und backen."}]}
            </script></head><body>
            <div class="wprm-recipe">
              <div class="wprm-recipe-ingredient-group"><h4 class="wprm-recipe-group-name">Bolognese</h4>
                <ul><li class="wprm-recipe-ingredient">500 g Hack</li><li class="wprm-recipe-ingredient">1 Zwiebel</li></ul></div>
              <div class="wprm-recipe-ingredient-group"><h4 class="wprm-recipe-group-name">Béchamel</h4>
                <ul><li class="wprm-recipe-ingredient">50 g Butter</li><li class="wprm-recipe-ingredient">50 g Mehl</li></ul></div>
              <div class="wprm-recipe-notes-container"><h3 class="wprm-recipe-header">Notizen</h3>
                <div class="wprm-recipe-notes"><span>Die Lasagne lässt sich gut einfrieren.</span><br>
                <p>Statt Hack geht auch Linsen-Bolognese.</p></div></div>
            </div>
            <div id="comments"><h3>Tipp</h3><p>Kommentar von Leser – soll nicht rein.</p></div>
            </body></html>
        """.trimIndent()
        val r = RecipeParser.parse(html, "https://blog.example/lasagne")
        assertEquals(listOf("Bolognese", "Béchamel"), r.ingredients.map { it.title })
        assertEquals(listOf("Sauce kochen.", "Schichten und backen."), r.steps.single().items)
        assertTrue(r.notes.toString(), r.notes.contains("Statt Hack geht auch Linsen-Bolognese."))
        assertTrue(r.notes.toString(), r.notes.none { it.contains("Kommentar") })
    }

    @Test
    fun headingHeuristicWithoutStructuredData() {
        val html = """
            <html><head><title>Omas Pfannkuchen | Blog</title></head><body>
            <nav><h2>Zutaten</h2><ul><li>Menü</li></ul></nav>
            <article>
              <h1>Omas Pfannkuchen</h1>
              <p>Einleitungstext.</p>
              <h2>Zutaten für 4 Personen</h2>
              <ul><li>250 g Mehl</li><li>500 ml Milch</li><li>3 Eier</li></ul>
              <h2>Zubereitung</h2>
              <ol><li>Alles verrühren.</li><li>Teig 10 Minuten quellen lassen.</li><li>In der Pfanne ausbacken.</li></ol>
              <h3>Mein Tipp</h3>
              <p>Mit Apfelmus und Zimt servieren.</p>
              <h2>Weitere Rezepte</h2><p>Bla</p>
            </article></body></html>
        """.trimIndent()
        val r = RecipeParser.parse(html, "https://example.com/pfannkuchen")
        assertEquals("Omas Pfannkuchen | Blog", r.title)
        assertEquals(listOf("250 g Mehl", "500 ml Milch", "3 Eier"), r.ingredients.single().items)
        assertEquals(3, r.steps.single().items.size)
        assertEquals(listOf("Mein Tipp: Mit Apfelmus und Zimt servieren."), r.notes)
    }

    @Test
    fun longSingleInstructionIsSplitIntoBulletPoints() {
        val html = """
            <html><head><script type="application/ld+json">
            [{"@type":"Recipe","name":"Suppe","recipeIngredient":["1 kg Kartoffeln"],
              "recipeInstructions":"Die Kartoffeln schälen und in ca. 2 cm große Würfel schneiden. Zwiebeln fein hacken, z. B. mit einem scharfen Messer. In einem Topf Öl erhitzen und die Zwiebeln darin glasig dünsten. Kartoffeln zugeben und mit Brühe ablöschen. Alles 20 Min. köcheln lassen. Anschließend pürieren und mit Salz und Pfeffer abschmecken."}]
            </script></head><body></body></html>
        """.trimIndent()
        val steps = RecipeParser.parse(html, "https://example.com/suppe").steps.single().items
        assertEquals(steps.joinToString("\n"), 6, steps.size)
        assertEquals("Die Kartoffeln schälen und in ca. 2 cm große Würfel schneiden.", steps[0])
        assertEquals("Zwiebeln fein hacken, z. B. mit einem scharfen Messer.", steps[1])
    }

    @Test
    fun microdata() {
        val html = """
            <html><body><div itemscope itemtype="http://schema.org/Recipe">
              <h1 itemprop="name">Guacamole</h1>
              <img itemprop="image" src="https://cdn.example/guac.jpg">
              <ul><li itemprop="recipeIngredient">2 Avocados</li><li itemprop="recipeIngredient">1 Limette</li></ul>
              <div itemprop="recipeInstructions"><ol><li>Avocados zerdrücken.</li><li>Mit Limette abschmecken.</li></ol></div>
            </div></body></html>
        """.trimIndent()
        val r = RecipeParser.parse(html, "https://example.com/guac")
        assertEquals("Guacamole", r.title)
        assertEquals(listOf("2 Avocados", "1 Limette"), r.ingredients.single().items)
        assertEquals(listOf("Avocados zerdrücken.", "Mit Limette abschmecken."), r.steps.single().items)
        assertEquals("https://cdn.example/guac.jpg", r.imageCandidates.first())
    }

    @Test(expected = RecipeParser.NoRecipeFound::class)
    fun noRecipe() {
        RecipeParser.parse("<html><body><p>Nur ein Artikel.</p></body></html>", "https://example.com/")
    }

    @Test
    fun durations() {
        assertEquals("1 Std. 30 Min.", RecipeParser.formatDuration("PT90M"))
        assertEquals("45 Min.", RecipeParser.formatDuration("P0DT0H45M"))
        assertEquals("1 Tag 2 Std.", RecipeParser.formatDuration("P1DT2H"))
        assertEquals(null, RecipeParser.formatDuration("PT0M"))
        assertEquals("ca. 1 Stunde", RecipeParser.formatDuration("ca. 1 Stunde"))
    }

    @Test
    fun groupHeadersInsideIngredientListBecomeSections() {
        val html = """
            <html><head><script type="application/ld+json">
            {"@type":"Recipe","name":"Blumenkohl Steaks",
             "recipeIngredient":["1/2 Blumenkohl","3 EL Pflanzenöl","Für das Chimichurri:","1 Bund Petersilie","1 Knoblauchzehe",
               "Für die Bohnen","600g weiße Bohnen","330 ml Möhrensaft 🛒 (ungesüßt)"],
             "recipeInstructions":["Für den Teig alle Zutaten verrühren.","Backen."]}
            </script></head><body></body></html>
        """.trimIndent()
        val r = RecipeParser.parse(html, "https://example.com/b")
        assertEquals(listOf(null, "Für das Chimichurri", "Für die Bohnen"), r.ingredients.map { it.title })
        assertEquals(listOf("1 Bund Petersilie", "1 Knoblauchzehe"), r.ingredients[1].items)
        assertEquals("330 ml Möhrensaft (ungesüßt)", r.ingredients[2].items[1])
        assertEquals(listOf("Für den Teig alle Zutaten verrühren.", "Backen."), r.steps.single().items)
    }

    @Test
    fun structuredFlag() {
        val ld = """<html><head><script type="application/ld+json">{"@type":"Recipe","name":"X","recipeIngredient":["1 Ei"]}</script></head></html>"""
        assertEquals(true, RecipeParser.parse(ld, "https://e.de/x").structured)
        val plain = "<html><body><h2>Zutaten</h2><ul><li>1 Gurke</li></ul><h2>Zubereitung</h2><p>Braten.</p></body></html>"
        assertEquals(false, RecipeParser.parse(plain, "https://e.de/y").structured)
    }

    @Test
    fun printViewLeadsToOriginalArticle() {
        val url = "https://emmikochteinfach.de/wprm_print/rote-bete-salat-mit-feta-und-walnuessen"
        assertEquals(
            "https://emmikochteinfach.de/rote-bete-salat-mit-feta-und-walnuessen/",
            RecipeParser.guessOriginalFromPrintUrl(url),
        )
        assertEquals(null, RecipeParser.guessOriginalFromPrintUrl("https://www.gaumenfreundin.de/wprm_print/40679"))
        assertEquals(null, RecipeParser.guessOriginalFromPrintUrl("https://blogibon.de/bibimbap-rezept/"))

        val doc = org.jsoup.Jsoup.parse(
            """<html><head><link rel="canonical" href="https://emmikochteinfach.de/wprm_print/rote-bete-salat-mit-feta-und-walnuessen">
               </head><body><a id="wprm-print-button-back" href="https://emmikochteinfach.de/rote-bete-salat/">Zurück</a>
               <a href="https://ads.example/x">Werbung</a></body></html>""",
            url,
        )
        assertEquals(
            listOf("https://emmikochteinfach.de/rote-bete-salat/", "https://emmikochteinfach.de/rote-bete-salat-mit-feta-und-walnuessen/"),
            RecipeParser.originalArticleCandidates(doc, url),
        )
        assertEquals(emptyList<String>(), RecipeParser.originalArticleCandidates(doc, "https://blogibon.de/bibimbap-rezept/"))
    }

    @Test
    fun customLayoutWithClassNames() {
        // Eigenes Layout ohne Standardformat: Zutaten/Schritte nur über Klassennamen erkennbar,
        // Mobil- und Desktop-Fassung doppelt vorhanden.
        val steps = """
            <table><tr class="step-content-tr"><td class="step-content-td">1.</td>
              <td class="step-content-td"><p>Zuerst die Brühe mit der Paste aufkochen und das Gemüse darin garen.</p></td></tr>
            <tr class="step-content-tr"><td class="step-content-td">2.</td>
              <td class="step-content-td"><p>Dann die Nudeln garen.</p></td></tr></table>
        """
        val html = """
            <html><head><title>Suppe - Blog</title></head><body>
            <h1>Suppe</h1><div class="recipe-time">circa 45 Minuten</div>
            <div class="mobile">$steps</div>
            <div class="recipe-ingredients-desktop">
              <div class="recipe-ingredients-desktop-headline">Ihr braucht für<br>4 Personen:</div>
              <div class="recipe-ingredients-desktop-list">
                <div class="recipe-ingredients-desktop-line"> 600 g Hähnchen </div>
                <div class="recipe-ingredients-desktop-line"> 2 EL Misopaste </div>
                <div class="recipe-ingredients-desktop-line">   Koriander </div>
              </div>
            </div>
            <div class="recipe-step-list-desktop-headline">Und so einfach geht's:</div>
            <div class="recipe-step-list-desktop">$steps</div>
            </body></html>
        """.trimIndent()
        val r = RecipeParser.parse(html, "https://example.org/rezept/suppe/")
        assertEquals(listOf("600 g Hähnchen", "2 EL Misopaste", "Koriander"), r.ingredients.flatMap { it.items })
        assertEquals(
            listOf("Zuerst die Brühe mit der Paste aufkochen und das Gemüse darin garen.", "Dann die Nudeln garen."),
            r.steps.flatMap { it.items },
        )
        assertEquals("4 Personen", r.servings)
        assertEquals("circa 45 Minuten", r.totalTime)
    }
}
