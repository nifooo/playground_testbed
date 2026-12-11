package de.playground.rezepte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Dialoge für "Einkaufsliste an Bring! senden" (Login, Listenauswahl). */
@Composable
fun BringDialogs(vm: RecipeViewModel) {
    when (val step = vm.bringStep) {
        is BringStep.Login -> BringLoginDialog(vm, step)
        is BringStep.ChooseList -> AlertDialog(
            onDismissRequest = { vm.dismissBring() },
            title = { Text("An welche Bring!-Liste?") },
            text = {
                Column {
                    step.lists.forEach { l ->
                        Text(
                            l.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { vm.chooseBringList(l) }.padding(vertical = 12.dp),
                        )
                        HorizontalDivider()
                    }
                    Text(
                        "Die Auswahl wird gemerkt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { vm.dismissBring() }) { Text("Abbrechen") } },
        )
        null -> {}
    }
}

@Composable
private fun BringLoginDialog(vm: RecipeViewModel, step: BringStep.Login) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // bewusst nicht in rememberSaveable
    AlertDialog(
        onDismissRequest = { if (!step.working) vm.dismissBring() },
        title = { Text("Bei Bring! anmelden") },
        text = {
            Column {
                Text(
                    "Mit deinem Bring!-Konto (E-Mail und Passwort wie in der Bring!-App). Das Login wird nur " +
                        "auf diesem Handy verschlüsselt gespeichert und ist nicht Teil der Daten-Sicherung.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("E-Mail") },
                    singleLine = true,
                    enabled = !step.working,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Passwort") },
                    singleLine = true,
                    enabled = !step.working,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                step.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                Text(
                    "Hinweis: Das nutzt eine inoffizielle Bring!-Schnittstelle. Bring! kann sie jederzeit ändern – " +
                        "dann funktioniert das Senden nicht mehr.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.bringLogin(email, password) },
                enabled = !step.working && email.contains('@') && password.isNotEmpty(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (step.working) CircularProgressIndicator(Modifier.size(16.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                    Text("Anmelden & senden")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.dismissBring() }, enabled = !step.working) { Text("Abbrechen") }
        },
    )
}
