package com.example.homevault.ui.settings

import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Palette
import com.example.homevault.reminders.TaskAlarms
import com.example.homevault.data.leadLabel
import com.example.homevault.data.taskLeadOptions
import android.os.Build
import android.net.Uri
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Card
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.fragment.app.FragmentActivity
import com.example.homevault.security.askScreenLock
import com.example.homevault.security.openScreenLockSettings
import com.example.homevault.security.screenLockAvailable
import com.example.homevault.ui.theme.StatusColors
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.homevault.data.DueKind
import com.example.homevault.ui.alerts.icon
import com.example.homevault.ui.daysLabel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.homevault.data.ThemeColor
import com.example.homevault.data.ThemeMode
import com.example.homevault.ui.theme.LocalDarkTheme
import com.example.homevault.ui.theme.dynamicColorAvailable
import com.example.homevault.ui.theme.swatch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = (context.applicationContext as HomeVaultApp).prefs
    val on by prefs.remindersOn.collectAsStateWithLifecycle()
    val lead by prefs.leadDays.collectAsStateWithLifecycle()
    val time by prefs.reminderTime.collectAsStateWithLifecycle()
    var pickTime by remember { mutableStateOf(false) }
    // Re-read when coming back from system settings.
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleResumeEffect(Unit) {
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose {}
    }

    if (pickTime) {
        TimeDialog(time.first, time.second, onDismiss = { pickTime = false }) { h, m ->
            prefs.setReminderTime(h, m)
            Reminders.scheduleDaily(context, replace = true)
            pickTime = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!allowed) NotificationsOffCard()
            AppearanceCard()
            AppLockCard()
            BackupCard()

            SettingsSection(
                "Reminders",
                if (on) "On · at ${formatTime(time.first, time.second)}" else "Off",
                Icons.Default.NotificationsActive,
                SectionColors.reminders,
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Send reminders", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Warranties, insurance renewals, document expiry, AMCs and services",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = on, onCheckedChange = prefs::setRemindersOn)
                    }
                    if (on) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Notify at", style = MaterialTheme.typography.bodyLarge)
                                Text("Time of day reminders arrive", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { pickTime = true }) {
                                Text(formatTime(time.first, time.second), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        HorizontalDivider()
                        Text("Remind me before, by default", style = MaterialTheme.typography.labelLarge)
                        DueKind.entries.forEach { kind ->
                            LeadRow(kind, lead.getValue(kind)) { prefs.setLeadDays(kind, it) }
                        }
                        Text(
                            "Each item, AMC and service can override this (or turn it off) from its own edit screen. " +
                                "You also get a reminder a week before, the day before, and once if it lapses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                if (!Reminders.notifyTest(context)) {
                                    Toast.makeText(context, "Notifications are blocked for HomeVault", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Test notification") }
                            OutlinedButton(onClick = {
                                Reminders.checkNow(context)
                                Toast.makeText(context, "Checking for anything due…", Toast.LENGTH_SHORT).show()
                            }) { Text("Check now") }
                        }
                    }
                }
            }

            PlannerCard()

            SettingsSection("Your data", "Stays on this phone", Icons.Default.PrivacyTip, SectionColors.data) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Everything is stored on this phone; HomeVault has no account or server. Labels and invoices are read on the device.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** Shown first when notifications are blocked: no reminder can arrive until they're allowed. */
@Composable
private fun NotificationsOffCard() {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Notifications are off", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                "Turn on notifications for HomeVault so reminders can reach you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Button(onClick = {
                (context.applicationContext as HomeVaultApp).lock.expectReturn()
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }) { Text("Open notification settings") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppearanceCard() {
    val prefs = (LocalContext.current.applicationContext as HomeVaultApp).prefs
    val mode by prefs.themeMode.collectAsStateWithLifecycle()
    val color by prefs.themeColor.collectAsStateWithLifecycle()
    val pureBlack by prefs.pureBlack.collectAsStateWithLifecycle()
    val largeText by prefs.largeText.collectAsStateWithLifecycle()
    val dark = LocalDarkTheme.current

    val look = listOfNotNull(mode.label, color.label, "Pure black".takeIf { pureBlack && dark }, "Larger text".takeIf { largeText })
    SettingsSection("Appearance", look.joinToString(" · "), Icons.Default.Palette, SectionColors.appearance) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = { prefs.setThemeMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(m.label) }
                }
            }

            Text("Colour", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeColor.entries
                    .filter { it != ThemeColor.WALLPAPER || dynamicColorAvailable }
                    .forEach { c -> Swatch(c, selected = color == c, dark = dark) { prefs.setThemeColor(c) } }
            }

            if (mode != ThemeMode.LIGHT) {
                // The whole row is the switch: a bigger, easier target.
                Row(Modifier.toggleable(pureBlack, role = Role.Switch, onValueChange = prefs::setPureBlack), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pure black", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Black background in dark mode. Easier on OLED batteries.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = pureBlack, onCheckedChange = null)
                }
            }
            Row(Modifier.toggleable(largeText, role = Role.Switch, onValueChange = prefs::setLargeText), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Larger text", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Makes all the writing in HomeVault bigger and easier to read.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = largeText, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun Swatch(color: ThemeColor, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(4.dp),
    ) {
        val fill = if (color == ThemeColor.WALLPAPER) MaterialTheme.colorScheme.surfaceVariant else color.swatch(dark)
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(fill)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                color == ThemeColor.WALLPAPER -> Icon(Icons.Default.Wallpaper, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                selected -> Icon(Icons.Default.Check, "Selected", tint = if (dark) Color.Black else Color.White)
            }
        }
        Text(color.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Default reminder for planner tasks, and whether Android lets those reminders arrive on the minute. */
@Composable
private fun PlannerCard() {
    val context = LocalContext.current
    val app = context.applicationContext as HomeVaultApp
    val lead by app.prefs.taskLead.collectAsStateWithLifecycle()
    var exact by remember { mutableStateOf(TaskAlarms.canBeExact(context)) }
    LifecycleResumeEffect(Unit) {
        exact = TaskAlarms.canBeExact(context)
        onPauseOrDispose {}
    }
    var open by remember { mutableStateOf(false) }
    SettingsSection("My tasks", "Remind ${leadLabel(lead).lowercase()}", Icons.Default.Checklist, SectionColors.planner) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Task reminder", style = MaterialTheme.typography.bodyLarge)
                    Text("For tasks with a time. Each task can change it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    TextButton(onClick = { open = true }) { Text(leadLabel(lead)) }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        taskLeadOptions.forEach { m ->
                            DropdownMenuItem(text = { Text(leadLabel(m)) }, onClick = {
                                open = false
                                app.prefs.setTaskLead(m)
                                TaskAlarms.rescheduleAllAsync(context)
                            })
                        }
                    }
                }
            }
            if (!exact && Build.VERSION.SDK_INT >= 31) {
                Text(
                    "Android may deliver task reminders a few minutes late. Allow alarms & reminders for HomeVault so they arrive on time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = {
                    app.lock.expectReturn()
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }) { Text("Allow on-time reminders") }
            }
        }
    }
}

private fun formatTime(h: Int, m: Int): String =
    LocalTime.of(h, m).format(DateTimeFormatter.ofPattern("h:mm a"))

@Composable
private fun LeadRow(kind: DueKind, days: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(kind.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(kind.settingLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { open = true }) { Text(daysLabel(days)) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                listOf(1, 3, 7, 15, 30, 45, 60, 90).forEach { d ->
                    DropdownMenuItem(text = { Text(daysLabel(d)) }, onClick = { open = false; onChange(d) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notify at") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- App lock --------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppLockCard() {
    val context = LocalContext.current
    val activity = context as FragmentActivity
    val lock = (context.applicationContext as HomeVaultApp).lock
    val enabled by lock.enabled.collectAsStateWithLifecycle()
    val autoLock by lock.autoLockMs.collectAsStateWithLifecycle()
    var noScreenLock by remember { mutableStateOf(false) }

    val lockSummary = if (!enabled) "Off" else when (autoLock) {
        0L -> "On · locks as soon as you leave"
        60_000L -> "On · locks after 1 minute"
        else -> "On · locks after 5 minutes"
    }
    SettingsSection("App lock", lockSummary, Icons.Default.Lock, SectionColors.lock) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Use app lock", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Ask for your phone's screen lock (PIN, pattern, password, fingerprint or face) when HomeVault opens",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { on ->
                    when {
                        !screenLockAvailable(context) -> noScreenLock = true
                        // Prove it's the owner both to turn it on and to turn it off.
                        on -> askScreenLock(activity, lock, "Turn on app lock", "Confirm it's you") { lock.setEnabled(true) }
                        else -> askScreenLock(activity, lock, "Turn off app lock", "Confirm it's you") { lock.setEnabled(false) }
                    }
                })
            }
            if (enabled) {
                Text("Lock again after leaving the app", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0L to "Immediately", 60_000L to "1 minute", 300_000L to "5 minutes").forEach { (ms, label) ->
                        FilterChip(selected = autoLock == ms, onClick = { lock.setAutoLock(ms) }, label = { Text(label) })
                    }
                }
                Text(
                    "To change how you unlock, change your phone's screen lock in Android settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (noScreenLock) {
        AlertDialog(
            onDismissRequest = { noScreenLock = false },
            title = { Text("No screen lock") },
            text = { Text("App lock uses your phone's screen lock. Set a PIN, pattern or password for your phone first, then turn this on.") },
            confirmButton = {
                TextButton(onClick = {
                    noScreenLock = false
                    lock.expectReturn()
                    openScreenLockSettings(context)
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { noScreenLock = false }) { Text("Cancel") } },
        )
    }
}
