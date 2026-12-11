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

/** Zutaten als Text teilen (eine Zutat pro Zeile) – z. B. an Bring!, falls es im Teilen-Menü erscheint. */
fun shareIngredientsText(ctx: Context, recipe: Recipe) {
    val text = recipe.ingredients.flatMap { it.items }.joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, recipe.title)
        .putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, "Zutaten teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * Hinweis, wenn die Rezeptseite kein Standardformat hat (Bring! liest die Seite selbst und
 * scheitert dann meist). Alternativen: trotzdem versuchen oder Zutaten als Text teilen.
 */
@androidx.compose.runtime.Composable
fun BringFallbackDialog(recipe: Recipe, onSent: () -> Unit, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text("Bring! kann dieses Rezept vermutlich nicht lesen") },
        text = {
            androidx.compose.material3.Text(
                "Bring! lädt die Zutaten selbst von der Original-Webseite. Diese Seite enthält das Rezept " +
                    "aber nicht im dafür nötigen Standardformat.\n\n" +
                    "Du kannst es trotzdem versuchen – oder die Zutatenliste als Text teilen " +
                    "(z. B. an Bring!, falls es im Teilen-Menü erscheint).",
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                onDismiss()
                shareIngredientsText(ctx, recipe)
            }) { androidx.compose.material3.Text("Als Text teilen") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = {
                onDismiss()
                if (sendToBring(ctx, recipe)) onSent()
            }) { androidx.compose.material3.Text("Trotzdem versuchen") }
        },
    )
}
