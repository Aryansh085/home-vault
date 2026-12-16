package com.example.homevault.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.homevault.HomeVaultApp
import com.example.homevault.MainActivity
import com.example.homevault.R
import com.example.homevault.data.DueEvent
import com.example.homevault.data.DueKind
import com.example.homevault.data.alertsFor
import com.example.homevault.data.fields
import com.example.homevault.data.kmStatus
import com.example.homevault.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import java.time.YearMonth
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import com.example.homevault.util.relative
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Every notification posted here first checks [canNotify]; lint can't see through that helper. */
@SuppressLint("MissingPermission")
object Reminders {
    const val CHANNEL = "due_dates"
    const val EXTRA_ITEM_ID = "itemId"
    const val EXTRA_OPEN_ALERTS = "openAlerts"
    private const val WORK_DAILY = "daily-reminders"
    private const val WORK_OLD_PERIODIC = "due-reminders"
    private const val KEY_DAILY = "daily"
    private const val GROUP = "homevault.reminders"
    private const val SUMMARY_ID = 1

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Renewal & expiry reminders", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Warranties, insurance renewals, document expiry, AMCs and services" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * Runs the check once a day at the user's chosen time. Each run queues the next one, so the
     * chain keeps going; [replace] restarts it (after the time is changed).
     */
    fun scheduleDaily(context: Context, replace: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(WORK_OLD_PERIODIC) // replaced by the timed chain
        wm.enqueueUniqueWork(WORK_DAILY, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, dailyRequest(context))
    }

    /** Called from inside a daily run: queues tomorrow's run after this one finishes. */
    internal fun scheduleNext(context: Context) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_DAILY, ExistingWorkPolicy.APPEND_OR_REPLACE, dailyRequest(context))
    }

    private fun dailyRequest(context: Context) =
        OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(millisUntilNext(context), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_DAILY to true))
            .build()

    private fun millisUntilNext(context: Context): Long {
        val (h, m) = (context.applicationContext as HomeVaultApp).prefs.reminderTime.value
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(h, m)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }

    fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ReminderWorker>().build())
    }

    internal fun isDaily(params: WorkerParameters) = params.inputData.getBoolean(KEY_DAILY, false)

    internal fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun title(event: DueEvent): String {
        val d = event.date.daysFromToday()
        event.dueKm?.let { km ->
            return when {
                (event.lastKm ?: 0) >= km -> "Service due: past %,d km".format(km)
                d <= 0 -> "Service at %,d km is likely due now".format(km)
                else -> "Service at %,d km, likely ${event.date.relative()}".format(km)
            }
        }
        if (d < 0) return when (event.kind) {
            DueKind.WARRANTY -> "Warranty ended ${event.date.relative()}"
            DueKind.RENEWAL -> "Lapsed ${event.date.relative()}: not renewed"
            DueKind.EXPIRY -> "Expired ${event.date.relative()}"
            DueKind.AMC -> "AMC lapsed ${event.date.relative()}"
            DueKind.SERVICE -> "Service overdue since ${event.date.asDate()}"
        }
        return when (event.kind) {
            DueKind.WARRANTY -> "Warranty ending ${event.date.relative()}"
            DueKind.RENEWAL -> "Renewal due ${event.date.relative()}"
            DueKind.EXPIRY -> "Expires ${event.date.relative()}"
            DueKind.AMC -> "AMC ends ${event.date.relative()}"
            DueKind.SERVICE -> "Service due ${event.date.relative()}"
        }
    }

    private fun body(event: DueEvent): String = if (event.dueKm != null) kmBody(event) else when (event.kind) {
        DueKind.WARRANTY -> "${event.itemName}: warranty valid until ${event.date.asDate()}. Get any issues checked while it's free."
        DueKind.RENEWAL -> "${event.itemName}: valid until ${event.date.asDate()}. Renew in time to avoid a lapse."
        DueKind.EXPIRY -> "${event.itemName}: valid until ${event.date.asDate()}. Start the renewal early."
        DueKind.AMC -> "${event.itemName}: maintenance contract ends ${event.date.asDate()}. Renew to stay covered."
        DueKind.SERVICE -> "${event.itemName}: next service due ${event.date.asDate()}."
    }

    private fun kmBody(event: DueEvent): String {
        val due = event.dueKm!!
        val last = event.lastKm ?: return "${event.itemName}: next service at %,d km.".format(due)
        return if (last >= due) "${event.itemName}: the odometer read %,d km, past the %,d km service.".format(last, due)
        else "${event.itemName}: about %,d km to go to the %,d km service, going by how much it's driven. Update the odometer for a better estimate.".format(due - last, due)
    }

    /** Asks for a fresh odometer reading so a distance-based service can be predicted. */
    fun notifyOdometer(context: Context, itemId: Long, itemName: String, dueKm: Int) {
        if (!canNotify(context)) return
        val id = "ODO:$itemId".hashCode()
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ITEM_ID, itemId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = "Enter the odometer reading so HomeVault can tell when the %,d km service is due.".format(dueKm)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("How far has $itemName gone?")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .applyPrivacy(context)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    fun notify(context: Context, event: DueEvent) {
        if (!canNotify(context)) return
        val id = event.key.hashCode()
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ITEM_ID, event.itemId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title(event))
            .setContentText(body(event))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body(event)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setGroup(GROUP)
            .applyPrivacy(context)
            .addAction(0, "Snooze 1 day", ReminderActionReceiver.intent(context, ReminderActionReceiver.SNOOZE, event.key, id))
            .addAction(0, "Done", ReminderActionReceiver.intent(context, ReminderActionReceiver.DONE, event.key, id))
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    /** Collapses several reminders posted together into one expandable group. */
    fun notifySummary(context: Context, events: List<DueEvent>) {
        if (events.size < 2 || !canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, SUMMARY_ID,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_ALERTS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val style = NotificationCompat.InboxStyle()
        events.take(6).forEach { style.addLine("${it.itemName}: ${title(it)}") }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${events.size} things need attention")
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .applyPrivacy(context)
            .build()
        NotificationManagerCompat.from(context).notify(SUMMARY_ID, n)
    }

    /** Lets the user check that notifications reach them. */
    fun notifyTest(context: Context): Boolean {
        if (!canNotify(context)) return false
        val (h, m) = (context.applicationContext as HomeVaultApp).prefs.reminderTime.value
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Reminders are working")
            .setContentText("HomeVault checks for anything due every day at ${"%d:%02d".format(h, m)}.")
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(2, n)
        return true
    }

    /** With the app lock on, the phone's lock screen shows only "HomeVault reminder", not item names. */
    internal fun NotificationCompat.Builder.applyPrivacy(context: Context): NotificationCompat.Builder {
        if (!(context.applicationContext as HomeVaultApp).lock.enabled.value) return this
        val public = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("HomeVault reminder")
            .setContentText("Unlock to see what's due.")
            .build()
        return setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
    }

    fun cancel(context: Context, notificationId: Int) = NotificationManagerCompat.from(context).cancel(notificationId)

    /** Start of the day [days] from now: a snooze ends then, so that day's check picks it up again. */
    fun snoozeUntil(days: Long): Long =
        LocalDate.now().plusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

/** Handles the Snooze / Done buttons on a reminder notification. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val prefs = (context.applicationContext as HomeVaultApp).prefs
        when (intent.action) {
            SNOOZE -> prefs.snooze(key, Reminders.snoozeUntil(1))
            DONE -> prefs.markDone(key)
        }
        Reminders.cancel(context, intent.getIntExtra(EXTRA_ID, 0))
    }

    companion object {
        const val SNOOZE = "com.example.homevault.action.SNOOZE"
        const val DONE = "com.example.homevault.action.DONE"
        private const val EXTRA_KEY = "key"
        private const val EXTRA_ID = "id"

        fun intent(context: Context, action: String, key: String, notificationId: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                (action + key).hashCode(),
                Intent(context, ReminderActionReceiver::class.java)
                    .setAction(action)
                    .putExtra(EXTRA_KEY, key)
                    .putExtra(EXTRA_ID, notificationId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

class ReminderWorker(context: Context, private val params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as HomeVaultApp
        val prefs = app.prefs
        try {
            // Old tasks go even when item reminders are switched off.
            app.repository.deleteOldTasks()
            if (!prefs.remindersOn.value) return Result.success()

            val events = app.repository.dueEventsNow()
            val snoozedBefore = prefs.snoozed.value
            val alerts = alertsFor(
                events, { it.date.daysFromToday() }, prefs::leadFor,
                prefs.done.value, snoozedBefore, System.currentTimeMillis(),
            )
            val sent = prefs.notified.toMutableSet()
            val posted = mutableListOf<DueEvent>()
            for (alert in alerts) {
                if (alert.snoozedUntil != null) continue
                val key = alert.event.key
                val snoozeEnded = key in snoozedBefore
                if (sent.add("$key|${alert.stage}") || snoozeEnded) {
                    Reminders.notify(applicationContext, alert.event)
                    posted += alert.event
                }
                if (snoozeEnded) prefs.clearSnooze(key)
            }
            Reminders.notifySummary(applicationContext, posted)

            // Forget events that no longer exist (deleted, or date changed) so stored state stays small.
            val live = events.map { it.key }.toSet()
            prefs.notified = sent.filterTo(mutableSetOf()) { it.substringBefore('|') in live }
            prefs.forgetExcept(live)

            askForOdometer(app)
            WidgetUpdater.update(applicationContext)
            return Result.success()
        } finally {
            if (Reminders.isDaily(params)) Reminders.scheduleNext(applicationContext)
        }
    }

    /**
     * Once a month, for each vehicle with a service due by distance whose last reading is over
     * [ODO_STALE_DAYS] old, asks for a new reading.
     */
    private suspend fun askForOdometer(app: HomeVaultApp) {
        val month = YearMonth.now().toString()
        val asked = app.prefs.odometerAsked.filterTo(mutableSetOf()) { it.endsWith("|$month") }
        val services = app.repository.services.observeAll().first().groupBy { it.itemId }
        for (item in app.repository.items.observeAll().first()) {
            if (!item.category.fields.hasOdometer) continue
            val km = kmStatus(item, services[item.id].orEmpty()) ?: continue
            if ((km.kmLeft ?: 1) <= 0) continue // already past: the service reminder covers it
            val lastAt = km.last?.date
            if (lastAt != null && lastAt.daysFromToday() > -ODO_STALE_DAYS) continue
            if (asked.add("${item.id}|$month")) Reminders.notifyOdometer(applicationContext, item.id, item.name, km.dueKm)
        }
        app.prefs.odometerAsked = asked
    }

    private companion object {
        const val ODO_STALE_DAYS = 30
    }
}
