package com.example.homevault

import android.app.Application
import com.example.homevault.backup.AutoBackup
import com.example.homevault.data.AppDatabase
import com.example.homevault.data.Prefs
import com.example.homevault.data.Repository
import com.example.homevault.reminders.Reminders
import com.example.homevault.security.AppLock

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
        AutoBackup.ensureScheduled(this)
    }
}
