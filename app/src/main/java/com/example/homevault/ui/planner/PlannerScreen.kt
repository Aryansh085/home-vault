package com.example.homevault.ui.planner

import com.example.homevault.data.PAST_DATE_MESSAGE
import com.example.homevault.util.AppConfig
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Task
import com.example.homevault.data.reminderText
import com.example.homevault.data.leadMinutes
import com.example.homevault.reminders.TaskAlarms
import com.example.homevault.reminders.formatClock
import com.example.homevault.ui.appViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModel(private val app: HomeVaultApp, initialDay: Long) : ViewModel() {
    private val dao = app.repository.tasks

    /** Today's epoch day. The tasks tab stays alive for a long time, so this moves on at midnight. */
    val today = MutableStateFlow(LocalDate.now().toEpochDay())

    val day = MutableStateFlow(initialDay)

    init {
        viewModelScope.launch {
            while (true) {
                val now = LocalDateTime.now()
                delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 1_000)
                refreshToday()
            }
        }
    }

    /** Re-reads the date (at midnight, and on coming back to the screen: the clock or time zone may have changed). */
    fun refreshToday() {
        val now = LocalDate.now().toEpochDay()
        val was = today.value
        if (now == was) return
        // Someone looking at "today" keeps looking at today.
        if (day.value == was) day.value = now
        today.value = now
    }

    val tasks: StateFlow<List<Task>?> = day.flatMapLatest { dao.observeDay(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Unfinished tasks per day, for the dots on the day strip. */
    val openPerDay: StateFlow<Map<Long, Int>> = combine(today, day) { t, d -> stripRange(t, d) }.distinctUntilChanged().flatMapLatest { range ->
        dao.observeBetween(range.first, range.last).map { list -> list.filter { !it.done }.groupingBy { it.day }.eachCount() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val earlier: StateFlow<List<Task>> = today.flatMapLatest { dao.observeUnfinishedBefore(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(task: Task) = viewModelScope.launch {
        // An edit replaces any snooze: the new time decides when to remind.
        val t = task.copy(title = task.title.trim(), notes = task.notes.trim(), snoozeUntil = null)
        val saved = if (t.id == 0L) t.copy(id = dao.insert(t)) else t.also { dao.upsert(it) }
        TaskAlarms.schedule(app, saved)
    }

    fun toggleDone(task: Task) = viewModelScope.launch {
        val t = if (task.done) task.copy(done = false, doneAt = null)
        else task.copy(done = true, doneAt = System.currentTimeMillis(), snoozeUntil = null)
        dao.upsert(t)
        if (t.done) TaskAlarms.cancel(app, t.id) else TaskAlarms.schedule(app, t)
    }

    fun delete(task: Task) = viewModelScope.launch {
        dao.delete(task)
        TaskAlarms.cancel(app, task.id)
    }

    fun undoDelete(task: Task) = viewModelScope.launch {
        dao.insert(task)
        TaskAlarms.schedule(app, task)
    }

    fun moveEarlierToToday() = viewModelScope.launch {
        refreshToday()
        dao.moveUnfinishedTo(today.value)
        TaskAlarms.rescheduleAll(app)
    }
}

/**
 * The days on the strip: 30 days back to 30 days ahead, stretched to include [day] if a reminder opened
 * one further out.
 */
fun stripRange(today: Long, day: Long): LongRange = minOf(today - AppConfig.TASK_STRIP_DAYS, day)..maxOf(today + AppConfig.TASK_STRIP_DAYS, day)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/** [onBack] null = shown as a bottom-bar tab (no back arrow). [startAdding] opens "Add task" straight away. */
fun PlannerScreen(initialDay: Long?, onBack: (() -> Unit)?, startAdding: Boolean = false) {
    val context = LocalContext.current
    val app = context.applicationContext as HomeVaultApp
    val vm = appViewModel { PlannerViewModel(it, initialDay ?: LocalDate.now().toEpochDay()) }
    val today by vm.today.collectAsStateWithLifecycle()
    val day by vm.day.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val openPerDay by vm.openPerDay.collectAsStateWithLifecycle()
    val earlier by vm.earlier.collectAsStateWithLifecycle()
    val defaultLead by app.prefs.taskLead.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<Task?>(null) }
    var adding by rememberSaveable { mutableStateOf(startAdding) }
    /** The name chosen in the picker; null while the picker is showing. */
    var addTitle by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Re-read when coming back from system settings.
    var exact by remember { mutableStateOf(TaskAlarms.canBeExact(context)) }
    var notificationsOn by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        exact = TaskAlarms.canBeExact(context)
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose {}
    }

    // Adding is two steps: pick a ready-made task (or Other), then fill in the details.
    if (adding && addTitle == null) {
        TaskTypePicker(onPick = { addTitle = it }, onDismiss = { adding = false })
    }
    addTitle?.let { title ->
        if (adding) TaskDialog(
            initial = Task(title = title, day = day),
            defaultLead = defaultLead,
            onSave = { vm.save(it); adding = false; addTitle = null },
            onDelete = null,
            onDismiss = { adding = false; addTitle = null },
        )
    }
    editing?.let { t ->
        TaskDialog(
            initial = t,
            defaultLead = defaultLead,
            onSave = { vm.save(it); editing = null },
            onDelete = {
                editing = null
                vm.delete(t)
                scope.launch {
                    if (snackbar.showSnackbar("Task deleted", "Undo", withDismissAction = true) == SnackbarResult.ActionPerformed) vm.undoDelete(t)
                }
            },
            onDismiss = { editing = null },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My tasks") },
                navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (day != today) TextButton(onClick = { vm.day.value = today }) { Text("Today") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    vm.refreshToday()
                    if (day < vm.today.value) {
                        // The day has passed: say so, and offer a day that works.
                        scope.launch {
                            val r = snackbar.showSnackbar(PAST_DATE_MESSAGE, "Go to today", withDismissAction = true)
                            if (r == SnackbarResult.ActionPerformed) vm.day.value = vm.today.value
                        }
                    } else {
                        adding = true
                    }
                },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add task") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { DayStrip(day, today, openPerDay) { vm.day.value = it } }

            if (!notificationsOn) item {
                SetupCard(Icons.Default.NotificationsOff, "Notifications are off", "Task reminders can't reach you until notifications are allowed.", "Allow") {
                    app.lock.expectReturn()
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            } else if (!exact && Build.VERSION.SDK_INT >= 31) item {
                SetupCard(Icons.Default.AlarmOff, "Reminders may be late", "Android can hold back reminders by a few minutes. Allow alarms & reminders so they arrive on time.", "Allow") {
                    app.lock.expectReturn()
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }

            item {
                Text(dayTitle(day, today), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
            }

            val list = tasks
            if (list != null && list.isEmpty()) item {
                Text(
                    if (day < today) "Nothing was planned for this day." else "Nothing planned yet. Tap Add task to plan this day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            items(list.orEmpty(), key = { it.id }) { t ->
                TaskRow(t, defaultLead, showDay = false, onToggle = { vm.toggleDone(t) }, onClick = { editing = t })
            }

            if (day == today && earlier.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Not done earlier", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.moveEarlierToToday() }) { Text("Move all to today") }
                    }
                }
                items(earlier, key = { "e-${it.id}" }) { t ->
                    TaskRow(t, defaultLead, showDay = true, onToggle = { vm.toggleDone(t) }, onClick = { editing = t })
                }
            }
        }
    }
}

private fun dayTitle(day: Long, today: Long): String {
    val date = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    return when (day - today) {
        0L -> "Today · $date"
        1L -> "Tomorrow · $date"
        -1L -> "Yesterday · $date"
        else -> date
    }
}

/** A swipeable row of days from a month ago to a month ahead; the month name follows the scroll. */
@Composable
private fun DayStrip(day: Long, today: Long, openPerDay: Map<Long, Int>, onPick: (Long) -> Unit) {
    val range = stripRange(today, day)
    val days = remember(range) { range.toList() }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (days.indexOf(day) - 3).coerceAtLeast(0))
    // Keep the chosen day in view, a little in from the left edge.
    LaunchedEffect(day) {
        val i = days.indexOf(day)
        val visible = state.layoutInfo.visibleItemsInfo
        val inView = visible.size > 2 && i in (visible.first().index + 1) until visible.last().index
        if (i >= 0 && !inView) state.animateScrollToItem((i - 3).coerceAtLeast(0))
    }
    val shownMonth by remember(days) {
        derivedStateOf { LocalDate.ofEpochDay(days[(state.firstVisibleItemIndex + 3).coerceAtMost(days.lastIndex)]) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            shownMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(days, key = { it }) { d -> DayCell(d, selected = d == day, today = today, open = (openPerDay[d] ?: 0) > 0) { onPick(d) } }
        }
    }
}

@Composable
private fun DayCell(d: Long, selected: Boolean, today: Long, open: Boolean, onClick: () -> Unit) {
    val date = LocalDate.ofEpochDay(d)
    val colors = MaterialTheme.colorScheme
    val past = d < today && !selected
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primary else colors.surfaceContainer,
        contentColor = when {
            selected -> colors.onPrimary
            past -> colors.onSurface.copy(alpha = 0.55f)
            else -> colors.onSurface
        },
        border = if (d == today && !selected) BorderStroke(1.5.dp, colors.primary) else null,
        modifier = Modifier.width(50.dp),
    ) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // The 1st of a month shows the month instead of the weekday, so the change is easy to spot.
            val top = if (date.dayOfMonth == 1) date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            Text(top, style = MaterialTheme.typography.labelSmall, fontWeight = if (date.dayOfMonth == 1) FontWeight.Bold else null)
            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = if (d == today) FontWeight.Bold else null)
            Box(
                Modifier.padding(top = 3.dp).size(5.dp).background(
                    if (!open) androidx.compose.ui.graphics.Color.Transparent else if (selected) colors.onPrimary else colors.primary,
                    CircleShape,
                ),
            )
        }
    }
}

@Composable
fun TaskRow(task: Task, defaultLead: Int, showDay: Boolean, onToggle: () -> Unit, onClick: () -> Unit) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = task.done, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val parts = buildList {
                    if (showDay) add(LocalDate.ofEpochDay(task.day).format(DateTimeFormatter.ofPattern("EEE, d MMM")))
                    val time = task.timeMinutes
                    if (time == null) add("Anytime") else {
                        add(formatClock(context, time))
                        if (!task.done) add(task.leadMinutes(defaultLead)?.let(::reminderText) ?: "No reminder")
                    }
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SetupCard(icon: ImageVector, title: String, body: String, action: String, onAction: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onAction) { Text(action) }
            }
        }
    }
}
