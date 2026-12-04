package ro.sorin.sscaner

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    lateinit var store: DocumentStore
        private set

    /** Folderul afișat acum. */
    var folder by mutableStateOf<File?>(null)
        private set

    /** Documentul deschis în editorul de pagini, sau null dacă e afișată lista. */
    var preview by mutableStateOf<StoreItem.Document?>(null)

    /** Se incrementează la fiecare schimbare, ca să reîmprospăteze UI-ul. */
    var version by mutableStateOf(0)
        private set

    private val scanner: GmsDocumentScanner by lazy {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
    }

    private var scanFolder: File? = null
    private var scanTarget: StoreItem.Document? = null

    private val scanLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult

        val uri = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf?.uri
        if (uri == null) {
            toast("Scanerul nu a returnat niciun document")
            return@registerForActivityResult
        }

        val target = scanTarget
        val doc = if (target != null) {
            target.takeIf { store.appendPages(it, uri) }
        } else {
            store.importFromUri(uri, scanFolder ?: store.root)
        }
        toast(if (doc != null) "Document salvat" else "Nu am putut salva documentul")
        refresh()
        doc?.let { reindex(it) }
    }

    private val backupPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val ok = store.importBackup(uri)
            withContext(Dispatchers.Main) {
                toast(if (ok) "Backup restaurat" else "Backupul nu a putut fi restaurat")
                refresh()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        store = DocumentStore(this)
        folder = store.root
        setContent {
            SscanerTheme {
                AppRoot(activity = this)
            }
        }
    }

    // --- Navigare ---

    fun openFolder(target: File) {
        folder = target
    }

    fun goUp() {
        val current = folder ?: return
        if (current != store.root) folder = current.parentFile
    }

    fun refresh() {
        version++
    }

    // --- Scanare ---

    fun startScan() {
        scanFolder = folder ?: store.root
        scanTarget = null
        launchScanner()
    }

    fun startAddPages(doc: StoreItem.Document) {
        scanFolder = folder ?: store.root
        scanTarget = doc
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

    // --- Operații pe elemente ---

    fun createFolder(name: String): Boolean {
        val created = store.createFolder(folder ?: store.root, name) != null
        if (created) refresh() else toast("Nu am putut crea folderul (nume gol sau deja existent)")
        return created
    }

    fun renameItem(item: StoreItem, name: String): Boolean {
        val ok = store.rename(item, name)
        if (ok) refresh() else toast("Nu am putut redenumi (nume gol sau deja existent)")
        return ok
    }

    fun moveItems(items: List<StoreItem>, target: File) {
        val moved = items.count { store.move(it, target) }
        toast(if (moved == items.size) "Mutat" else "Mutat $moved din ${items.size}")
        refresh()
    }

    fun deleteItems(items: List<StoreItem>) {
        val deleted = items.count { store.delete(it) }
        toast(if (deleted == items.size) "Șters" else "Șters $deleted din ${items.size}")
        refresh()
    }

    fun shareDoc(doc: StoreItem.Document) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", doc.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Trimite documentul"))
    }

    // --- Editarea paginilor ---

    /** Rulează o operație pe PDF în fundal, apoi reîmprospătează și reindexează textul. */
    fun runPageEdit(doc: StoreItem.Document, block: () -> Boolean) {
        lifecycleScope.launch(Dispatchers.IO) {
            val ok = block()
            withContext(Dispatchers.Main) {
                if (!ok) toast("Operația nu a reușit")
                refresh()
            }
            if (ok) reindexInternal(doc)
        }
    }

    /** Reindexează textul tuturor documentelor, util pentru cele scanate înainte de OCR. */
    fun reindexAll() {
        toast("Reindexez documentele…")
        lifecycleScope.launch(Dispatchers.IO) {
            val docs = store.allDocuments()
            docs.forEach { reindexInternal(it) }
            withContext(Dispatchers.Main) {
                toast("Gata: ${docs.size} documente indexate")
                refresh()
            }
        }
    }

    /** După scanare: indexează textul și, dacă numele e automat, îl înlocuiește cu unul din OCR. */
    private fun reindex(doc: StoreItem.Document) {
        lifecycleScope.launch(Dispatchers.IO) {
            val text = reindexInternal(doc)
            if (doc.name.startsWith("Scan_")) autoRename(doc, text)
        }
    }

    private fun reindexInternal(doc: StoreItem.Document): String {
        val text = runCatching { PdfOps.ocr(doc.file) }.getOrDefault("")
        store.setOcrText(doc, text)
        return text
    }

    private suspend fun autoRename(doc: StoreItem.Document, text: String) {
        val suggested = DocumentNamer.suggest(text) ?: return
        // Dacă numele există deja în folder, adaugă un număr la sfârșit
        val renamed = (0..20).any { attempt ->
            val candidate = if (attempt == 0) suggested else "$suggested ($attempt)"
            store.rename(doc, candidate)
        }
        if (renamed) withContext(Dispatchers.Main) { refresh() }
    }

    // --- Backup ---

    fun exportBackup() {
        lifecycleScope.launch(Dispatchers.IO) {
            val out = File(cacheDir, "sscaner_backup.zip")
            val ok = store.exportBackup(out)
            withContext(Dispatchers.Main) {
                if (!ok) {
                    toast("Backupul nu a putut fi creat")
                    return@withContext
                }
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", out)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(send, "Salvează backupul"))
            }
        }
    }

    fun exportWord(doc: StoreItem.Document) {
        toast("Creez documentul Word…")
        lifecycleScope.launch(Dispatchers.IO) {
            val out = File(cacheDir, "${doc.name}.docx")
            val ok = DocxExport.export(doc.file, out)
            withContext(Dispatchers.Main) {
                if (!ok) {
                    toast("Exportul Word nu a reușit")
                    return@withContext
                }
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", out)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(send, "Salvează ca Word"))
            }
        }
    }

    fun pickBackup() {
        backupPicker.launch(arrayOf("application/zip", "application/octet-stream"))
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
