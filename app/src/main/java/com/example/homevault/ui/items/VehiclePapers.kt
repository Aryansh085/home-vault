package com.example.homevault.ui.items

import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Co2
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.homevault.data.DueKind
import com.example.homevault.data.Item
import com.example.homevault.data.VehicleFolder
import com.example.homevault.data.VehiclePaper
import com.example.homevault.ui.StatusPill
import com.example.homevault.ui.expiryStatus
import com.example.homevault.ui.icon
import com.example.homevault.ui.warnDays
import com.example.homevault.util.asDate

private val VehiclePaper.icon: ImageVector
    get() = when (this) {
        VehiclePaper.INSURANCE -> Icons.Default.VerifiedUser
        VehiclePaper.PUC -> Icons.Default.Co2
        VehiclePaper.RC -> Icons.Default.Description
    }

private val VehiclePaper.colors: List<Color>
    get() = when (this) {
        VehiclePaper.INSURANCE -> listOf(Color(0xFF1565C0), Color(0xFF00ACC1))
        VehiclePaper.PUC -> listOf(Color(0xFF2E7D32), Color(0xFF66BB6A))
        VehiclePaper.RC -> listOf(Color(0xFFE65100), Color(0xFFF9A825))
    }

/**
 * A vehicle's Insurance, PUC and RC in one place: each one's number and validity, or a button to add it
 * already filled in for this vehicle. Any other papers of the vehicle are listed below.
 */
@Composable
fun VehiclePapersCard(
    folder: VehicleFolder,
    leads: Map<DueKind, Int>,
    onOpen: (Long) -> Unit,
    onAdd: (VehiclePaper) -> Unit,
    onOpenFolder: () -> Unit,
) {
    Card(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                "Insurance, PUC & RC",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            VehiclePaper.entries.forEachIndexed { i, kind ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                val paper = folder.main[kind]
                if (paper != null) PaperRow(kind.icon, kind.colors, kind.label, paper, leads) { onOpen(paper.id) }
                else MissingRow(kind) { onAdd(kind) }
            }
            if (folder.others.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Text(
                    "Other papers",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp),
                )
                folder.others.forEach { p ->
                    PaperRow(p.category.icon, listOf(Color(0xFF546E7A), Color(0xFF90A4AE)), p.name, p, leads, showName = false) { onOpen(p.id) }
                }
            }
            // Every paper with its photos, and adding FASTag, fitness, permit…
            FilledTonalButton(
                onClick = onOpenFolder,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(if (folder.all.isEmpty()) "Open papers folder" else "All papers & photos (${folder.all.size})")
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, colors: List<Color>) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PaperRow(icon: ImageVector, colors: List<Color>, label: String, paper: Item, leads: Map<DueKind, Int>, showName: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(icon, colors)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val line = listOfNotNull(
                paper.name.takeIf { showName && !it.equals(label, ignoreCase = true) },
                paper.serialNumber.takeIf { it.isNotBlank() },
                paper.warrantyUntil?.let { "valid till ${it.asDate()}" },
            ).joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Under the text, so the number and date aren't squeezed.
            expiryStatus(paper.category, paper.warrantyUntil, warnDays(paper, leads))?.let { StatusPill(it, Modifier.padding(top = 4.dp)) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MissingRow(kind: VehiclePaper, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(kind.icon, kind.colors.map { it.copy(alpha = 0.45f) })
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(kind.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Not added yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalButton(onClick = onAdd) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add")
        }
    }
}
