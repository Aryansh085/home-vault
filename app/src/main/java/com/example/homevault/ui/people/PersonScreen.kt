package com.example.homevault.ui.people

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

import com.example.homevault.data.vehicleRef
import com.example.homevault.data.vehiclePaperKind
import com.example.homevault.data.vehicleFolder
import com.example.homevault.data.plateKey
import com.example.homevault.data.VehiclePaper
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.Co2
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import com.example.homevault.ui.DateField
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.widget.Toast
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Category
import com.example.homevault.data.DocType
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.Repository
import com.example.homevault.ui.Preset
import com.example.homevault.ui.PresetPicker
import com.example.homevault.ui.PhotoViewer
import com.example.homevault.ui.StatusPill
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.expiryStatus
import com.example.homevault.ui.icon
import com.example.homevault.ui.openFile
import com.example.homevault.ui.rememberCamera
import com.example.homevault.ui.rememberMultiFilePicker
import com.example.homevault.ui.warnDays
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** The papers people usually keep, each saved as a document of [category]. */
private data class DocPreset(
    val name: String,
    val category: Category,
    val icon: ImageVector,
    val colors: List<Color>,
    val numberLabel: String = "Document number",
    val detailsHint: String = "Anything worth noting",
    val numeric: Boolean = false,
    /** Label for a validity / renewal date, for papers that expire; null hides the date. */
    val expiryLabel: String? = null,
    /** A tile that first asks which kind it is (Insurance: health, life or travel). */
    val kinds: List<DocPreset> = emptyList(),
    /** A tile that asks for the paper's name, offering these as quick picks (Certificate, Other). */
    val nameSuggestions: List<String>? = null,
    /** Short name on a kind's chip. */
    val chip: String = name,
)

private val HealthPolicy = DocPreset(
    "Health insurance", Category.HEALTH_INSURANCE, Icons.Default.HealthAndSafety, listOf(Color(0xFF00897B), Color(0xFF43A047)),
    numberLabel = "Policy number", detailsHint = "Insurer, sum insured, TPA / helpline", expiryLabel = "Renews on", chip = "Health",
)
private val LifePolicy = DocPreset(
    "Life insurance", Category.LIFE_INSURANCE, Icons.Default.VolunteerActivism, listOf(Color(0xFFAD1457), Color(0xFFEC407A)),
    numberLabel = "Policy number", detailsHint = "Insurer, sum assured, nominee", expiryLabel = "Next premium due", chip = "Life",
)
private val TravelPolicy = DocPreset(
    "Travel insurance", Category.TRAVEL_INSURANCE, Icons.Default.Flight, listOf(Color(0xFF0277BD), Color(0xFF26C6DA)),
    numberLabel = "Policy number", detailsHint = "Insurer, trip or annual cover", expiryLabel = "Valid until", chip = "Travel",
)
private val InsuranceTile = DocPreset(
    "Insurance", Category.HEALTH_INSURANCE, Icons.Default.HealthAndSafety, listOf(Color(0xFF00897B), Color(0xFF43A047)),
    kinds = listOf(HealthPolicy, LifePolicy, TravelPolicy),
)
private val CertificateTile = DocPreset(
    "Certificate", Category.CERTIFICATE, Icons.Default.School, listOf(Color(0xFFC62828), Color(0xFFFF7043)),
    numberLabel = "Certificate / roll number", detailsHint = "Issued by, year, marks or grade",
    nameSuggestions = listOf("Degree", "Marksheet", "Birth certificate", "Marriage certificate"),
)
private val OtherTile = DocPreset(
    "Other", Category.ID_DOCUMENT, Icons.Default.Description, listOf(Color(0xFF455A64), Color(0xFF78909C)),
    nameSuggestions = listOf("Ration card", "Bank passbook", "Pension card"),
)

/** The tiles under "Add document". */
private val DocPresets = listOf(
    DocPreset("Aadhaar card", Category.ID_DOCUMENT, Icons.Default.Badge, listOf(Color(0xFFE65100), Color(0xFFF9A825)), numberLabel = "Aadhaar number", detailsHint = "Name on card, date of birth, enrolment ID", numeric = true),
    DocPreset("PAN card", Category.ID_DOCUMENT, Icons.Default.CreditCard, listOf(Color(0xFF1565C0), Color(0xFF00ACC1)), numberLabel = "PAN number", detailsHint = "Name and father's name as on the card"),
    DocPreset("Passport", Category.ID_DOCUMENT, Icons.Default.FlightTakeoff, listOf(Color(0xFF283593), Color(0xFF7E57C2)), numberLabel = "Passport number", detailsHint = "Place of issue, file number", expiryLabel = "Valid until"),
    DocPreset("Driving licence", Category.ID_DOCUMENT, Icons.Default.DirectionsCar, listOf(Color(0xFF2E7D32), Color(0xFF00897B)), numberLabel = "Licence number", detailsHint = "Vehicle classes, issuing RTO", expiryLabel = "Valid until"),
    DocPreset("Voter ID", Category.ID_DOCUMENT, Icons.Default.HowToVote, listOf(Color(0xFF6A1B9A), Color(0xFFD81B60)), numberLabel = "Voter ID (EPIC) number", detailsHint = "Constituency, part and serial number"),
    InsuranceTile,
    CertificateTile,
    OtherTile,
)

// ---- A vehicle's papers ----------------------------------------------------------------------

private val VehicleInsurance = DocPreset(
    "Vehicle insurance", Category.VEHICLE_INSURANCE, Icons.Default.VerifiedUser, listOf(Color(0xFF1565C0), Color(0xFF00ACC1)),
    numberLabel = "Policy number", detailsHint = "Insurer, IDV, add-ons, claim helpline", expiryLabel = "Renews on", chip = "Insurance",
)
private val PucPaper = DocPreset(
    "PUC", Category.VEHICLE_PAPERS, Icons.Default.Co2, listOf(Color(0xFF2E7D32), Color(0xFF66BB6A)),
    numberLabel = "PUC certificate number", detailsHint = "Testing centre", expiryLabel = "Valid until",
)
private val RcPaper = DocPreset(
    "RC", Category.VEHICLE_PAPERS, Icons.Default.Description, listOf(Color(0xFFE65100), Color(0xFFF9A825)),
    numberLabel = "Registration number", detailsHint = "Owner's name, chassis and engine number", expiryLabel = "Valid until",
)
private val FastagPaper = DocPreset(
    "FASTag", Category.VEHICLE_PAPERS, Icons.Default.Toll, listOf(Color(0xFF6A1B9A), Color(0xFFD81B60)),
    numberLabel = "FASTag ID", detailsHint = "Issuing bank, linked account or wallet",
)
private val VehicleOtherTile = DocPreset(
    "Other", Category.VEHICLE_PAPERS, Icons.Default.Description, listOf(Color(0xFF455A64), Color(0xFF78909C)),
    expiryLabel = "Valid until (if it expires)",
    nameSuggestions = listOf("Fitness certificate", "Permit", "Loan papers", "Service book"),
)

/** The tiles under "Add document" in a vehicle's folder. */
private val VehicleDocPresets = listOf(VehicleInsurance, PucPaper, RcPaper, FastagPaper, VehicleOtherTile)

/** The tile that a vehicle page's "Add PUC" etc. opens with. */
private fun vehiclePreset(kind: VehiclePaper): DocPreset = when (kind) {
    VehiclePaper.INSURANCE -> VehicleInsurance
    VehiclePaper.PUC -> PucPaper
    VehiclePaper.RC -> RcPaper
}

/** Papers with a fixed name, for the labels and icon of saved ones; includes names earlier versions offered. */
private val NamedPapers: List<DocPreset> = DocPresets.filter { it.kinds.isEmpty() && it.nameSuggestions == null } +
    InsuranceTile.kinds + listOf(VehicleInsurance, PucPaper, RcPaper, FastagPaper) +
    listOf(
        DocPreset("Degree / marksheet", Category.CERTIFICATE, Icons.Default.School, CertificateTile.colors, numberLabel = "Roll / registration number", detailsHint = "University or board, year, marks or grade"),
        DocPreset("Birth certificate", Category.CERTIFICATE, Icons.Default.ChildCare, CertificateTile.colors, numberLabel = "Registration number", detailsHint = "Date and place of birth, issued by"),
    )

/** Labels for a saved paper: by its name, else by its kind of insurance or certificate, else plain. */
private fun presetFor(item: Item): DocPreset =
    NamedPapers.firstOrNull { it.name.equals(item.name.trim(), ignoreCase = true) }
        ?: InsuranceTile.kinds.firstOrNull { it.category == item.category }
        ?: CertificateTile.takeIf { item.category == Category.CERTIFICATE }
        ?: VehicleInsurance.takeIf { item.category == Category.VEHICLE_INSURANCE }
        ?: vehiclePaperKind(item)?.let(::vehiclePreset)
        ?: VehicleOtherTile.takeIf { item.category == Category.VEHICLE_PAPERS }
        ?: OtherTile

/** The icon for a paper: its preset's, or its category's for anything else. */
private fun paperIcon(item: Item): ImageVector =
    presetFor(item).let { if (it === OtherTile || it === VehicleOtherTile) item.category.icon else it.icon }

/** Easier to read out: "1234 5678 9012" for a 12-digit Aadhaar number, anything else as typed. */
fun displayNumber(number: String): String {
    val digits = number.filter { !it.isWhitespace() }
    return if (digits.length == 12 && digits.all { it.isDigit() }) digits.chunked(4).joinToString(" ") else number
}

/**
 * What's typed for a paper: its number, notes, and validity / renewal date if it has one.
 * When adding, also its name and category (the kind of insurance, or a certificate's name).
 */
data class PaperInput(
    val number: String = "",
    val notes: String = "",
    val expiry: Long? = null,
    val name: String = "",
    val category: Category? = null,
)

data class SavedMessage(val itemId: Long, val paperName: String, val text: String, val action: String)

/** What the camera or file picker is adding to. */
sealed interface AddTarget {
    data class NewPaper(val name: String, val category: Category, val input: PaperInput = PaperInput()) : AddTarget
    data class Pages(val itemId: Long, val name: String) : AddTarget
}

/**
 * A folder of papers: a person's ([startName]), or a vehicle's when [vehicleId] is set. A vehicle's folder
 * holds the papers filed under its registration number or name; new ones are filed under its number.
 */
class PersonViewModel(private val repo: Repository, startName: String, private val vehicleId: Long? = null) : ViewModel() {
    var name by mutableStateOf(startName.trim())
        private set
    private val key = MutableStateFlow(personKey(startName))

    val person: StateFlow<Person?> = combine(repo.items.observeAll(), repo.documents.observeAll(), key) { items, docs, k ->
        if (vehicleId == null) {
            peopleFrom(items, docs).firstOrNull { it.key == k } ?: Person(k, name, emptyList())
        } else {
            val vehicle = items.firstOrNull { it.id == vehicleId } ?: return@combine null
            val files = docs.groupBy { it.itemId }
            Person(
                key = plateKey(vehicleRef(vehicle)),
                name = vehicle.name,
                papers = vehicleFolder(vehicle, items).all.sortedBy { it.name.lowercase() }
                    .map { Paper(it, files[it.id].orEmpty().sortedBy { f -> f.addedAt }) },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** A vehicle's folder whose vehicle has been deleted: the screen closes itself, like the item's page. */
    val vehicleGone: StateFlow<Boolean> = (vehicleId?.let { id -> repo.items.observe(id).map { it == null } } ?: flowOf(false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Where new papers are filed: the person's name, or the vehicle's registration number. */
    private suspend fun holder(): String = vehicleId?.let { id -> repo.items.get(id)?.let(::vehicleRef) } ?: name

    /** Waiting for the camera or file picker to come back with pages for this. */
    var awaiting: AddTarget? = null

    /** After saving: a message, with an offer to add a page to that paper. */
    var saved by mutableStateOf<SavedMessage?>(null)

    fun photoTaken(file: File) = add(listOf(file to "image/jpeg"))

    fun filesPicked(uris: List<Uri>) = viewModelScope.launch {
        val files = uris.mapNotNull { repo.importFile(it, "doc") }
        if (files.isEmpty()) awaiting = null else add(files)
    }

    private fun add(files: List<Pair<File, String>>) = viewModelScope.launch {
        val target = awaiting ?: run { files.forEach { it.first.delete() }; return@launch }
        awaiting = null
        val (itemId, paperName) = when (target) {
            is AddTarget.Pages -> target.itemId to target.name
            is AddTarget.NewPaper -> paperFor(target) to target.name
        }
        val before = repo.documents.forItemOnce(itemId).size
        files.forEachIndexed { i, (file, mime) ->
            repo.documents.insert(
                ItemDocument(
                    itemId = itemId,
                    type = if (mime.startsWith("image/")) DocType.PHOTO else DocType.OTHER,
                    title = "Page ${before + i + 1}",
                    filePath = file.absolutePath,
                    mimeType = mime,
                ),
            )
        }
        val pages = if (files.size == 1) "1 page" else "${files.size} pages"
        saved = SavedMessage(itemId, paperName, "Saved $pages to $paperName", "Add another page")
    }

    /**
     * The paper to save into. Picking "Aadhaar card" again for the same person reuses the one already there,
     * filling in the number and details if new ones were typed. A renewal (see [isRenewal]) gets a paper of
     * its own instead, so a new PUC doesn't overwrite the old one.
     */
    private suspend fun paperFor(t: AddTarget.NewPaper): Long {
        val number = t.input.number.trim()
        val details = t.input.notes.trim()
        val same = person.value?.papers
            ?.map { it.item }
            ?.filter { it.name.equals(t.name, ignoreCase = true) }
            ?.maxByOrNull { it.warrantyUntil ?: Long.MIN_VALUE }
            ?.takeUnless { isRenewal(it, t.input.expiry) }
        if (same == null) {
            return repo.items.insert(
                Item(name = t.name, category = t.category, location = holder(), serialNumber = number, notes = details, warrantyUntil = t.input.expiry),
            )
        }
        val updated = same.copy(
            serialNumber = number.ifEmpty { same.serialNumber },
            notes = details.ifEmpty { same.notes },
            warrantyUntil = t.input.expiry ?: same.warrantyUntil,
        )
        if (updated != same) repo.items.upsert(updated)
        return same.id
    }

    /** Just the number and details for now; photos can be added later. */
    fun saveWithoutPages(t: AddTarget.NewPaper) = viewModelScope.launch {
        val id = paperFor(t)
        saved = SavedMessage(id, t.name, "Saved ${t.name}", "Add a photo")
    }

    fun updateDetails(item: Item, input: PaperInput, hasDate: Boolean) = viewModelScope.launch {
        repo.items.upsert(
            item.copy(
                serialNumber = input.number.trim(),
                notes = input.notes.trim(),
                warrantyUntil = if (hasDate) input.expiry else item.warrantyUntil,
            ),
        )
    }

    /** Renames the person on every one of their papers. */
    fun rename(newName: String) = viewModelScope.launch {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@launch
        val oldKey = key.value
        person.value?.papers?.forEach { repo.items.upsert(it.item.copy(location = renameHolder(it.item, oldKey, trimmed))) }
        name = trimmed
        key.value = personKey(trimmed)
    }
}

/** One person's folder: each of their papers with its pages, and a big "Add document" button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(
    startName: String,
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
    vehicleId: Long? = null,
    startAdding: VehiclePaper? = null,
) {
    val vm = appViewModel { PersonViewModel(it.repository, startName, vehicleId) }
    val isVehicle = vehicleId != null
    val presets = if (isVehicle) VehicleDocPresets else DocPresets
    val app = LocalContext.current.applicationContext as HomeVaultApp
    val person by vm.person.collectAsStateWithLifecycle()
    val vehicleGone by vm.vehicleGone.collectAsStateWithLifecycle()
    LaunchedEffect(vehicleGone) { if (vehicleGone) onBack() }
    val lead by app.prefs.leadDays.collectAsStateWithLifecycle()
    val unassigned = !isVehicle && personKey(startName).isEmpty()
    // The folder's name: the person's, or the vehicle's (it can be renamed on the vehicle's page).
    val title = if (isVehicle) person?.name.orEmpty() else vm.name

    // Adding: pick what it is, then camera or files.
    var choosingType by rememberSaveable { mutableStateOf(false) }
    var source by remember { mutableStateOf<AddTarget?>(null) }
    var newTile by remember { mutableStateOf<DocPreset?>(null) }
    // Opened from a vehicle page's "Add PUC" etc.: straight to that paper's form, once.
    var startedAdding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startAdding) {
        if (startAdding != null && !startedAdding) { newTile = vehiclePreset(startAdding); startedAdding = true }
    }
    var editing by remember { mutableStateOf<Item?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<ItemDocument?>(null) }
    val camera = rememberCamera("doc") { vm.photoTaken(it) }
    val picker = rememberMultiFilePicker { vm.filesPicked(it) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Aadhaar, licence etc. have a back side: offer to add it straight away.
    LaunchedEffect(vm.saved) {
        val msg = vm.saved ?: return@LaunchedEffect
        val r = snackbar.showSnackbar(msg.text, actionLabel = msg.action, duration = SnackbarDuration.Long)
        vm.saved = null
        if (r == SnackbarResult.ActionPerformed) source = AddTarget.Pages(msg.itemId, msg.paperName)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isVehicle) VehicleBadge(38) else Avatar(personKey(vm.name), vm.name, 38)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(title.ifEmpty { "Not assigned" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            person?.takeIf { it.papers.isNotEmpty() }?.let { Text(folderSummary(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (isVehicle) {
                        TextButton(onClick = { onOpenItem(vehicleId!!) }) { Text("Vehicle") }
                    } else if (!unassigned && person?.papers?.isNotEmpty() == true) {
                        IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, "Rename ${vm.name}") }
                    }
                },
            )
        },
        bottomBar = {
            if (!unassigned) Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { choosingType = true },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add document", style = MaterialTheme.typography.titleMedium)
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val p = person ?: return@Scaffold
        if (p.papers.isEmpty()) {
            Column(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.FolderShared, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("No documents yet", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (isVehicle) "Tap Add document to save this vehicle's insurance, PUC, RC, FASTag or any other paper. You can add as many pages and photos as you need."
                    else "Tap Add document to save ${vm.name}'s Aadhaar, PAN, passport or any other paper. You can add the front, the back and as many pages as you need.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(p.papers, key = { it.item.id }) { paper ->
                PaperCard(
                    paper,
                    leadDays = warnDays(paper.item, lead),
                    onOpen = { onOpenItem(paper.item.id) },
                    onView = { doc ->
                        if (doc.mimeType.startsWith("image/")) viewing = doc else openFile(context, File(doc.filePath), doc.mimeType)
                    },
                    onAddPage = { source = AddTarget.Pages(paper.item.id, paper.item.name) },
                    onEdit = { editing = paper.item },
                )
            }
        }
    }

    if (choosingType) {
        PresetPicker(
            title = "Which document?",
            presets = presets.map { Preset(it.chip, it.icon, it.colors) },
            tileHeight = 104.dp,
            onPick = { i ->
                choosingType = false
                newTile = presets[i]
            },
            onDismiss = { choosingType = false },
        )
    }
    // A new paper: what it is, its number and notes, then a photo or files (or no photo for now).
    newTile?.let { tile ->
        fun target(input: PaperInput) = AddTarget.NewPaper(input.name, input.category ?: tile.category, input)
        PaperDetailsDialog(
            title = when (tile) {
                InsuranceTile, VehicleInsurance -> "Add insurance"
                CertificateTile -> "Add a certificate"
                OtherTile, VehicleOtherTile -> "Add another document"
                else -> "Add ${tile.name}"
            },
            preset = tile,
            adding = true,
            onCamera = { vm.awaiting = target(it); newTile = null; camera() },
            onFiles = { vm.awaiting = target(it); newTile = null; picker(arrayOf("image/*", "application/pdf")) },
            onSave = { vm.saveWithoutPages(target(it)); newTile = null },
            onDismiss = { newTile = null },
        )
    }
    editing?.let { item ->
        PaperDetailsDialog(
            title = item.name,
            preset = presetFor(item),
            initial = PaperInput(item.serialNumber, item.notes, item.warrantyUntil),
            adding = false,
            onSave = { vm.updateDetails(item, it, hasDate = presetFor(item).expiryLabel != null); editing = null },
            onDismiss = { editing = null },
        )
    }
    source?.let { target ->
        val title = when (target) {
            is AddTarget.NewPaper -> "Add ${target.name}"
            is AddTarget.Pages -> "Add a page to ${target.name}"
        }
        SourceDialog(
            title = title,
            onCamera = { vm.awaiting = target; source = null; camera() },
            onFiles = { vm.awaiting = target; source = null; picker(arrayOf("image/*", "application/pdf")) },
            onDismiss = { source = null },
        )
    }
    if (renaming) {
        PersonNameDialog(
            title = "Rename",
            initial = vm.name,
            confirm = "Rename",
            onDone = { renaming = false; vm.rename(it) },
            onDismiss = { renaming = false },
        )
    }
    viewing?.let { doc -> PhotoViewer(File(doc.filePath), doc.title) { viewing = null } }
}

/**
 * A paper's number and anything else worth keeping. When [adding], it ends with the same two big choices as
 * [SourceDialog], plus saving without a photo for now; otherwise it just saves.
 */
@Composable
private fun PaperDetailsDialog(
    title: String,
    preset: DocPreset,
    adding: Boolean,
    initial: PaperInput = PaperInput(),
    onCamera: (PaperInput) -> Unit = {},
    onFiles: (PaperInput) -> Unit = {},
    onSave: (PaperInput) -> Unit,
    onDismiss: () -> Unit,
) {
    var number by rememberSaveable { mutableStateOf(initial.number) }
    var details by rememberSaveable { mutableStateOf(initial.notes) }
    var expiry by rememberSaveable { mutableStateOf(initial.expiry) }
    var kindIndex by rememberSaveable { mutableIntStateOf(0) }
    var paperName by rememberSaveable { mutableStateOf("") }
    // The Insurance tile's chosen kind supplies the labels; otherwise the preset itself.
    val kind = preset.kinds.getOrNull(kindIndex) ?: preset
    val asksName = adding && preset.nameSuggestions != null
    val name = if (asksName) paperName.trim() else kind.name
    val input = PaperInput(number, details, expiry, name, kind.category)
    val ready = !asksName || name.isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (adding && preset.kinds.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        preset.kinds.forEachIndexed { i, k ->
                            FilterChip(
                                selected = i == kindIndex,
                                onClick = { kindIndex = i },
                                label = { Text(k.chip) },
                                leadingIcon = { Icon(k.icon, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
                if (asksName) {
                    OutlinedTextField(
                        value = paperName,
                        onValueChange = { paperName = it },
                        label = { Text("Name of the document") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        preset.nameSuggestions!!.forEach { n -> SuggestionChip(onClick = { paperName = n }, label = { Text(n) }) }
                    }
                }
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text(kind.numberLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (kind.numeric) KeyboardType.Number else KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.Characters,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Notes") },
                    placeholder = { Text(kind.detailsHint) },
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                // Passport, licence, insurance: the date drives the renewal reminder.
                kind.expiryLabel?.let { DateField(expiry, { expiry = it }, it, Modifier.fillMaxWidth()) }
                if (adding) {
                    Text("Now add a photo of it", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    Button(onClick = { onCamera(input) }, enabled = ready, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Default.CameraAlt, null); Spacer(Modifier.width(10.dp)); Text("Take a photo", style = MaterialTheme.typography.titleMedium)
                    }
                    FilledTonalButton(onClick = { onFiles(input) }, enabled = ready, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Default.PhotoLibrary, null); Spacer(Modifier.width(10.dp)); Text("Choose photos or PDFs", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = {
            // Adding: saving without a photo only makes sense once something is typed.
            TextButton(
                onClick = { onSave(input) },
                enabled = !adding || (ready && (number.isNotBlank() || details.isNotBlank() || expiry != null)),
            ) { Text(if (adding) "Save without photo" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Two big choices: take a photo, or pick photos / PDFs already on the phone. */
@Composable
private fun SourceDialog(title: String, onCamera: () -> Unit, onFiles: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onCamera, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Default.CameraAlt, null); Spacer(Modifier.width(10.dp)); Text("Take a photo", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalButton(onClick = onFiles, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Default.PhotoLibrary, null); Spacer(Modifier.width(10.dp)); Text("Choose photos or PDFs", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "You can pick several at once, for example the front and the back.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PaperCard(paper: Paper, leadDays: Int, onOpen: () -> Unit, onView: (ItemDocument) -> Unit, onAddPage: () -> Unit, onEdit: () -> Unit) {
    val item = paper.item
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Card(shape = RoundedCornerShape(20.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(paperIcon(item), null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val pages = when (paper.files.size) { 0 -> "No pages yet"; 1 -> "1 page"; else -> "${paper.files.size} pages" }
                Text(pages, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            expiryStatus(item.category, item.warrantyUntil, leadDays)?.let { StatusPill(it) }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit number and notes of ${item.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (item.serialNumber.isNotBlank()) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(presetFor(item).numberLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(displayNumber(item.serialNumber), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(item.serialNumber.filter { !it.isWhitespace() }))
                            Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Default.ContentCopy, "Copy number") }
                    }
                }
            }
            if (item.category.isPersonalInsurance && holdersOf(item).size > 1) {
                Text(
                    "Covers ${holdersOf(item).joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.notes.isNotBlank()) {
                Text(item.notes, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            if (item.serialNumber.isBlank() && item.notes.isBlank()) {
                TextButton(onClick = onEdit, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add number and notes")
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(paper.files, key = { it.id }) { doc -> PageThumb(doc) { onView(doc) } }
            item(key = "add") { AddPageTile(onAddPage) }
        }
    }
}

private val ThumbShape = RoundedCornerShape(12.dp)
private val ThumbModifier = Modifier.width(92.dp).height(116.dp)

@Composable
private fun PageThumb(doc: ItemDocument, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(ThumbModifier.clip(ThumbShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            if (doc.mimeType.startsWith("image/")) {
                AsyncImage(File(doc.filePath), doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.PictureAsPdf, null, Modifier.size(36.dp), tint = Color(0xFFD32F2F))
                    Text("PDF", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(doc.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun AddPageTile(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = ThumbShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            modifier = ThumbModifier,
        ) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF1565C0), Color(0xFF00ACC1)))),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Add, null, tint = Color.White) }
                Spacer(Modifier.height(6.dp))
                Text("Add page", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(" ", style = MaterialTheme.typography.labelSmall)
    }
}

/** A vehicle folder's round badge, in place of a person's initial. */
@Composable
private fun VehicleBadge(size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF37474F), Color(0xFF78909C)))),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.DirectionsCar, null, tint = Color.White, modifier = Modifier.size((size * 0.55f).dp)) }
}
