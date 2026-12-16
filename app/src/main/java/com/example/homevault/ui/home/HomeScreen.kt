package com.example.homevault.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Settings
import com.example.homevault.data.Task
import com.example.homevault.reminders.TaskAlarms
import com.example.homevault.ui.planner.TaskRow
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.IconButton
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.example.homevault.HomeVaultApp
import com.example.homevault.backup.AutoBackup
import com.example.homevault.ui.settings.rememberBackupActions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.example.homevault.reminders.Reminders
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.homevault.data.DueEvent
import com.example.homevault.data.DueKind
import com.example.homevault.data.Repository
import com.example.homevault.ui.EmptyState
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import com.example.homevault.util.money
import com.example.homevault.util.relative
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    val loaded: Boolean = false,
    val itemCount: Int = 0,
    val totalValue: Double = 0.0,
    /** Items whose warranty / policy / document is still valid. */
    val underWarranty: Int = 0,
    val activeAmcs: Int = 0,
    val upcoming: List<DueEvent> = emptyList(),
    val noteCount: Int = 0,
    val taskCount: Int = 0,
    /** Today's planner tasks, in time order. */
    val today: List<Task> = emptyList(),
)

class HomeViewModel(private val app: HomeVaultApp) : ViewModel() {
    private val repo: Repository = app.repository
    private val tasksToday = combine(
        repo.tasks.observeDay(LocalDate.now().toEpochDay()), repo.tasks.observeCount(),
    ) { today, count -> today to count }

    val state: StateFlow<HomeState> = combine(
        repo.items.observeAll(), repo.amcs.observeAll(), repo.dueEvents, repo.notes.observeAll(), tasksToday,
    ) { items, amcs, events, notes, (today, taskCount) ->
        HomeState(
            taskCount = taskCount,
            today = today,
            loaded = true,
            itemCount = items.size,
            totalValue = items.sumOf { it.price ?: 0.0 },
            underWarranty = items.count { (it.warrantyUntil?.daysFromToday() ?: -1) >= 0 },
            activeAmcs = amcs.groupBy { it.itemId }.count { (_, l) -> l.maxOf { it.endDate }.daysFromToday() >= 0 },
            // Recently lapsed things stay visible for a month so they are not missed.
            upcoming = events.filter { it.date.daysFromToday() in -30..90 },
            noteCount = notes.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun toggleDone(task: Task) = viewModelScope.launch {
        val t = if (task.done) task.copy(done = false, doneAt = null)
        else task.copy(done = true, doneAt = System.currentTimeMillis(), snoozeUntil = null)
        repo.tasks.upsert(t)
        if (t.done) TaskAlarms.cancel(app, t.id) else TaskAlarms.schedule(app, t)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenItem: (Long) -> Unit,
    onAddItem: () -> Unit,
    onAddNote: () -> Unit,
    onAddTask: () -> Unit,
    onSeeAlerts: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val onOpenPlanner = onOpenTasks
    val vm = appViewModel { HomeViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()

    val app = LocalContext.current.applicationContext as HomeVaultApp
    val backup = rememberBackupActions()
    val offerDismissed by app.prefs.restoreOfferDismissed.collectAsStateWithLifecycle()
    val restoredAt by app.prefs.restoredAt.collectAsStateWithLifecycle()
    val autoBackup by AutoBackup.status.collectAsStateWithLifecycle()
    // Restored onto a phone that already backs up weekly: nothing to suggest.
    LaunchedEffect(restoredAt, autoBackup.folder) { if (restoredAt != null && autoBackup.folder != null) app.prefs.clearRestored() }
    val empty = s.loaded && s.itemCount == 0 && s.noteCount == 0 && s.taskCount == 0
    val taskLead by app.prefs.taskLead.collectAsStateWithLifecycle()
    val offerRestore = empty && !offerDismissed && restoredAt == null
    val nudgeWeekly = restoredAt != null && autoBackup.folder == null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("HomeVault") },
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Settings") } },
            )
        },
    ) { padding ->
        if (empty) {
            Column(Modifier.padding(padding)) {
                if (offerRestore) RestoreOfferCard(backup.restore, app.prefs::dismissRestoreOffer, Modifier.padding(16.dp))
                if (nudgeWeekly) WeeklyBackupNudgeCard(backup.turnOnWeekly, app.prefs::clearRestored, Modifier.padding(16.dp))
                EmptyState(
                    Icons.Default.HomeWork,
                    "Your home, on record",
                    "Add an appliance, your car, an insurance policy or a licence. Keep the papers in one place, plan your day, and get a reminder before anything runs out.",
                    Modifier.weight(1f),
                )
                QuickAddRow(onAddItem, onAddNote, onAddTask, Modifier.padding(16.dp))
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (nudgeWeekly) item { WeeklyBackupNudgeCard(backup.turnOnWeekly, app.prefs::clearRestored) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Items", s.itemCount.toString(), Icons.Default.HomeWork, Modifier.weight(1f))
                    StatCard("Active cover", s.underWarranty.toString(), Icons.Default.VerifiedUser, Modifier.weight(1f))
                    StatCard("Active AMCs", s.activeAmcs.toString(), Icons.Default.Shield, Modifier.weight(1f))
                }
            }
            if (s.totalValue > 0) item {
                Text(
                    "Total recorded value: ${s.totalValue.money()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Today", Modifier.weight(1f))
                    TextButton(onClick = onOpenPlanner) { Text("My tasks") }
                }
            }
            if (s.today.isEmpty()) item {
                Card(Modifier.fillMaxWidth().clickable(onClick = onOpenPlanner)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Checklist, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Nothing planned for today. Tap to plan your day.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(s.today.take(TODAY_ROWS), key = { "t-${it.id}" }) { t ->
                TaskRow(t, taskLead, showDay = false, onToggle = { vm.toggleDone(t) }, onClick = onOpenPlanner)
            }
            if (s.today.size > TODAY_ROWS) item {
                TextButton(onClick = onOpenPlanner) { Text("${s.today.size - TODAY_ROWS} more today") }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Coming up", Modifier.weight(1f))
                    TextButton(onClick = onSeeAlerts) { Text("Alerts") }
                }
            }
            if (s.upcoming.isEmpty()) item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.EventAvailable, null, tint = StatusColors.ok)
                        Spacer(Modifier.width(12.dp))
                        Text("Nothing due in the next 90 days.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(s.upcoming, key = { it.key }) { DueRow(it) { onOpenItem(it.itemId) } }

            item { SectionTitle("Add") }
            item { QuickAddRow(onAddItem, onAddNote, onAddTask) }
        }
    }
}

/** Add item / Add note / Add task, side by side. */
@Composable
private fun QuickAddRow(onAddItem: () -> Unit, onAddNote: () -> Unit, onAddTask: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickAddButton("Add item", Icons.Default.Add, onAddItem, Modifier.weight(1f))
        QuickAddButton("Add note", Icons.AutoMirrored.Filled.NoteAdd, onAddNote, Modifier.weight(1f))
        QuickAddButton("Add task", Icons.Default.AddTask, onAddTask, Modifier.weight(1f))
    }
}

@Composable
private fun QuickAddButton(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        // Compact (one line, ~48dp tall) to leave room for a 300x250 banner below.
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1)
        }
    }
}

private const val TODAY_ROWS = 5

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 8.dp))
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        // Compact: icon and number share one line.
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DueRow(event: DueEvent, onClick: () -> Unit) {
    val days = event.date.daysFromToday()
    val color = when {
        days < 0 -> StatusColors.bad
        days <= 7 -> StatusColors.warn
        else -> MaterialTheme.colorScheme.primary
    }
    val icon = when (event.kind) {
        DueKind.WARRANTY -> Icons.Default.VerifiedUser
        DueKind.RENEWAL -> Icons.Default.Autorenew
        DueKind.EXPIRY -> Icons.Default.EventBusy
        DueKind.AMC -> Icons.Default.Shield
        DueKind.SERVICE -> Icons.Default.Handyman
    }
    val what = when {
        event.dueKm != null -> Reminders.title(event)
        days >= 0 -> "${event.kind.label} ${event.date.relative()}"
        event.kind == DueKind.SERVICE -> "Service overdue since ${event.date.asDate()}"
        event.kind == DueKind.AMC -> "AMC lapsed ${event.date.relative()}"
        event.kind == DueKind.RENEWAL -> "Lapsed ${event.date.relative()}"
        event.kind == DueKind.EXPIRY -> "Expired ${event.date.relative()}"
        else -> "Warranty ended ${event.date.relative()}"
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.12f), modifier = Modifier.size(40.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.padding(9.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(event.itemName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(what, style = MaterialTheme.typography.bodySmall, color = color)
            }
            Text(event.date.asDate(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
