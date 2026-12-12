package de.playground.rezepte.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(vm: RecipeViewModel) {
    val clipboard = LocalClipboardManager.current
    val loading = vm.importState is ImportState.Loading
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (vm.urlInput.isEmpty()) runCatching { focus.requestFocus() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rezept holen") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Adresse der Rezeptseite", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = vm.urlInput,
                onValueChange = { vm.urlInput = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("https://…") },
                singleLine = true,
                enabled = !loading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { vm.startImport() }),
                trailingIcon = {
                    if (vm.urlInput.isNotEmpty() && !loading) IconButton(onClick = { vm.urlInput = "" }) {
                        Icon(Icons.Default.Clear, "Leeren")
                    }
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { clipboard.getText()?.text?.let { vm.urlInput = it.trim() } },
                    enabled = !loading,
                ) { Text("Einfügen") }
                Button(
                    onClick = { vm.startImport() },
                    enabled = !loading && vm.urlInput.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text("Rezept holen") }
            }

            when (val st = vm.importState) {
                ImportState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.padding(start = 12.dp))
                    Text("Rezept wird geladen …")
                }
                is ImportState.Error -> Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(st.message, color = MaterialTheme.colorScheme.onErrorContainer)
                        if (st.canUseBrowser) {
                            Text(
                                "Im eingebauten Browser lässt sich die Seite oft trotzdem laden – " +
                                    "dort dann auf „Rezept übernehmen“ tippen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            Button(onClick = { vm.openImportInBrowser() }, modifier = Modifier.padding(top = 12.dp)) {
                                Text("Im Browser öffnen")
                            }
                        }
                    }
                }
                ImportState.Idle -> {}
            }

            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Text(
                    "💡 Noch schneller: Im Browser auf der Rezeptseite „Teilen“ antippen und „Rezepte“ wählen.",
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}
