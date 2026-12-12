package de.playground.rezepte.model

import kotlinx.serialization.Serializable

/** Ein Abschnitt mit optionaler Überschrift, z. B. "Für den Teig" + Zutatenliste. */
@Serializable
data class Section(
    val title: String? = null,
    val items: List<String> = emptyList(),
)

@Serializable
data class Recipe(
    val id: String = "",
    val title: String,
    val sourceUrl: String,
    val description: String? = null,
    /** Online-Adresse des gewählten Bildes (falls aus der Webseite). */
    val imageUrl: String? = null,
    /** Lokale Kopie des gewählten Bildes (absoluter Pfad), damit es offline angezeigt wird. */
    val imageFile: String? = null,
    /** Alle auf der Webseite gefundenen Bilder – zum späteren Umentscheiden. */
    val imageCandidates: List<String> = emptyList(),
    val ingredients: List<Section> = emptyList(),
    val steps: List<Section> = emptyList(),
    val notes: List<String> = emptyList(),
    val servings: String? = null,
    val prepTime: String? = null,
    val cookTime: String? = null,
    val totalTime: String? = null,
    val createdAt: Long = 0L,
    /**
     * Hatte die Webseite das Rezept im Standardformat (schema.org JSON-LD)? Nur dann kann
     * z. B. Bring! es lesen. null = unbekannt (vor dieser Funktion importiert).
     */
    val structured: Boolean? = null,
    /** Eigene Labels, z. B. "Vegetarisch", "Schnell", "Für Gäste". */
    val labels: List<String> = emptyList(),
) {
    /** Ohne gespeicherte Info: Portionen/Zeiten kommen bei uns nur aus dem Standardformat. */
    val likelyStructured: Boolean
        get() = structured ?: (servings != null || totalTime != null || prepTime != null || cookTime != null)
}
