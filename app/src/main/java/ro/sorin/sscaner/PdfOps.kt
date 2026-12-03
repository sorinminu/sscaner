package ro.sorin.sscaner

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Operații pe paginile PDF-urilor: randare, pagini, rotire și OCR. */
object PdfOps {

    fun pageCount(file: File): Int =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { it.pageCount }
        }

    /** Randează o pagină într-o imagine de lățimea cerută. */
    fun renderPage(file: File, index: Int, width: Int): Bitmap? =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (index !in 0 until renderer.pageCount) return@use null
                renderer.openPage(index).use { page ->
                    val height = (width * page.height / page.width.toFloat()).toInt()
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                        eraseColor(Color.WHITE)
                        page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }

    /** Extrage textul din toate paginile. Rulează în fundal, nu pe firul principal. */
    fun ocr(file: File): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val count = pageCount(file)
            buildString {
                for (i in 0 until count) {
                    val bitmap = renderPage(file, i, 1400) ?: continue
                    val result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
                    append(result.text).append('\n')
                    bitmap.recycle()
                }
            }
        } finally {
            recognizer.close()
        }
    }

    fun deletePage(file: File, index: Int): Boolean = editPdf(file) { doc ->
        if (doc.numberOfPages <= 1 || index !in 0 until doc.numberOfPages) return@editPdf false
        doc.removePage(index)
        true
    }

    fun rotatePage(file: File, index: Int): Boolean = editPdf(file) { doc ->
        if (index !in 0 until doc.numberOfPages) return@editPdf false
        val page = doc.getPage(index)
        page.rotation = (page.rotation + 90) % 360
        true
    }

    fun movePage(file: File, from: Int, to: Int): Boolean = editPdf(file) { doc ->
        val n = doc.numberOfPages
        if (from !in 0 until n || to !in 0 until n) return@editPdf false
        val pages = (0 until n).map { doc.getPage(it) }.toMutableList()
        pages.add(to, pages.removeAt(from))
        repeat(n) { doc.removePage(0) }
        pages.forEach { doc.addPage(it) }
        true
    }

    /** Deschide PDF-ul, aplică modificarea, salvează într-un fișier temporar și îl pune la loc. */
    private fun editPdf(file: File, block: (PDDocument) -> Boolean): Boolean {
        val tmp = File(file.parentFile, ".edit_tmp.pdf")
        return try {
            val saved = PDDocument.load(file).use { doc ->
                if (!block(doc)) return@use false
                doc.save(tmp)
                true
            }
            if (saved) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            saved
        } catch (e: Exception) {
            false
        } finally {
            tmp.delete()
        }
    }
}
