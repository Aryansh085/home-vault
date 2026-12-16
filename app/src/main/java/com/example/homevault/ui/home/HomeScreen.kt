package com.example.homevault.ui.home

import com.example.homevault.util.AppConfig
import androidx.compose.material.icons.filled.FolderShared
import com.example.homevault.ui.people.peopleFrom
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.homevault.HomeVaultApp
import com.example.homevault.backup.AutoBackup
import com.example.homevault.data.Repository
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.settings.rememberBackupActions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    val loaded: Boolean = false,
    val itemCount: Int = 0,
    val noteCount: Int = 0,
    val taskCount: Int = 0,
    val peopleCount: Int = 0,
)

class HomeViewModel(app: HomeVaultApp) : ViewModel() {
    private val repo: Repository = app.repository

    val state: StateFlow<HomeState> = combine(
        repo.items.observeAll(), repo.notes.observeAll(), repo.tasks.observeCount(),
    ) { items, notes, taskCount ->
        HomeState(
            loaded = true,
            itemCount = items.size,
            noteCount = notes.size,
            peopleCount = peopleFrom(items, emptyList()).count { it.key.isNotEmpty() },
            taskCount = taskCount,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}

/** Fixed, bright colours: the three tiles look the same in light and dark mode and with any theme colour. */
private val ItemGradient = listOf(Color(0xFF1565C0), Color(0xFF00ACC1))
private val NoteGradient = listOf(Color(0xFFE65100), Color(0xFFF9A825))
private val TaskGradient = listOf(Color(0xFF6A1B9A), Color(0xFFD81B60))
private val PeopleGradient = listOf(Color(0xFF2E7D32), Color(0xFF00897B))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddItem: () -> Unit,
    onAddNote: () -> Unit,
    onAddTask: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPeople: () -> Unit,
) {
    val vm = appViewModel { HomeViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()

    val app = LocalContext.current.applicationContext as HomeVaultApp
    val backup = rememberBackupActions()
    val offerDismissed by app.prefs.restoreOfferDismissed.collectAsStateWithLifecycle()
    val restoredAt by app.prefs.restoredAt.collectAsStateWithLifecycle()
    val autoBackup by AutoBackup.status.collectAsStateWithLifecycle()
    // Restored onto a phone that already backs up weekly: nothing to suggest.
    LaunchedEffect(restoredAt, autoBackup.folder) { if (restoredAt != null && autoBackup.folder != null) app.prefs.clearRestored() }
    val empty = s.loaded && s.itemCount == 0 && s.noteCount == 0 && s.taskCount == 0
    val offerRestore = empty && !offerDismissed && restoredAt == null
    val nudgeWeekly = restoredAt != null && autoBackup.folder == null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("HomeVault") },
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Settings") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (offerRestore) RestoreOfferCard(backup.restore, app.prefs::dismissRestoreOffer)
            if (nudgeWeekly) WeeklyBackupNudgeCard(backup.turnOnWeekly, app.prefs::clearRestored)
            // Three compact tiles; the space below stays free.
            AddTile(
                title = "Add item",
                subtitle = "Appliances, vehicles, insurance, bills",
                count = countText(s.itemCount, "item"),
                icon = Icons.Default.AddHome,
                colors = ItemGradient,
                onClick = onAddItem,
            )
            AddTile(
                title = "Add note",
                subtitle = "Anything you want to remember",
                count = countText(s.noteCount, "note"),
                icon = Icons.AutoMirrored.Filled.NoteAdd,
                colors = NoteGradient,
                onClick = onAddNote,
            )
            AddTile(
                title = "Add task",
                subtitle = "Plan your day, get a reminder",
                count = countText(s.taskCount, "task"),
                icon = Icons.Default.AddTask,
                colors = TaskGradient,
                onClick = onAddTask,
            )
            AddTile(
                title = "Family documents",
                subtitle = "IDs, insurance, certificates… for each person",
                count = when (s.peopleCount) { 0 -> null; 1 -> "1 person's folder"; else -> "${s.peopleCount} people's folders" },
                icon = Icons.Default.FolderShared,
                colors = PeopleGradient,
                onClick = onOpenPeople,
            )
        }
    }
}

private val TILE_HEIGHT = AppConfig.HOME_TILE_HEIGHT_DP.dp

private fun countText(n: Int, noun: String) = when (n) {
    0 -> null
    1 -> "1 $noun saved"
    else -> "$n ${noun}s saved"
}

/** A big, colourful, full-width button: icon, what it does, and how many are already saved. */
@Composable
private fun AddTile(
    title: String,
    subtitle: String,
    count: String?,
    icon: ImageVector,
    colors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(TILE_HEIGHT),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.22f), modifier = Modifier.size(46.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    // How many are saved, or what it's for when there are none yet.
                    Text(count ?: subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
    }
}
