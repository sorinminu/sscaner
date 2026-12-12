package ro.sorin.sscaner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Un lacăt pentru fiecare document: două operații pe același fișier (de exemplu două atingeri
 * rapide pe „rotește”) rulează una după alta, nu peste olaltă.
 */
object FileLocks {
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()

    fun <T> withLock(file: File, block: () -> T): T =
        synchronized(locks.computeIfAbsent(file.absolutePath) { Any() }) { block() }
}

/** Cât de mare e lățimea paginilor la compresie. */
enum class CompressLevel(val width: Int) { HIGH(1240), MEDIUM(1000), LOW(760) }

enum class PdfFilter { GRAY, BLACK_WHITE, CONTRAST }

/** Operații pe paginile PDF-urilor: randare, pagini, rotire, semnătură, filtre și OCR. */
object PdfOps {

    private const val RENDER_FILTER_WIDTH_PX = 1240

    /**
     * Fișier temporar unic, ascuns, lângă document (ca mutarea peste original să fie atomică).
     * Un nume fix ar face ca două documente editate în același timp în același folder să-și
     * suprascrie unul altuia rezultatul.
     */
    fun tempFileFor(file: File): File = File.createTempFile(".tmp_", ".part", file.parentFile)

    fun pageCount(file: File): Int =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { it.pageCount }
        }

    /** Randează o pagină într-o imagine de lățimea cerută. */
    /** Scrie o copie a PDF-ului protejată cu parolă (AES-256). Originalul rămâne neschimbat. */
    fun encryptCopy(src: File, dst: File, password: String): Boolean = runCatching {
        PDDocument.load(src).use { doc ->
            val policy = StandardProtectionPolicy(password, password, AccessPermission())
            policy.encryptionKeyLength = 256
            doc.protect(policy)
            doc.save(dst)
        }
        true
    }.getOrDefault(false)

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

    /** Ștampilă cu text (sus-dreapta) și/sau numărul paginii (jos), pe toate paginile. */
    /** Imaginea ștampilei cu text, așa cum apare și în previzualizare. */
    fun stampPng(text: String): ByteArray = textPng(text, 34f)

    /** Imaginea numărului de pagină, așa cum apare și în previzualizare. */
    fun numberPng(text: String): ByteArray = textPng(text, 26f)

    /**
     * Scrie ștampila, numerotarea și semnătura la pozițiile alese (fracții din pagină, origine sus-stânga).
     * Ștampila și numerotarea apar pe toate paginile, semnătura doar pe pagina ei.
     */
    fun placeElements(
        file: File,
        stamp: Pair<String, PlaceRect>?,
        numbers: PlaceRect?,
        signature: Triple<Int, ByteArray, PlaceRect>?,
    ): Boolean = editPdf(file) { doc ->
        if (stamp == null && numbers == null && signature == null) return@editPdf false
        val total = doc.numberOfPages
        if (signature != null && signature.first !in 0 until total) return@editPdf false
        val stampBytes = stamp?.let { stampPng(it.first) }
        for (i in 0 until total) {
            val page = doc.getPage(i)
            val box = page.mediaBox
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                if (stampBytes != null && stamp != null) drawPlaced(doc, stream, box, stampBytes, "stamp", stamp.second)
                if (numbers != null) drawPlaced(doc, stream, box, numberPng("${i + 1} / $total"), "pageno", numbers)
                if (signature != null && signature.first == i) {
                    drawPlaced(doc, stream, box, signature.second, "signature", signature.third)
                }
            }
        }
        true
    }

    private fun drawPlaced(
        doc: PDDocument,
        stream: PDPageContentStream,
        box: PDRectangle,
        png: ByteArray,
        name: String,
        rect: PlaceRect,
    ) {
        val image = PDImageXObject.createFromByteArray(doc, png, name)
        val w = box.width * rect.w
        val h = w * image.height / image.width
        val x = box.lowerLeftX + box.width * rect.x
        val y = box.lowerLeftY + box.height * (1f - rect.y) - h
        stream.drawImage(image, x, y, w, h)
    }

    /** Text desenat ca PNG cu transparență și ramă subțire, pentru ștampile. */
    private fun textPng(text: String, textPx: Float): ByteArray {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 26, 24)
            this.textSize = textPx
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
        }
        val pad = textPx * 0.6f
        val width = (paint.measureText(text) + pad * 2).toInt().coerceAtLeast(1)
        val height = (textPx + pad * 2).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = textPx * 0.08f
            color = paint.color
        }
        val inset = border.strokeWidth / 2
        canvas.drawRect(inset, inset, width - inset, height - inset, border)
        val metrics = paint.fontMetrics
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, width / 2f, height / 2f - (metrics.ascent + metrics.descent) / 2f, paint)
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    /**
     * Reconstruiește un PDF din imagini, la o lățime dată. [draw] poate desena peste pagina
     * (index, canvas, lățime, înălțime) înainte să fie salvată. Scrie în [dst], nu modifică sursa.
     */
    fun rasterize(
        src: File,
        dst: File,
        width: Int,
        draw: ((Int, Canvas, Int, Int) -> Unit)? = null,
    ): Boolean {
        val pdf = PdfDocument()
        return try {
            for (i in 0 until pageCount(src)) {
                val bitmap = renderPage(src, i, width) ?: continue
                draw?.invoke(i, Canvas(bitmap), bitmap.width, bitmap.height)
                // 150 dpi -> puncte PDF (72 pe inch)
                val pageWidth = bitmap.width * 72 / 150
                val pageHeight = bitmap.height * 72 / 150
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, i + 1).create()
                val page = pdf.startPage(info)
                page.canvas.drawBitmap(bitmap, null, Rect(0, 0, pageWidth, pageHeight), null)
                pdf.finishPage(page)
                bitmap.recycle()
            }
            FileOutputStream(dst).use { pdf.writeTo(it) }
            true
        } catch (e: Exception) {
            dst.delete()
            false
        } finally {
            pdf.close()
        }
    }

    /** Copie mai mică a documentului. Textul devine imagine, deci nu mai e selectabil. */
    fun compressCopy(src: File, dst: File, level: CompressLevel): Boolean =
        rasterize(src, dst, level.width)

    /**
     * Redactează zone din pagina [index]: dreptunghiuri negre peste imagine, cu [rects] în
     * coordonate normalizate (0..1). Pagina e rasterizată, deci textul de sub negru dispare.
     */
    fun redactPage(file: File, index: Int, rects: List<FloatArray>): Boolean = FileLocks.withLock(file) {
        redactPageLocked(file, index, rects)
    }

    private fun redactPageLocked(file: File, index: Int, rects: List<FloatArray>): Boolean {
        val tmp = runCatching { tempFileFor(file) }.getOrNull() ?: return false
        val black = Paint().apply { color = Color.BLACK }
        val ok = rasterize(file, tmp, RENDER_FILTER_WIDTH_PX) { i, canvas, w, h ->
            if (i == index) {
                rects.forEach { r ->
                    canvas.drawRect(r[0] * w, r[1] * h, r[2] * w, r[3] * h, black)
                }
            }
        }
        return try {
            if (ok) Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            ok
        } catch (e: Exception) {
            false
        } finally {
            tmp.delete()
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

    /** Pune o semnătură PNG în colțul din dreapta-jos al paginii. */
    /** Creează un document nou cu o singură pagină din sursă. */
    fun extractPage(src: File, index: Int, dst: File): Boolean = try {
        PDDocument.load(src).use { doc ->
            if (index !in 0 until doc.numberOfPages) return@use false
            for (i in doc.numberOfPages - 1 downTo 0) {
                if (i != index) doc.removePage(i)
            }
            doc.save(dst)
            true
        }
    } catch (e: Exception) {
        dst.delete()
        false
    }

    /**
     * Aplică un filtru pe toate paginile. Paginile devin imagini filtrate, iar textul
     * din PDF nu mai e selectabil; OCR-ul rămâne în index.
     */
    fun applyFilter(file: File, filter: PdfFilter): Boolean = FileLocks.withLock(file) {
        applyFilterLocked(file, filter)
    }

    private fun applyFilterLocked(file: File, filter: PdfFilter): Boolean {
        val tmp = runCatching { tempFileFor(file) }.getOrNull() ?: return false
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(filterMatrix(filter))
        }
        val pdf = PdfDocument()
        return try {
            for (i in 0 until pageCount(file)) {
                val source = renderPage(file, i, RENDER_FILTER_WIDTH_PX) ?: continue
                val filtered = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                Canvas(filtered).drawBitmap(source, 0f, 0f, paint)
                source.recycle()

                // 150 dpi -> puncte PDF (72 pe inch)
                val pageWidth = filtered.width * 72 / 150
                val pageHeight = filtered.height * 72 / 150
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, i + 1).create()
                val page = pdf.startPage(info)
                page.canvas.drawBitmap(filtered, null, Rect(0, 0, pageWidth, pageHeight), null)
                pdf.finishPage(page)
                filtered.recycle()
            }
            FileOutputStream(tmp).use { pdf.writeTo(it) }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (e: Exception) {
            false
        } finally {
            pdf.close()
            tmp.delete()
        }
    }

    private fun filterMatrix(filter: PdfFilter): ColorMatrix {
        val gray = ColorMatrix().apply { setSaturation(0f) }
        return when (filter) {
            PdfFilter.GRAY -> gray
            PdfFilter.CONTRAST -> contrast(1.4f)
            PdfFilter.BLACK_WHITE -> ColorMatrix().apply {
                set(gray)
                postConcat(contrast(3f))
            }
        }
    }

    /** Contrast în jurul valorii 128: c > 1 accentuează diferențele. */
    private fun contrast(c: Float): ColorMatrix {
        val t = 128f * (1f - c)
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    /** Deschide PDF-ul, aplică modificarea, salvează într-un fișier temporar și îl pune la loc. */
    private fun editPdf(file: File, block: (PDDocument) -> Boolean): Boolean = FileLocks.withLock(file) {
        editPdfLocked(file, block)
    }

    private fun editPdfLocked(file: File, block: (PDDocument) -> Boolean): Boolean {
        val tmp = runCatching { tempFileFor(file) }.getOrNull() ?: return false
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

    /** Fața și spatele cardului, unul sub altul, pe o singură pagină A4. */
    fun idCardSheet(front: File, back: File, dst: File): Boolean = runCatching {
        val top = renderPage(front, 0, 1240) ?: return@runCatching false
        val bottom = renderPage(back, 0, 1240) ?: return@runCatching false
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            page.canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val slotW = 480f
            val slotH = 300f
            val left = (595 - slotW) / 2
            drawFit(page.canvas, top, RectF(left, 90f, left + slotW, 90f + slotH), paint)
            drawFit(page.canvas, bottom, RectF(left, 90f + slotH + 60f, left + slotW, 90f + 2 * slotH + 60f), paint)
            pdf.finishPage(page)
            FileOutputStream(dst).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
            top.recycle()
            bottom.recycle()
        }
        true
    }.getOrElse {
        dst.delete()
        false
    }

    private fun drawFit(canvas: Canvas, bitmap: Bitmap, slot: RectF, paint: Paint) {
        val scale = minOf(slot.width() / bitmap.width, slot.height() / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val x = slot.left + (slot.width() - w) / 2
        val y = slot.top + (slot.height() - h) / 2
        canvas.drawBitmap(bitmap, null, RectF(x, y, x + w, y + h), paint)
    }
}

/** Dreptunghi al unui element, în fracții din pagină. (x, y) este colțul de sus-stânga, w este lățimea din pagină. */
data class PlaceRect(val x: Float, val y: Float, val w: Float)
