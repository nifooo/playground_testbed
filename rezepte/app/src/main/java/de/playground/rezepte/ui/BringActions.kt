package de.playground.rezepte.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import de.playground.rezepte.data.Bring
import de.playground.rezepte.model.Recipe

/** Öffnet den Bring!-Rezeptimport für das Rezept (Bring! liest die Zutaten von der Original-Seite). */
fun sendToBring(ctx: Context, recipe: Recipe): Boolean = try {
    ctx.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(Bring.importLink(recipe.sourceUrl, recipe.servings)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
} catch (e: ActivityNotFoundException) {
    false
}
