package com.example.homevault

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.example.homevault.reminders.Reminders
import com.example.homevault.ui.HomeVaultNav
import com.example.homevault.ui.theme.HomeVaultTheme

class MainActivity : ComponentActivity() {
    /** Item to open, set when the app is launched from a reminder notification. */
    private val openItem = mutableStateOf<Long?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readIntent(intent)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            HomeVaultTheme {
                HomeVaultNav(openItemId = openItem.value, onOpened = { openItem.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val id = intent?.getLongExtra(Reminders.EXTRA_ITEM_ID, -1L) ?: -1L
        if (id > 0) openItem.value = id
    }
}
