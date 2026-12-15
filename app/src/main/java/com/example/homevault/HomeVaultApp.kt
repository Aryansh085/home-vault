package com.example.homevault

import android.app.Application
import com.example.homevault.data.AppDatabase
import com.example.homevault.data.Prefs
import com.example.homevault.data.Repository
import com.example.homevault.reminders.Reminders

class HomeVaultApp : Application() {
    lateinit var repository: Repository
        private set
    lateinit var prefs: Prefs
        private set

    override fun onCreate() {
        super.onCreate()
        repository = Repository(this, AppDatabase.build(this))
        prefs = Prefs(this)
        Reminders.createChannel(this)
        Reminders.scheduleDaily(this)
    }
}
