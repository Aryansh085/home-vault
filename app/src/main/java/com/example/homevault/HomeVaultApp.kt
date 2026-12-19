package com.example.homevault

import android.app.Application
import com.example.homevault.backup.AutoBackup
import com.example.homevault.data.AppDatabase
import com.example.homevault.data.Prefs
import com.example.homevault.data.Repository
import com.example.homevault.reminders.Reminders
import com.example.homevault.reminders.TaskAlarms
import com.example.homevault.security.AppLock
import com.example.homevault.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class HomeVaultApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var repository: Repository
        private set
    lateinit var prefs: Prefs
        private set
    lateinit var lock: AppLock
        private set

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.build(this)
        repository = Repository(this, db)
        prefs = Prefs(this)
        lock = AppLock(this)
        Reminders.createChannel(this)
        Reminders.scheduleDaily(this)
        TaskAlarms.createChannel(this)
        TaskAlarms.rescheduleAllAsync(this)
        AutoBackup.ensureScheduled(this)
        // Tasks are kept for a month; the daily reminder check also clears them on days the app isn't opened.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            repository.deleteOldTasks()
            // Repairs file paths after a restore, and clears out files nothing uses.
            runCatching { repository.tidyVault() }
        }
        keepWidgetCurrent()
    }

    /** Redraws the home screen widget whenever what it shows could have changed. */
    private fun keepWidgetCurrent() {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(repository.dueEvents, prefs.done, lock.enabled) { events, done, locked -> Triple(events, done, locked) }
                .distinctUntilChanged()
                .collect { WidgetUpdater.update(this@HomeVaultApp) }
        }
    }
}
