package com.example.homevault.ui.notes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.homevault.ui.Preset
import com.example.homevault.ui.PresetPicker

/** What a ready-made note starts with. A [private] one is blurred in lists and needs the screen lock to open. */
data class NoteTemplate(val title: String, val body: String, val private: Boolean = false)

private val presets = listOf(
    Preset("Groceries list", Icons.Default.ShoppingCart, listOf(Color(0xFFE65100), Color(0xFFF9A825))) to
        NoteTemplate("Groceries list", "• "),
    Preset("Passwords", Icons.Default.Key, listOf(Color(0xFF1A237E), Color(0xFF3949AB))) to
        NoteTemplate("Passwords", "Website / app: \nUsername: \nPassword: \n", private = true),
    Preset("Important numbers", Icons.Default.ContactPhone, listOf(Color(0xFF00695C), Color(0xFF26A69A))) to
        NoteTemplate("Important numbers", "Plumber: \nElectrician: \nGas agency: \nDoctor: \n"),
    Preset("Other", Icons.Default.Edit, listOf(Color(0xFF6A1B9A), Color(0xFFD81B60))) to NoteTemplate("", ""),
)

/** Step one of adding a note. */
@Composable
fun NoteTypePicker(onPick: (NoteTemplate) -> Unit, onDismiss: () -> Unit) {
    PresetPicker("What kind of note?", presets.map { it.first }, onPick = { onPick(presets[it].second) }, onDismiss = onDismiss)
}
