package com.example.homevault.ui.items

import android.content.Context
import android.net.Uri
import com.example.homevault.share.ClaimPack
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.homevault.data.Amc
import com.example.homevault.data.DocType
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.Repository
import com.example.homevault.data.ServiceRecord
import com.example.homevault.util.todayMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class DetailState(
    val loaded: Boolean = false,
    val item: Item? = null,
    val documents: List<ItemDocument> = emptyList(),
    val amcs: List<Amc> = emptyList(),
    val services: List<ServiceRecord> = emptyList(),
)

/** A file captured or picked, waiting for the user to say what kind of document it is. */
data class NewDoc(val path: String, val mime: String)

/** Progress of making a claim pack. */
sealed interface ClaimPackState {
    data object Idle : ClaimPackState
    data object Working : ClaimPackState
    data class Ready(val file: File) : ClaimPackState
    data object Failed : ClaimPackState
}

/** [context] is the application context, which is safe for a ViewModel to keep. */
class ItemDetailViewModel(private val context: Context, private val repo: Repository, private val itemId: Long) : ViewModel() {
    val state: StateFlow<DetailState> = combine(
        repo.items.observe(itemId),
        repo.documents.forItem(itemId),
        repo.amcs.forItem(itemId),
        repo.services.forItem(itemId),
    ) { item, docs, amcs, services -> DetailState(true, item, docs, amcs, services) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState())

    val newDoc = MutableStateFlow<NewDoc?>(null)

    fun captured(file: File) { newDoc.value = NewDoc(file.absolutePath, "image/jpeg") }

    fun picked(uri: Uri) = viewModelScope.launch {
        repo.importFile(uri, "doc")?.let { (file, mime) -> newDoc.value = NewDoc(file.absolutePath, mime) }
    }

    fun saveNewDoc(type: DocType, title: String) {
        val doc = newDoc.value ?: return
        newDoc.value = null
        viewModelScope.launch {
            repo.documents.insert(ItemDocument(itemId = itemId, type = type, title = title.ifBlank { type.label }, filePath = doc.path, mimeType = doc.mime))
        }
    }

    fun discardNewDoc() {
        newDoc.value?.let { File(it.path).delete() }
        newDoc.value = null
    }

    fun deleteDoc(doc: ItemDocument) = viewModelScope.launch { repo.deleteDocument(doc) }
    fun saveAmc(amc: Amc) = viewModelScope.launch { repo.amcs.upsert(amc.copy(itemId = itemId)) }
    fun deleteAmc(amc: Amc) = viewModelScope.launch { repo.amcs.delete(amc) }
    fun saveService(s: ServiceRecord) = viewModelScope.launch { repo.services.upsert(s.copy(itemId = itemId)) }
    fun deleteService(s: ServiceRecord) = viewModelScope.launch { repo.services.delete(s) }
    fun updateOdometer(km: Int) = viewModelScope.launch {
        state.value.item?.let { repo.items.upsert(it.copy(odometerKm = km, odometerAt = todayMillis())) }
    }

    val claimPack = MutableStateFlow<ClaimPackState>(ClaimPackState.Idle)

    fun buildClaimPack(docIds: Set<Long>, includeHistory: Boolean) {
        val s = state.value
        val item = s.item ?: return
        claimPack.value = ClaimPackState.Working
        viewModelScope.launch {
            claimPack.value = try {
                // Oldest first, so the bill comes before later papers.
                val docs = s.documents.filter { it.id in docIds }.sortedBy { it.addedAt }
                ClaimPackState.Ready(ClaimPack.build(context, item, docs, s.amcs, s.services, includeHistory))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ClaimPackState.Failed
            } catch (e: OutOfMemoryError) {
                // Very large photos or PDFs: report it rather than crash.
                ClaimPackState.Failed
            }
        }
    }

    fun claimPackHandled() { claimPack.value = ClaimPackState.Idle }

    override fun onCleared() {
        // Left the page with a capture still waiting for its type: it was never saved.
        newDoc.value?.let { File(it.path).delete() }
    }

    /** The screen closes itself once the item flow reports it gone. */
    fun deleteItem() = viewModelScope.launch { state.value.item?.let { repo.deleteItem(it) } }
}
