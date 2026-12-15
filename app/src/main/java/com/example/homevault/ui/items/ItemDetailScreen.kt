package com.example.homevault.ui.items

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Amc
import com.example.homevault.data.DueKind
import com.example.homevault.data.Group
import com.example.homevault.data.fields
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.ServiceRecord
import com.example.homevault.ui.StatusPill
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.icon
import com.example.homevault.ui.warnDays
import com.example.homevault.ui.openFile
import com.example.homevault.ui.rememberCamera
import com.example.homevault.ui.rememberFilePicker
import com.example.homevault.ui.shareFile
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.ui.expiryStatus
import com.example.homevault.ui.Status
import com.example.homevault.ui.Tone
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import com.example.homevault.util.money
import com.example.homevault.util.relative
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(itemId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val vm = appViewModel { ItemDetailViewModel(it.repository, itemId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val newDoc by vm.newDoc.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lead by (context.applicationContext as HomeVaultApp).prefs.leadDays.collectAsStateWithLifecycle()

    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editingAmc by remember { mutableStateOf<Amc?>(null) }
    var editingService by remember { mutableStateOf<ServiceRecord?>(null) }

    val camera = rememberCamera("doc") { vm.captured(it) }
    val picker = rememberFilePicker { vm.picked(it) }

    // Item deleted elsewhere, or a stale notification: nothing to show.
    LaunchedEffect(s.loaded, s.item) { if (s.loaded && s.item == null) onBack() }
    val item = s.item ?: return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete item") },
                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(item, warnDays(item, lead)) }
            item { DetailsCard(item) }

            item {
                SectionHeader("Documents") {
                    AddMenu(onCamera = camera, onFile = { picker(arrayOf("image/*", "application/pdf")) })
                }
            }
            if (s.documents.isEmpty()) item { Hint("Keep the bill, warranty card and manual here so they're on hand when you need them.") }
            items(s.documents, key = { "doc-${it.id}" }) { doc -> DocumentRow(doc, onDelete = { vm.deleteDoc(doc) }) }

            if (item.category.fields.hasAmc || s.amcs.isNotEmpty()) item {
                SectionHeader("AMC") {
                    TextButton(onClick = { editingAmc = Amc(itemId = item.id, provider = "", startDate = 0, endDate = 0) }) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text(if (s.amcs.isEmpty()) "Add" else "Renew")
                    }
                }
            }
            if (item.category.fields.hasAmc && s.amcs.isEmpty()) item { Hint("Add an annual maintenance contract to be reminded before it runs out.") }
            items(s.amcs, key = { "amc-${it.id}" }) { amc -> AmcCard(amc, isCurrent = amc == s.amcs.first()) { editingAmc = amc } }

            if (item.category.fields.hasService || s.services.isNotEmpty()) item {
                SectionHeader("Service history") {
                    TextButton(onClick = { editingService = ServiceRecord(itemId = item.id, date = 0, description = "") }) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text("Log")
                    }
                }
            }
            if (item.category.fields.hasService && s.services.isEmpty()) item { Hint("Log repairs and servicing. Set a next-due date to get a reminder.") }
            items(s.services, key = { "svc-${it.id}" }) { rec -> ServiceRow(rec, isLatest = rec == s.services.first(), showKm = item.category.fields.hasOdometer) { editingService = rec } }

            if (item.notes.isNotBlank()) {
                item { SectionHeader("Notes") {} }
                item { Text(item.notes, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }

    newDoc?.let { DocTypeDialog(onSave = vm::saveNewDoc, onDismiss = vm::discardNewDoc) }
    editingAmc?.let { amc ->
        AmcDialog(amc, defaultDays = lead.getValue(DueKind.AMC), onSave = { vm.saveAmc(it); editingAmc = null }, onDelete = { vm.deleteAmc(amc); editingAmc = null }, onDismiss = { editingAmc = null })
    }
    editingService?.let { rec ->
        ServiceDialog(rec, showKm = item.category.fields.hasOdometer, defaultDays = lead.getValue(DueKind.SERVICE), onSave = { vm.saveService(it); editingService = null }, onDelete = { vm.deleteService(rec); editingService = null }, onDismiss = { editingService = null })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${item.name}?") },
            text = { Text("This removes the item with all its documents, AMC and service records. It can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteItem() }) { Text("Delete", color = StatusColors.bad) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Header(item: Item, leadDays: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (item.photoPath != null) {
            AsyncImage(
                File(item.photoPath), null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.photoPath == null) {
                ItemThumb(item, Modifier.size(52.dp))
                Spacer(Modifier.width(12.dp))
            }
            Column {
                val sub = listOf(item.brand, item.model).filter { it.isNotBlank() }.joinToString(" ")
                Text(sub.ifEmpty { item.category.label }, style = MaterialTheme.typography.titleMedium)
                if (item.location.isNotBlank() && item.category.group.showsLocationInHeader) Text(item.location, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        StatusPill(expiryStatus(item.category, item.warrantyUntil, leadDays))
    }
}

@Composable
private fun DetailsCard(item: Item) {
    val context = LocalContext.current
    val f = item.category.fields
    val rows = buildList {
        // The header already shows the category when there is no brand/model to show instead.
        if (item.brand.isNotBlank() || item.model.isNotBlank()) add(Triple("Category", item.category.label, false))
        if (item.brand.isNotBlank() && item.category.group != Group.HOME) add(Triple(f.brand, item.brand, false))
        if (item.model.isNotBlank()) add(Triple(f.model ?: "Model", item.model, true))
        if (item.serialNumber.isNotBlank()) add(Triple(f.serial, item.serialNumber, true))
        if (item.location.isNotBlank() && !item.category.group.showsLocationInHeader) add(Triple(f.location ?: "Location", item.location, false))
        item.purchaseDate?.let { add(Triple(f.purchaseDate, it.asDate(), false)) }
        item.price?.let { add(Triple(f.price, it.money(), false)) }
        item.coverAmount?.let { add(Triple(f.coverAmount ?: "Cover", it.money(), false)) }
        if (item.seller.isNotBlank()) add(Triple(f.seller ?: "Bought from", item.seller, false))
        item.warrantyUntil?.let { add(Triple(f.expiry, it.asDate(), false)) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            rows.forEachIndexed { i, (label, value, copyable) ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(140.dp))
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = if (copyable) FontFamily.Monospace else null,
                        modifier = Modifier.weight(1f),
                    )
                    if (copyable) {
                        Icon(
                            Icons.Default.ContentCopy, "Copy $label",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp).clickable { copy(context, label, value) },
                        )
                    }
                }
            }
        }
    }
}

private fun copy(context: Context, label: String, value: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

@Composable
private fun SectionHeader(title: String, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action()
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AddMenu(onCamera: () -> Unit, onFile: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text("Add") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Scan with camera") }, onClick = { open = false; onCamera() })
            DropdownMenuItem(text = { Text("Choose image or PDF") }, onClick = { open = false; onFile() })
        }
    }
}

@Composable
private fun DocumentRow(doc: ItemDocument, onDelete: () -> Unit) {
    val context = LocalContext.current
    val file = File(doc.filePath)
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { openFile(context, file, doc.mimeType) }) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                if (doc.mimeType.startsWith("image/")) {
                    AsyncImage(file, null, contentScale = ContentScale.Crop, modifier = Modifier.clip(RoundedCornerShape(8.dp)))
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(if (doc.mimeType == "application/pdf") Icons.Default.PictureAsPdf else Icons.Default.Description, null)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(doc.title, style = MaterialTheme.typography.titleSmall)
                Text("${doc.type.label} · added ${doc.addedAt.asDate()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Document options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Default.Share, null) },
                        onClick = { menu = false; shareFile(context, file, doc.mimeType, doc.title) })
                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                        onClick = { menu = false; confirm = true })
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete ${doc.title}?") },
            text = { Text("The file is removed from HomeVault.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Delete", color = StatusColors.bad) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AmcCard(amc: Amc, isCurrent: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val days = amc.endDate.daysFromToday()
    val status = when {
        !isCurrent -> Status("Past contract", Tone.MUTED)
        days < 0 -> Status("Expired ${amc.endDate.relative()}", Tone.BAD)
        days <= 30 -> Status("Ends ${amc.endDate.relative()}", Tone.WARN)
        else -> Status("Active", Tone.OK)
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(amc.provider, style = MaterialTheme.typography.titleSmall)
                Text("${amc.startDate.asDate()} – ${amc.endDate.asDate()}", style = MaterialTheme.typography.bodySmall)
                val extra = listOfNotNull(
                    amc.cost?.money(),
                    amc.visitsIncluded?.let { "$it visit${if (it == 1) "" else "s"}" },
                    amc.contractNumber.takeIf { it.isNotBlank() }?.let { "No. $it" },
                ).joinToString(" · ")
                if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StatusPill(status, Modifier.padding(top = 4.dp))
            }
            if (amc.phone.isNotBlank()) {
                IconButton(onClick = {
                    (context.applicationContext as HomeVaultApp).lock.expectReturn()
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${amc.phone}")))
                }) {
                    Icon(Icons.Default.Call, "Call ${amc.provider}", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun ServiceRow(rec: ServiceRecord, isLatest: Boolean, showKm: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row {
                Text(rec.description, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(rec.date.asDate(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val extra = listOfNotNull(
                rec.odometerKm?.takeIf { showKm }?.let { "%,d km".format(it) },
                rec.provider.takeIf { it.isNotBlank() },
                if (rec.coveredByAmc) "Free / under AMC" else rec.cost?.money(),
            ).joinToString(" · ")
            if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (isLatest && rec.nextDueDate != null) {
                val overdue = rec.nextDueDate.daysFromToday() < 0
                Text(
                    (if (overdue) "Next service overdue (was due ${rec.nextDueDate.asDate()})" else "Next service ${rec.nextDueDate.relative()}") +
                        (rec.nextDueKm?.takeIf { showKm }?.let { " or at %,d km".format(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overdue) StatusColors.bad else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Rooms and registration numbers read fine bare under the title; other groups need their label. */
private val Group.showsLocationInHeader: Boolean get() = this == Group.HOME || this == Group.VEHICLE
