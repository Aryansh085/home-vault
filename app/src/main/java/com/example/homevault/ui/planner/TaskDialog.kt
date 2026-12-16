package com.example.homevault.ui.planner

import com.example.homevault.data.pastDateProblem
import androidx.compose.runtime.mutableLongStateOf
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.homevault.data.REMIND_OFF
import com.example.homevault.data.Task
import com.example.homevault.data.leadLabel
import com.example.homevault.data.taskLeadOptions
import com.example.homevault.reminders.formatClock
import com.example.homevault.ui.DateField
import com.example.homevault.ui.TextInput
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.toLocalDate
import com.example.homevault.util.toMillis
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDialog(initial: Task, defaultLead: Int, onSave: (Task) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val isNew = initial.id == 0L
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var day by rememberSaveable { mutableLongStateOf(initial.day) }
    var time by rememberSaveable { mutableStateOf(initial.timeMinutes) }
    var remind by rememberSaveable { mutableStateOf(initial.remindMinutes) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val dateProblem = pastDateProblem(day, LocalDate.now().toEpochDay(), initial.day.takeIf { !isNew })
    // A ready-made task already has its name: no keyboard needed, go straight to the time.
    LaunchedEffect(Unit) { if (isNew && initial.title.isEmpty()) focus.requestFocus() }

    if (pickTime) {
        // New times start at the next whole hour.
        val start = time ?: ((LocalTime.now().hour + 1) % 24) * 60
        TaskTimeDialog(start, onDismiss = { pickTime = false }) { time = it; pickTime = false }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add task" else "Edit task") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = null },
                    label = { Text("What do you need to do? *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.focusRequester(focus),
                )
                DateField(LocalDate.ofEpochDay(day).toMillis(), { it?.let { m -> day = m.toLocalDate().toEpochDay() } }, "Day")
                dateProblem?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodyMedium) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickTime = true }) {
                        Icon(Icons.Default.Schedule, null)
                        Spacer(Modifier.width(8.dp))
                        Text(time?.let { formatClock(context, it) } ?: "Add a time")
                    }
                    if (time != null) IconButton(onClick = { time = null }) { Icon(Icons.Default.Close, "Remove time") }
                }
                if (time == null) {
                    Text(
                        "Without a time, the task stays on the day's list with no reminder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("Remind me", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = remind == null, onClick = { remind = null }, label = { Text("Default (${leadLabel(defaultLead)})") })
                        taskLeadOptions.filter { it != defaultLead }.forEach { m ->
                            FilterChip(selected = remind == m, onClick = { remind = m }, label = { Text(leadLabel(m)) })
                        }
                        FilterChip(selected = remind == REMIND_OFF, onClick = { remind = REMIND_OFF }, label = { Text("Off") })
                    }
                }
                TextInput(notes, { notes = it }, "Notes", singleLine = false)
                error?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodySmall) }
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete this task", color = StatusColors.bad) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isBlank()) {
                    error = "Enter what you need to do."
                } else {
                    onSave(initial.copy(title = title, day = day, timeMinutes = time, remindMinutes = remind, notes = notes))
                }
            }, enabled = dateProblem == null) { Text("Save") } // a past date is explained under the date
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskTimeDialog(minutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = minutes / 60,
        initialMinute = minutes % 60,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start time") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
