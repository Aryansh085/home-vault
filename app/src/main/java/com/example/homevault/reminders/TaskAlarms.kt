package com.example.homevault.reminders

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.homevault.HomeVaultApp
import com.example.homevault.MainActivity
import com.example.homevault.R
import com.example.homevault.data.Task
import com.example.homevault.data.alarmAt
import com.example.homevault.data.reminderDue
import com.example.homevault.data.startAt
import com.example.homevault.reminders.Reminders.applyPrivacy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/**
 * Planner reminders. Unlike the once-a-day check for due dates, each task gets its own alarm at
 * the minute it's due. Alarms don't survive a reboot or a clock change, so [rescheduleAll] runs
 * on app start and from [TaskRescheduleReceiver].
 */
@SuppressLint("MissingPermission") // every post goes through Reminders.canNotify
object TaskAlarms {
    const val CHANNEL = "tasks"
    const val EXTRA_TASK_DAY = "taskDay"
    const val SNOOZE_MINUTES = 10

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Planner task reminders", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "A reminder shortly before each task in your planner" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Whether alarms go off on the minute. Without it Android may deliver them several minutes late. */
    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Sets, moves or removes the alarm for [task] to match its current state. */
    fun schedule(context: Context, task: Task) {
        val app = context.applicationContext as HomeVaultApp
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context, task.id)
        val at = task.alarmAt(app.prefs.taskLead.value, System.currentTimeMillis())
        if (at == null) {
            am.cancel(pi)
            return
        }
        try {
            if (canBeExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            // Exact alarms were revoked between the check and the call.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(context: Context, taskId: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, taskId))
        NotificationManagerCompat.from(context).cancel(notificationId(taskId))
    }

    suspend fun rescheduleAll(context: Context) {
        val app = context.applicationContext as HomeVaultApp
        val yesterday = LocalDate.now().minusDays(1).toEpochDay()
        app.repository.tasks.timedFrom(yesterday).forEach { schedule(app, it) }
    }

    fun rescheduleAllAsync(context: Context) {
        val app = context.applicationContext as HomeVaultApp
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { rescheduleAll(app) }
    }

    /** Called when an alarm goes off: posts the reminder unless the task changed in the meantime. */
    internal suspend fun fire(context: Context, taskId: Long) {
        val app = context.applicationContext as HomeVaultApp
        val dao = app.repository.tasks
        val task = dao.get(taskId) ?: return
        val due = task.reminderDue(app.prefs.taskLead.value) ?: return
        // A leftover alarm from before the task was moved later; the right one is already set.
        if (due > System.currentTimeMillis() + 60_000) return
        dao.upsert(task.copy(remindedFor = due, snoozeUntil = null))
        notify(app, task)
    }

    private fun notify(context: Context, task: Task) {
        if (!Reminders.canNotify(context)) return
        val id = notificationId(task.id)
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_TASK_DAY, task.day)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = whenText(context, task)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(text, task.notes).filter { it.isNotBlank() }.joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .applyPrivacy(context)
            .addAction(0, "Snooze $SNOOZE_MINUTES min", actionIntent(context, ACTION_SNOOZE, task.id))
            .addAction(0, "Done", actionIntent(context, ACTION_DONE, task.id))
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    /** "Starts at 10:30 AM (in 10 min)", "Starts now", "Was due at 10:30 AM". */
    private fun whenText(context: Context, task: Task): String {
        val start = task.startAt() ?: return "Planned for today"
        val clock = formatClock(context, task.timeMinutes!!)
        val mins = Math.round((start - System.currentTimeMillis()) / 60_000.0)
        val day = LocalDate.ofEpochDay(task.day)
        val onDay = when (day) {
            LocalDate.now() -> ""
            LocalDate.now().plusDays(1) -> " tomorrow"
            LocalDate.now().minusDays(1) -> " yesterday"
            else -> " on " + day.format(DateTimeFormatter.ofPattern("d MMM"))
        }
        return when {
            mins > 0 -> "Starts at $clock$onDay (in ${minutesText(mins)})"
            mins == 0L -> "Starts now ($clock)"
            else -> "Was due at $clock$onDay"
        }
    }

    private fun minutesText(m: Long) = when {
        m < 60 -> "$m min"
        m % 60 == 0L -> if (m == 60L) "1 hour" else "${m / 60} hours"
        else -> "${m / 60} h ${m % 60} min"
    }

    internal suspend fun handleAction(context: Context, action: String, taskId: Long) {
        val app = context.applicationContext as HomeVaultApp
        val dao = app.repository.tasks
        val task = dao.get(taskId)
        NotificationManagerCompat.from(context).cancel(notificationId(taskId))
        if (task == null) return
        when (action) {
            ACTION_DONE -> {
                dao.upsert(task.copy(done = true, doneAt = System.currentTimeMillis(), snoozeUntil = null))
                cancel(context, taskId)
            }
            ACTION_SNOOZE -> {
                val snoozed = task.copy(snoozeUntil = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L)
                dao.upsert(snoozed)
                schedule(context, snoozed)
            }
        }
    }

    private fun notificationId(taskId: Long) = ("TASK:$taskId").hashCode()

    private fun alarmIntent(context: Context, taskId: Long): PendingIntent = PendingIntent.getBroadcast(
        context, taskId.toInt(),
        Intent(context, TaskAlarmReceiver::class.java).setAction(ACTION_FIRE).setData(Uri.parse("homevault-task:$taskId")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionIntent(context: Context, action: String, taskId: Long): PendingIntent = PendingIntent.getBroadcast(
        context, taskId.toInt(),
        Intent(context, TaskAlarmReceiver::class.java).setAction(action).setData(Uri.parse("homevault-task:$taskId")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal const val ACTION_FIRE = "com.example.homevault.task.FIRE"
    internal const val ACTION_DONE = "com.example.homevault.task.DONE"
    internal const val ACTION_SNOOZE = "com.example.homevault.task.SNOOZE"
}

/** Formats minutes-after-midnight in the phone's 12/24-hour style. */
fun formatClock(context: Context, minutes: Int): String {
    val at = LocalDate.now().atTime(minutes / 60, minutes % 60).atZone(ZoneId.systemDefault()).toInstant()
    return DateFormat.getTimeFormat(context).format(Date.from(at))
}

/** Task alarm went off, or a Done / Snooze button on its notification was tapped. */
class TaskAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart?.toLongOrNull() ?: return
        val action = intent.action ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (action == TaskAlarms.ACTION_FIRE) TaskAlarms.fire(context, id) else TaskAlarms.handleAction(context, action, id)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Alarms are cleared by a reboot or an app update, and go wrong when the clock or time zone changes. */
class TaskRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { TaskAlarms.rescheduleAll(context) } finally { pending.finish() }
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
