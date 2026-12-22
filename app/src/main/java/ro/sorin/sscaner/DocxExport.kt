package ro.sorin.sscaner

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exportă un PDF scanat în .docx. Fiecare pagină e pusă ca imagine, ca aspectul să rămână
 * identic cu scanarea, iar sub ea apare textul recunoscut (OCR), căutabil și copiabil.
 * Fișierul e scris direct, fără bibliotecă externă: un .docx e un ZIP cu XML.
 */
object DocxExport {

    private const val RENDER_WIDTH_PX = 1240
    private const val IMAGE_WIDTH_EMU = 6_400_000L
    private const val MAX_IMAGE_HEIGHT_EMU = 9_600_000L

    private const val NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val NS_WP = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
    private const val NS_A = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val NS_PIC = "http://schemas.openxmlformats.org/drawingml/2006/picture"
    private const val REL_IMAGE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"
    private const val REL_OFFICE_DOC = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"

    fun export(pdf: File, out: File): Boolean {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            // În try: un PDF protejat cu parolă face PdfRenderer să arunce o excepție.
            val pages = PdfOps.pageCount(pdf)
            val body = StringBuilder()
            val media = mutableListOf<Pair<String, ByteArray>>()
            val docRels = StringBuilder()

            for (i in 0 until pages) {
                val bitmap = PdfOps.renderPage(pdf, i, RENDER_WIDTH_PX) ?: continue
                val n = i + 1

                val jpeg = ByteArrayOutputStream().also {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)
                }.toByteArray()

                var w = IMAGE_WIDTH_EMU
                var h = IMAGE_WIDTH_EMU * bitmap.height / bitmap.width
                if (h > MAX_IMAGE_HEIGHT_EMU) {
                    w = w * MAX_IMAGE_HEIGHT_EMU / h
                    h = MAX_IMAGE_HEIGHT_EMU
                }

                val text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text
                bitmap.recycle()

                media += "word/media/image$n.jpg" to jpeg
                docRels.append(
                    "<Relationship Id=\"rIdImg$n\" Type=\"$REL_IMAGE\" Target=\"media/image$n.jpg\"/>"
                )
                body.append(imageParagraph(n, "rIdImg$n", w, h))
                if (text.isNotBlank()) body.append(textParagraphs(text))
                if (i < pages - 1) body.append(PAGE_BREAK)
            }

            ZipOutputStream(out.outputStream().buffered()).use { zip ->
                fun put(name: String, bytes: ByteArray) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
                put("[Content_Types].xml", CONTENT_TYPES.toByteArray())
                put("_rels/.rels", rootRels().toByteArray())
                put("word/_rels/document.xml.rels", documentRels(docRels).toByteArray())
                put("word/document.xml", documentXml(body).toByteArray())
                media.forEach { (name, bytes) -> put(name, bytes) }
            }
            true
        } catch (e: Exception) {
            out.delete()
            false
        } finally {
            recognizer.close()
        }
    }

    private const val PAGE_BREAK = "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"

    private fun imageParagraph(n: Int, relId: String, cx: Long, cy: Long): String =
        "<w:p><w:r><w:drawing>" +
            "<wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">" +
            "<wp:extent cx=\"$cx\" cy=\"$cy\"/>" +
            "<wp:docPr id=\"$n\" name=\"Pagina $n\"/>" +
            "<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>" +
            "<a:graphic><a:graphicData uri=\"$NS_PIC\">" +
            "<pic:pic><pic:nvPicPr><pic:cNvPr id=\"$n\" name=\"image$n.jpg\"/><pic:cNvPicPr/></pic:nvPicPr>" +
            "<pic:blipFill><a:blip r:embed=\"$relId\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
            "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm>" +
            "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>" +
            "</a:graphicData></a:graphic></wp:inline>" +
            "</w:drawing></w:r></w:p>"

    private fun textParagraphs(text: String): String =
        text.lines()
            .filter { it.isNotBlank() }
            .joinToString("") { line ->
                "<w:p><w:r><w:rPr><w:sz w:val=\"18\"/></w:rPr>" +
                    "<w:t xml:space=\"preserve\">${escape(line)}</w:t></w:r></w:p>"
            }

    private fun documentXml(body: CharSequence): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"$NS_W\" xmlns:r=\"$NS_R\" xmlns:wp=\"$NS_WP\" " +
            "xmlns:a=\"$NS_A\" xmlns:pic=\"$NS_PIC\"><w:body>" +
            body +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
            "<w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\" " +
            "w:header=\"0\" w:footer=\"0\" w:gutter=\"0\"/></w:sectPr>" +
            "</w:body></w:document>"

    private fun documentRels(images: CharSequence): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            images +
            "</Relationships>"

    private fun rootRels(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"$REL_OFFICE_DOC\" Target=\"word/document.xml\"/>" +
            "</Relationships>"

    private const val CONTENT_TYPES =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>" +
            "<Override PartName=\"/word/document.xml\" " +
            "ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "</Types>"

    private fun escape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
