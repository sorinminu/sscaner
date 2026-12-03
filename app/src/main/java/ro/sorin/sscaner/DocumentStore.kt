package ro.sorin.sscaner

import android.content.Context
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScannedDoc(
    val file: File,
    val createdAt: Long,
) {
    val displayName: String get() = file.nameWithoutExtension
}

/**
 * Păstrează PDF-urile scanate în filesDir/documents.
 * Nu depinde de stocarea externă, deci nu cere permisiuni.
 */
object DocumentStore {

    private const val DIR_NAME = "documents"
    private val fileNameFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    private fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    fun list(context: Context): List<ScannedDoc> =
        dir(context)
            .listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
            .orEmpty()
            .map { ScannedDoc(it, it.lastModified()) }
            .sortedByDescending { it.createdAt }

    /** Copiază PDF-ul primit de la scanner în depozitul aplicației. */
    fun importFromUri(context: Context, source: Uri): ScannedDoc? {
        val name = "Scan_${fileNameFormat.format(Date())}.pdf"
        val target = File(dir(context), name)
        return runCatching {
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            ScannedDoc(target, target.lastModified())
        }.getOrNull()
    }

    fun delete(doc: ScannedDoc): Boolean = doc.file.delete()
}
