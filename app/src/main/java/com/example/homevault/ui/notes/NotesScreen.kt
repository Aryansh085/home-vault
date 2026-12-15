package com.example.homevault.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Note
import com.example.homevault.ui.EmptyState
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.relativeTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(onOpenNote: (Long) -> Unit, onAddNote: () -> Unit) {
    val repo = (LocalContext.current.applicationContext as HomeVaultApp).repository
    val notes by repo.notes.observeAll().collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Note?>(null) }
    val guard = rememberPrivateGuard()

    Scaffold(
        topBar = { TopAppBar(title = { Text("My notes") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAddNote, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add note") })
        },
    ) { padding ->
        val all = notes ?: return@Scaffold
        if (all.isEmpty()) {
            EmptyState(
                Icons.AutoMirrored.Filled.StickyNote2,
                "No notes yet",
                "Jot down anything worth keeping: the plumber's number, Wi-Fi password hints, paint shade codes, what the technician said.",
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        val q = query.trim()
        val shown = if (q.isEmpty()) all else all.filter { !it.hidden && (it.title.contains(q, true) || it.body.contains(q, true)) }

        Column(Modifier.padding(top = padding.calculateTopPadding())) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search notes") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear") } },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (shown.isEmpty()) {
                EmptyState(Icons.Default.SearchOff, "No matches", "Try a different word.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shown, key = { it.id }) { note ->
                        NoteRow(
                            note,
                            onOpen = { guard(note, "Open private note") { onOpenNote(note.id) } },
                            onTogglePin = { scope.launch { repo.notes.upsert(note.copy(pinned = !note.pinned)) } },
                            onToggleHidden = {
                                if (note.hidden) guard(note, "Make note visible") { scope.launch { repo.notes.upsert(note.copy(hidden = false)) } }
                                else scope.launch { repo.notes.upsert(note.copy(hidden = true)) }
                            },
                            onDelete = { guard(note, "Delete private note") { deleting = note } },
                        )
                    }
                }
            }
        }
    }

    deleting?.let { note ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(if (note.hidden) "Delete this private note?" else "Delete \"${note.title.ifBlank { "Untitled" }}\"?") },
            text = { Text("This note will be removed. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = { scope.launch { repo.notes.delete(note) }; deleting = null }) { Text("Delete", color = StatusColors.bad) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NoteRow(note: Note, onOpen: () -> Unit, onTogglePin: () -> Unit, onToggleHidden: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (note.pinned) {
                        Icon(
                            Icons.Default.PushPin, "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp).padding(end = 2.dp),
                        )
                    }
                    if (note.hidden) {
                        Icon(
                            Icons.Default.Lock, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp).padding(end = 4.dp),
                        )
                    }
                    NoteTitle(note, MaterialTheme.typography.titleSmall)
                }
                if (note.hidden) {
                    Text(
                        "Private · tap to unlock",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (note.body.isNotBlank()) {
                    Text(
                        note.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("Edited ${note.updatedAt.relativeTime()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Note options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(
                        text = { Text(if (note.pinned) "Unpin" else "Pin to top") },
                        leadingIcon = { Icon(if (note.pinned) Icons.Outlined.PushPin else Icons.Default.PushPin, null) },
                        onClick = { menu = false; onTogglePin() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (note.hidden) "Make visible" else "Make private") },
                        leadingIcon = { Icon(if (note.hidden) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                        onClick = { menu = false; onToggleHidden() },
                    )
                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}
