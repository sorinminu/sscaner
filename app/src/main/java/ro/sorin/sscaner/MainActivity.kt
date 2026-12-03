package ro.sorin.sscaner

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Card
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val scanner: GmsDocumentScanner by lazy {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
    }

    private val rootDir: File by lazy { DocumentStore.root(this) }

    // Starea ecranului: folderul curent, lista din el și ce se adaugă la scanare.
    private var currentFolder by mutableStateOf<File?>(null)
    private var items by mutableStateOf<List<StoreItem>>(emptyList())

    // Folderul în care ajunge scanarea în curs, fixat la pornirea scanerului.
    private var scanFolder: File? = null
    private var scanAppendTarget: StoreItem.Document? = null

    private val scanLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult

        val pdfUri = GmsDocumentScanningResult
            .fromActivityResultIntent(result.data)
            ?.pdf
            ?.uri
        if (pdfUri == null) {
            toast("Scanerul nu a returnat niciun document")
            return@registerForActivityResult
        }

        val append = scanAppendTarget
        val ok = if (append != null) {
            DocumentStore.appendPages(this, append, pdfUri)
        } else {
            val folder = scanFolder ?: rootDir
            DocumentStore.importFromUri(this, pdfUri, folder) != null
        }
        toast(if (ok) "Document salvat" else "Nu am putut salva documentul")
        reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        currentFolder = rootDir
        reload()

        setContent {
            SscanerApp(
                folder = currentFolder ?: rootDir,
                rootDir = rootDir,
                list = items,
                onOpenFolder = { folder -> navigate(folder) },
                onGoUp = ::goUp,
                onScan = ::startScan,
                onCreateFolder = ::createFolder,
                onShare = ::shareDoc,
                onAddPages = ::startAddPages,
                onDelete = ::deleteItem,
            )
        }
    }

    private fun reload() {
        val folder = currentFolder ?: rootDir
        items = DocumentStore.list(folder)
    }

    private fun navigate(folder: File) {
        currentFolder = folder
        reload()
    }

    private fun goUp() {
        val parent = currentFolder?.parentFile
        if (parent != null && currentFolder != rootDir) navigate(parent)
    }

    private fun startScan() {
        scanFolder = currentFolder ?: rootDir
        scanAppendTarget = null
        launchScanner()
    }

    private fun startAddPages(doc: StoreItem.Document) {
        scanFolder = currentFolder ?: rootDir
        scanAppendTarget = doc
        launchScanner()
    }

    private fun launchScanner() {
        scanner.getStartScanIntent(this)
            .addOnSuccessListener { intentSender ->
                scanLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { e ->
                toast("Scanerul nu a pornit: ${e.message}")
            }
    }

    private fun createFolder(name: String): Boolean {
        val parent = currentFolder ?: rootDir
        val created = DocumentStore.createFolder(parent, name) != null
        if (created) reload() else toast("Nu am putut crea folderul (nume gol sau deja existent)")
        return created
    }

    private fun shareDoc(doc: StoreItem.Document) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", doc.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Trimite documentul"))
    }

    private fun deleteItem(item: StoreItem) {
        if (DocumentStore.delete(item)) reload() else toast("Nu am putut șterge")
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SscanerApp(
    folder: File,
    rootDir: File,
    list: List<StoreItem>,
    onOpenFolder: (File) -> Unit,
    onGoUp: () -> Unit,
    onScan: () -> Unit,
    onCreateFolder: (String) -> Boolean,
    onShare: (StoreItem.Document) -> Unit,
    onAddPages: (StoreItem.Document) -> Unit,
    onDelete: (StoreItem) -> Unit,
) {
    val isRoot = folder == rootDir
    var showNewFolder by remember { mutableStateOf(false) }

    BackHandler(enabled = !isRoot) { onGoUp() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isRoot) "SSCANER" else folder.name) },
                navigationIcon = {
                    if (!isRoot) {
                        TextButton(onClick = onGoUp) { Text("Înapoi") }
                    }
                },
                actions = {
                    TextButton(onClick = { showNewFolder = true }) { Text("Folder nou") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onScan) {
                Text("Scanează")
            }
        },
    ) { padding ->
        if (list.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Nimic încă aici", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Apasă Scanează ca să adaugi un document, sau creează un folder nou.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.file.absolutePath }) { item ->
                    when (item) {
                        is StoreItem.Folder -> FolderCard(
                            folder = item,
                            onOpen = { onOpenFolder(item.file) },
                            onDelete = { onDelete(item) },
                        )
                        is StoreItem.Document -> DocCard(
                            doc = item,
                            onShare = { onShare(item) },
                            onAddPages = { onAddPages(item) },
                            onDelete = { onDelete(item) },
                        )
                    }
                }
            }
        }
    }

    if (showNewFolder) {
        NewFolderDialog(
            onDismiss = { showNewFolder = false },
            onCreate = { name ->
                if (onCreateFolder(name)) showNewFolder = false
            },
        )
    }
}

@Composable
private fun NewFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Folder nou") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Nume folder") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }) { Text("Creează") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
        },
    )
}

@Composable
private fun FolderCard(
    folder: StoreItem.Folder,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("📁 ${folder.name}", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDelete) { Text("Șterge") }
                TextButton(onClick = onOpen) { Text("Deschide") }
            }
        }
    }
}

@Composable
private fun DocCard(
    doc: StoreItem.Document,
    onShare: () -> Unit,
    onAddPages: () -> Unit,
    onDelete: () -> Unit,
) {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale("ro"))
        .format(Date(doc.modifiedAt))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(doc.name, style = MaterialTheme.typography.titleMedium)
            Text(date, style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDelete) { Text("Șterge") }
                TextButton(onClick = onAddPages) { Text("Adaugă pagini") }
                TextButton(onClick = onShare) { Text("Partajează") }
            }
        }
    }
}
