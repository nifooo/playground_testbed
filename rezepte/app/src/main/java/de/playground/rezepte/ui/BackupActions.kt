package de.playground.rezepte.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** Export / Import der Daten als ZIP – Launcher müssen außerhalb von Menüs erzeugt werden. */
class BackupActions(val export: () -> Unit, val import: () -> Unit)

@Composable
fun rememberBackupActions(vm: RecipeViewModel): BackupActions {
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(uri)
    }
    return BackupActions(
        export = { exporter.launch(vm.backupFileName()) },
        import = { importer.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
    )
}

/** Nachfrage nach dem Einlesen einer Sicherung: ersetzen oder ergänzen? */
@Composable
fun ImportDialog(vm: RecipeViewModel) {
    val d = vm.pendingImport ?: return
    val date = if (d.createdAt > 0) {
        java.text.SimpleDateFormat("dd.MM.yyyy, HH:mm", java.util.Locale.GERMANY).format(java.util.Date(d.createdAt))
    } else null
    val planned = d.weekPlan.days.sumOf { it.size }
    AlertDialog(
        onDismissRequest = { vm.dismissBackupImport() },
        title = { Text("Sicherung importieren") },
        text = {
            Column {
                Text(
                    buildString {
                        date?.let { append("Sicherung vom $it\n\n") }
                        append("• ${d.recipes.size} Rezepte\n")
                        append("• $planned Gerichte im Wochenplan\n")
                        append("• ${d.shopping.size} Einträge auf der Einkaufsliste\n\n")
                        append("„Ersetzen“ überschreibt deine aktuellen Daten. „Ergänzen“ fügt neue Rezepte hinzu ")
                        append("und behält deine vorhandenen.")
                    },
                )
            }
        },
        confirmButton = { TextButton(onClick = { vm.applyImport(replace = true) }) { Text("Ersetzen") } },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.dismissBackupImport() }) { Text("Abbrechen") }
                TextButton(onClick = { vm.applyImport(replace = false) }) { Text("Ergänzen") }
            }
        },
    )
}
