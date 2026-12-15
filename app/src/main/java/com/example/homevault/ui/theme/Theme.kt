package com.example.homevault.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

private val Teal = Color(0xFF0F6E66)
private val TealLight = Color(0xFF7DD3C8)

private val Light = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEEE9),
    onPrimaryContainer = Color(0xFF002420),
    secondary = Color(0xFF4A635F),
    secondaryContainer = Color(0xFFE2ECE9),
    tertiary = Color(0xFFB4541E),
    tertiaryContainer = Color(0xFFFFE3D3),
    onTertiaryContainer = Color(0xFF3A1500),
    background = Color(0xFFF7FAF9),
    surface = Color(0xFFF7FAF9),
    surfaceVariant = Color(0xFFE6ECEA),
)

private val Dark = darkColorScheme(
    primary = TealLight,
    onPrimary = Color(0xFF003732),
    primaryContainer = Color(0xFF005049),
    onPrimaryContainer = Color(0xFFCDEEE9),
    secondary = Color(0xFFB1CCC7),
    secondaryContainer = Color(0xFF334B47),
    tertiary = Color(0xFFFFB68F),
    tertiaryContainer = Color(0xFF6E2D00),
    onTertiaryContainer = Color(0xFFFFE3D3),
)

/** Status colours used for warranty / due-date pills. */
object StatusColors {
    val ok = Color(0xFF2E7D32)
    val warn = Color(0xFFB4541E)
    val bad = Color(0xFFC62828)
    val muted = Color(0xFF6F7977)
}

@Composable
fun HomeVaultTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = base.copy(
            headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        ),
        content = content,
    )
}
