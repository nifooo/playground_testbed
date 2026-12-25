package app.paperlessviewer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.paperlessviewer.data.ApiException
import app.paperlessviewer.data.Document
import app.paperlessviewer.data.Lookups
import app.paperlessviewer.data.PaperlessApi
import app.paperlessviewer.data.Session
import app.paperlessviewer.data.userMessage
import coil.ImageLoader
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentListScreen(
    api: PaperlessApi,
    session: Session,
    imageLoader: ImageLoader,
    onOpenDocument: (Int) -> Unit,
    onLogout: () -> Unit,
) {
    val vm: DocumentListViewModel = viewModel { DocumentListViewModel(api) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    var menuOpen by remember { mutableStateOf(false) }

    val error = vm.error
    LaunchedEffect(error) {
        if (error is ApiException && error.isAuthError) onLogout()
    }

    // Loads the next page when the user nears the end of the list.
    LaunchedEffect(listState, vm) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 5
        }.collect { nearEnd -> if (nearEnd && vm.canLoadMore) vm.loadMore() }
    }
    // Back to the top whenever the search or a filter changes.
    LaunchedEffect(vm.filter) { listState.scrollToItem(0) }

    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    title = { Text("Dokumente") },
                    actions = {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Menü")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(session.username.ifBlank { "Angemeldet mit Token" })
                                        Text(
                                            session.baseUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {},
                                enabled = false,
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Abmelden") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                                onClick = {
                                    menuOpen = false
                                    onLogout()
                                },
                            )
                        }
                    },
                )
                OutlinedTextField(
                    value = vm.filter.query,
                    onValueChange = vm::setQuery,
                    placeholder = { Text("Volltextsuche") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (vm.filter.query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Suche leeren")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
                FilterRow(vm)
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = vm::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                vm.documents.isEmpty() && vm.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                vm.documents.isEmpty() && error != null -> ErrorBox(error.userMessage(), vm::retry)
                vm.documents.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(
                        if (vm.filter.query.isNotBlank() || vm.filter.isActive) "Keine Treffer" else "Keine Dokumente",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Text(
                            "${vm.totalCount} Dokument" + if (vm.totalCount == 1) "" else "e",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                    items(vm.documents, key = { it.id }) { doc ->
                        DocumentRow(doc, vm.lookups, api, imageLoader) { onOpenDocument(doc.id) }
                    }
                    if (vm.loading || error != null) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                                if (error != null) {
                                    OutlinedButton(onClick = vm::retry) { Text("Erneut versuchen") }
                                } else {
                                    CircularProgressIndicator(Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRow(vm: DocumentListViewModel) {
    val f = vm.filter
    val l = vm.lookups
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterDropdown(
            label = "Korrespondent",
            selected = f.correspondentId?.let { l.correspondents[it]?.name ?: "#$it" },
            options = l.correspondents.values.map { it.id to it.name },
            onSelect = { vm.applyFilter(f.copy(correspondentId = it)) },
        )
        FilterDropdown(
            label = "Dokumenttyp",
            selected = f.documentTypeId?.let { l.documentTypes[it]?.name ?: "#$it" },
            options = l.documentTypes.values.map { it.id to it.name },
            onSelect = { vm.applyFilter(f.copy(documentTypeId = it)) },
        )
        FilterDropdown(
            label = "Tag",
            selected = f.tagId?.let { l.tags[it]?.name ?: "#$it" },
            options = l.tags.values.map { it.id to it.name },
            onSelect = { vm.applyFilter(f.copy(tagId = it)) },
        )
    }
}

@Composable
private fun FilterDropdown(
    label: String,
    selected: String?,
    options: List<Pair<Int, String>>,
    onSelect: (Int?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { if (selected != null) onSelect(null) else open = true },
            label = { Text(selected ?: label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(
                    if (selected != null) Icons.Filled.Close else Icons.Filled.ArrowDropDown,
                    contentDescription = if (selected != null) "Filter entfernen" else null,
                    modifier = Modifier.size(18.dp),
                )
            },
            enabled = selected != null || options.isNotEmpty(),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.sortedBy { it.second.lowercase() }.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    open = false
                    onSelect(id)
                })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentRow(
    doc: Document,
    lookups: Lookups,
    api: PaperlessApi,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp)) {
            AsyncImage(
                model = api.thumbnailUrl(doc.id),
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(86.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    doc.title.ifBlank { "(ohne Titel)" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    formatDate(doc.created).ifBlank { null },
                    doc.correspondent?.let { lookups.correspondents[it]?.name },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                doc.documentType?.let { lookups.documentTypes[it] }?.let {
                    Text(it.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                val tags = doc.tags.mapNotNull { lookups.tags[it] }.take(5)
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tags.forEach { TagChip(it) }
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onRetry) { Text("Erneut versuchen") }
    }
}
