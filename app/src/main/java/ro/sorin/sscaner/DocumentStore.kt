package ro.sorin.sscaner

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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
 * Textul recunoscut (OCR) e ținut separat, într-un index JSON ascuns, cheiat după calea relativă.
 */
class DocumentStore(context: Context) {

    private val app = context.applicationContext
    val root: File = File(app.filesDir, "documents").apply { mkdirs() }
    private val index = OcrIndex(File(root, ".index/ocr.json"))
    private val nameFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun rel(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    /** Conținutul unui folder: foldere întâi, apoi PDF-uri, cele mai noi primele. */
    fun list(folder: File): List<StoreItem> {
        val children = folder.listFiles().orEmpty().filter { !it.name.startsWith(".") }
        val folders = children
            .filter { it.isDirectory }
            .sortedBy { it.name.lowercase() }
            .map { StoreItem.Folder(it) }
        val docs = children
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
            .map { StoreItem.Document(it) }
        return folders + docs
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

    fun createFolder(parent: File, name: String): File? {
        val clean = sanitize(name)
        if (clean.isEmpty()) return null
        val dir = File(parent, clean)
        if (dir.exists()) return null
        return dir.takeIf { it.mkdirs() }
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
        index.renamePrefix(oldKey, rel(dst))
        return true
    }

    fun delete(item: StoreItem): Boolean {
        val key = rel(item.file)
        val ok = item.file.deleteRecursively()
        if (ok) index.removePrefix(key)
        return ok
    }

    fun search(query: String): List<StoreItem.Document> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return allDocuments().filter {
            it.name.contains(q, ignoreCase = true) ||
                index.get(rel(it.file)).contains(q, ignoreCase = true)
        }
    }

    fun setOcrText(doc: StoreItem.Document, text: String) = index.put(rel(doc.file), text)

    /** Arhivează tot conținutul (PDF-uri, foldere și indexul) într-un ZIP. */
    fun exportBackup(out: File): Boolean = try {
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                zip.putNextEntry(ZipEntry(rel(f)))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        true
    } catch (e: Exception) {
        false
    }

    /** Restaurează dintr-un ZIP de backup. Intrările în afara depozitului sunt ignorate. */
    fun importBackup(source: Uri): Boolean = try {
        val input = app.contentResolver.openInputStream(source) ?: return false
        ZipInputStream(input.buffered()).use { zip ->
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

/** Index JSON: calea relativă a documentului -> textul recunoscut. */
private class OcrIndex(private val file: File) {

    private val map: MutableMap<String, String> = load()

    private fun load(): MutableMap<String, String> = runCatching {
        val json = JSONObject(file.readText())
        json.keys().asSequence().associateWith { json.getString(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    @Synchronized
    fun get(key: String): String = map[key].orEmpty()

    @Synchronized
    fun put(key: String, text: String) {
        map[key] = text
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
