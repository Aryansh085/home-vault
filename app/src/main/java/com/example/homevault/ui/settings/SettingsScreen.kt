package com.example.homevault.ui.settings

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.HomeVaultApp
import com.example.homevault.reminders.Reminders

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val prefs = (context.applicationContext as HomeVaultApp).prefs
    val on by prefs.remindersOn.collectAsStateWithLifecycle()
    val lead by prefs.leadDays.collectAsStateWithLifecycle()
    val allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reminders", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Warranty expiry, AMC renewals and service due dates",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = on, onCheckedChange = prefs::setRemindersOn)
                    }
                    if (on) {
                        Text("First reminder", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(7, 15, 30, 60, 90).forEach { d ->
                                FilterChip(selected = lead == d, onClick = { prefs.setLeadDays(d) }, label = { Text("$d days before") })
                            }
                        }
                        Text(
                            "After that you get another reminder a week before and the day before.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = {
                            Reminders.checkNow(context)
                            Toast.makeText(context, "Checking for anything due…", Toast.LENGTH_SHORT).show()
                        }) { Text("Check now") }
                    }
                }
            }

            if (!allowed) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notifications are off", style = MaterialTheme.typography.titleMedium)
                        Text("Turn on notifications for HomeVault so reminders can reach you.", style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }) { Text("Open notification settings") }
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Your data", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Everything is stored on this phone; HomeVault has no account or server. Labels and invoices are read on the device.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
