package com.example.homevault

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import com.example.homevault.security.LockScreen
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.data.ThemeMode
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.example.homevault.reminders.Reminders
import com.example.homevault.reminders.TaskAlarms
import com.example.homevault.ui.HomeVaultNav
import com.example.homevault.ui.theme.HomeVaultTheme

/** FragmentActivity (not just ComponentActivity) because the fingerprint prompt needs it. */
class MainActivity : FragmentActivity() {
    /** Item to open, set when the app is launched from a reminder notification. */
    private val openItem = mutableStateOf<Long?>(null)
    private val openAlerts = mutableStateOf(false)
    /** Planner day (epoch day) to open, from a task reminder. */
    private val openTaskDay = mutableStateOf<Long?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readIntent(intent)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)

        val prefs = (application as HomeVaultApp).prefs
        setContent {
            val mode by prefs.themeMode.collectAsStateWithLifecycle()
            val color by prefs.themeColor.collectAsStateWithLifecycle()
            val pureBlack by prefs.pureBlack.collectAsStateWithLifecycle()
            val largeText by prefs.largeText.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status/navigation bar icons follow the app's theme, not just the system setting.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            val lock = (application as HomeVaultApp).lock
            val locked by lock.locked.collectAsStateWithLifecycle()
            val lockOn by lock.enabled.collectAsStateWithLifecycle()
            // Keep the app's contents out of the recent-apps preview while a lock is set (Android 13+).
            LaunchedEffect(lockOn) { if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!lockOn) }
            HomeVaultTheme(mode = mode, color = color, pureBlack = pureBlack, largeText = largeText) {
                // The lock is drawn over the app rather than replacing it, so in-progress work
                // (e.g. a photo being taken) survives a lock/unlock.
                Box {
                    HomeVaultNav(
                        openItemId = openItem.value,
                        openAlerts = openAlerts.value,
                        openTaskDay = openTaskDay.value,
                        onOpened = { openItem.value = null; openAlerts.value = false; openTaskDay.value = null },
                    )
                    if (locked) LockScreen(lock)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as HomeVaultApp).lock.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        // Rotation etc. recreate the activity without leaving the app; don't count those.
        if (!isChangingConfigurations) (application as HomeVaultApp).lock.onAppBackgrounded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val id = intent?.getLongExtra(Reminders.EXTRA_ITEM_ID, -1L) ?: -1L
        if (id > 0) openItem.value = id
        if (intent?.getBooleanExtra(Reminders.EXTRA_OPEN_ALERTS, false) == true) openAlerts.value = true
        if (intent?.hasExtra(TaskAlarms.EXTRA_TASK_DAY) == true) openTaskDay.value = intent.getLongExtra(TaskAlarms.EXTRA_TASK_DAY, 0)
    }
}
