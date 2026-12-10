package de.playground.rezepte.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Mindestgröße (Pixel), damit ein Bild als Rezeptbild angeboten wird – filtert Icons & Co. */
private const val MIN_SIZE_PX = 120

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagePickerScreen(vm: RecipeViewModel, recipeId: String?) {
    val recipe = if (recipeId == null) vm.draft else vm.recipe(recipeId)
    if (recipe == null) {
        // z. B. nach Neustart der App ist der Entwurf weg – aber nicht während der Übergangsanimation zurückspringen
        LaunchedEffect(Unit) { if (vm.screen == Screen.PickImage(recipeId)) vm.back() }
        return
    }
    val candidates = vm.candidatesFor(recipeId)
    val hidden = remember(recipe.sourceUrl) { mutableStateListOf<String>() }
    var selected by rememberSaveable { mutableStateOf(vm.selectedImageFor(recipeId) ?: candidates.firstOrNull()) }
    val visible = candidates.filterNot { it in hidden }
    val effectiveSelection = selected?.takeIf { it in visible }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.chooseOwnImage(recipeId, uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bild auswählen") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                },
                actions = {
                    TextButton(onClick = { vm.chooseWebImage(recipeId, null) }, enabled = !vm.busy) { Text("Ohne Bild") }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !vm.busy,
                    ) { Text("Eigenes Foto") }
                    Button(
                        onClick = { vm.chooseWebImage(recipeId, effectiveSelection) },
                        enabled = !vm.busy && effectiveSelection != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (vm.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text(if (recipeId == null) "Übernehmen & speichern" else "Übernehmen")
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Text(
                recipe.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                if (visible.isEmpty()) "Auf der Seite wurden keine passenden Bilder gefunden. " +
                    "Du kannst ein eigenes Foto wählen oder ohne Bild speichern."
                else "Tippe auf das Bild, das ins Rezept soll.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(visible, key = { it }) { url ->
                    val isSel = url == effectiveSelection
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                width = if (isSel) 4.dp else 0.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { selected = url },
                    ) {
                        WebImage(
                            url = url,
                            referer = recipe.sourceUrl,
                            modifier = Modifier.fillMaxSize(),
                            onSuccess = { st ->
                                val d = st.result.drawable
                                if (d.intrinsicWidth in 1 until MIN_SIZE_PX || d.intrinsicHeight in 1 until MIN_SIZE_PX) hidden.add(url)
                            },
                            onError = { hidden.add(url) },
                        )
                        if (isSel) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Check, "Ausgewählt", tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }
            if (visible.isEmpty()) {
                Text("🖼️", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.displayMedium)
            }
        }
    }
}
