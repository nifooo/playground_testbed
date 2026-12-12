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

/**
 * Hinweis, wenn die Rezeptseite kein Standardformat hat: Bring! liest die Seite selbst und
 * scheitert dann meist. Text nimmt Bring! nicht an (getestet) – daher als Alternative die
 * App-eigene Einkaufsliste.
 */
@androidx.compose.runtime.Composable
fun BringFallbackDialog(
    recipe: Recipe,
    onSent: () -> Unit,
    onAddToShopping: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text("Bring! kann dieses Rezept vermutlich nicht lesen") },
        text = {
            androidx.compose.material3.Text(
                "Bring! lädt die Zutaten selbst von der Original-Webseite. Diese Seite enthält das Rezept " +
                    "aber nicht im dafür nötigen Standardformat.\n\n" +
                    "Du kannst es trotzdem versuchen oder die Zutaten auf die Einkaufsliste dieser App setzen " +
                    "– von dort schickt sie „⋮ → An Bring! senden“ direkt in deine Bring!-Liste.",
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                onDismiss()
                onAddToShopping()
            }) { androidx.compose.material3.Text("Auf App-Einkaufsliste") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = {
                onDismiss()
                if (sendToBring(ctx, recipe)) onSent()
            }) { androidx.compose.material3.Text("Trotzdem versuchen") }
        },
    )
}
