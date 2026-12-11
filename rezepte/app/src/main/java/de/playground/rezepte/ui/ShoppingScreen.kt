package de.playground.rezepte.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.playground.rezepte.data.groupShopping
import de.playground.rezepte.model.Category
import de.playground.rezepte.model.ShoppingItem

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ShoppingScreen(vm: RecipeViewModel) {
    var menuOpen by remember { mutableStateOf(false) }
    var editItem by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val pdf = rememberPdfActions(vm, PdfDoc.Shopping, "Einkaufsliste")
    val items = vm.shopping
    val done = items.count { it.checked }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Einkaufsliste")
                        if (items.isNotEmpty()) {
                            Text(
                                "$done von ${items.size} erledigt",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }, enabled = !vm.busy) {
                        if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.MoreVert, "Mehr")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("An Bring! senden") }, enabled = done < items.size, onClick = {
                            menuOpen = false
                            vm.sendShoppingToBring()
                        })
                        DropdownMenuItem(text = { Text("Als PDF teilen") }, enabled = items.isNotEmpty(), onClick = {
                            menuOpen = false
                            pdf.share()
                        })
                        DropdownMenuItem(text = { Text("Als PDF speichern …") }, enabled = items.isNotEmpty(), onClick = {
                            menuOpen = false
                            pdf.save()
                        })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Erledigte entfernen") }, enabled = done > 0, onClick = {
                            menuOpen = false
                            vm.removeChecked()
                        })
                        DropdownMenuItem(text = { Text("Liste leeren") }, enabled = items.isNotEmpty(), onClick = {
                            menuOpen = false
                            confirmClear = true
                        })
                        vm.bringEmail?.let { mail ->
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Von Bring! abmelden")
                                        Text(mail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = { menuOpen = false; vm.bringLogout() },
                            )
                        }
                    }
                },
            )
        },
    ) { pad ->
        if (items.isEmpty()) {
            EmptyShopping(vm, Modifier.padding(pad))
            return@Scaffold
        }
        val pastels = LocalPastels.current
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            groupShopping(items).forEach { (cat, list) ->
                item(key = "c-$cat") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = pastels.of(cat), contentColor = pastels.onTint),
                    ) {
                        Row(
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(categoryEmoji(cat), style = MaterialTheme.typography.titleLarge)
                            Text(
                                cat.label,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(start = 10.dp).weight(1f),
                            )
                            Text(
                                "${list.count { !it.checked }}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), RoundedCornerShape(50))
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        }
                        Column(Modifier.padding(bottom = 6.dp)) {
                            list.forEach { item ->
                                ShoppingRow(
                                    item,
                                    onToggle = { vm.toggleItem(item.id) },
                                    onLongPress = { editItem = item.id },
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Tipp: Lange drücken, um die Kategorie zu ändern oder einen Eintrag zu löschen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    editItem?.let { id ->
        val item = items.firstOrNull { it.id == id }
        if (item == null) {
            editItem = null
        } else {
            EditItemDialog(
                item,
                onCategory = { vm.setCategory(id, it); editItem = null },
                onDelete = { vm.removeItem(id); editItem = null },
                onDismiss = { editItem = null },
            )
        }
    }

    BringDialogs(vm)

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Liste leeren?") },
            text = { Text("Alle Einträge der Einkaufsliste werden gelöscht.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearShopping() }) { Text("Leeren") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShoppingRow(item: ShoppingItem, onToggle: () -> Unit, onLongPress: () -> Unit) {
    val onTint = LocalPastels.current.onTint
    val muted = onTint.copy(alpha = 0.6f)
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = onToggle, onLongClick = onLongPress)
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                uncheckedColor = onTint.copy(alpha = 0.55f),
            ),
        )
        Text(
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                        color = if (item.checked) onTint.copy(alpha = 0.45f) else onTint,
                    ),
                ) { append(item.text) }
                item.recipeTitle?.let {
                    append("   ")
                    withStyle(SpanStyle(fontSize = 12.sp, color = muted)) { append(it) }
                }
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}

fun categoryEmoji(c: Category) = when (c) {
    Category.PRODUCE -> "🥕"
    Category.MEAT -> "🥩"
    Category.DAIRY -> "🧀"
    Category.OTHER -> "🧂"
}

@Composable
private fun EditItemDialog(
    item: ShoppingItem,
    onCategory: (Category) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.text) },
        text = {
            Column {
                Text("Kategorie", style = MaterialTheme.typography.labelLarge)
                Category.entries.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = c == item.category, onClick = { onCategory(c) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = c == item.category, onClick = { onCategory(c) })
                        Text("${categoryEmoji(c)}  ${c.label}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = onDelete) { Text("Löschen") } },
    )
}

@Composable
private fun EmptyShopping(vm: RecipeViewModel, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🛒", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(16.dp))
        Text("Die Einkaufsliste ist leer", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Erstelle sie aus dem Wochenplan – oder öffne ein Rezept und wähle im Teilen-Menü " +
                "„Auf die Einkaufsliste“.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!vm.weekPlan.isEmpty) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = { vm.shoppingFromWeek(replace = true) }) { Text("Aus Wochenplan erstellen") }
        }
    }
}
