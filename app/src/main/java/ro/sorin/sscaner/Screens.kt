package ro.sorin.sscaner

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppRoot(activity: MainActivity) {
    val doc = activity.preview
    if (doc != null) {
        PageEditorScreen(activity, doc)
    } else {
        BrowserScreen(activity)
    }
}

// ---------------------------------------------------------------------------
// Ecranul principal: navigare, căutare, selecție, dialoguri
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun BrowserScreen(activity: MainActivity) {
    val store = activity.store
    val current = activity.folder ?: store.root
    val version = activity.version
    val isRoot = current == store.root

    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var menuOpen by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<StoreItem?>(null) }
    var deleting by remember { mutableStateOf<List<StoreItem>>(emptyList()) }
    var moving by remember { mutableStateOf<List<StoreItem>>(emptyList()) }

    val items = remember(current, version) { store.list(current) }
    val results = remember(query, version) { store.search(query) }
    val selectedItems = items.filter { it.file.absolutePath in selected }

    BackHandler(enabled = selected.isNotEmpty() || searching || !isRoot) {
        when {
            selected.isNotEmpty() -> selected = emptySet()
            searching -> {
                searching = false
                query = ""
            }
            else -> activity.goUp()
        }
    }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) {
                TopAppBar(
                    title = { Text("${selected.size} selectate") },
                    navigationIcon = {
                        TextButton(onClick = { selected = emptySet() }) { Text("Anulează") }
                    },
                    actions = {
                        if (selectedItems.size == 1) {
                            TextButton(onClick = { renaming = selectedItems.first() }) { Text("Redenumește") }
                        }
                        TextButton(onClick = { moving = selectedItems }) { Text("Mută") }
                        TextButton(onClick = { deleting = selectedItems }) { Text("Șterge") }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(if (isRoot) "SSCANER" else current.name) },
                    navigationIcon = {
                        if (!isRoot) {
                            TextButton(onClick = { activity.goUp() }) { Text("Înapoi") }
                        }
                    },
                    actions = {
                        TextButton(onClick = {
                            searching = !searching
                            query = ""
                        }) { Text(if (searching) "Închide" else "Caută") }
                        if (!searching) {
                            TextButton(onClick = { showNewFolder = true }) { Text("Folder nou") }
                            TextButton(onClick = { menuOpen = true }) { Text("Mai mult") }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Exportă backup") },
                                    onClick = {
                                        menuOpen = false
                                        activity.exportBackup()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Reindexează textul (OCR)") },
                                    onClick = {
                                        menuOpen = false
                                        activity.reindexAll()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Restaurează backup") },
                                    onClick = {
                                        menuOpen = false
                                        activity.pickBackup()
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (selected.isEmpty() && !searching) {
                ExtendedFloatingActionButton(
                    onClick = { activity.startScan() },
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                ) {
                    Text("Scanează", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Caută după nume sau text") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }

            val list: List<StoreItem> = if (searching) results else items
            if (list.isEmpty()) {
                EmptyState(searching = searching, hasQuery = query.isNotBlank())
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(list, key = { it.file.absolutePath }) { item ->
                        val isSelected = item.file.absolutePath in selected
                        val subtitle = if (searching) {
                            store.rel(item.file).substringBeforeLast('/', "")
                        } else null
                        ItemCard(
                            activity = activity,
                            item = item,
                            subtitle = subtitle,
                            selected = isSelected,
                            onClick = {
                                when {
                                    selected.isNotEmpty() -> {
                                        selected = if (isSelected) {
                                            selected - item.file.absolutePath
                                        } else {
                                            selected + item.file.absolutePath
                                        }
                                    }
                                    item is StoreItem.Folder -> activity.openFolder(item.file)
                                    item is StoreItem.Document -> activity.preview = item
                                }
                            },
                            onLongClick = {
                                selected = selected + item.file.absolutePath
                            },
                        )
                    }
                }
            }
        }
    }

    if (showNewFolder) {
        NameDialog(
            title = "Folder nou",
            initial = "",
            confirmLabel = "Creează",
            onDismiss = { showNewFolder = false },
            onConfirm = { name ->
                if (activity.createFolder(name)) showNewFolder = false
            },
        )
    }

    renaming?.let { item ->
        NameDialog(
            title = "Redenumește",
            initial = item.name,
            confirmLabel = "Salvează",
            onDismiss = { renaming = null },
            onConfirm = { name ->
                if (activity.renameItem(item, name)) {
                    renaming = null
                    selected = emptySet()
                }
            },
        )
    }

    if (deleting.isNotEmpty()) {
        ConfirmDialog(
            title = "Ștergi ${deleting.size} element(e)?",
            text = "Documentele și folderele selectate vor fi șterse definitiv.",
            confirmLabel = "Șterge",
            onDismiss = { deleting = emptyList() },
            onConfirm = {
                activity.deleteItems(deleting)
                deleting = emptyList()
                selected = emptySet()
            },
        )
    }

    if (moving.isNotEmpty()) {
        MoveDialog(
            store = store,
            moving = moving,
            onDismiss = { moving = emptyList() },
            onPick = { target ->
                activity.moveItems(moving, target)
                moving = emptyList()
                selected = emptySet()
            },
        )
    }
}

@Composable
private fun EmptyState(searching: Boolean, hasQuery: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            searching && hasQuery -> Text("Niciun rezultat", style = MaterialTheme.typography.titleMedium)
            searching -> Text("Scrie ceva ca să cauți", style = MaterialTheme.typography.titleMedium)
            else -> {
                Text("Nimic încă aici", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Apasă Scanează ca să adaugi un document, sau creează un folder nou.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemCard(
    activity: MainActivity,
    item: StoreItem,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val version = activity.version
    val cardColors = if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.cardColors()
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = cardColors,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (item) {
                is StoreItem.Folder -> {
                    Text("FOLDER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall)
                    }
                }
                is StoreItem.Document -> {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    DocInfo(item, version)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!selected) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { activity.startAddPages(item) }) { Text("Adaugă pagini") }
                            TextButton(onClick = { activity.shareDoc(item) }) { Text("Partajează") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocInfo(doc: StoreItem.Document, version: Int) {
    val pages by produceState<Int?>(null, doc.file.absolutePath, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.pageCount(doc.file) }.getOrNull()
        }
    }
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale("ro"))
        .format(Date(doc.modifiedAt))
    val pageText = pages?.let { "$it pagini · " }.orEmpty()
    Text("$pageText$date", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Nume") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
        },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
        },
    )
}

@Composable
private fun MoveDialog(
    store: DocumentStore,
    moving: List<StoreItem>,
    onDismiss: () -> Unit,
    onPick: (File) -> Unit,
) {
    // Folderele în care nu putem muta: cele selectate și descendenții lor
    val blocked = moving
        .filterIsInstance<StoreItem.Folder>()
        .map { it.file.canonicalPath }
    val targets = listOf(store.root) + store.allFolders()
    val valid = targets.filter { target ->
        val path = target.canonicalPath
        blocked.none { path == it || path.startsWith(it + File.separator) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mută în") },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(valid, key = { it.absolutePath }) { target ->
                    val label = if (target == store.root) "Rădăcină" else store.rel(target)
                    TextButton(onClick = { onPick(target) }) { Text(label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
        },
    )
}

// ---------------------------------------------------------------------------
// Editorul de pagini: previzualizare, ordine, rotire, ștergere
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageEditorScreen(activity: MainActivity, doc: StoreItem.Document) {
    val version = activity.version
    val count by produceState(0, doc.file.absolutePath, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.pageCount(doc.file) }.getOrDefault(0)
        }
    }

    BackHandler { activity.preview = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(doc.name) },
                navigationIcon = {
                    TextButton(onClick = { activity.preview = null }) { Text("Înapoi") }
                },
                actions = {
                    TextButton(onClick = { activity.exportWord(doc) }) { Text("Word") }
                    TextButton(onClick = { activity.shareDoc(doc) }) { Text("Partajează") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(count) { index ->
                PageRow(activity, doc, index, count)
            }
        }
    }
}

@Composable
private fun PageRow(activity: MainActivity, doc: StoreItem.Document, index: Int, count: Int) {
    val version = activity.version
    val bitmap by produceState<Bitmap?>(null, doc.file.absolutePath, index, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.renderPage(doc.file, index, 480) }.getOrNull()
        }
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "Pagina ${index + 1} din $count",
                style = MaterialTheme.typography.titleSmall,
            )
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Pagina ${index + 1}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TextButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.movePage(doc.file, index, index - 1) } },
                    enabled = index > 0,
                ) { Text("Sus") }
                TextButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.movePage(doc.file, index, index + 1) } },
                    enabled = index < count - 1,
                ) { Text("Jos") }
                TextButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.rotatePage(doc.file, index) } },
                ) { Text("Rotește") }
                TextButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.deletePage(doc.file, index) } },
                    enabled = count > 1,
                ) { Text("Șterge") }
            }
        }
    }
}
