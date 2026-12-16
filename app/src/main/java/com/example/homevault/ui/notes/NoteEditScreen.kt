package com.example.homevault.ui.notes

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.homevault.data.Note
import com.example.homevault.data.Repository
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.relativeTime
import kotlinx.coroutines.launch

class NoteEditViewModel(private val repo: Repository, noteId: Long) : ViewModel() {
    var title by mutableStateOf("")
    var body by mutableStateOf("")
    var pinned by mutableStateOf(false)
    var hidden by mutableStateOf(false)
    var loaded by mutableStateOf(noteId == 0L)
        private set
    private var original: Note? = null

    init {
        if (noteId != 0L) viewModelScope.launch {
            repo.notes.get(noteId)?.let { n ->
                original = n
                title = n.title
                body = n.body
                pinned = n.pinned
                hidden = n.hidden
            }
            loaded = true
        }
    }

    val existing: Note? get() = original

    /** The ready-made note this one started from, if any. */
    private var template: NoteTemplate? = null

    fun start(t: NoteTemplate) {
        template = t
        title = t.title
        body = t.body
        hidden = t.private
    }

    /** Saves if anything changed. A brand-new note left completely empty is simply dropped. */
    suspend fun save() {
        val t = title.trim()
        val b = body.trimEnd()
        val o = original
        if (o == null) {
            if (t.isEmpty() && b.isBlank()) return
            // Picked a ready-made note but wrote nothing in it: don't keep an empty template.
            template?.let { if (t == it.title.trim() && b == it.body.trimEnd()) return }
            repo.notes.insert(Note(title = t, body = b, pinned = pinned, hidden = hidden))
        } else if (o.title != t || o.body != b || o.pinned != pinned) {
            repo.notes.upsert(o.copy(title = t, body = b, pinned = pinned, hidden = hidden, updatedAt = System.currentTimeMillis()))
        } else if (o.hidden != hidden) {
            // Making a note private isn't an edit of its content.
            repo.notes.upsert(o.copy(hidden = hidden))
        }
    }

    suspend fun delete() {
        original?.let { repo.notes.delete(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditScreen(noteId: Long, onDone: () -> Unit) {
    val vm = appViewModel { NoteEditViewModel(it.repository, noteId) }
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // Going back saves, like most note apps.
    val saveAndClose: () -> Unit = { scope.launch { vm.save(); onDone() } }
    BackHandler(onBack = saveAndClose)

    // A new note starts with "What kind of note?"; cancelling it closes the editor.
    var choosing by rememberSaveable { mutableStateOf(noteId == 0L) }
    if (choosing) NoteTypePicker(onPick = { vm.start(it); choosing = false }, onDismiss = onDone)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (noteId == 0L) "New note" else "Edit note") },
                navigationIcon = { IconButton(onClick = saveAndClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Save and go back") } },
                actions = {
                    IconButton(onClick = {
                        vm.hidden = !vm.hidden
                        Toast.makeText(
                            context,
                            if (vm.hidden) "Private: title blurred in lists, opening needs your screen lock" else "No longer private",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }) {
                        Icon(
                            if (vm.hidden) Icons.Default.Lock else Icons.Default.LockOpen,
                            if (vm.hidden) "Make visible" else "Make private",
                            tint = if (vm.hidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { vm.pinned = !vm.pinned }) {
                        Icon(
                            if (vm.pinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                            if (vm.pinned) "Unpin" else "Pin to top",
                            tint = if (vm.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (noteId != 0L) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete note") }
                    Button(onClick = saveAndClose, enabled = vm.loaded, modifier = Modifier.padding(end = 8.dp)) {
                        Icon(Icons.Default.Check, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                        Text("Save", style = MaterialTheme.typography.titleMedium)
                    }
                },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        val plain = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        )
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
        ) {
            vm.existing?.let {
                Text(
                    "Edited ${it.updatedAt.relativeTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            TextField(
                value = vm.title,
                onValueChange = { vm.title = it },
                placeholder = { Text("Title", style = MaterialTheme.typography.titleLarge) },
                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                colors = plain,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = vm.body,
                onValueChange = { vm.body = it },
                placeholder = { Text("Write your note…") },
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = plain,
                minLines = 12,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this note?") },
            text = { Text("It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { vm.delete(); onDone() }
                }) { Text("Delete", color = StatusColors.bad) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
