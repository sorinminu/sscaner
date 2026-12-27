package ro.sorin.sscaner

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Când se trimite memento-ul pentru un termen: cu 30 de zile, 7 zile și o zi înainte, apoi în ziua expirării.
 * Fiecare prag se anunță o singură dată, chiar dacă verificarea zilnică întârzie sau sare o zi.
 */
object ExpiryReminders {
    /** Pragurile, în zile rămase până la termen. */
    val MILESTONES = intArrayOf(30, 7, 1, 0)

    /** Câte praguri au fost atinse: 0 (mai mult de 30 de zile) … 4 (azi sau depășit). */
    fun stage(daysLeft: Long): Int = MILESTONES.count { daysLeft <= it }

    fun daysLeft(date: LocalDate, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, date)

    /**
     * Din documentele cu termen în cel mult 30 de zile, le alege pe cele care au atins un prag nou
     * și ține minte pragul. Cheia include data, deci un termen schimbat pornește din nou de la zero.
     */
    fun due(
        context: Context,
        items: List<Triple<String, String, LocalDate>>,
        today: LocalDate = LocalDate.now(),
    ): List<Triple<String, String, LocalDate>> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val keys = items.associateBy { (rel, _, date) -> "$rel|$date" }
        val editor = prefs.edit()
        // Uităm termenele care nu mai sunt în listă (șterse, mutate sau schimbate).
        prefs.all.keys.filter { it !in keys }.forEach { editor.remove(it) }
        val result = keys.mapNotNull { (key, item) ->
            val stage = stage(daysLeft(item.third, today))
            if (stage > prefs.getInt(key, 0)) {
                editor.putInt(key, stage)
                item
            } else {
                null
            }
        }
        editor.apply()
        return result.sortedBy { it.third }
    }

    private const val PREFS = "expiry_reminders"
}
