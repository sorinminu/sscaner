package ro.sorin.sscaner

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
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

    // Lista afișată în UI; se reîncarcă după scanare sau ștergere.
    private var docs by mutableStateOf<List<ScannedDoc>>(emptyList())

    private val scanLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pdfUri = GmsDocumentScanningResult
                .fromActivityResultIntent(result.data)
                ?.pdf
                ?.uri
            if (pdfUri != null && DocumentStore.importFromUri(this, pdfUri) != null) {
                reload()
            } else {
                Toast.makeText(this, "Nu am putut salva documentul", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reload()
        setContent {
            SscanerApp(
                docs = docs,
                onScan = ::startScan,
                onShare = ::shareDoc,
                onDelete = ::deleteDoc,
            )
        }
    }

    private fun reload() {
        docs = DocumentStore.list(this)
    }

    private fun startScan() {
        scanner.getStartScanIntent(this)
            .addOnSuccessListener { intentSender ->
                scanLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Scanerul nu a pornit: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun shareDoc(doc: ScannedDoc) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", doc.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Trimite documentul"))
    }

    private fun deleteDoc(doc: ScannedDoc) {
        if (DocumentStore.delete(doc)) reload()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SscanerApp(
    docs: List<ScannedDoc>,
    onScan: () -> Unit,
    onShare: (ScannedDoc) -> Unit,
    onDelete: (ScannedDoc) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("SSCANER") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScan,
            ) {
                Text("Scanează")
            }
        },
    ) { padding ->
        if (docs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Niciun document încă", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Apasă Scanează ca să adaugi primul document.",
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
                items(docs, key = { it.file.name }) { doc ->
                    DocCard(
                        doc = doc,
                        onShare = { onShare(doc) },
                        onDelete = { onDelete(doc) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DocCard(
    doc: ScannedDoc,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale("ro"))
        .format(Date(doc.createdAt))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(doc.displayName, style = MaterialTheme.typography.titleMedium)
            Text(date, style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDelete) { Text("Șterge") }
                TextButton(onClick = onShare) { Text("Partajează") }
            }
        }
    }
}
