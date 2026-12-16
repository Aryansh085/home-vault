package com.example.homevault.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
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
import com.example.homevault.util.daysFromToday
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    val loaded: Boolean = false,
    val itemCount: Int = 0,
    /** Items whose warranty / policy / document is still valid. */
    val underWarranty: Int = 0,
    val activeAmcs: Int = 0,
    val noteCount: Int = 0,
    val taskCount: Int = 0,
)

class HomeViewModel(app: HomeVaultApp) : ViewModel() {
    private val repo: Repository = app.repository

    val state: StateFlow<HomeState> = combine(
        repo.items.observeAll(), repo.amcs.observeAll(), repo.notes.observeAll(), repo.tasks.observeCount(),
    ) { items, amcs, notes, taskCount ->
        HomeState(
            loaded = true,
            itemCount = items.size,
            underWarranty = items.count { (it.warrantyUntil?.daysFromToday() ?: -1) >= 0 },
            activeAmcs = amcs.groupBy { it.itemId }.count { (_, l) -> l.maxOf { it.endDate }.daysFromToday() >= 0 },
            noteCount = notes.size,
            taskCount = taskCount,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}

/** Fixed, bright colours: the three tiles look the same in light and dark mode and with any theme colour. */
private val ItemGradient = listOf(Color(0xFF1565C0), Color(0xFF00ACC1))
private val NoteGradient = listOf(Color(0xFFE65100), Color(0xFFF9A825))
private val TaskGradient = listOf(Color(0xFF6A1B9A), Color(0xFFD81B60))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddItem: () -> Unit,
    onAddNote: () -> Unit,
    onAddTask: () -> Unit,
    onOpenSettings: () -> Unit,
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
            if (!empty) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Items", s.itemCount.toString(), Icons.Default.HomeWork, Modifier.weight(1f))
                    StatCard("Active cover", s.underWarranty.toString(), Icons.Default.VerifiedUser, Modifier.weight(1f))
                    StatCard("Active AMCs", s.activeAmcs.toString(), Icons.Default.Shield, Modifier.weight(1f))
                }
            }
            // The three big tiles share whatever height is left.
            AddTile(
                title = "Add item",
                subtitle = "Appliances, vehicles, insurance, ID papers",
                count = countText(s.itemCount, "item"),
                icon = Icons.Default.AddHome,
                colors = ItemGradient,
                onClick = onAddItem,
                modifier = Modifier.weight(1f),
            )
            AddTile(
                title = "Add note",
                subtitle = "Anything you want to remember",
                count = countText(s.noteCount, "note"),
                icon = Icons.AutoMirrored.Filled.NoteAdd,
                colors = NoteGradient,
                onClick = onAddNote,
                modifier = Modifier.weight(1f),
            )
            AddTile(
                title = "Add task",
                subtitle = "Plan your day, get a reminder",
                count = countText(s.taskCount, "task"),
                icon = Icons.Default.AddTask,
                colors = TaskGradient,
                onClick = onAddTask,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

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
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.22f), modifier = Modifier.size(64.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (count != null) {
                        Text(count, style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        // Compact: icon and number share one line.
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
