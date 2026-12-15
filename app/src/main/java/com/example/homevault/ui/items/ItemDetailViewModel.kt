package com.example.homevault.ui.items

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.homevault.data.Amc
import com.example.homevault.data.DocType
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.Repository
import com.example.homevault.data.ServiceRecord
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

class ItemDetailViewModel(private val repo: Repository, private val itemId: Long) : ViewModel() {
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

    /** The screen closes itself once the item flow reports it gone. */
    fun deleteItem() = viewModelScope.launch { state.value.item?.let { repo.deleteItem(it) } }
}
