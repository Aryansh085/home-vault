package com.example.homevault.ui.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.HomeVaultApp
import kotlinx.coroutines.flow.combine

/** Fixed avatar colours; a person always gets the same one. */
private val AvatarColors = listOf(
    listOf(Color(0xFF1565C0), Color(0xFF00ACC1)),
    listOf(Color(0xFFE65100), Color(0xFFF9A825)),
    listOf(Color(0xFF6A1B9A), Color(0xFFD81B60)),
    listOf(Color(0xFF2E7D32), Color(0xFF00897B)),
    listOf(Color(0xFFC62828), Color(0xFFFF7043)),
    listOf(Color(0xFF283593), Color(0xFF7E57C2)),
)
private val UnassignedColors = listOf(Color(0xFF546E7A), Color(0xFF90A4AE))

fun avatarColors(key: String): List<Color> =
    if (key.isEmpty()) UnassignedColors else AvatarColors[Math.floorMod(key.hashCode(), AvatarColors.size)]

@Composable
fun Avatar(key: String, name: String, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(avatarColors(key))),
        contentAlignment = Alignment.Center,
    ) {
        if (key.isEmpty()) {
            Icon(Icons.Default.QuestionMark, null, tint = Color.White, modifier = Modifier.size((size / 2).dp))
        } else {
            Text(
                name.trim().take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size * 0.42f).sp,
            )
        }
    }
}

/** Two folders to a row, then an "Add person" folder. Used on its own screen and in My things. */
fun LazyListScope.personFolders(people: List<Person>, onOpen: (Person) -> Unit, onAddPerson: () -> Unit) {
    val tiles: List<Person?> = people + null
    tiles.chunked(2).forEachIndexed { row, pair ->
        item(key = "folders-$row-${pair.joinToString { it?.key ?: "+" }}") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { p ->
                    if (p == null) AddPersonTile(Modifier.weight(1f), onAddPerson) else FolderTile(p, Modifier.weight(1f)) { onOpen(p) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FolderTile(person: Person, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier.height(150.dp), shape = RoundedCornerShape(22.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Avatar(person.key, person.name, 56)
            Spacer(Modifier.height(10.dp))
            Text(
                person.name.ifEmpty { "Not assigned" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                folderSummary(person),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AddPersonTile(modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.height(150.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.PersonAdd, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("Add person", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Papa, Riya, Dadi…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Asks for a name: a new person, a new name for someone, or what an "Other" document is called. */
@Composable
fun PersonNameDialog(
    title: String,
    initial: String = "",
    confirm: String,
    label: String = "Name",
    placeholder: String = "e.g. Papa, Riya, Dadi",
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(label) },
                placeholder = { Text(placeholder) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(name.trim()) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Everyone's papers, one folder per person. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(onBack: () -> Unit, onOpenPerson: (String) -> Unit) {
    val repo = (LocalContext.current.applicationContext as HomeVaultApp).repository
    val people by remember { combine(repo.items.observeAll(), repo.documents.observeAll(), ::peopleFrom) }
        .collectAsStateWithLifecycle(initialValue = null)
    var adding by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Family documents") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        val list = people ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Text(
                    "Keep everyone's Aadhaar, PAN, passport, degree and more in one folder per person.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            personFolders(list, onOpen = { onOpenPerson(it.name) }, onAddPerson = { adding = true })
        }
    }
    if (adding) {
        PersonNameDialog("Add person", confirm = "Open folder", onDone = { adding = false; onOpenPerson(it) }, onDismiss = { adding = false })
    }
}
