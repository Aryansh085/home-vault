package com.example.homevault.ui.items

import com.example.homevault.data.VEHICLE_PAPER_CATEGORIES
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.filled.FolderShared
import com.example.homevault.data.addItemLabel
import com.example.homevault.data.addItemSections
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.homevault.data.Category
import com.example.homevault.data.DueKind
import com.example.homevault.data.Group
import com.example.homevault.data.fields
import com.example.homevault.data.pickableCategories
import com.example.homevault.ui.DateField
import com.example.homevault.ui.ReminderChoice
import com.example.homevault.HomeVaultApp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.ui.MoneyInput
import com.example.homevault.ui.TextInput
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.icon
import com.example.homevault.ui.rememberCamera
import com.example.homevault.ui.rememberFilePicker
import com.example.homevault.util.plusMonths
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemEditScreen(itemId: Long, onDone: (Long?) -> Unit, onOpenPeople: () -> Unit = {}) {
    val vm = appViewModel { ItemEditViewModel(it, it.repository, itemId) }
    val f = vm.form
    val labels = f.category.fields
    val leads by (LocalContext.current.applicationContext as HomeVaultApp).prefs.leadDays.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }

    // A new item starts with "What are you adding?", so the form only asks what fits.
    var choosing by rememberSaveable { mutableStateOf(itemId == 0L) }
    var more by rememberSaveable { mutableStateOf(false) }
    // Something already filled in below the fold: keep it visible.
    val extras = listOf(f.model, f.price, f.coverAmount, f.seller, f.notes).any { it.isNotBlank() } ||
        (f.category.group != Group.DOCUMENT && f.category !in VEHICLE_PAPER_CATEGORIES && (f.location.isNotBlank() || f.serial.isNotBlank()))
    BackHandler(enabled = itemId == 0L && !choosing) { choosing = true }
    if (choosing) {
        CategoryPicker(onPick = { c -> vm.update { it.copy(category = c) }; choosing = false }, onCancel = { onDone(null) }, onOpenPeople = onOpenPeople)
        return
    }

    val photoCamera = rememberCamera("photo") { vm.setPhoto(it.absolutePath) }
    val photoPicker = rememberFilePicker { vm.importPhoto(it) }
    val labelCamera = rememberCamera("label") { vm.scanLabel(it) }
    val labelPicker = rememberFilePicker { vm.scanLabelFrom(it) }
    val invoiceCamera = rememberCamera("invoice") { vm.scanInvoice(it, "image/jpeg") }
    val invoicePicker = rememberFilePicker { vm.scanInvoiceFrom(it) }

    val save: () -> Unit = { scope.launch { vm.save()?.let(onDone) } }
    val canSave = vm.loaded && vm.busy == null && !vm.saving

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (itemId == 0L) "Add to ${f.category.label}" else "Edit") },
                navigationIcon = { IconButton(onClick = { onDone(null) }) { Icon(Icons.Default.Close, "Cancel") } },
                actions = {
                    // A solid, labelled button: easy to spot. Repeated at the bottom of the form.
                    Button(onClick = save, enabled = canSave, modifier = Modifier.padding(end = 8.dp)) {
                        Icon(Icons.Default.Check, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                        Text("Save", style = MaterialTheme.typography.titleMedium)
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PhotoBox(
                path = f.photoPath,
                onCamera = photoCamera,
                onGallery = { photoPicker(arrayOf("image/*")) },
                onRemove = { vm.setPhoto(null) },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScanButton(scanLabelText(f.category.group), Icons.Default.QrCodeScanner, Modifier.weight(1f), labelCamera) { labelPicker(arrayOf("image/*")) }
                if (labels.purchaseSection != null) {
                    ScanButton(if (f.category.group in setOf(Group.HOME, Group.VEHICLE)) "Scan invoice" else "Scan receipt", Icons.Default.DocumentScanner, Modifier.weight(1f), invoiceCamera) {
                        invoicePicker(arrayOf("image/*", "application/pdf"))
                    }
                }
            }
            vm.busy?.let { msg ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(msg, style = MaterialTheme.typography.bodyMedium)
                }
            }

            SectionLabel("About it")
            CategoryField(f.category) { c -> vm.update { it.copy(category = c) } }
            TextInput(f.name, { v -> vm.update { it.copy(name = v) } }, "${labels.name} *", supporting = "e.g. ${f.category.examples}")
            val isDoc = f.category.group == Group.DOCUMENT
            // Papers are sorted by whose they are, so ask that straight after what it is.
            // A vehicle's papers and insurance are filed under the vehicle: offer the saved ones.
            val forVehicle = f.category in VEHICLE_PAPER_CATEGORIES
            if (forVehicle) {
                HolderField(f.location, vm.knownVehicles, labels.location ?: "Vehicle", "Registration number, e.g. MH 12 AB 1234") { v -> vm.update { it.copy(location = v) } }
            } else if (isDoc) {
                HolderField(f.location, vm.knownHolders, labels.location ?: "Belongs to", labels.locationHint) { v -> vm.update { it.copy(location = v) } }
            }
            TextInput(f.brand, { v -> vm.update { it.copy(brand = v) } }, labels.brand)
            // A paper's number is the thing you look it up for.
            if (isDoc) TextInput(f.serial, { v -> vm.update { it.copy(serial = v) } }, labels.serial)

            SectionLabel(labels.expirySection)
            // The start date sits here so "1 yr from purchase" can fill the end date in one tap.
            if (labels.purchaseSection != null) {
                DateField(f.purchaseDate, { d -> vm.update { it.copy(purchaseDate = d) } }, labels.purchaseDate)
            }
            DateField(f.warrantyUntil, { d -> vm.update { it.copy(warrantyUntil = d) } }, labels.expiry)
            if (labels.purchaseSection != null) f.purchaseDate?.let { start ->
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 5, 10).forEach { years ->
                        AssistChip(
                            // Policies and documents end the day before the anniversary.
                            onClick = {
                                val end = start.plusMonths(12L * years)
                                vm.update { it.copy(warrantyUntil = if (labels.dueKind == DueKind.WARRANTY) end else end - DAY) }
                            },
                            label = { Text("$years yr${if (years > 1) "s" else ""} ${labels.expiryFrom}") },
                        )
                    }
                }
            }

            if (f.warrantyUntil != null) {
                ReminderChoice(
                    value = f.remindDays,
                    defaultDays = leads.getValue(labels.dueKind),
                    onChange = { v -> vm.update { it.copy(remindDays = v) } },
                )
            }

            // Only the essentials up front; everything else is one tap away.
            if (!extras) {
                OutlinedButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (more) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (more) "Fewer details" else "More details (optional)")
                }
            }
            if (more || extras) {
                SectionLabel("More details")
                labels.model?.let { TextInput(f.model, { v -> vm.update { it.copy(model = v) } }, it) }
                if (!isDoc) TextInput(f.serial, { v -> vm.update { it.copy(serial = v) } }, labels.serial)
                if (!isDoc && !forVehicle) labels.location?.let { TextInput(f.location, { v -> vm.update { it.copy(location = v) } }, it) }
                // Room suggestions only make sense for things kept around the house.
                if (f.category.group == Group.HOME) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        vm.knownLocations.filter { !it.equals(f.location, true) }.forEach { loc ->
                            AssistChip(onClick = { vm.update { it.copy(location = loc) } }, label = { Text(loc) })
                        }
                    }
                }
                labels.purchaseSection?.let {
                    MoneyInput(f.price, { v -> vm.update { it.copy(price = v) } }, labels.price)
                    labels.coverAmount?.let { MoneyInput(f.coverAmount, { v -> vm.update { it.copy(coverAmount = v) } }, it) }
                    labels.seller?.let { TextInput(f.seller, { v -> vm.update { it.copy(seller = v) } }, it) }
                }
                TextInput(f.notes, { v -> vm.update { it.copy(notes = v) } }, "Notes", singleLine = false)
            }

            if (vm.pending.isNotEmpty()) {
                SectionLabel("Will be attached")
                vm.pending.forEach { doc ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Description, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(doc.title, Modifier.weight(1f))
                        IconButton(onClick = { vm.removePending(doc) }) { Icon(Icons.Default.Close, "Remove") }
                    }
                }
            }
            Button(onClick = save, enabled = canSave, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) {
                Icon(Icons.Default.Check, null); Spacer(Modifier.width(8.dp))
                Text("Save", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    vm.candidates?.let { list ->
        CandidatesDialog(
            candidates = list.map { it.value to it.hint.label },
            serialLabel = labels.serial,
            modelLabel = labels.model,
            serial = f.serial,
            model = f.model,
            onSerial = { v -> vm.update { it.copy(serial = v) } },
            onModel = { v -> vm.update { it.copy(model = v) } },
            onDismiss = { vm.candidates = null },
        )
    }
}

private const val DAY = 24 * 60 * 60 * 1000L

/** Step one of adding: big, plainly worded choices instead of a dropdown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPicker(onPick: (Category) -> Unit, onCancel: () -> Unit, onOpenPeople: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("What are you adding?") },
                navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel") } },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "Pick the closest match. You can change it later.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Personal papers live in Family documents now: point there for anyone looking for them.
            item(key = "family-docs") {
                Card(
                    onClick = onOpenPeople,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderShared, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Aadhaar, PAN, passport, health cover?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Keep them in Family documents, a folder for each person. Insurance added here also shows in the folders of the people it covers.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
            addItemSections.forEach { section ->
                item(key = "group-${section.title}") {
                    Text(
                        section.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                    )
                }
                items(section.categories, key = { "cat-${it.name}" }) { c ->
                    Card(onClick = { onPick(c) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(c.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.addItemLabel, style = MaterialTheme.typography.titleMedium)
                                Text(c.examples, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                section.hint?.let { hint ->
                    item(key = "hint-${section.title}") {
                        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
        }
    }
}


/** "Belongs to", with the people and things already used on other papers one tap away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HolderField(value: String, known: List<String>, label: String, hint: String?, onChange: (String) -> Unit) {
    TextInput(value, onChange, label, supporting = hint)
    val others = known.filter { !it.equals(value.trim(), true) }
    if (others.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { h -> AssistChip(onClick = { onChange(h) }, label = { Text(h) }) }
        }
    }
}

private fun scanLabelText(group: Group) = when (group) {
    Group.HOME -> "Scan label"
    Group.VEHICLE -> "Scan RC / label"
    Group.INSURANCE -> "Scan policy"
    Group.DOCUMENT -> "Scan document"
    Group.SUBSCRIPTION -> "Scan bill"
}

@Composable
private fun SectionLabel(text: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun PhotoBox(path: String?, onCamera: () -> Unit, onGallery: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).clickable { menu = true },
        ) {
            if (path != null) {
                AsyncImage(File(path), null, contentScale = ContentScale.Crop)
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.AddAPhoto, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Add a photo", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Take photo") }, onClick = { menu = false; onCamera() })
            DropdownMenuItem(text = { Text("Choose from gallery") }, onClick = { menu = false; onGallery() })
            if (path != null) DropdownMenuItem(text = { Text("Remove photo") }, onClick = { menu = false; onRemove() })
        }
    }
}

@Composable
private fun ScanButton(label: String, icon: ImageVector, modifier: Modifier, onCamera: () -> Unit, onPick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Use camera") }, onClick = { menu = false; onCamera() })
            DropdownMenuItem(text = { Text("Choose file") }, onClick = { menu = false; onPick() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryField(value: Category, onChange: (Category) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = value.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Category") },
            leadingIcon = { Icon(value.icon, null) },
            supportingText = { Text(value.group.label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            pickableCategories.groupBy { it.group }.forEach { (group, list) ->
                Text(
                    group.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                )
                list.forEach { c ->
                    DropdownMenuItem(
                        text = { Text(c.label) },
                        leadingIcon = { Icon(c.icon, null) },
                        onClick = { onChange(c); open = false },
                    )
                }
            }
        }
    }
}

/** Lets the user decide which scanned values are the serial and the model number. */
@Composable
private fun CandidatesDialog(
    candidates: List<Pair<String, String>>,
    serialLabel: String,
    modelLabel: String?,
    serial: String,
    model: String,
    onSerial: (String) -> Unit,
    onModel: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Numbers found") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tap where each value belongs.", style = MaterialTheme.typography.bodyMedium)
                candidates.forEach { (value, hint) ->
                    Column {
                        Text(value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
                        Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = { onSerial(value) }, label = { Text(if (serial == value) "✓ $serialLabel" else serialLabel) })
                            if (modelLabel != null) {
                                AssistChip(onClick = { onModel(value) }, label = { Text(if (model == value) "✓ $modelLabel" else modelLabel) })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
