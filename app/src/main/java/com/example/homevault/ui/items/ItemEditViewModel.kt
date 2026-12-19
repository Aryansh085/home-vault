package com.example.homevault.ui.items

import com.example.homevault.data.knownVehicles
import com.example.homevault.data.refiledPapers
import com.example.homevault.util.AppConfig
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.homevault.data.Category
import com.example.homevault.data.DocType
import com.example.homevault.data.Group
import com.example.homevault.data.fields
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.Repository
import com.example.homevault.scan.Candidate
import com.example.homevault.scan.Scanner
import com.example.homevault.scan.invoiceGuess
import com.example.homevault.scan.labelCandidates
import com.example.homevault.util.plain
import com.example.homevault.util.toAmount
import com.example.homevault.util.toMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

data class ItemForm(
    val name: String = "",
    val category: Category = Category.APPLIANCE,
    val brand: String = "",
    val model: String = "",
    val serial: String = "",
    val location: String = "",
    val purchaseDate: Long? = null,
    val price: String = "",
    val coverAmount: String = "",
    val seller: String = "",
    val warrantyUntil: Long? = null,
    val notes: String = "",
    val photoPath: String? = null,
    /** null = default for its kind; REMIND_OFF = off. */
    val remindDays: Int? = null,
)

/** A file captured while editing, attached to the item when it is saved. */
data class PendingDoc(val path: String, val mime: String, val type: DocType, val title: String)

class ItemEditViewModel(
    private val context: Context,
    private val repo: Repository,
    private val itemId: Long,
) : ViewModel() {
    var form by mutableStateOf(ItemForm())
        private set
    var loaded by mutableStateOf(itemId == 0L)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    /** A save is running or has finished: a second tap on Save must not insert the item again. */
    var saving by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var candidates by mutableStateOf<List<Candidate>?>(null)
    var knownLocations by mutableStateOf(listOf("Kitchen", "Living room", "Bedroom", "Bathroom", "Balcony"))
        private set
    /** Whose papers are already stored: offered as one-tap choices for "Belongs to". */
    var knownHolders by mutableStateOf(emptyList<String>())
        private set
    /** Registration numbers of saved vehicles: one-tap choices for a vehicle's papers and insurance. */
    var knownVehicles by mutableStateOf(emptyList<String>())
        private set
    val pending = mutableStateListOf<PendingDoc>()

    private var original: Item? = null
    private var saved = false

    init {
        viewModelScope.launch {
            val all = repo.items.observeAll().first()
            val used = all.filter { it.category.group == Group.HOME }.map { it.location }.filter { it.isNotBlank() }
            // Most-used first.
            knownVehicles = knownVehicles(all)
            knownHolders = all.filter { it.category.group == Group.DOCUMENT && it.category != Category.VEHICLE_PAPERS }.map { it.location.trim() }.filter { it.isNotBlank() }
                .groupBy { it.lowercase() }.values.sortedByDescending { it.size }.map { it.first() }.take(AppConfig.MAX_SUGGESTIONS)
            knownLocations = (used + knownLocations).distinctBy { it.lowercase() }.take(AppConfig.MAX_SUGGESTIONS)
            if (itemId != 0L) {
                repo.items.get(itemId)?.let { item ->
                    original = item
                    form = ItemForm(
                        name = item.name, category = item.category, brand = item.brand, model = item.model,
                        serial = item.serialNumber, location = item.location, purchaseDate = item.purchaseDate,
                        price = item.price?.plain() ?: "", coverAmount = item.coverAmount?.plain() ?: "", seller = item.seller, warrantyUntil = item.warrantyUntil,
                        notes = item.notes, photoPath = item.photoPath, remindDays = item.remindDays,
                    )
                }
                loaded = true
            }
        }
    }

    fun update(change: (ItemForm) -> ItemForm) { form = change(form) }

    fun setPhoto(path: String?) {
        // Drop a photo taken in this session that is being replaced; the saved one goes on save.
        form.photoPath?.takeIf { it != original?.photoPath }?.let { File(it).delete() }
        form = form.copy(photoPath = path)
    }

    fun importPhoto(uri: Uri) = viewModelScope.launch {
        repo.importFile(uri, "photo")?.let { (file, _) -> setPhoto(file.absolutePath) }
    }

    // ---- Scanning ------------------------------------------------------------------------------

    /** Reads a product sticker; the user then picks which values are the serial / model. */
    fun scanLabel(file: File) = viewModelScope.launch {
        busy = "Reading label…"
        val result = runCatching { Scanner.read(context, Uri.fromFile(file)) }
        busy = null
        result.onFailure {
            file.delete() // not attached to anything: don't leave it in the vault
            message = "Couldn't read that photo. Try again with better light."
        }
        result.onSuccess { scan ->
            pending += PendingDoc(file.absolutePath, "image/jpeg", DocType.PHOTO, scanTitle(form.category.group))
            val found = scan.labelCandidates()
            if (found.isEmpty()) message = "No numbers found. The photo is attached anyway."
            else candidates = found
        }
    }

    fun scanLabelFrom(uri: Uri) = viewModelScope.launch {
        repo.importFile(uri, "label")?.let { (file, _) -> scanLabel(file) }
    }

    /** Attaches an invoice and fills empty purchase fields from what can be read on it. */
    fun scanInvoice(file: File, mime: String) = viewModelScope.launch {
        pending += PendingDoc(file.absolutePath, mime, DocType.INVOICE, if (form.category.group == Group.INSURANCE) "Premium receipt" else "Invoice")
        if (!mime.startsWith("image/")) {
            message = "Attached. Auto-fill only works on photos, so enter the details yourself."
            return@launch
        }
        busy = "Reading invoice…"
        val scan = runCatching { Scanner.read(context, Uri.fromFile(file)) }.getOrNull()
        busy = null
        val guess = scan?.invoiceGuess()
        val filled = mutableListOf<String>()
        var f = form
        if (f.purchaseDate == null && guess?.date != null) { f = f.copy(purchaseDate = guess.date.toMillis()); filled += "date" }
        if (f.price.isBlank() && guess?.total != null) { f = f.copy(price = guess.total.plain()); filled += "price" }
        if (f.seller.isBlank() && guess?.seller != null) { f = f.copy(seller = guess.seller); filled += "seller" }
        form = f
        message = if (filled.isEmpty()) "Attached. Nothing new to auto-fill."
        else "Attached. Filled ${filled.joinToString(", ")}; please check them."
    }

    fun scanInvoiceFrom(uri: Uri) = viewModelScope.launch {
        repo.importFile(uri, "invoice")?.let { (file, mime) -> scanInvoice(file, mime) }
    }

    fun removePending(doc: PendingDoc) {
        pending.remove(doc)
        File(doc.path).delete()
    }

    // ---- Save ----------------------------------------------------------------------------------

    /** Returns the item id, or null if the form isn't valid yet. */
    suspend fun save(): Long? {
        if (saving) return null
        val f = form
        if (f.name.isBlank()) {
            message = "Give the item a name first."
            return null
        }
        saving = true
        try {
            return write(f)
        } catch (t: Throwable) {
            saving = false // let the user try again
            throw t
        }
    }

    private suspend fun write(f: ItemForm): Long {
        val base = original ?: Item(name = "")
        val item = base.copy(
            name = f.name.trim(), category = f.category, brand = f.brand.trim(), model = f.model.trim(),
            serialNumber = f.serial.trim(), location = f.location.trim(), purchaseDate = f.purchaseDate,
            price = f.price.toAmount(), coverAmount = f.coverAmount.toAmount()?.takeIf { f.category.fields.coverAmount != null }, seller = f.seller.trim(), warrantyUntil = f.warrantyUntil,
            notes = f.notes.trim(), photoPath = f.photoPath, remindDays = f.remindDays,
        )
        val id = if (item.id == 0L) repo.items.insert(item) else item.id.also { repo.items.upsert(item) }
        // A vehicle's papers follow it when its registration number or name changes.
        original?.let { old -> refiledPapers(old, item, repo.items.observeAll().first()).forEach { repo.items.upsert(it) } }
        pending.forEach { repo.documents.insert(ItemDocument(itemId = id, type = it.type, title = it.title, filePath = it.path, mimeType = it.mime)) }
        original?.photoPath?.takeIf { it != f.photoPath }?.let { repo.deleteFile(it) }
        saved = true
        return id
    }

    override fun onCleared() {
        // Backed out without saving: throw away files captured during this edit.
        if (!saved) {
            pending.forEach { File(it.path).delete() }
            form.photoPath?.takeIf { it != original?.photoPath }?.let { File(it).delete() }
        }
    }
}

private fun scanTitle(group: Group) = when (group) {
    Group.HOME -> "Label photo"
    Group.VEHICLE -> "RC / label photo"
    Group.INSURANCE -> "Policy document"
    Group.DOCUMENT -> "Document scan"
    Group.SUBSCRIPTION -> "Bill"
}
