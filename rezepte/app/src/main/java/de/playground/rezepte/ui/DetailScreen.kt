package de.playground.rezepte.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.remember
import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.WEEKDAYS

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(vm: RecipeViewModel, recipeId: String) {
    val recipe = vm.recipe(recipeId) ?: return
    val ctx = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var planDialog by rememberSaveable { mutableStateOf(false) }
    var labelDialog by rememberSaveable { mutableStateOf(false) }
    var bringAsk by rememberSaveable { mutableStateOf(false) }
    val pdf = rememberPdfActions(vm, PdfDoc.OfRecipe(recipeId), recipe.title)
    // Abgehakte Zutaten (nur solange das Rezept offen ist)
    var checked by rememberSaveable(recipeId) { mutableStateOf(setOf<String>()) }

    // Beim Kochen soll der Bildschirm nicht ausgehen.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipe.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                },
                actions = {
                    IconButton(onClick = { vm.navigate(Screen.PickImage(recipeId)) }) { Icon(Icons.Default.Edit, "Bild ändern") }
                    Box {
                        IconButton(onClick = { menuOpen = true }, enabled = !vm.busy) {
                            if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.MoreVert, "Mehr")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Zum Wochenplan …") },
                                onClick = { menuOpen = false; planDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Labels …") },
                                onClick = { menuOpen = false; labelDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("In Bring! öffnen") },
                                onClick = {
                                    menuOpen = false
                                    if (!recipe.likelyStructured) bringAsk = true
                                    else if (!sendToBring(ctx, recipe)) vm.message = "Kein Browser zum Öffnen gefunden."
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Auf die Einkaufsliste") },
                                enabled = recipe.ingredients.isNotEmpty(),
                                onClick = { menuOpen = false; vm.addRecipeToShopping(recipeId) },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Als PDF teilen") },
                                onClick = { menuOpen = false; pdf.share() },
                            )
                            DropdownMenuItem(
                                text = { Text("Als PDF speichern …") },
                                onClick = { menuOpen = false; pdf.save() },
                            )
                            DropdownMenuItem(
                                text = { Text("Als Text teilen") },
                                onClick = {
                                    menuOpen = false
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_SUBJECT, recipe.title)
                                        .putExtra(Intent.EXTRA_TEXT, recipe.asText())
                                    ctx.startActivity(Intent.createChooser(send, "Rezept teilen"))
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Löschen") },
                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                onClick = { menuOpen = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            // ---------------- Bild
            item {
                if (recipe.hasImage()) {
                    RecipeImage(
                        recipe,
                        Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(28.dp)),
                    )
                } else {
                    Box(
                        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable { vm.navigate(Screen.PickImage(recipeId)) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Bild hinzufügen", color = MaterialTheme.colorScheme.onSecondaryContainer) }
                }
                Spacer(Modifier.height(16.dp))
                Text(recipe.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                val chips = listOfNotNull(
                    recipe.servings?.let { "🍽 $it" },
                    recipe.prepTime?.let { "Vorbereitung $it" },
                    recipe.cookTime?.let { "Kochen/Backen $it" },
                    recipe.totalTime?.let { "⏱ Gesamt $it" },
                )
                if (chips.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        val pastels = LocalPastels.current
                        chips.forEachIndexed { i, c ->
                            AssistChip(
                                onClick = {},
                                label = { Text(c) },
                                border = null,
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = pastels.tint(i + 2),
                                    labelColor = pastels.onTint,
                                ),
                            )
                        }
                    }
                }
                // Labels (antippen = bearbeiten)
                FlowRow(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    recipe.labels.forEach { l ->
                        AssistChip(
                            onClick = { labelDialog = true },
                            label = { Text("🏷 $l") },
                            border = null,
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = LocalPastels.current.tint(l.hashCode()),
                                labelColor = LocalPastels.current.onTint,
                            ),
                        )
                    }
                    if (recipe.labels.isEmpty()) {
                        Text(
                            "🏷 Label vergeben",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { labelDialog = true }.padding(vertical = 4.dp),
                        )
                    }
                }
                val planned = vm.daysOf(recipeId)
                if (planned.isNotEmpty()) {
                    Text(
                        "📅 Geplant: " + planned.sorted().joinToString(", ") { WEEKDAYS[it] },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp).clickable { planDialog = true },
                    )
                }
                recipe.description?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            // ---------------- Zutaten
            if (recipe.ingredients.isNotEmpty()) {
                item { SectionHeader("Zutaten") }
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = LocalPastels.current.produce),
                    ) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            recipe.ingredients.forEachIndexed { si, section ->
                                section.title?.let { SubHeader(it, Modifier.padding(horizontal = 16.dp)) }
                                section.items.forEachIndexed { ii, ing ->
                                    val key = "$si/$ii"
                                    val done = key in checked
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { checked = if (done) checked - key else checked + key }
                                            .padding(horizontal = 16.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(if (done) "✓" else "•", color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(20.dp))
                                        Text(
                                            ing,
                                            style = MaterialTheme.typography.bodyLarge,
                                            textDecoration = if (done) TextDecoration.LineThrough else null,
                                            color = LocalPastels.current.onTint.copy(alpha = if (done) 0.45f else 1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ---------------- Zubereitung
            if (recipe.steps.isNotEmpty()) {
                item { SectionHeader("Zubereitung") }
                var n = 0
                recipe.steps.forEach { section ->
                    section.title?.let { t -> item { SubHeader(t) } }
                    section.items.forEach { step ->
                        val number = ++n
                        item { StepRow(number, step) }
                    }
                }
            }

            // ---------------- Hinweise
            if (recipe.notes.isNotEmpty()) {
                item {
                    SectionHeader("Gut zu wissen")
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = LocalPastels.current.butter),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            recipe.notes.forEach { note ->
                                Row {
                                    Text("💡", modifier = Modifier.width(28.dp))
                                    Text(note, style = MaterialTheme.typography.bodyMedium, color = LocalPastels.current.onTint)
                                }
                            }
                        }
                    }
                }
            }

            // ---------------- Quelle
            item {
                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                TextButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(recipe.sourceUrl))) }
                }) { Text("Quelle: ${hostOf(recipe.sourceUrl) ?: recipe.sourceUrl} öffnen") }
            }
        }
    }

    if (bringAsk) BringFallbackDialog(
        recipe,
        onSent = {},
        onAddToShopping = { vm.addRecipeToShopping(recipeId) },
        onDismiss = { bringAsk = false },
    )

    if (labelDialog) LabelPickerDialog(vm, recipeId) { labelDialog = false }

    if (planDialog) {
        val planned = vm.daysOf(recipeId)
        AlertDialog(
            onDismissRequest = { planDialog = false },
            title = { Text("Zum Wochenplan") },
            text = {
                Column {
                    Text(
                        "An welchen Tagen soll es „${recipe.title}“ geben? (Ein Gericht pro Tag)",
                        Modifier.padding(bottom = 8.dp),
                    )
                    WEEKDAYS.forEachIndexed { i, day ->
                        val on = i in planned
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (on) vm.removeFromDay(i, recipeId) else vm.addToDay(i, recipeId)
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = {
                                if (on) vm.removeFromDay(i, recipeId) else vm.addToDay(i, recipeId)
                            })
                            Column {
                                Text(day)
                                // Ein Gericht pro Tag: zeigen, was beim Ankreuzen ersetzt würde
                                val other = vm.weekPlan.days[i].firstOrNull()?.takeIf { it != recipeId }?.let { vm.recipe(it) }
                                if (other != null) {
                                    Text(
                                        "ersetzt: ${other.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { planDialog = false }) { Text("Fertig") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Rezept löschen?") },
            text = { Text("„${recipe.title}“ wird endgültig gelöscht.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(recipeId) }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
    )
}

@Composable
private fun SubHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun StepRow(number: Int, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$number",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Ganzes Rezept als Text – zum Teilen per Messenger oder Mail. */
fun Recipe.asText(): String = buildString {
    appendLine(title)
    servings?.let { appendLine(it) }
    appendLine()
    if (ingredients.isNotEmpty()) {
        appendLine("ZUTATEN")
        ingredients.forEach { s ->
            s.title?.let { appendLine(it) }
            s.items.forEach { appendLine("• $it") }
        }
        appendLine()
    }
    if (steps.isNotEmpty()) {
        appendLine("ZUBEREITUNG")
        var n = 0
        steps.forEach { s ->
            s.title?.let { appendLine(it) }
            s.items.forEach { appendLine("${++n}. $it") }
        }
        appendLine()
    }
    if (notes.isNotEmpty()) {
        appendLine("GUT ZU WISSEN")
        notes.forEach { appendLine("💡 $it") }
        appendLine()
    }
    append("Quelle: $sourceUrl")
}
