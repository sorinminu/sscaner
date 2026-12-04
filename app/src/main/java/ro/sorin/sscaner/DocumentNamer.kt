package ro.sorin.sscaner

/** Propune un nume pentru un document scanat, pe baza textului recunoscut (OCR). */
object DocumentNamer {

    private const val MAX_TITLE_LENGTH = 40

    // Date de forma 12.03.2026, 12/03/2026 sau 12-03-2026
    private val datePattern = Regex("\\b(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})\\b")

    /** Prima linie cu litere suficiente, eventual precedată de data găsită în text. */
    fun suggest(text: String): String? {
        val title = text.lines()
            .map { it.trim() }
            .firstOrNull { line -> line.count { it.isLetter() } >= 4 }
            ?.take(MAX_TITLE_LENGTH)
            ?.trim()
            ?: return null

        val date = datePattern.find(text)?.let { m ->
            val (day, month, year) = m.destructured
            "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}"
        }
        return if (date != null) "$date $title" else title
    }
}
