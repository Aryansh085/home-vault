package com.example.homevault.ui.items

import com.example.homevault.data.vehicleFolder
import com.example.homevault.ui.people.PersonNameDialog
import com.example.homevault.ui.people.personFolders
import com.example.homevault.ui.people.peopleFrom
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Group
import com.example.homevault.data.Item
import com.example.homevault.data.Note
import com.example.homevault.data.searchItems
import com.example.homevault.data.searchNotes
import com.example.homevault.data.snippet
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import com.example.homevault.ui.EmptyState
import com.example.homevault.ui.StatusPill
import com.example.homevault.ui.icon
import com.example.homevault.ui.warnDays
import com.example.homevault.ui.expiryStatus
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemListScreen(onOpenItem: (Long) -> Unit, onAddItem: () -> Unit, onOpenNote: (Long) -> Unit, onOpenPerson: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as HomeVaultApp
    val repo = app.repository
    val items by repo.items.observeAll().collectAsStateWithLifecycle(initialValue = null)
    val documents by repo.documents.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val amcs by repo.amcs.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val services by repo.services.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val notes by repo.notes.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val lead by app.prefs.leadDays.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<Group?>(null) }
    var addingPerson by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("My things") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddItem) { Icon(Icons.Default.Add, "Add item") }
        },
    ) { padding ->
        val all = items ?: return@Scaffold
        if (all.isEmpty()) {
            EmptyState(Icons.Default.Inventory2, "Nothing here yet", "Tap + to add an appliance, vehicle, insurance policy or subscription.", Modifier.padding(padding))
            return@Scaffold
        }
        val shown = searchItems(query, all.filter { group == null || it.category.group == group }, documents, amcs, services)
        // Notes aren't in any group, so they only show up for an unfiltered search.
        val noteHits = if (group == null) searchNotes(query, notes) else emptyList()
        val present = Group.entries.filter { g -> all.any { it.category.group == g } }

        Column(Modifier.padding(top = padding.calculateTopPadding())) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search things, papers, serials, notes…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear") } },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            if (present.size > 1) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = group == null, onClick = { group = null }, label = { Text("All") }) }
                    items(present) { g ->
                        FilterChip(
                            selected = group == g,
                            onClick = { group = if (group == g) null else g },
                            label = { Text(g.label) },
                            leadingIcon = { Icon(g.icon, null, Modifier.size(18.dp)) },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }
            if (shown.isEmpty() && noteHits.isEmpty()) {
                EmptyState(Icons.Default.SearchOff, "No matches", "Try a different search or filter.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (group == Group.DOCUMENT && query.isBlank()) {
                        // One folder per person; each opens their papers with all the pages.
                        personFolders(peopleFrom(all, documents), onOpen = { onOpenPerson(it.name) }, onAddPerson = { addingPerson = true })
                    } else if (group == Group.DOCUMENT) {
                        // Searching: papers sorted by whose they are: "Papa", "Riya", "Honda City", then the rest.
                        shown.groupBy { it.item.location.trim().lowercase() }
                            .toSortedMap(compareBy<String> { it.isEmpty() }.thenBy { it })
                            .forEach { (key, hits) ->
                                item(key = "holder-$key") {
                                    Text(
                                        hits.first().item.location.trim().ifEmpty { "Not assigned" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                items(hits.sortedBy { it.item.name.lowercase() }, key = { it.item.id }) { hit ->
                                    ItemRow(hit.item, hit.where, warnDays(hit.item, lead), underHolder = true) { onOpenItem(hit.item.id) }
                                }
                            }
                    } else if (group == Group.VEHICLE && query.isBlank()) {
                        // Each vehicle with its Insurance, PUC, RC and other papers tucked under it.
                        shown.forEach { hit ->
                            item(key = hit.item.id) { ItemRow(hit.item, hit.where, warnDays(hit.item, lead)) { onOpenItem(hit.item.id) } }
                            val folder = vehicleFolder(hit.item, all)
                            items(folder.all, key = { "v-${hit.item.id}-${it.id}" }) { p ->
                                ItemRow(p, null, warnDays(p, lead), underHolder = true, indent = true) { onOpenItem(p.id) }
                            }
                        }
                    } else {
                        items(shown, key = { it.item.id }) { hit -> ItemRow(hit.item, hit.where, warnDays(hit.item, lead)) { onOpenItem(hit.item.id) } }
                    }
                    if (noteHits.isNotEmpty()) {
                        item(key = "notes-header") {
                            Text("In your notes", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        }
                        items(noteHits, key = { "note-${it.id}" }) { note -> NoteHitRow(note, query) { onOpenNote(note.id) } }
                    }
                }
            }
        }
    }
    if (addingPerson) {
        PersonNameDialog("Add person", confirm = "Open folder", onDone = { addingPerson = false; onOpenPerson(it) }, onDismiss = { addingPerson = false })
    }
}

@Composable
private fun ItemRow(item: Item, where: String?, leadDays: Int, underHolder: Boolean = false, indent: Boolean = false, onClick: () -> Unit) {
    // Indented: a paper listed under its vehicle.
    Card(Modifier.fillMaxWidth().padding(start = if (indent) 28.dp else 0.dp).clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemThumb(item, Modifier.size(56.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val parts = when {
                    // Already under a "Papa" heading: just the number.
                    underHolder -> listOf(item.serialNumber)
                    // Whose it is, then its number.
                    item.category.group == Group.DOCUMENT -> listOf(item.location, item.serialNumber)
                    else -> listOf(listOf(item.brand, item.model).filter { it.isNotBlank() }.joinToString(" "), item.location)
                }
                val sub = parts.filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (where != null) Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                expiryStatus(item.category, item.warrantyUntil, leadDays)?.let { StatusPill(it, Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

@Composable
private fun NoteHitRow(note: Note, query: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.StickyNote2, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note.body.isNotBlank()) {
                    val words = query.trim().split(Regex("""\s+"""))
                    Text(snippet(note.body, words), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun ItemThumb(item: Item, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        if (item.photoPath != null) {
            AsyncImage(
                model = File(item.photoPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)),
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(item.category.icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}
