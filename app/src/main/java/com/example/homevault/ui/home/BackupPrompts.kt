package com.example.homevault.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Shown on a fresh install with nothing in it: the way back for someone moving to a new phone. */
@Composable
fun RestoreOfferCard(onRestore: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) = PromptCard(
    icon = Icons.Default.Restore,
    title = "Coming from another phone?",
    body = "If you backed up HomeVault before, restore that file to bring back your items, bills, photos and notes. " +
        "You'll need the backup's password.",
    action = "Restore backup",
    onAction = onRestore,
    onDismiss = onDismiss,
    modifier = modifier,
)

/** Shown after a restore: weekly backup settings stay with the old phone, so they're off here. */
@Composable
fun WeeklyBackupNudgeCard(onTurnOn: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) = PromptCard(
    icon = Icons.Default.Backup,
    title = "Your data is back",
    body = "Weekly backup is off on this phone. Turn it on so this phone's data is safe too.",
    action = "Turn on",
    onAction = onTurnOn,
    onDismiss = onDismiss,
    modifier = modifier,
)

@Composable
private fun PromptCard(
    icon: ImageVector,
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier,
) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                Spacer(Modifier.width(4.dp))
                Button(onClick = onAction) { Text(action) }
            }
        }
    }
}
