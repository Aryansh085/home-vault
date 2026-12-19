package com.example.homevault.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CarCrash
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Roofing
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SolarPower
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Category
import com.example.homevault.data.DueKind
import com.example.homevault.data.Item
import com.example.homevault.data.REMIND_OFF
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import com.example.homevault.data.Group
import com.example.homevault.data.fields
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Creates a ViewModel scoped to the current nav destination, with access to the app's singletons. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (HomeVaultApp) -> VM): VM {
    val app = LocalContext.current.applicationContext as HomeVaultApp
    return viewModel(factory = viewModelFactory { initializer { create(app) } })
}

val Category.icon: ImageVector
    get() = when (this) {
        Category.APPLIANCE -> Icons.Default.ElectricalServices
        Category.KITCHEN -> Icons.Default.Kitchen
        Category.ELECTRONICS -> Icons.Default.Tv
        Category.MOBILE -> Icons.Default.Smartphone
        Category.HOME_SYSTEMS -> Icons.Default.SolarPower
        Category.SECURITY -> Icons.Default.Videocam
        Category.FURNITURE -> Icons.Default.Chair
        Category.FITNESS -> Icons.Default.FitnessCenter
        Category.TOOLS -> Icons.Default.Build
        Category.OTHER -> Icons.Default.Inventory2
        Category.VEHICLE -> Icons.Default.DirectionsCar
        Category.TWO_WHEELER -> Icons.Default.TwoWheeler
        Category.BICYCLE -> Icons.Default.PedalBike
        Category.VEHICLE_INSURANCE -> Icons.Default.CarCrash
        Category.HEALTH_INSURANCE -> Icons.Default.HealthAndSafety
        Category.LIFE_INSURANCE -> Icons.Default.VolunteerActivism
        Category.HOME_INSURANCE -> Icons.Default.Roofing
        Category.TRAVEL_INSURANCE -> Icons.Default.Flight
        Category.DEVICE_PROTECTION -> Icons.Default.Shield
        Category.ID_DOCUMENT -> Icons.Default.Badge
        Category.VEHICLE_PAPERS -> Icons.Default.Description
        Category.CERTIFICATE -> Icons.Default.WorkspacePremium
        Category.SUBSCRIPTION -> Icons.Default.Autorenew
        Category.UTILITY -> Icons.Default.Receipt
    }

val Group.icon: ImageVector
    get() = when (this) {
        Group.HOME -> Icons.Default.Inventory2
        Group.VEHICLE -> Icons.Default.DirectionsCar
        Group.INSURANCE -> Icons.Default.HealthAndSafety
        Group.DOCUMENT -> Icons.Default.Badge
        Group.SUBSCRIPTION -> Icons.Default.Autorenew
    }

// ---- Reminder choice -----------------------------------------------------------------------

private val remindOptions = listOf(1, 3, 7, 15, 30, 60, 90)

/**
 * "Remind me" picker for one record: Default (the setting for its kind), a number of days, or Off.
 * [value] null = default, [REMIND_OFF] = off.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderChoice(value: Int?, defaultDays: Int, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Remind me", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = value == null, onClick = { onChange(null) }, label = { Text("Default (${daysLabel(defaultDays)})") })
            remindOptions.filter { it != defaultDays }.forEach { d ->
                FilterChip(selected = value == d, onClick = { onChange(d) }, label = { Text(daysLabel(d)) })
            }
            FilterChip(selected = value == REMIND_OFF, onClick = { onChange(REMIND_OFF) }, label = { Text("Off") })
        }
    }
}

fun daysLabel(d: Int) = if (d == 1) "1 day before" else "$d days before"

/** How many days ahead this item's expiry counts as "soon" (its override, else the default for its kind). */
fun warnDays(item: Item, leads: Map<DueKind, Int>): Int =
    item.remindDays?.takeIf { it >= 0 } ?: leads.getValue(item.category.fields.dueKind)

// ---- Expiry status -------------------------------------------------------------------------

enum class Tone { OK, WARN, BAD, MUTED }

/** Status text plus a tone; the colour is picked at draw time so it suits light and dark themes. */
data class Status(val text: String, val tone: Tone)

val Tone.color: Color
    @Composable get() = when (this) {
        Tone.OK -> StatusColors.ok
        Tone.WARN -> StatusColors.warn
        Tone.BAD -> StatusColors.bad
        Tone.MUTED -> StatusColors.muted
    }

/** "Warranty ends in 5 days", "Policy expired 3 Mar 2025"… worded for the item's category. */
fun expiryStatus(category: Category, until: Long?, leadDays: Int): Status? {
    val noun = category.fields.expiryNoun
    if (until == null) return if (category.fields.optionalExpiry) null else Status("No ${noun.lowercase()} date", Tone.MUTED)
    val d = until.daysFromToday()
    return when {
        d < 0 -> Status("$noun expired ${until.asDate()}", Tone.BAD)
        d == 0L -> Status("$noun ends today", Tone.WARN)
        d <= leadDays -> Status("$noun ends in $d day${if (d == 1L) "" else "s"}", Tone.WARN)
        else -> Status("$noun valid till ${until.asDate()}", Tone.OK)
    }
}

@Composable
fun StatusPill(status: Status, modifier: Modifier = Modifier) {
    Surface(color = status.tone.color.copy(alpha = 0.14f), shape = RoundedCornerShape(50), modifier = modifier) {
        Text(
            status.text,
            color = status.tone.color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

// ---- Inputs --------------------------------------------------------------------------------

@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = trailing,
        supportingText = supporting?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun MoneyInput(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) },
        prefix = { Text("₹") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Read-only field that opens a Material date picker. Values are local-midnight epoch millis. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(millis: Long?, onChange: (Long?) -> Unit, label: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = millis?.asDate() ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { IconButton(onClick = { open = true }) { Icon(Icons.Default.DateRange, "Pick date") } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (open) {
        // The picker works in UTC midnight; convert to and from local dates.
        val initial = millis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.selectedDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    })
                    open = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { onChange(null); open = false }) { Text("Clear") }
            },
        ) { DatePicker(state = state) }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

// ---- Camera, files, viewers ----------------------------------------------------------------

/**
 * Returns a function that opens the camera and hands back the saved photo file.
 * The photo goes straight into the vault; it is deleted again if the user backs out.
 */
@Composable
fun rememberCamera(prefix: String, onPhoto: (File) -> Unit): () -> Unit {
    val app = LocalContext.current.applicationContext as HomeVaultApp
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingPath?.let(::File)
        pendingPath = null
        if (file != null) {
            if (ok && file.length() > 0) onPhoto(file) else file.delete()
        }
    }
    val context = LocalContext.current
    return {
        val file = app.repository.newFile(prefix, "jpg")
        pendingPath = file.absolutePath
        app.lock.expectReturn()
        try {
            launcher.launch(app.repository.shareableUri(file))
        } catch (e: ActivityNotFoundException) {
            app.lock.cancelExpectReturn()
            pendingPath = null
            file.delete()
            Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Returns a function that opens the system file picker for the given types. */
@Composable
fun rememberFilePicker(onPicked: (Uri) -> Unit): (Array<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onPicked)
    }
    val app = LocalContext.current.applicationContext as HomeVaultApp
    return { types -> app.lock.expectReturn(); launcher.launch(types) }
}

/** Like [rememberFilePicker], but lets the user pick several files at once. */
@Composable
fun rememberMultiFilePicker(onPicked: (List<Uri>) -> Unit): (Array<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> onPicked(uris) }
    val app = LocalContext.current.applicationContext as HomeVaultApp
    return { types -> app.lock.expectReturn(); launcher.launch(types) }
}

fun openFile(context: Context, file: File, mime: String) {
    val app = context.applicationContext as HomeVaultApp
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(app.repository.shareableUri(file), mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    app.lock.expectReturn()
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        app.lock.cancelExpectReturn()
        Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}

fun shareFile(context: Context, file: File, mime: String, title: String) {
    val app = context.applicationContext as HomeVaultApp
    val intent = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, app.repository.shareableUri(file))
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    app.lock.expectReturn()
    context.startActivity(Intent.createChooser(intent, "Share $title"))
}
