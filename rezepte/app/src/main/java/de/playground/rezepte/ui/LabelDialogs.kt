package de.playground.rezepte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Labels eines Rezepts an-/abhaken und neue anlegen. */
@Composable
fun LabelPickerDialog(vm: RecipeViewModel, recipeId: String, onDismiss: () -> Unit) {
    val recipe = vm.recipe(recipeId) ?: return
    var newLabel by rememberSaveable { mutableStateOf("") }
    fun add() {
        vm.addLabel(recipeId, newLabel)
        newLabel = ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Labels") },
        text = {
            Column {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (vm.allLabels.isEmpty()) {
                        Text(
                            "Noch keine Labels – leg unten eins an, z. B. „Vegetarisch“, „Schnell“ oder „Für Gäste“.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    vm.allLabels.forEach { label ->
                        val on = label in recipe.labels
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.setLabel(recipeId, label, !on) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = { vm.setLabel(recipeId, label, it) })
                            Text(label)
                        }
                    }
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it.take(30) },
                        label = { Text("Neues Label") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { add() }, enabled = newLabel.isNotBlank()) {
                        Icon(Icons.Default.Add, contentDescription = "Label hinzufügen")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

/** Alle Labels umbenennen oder löschen. */
@Composable
fun ManageLabelsDialog(vm: RecipeViewModel, onDismiss: () -> Unit) {
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var newName by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Labels verwalten") },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                if (vm.allLabels.isEmpty()) {
                    Text(
                        "Noch keine Labels. Vergeben kannst du sie im Rezept über ⋮ → Labels …",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                vm.allLabels.forEach { label ->
                    val count = vm.recipes.count { label in it.labels }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (count == 1) "1 Rezept" else "$count Rezepte",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { renaming = label; newName = label }) {
                            Icon(Icons.Default.Edit, contentDescription = "Umbenennen")
                        }
                        IconButton(onClick = { deleting = label }) {
                            Icon(Icons.Default.Delete, contentDescription = "Löschen")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )

    renaming?.let { old ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Label umbenennen") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(30) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.renameLabel(old, newName); renaming = null }, enabled = newName.isNotBlank()) {
                    Text("Speichern")
                }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Abbrechen") } },
        )
    }

    deleting?.let { label ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Label „$label“ löschen?") },
            text = { Text("Das Label wird von allen Rezepten entfernt. Die Rezepte selbst bleiben erhalten.") },
            confirmButton = { TextButton(onClick = { vm.deleteLabel(label); deleting = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Abbrechen") } },
        )
    }
}
