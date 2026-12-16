package com.example.homevault.ui.items

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.homevault.data.Amc
import com.example.homevault.data.DocType
import com.example.homevault.data.ServiceRecord
import com.example.homevault.ui.DateField
import com.example.homevault.ui.ReminderChoice
import com.example.homevault.ui.MoneyInput
import com.example.homevault.ui.TextInput
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.plain
import com.example.homevault.util.plusMonths
import com.example.homevault.util.toAmount
import com.example.homevault.util.todayMillis

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocTypeDialog(onSave: (DocType, String) -> Unit, onDismiss: () -> Unit, types: List<DocType> = DocType.entries) {
    var type by rememberSaveable { mutableStateOf(types.first()) }
    var title by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What is this?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    types.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                TextInput(title, { title = it }, "Title (optional)", supporting = "Defaults to \"${type.label}\"")
            }
        },
        confirmButton = { TextButton(onClick = { onSave(type, title.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Discard") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmcDialog(initial: Amc, defaultDays: Int, onSave: (Amc) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val isNew = initial.id == 0L
    var provider by rememberSaveable { mutableStateOf(initial.provider) }
    var number by rememberSaveable { mutableStateOf(initial.contractNumber) }
    var phone by rememberSaveable { mutableStateOf(initial.phone) }
    var start by rememberSaveable { mutableLongStateOf(initial.startDate.takeIf { it > 0 } ?: todayMillis()) }
    var end by rememberSaveable { mutableStateOf(initial.endDate.takeIf { it > 0 }) }
    var cost by rememberSaveable { mutableStateOf(initial.cost?.plain() ?: "") }
    var visits by rememberSaveable { mutableStateOf(initial.visitsIncluded?.toString() ?: "") }
    var remind by rememberSaveable { mutableStateOf(initial.remindDays) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add AMC" else "Edit AMC") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextInput(provider, { provider = it }, "Provider *", supporting = "e.g. brand service centre")
                DateField(start, { it?.let { v -> start = v } }, "Starts")
                DateField(end, { end = it }, "Ends *")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(12 to "1 year", 24 to "2 years", 36 to "3 years").forEach { (m, label) ->
                        AssistChip(onClick = { end = start.plusMonths(m.toLong()) - 1 }, label = { Text(label) })
                    }
                }
                MoneyInput(cost, { cost = it }, "Cost")
                OutlinedTextField(
                    value = visits, onValueChange = { v -> visits = v.filter(Char::isDigit) },
                    label = { Text("Service visits included") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                TextInput(number, { number = it }, "Contract number")
                TextInput(phone, { phone = it }, "Service phone", keyboardType = KeyboardType.Phone)
                ReminderChoice(remind, defaultDays, { remind = it })
                error?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodySmall) }
                if (!isNew) TextButton(onClick = onDelete) { Text("Delete this AMC", color = StatusColors.bad) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val e = end
                error = when {
                    provider.isBlank() -> "Enter the provider."
                    e == null -> "Pick the end date."
                    e <= start -> "End date must be after the start."
                    else -> null
                }
                if (error == null && e != null) {
                    onSave(initial.copy(
                        provider = provider.trim(), contractNumber = number.trim(), phone = phone.trim(),
                        startDate = start, endDate = e, cost = cost.toAmount(), visitsIncluded = visits.toIntOrNull(), remindDays = remind,
                    ))
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceDialog(initial: ServiceRecord, showKm: Boolean, defaultDays: Int, onSave: (ServiceRecord) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val isNew = initial.id == 0L
    var date by rememberSaveable { mutableLongStateOf(initial.date.takeIf { it > 0 } ?: todayMillis()) }
    var description by rememberSaveable { mutableStateOf(initial.description) }
    var provider by rememberSaveable { mutableStateOf(initial.provider) }
    var cost by rememberSaveable { mutableStateOf(initial.cost?.plain() ?: "") }
    var underAmc by rememberSaveable { mutableStateOf(initial.coveredByAmc) }
    var next by rememberSaveable { mutableStateOf(initial.nextDueDate) }
    var km by rememberSaveable { mutableStateOf(initial.odometerKm?.toString() ?: "") }
    var nextKm by rememberSaveable { mutableStateOf(initial.nextDueKm?.toString() ?: "") }
    var remind by rememberSaveable { mutableStateOf(initial.remindDays) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Log service" else "Edit service") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextInput(
                    description, { description = it }, "What was done *",
                    supporting = if (showKm) "e.g. 1st free service, oil change, tyre rotation" else "e.g. Gas refill, filter cleaning",
                )
                DateField(date, { it?.let { v -> date = v } }, "Date")
                TextInput(provider, { provider = it }, "Technician / company")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = underAmc, onCheckedChange = { underAmc = it })
                    Text(if (showKm) "Free service / under warranty" else "Covered by AMC / warranty")
                }
                if (!underAmc) MoneyInput(cost, { cost = it }, "Cost")
                if (showKm) KmInput(km, { km = it }, "Odometer reading")
                DateField(next, { next = it }, "Next service due")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 6, 12).forEach { m ->
                        AssistChip(onClick = { next = date.plusMonths(m.toLong()) }, label = { Text("In $m months") })
                    }
                }
                if (showKm) {
                    KmInput(nextKm, { nextKm = it }, "…or at odometer reading")
                    km.toIntOrNull()?.let { now ->
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1_000, 5_000, 10_000).forEach { step ->
                                AssistChip(onClick = { nextKm = (now + step).toString() }, label = { Text("+%,d km".format(step)) })
                            }
                        }
                    }
                }
                if (next != null || (showKm && nextKm.isNotBlank())) ReminderChoice(remind, defaultDays, { remind = it })
                error?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodySmall) }
                if (!isNew) TextButton(onClick = onDelete) { Text("Delete this record", color = StatusColors.bad) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = if (description.isBlank()) "Describe what was done." else null
                if (error == null) {
                    onSave(initial.copy(
                        date = date, description = description.trim(), provider = provider.trim(),
                        cost = if (underAmc) null else cost.toAmount(), coveredByAmc = underAmc, nextDueDate = next,
                        odometerKm = km.toIntOrNull().takeIf { showKm }, nextDueKm = nextKm.toIntOrNull().takeIf { showKm }, remindDays = remind,
                    ))
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun OdometerDialog(lastKm: Int?, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var km by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update odometer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Today's reading. HomeVault uses it to work out when the next service falls due.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                KmInput(km, { km = it; error = null }, "Odometer reading")
                lastKm?.let { Text("Last reading: %,d km".format(it), style = MaterialTheme.typography.bodySmall) }
                error?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = km.toIntOrNull()
                error = when {
                    v == null -> "Enter the reading."
                    lastKm != null && v < lastKm -> "That's lower than the last reading (%,d km).".format(lastKm)
                    else -> null
                }
                if (error == null && v != null) onSave(v)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun KmInput(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter(Char::isDigit).take(7)) },
        label = { Text(label) },
        suffix = { Text("km") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
