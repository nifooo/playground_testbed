package de.playground.rezepte.model

import kotlinx.serialization.Serializable

val WEEKDAYS = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

/** Wochenplan: für jeden Tag (0 = Montag … 6 = Sonntag) die IDs der geplanten Rezepte. */
@Serializable
data class WeekPlan(val days: List<List<String>> = List(7) { emptyList() }) {
    fun with(day: Int, ids: List<String>) = WeekPlan(days.mapIndexed { i, d -> if (i == day) ids else d })
    fun withoutRecipe(id: String) = WeekPlan(days.map { d -> d.filterNot { it == id } })
    val isEmpty get() = days.all { it.isEmpty() }

    /** Genau 7 Tage mit höchstens einem Gericht (ältere Pläne konnten mehrere haben). */
    fun normalized() = WeekPlan(List(7) { days.getOrNull(it).orEmpty().take(1) })
}

@Serializable
enum class Category(val label: String) {
    PRODUCE("Obst & Gemüse"),
    MEAT("Fleisch & Fisch"),
    DAIRY("Milchprodukte & Eier"),
    OTHER("Sonstiges"),
}

@Serializable
data class ShoppingItem(
    val id: String,
    /** Zutat mit Mengenangabe, wie im Rezept, z. B. "200 g Mehl". */
    val text: String,
    val category: Category,
    val recipeId: String? = null,
    /** Name des Gerichts, ggf. mit "(2×)" wenn es mehrfach in der Woche geplant ist. */
    val recipeTitle: String? = null,
    val checked: Boolean = false,
)
