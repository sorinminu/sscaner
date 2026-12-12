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

        /**
         * Cât poate sta utilizatorul în altă aplicație deschisă din SSCANER (partajare, vizualizator PDF,
         * browser) fără să i se ceară din nou amprenta. Peste acest timp aplicația se blochează,
         * altfel ar rămâne deblocată dacă de acolo se trece direct în altă parte.
         */
        private const val EXTERNAL_GRACE_MS = 2 * 60 * 1000L

        /** Copiile temporare (partajări, Word, backup) mai vechi de atât sunt șterse din cache. */
        private const val CACHE_MAX_AGE_MS = 60 * 60 * 1000L

        private const val STATE_SCAN_FOLDER = "scan_folder"
        private const val STATE_SCAN_TARGET = "scan_target"
        private const val STATE_ID_PHASE = "id_phase"
        private const val STATE_ID_FRONT = "id_front"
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

    /** Am deschis o altă aplicație (scanner, partajare): la întoarcere nu blocăm, dacă revenim repede. */
    private var externalActive = false

    /** Momentul (elapsedRealtime) în care am plecat spre altă aplicație. */
    private var externalSince = 0L

    /** Câte editări de pagini rulează; cât timp e > 0, butoanele editorului sunt dezactivate. */
    var editsRunning by mutableStateOf(0)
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
                front.delete()
                back.delete()
                idFront = null
                withContext(Dispatchers.Main) {
                    refresh()
                    toast(if (ok) getString(R.string.id_saved) else getString(R.string.err_save_id))
                }
                if (ok) ocrDoc(StoreItem.Document(dst))
            }
            return@registerForActivityResult
        }

        val target = scanTarget
        val destination = scanFolder ?: store.root
        // Copierea și unirea PDF-urilor pot dura câteva secunde: nu pe firul principal.
        lifecycleScope.launch(Dispatchers.IO) {
            val doc = if (target != null) {
                target.takeIf { store.appendPages(it, uri) }
            } else {
                store.importFromUri(uri, destination)
            }
            withContext(Dispatchers.Main) {
                toast(if (doc != null) getString(R.string.doc_saved) else getString(R.string.err_save_doc))
                refresh()
                if (target == null && doc != null) postScanPending = doc else doc?.let { onScanned(it) }
            }
        }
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "expiry",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ExpiryWorker>(1, TimeUnit.DAYS).build(),
        )

        prefs = getSharedPreferences("sscaner", MODE_PRIVATE)
        sortMode = if (prefs.getString("sort", "date") == "name") SortMode.NAME else SortMode.DATE
        gridView = prefs.getBoolean("grid", false)
        autoRenameEnabled = prefs.getBoolean("auto_rename", true)
        themeMode = prefs.getString("theme", "system") ?: "system"
        accentIndex = prefs.getInt("accent", DEFAULT_ACCENT).coerceIn(0, FolderAccents.lastIndex)
        lockEnabled = prefs.getBoolean("lock", false)
        smartFolders.addAll(loadSmartFolders())
        unlocked = !lockEnabled
        applySecureFlag()

        store = DocumentStore(this)
        folder = store.root
        savedInstanceState?.let { restoreScanState(it) }
        lifecycleScope.launch(Dispatchers.IO) {
            cleanupTransient()
            store.cleanupTempFiles()
        }
        if (!prefs.getBoolean("defaults_created", false)) {
            // Dosarele implicite primesc iconițele Personal și Serviciu din set.
            store.createFolder(store.root, getString(R.string.folder_default_personal))?.let { store.setFolderIcon(it, 3) }
            store.createFolder(store.root, getString(R.string.folder_default_work))?.let { store.setFolderIcon(it, 4) }
            prefs.edit().putBoolean("defaults_created", true).apply()
        }
        if (!prefs.getBoolean("icons_migrated", false)) {
            // Dosarele existente primesc iconițe: Personal și Serviciu primesc iconițele lor, restul pe rând.
            val personal = getString(R.string.folder_default_personal)
            val work = getString(R.string.folder_default_work)
            var next = 1
            store.allFolders().filter { !File(it, ICON_FILE).exists() }.forEach { dir ->
                val icon = when (dir.name) {
                    personal -> 3
                    work -> 4
                    else -> next++ % 5 + 1
                }
                store.setFolderIcon(dir, icon)
            }
            prefs.edit().putBoolean("icons_migrated", true).apply()
        }
        setContent { AppRoot(activity = this) }

        if (intent?.action == ACTION_SCAN && unlocked) startScan()
    }

    override fun onStart() {
        super.onStart()
        if (externalActive) {
            externalActive = false
            // Dacă utilizatorul a stat prea mult în cealaltă aplicație, poate a lăsat telefonul.
            if (lockEnabled && android.os.SystemClock.elapsedRealtime() - externalSince > EXTERNAL_GRACE_MS) {
                unlocked = false
            }
        }
        if (lockEnabled && !unlocked) authenticate()
    }

    override fun onStop() {
        super.onStop()
        if (lockEnabled && !externalActive) unlocked = false
    }

    private fun externalLaunch(block: () -> Unit) {
        externalActive = true
        externalSince = android.os.SystemClock.elapsedRealtime()
        try {
            block()
        } catch (e: Exception) {
            // Nu s-a deschis nimic: aplicația trebuie să se blocheze normal la plecare.
            externalActive = false
            throw e
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Scannerul rulează în altă aplicație; dacă sistemul închide SSCANER între timp,
        // fără aceste valori rezultatul ar fi tratat ca o scanare nouă obișnuită.
        scanFolder?.let { outState.putString(STATE_SCAN_FOLDER, it.absolutePath) }
        scanTarget?.let { outState.putString(STATE_SCAN_TARGET, it.file.absolutePath) }
        outState.putInt(STATE_ID_PHASE, idPhase)
        idFront?.let { outState.putString(STATE_ID_FRONT, it.absolutePath) }
    }

    private fun restoreScanState(state: Bundle) {
        scanFolder = state.getString(STATE_SCAN_FOLDER)?.let(::File)
        scanTarget = state.getString(STATE_SCAN_TARGET)?.let { StoreItem.Document(File(it)) }
        idPhase = state.getInt(STATE_ID_PHASE, 0)
        idFront = state.getString(STATE_ID_FRONT)?.let(::File)
    }

    /** Cât timp blocarea e activă, conținutul nu apare în capturi de ecran și în lista aplicațiilor recente. */
    private fun applySecureFlag() {
        if (lockEnabled) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // --- Setări ---

    fun setSort(mode: SortMode) {
        sortMode = mode
        prefs.edit().putString("sort", if (mode == SortMode.NAME) "name" else "date").apply()
    }

    fun setGrid(enabled: Boolean) {
        gridView = enabled
        prefs.edit().putBoolean("grid", enabled).apply()
    }

    fun setAutoRename(enabled: Boolean) {
        autoRenameEnabled = enabled
        prefs.edit().putBoolean("auto_rename", enabled).apply()
    }

    fun setAccent(index: Int) {
        accentIndex = index
        prefs.edit().putInt("accent", index).apply()
    }

    fun setTheme(mode: String) {
        themeMode = mode
        prefs.edit().putString("theme", mode).apply()
    }

    fun setFolderIcon(folder: File, icon: Int) {
        store.setFolderIcon(folder, icon)
        refresh()
    }

    fun setLock(enabled: Boolean) {
        if (enabled && !canUseBiometric()) {
            toast(getString(R.string.no_fingerprint))
            return
        }
        lockEnabled = enabled
        prefs.edit().putBoolean("lock", enabled).apply()
        applySecureFlag()
        if (!enabled) unlocked = true
    }

    private fun canUseBiometric(): Boolean =
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate() {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlocked = true
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("SSCANER")
            .setSubtitle(getString(R.string.confirm_identity))
            .setNegativeButtonText(getString(R.string.cancel))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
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

    /** Cartea de identitate: două scanări, fața și spatele, lipite pe aceeași pagină. */
    fun startIdScan() {
        scanFolder = folder ?: store.root
        scanTarget = null
        idPhase = 1
        toast(getString(R.string.scan_front))
        launchScanner()
    }

    private fun copyUri(uri: android.net.Uri, dst: File): Boolean = runCatching {
        contentResolver.openInputStream(uri)?.use { input -> dst.outputStream().use { input.copyTo(it) } }
        dst.isFile && dst.length() > 0
    }.getOrDefault(false)

    fun startAddPages(doc: StoreItem.Document) {
        scanFolder = folder ?: store.root
        scanTarget = doc
        launchScanner()
    }

    private fun launchScanner() {
        scanner.getStartScanIntent(this)
            .addOnSuccessListener { intentSender ->
                externalLaunch {
                    scanLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }
            }
            .addOnFailureListener { e ->
                toast(getString(R.string.scanner_failed, e.message ?: ""))
            }
    }

    /** După scanare: recunoaște textul și, dacă numele e automat, îl înlocuiește cu unul din OCR. */
    private fun onScanned(doc: StoreItem.Document) {
        lifecycleScope.launch(Dispatchers.IO) {
            val text = ocrDoc(doc)
            if (autoRenameEnabled && doc.name.startsWith("Scan_")) applyAutoName(doc, text)
        }
    }

    private suspend fun ocrDoc(doc: StoreItem.Document): String {
        withContext(Dispatchers.Main) { ocrRunning++ }
        return try {
            val text = runCatching { PdfOps.ocr(doc.file) }.getOrDefault("")
            store.setOcrText(doc, text)
            text
        } finally {
            withContext(Dispatchers.Main) {
                ocrRunning--
                refresh()
            }
        }
    }

    private fun applyAutoName(doc: StoreItem.Document, text: String) {
        val suggested = DocumentNamer.suggest(text) ?: return
        // Dacă numele există deja în folder, adaugă un număr la sfârșit
        val renamed = (0..20).any { attempt ->
            val candidate = if (attempt == 0) suggested else "$suggested ($attempt)"
            store.rename(doc, candidate)
        }
        if (renamed) lifecycleScope.launch(Dispatchers.Main) { refresh() }
    }

    /** Reindexează textul tuturor documentelor, util pentru cele scanate înainte de OCR. */
    fun reindexAll() {
        toast(getString(R.string.reindexing))
        lifecycleScope.launch(Dispatchers.IO) {
            val docs = store.allDocuments()
            docs.forEach { ocrDoc(it) }
            withContext(Dispatchers.Main) { toast(getString(R.string.reindex_done, docs.size)) }
        }
    }

    // --- Operații pe elemente ---

    fun createFolder(name: String): Boolean {
        val parent = folder ?: store.root
        val dir = store.createFolder(parent, name)
        if (dir != null) {
            // Dosarele noi primesc pe rând una dintre cele cinci iconițe desenate (1–5).
            val existing = parent.listFiles { f -> f.isDirectory }?.size ?: 0
            store.setFolderIcon(dir, existing % 5 + 1)
            refresh()
        } else {
            toast(getString(R.string.err_folder))
        }
        return dir != null
    }

    fun renameItem(item: StoreItem, name: String): Boolean {
        val ok = store.rename(item, name)
        if (ok) refresh() else toast(getString(R.string.err_rename))
        return ok
    }

    fun moveItems(items: List<StoreItem>, target: File) {
        val moved = items.count { store.move(it, target) }
        toast(if (moved == items.size) getString(R.string.moved) else getString(R.string.moved_partial, moved, items.size))
        refresh()
    }

    fun deleteItems(items: List<StoreItem>) {
        val deleted = items.count { store.delete(it) }
        toast(if (deleted == items.size) getString(R.string.deleted) else getString(R.string.deleted_partial, deleted, items.size))
        refresh()
    }

    fun combineDocs(docs: List<StoreItem.Document>) {
        if (docs.size < 2) return
        lifecycleScope.launch(Dispatchers.IO) {
            val out = store.combine(docs, folder ?: store.root)
            withContext(Dispatchers.Main) {
                toast(if (out != null) getString(R.string.merged_docs) else getString(R.string.err_merge))
                refresh()
            }
        }
    }

    fun toggleFavorite(doc: StoreItem.Document) {
        store.setFavorite(doc, !store.getMeta(doc).favorite)
        refresh()
    }

    fun setFavoriteFor(docs: List<StoreItem.Document>, favorite: Boolean) {
        docs.forEach { store.setFavorite(it, favorite) }
        refresh()
    }

    private fun loadSmartFolders(): List<String> = runCatching {
        val arr = JSONArray(prefs.getString("smart_folders", "[]"))
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())

    private fun persistSmartFolders() {
        prefs.edit().putString("smart_folders", JSONArray(smartFolders.toList()).toString()).apply()
    }

    fun saveSmartFolder(query: String) {
        val q = query.trim()
        if (q.isEmpty() || q in smartFolders) return
        smartFolders.add(q)
        persistSmartFolders()
    }

    fun removeSmartFolder(query: String) {
        smartFolders.remove(query)
        persistSmartFolders()
    }

    fun setTags(doc: StoreItem.Document, tags: List<String>) {
        store.setTags(doc, tags)
        refresh()
    }

    fun shareDoc(doc: StoreItem.Document) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", doc.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        externalLaunch { startActivity(Intent.createChooser(send, getString(R.string.share_doc_chooser))) }
    }

    /** Creează o copie comprimată lângă document. Originalul rămâne neschimbat. */
    fun compressDoc(doc: StoreItem.Document, level: CompressLevel) {
        lifecycleScope.launch(Dispatchers.IO) {
            val folder = doc.file.parentFile ?: store.root
            val target = store.uniqueDocFile(folder, "${doc.name} (comprimat)")
            val ok = PdfOps.compressCopy(doc.file, target, level)
            if (ok) ocrDoc(StoreItem.Document(target))
            withContext(Dispatchers.Main) {
                refresh()
                toast(if (ok) getString(R.string.compressed_created) else getString(R.string.err_compress))
            }
        }
    }

    fun askExpiry(doc: StoreItem.Document) {
        expiryPending = doc
    }

    /** Salvează termenul (yyyy-MM-dd) sau îl șterge dacă e null. Cere permisiunea de notificări la prima setare. */
    fun setExpiry(doc: StoreItem.Document, date: String?) {
        store.setExpiry(doc, date)
        if (date != null && Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        refresh()
        toast(if (date == null) getString(R.string.expiry_removed) else getString(R.string.reminder_set))
    }

    fun askSecureShare(doc: StoreItem.Document) {
        securePending = doc
    }

    /** Trimite o copie protejată cu parolă; documentul original rămâne neschimbat. */
    /** Document nou după scanare, în așteptarea alegerii: salvare sau trimitere fără păstrare. */
    var postScanPending by mutableStateOf<StoreItem.Document?>(null)
        private set

    fun finishPostScan(doc: StoreItem.Document) {
        postScanPending = null
        onScanned(doc)
    }

    /** Trimite o copie temporară (opțional cu parolă) și șterge documentul din aplicație. */
    fun sendTransient(doc: StoreItem.Document, password: String?) {
        postScanPending = null
        lifecycleScope.launch(Dispatchers.IO) {
            val dir = File(cacheDir, "shared").apply { mkdirs() }
            val out = File(dir, "transient_${System.currentTimeMillis()}_${doc.name}.pdf")
            val ok = if (password == null) {
                runCatching { doc.file.copyTo(out, overwrite = true) }.isSuccess
            } else {
                PdfOps.encryptCopy(doc.file, out, password)
            }
            if (!ok) {
                withContext(Dispatchers.Main) { toast(getString(R.string.err_protect)) }
                onScanned(doc)
                return@launch
            }
            store.delete(doc)
            WorkManager.getInstance(this@MainActivity).enqueue(
                OneTimeWorkRequestBuilder<TransientCleanupWorker>()
                    .setInitialDelay(1, TimeUnit.HOURS)
                    .setInputData(workDataOf(TransientCleanupWorker.KEY_PATH to out.absolutePath))
                    .build()
            )
            withContext(Dispatchers.Main) {
                refresh()
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", out)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                externalLaunch { startActivity(Intent.createChooser(send, getString(R.string.post_scan_send))) }
            }
        }
    }

    /**
     * Șterge copiile temporare mai vechi de o oră: cele trimise (cu sau fără parolă), exporturile Word,
     * backup-ul exportat și resturile de la cartea de identitate. Sunt copii ale documentelor, deci nu
     * trebuie să rămână în cache la nesfârșit.
     */
    private fun cleanupTransient() {
        val limit = System.currentTimeMillis() - CACHE_MAX_AGE_MS
        File(cacheDir, "shared").listFiles { f -> f.isFile && f.lastModified() < limit }
            ?.forEach { it.delete() }
        cacheDir.listFiles { f ->
            f.isFile && f.lastModified() < limit && (
                f.name.endsWith(".docx") || f.name.endsWith(".sscbak") ||
                    f.name in setOf("id_front.pdf", "id_back.pdf", "restore_src.bin", "restore_plain.zip")
                )
        }?.forEach { it.delete() }
    }

    fun shareDocSecure(doc: StoreItem.Document, password: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val dir = File(cacheDir, "shared").apply { mkdirs() }
            val out = File(dir, "${doc.name}.pdf")
            val ok = PdfOps.encryptCopy(doc.file, out, password)
            withContext(Dispatchers.Main) {
                if (ok) {
                    val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", out)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    externalLaunch { startActivity(Intent.createChooser(send, getString(R.string.share_protected_chooser))) }
                } else {
                    toast(getString(R.string.err_protect))
                }
            }
        }
    }

    /** Deschide un link în browser, fără să ceară din nou amprenta la întoarcere. */
    fun openUrl(url: String) {
        externalLaunch { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    }

    /** Deschide documentul cu o aplicație de vizualizare PDF instalată pe telefon. */
    fun openDoc(doc: StoreItem.Document) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", doc.file)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            externalLaunch { startActivity(Intent.createChooser(view, getString(R.string.open_with))) }
        } catch (e: android.content.ActivityNotFoundException) {
            toast(getString(R.string.no_pdf_app))
        }
    }

    // --- Editarea paginilor ---

    /** Rulează o operație pe PDF în fundal, apoi reîmprospătează și reindexează textul. */
    fun runPageEdit(doc: StoreItem.Document, block: () -> Boolean) {
        editsRunning++
        lifecycleScope.launch(Dispatchers.IO) {
            val ok = try {
                runCatching { block() }.getOrDefault(false)
            } finally {
                withContext(Dispatchers.Main) { editsRunning-- }
            }
            withContext(Dispatchers.Main) {
                if (!ok) toast(getString(R.string.op_failed))
                refresh()
            }
            if (ok) ocrDoc(doc)
        }
    }

    fun applyFilter(doc: StoreItem.Document, filter: PdfFilter) {
        toast(getString(R.string.applying_filter))
        runPageEdit(doc) { PdfOps.applyFilter(doc.file, filter) }
    }

    fun extractPage(doc: StoreItem.Document, index: Int) {
        lifecycleScope.launch(Dispatchers.IO) {
            val dst = store.uniqueDocFile(doc.file.parentFile!!, "${doc.name} (pag ${index + 1})")
            val ok = PdfOps.extractPage(doc.file, index, dst)
            withContext(Dispatchers.Main) {
                toast(if (ok) getString(R.string.page_extracted) else getString(R.string.err_extract))
                refresh()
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
            // Un PDF protejat cu parolă sau corupt nu trebuie să închidă aplicația.
            val ok = runCatching { DocxExport.export(doc.file, out) }.getOrDefault(false)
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
