package ro.sorin.sscaner

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class SortMode { NAME, DATE }

/** Starea unui document în afara PDF-ului: favorit și etichete. */
data class DocMeta(
    val favorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val expires: String? = null,
) {
    fun toJson(): String = JSONObject()
        .put("fav", favorite)
        .put("tags", JSONArray(tags))
        .apply { expires?.let { put("exp", it) } }
        .toString()

    companion object {
        fun fromJson(raw: String): DocMeta {
            if (raw.isBlank()) return DocMeta()
            return runCatching {
                val json = JSONObject(raw)
                val arr = json.optJSONArray("tags")
                val tags = (0 until (arr?.length() ?: 0)).map { arr!!.getString(it) }
                DocMeta(
                    json.optBoolean("fav", false),
                    tags,
                    json.optString("exp", "").ifBlank { null },
                )
            }.getOrDefault(DocMeta())
        }
    }
}

/** Un element din listă: fie un folder, fie un PDF. */
sealed interface StoreItem {
    val file: File
    val name: String
    val modifiedAt: Long

    data class Folder(override val file: File) : StoreItem {
        override val name: String get() = file.name
        override val modifiedAt: Long get() = file.lastModified()
    }

    data class Document(override val file: File) : StoreItem {
        override val name: String get() = file.nameWithoutExtension
        override val modifiedAt: Long get() = file.lastModified()
    }
}

/**
 * Folderele și PDF-urile sunt în filesDir/documents.
 * Textul OCR și metadatele (favorit, etichete) sunt în indexuri JSON ascunse,
 * cheiate după calea relativă a documentului.
 */
/** Fișierul ascuns care reține iconița unui folder. */
const val ICON_FILE = ".icon"

/** Antet pentru backup-urile criptate vechi: un singur bloc AES-GCM, ținut întreg în memorie. */
private val BACKUP_MAGIC = "SSCB".toByteArray()

/** Antet pentru backup-urile criptate pe bucăți: memoria folosită nu depinde de mărimea backup-ului. */
private val BACKUP_MAGIC_V2 = "SSC2".toByteArray()

/** Mărimea unei bucăți necriptate din backup. */
private const val BACKUP_CHUNK = 1 shl 20

private const val GCM_IV = 12
private const val GCM_TAG_BYTES = 16

class DocumentStore(context: Context) {

    private val app = context.applicationContext
    val root: File = File(app.filesDir, "documents").apply { mkdirs() }
    private val ocr = PathIndex(File(root, OCR_INDEX))
    private val meta = PathIndex(File(root, META_INDEX))
    private val nameFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun rel(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    /** Conținutul unui folder: foldere întâi, apoi PDF-uri. Favoritele sunt primele. */
    fun list(folder: File, sort: SortMode): List<StoreItem> {
        val children = folder.listFiles().orEmpty().filter { !it.name.startsWith(".") }
        val folders = children
            .filter { it.isDirectory }
            .sortedBy { it.name.lowercase() }
            .map { StoreItem.Folder(it) }
        val docs = children
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            .map { StoreItem.Document(it) }
        // Metadatele se citesc o singură dată pe document, nu la fiecare comparație din sortare.
        val favorites = docs.filter { getMeta(it).favorite }.toSet()
        val sorted = docs
            .sortedWith(
                compareByDescending<StoreItem.Document> { it in favorites }
                    .thenBy { if (sort == SortMode.NAME) it.name.lowercase() else "" }
                    .thenByDescending { if (sort == SortMode.DATE) it.modifiedAt else 0L }
            )
        return folders + sorted
    }

    /** Drumul de la rădăcină până la folderul curent, pentru breadcrumb. */
    fun crumbs(folder: File): List<Pair<String, File>> {
        val result = mutableListOf(app.getString(R.string.root_crumb) to root)
        val path = rel(folder)
        if (path.isNotEmpty()) {
            var acc = root
            path.split('/').forEach { segment ->
                acc = File(acc, segment)
                result += segment to acc
            }
        }
        return result
    }

    /** Fișierele și folderele ascunse (orice segment care începe cu punct) nu apar nicăieri în aplicație. */
    private fun isHidden(file: File): Boolean = rel(file).split('/').any { it.startsWith(".") }

    fun allFolders(): List<File> =
        root.walkTopDown()
            .onEnter { it == root || !it.name.startsWith(".") }
            .filter { it.isDirectory && it != root && !isHidden(it) }
            .toList()

    fun allDocuments(): List<StoreItem.Document> =
        root.walkTopDown()
            .onEnter { it == root || !it.name.startsWith(".") }
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) && !isHidden(it) }
            .map { StoreItem.Document(it) }
            .toList()

    fun recents(count: Int): List<StoreItem.Document> =
        allDocuments().sortedByDescending { it.modifiedAt }.take(count)

    fun getMeta(doc: StoreItem.Document): DocMeta = DocMeta.fromJson(meta.get(rel(doc.file)))

    fun setFavorite(doc: StoreItem.Document, favorite: Boolean) {
        meta.put(rel(doc.file), getMeta(doc).copy(favorite = favorite).toJson())
    }

    /** Termenul de expirare în format yyyy-MM-dd, sau null ca să-l ștergi. */
    fun setExpiry(doc: StoreItem.Document, date: String?) {
        meta.put(rel(doc.file), getMeta(doc).copy(expires = date).toJson())
    }

    /** Documentele al căror termen e în cel mult [days] zile, inclusiv cele deja depășite. */
    fun expiringWithin(days: Long): List<Pair<StoreItem.Document, LocalDate>> {
        val limit = LocalDate.now().plusDays(days)
        return allDocuments().mapNotNull { doc ->
            val date = getMeta(doc).expires?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: return@mapNotNull null
            if (date <= limit) doc to date else null
        }.sortedBy { it.second }
    }

    fun setTags(doc: StoreItem.Document, tags: List<String>) {
        meta.put(rel(doc.file), getMeta(doc).copy(tags = tags).toJson())
    }

    fun setOcrText(doc: StoreItem.Document, text: String) = ocr.put(rel(doc.file), text)

    fun createFolder(parent: File, name: String): File? {
        val clean = sanitize(name)
        if (clean.isEmpty()) return null
        val dir = File(parent, clean)
        if (dir.exists()) return null
        return dir.takeIf { it.mkdirs() }
    }

    /** Iconița aleasă pentru un folder (0 = simplu), păstrată într-un fișier ascuns din folder. */
    fun folderIcon(folder: File): Int =
        runCatching { File(folder, ICON_FILE).readText().trim().toInt() }.getOrDefault(0)

    fun setFolderIcon(folder: File, icon: Int) {
        File(folder, ICON_FILE).writeText(icon.toString())
    }

    /** Copiază PDF-ul primit de la scanner într-un folder. */
    fun importFromUri(source: Uri, folder: File): StoreItem.Document? {
        val target = File(folder, newDocName())
        return try {
            app.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: return null
            StoreItem.Document(target)
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    /** Adaugă paginile din PDF-ul nou la sfârșitul documentului existent. */
    fun appendPages(doc: StoreItem.Document, source: Uri): Boolean {
        val temp = runCatching { File.createTempFile("append_", ".pdf", app.cacheDir) }.getOrNull() ?: return false
        return try {
            app.contentResolver.openInputStream(source)?.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            } ?: return false

            // Lacătul pe document împiedică o altă editare a lui în același timp.
            FileLocks.withLock(doc.file) {
                val out = PdfOps.tempFileFor(doc.file)
                try {
                    val merger = PDFMergerUtility()
                    merger.destinationFileName = out.absolutePath
                    merger.addSource(doc.file)
                    merger.addSource(temp)
                    merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
                    Files.move(out.toPath(), doc.file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    out.delete()
                }
            }
            true
        } catch (e: Exception) {
            false
        } finally {
            temp.delete()
        }
    }

    /** Combină mai multe documente într-unul nou. Originalele rămân neschimbate. */
    fun combine(docs: List<StoreItem.Document>, folder: File): StoreItem.Document? {
        val out = uniqueDocFile(folder, app.getString(R.string.t_merged_file))
        return try {
            val merger = PDFMergerUtility()
            merger.destinationFileName = out.absolutePath
            docs.forEach { merger.addSource(it.file) }
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            ocr.put(rel(out), docs.joinToString("\n") { ocr.get(rel(it.file)) })
            StoreItem.Document(out)
        } catch (e: Exception) {
            out.delete()
            null
        }
    }

    /** Numele de fișier liber în folder: adaugă (2), (3) etc. dacă există deja. */
    fun uniqueDocFile(folder: File, base: String): File {
        var candidate = File(folder, "$base.pdf")
        var i = 2
        while (candidate.exists()) {
            candidate = File(folder, "$base ($i).pdf")
            i++
        }
        return candidate
    }

    fun rename(item: StoreItem, newName: String): Boolean {
        val clean = sanitize(newName)
        if (clean.isEmpty()) return false
        val target = when (item) {
            is StoreItem.Folder -> File(item.file.parentFile, clean)
            is StoreItem.Document -> File(item.file.parentFile, "$clean.pdf")
        }
        return relocate(item.file, target)
    }

    fun move(item: StoreItem, targetFolder: File): Boolean =
        relocate(item.file, File(targetFolder, item.file.name))

    private fun relocate(src: File, dst: File): Boolean {
        if (src == dst || dst.exists()) return false
        // Nu mutăm un folder în el însuși
        if (src.isDirectory && dst.canonicalPath.startsWith(src.canonicalPath + File.separator)) return false
        val oldKey = rel(src)
        if (!src.renameTo(dst)) return false
        ocr.renamePrefix(oldKey, rel(dst))
        meta.renamePrefix(oldKey, rel(dst))
        return true
    }

    fun delete(item: StoreItem): Boolean {
        val key = rel(item.file)
        val ok = item.file.deleteRecursively()
        if (ok) {
            ocr.removePrefix(key)
            meta.removePrefix(key)
        }
        return ok
    }

    /** Caută după nume, text OCR sau etichetă. */
    fun search(query: String): List<StoreItem.Document> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return allDocuments().filter { doc ->
            doc.name.contains(q, ignoreCase = true) ||
                ocr.get(rel(doc.file)).contains(q, ignoreCase = true) ||
                getMeta(doc).tags.any { it.contains(q, ignoreCase = true) }
        }
    }

    /**
     * Arhivează tot conținutul într-un ZIP criptat cu AES-256-GCM (cheie derivată din parolă prin PBKDF2).
     * Format: "SSC2" + sare (16), apoi bucăți de cel mult 1 MiB, fiecare criptată separat:
     * marcaj de final (1) + IV (12) + lungime (4) + date criptate cu tag.
     * Indexul bucății și marcajul de final intră în autentificare, deci bucățile nu pot fi
     * reordonate, iar un backup trunchiat e refuzat.
     */
    fun exportBackup(out: File, password: CharArray): Boolean = try {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val key = backupKey(password, salt)
        val os = out.outputStream().buffered()
        try {
            os.write(BACKUP_MAGIC_V2)
            os.write(salt)
        } catch (e: Exception) {
            os.close()
            throw e
        }
        ZipOutputStream(ChunkedEncryptStream(os, key)).use { zip ->
            // Din .index intră doar indexurile, nu și fișierele de lucru ale AtomicFile (.bak, .new).
            val indexDir = File(root, ".index")
            root.walkTopDown()
                .filter { it.isFile && (it.parentFile != indexDir || rel(it) in setOf(OCR_INDEX, META_INDEX)) }
                .forEach { f ->
                    zip.putNextEntry(ZipEntry(rel(f)))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
        }
        true
    } catch (e: Exception) {
        out.delete()
        false
    }

    /** Spune dacă fișierul e backup criptat (are antetul SSCB sau SSC2). */
    fun isEncryptedBackup(file: File): Boolean = runCatching {
        val head = file.inputStream().use { readFully(it, BACKUP_MAGIC.size) }
        head.contentEquals(BACKUP_MAGIC) || head.contentEquals(BACKUP_MAGIC_V2)
    }.getOrDefault(false)

    /** Decriptează un backup în fișierul dst. Autentificarea GCM verifică parola și integritatea. */
    fun decryptBackup(src: File, dst: File, password: CharArray): Boolean = try {
        src.inputStream().buffered().use { input ->
            val magic = readFully(input, BACKUP_MAGIC.size)
            when {
                magic.contentEquals(BACKUP_MAGIC_V2) -> decryptChunked(input, dst, password)
                magic.contentEquals(BACKUP_MAGIC) -> decryptLegacy(input, dst, password)
                else -> throw IllegalArgumentException("not a backup")
            }
        }
        true
    } catch (e: Exception) {
        dst.delete()
        false
    }

    private fun decryptChunked(input: java.io.InputStream, dst: File, password: CharArray) {
        val salt = readFully(input, 16)
        require(salt.size == 16)
        val key = backupKey(password, salt)
        dst.outputStream().buffered().use { os ->
            var index = 0L
            while (true) {
                val flag = input.read()
                require(flag == 0 || flag == 1)
                val iv = readFully(input, GCM_IV)
                require(iv.size == GCM_IV)
                val lenBytes = readFully(input, 4)
                require(lenBytes.size == 4)
                val len = java.nio.ByteBuffer.wrap(lenBytes).int
                require(len in GCM_TAG_BYTES..BACKUP_CHUNK + GCM_TAG_BYTES)
                val ct = readFully(input, len)
                require(ct.size == len)
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
                cipher.updateAAD(chunkAad(index, flag == 1))
                os.write(cipher.doFinal(ct))
                index++
                if (flag == 1) break
            }
            // După bucata finală nu mai poate urma nimic.
            require(input.read() < 0)
        }
    }

    /** Formatul vechi (SSCB): un singur bloc GCM. Păstrat ca să se poată restaura backup-urile existente. */
    private fun decryptLegacy(input: java.io.InputStream, dst: File, password: CharArray) {
        val header = readFully(input, 16 + GCM_IV)
        require(header.size == 16 + GCM_IV)
        val salt = header.copyOfRange(0, 16)
        val iv = header.copyOfRange(16, 16 + GCM_IV)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, backupKey(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
        // copyTo citește până la capăt, deci tag-ul GCM e verificat înainte de a folosi fișierul
        javax.crypto.CipherInputStream(input, cipher).use { cis -> dst.outputStream().use { cis.copyTo(it) } }
    }

    /** Citește până la n octeți (readNBytes nu există sub API 33). */
    private fun readFully(input: java.io.InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) break
            off += r
        }
        return buf.copyOf(off)
    }

    private fun backupKey(password: CharArray, salt: ByteArray): javax.crypto.spec.SecretKeySpec {
        val spec = javax.crypto.spec.PBEKeySpec(password, salt, 200_000, 256)
        val bytes = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return javax.crypto.spec.SecretKeySpec(bytes, "AES")
    }

    /**
     * Restaurează dintr-un ZIP. Intrările în afara depozitului sunt ignorate.
     * Indexurile (text OCR, metadate) nu se scriu peste cele existente: se combină cu cele din
     * memorie, altfel următoarea salvare ar suprascrie ce s-a restaurat.
     */
    fun importZip(source: File): Boolean = try {
        ZipInputStream(source.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val indexed = when (entry.name) {
                    OCR_INDEX -> ocr
                    META_INDEX -> meta
                    else -> null
                }
                if (indexed != null) {
                    indexed.merge(zip.readBytes().toString(Charsets.UTF_8))
                } else if (!entry.isDirectory) {
                    val target = File(root, entry.name)
                    if (target.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zip.copyTo(it) }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        true
    } catch (e: Exception) {
        false
    }

    /** Un nume care începe cu punct ar face elementul invizibil în listă, deci punctele de la început cad. */
    private fun sanitize(name: String): String =
        name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").trimStart('.').trim()

    /** Șterge fișierele temporare rămase de la editări întrerupte (de exemplu de un crash). */
    fun cleanupTempFiles() {
        val limit = System.currentTimeMillis() - 60 * 60 * 1000L
        root.walkTopDown()
            .filter { it.isFile && it.name.startsWith(".tmp_") && it.name.endsWith(".part") && it.lastModified() < limit }
            .forEach { it.delete() }
    }

    private fun newDocName(): String = "Scan_${nameFormat.format(Date())}.pdf"

    companion object {
        private const val OCR_INDEX = ".index/ocr.json"
        private const val META_INDEX = ".index/meta.json"
    }
}

/** Datele asociate autentificate ale unei bucăți din backup: indexul ei și dacă e ultima. */
private fun chunkAad(index: Long, last: Boolean): ByteArray =
    java.nio.ByteBuffer.allocate(9).putLong(index).put(if (last) 1 else 0).array()

/**
 * Criptează pe bucăți de [BACKUP_CHUNK] octeți, ca memoria folosită să nu depindă de mărimea backup-ului
 * (AES-GCM pe Android ține tot textul în memorie până la doFinal).
 */
private class ChunkedEncryptStream(
    private val out: java.io.OutputStream,
    private val key: javax.crypto.spec.SecretKeySpec,
) : java.io.OutputStream() {
    private val buf = ByteArray(BACKUP_CHUNK)
    private var count = 0
    private var index = 0L
    private var closed = false
    private val random = java.security.SecureRandom()

    override fun write(b: Int) {
        if (count == buf.size) writeChunk(last = false)
        buf[count++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        var o = off
        var remaining = len
        while (remaining > 0) {
            if (count == buf.size) writeChunk(last = false)
            val n = minOf(remaining, buf.size - count)
            System.arraycopy(b, o, buf, count, n)
            count += n
            o += n
            remaining -= n
        }
    }

    private fun writeChunk(last: Boolean) {
        val iv = ByteArray(GCM_IV).also { random.nextBytes(it) }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        cipher.updateAAD(chunkAad(index, last))
        val ct = cipher.doFinal(buf, 0, count)
        out.write(if (last) 1 else 0)
        out.write(iv)
        out.write(java.nio.ByteBuffer.allocate(4).putInt(ct.size).array())
        out.write(ct)
        index++
        count = 0
    }

    override fun flush() = out.flush()

    /** Bucata finală se scrie mereu, chiar goală, ca trunchierea să poată fi detectată. */
    override fun close() {
        if (closed) return
        closed = true
        try {
            writeChunk(last = true)
            out.flush()
        } finally {
            out.close()
        }
    }
}

/** Index JSON: calea relativă a documentului -> o valoare de tip text. */
private class PathIndex(private val file: File) {

    // Trebuie inițializat înaintea lui map, pe care load() îl citește la construcție.
    private val atomic = android.util.AtomicFile(file)

    private val map: MutableMap<String, String> = load()

    private fun load(): MutableMap<String, String> = runCatching {
        parse(String(atomic.readFully(), Charsets.UTF_8))
    }.getOrDefault(mutableMapOf())

    private fun parse(raw: String): MutableMap<String, String> {
        val json = JSONObject(raw)
        return json.keys().asSequence().associateWith { json.getString(it) }.toMutableMap()
    }

    /** Adaugă intrările dintr-un index restaurat; cele din backup au prioritate. */
    @Synchronized
    fun merge(raw: String) {
        val incoming = runCatching { parse(raw) }.getOrNull() ?: return
        if (incoming.isEmpty()) return
        map.putAll(incoming)
        save()
    }

    @Synchronized
    fun get(key: String): String = map[key].orEmpty()

    @Synchronized
    fun put(key: String, value: String) {
        map[key] = value
        save()
    }

    @Synchronized
    fun renamePrefix(oldKey: String, newKey: String) {
        val moved = map.keys.filter { it == oldKey || it.startsWith("$oldKey/") }
        if (moved.isEmpty()) return
        moved.forEach { k ->
            val value = map.remove(k) ?: return@forEach
            map[newKey + k.substring(oldKey.length)] = value
        }
        save()
    }

    @Synchronized
    fun removePrefix(key: String) {
        val removed = map.keys.removeAll { it == key || it.startsWith("$key/") }
        if (removed) save()
    }

    /** Scriere atomică: un crash în timpul salvării nu lasă un index corupt (care s-ar citi ca gol). */
    private fun save() {
        file.parentFile?.mkdirs()
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        val stream = atomic.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (e: java.io.IOException) {
            atomic.failWrite(stream)
            throw e
        }
    }
}
