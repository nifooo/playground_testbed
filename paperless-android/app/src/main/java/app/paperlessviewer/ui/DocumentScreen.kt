package app.paperlessviewer.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import app.paperlessviewer.data.ApiException
import app.paperlessviewer.data.Document
import app.paperlessviewer.data.Lookups
import app.paperlessviewer.data.PaperlessApi
import app.paperlessviewer.data.userMessage
import coil.ImageLoader
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScreen(
    api: PaperlessApi,
    documentId: Int,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onAuthError: () -> Unit,
) {
    val context = LocalContext.current
    val vm: DocumentViewModel = viewModel {
        DocumentViewModel(api, documentId, context.applicationContext.cacheDir)
    }
    val doc = vm.document
    val preview = vm.preview
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(vm.documentError) {
        val e = vm.documentError
        if (e is ApiException && e.isAuthError) onAuthError()
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(doc?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                        }
                    },
                    actions = {
                        val ready = preview as? Preview.Ready
                        IconButton(onClick = { ready?.let { openExternally(context, it) } }, enabled = ready != null) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Öffnen mit …")
                        }
                        IconButton(onClick = { ready?.let { share(context, it) } }, enabled = ready != null) {
                            Icon(Icons.Filled.Share, contentDescription = "Teilen")
                        }
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Mehr")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Im Browser öffnen") },
                                leadingIcon = { Icon(Icons.Filled.Public, null) },
                                onClick = {
                                    menuOpen = false
                                    startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse(api.webUrl(documentId))))
                                },
                            )
                        }
                    },
                )
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Dokument") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Details") })
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val docError = vm.documentError
            when {
                docError != null -> ErrorBox(docError.userMessage(), vm::load)
                tab == 0 -> PreviewPane(preview, imageLoader, onRetry = vm::load)
                doc == null -> Centered { CircularProgressIndicator() }
                else -> DetailsPane(doc, vm.lookups)
            }
        }
    }
}

@Composable
private fun PreviewPane(preview: Preview, imageLoader: ImageLoader, onRetry: () -> Unit) {
    val context = LocalContext.current
    when (preview) {
        Preview.Loading -> Centered {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Dokument wird geladen …", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is Preview.Failed -> ErrorBox(preview.error.userMessage(), onRetry)
        is Preview.Ready -> when {
            preview.isPdf -> PdfViewer(preview.file) {
                CannotShow("Das PDF kann hier nicht angezeigt werden (evtl. verschlüsselt).") {
                    openExternally(context, preview)
                }
            }
            preview.isImage -> {
                val zoom = remember(preview.file) { ZoomState() }
                AsyncImage(
                    model = preview.file,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pinchZoom(zoom, panVertically = true),
                )
            }
            else -> CannotShow("Dieser Dateityp (${preview.mimeType}) kann nicht direkt angezeigt werden.") {
                openExternally(context, preview)
            }
        }
    }
}

@Composable
private fun CannotShow(message: String, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onOpen) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null)
            Spacer(Modifier.width(8.dp))
            Text("Mit anderer App öffnen")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsPane(doc: Document, lookups: Lookups) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SelectionContainer {
            Text(doc.title, style = MaterialTheme.typography.titleLarge)
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Ausgestellt", formatDate(doc.created))
                Field("Hinzugefügt", formatDate(doc.added))
                Field("Korrespondent", doc.correspondent?.let { lookups.correspondents[it]?.name ?: "#$it" })
                Field("Dokumenttyp", doc.documentType?.let { lookups.documentTypes[it]?.name ?: "#$it" })
                Field("ASN", doc.archiveSerialNumber?.toString())
                Field("Seiten", doc.pageCount?.toString())
                Field("Originaldatei", doc.originalFileName)
                val tags = doc.tags.mapNotNull { lookups.tags[it] }
                if (tags.isNotEmpty()) {
                    Text("Tags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tags.forEach { TagChip(it) }
                    }
                }
            }
        }
        if (doc.notes.isNotEmpty()) {
            Text("Notizen", style = MaterialTheme.typography.titleMedium)
            doc.notes.forEach { note ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(formatDate(note.created), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SelectionContainer { Text(note.note) }
                    }
                }
            }
        }
        if (!doc.content.isNullOrBlank()) {
            Text("Inhalt (OCR)", style = MaterialTheme.typography.titleMedium)
            HorizontalDivider()
            SelectionContainer {
                Text(doc.content, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp),
        )
        SelectionContainer {
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

private fun contentUri(context: Context, preview: Preview.Ready): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.files", preview.file)

private fun openExternally(context: Context, preview: Preview.Ready) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(contentUri(context, preview), preview.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startSafely(context, Intent.createChooser(intent, "Öffnen mit"))
}

private fun share(context: Context, preview: Preview.Ready) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType(preview.mimeType)
        .putExtra(Intent.EXTRA_STREAM, contentUri(context, preview))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startSafely(context, Intent.createChooser(intent, "Teilen"))
}

private fun startSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Keine passende App gefunden", Toast.LENGTH_SHORT).show()
    }
}
