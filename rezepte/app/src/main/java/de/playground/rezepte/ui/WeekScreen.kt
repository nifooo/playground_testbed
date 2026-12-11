package de.playground.rezepte.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import de.playground.rezepte.model.WEEKDAYS
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(vm: RecipeViewModel) {
    var menuOpen by remember { mutableStateOf(false) }
    var addToDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var askShopping by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var bringDialog by rememberSaveable { mutableStateOf(false) }
    val pdf = rememberPdfActions(vm, PdfDoc.Week, "Wochenplan")
    val plan = vm.weekPlan
    // Calendar: Sonntag = 1 … Samstag = 7  →  Montag = 0 … Sonntag = 6
    val today = remember { (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7 }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Wochenplan") },
                actions = {
                    IconButton(
                        onClick = { if (vm.shopping.isEmpty()) vm.shoppingFromWeek(replace = true) else askShopping = true },
                        enabled = !plan.isEmpty,
                    ) { Icon(Icons.Default.ShoppingCart, "Einkaufsliste erstellen") }
                    IconButton(onClick = { menuOpen = true }, enabled = !vm.busy) {
                        if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.MoreVert, "Mehr")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Einkaufsliste erstellen") }, enabled = !plan.isEmpty, onClick = {
                            menuOpen = false
                            if (vm.shopping.isEmpty()) vm.shoppingFromWeek(replace = true) else askShopping = true
                        })
                        DropdownMenuItem(text = { Text("An Bring! senden …") }, enabled = !plan.isEmpty, onClick = {
                            menuOpen = false
                            bringDialog = true
                        })
                        DropdownMenuItem(text = { Text("Als PDF teilen") }, onClick = { menuOpen = false; pdf.share() })
                        DropdownMenuItem(text = { Text("Als PDF speichern …") }, onClick = { menuOpen = false; pdf.save() })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Woche leeren") }, enabled = !plan.isEmpty, onClick = {
                            menuOpen = false
                            confirmClear = true
                        })
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(7) { day ->
                val isToday = day == today
                val pastels = LocalPastels.current
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = pastels.tint(day), contentColor = pastels.onTint),
                    border = if (isToday) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    // Ein Gericht pro Tag: rechts immer genau ein Knopf – "+" (leer) oder "×" (geplant).
                    val r = plan.days[day].firstOrNull()?.let { vm.recipe(it) }
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (r != null) Modifier.clickable { vm.navigate(Screen.Detail(r.id)) } else Modifier)
                            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(WEEKDAYS[day], style = MaterialTheme.typography.titleLarge)
                                if (isToday) {
                                    Text(
                                        "heute",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(start = 10.dp)
                                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (r != null) {
                                Text(
                                    "🍽  " + r.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            } else {
                                Text(
                                    "Noch nichts geplant",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = pastels.onTint.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                        if (r != null) {
                            IconButton(onClick = { vm.removeFromDay(day, r.id) }) {
                                Icon(Icons.Default.Close, "Entfernen", tint = pastels.onTint.copy(alpha = 0.6f))
                            }
                        } else {
                            IconButton(onClick = { addToDay = day }) { Icon(Icons.Default.Add, "Gericht hinzufügen") }
                        }
                    }
                }
            }
        }
    }

    addToDay?.let { day ->
        RecipePickerDialog(
            vm = vm,
            title = "Gericht für ${WEEKDAYS[day]}",
            exclude = plan.days[day].toSet(),
            onPick = { vm.addToDay(day, it); addToDay = null },
            onDismiss = { addToDay = null },
        )
    }

    if (askShopping) {
        AlertDialog(
            onDismissRequest = { askShopping = false },
            title = { Text("Einkaufsliste erstellen") },
            text = { Text("Auf der Einkaufsliste stehen schon Einträge. Sollen sie ersetzt oder ergänzt werden?") },
            confirmButton = {
                TextButton(onClick = { askShopping = false; vm.shoppingFromWeek(replace = true) }) { Text("Ersetzen") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { askShopping = false }) { Text("Abbrechen") }
                    TextButton(onClick = { askShopping = false; vm.shoppingFromWeek(replace = false) }) { Text("Ergänzen") }
                }
            },
        )
    }

    if (bringDialog) BringDialog(vm) { bringDialog = false }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Woche leeren?") },
            text = { Text("Alle geplanten Gerichte werden aus dem Wochenplan entfernt (die Rezepte bleiben erhalten).") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearWeek() }) { Text("Leeren") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }
}

/** Auswahl eines gespeicherten Rezepts (mit Suche). */
@Composable
fun RecipePickerDialog(
    vm: RecipeViewModel,
    title: String,
    exclude: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val list = vm.recipes.filter { it.id !in exclude && (query.isBlank() || it.title.contains(query, true)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (vm.recipes.isEmpty()) {
                    Text("Du hast noch keine Rezepte gespeichert. Hole zuerst ein Rezept über den Reiter „Rezepte“.")
                    return@Column
                }
                if (vm.recipes.size > 6) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Suchen") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(list, key = { it.id }) { r ->
                        Text(
                            r.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(r.id) }.padding(vertical = 12.dp),
                        )
                        HorizontalDivider()
                    }
                    if (list.isEmpty()) item { Text("Nichts gefunden.", Modifier.padding(vertical = 12.dp)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/**
 * Wochenplan an Bring!: Bring! importiert ein Rezept pro Aufruf – daher ein Knopf je Gericht.
 * Schon gesendete Gerichte bekommen ein Häkchen.
 */
@Composable
private fun BringDialog(vm: RecipeViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var sent by rememberSaveable { mutableStateOf(listOf<String>()) }
    var askFor by rememberSaveable { mutableStateOf<String?>(null) }
    val dishes = vm.weekPlan.days.mapIndexedNotNull { i, ids ->
        ids.firstOrNull()?.let { vm.recipe(it) }?.let { WEEKDAYS[i] to it }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("An Bring! senden") },
        text = {
            Column {
                Text(
                    "Tippe auf ein Gericht: Bring! öffnet sich mit dem Rezept und du übernimmst die Zutaten " +
                        "auf deine Liste. Danach zurück in diese App und das nächste Gericht.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(dishes) { (day, r) ->
                        val done = r.id in sent
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (!r.likelyStructured) askFor = r.id
                                else if (sendToBring(ctx, r)) sent = sent + r.id
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(day, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(r.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (!r.likelyStructured) {
                                    Text(
                                        "⚠ Seite ohne Standardformat – Bring! kann sie evtl. nicht lesen",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                if (done) "✓ gesendet" else "Senden",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (done) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
    askFor?.let { id ->
        vm.recipe(id)?.let { r ->
            BringFallbackDialog(
                r,
                onSent = { sent = sent + id },
                onAddToShopping = { vm.addRecipeToShopping(id) },
                onDismiss = { askFor = null },
            )
        }
    }
}
