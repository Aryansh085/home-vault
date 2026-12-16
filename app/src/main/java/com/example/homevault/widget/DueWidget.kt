package com.example.homevault.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.homevault.HomeVaultApp
import com.example.homevault.MainActivity
import com.example.homevault.R
import com.example.homevault.data.DueEvent
import com.example.homevault.reminders.Reminders
import com.example.homevault.util.daysFromToday
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Home screen widget: the next few things due, soonest (and anything recently lapsed) first. */
class DueWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAsync(context)

    /** Resized: show as many rows as now fit. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refreshAsync(context)

    private fun refreshAsync(context: Context) {
        val app = context.applicationContext as HomeVaultApp
        val pending = goAsync()
        WidgetUpdater.scope.launch {
            try { runCatching { WidgetUpdater.refresh(app) } } finally { pending.finish() }
        }
    }
}

object WidgetUpdater {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Redraws every placed widget in the background. Cheap when none is placed. */
    fun update(context: Context) {
        val app = context.applicationContext as HomeVaultApp
        if (ids(app).isEmpty()) return
        scope.launch { runCatching { refresh(app) } }
    }

    private fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, DueWidget::class.java))

    suspend fun refresh(app: HomeVaultApp) {
        val ids = ids(app)
        if (ids.isEmpty()) return
        val done = app.prefs.done.value
        // The same window as the Home screen: lapsed in the last month, or due in the next three.
        val events = app.repository.dueEventsNow().filter { it.key !in done && it.date.daysFromToday() in -30..90 }
        val locked = app.lock.enabled.value
        val manager = AppWidgetManager.getInstance(app)
        ids.forEach { id -> manager.updateAppWidget(id, views(app, manager, id, events, locked)) }
    }

    private fun views(context: Context, manager: AppWidgetManager, id: Int, events: List<DueEvent>, locked: Boolean): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_due)
        v.setOnClickPendingIntent(R.id.widget_root, openIntent(context, null))
        v.removeAllViews(R.id.widget_rows)

        // With the app lock on, item names stay off the home screen, as on the lock screen.
        if (locked || events.isEmpty()) {
            v.setTextViewText(R.id.widget_title, context.getString(R.string.widget_title))
            v.setTextViewText(
                R.id.widget_empty,
                when {
                    events.isEmpty() -> "Nothing due in the next 90 days."
                    events.size == 1 -> "1 thing needs attention. Open HomeVault to see it."
                    else -> "${events.size} things need attention. Open HomeVault to see them."
                },
            )
            v.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            return v
        }

        val shown = events.take(rowsThatFit(manager, id))
        v.setTextViewText(
            R.id.widget_title,
            context.getString(R.string.widget_title) + if (events.size > shown.size) " · ${events.size}" else "",
        )
        v.setViewVisibility(R.id.widget_empty, View.GONE)
        shown.forEach { e ->
            val days = e.date.daysFromToday()
            val layout = when {
                days < 0 -> R.layout.widget_due_row_bad
                days <= 7 -> R.layout.widget_due_row_warn
                else -> R.layout.widget_due_row
            }
            val row = RemoteViews(context.packageName, layout)
            row.setTextViewText(R.id.row_name, e.itemName)
            row.setTextViewText(R.id.row_status, Reminders.title(e))
            row.setOnClickPendingIntent(R.id.row, openIntent(context, e.itemId))
            v.addView(R.id.widget_rows, row)
        }
        return v
    }

    /** Rows of about 41dp under a ~45dp title, for the widget's current height. */
    private fun rowsThatFit(manager: AppWidgetManager, id: Int): Int {
        val h = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 110
        return ((h - 45) / 41).coerceIn(1, 8)
    }

    /** Opens the item, or the app for null. Each target gets its own data uri so the intents stay distinct. */
    private fun openIntent(context: Context, itemId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse(if (itemId == null) "homevault://widget" else "homevault://widget/item/$itemId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (itemId != null) intent.putExtra(Reminders.EXTRA_ITEM_ID, itemId)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
