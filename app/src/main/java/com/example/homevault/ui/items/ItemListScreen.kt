package com.example.homevault.ui.items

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
import com.example.homevault.ui.EmptyState
import com.example.homevault.ui.StatusPill
import com.example.homevault.ui.icon
import com.example.homevault.ui.warnDays
import com.example.homevault.ui.expiryStatus
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemListScreen(onOpenItem: (Long) -> Unit, onAddItem: () -> Unit) {
    val app = LocalContext.current.applicationContext as HomeVaultApp
    val items by app.repository.items.observeAll().collectAsStateWithLifecycle(initialValue = null)
    val lead by app.prefs.leadDays.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<Group?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("My things") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddItem) { Icon(Icons.Default.Add, "Add item") }
        },
    ) { padding ->
        val all = items ?: return@Scaffold
        if (all.isEmpty()) {
            EmptyState(Icons.Default.Inventory2, "Nothing here yet", "Tap + to add an appliance, vehicle, insurance policy, licence or subscription.", Modifier.padding(padding))
            return@Scaffold
        }
        val q = query.trim()
        val shown = all.filter { item ->
            (group == null || item.category.group == group) &&
                (q.isEmpty() || listOf(item.name, item.brand, item.model, item.serialNumber, item.location, item.seller)
                    .any { it.contains(q, ignoreCase = true) })
        }
        val present = Group.entries.filter { g -> all.any { it.category.group == g } }

        Column(Modifier.padding(top = padding.calculateTopPadding())) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, brand, serial, room…") },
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
            if (shown.isEmpty()) {
                EmptyState(Icons.Default.SearchOff, "No matches", "Try a different search or filter.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shown, key = { it.id }) { ItemRow(it, warnDays(it, lead)) { onOpenItem(it.id) } }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: Item, leadDays: Int, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemThumb(item, Modifier.size(56.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOf(listOf(item.brand, item.model).filter { it.isNotBlank() }.joinToString(" "), item.location)
                    .filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                StatusPill(expiryStatus(item.category, item.warrantyUntil, leadDays), Modifier.padding(top = 4.dp))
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
