package com.example.homevault.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.homevault.HomeVaultApp
import com.example.homevault.MainActivity
import com.example.homevault.R
import com.example.homevault.data.DueEvent
import com.example.homevault.data.DueKind
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import com.example.homevault.util.relative
import java.util.concurrent.TimeUnit

object Reminders {
    const val CHANNEL = "due_dates"
    const val EXTRA_ITEM_ID = "itemId"
    private const val WORK_DAILY = "due-reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Renewal & expiry reminders", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Warranties, insurance renewals, document expiry, AMCs and services" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun scheduleDaily(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ReminderWorker>().build())
    }

    /**
     * Which reminder stage an event is in, or null if none yet. An event goes through
     * "lead" (inside the user's window) → "week" → "day", and each stage notifies once,
     * so a missed daily run never drops a reminder: it just fires at the next run.
     */
    fun stageFor(daysLeft: Long, leadDays: Int): String? = when {
        daysLeft < 0 -> null
        daysLeft <= 1 -> "day"
        daysLeft <= 7 -> "week"
        daysLeft <= leadDays -> "lead"
        else -> null
    }

    fun notify(context: Context, event: DueEvent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_ITEM_ID, event.itemId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, event.key.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = when (event.kind) {
            DueKind.WARRANTY -> "Warranty ending ${event.date.relative()}"
            DueKind.RENEWAL -> "Renewal due ${event.date.relative()}"
            DueKind.EXPIRY -> "Expires ${event.date.relative()}"
            DueKind.AMC -> "AMC ends ${event.date.relative()}"
            DueKind.SERVICE -> "Service due ${event.date.relative()}"
        }
        val body = when (event.kind) {
            DueKind.WARRANTY -> "${event.itemName}: warranty is valid until ${event.date.asDate()}. Get any issues checked while it's free."
            DueKind.RENEWAL -> "${event.itemName}: valid until ${event.date.asDate()}. Renew in time to avoid a lapse."
            DueKind.EXPIRY -> "${event.itemName}: valid until ${event.date.asDate()}. Start the renewal early."
            DueKind.AMC -> "${event.itemName}: maintenance contract ends ${event.date.asDate()}. Renew to stay covered."
            DueKind.SERVICE -> "${event.itemName}: next service is due ${event.date.asDate()}."
        }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(event.key.hashCode(), n)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as HomeVaultApp
        val prefs = app.prefs
        if (!prefs.remindersOn.value) return Result.success()

        val events = app.repository.dueEventsNow()
        val sent = prefs.notified.toMutableSet()
        val lead = prefs.leadDays.value
        for (event in events) {
            val stage = Reminders.stageFor(event.date.daysFromToday(), lead) ?: continue
            val tag = "${event.key}|$stage"
            if (sent.add(tag)) Reminders.notify(applicationContext, event)
        }
        // Forget events that no longer exist (deleted, or date changed) so the set stays small.
        val live = events.map { it.key }.toSet()
        prefs.notified = sent.filterTo(mutableSetOf()) { it.substringBefore('|') in live }
        return Result.success()
    }
}
