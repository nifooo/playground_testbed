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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.core.content.FileProvider
import de.playground.rezepte.data.RecipeStore
import de.playground.rezepte.model.Recipe

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(vm: RecipeViewModel, recipeId: String) {
    val recipe = vm.recipe(recipeId) ?: return
    val ctx = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    vm.message?.let { msg ->
        LaunchedEffect(msg) {
            snackbar.showSnackbar(msg)
            vm.message = null
        }
    }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.savePdf(recipeId, uri)
    }
    // Abgehakte Zutaten (nur solange das Rezept offen ist)
    var checked by rememberSaveable(recipeId) { mutableStateOf(setOf<String>()) }

    // Beim Kochen soll der Bildschirm nicht ausgehen.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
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
                            else Icon(Icons.Default.Share, "Teilen & Exportieren")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Als PDF teilen") },
                                onClick = {
                                    menuOpen = false
                                    vm.createPdf(recipeId) { f ->
                                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
                                            .putExtra(Intent.EXTRA_STREAM, uri)
                                            .putExtra(Intent.EXTRA_SUBJECT, recipe.title)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        ctx.startActivity(Intent.createChooser(send, "PDF teilen"))
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Als PDF speichern …") },
                                onClick = {
                                    menuOpen = false
                                    savePdf.launch(RecipeStore.pdfFileName(recipe))
                                },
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
                        Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(20.dp)),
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
                        chips.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
                    }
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
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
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
                                            color = if (done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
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
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            recipe.notes.forEach { note ->
                                Row {
                                    Text("💡", modifier = Modifier.width(28.dp))
                                    Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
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
