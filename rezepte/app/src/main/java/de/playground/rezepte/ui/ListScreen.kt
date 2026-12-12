package de.playground.rezepte.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.playground.rezepte.model.Recipe
import androidx.compose.material3.TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(vm: RecipeViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var manageLabels by rememberSaveable { mutableStateOf(false) }
    val backup = rememberBackupActions(vm)
    val all = vm.recipes
    val labels = vm.allLabels
    val shown = vm.sorted(
        vm.filteredByLabels(
            if (query.isBlank()) all else all.filter { r ->
                r.title.contains(query, true) || r.labels.any { it.contains(query, true) } ||
                    r.ingredients.any { s -> s.items.any { it.contains(query, true) } }
            },
        ),
    )
    val groups = if (vm.sortOrder == SortOrder.LABEL) vm.groupedByLabel(shown) else null

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Meine Rezepte") },
                actions = {
                    IconButton(onClick = { menuOpen = true }, enabled = !vm.busy) {
                        if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.MoreVert, "Mehr")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Labels verwalten …") },
                            onClick = { menuOpen = false; manageLabels = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Daten exportieren …") },
                            onClick = { menuOpen = false; backup.export() },
                        )
                        DropdownMenuItem(
                            text = { Text("Daten importieren …") },
                            onClick = { menuOpen = false; backup.import() },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = { vm.navigate(Screen.Import) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Rezept holen") },
            )
        },
    ) { pad ->
        if (all.isEmpty()) {
            EmptyState(Modifier.padding(pad), onImport = backup.import)
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Suchen (Name oder Zutat)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Suche löschen")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                // Sortierung: Neueste · Älteste · A–Z · Z–A
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SortOrder.entries.forEach { o ->
                        FilterChip(
                            selected = vm.sortOrder == o,
                            onClick = { vm.changeSort(o) },
                            label = { Text(o.label) },
                            leadingIcon = if (vm.sortOrder == o) {
                                { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }
            if (labels.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    // Label-Filter: angetippte Labels blenden alle anderen Rezepte aus
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("🏷", fontSize = 18.sp)
                        labels.forEachIndexed { i, l ->
                            val on = l in vm.labelFilter
                            FilterChip(
                                selected = on,
                                onClick = { vm.toggleLabelFilter(l) },
                                label = { Text(l) },
                                leadingIcon = if (on) {
                                    { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = LocalPastels.current.tint(l.hashCode()).copy(alpha = 0.45f),
                                    labelColor = LocalPastels.current.onTint,
                                    selectedContainerColor = LocalPastels.current.tint(l.hashCode()),
                                    selectedLabelColor = LocalPastels.current.onTint,
                                    selectedLeadingIconColor = LocalPastels.current.onTint,
                                ),
                                border = null,
                            )
                        }
                        if (vm.labelFilter.any { it in labels }) {
                            TextButton(onClick = { vm.clearLabelFilter() }) { Text("Alle zeigen") }
                        }
                    }
                }
            }
            if (groups != null) {
                groups.forEach { (label, list) ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h-$label") {
                        Text(
                            label ?: "Ohne Label",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                        )
                    }
                    items(list, key = { "$label/${it.id}" }) { r -> RecipeCard(r) { vm.navigate(Screen.Detail(r.id)) } }
                }
            } else {
                items(shown, key = { it.id }) { r -> RecipeCard(r) { vm.navigate(Screen.Detail(r.id)) } }
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (vm.labelFilter.any { it in labels }) "Keine Rezepte mit diesen Labels." else "Nichts gefunden.",
                        Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
    if (manageLabels) ManageLabelsDialog(vm) { manageLabels = false }
}

@Composable
private fun RecipeCard(r: Recipe, onClick: () -> Unit) {
    val tint = LocalPastels.current.tint(r.id.hashCode())
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().padding(6.dp).aspectRatio(4f / 3f)
                .clip(MaterialTheme.shapes.medium).background(tint),
            contentAlignment = Alignment.Center,
        ) {
            if (r.hasImage()) RecipeImage(r, Modifier.fillMaxSize())
            else Text("🍲", fontSize = 48.sp)
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                r.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (r.labels.isNotEmpty()) {
                Text(
                    r.labels.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val meta = listOfNotNull(r.totalTime ?: r.cookTime, hostOf(r.sourceUrl)).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier, onImport: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(28.dp),
        ) { Text("👩‍🍳", fontSize = 56.sp) }
        Spacer(Modifier.height(24.dp))
        Text("Noch keine Rezepte", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tippe auf „Rezept holen“ und füge die Adresse einer Rezeptseite ein – " +
                "oder teile eine Seite direkt aus dem Browser mit dieser App.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onImport) { Text("Sicherung importieren") }
    }
}

fun hostOf(url: String): String? = try {
    java.net.URI(url).host?.removePrefix("www.")
} catch (e: Exception) {
    null
}
