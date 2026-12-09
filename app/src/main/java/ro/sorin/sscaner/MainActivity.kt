package ro.sorin.sscaner

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import android.Manifest
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : FragmentActivity() {

    companion object {
        /** Acțiunea scurtăturii „Scanează” de pe ecranul principal. */
        const val ACTION_SCAN = "ro.sorin.sscaner.ACTION_SCAN"
    }

    lateinit var store: DocumentStore
        private set

    private lateinit var prefs: SharedPreferences

    /** Folderul afișat acum. */
    var folder by mutableStateOf<File?>(null)
        private set

    /** Documentul deschis în editorul de pagini, sau null dacă e afișată lista. */
    var preview by mutableStateOf<StoreItem.Document?>(null)

    /** Documentul pentru care se cere parola la partajare; dialogul e afișat din AppRoot. */
    var securePending by mutableStateOf<StoreItem.Document?>(null)

    /** Documentul al cărui termen de expirare se editează; dialogul e afișat din AppRoot. */
    var expiryPending by mutableStateOf<StoreItem.Document?>(null)

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    /** Se incrementează la fiecare schimbare, ca să reîmprospăteze UI-ul. */
    var version by mutableStateOf(0)
        private set

    /** Câte documente sunt în curs de recunoaștere a textului. */
    var ocrRunning by mutableStateOf(0)
        private set

    var sortMode by mutableStateOf(SortMode.DATE)
        private set
    var gridView by mutableStateOf(false)
        private set
    var autoRenameEnabled by mutableStateOf(true)
        private set
    var themeMode by mutableStateOf("system")
        private set
    var accentIndex by mutableStateOf(DEFAULT_ACCENT)
        private set
    /** Căutările salvate ca foldere inteligente, păstrate în preferințe. */
    val smartFolders = mutableStateListOf<String>()
    var lockEnabled by mutableStateOf(false)
        private set
    var unlocked by mutableStateOf(true)
        private set
    var showSettings by mutableStateOf(false)
    var showGuide by mutableStateOf(false)

    // Când deschidem alte aplicații (scanner, partajare), nu blocăm la întoarcere.
    private var skipLockOnce = false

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
    /** 0 = scanare obișnuită, 1 = așteptăm fața cardului, 2 = așteptăm spatele. */
    private var idPhase = 0
    private var idFront: File? = null

    private val scanLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            idPhase = 0
            return@registerForActivityResult
        }

        val uri = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf?.uri
        if (uri == null) {
            idPhase = 0
            toast(getString(R.string.scanner_no_doc))
            return@registerForActivityResult
        }

        if (idPhase == 1) {
            val front = File(cacheDir, "id_front.pdf")
            if (!copyUri(uri, front)) {
                idPhase = 0
                toast(getString(R.string.err_read_front))
                return@registerForActivityResult
            }
            idFront = front
            idPhase = 2
            toast(getString(R.string.scan_back_prompt))
            launchScanner()
            return@registerForActivityResult
        }
        if (idPhase == 2) {
            idPhase = 0
            val front = idFront
            val back = File(cacheDir, "id_back.pdf")
            if (front == null || !copyUri(uri, back)) {
                toast(getString(R.string.err_read_back))
                return@registerForActivityResult
            }
            val folderForCard = scanFolder ?: store.root
            lifecycleScope.launch(Dispatchers.IO) {
                val dst = store.uniqueDocFile(folderForCard, getString(R.string.id_file_name))
                val ok = PdfOps.idCardSheet(front, back, dst)
                withContext(Dispatchers.Main) {
                    refresh()
                    toast(if (ok) getString(R.string.id_saved) else getString(R.string.err_save_id))
                }
                if (ok) ocrDoc(StoreItem.Document(dst))
            }
            return@registerForActivityResult
        }

        val target = scanTarget
        val doc = if (target != null) {
            target.takeIf { store.appendPages(it, uri) }
        } else {
            store.importFromUri(uri, scanFolder ?: store.root)
        }
        toast(if (doc != null) getString(R.string.doc_saved) else getString(R.string.err_save_doc))
        refresh()
        if (target == null && doc != null) postScanPending = doc else doc?.let { onScanned(it) }
    }

    private val pdfPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val target = folder ?: store.root
        lifecycleScope.launch(Dispatchers.IO) {
            val doc = store.importFromUri(uri, target)
            if (doc != null) ocrDoc(doc)
            withContext(Dispatchers.Main) {
                toast(if (doc != null) getString(R.string.doc_saved) else getString(R.string.err_save_doc))
                refresh()
            }
        }
    }

    var backupDialog by mutableStateOf<BackupDialog?>(null)
        private set

    private val backupPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val src = File(cacheDir, "restore_src.bin")
            val copied = runCatching {
                contentResolver.openInputStream(uri)?.use { i -> src.outputStream().use { i.copyTo(it) } } != null
            }.getOrDefault(false)
            if (!copied) {
                withContext(Dispatchers.Main) { toast(getString(R.string.backup_fail_restore)) }
                return@launch
            }
            if (store.isEncryptedBackup(src)) {
                withContext(Dispatchers.Main) { backupDialog = BackupDialog.Restore(src) }
            } else {
                val ok = store.importZip(src)
                src.delete()
                withContext(Dispatchers.Main) {
                    toast(if (ok) getString(R.string.backup_restored) else getString(R.string.backup_fail_restore))
                    refresh()
                }
            }
        }
    }

    // --- Backup ---

    /** Cere parola înainte de export; backup-ul nu se face niciodată necriptat. */
    fun exportBackup() {
        backupDialog = BackupDialog.Export
    }

    fun closeBackupDialog() {
        (backupDialog as? BackupDialog.Restore)?.file?.delete()
        backupDialog = null
    }

    fun confirmBackupDialog(password: String) {
        val state = backupDialog ?: return
        backupDialog = null
        when (state) {
            is BackupDialog.Export -> lifecycleScope.launch(Dispatchers.IO) {
                val out = File(cacheDir, "sscaner_backup.sscbak")
                val ok = store.exportBackup(out, password.toCharArray())
                withContext(Dispatchers.Main) {
                    if (!ok) {
                        toast(getString(R.string.backup_fail_create))
                        return@withContext
                    }
                    val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", out)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    externalLaunch { startActivity(Intent.createChooser(send, getString(R.string.save_backup))) }
                }
            }
            is BackupDialog.Restore -> lifecycleScope.launch(Dispatchers.IO) {
                val plain = File(cacheDir, "restore_plain.zip")
                val ok = store.decryptBackup(state.file, plain, password.toCharArray()) && store.importZip(plain)
                plain.delete()
                state.file.delete()
                withContext(Dispatchers.Main) {
                    toast(if (ok) getString(R.string.backup_restored) else getString(R.string.backup_wrong_password))
                    refresh()
                }
            }
        }
    }

    fun pickPdf() {
        externalLaunch { pdfPicker.launch(arrayOf("application/pdf")) }
    }

    fun pickBackup() {
        externalLaunch { backupPicker.launch(arrayOf("application/zip", "application/octet-stream")) }
    }

    // --- Word ---

    fun exportWord(doc: StoreItem.Document) {
        toast(getString(R.string.creating_word))
        lifecycleScope.launch(Dispatchers.IO) {
            val out = File(cacheDir, "${doc.name}.docx")
            val ok = DocxExport.export(doc.file, out)
            withContext(Dispatchers.Main) {
                if (!ok) {
                    toast(getString(R.string.word_fail))
                    return@withContext
                }
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", out)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                externalLaunch { startActivity(Intent.createChooser(send, getString(R.string.save_as_word))) }
            }
        }
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}

/** Dialogul de parolă pentru backup: la export, sau la restaurarea unui backup criptat. */
sealed class BackupDialog {
    object Export : BackupDialog()
    class Restore(val file: File) : BackupDialog()
}
