package com.example.homevault.ui.alerts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Alert
import com.example.homevault.data.DueKind
import com.example.homevault.reminders.Reminders
import com.example.homevault.ui.EmptyState
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.asDate

val DueKind.icon: ImageVector
    get() = when (this) {
        DueKind.WARRANTY -> Icons.Default.VerifiedUser
        DueKind.RENEWAL -> Icons.Default.Autorenew
        DueKind.EXPIRY -> Icons.Default.EventBusy
        DueKind.AMC -> Icons.Default.Shield
        DueKind.SERVICE -> Icons.Default.Handyman
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(onOpenItem: (Long) -> Unit) {
    val app = LocalContext.current.applicationContext as HomeVaultApp
    val alerts by remember { app.repository.alerts(app.prefs) }.collectAsStateWithLifecycle(initialValue = null)

    Scaffold(topBar = { TopAppBar(title = { Text("Alerts") }) }) { padding ->
        val all = alerts ?: return@Scaffold
        if (all.isEmpty()) {
            EmptyState(
                Icons.Default.NotificationsNone,
                "All clear",
                "Nothing needs attention. Renewals, expiries and services show up here as they come due.",
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        val (snoozed, active) = all.partition { it.snoozedUntil != null }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (active.isNotEmpty()) item { Section("Needs attention") }
            items(active, key = { it.event.key }) { a ->
                AlertRow(
                    a,
                    onOpen = { onOpenItem(a.event.itemId) },
                    onDone = { app.prefs.markDone(a.event.key) },
                    onSnooze = { days -> app.prefs.snooze(a.event.key, Reminders.snoozeUntil(days)) },
                )
            }
            if (snoozed.isNotEmpty()) item { Section("Snoozed") }
            items(snoozed, key = { "z-" + it.event.key }) { a ->
                AlertRow(
                    a,
                    onOpen = { onOpenItem(a.event.itemId) },
                    onDone = { app.prefs.markDone(a.event.key) },
                    onSnooze = null,
                    onUnsnooze = { app.prefs.clearSnooze(a.event.key) },
                )
            }
            item {
                Text(
                    "Done hides an alert for that date. Change a date (e.g. after renewing) and it comes back for the new one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun AlertRow(
    alert: Alert,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onSnooze: ((Long) -> Unit)?,
    onUnsnooze: (() -> Unit)? = null,
) {
    val e = alert.event
    val color = when {
        alert.snoozedUntil != null -> StatusColors.muted
        alert.daysLeft < 0 -> StatusColors.bad
        alert.daysLeft <= 7 -> StatusColors.warn
        else -> MaterialTheme.colorScheme.primary
    }
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = color.copy(alpha = 0.14f), modifier = Modifier.size(40.dp)) {
                    Icon(e.kind.icon, null, tint = color, modifier = Modifier.padding(9.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.itemName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Reminders.title(e), style = MaterialTheme.typography.bodySmall, color = color)
                    Text(
                        alert.snoozedUntil?.let { "Snoozed until ${it.asDate()}" } ?: e.date.asDate(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (onSnooze != null) {
                    Box {
                        TextButton(onClick = { menu = true }) {
                            Icon(Icons.Default.Snooze, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Snooze")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            listOf(1L to "1 day", 3L to "3 days", 7L to "1 week").forEach { (d, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; onSnooze(d) })
                            }
                        }
                    }
                }
                if (onUnsnooze != null) TextButton(onClick = onUnsnooze) { Text("Wake now") }
                TextButton(onClick = onDone) {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Done")
                }
            }
        }
    }
}
