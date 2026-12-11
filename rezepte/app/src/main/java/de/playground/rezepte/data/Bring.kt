package de.playground.rezepte.data

import de.playground.rezepte.parse.RecipeParser
import java.net.URLEncoder

/**
 * Rezept-Import von Bring!: Bring! liest die Zutaten selbst von der Original-Rezeptseite
 * (schema.org-Recipe) und öffnet die App zum Übernehmen auf die Einkaufsliste.
 * Vorgehen laut "Bring! Import Dev Guide – Web-to-App Integration".
 */
object Bring {

    private const val DEEPLINK = "https://api.getbring.com/rest/bringrecipes/deeplink"

    /** Link, der die Bring!-App mit dem Rezept öffnet (oder ohne App den Store bzw. die Webseite). */
    fun importLink(recipeUrl: String, servings: String?): String {
        val portions = portionsOf(servings) ?: 4
        return DEEPLINK +
            "?url=" + URLEncoder.encode(bringUrl(recipeUrl), "UTF-8") +
            "&source=web" +
            "&baseQuantity=$portions" +
            "&requestedQuantity=$portions"
    }

    /** Druckansichten haben meist kein Standardformat – dann besser den Original-Artikel schicken. */
    fun bringUrl(recipeUrl: String): String = RecipeParser.guessOriginalFromPrintUrl(recipeUrl) ?: recipeUrl

    /** "4 Portionen", "für 6 Personen", "2-3" → erste Zahl (1–50). */
    fun portionsOf(servings: String?): Int? =
        servings?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() }?.takeIf { it in 1..50 }
}
