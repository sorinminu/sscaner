package ro.sorin.sscaner

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
 * Păstrează folderele și PDF-urile scanate în filesDir/documents.
 * Nu depinde de stocarea externă, deci nu cere permisiuni.
 */
object DocumentStore {

    private const val ROOT_NAME = "documents"
    private val fileNameFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun root(context: Context): File =
        File(context.filesDir, ROOT_NAME).apply { mkdirs() }

    /** Conținutul unui folder: foldere întâi, apoi PDF-uri, ambele cele mai noi primele. */
    fun list(folder: File): List<StoreItem> {
        val children = folder.listFiles().orEmpty()
        val folders = children
            .filter { it.isDirectory }
            .map { StoreItem.Folder(it) }
            .sortedBy { it.name.lowercase() }
        val docs = children
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            .map { StoreItem.Document(it) }
            .sortedByDescending { it.modifiedAt }
        return folders + docs
    }

    fun createFolder(parent: File, name: String): File? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val dir = File(parent, clean)
        return if (dir.exists()) null else dir.takeIf { it.mkdirs() }
    }

    /** Copiază PDF-ul primit de la scanner într-un folder nou. */
    fun importFromUri(context: Context, source: Uri, folder: File): StoreItem.Document? {
        val target = File(folder, newDocName())
        return runCatching {
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            StoreItem.Document(target)
        }.getOrNull()
    }

    /**
     * Adaugă paginile din PDF-ul nou la sfârșitul unui document existent.
     * Documentul existent este rescris cu rezultatul combinat.
     */
    fun appendPages(context: Context, existing: StoreItem.Document, source: Uri): Boolean {
        val tmp = File(existing.file.parentFile, ".tmp_${newDocName()}")
        return runCatching {
            val temp = File(context.cacheDir, "append_${System.currentTimeMillis()}.pdf")
            context.contentResolver.openInputStream(source)?.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            } ?: return false

            val merger = PDFMergerUtility()
            merger.destinationFileName = tmp.absolutePath
            merger.addSource(existing.file)
            merger.addSource(temp)
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())

            tmp.renameTo(existing.file) || run {
                existing.file.delete()
                tmp.renameTo(existing.file)
            }
            temp.delete()
            true
        }.getOrElse {
            tmp.delete()
            false
        }
    }

    fun delete(item: StoreItem): Boolean = item.file.deleteRecursively()

    fun pageCount(doc: StoreItem.Document): Int? = runCatching {
        PDDocument.load(doc.file).use { it.numberOfPages }
    }.getOrNull()

    private fun newDocName(): String =
        "Scan_${fileNameFormat.format(Date())}.pdf"
}
