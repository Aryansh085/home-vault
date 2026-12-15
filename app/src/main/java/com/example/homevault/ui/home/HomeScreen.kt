package com.example.homevault.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.homevault.data.DueEvent
import com.example.homevault.data.DueKind
import com.example.homevault.data.Item
import com.example.homevault.data.Repository
import com.example.homevault.ui.EmptyState
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import com.example.homevault.util.money
import com.example.homevault.util.relative
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    val loaded: Boolean = false,
    val itemCount: Int = 0,
    val totalValue: Double = 0.0,
    /** Items whose warranty / policy / document is still valid. */
    val underWarranty: Int = 0,
    val activeAmcs: Int = 0,
    val upcoming: List<DueEvent> = emptyList(),
    val recent: List<Item> = emptyList(),
)

class HomeViewModel(repo: Repository) : ViewModel() {
    val state: StateFlow<HomeState> = combine(repo.items.observeAll(), repo.amcs.observeAll(), repo.dueEvents) { items, amcs, events ->
        HomeState(
            loaded = true,
            itemCount = items.size,
            totalValue = items.sumOf { it.price ?: 0.0 },
            underWarranty = items.count { (it.warrantyUntil?.daysFromToday() ?: -1) >= 0 },
            activeAmcs = amcs.groupBy { it.itemId }.count { (_, l) -> l.maxOf { it.endDate }.daysFromToday() >= 0 },
            // Recently lapsed things stay visible for a month so they are not missed.
            upcoming = events.filter { it.date.daysFromToday() in -30..90 },
            recent = items.sortedByDescending { it.createdAt }.take(3),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenItem: (Long) -> Unit, onAddItem: () -> Unit, onSeeAll: () -> Unit) {
    val vm = appViewModel { HomeViewModel(it.repository) }
    val s by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("HomeVault") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAddItem, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add item") })
        },
    ) { padding ->
        if (s.loaded && s.itemCount == 0) {
            EmptyState(
                Icons.Default.HomeWork,
                "Your home, on record",
                "Add an appliance, your car, an insurance policy or a licence. Keep the papers in one place and get a reminder before anything runs out.",
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Items", s.itemCount.toString(), Icons.Default.HomeWork, Modifier.weight(1f))
                    StatCard("Active cover", s.underWarranty.toString(), Icons.Default.VerifiedUser, Modifier.weight(1f))
                    StatCard("Active AMCs", s.activeAmcs.toString(), Icons.Default.Shield, Modifier.weight(1f))
                }
            }
            if (s.totalValue > 0) item {
                Text(
                    "Total recorded value: ${s.totalValue.money()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item { SectionTitle("Coming up") }
            if (s.upcoming.isEmpty()) item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.EventAvailable, null, tint = StatusColors.ok)
                        Spacer(Modifier.width(12.dp))
                        Text("Nothing due in the next 90 days.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(s.upcoming, key = { it.key }) { DueRow(it) { onOpenItem(it.itemId) } }

            if (s.recent.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Recently added", Modifier.weight(1f))
                        TextButton(onClick = onSeeAll) { Text("See all") }
                    }
                }
                items(s.recent, key = { "recent-${it.id}" }) { item ->
                    Card(Modifier.fillMaxWidth().clickable { onOpenItem(item.id) }) {
                        Column(Modifier.padding(16.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            val sub = listOf(item.brand, item.location).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 8.dp))
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DueRow(event: DueEvent, onClick: () -> Unit) {
    val days = event.date.daysFromToday()
    val color = when {
        days < 0 -> StatusColors.bad
        days <= 7 -> StatusColors.warn
        else -> MaterialTheme.colorScheme.primary
    }
    val icon = when (event.kind) {
        DueKind.WARRANTY -> Icons.Default.VerifiedUser
        DueKind.RENEWAL -> Icons.Default.Autorenew
        DueKind.EXPIRY -> Icons.Default.EventBusy
        DueKind.AMC -> Icons.Default.Shield
        DueKind.SERVICE -> Icons.Default.Handyman
    }
    val what = when {
        days >= 0 -> "${event.kind.label} ${event.date.relative()}"
        event.kind == DueKind.SERVICE -> "Service overdue since ${event.date.asDate()}"
        event.kind == DueKind.AMC -> "AMC lapsed ${event.date.relative()}"
        event.kind == DueKind.RENEWAL -> "Lapsed ${event.date.relative()}"
        event.kind == DueKind.EXPIRY -> "Expired ${event.date.relative()}"
        else -> "Warranty ended ${event.date.relative()}"
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.12f), modifier = Modifier.size(40.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.padding(9.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(event.itemName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(what, style = MaterialTheme.typography.bodySmall, color = color)
            }
            Text(event.date.asDate(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
