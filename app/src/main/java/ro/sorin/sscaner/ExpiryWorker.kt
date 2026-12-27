package ro.sorin.sscaner

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.format.DateTimeFormatter

/**
 * Verifică zilnic termenele și trimite un memento local cu 30, 7 și 1 zi înainte și în ziua expirării
 * (vezi [ExpiryReminders]). Nu folosește internetul.
 */
class ExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val store = DocumentStore(applicationContext)
        val upcoming = store.expiringWithin(ExpiryReminders.MILESTONES.first().toLong())
            .map { (doc, date) -> Triple(store.rel(doc.file), doc.name, date) }
        val due = ExpiryReminders.due(applicationContext, upcoming)
        if (due.isEmpty()) return Result.success()

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, applicationContext.getString(R.string.expiry_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val res = applicationContext.resources
        val lines = due.joinToString("\n") { (_, name, date) ->
            val left = ExpiryReminders.daysLeft(date)
            val status = when {
                left < 0 -> res.getString(R.string.expiry_overdue)
                left == 0L -> res.getString(R.string.expiry_today)
                else -> res.getQuantityString(R.plurals.expiry_in_days, left.toInt(), left.toInt())
            }
            "$name · $status (${date.format(fmt)})"
        }
        val open = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(applicationContext.getString(R.string.expiring_title))
            .setContentText(applicationContext.getString(R.string.expiry_soon_count, due.size))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Fără permisiunea de notificări, sistemul refuză afișarea; nu e o eroare a aplicației.
        runCatching { NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification) }
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "expiry"
        const val NOTIFICATION_ID = 1001
    }
}
