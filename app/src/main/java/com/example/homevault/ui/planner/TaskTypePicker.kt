package com.example.homevault.ui.planner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.homevault.ui.Preset
import com.example.homevault.ui.PresetPicker

/** Ready-made tasks, and the name each one starts with. The last is "Other": blank. */
private val presets = listOf(
    Preset("Pay a bill", Icons.AutoMirrored.Filled.ReceiptLong, listOf(Color(0xFF2E7D32), Color(0xFF26A69A))) to "Pay bill",
    Preset("Buy groceries", Icons.Default.ShoppingCart, listOf(Color(0xFFE65100), Color(0xFFF9A825))) to "Buy groceries",
    Preset("Doctor visit", Icons.Default.LocalHospital, listOf(Color(0xFFC62828), Color(0xFFEC407A))) to "Doctor visit",
    Preset("Other", Icons.Default.Edit, listOf(Color(0xFF4527A0), Color(0xFF7E57C2))) to "",
)

/** Step one of adding a task. [onPick] gets the name to start with ("" for Other). */
@Composable
fun TaskTypePicker(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    PresetPicker("What do you need to do?", presets.map { it.first }, onPick = { onPick(presets[it].second) }, onDismiss = onDismiss)
}
