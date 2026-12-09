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

/** Antet pentru backup-urile criptate. */
private val BACKUP_MAGIC = "SSCB".toByteArray()

class DocumentStore(context: Context) {

    private val app = context.applicationContext
    val root: File = File(app.filesDir, "documents").apply { mkdirs() }
    private val ocr = PathIndex(File(root, ".index/ocr.json"))
    private val meta = PathIndex(File(root, ".index/meta.json"))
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
            .sortedWith(
                compareByDescending<StoreItem.Document> { getMeta(it).favorite }
                    .thenBy { if (sort == SortMode.NAME) it.name.lowercase() else "" }
                    .thenByDescending { if (sort == SortMode.DATE) it.modifiedAt else 0L }
            )
        return folders + docs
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

    fun allFolders(): List<File> =
        root.walkTopDown()
            .filter { it.isDirectory && it != root && !rel(it).startsWith(".") }
            .toList()

    fun allDocuments(): List<StoreItem.Document> =
        root.walkTopDown()
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) && !rel(it).startsWith(".") }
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
        val temp = File(app.cacheDir, "append_${System.currentTimeMillis()}.pdf")
        val out = File(doc.file.parentFile, ".merge_tmp.pdf")
        return try {
            app.contentResolver.openInputStream(source)?.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            } ?: return false

            val merger = PDFMergerUtility()
            merger.destinationFileName = out.absolutePath
            merger.addSource(doc.file)
            merger.addSource(temp)
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())

            Files.move(out.toPath(), doc.file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (e: Exception) {
            false
        } finally {
            temp.delete()
            out.delete()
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
     * Format: "SSCB" + sare (16) + IV (12) + date criptate.
     */
    fun exportBackup(out: File, password: CharArray): Boolean = try {
        val rnd = java.security.SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, backupKey(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
        out.outputStream().buffered().use { os ->
            os.write(BACKUP_MAGIC)
            os.write(salt)
            os.write(iv)
            javax.crypto.CipherOutputStream(os, cipher).use { cos ->
                ZipOutputStream(cos).use { zip ->
                    root.walkTopDown().filter { it.isFile }.forEach { f ->
                        zip.putNextEntry(ZipEntry(rel(f)))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
        true
    } catch (e: Exception) {
        false
    }

    /** Spune dacă fișierul e backup criptat (are antetul SSCB). */
    fun isEncryptedBackup(file: File): Boolean = runCatching {
        file.inputStream().use { readFully(it, BACKUP_MAGIC.size).contentEquals(BACKUP_MAGIC) }
    }.getOrDefault(false)

    /** Decriptează un backup în fișierul dst. Autentificarea GCM verifică parola și integritatea. */
    fun decryptBackup(src: File, dst: File, password: CharArray): Boolean = try {
        src.inputStream().buffered().use { input ->
            val header = readFully(input, BACKUP_MAGIC.size + 16 + 12)
            require(header.size == BACKUP_MAGIC.size + 16 + 12 && header.copyOf(BACKUP_MAGIC.size).contentEquals(BACKUP_MAGIC))
            val salt = header.copyOfRange(4, 20)
            val iv = header.copyOfRange(20, 32)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, backupKey(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
            // copyTo citește până la capăt, deci tag-ul GCM e verificat înainte de a folosi fișierul
            javax.crypto.CipherInputStream(input, cipher).use { cis -> dst.outputStream().use { cis.copyTo(it) } }
        }
        true
    } catch (e: Exception) {
        dst.delete()
        false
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

    /** Restaurează dintr-un ZIP (necriptat, de la versiunile vechi). Intrările în afara depozitului sunt ignorate. */
    fun importZip(source: File): Boolean = try {
        ZipInputStream(source.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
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

    private fun sanitize(name: String): String =
        name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")

    private fun newDocName(): String = "Scan_${nameFormat.format(Date())}.pdf"
}

/** Index JSON: calea relativă a documentului -> o valoare de tip text. */
private class PathIndex(private val file: File) {

    private val map: MutableMap<String, String> = load()

    private fun load(): MutableMap<String, String> = runCatching {
        val json = JSONObject(file.readText())
        json.keys().asSequence().associateWith { json.getString(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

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

    private fun save() {
        file.parentFile?.mkdirs()
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        file.writeText(json.toString())
    }
}
