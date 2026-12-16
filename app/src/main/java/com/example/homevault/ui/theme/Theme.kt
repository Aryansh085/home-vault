package com.example.homevault.ui.theme

import com.example.homevault.util.AppConfig
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import com.example.homevault.data.ThemeColor
import com.example.homevault.data.ThemeMode

/** One seed colour per theme, tuned for light and for dark backgrounds, plus an accent. */
private data class Seed(val light: Color, val dark: Color, val accentLight: Color, val accentDark: Color)

private val Orange = Color(0xFFB4541E) to Color(0xFFFFB68F)
private val TealAccent = Color(0xFF0F6E66) to Color(0xFF7DD3C8)

private fun ThemeColor.seed(): Seed = when (this) {
    ThemeColor.TEAL, ThemeColor.WALLPAPER -> Seed(Color(0xFF0F6E66), Color(0xFF7DD3C8), Orange.first, Orange.second)
    ThemeColor.OCEAN -> Seed(Color(0xFF1E5FA8), Color(0xFFA6C8FF), Orange.first, Orange.second)
    ThemeColor.FOREST -> Seed(Color(0xFF2E6B30), Color(0xFF9AD596), Color(0xFF8A5A00), Color(0xFFFFC56B))
    ThemeColor.TERRACOTTA -> Seed(Color(0xFFA6461F), Color(0xFFFFB59A), TealAccent.first, TealAccent.second)
    ThemeColor.PLUM -> Seed(Color(0xFF7A3E8E), Color(0xFFE5B4F5), Color(0xFF9A4060), Color(0xFFFFB1C8))
    ThemeColor.GRAPHITE -> Seed(Color(0xFF44505C), Color(0xFFBAC8D6), Color(0xFF1E5FA8), Color(0xFFA6C8FF))
}

/** Tinting surfaces with a touch of the seed keeps each theme coherent without a full tonal palette. */
private fun lightScheme(s: Seed): ColorScheme {
    val p = s.light
    fun tint(f: Float) = lerp(Color.White, p, f)
    return lightColorScheme(
        primary = p,
        onPrimary = Color.White,
        primaryContainer = tint(0.20f),
        onPrimaryContainer = lerp(p, Color.Black, 0.55f),
        secondary = lerp(p, Color(0xFF5F6368), 0.55f),
        onSecondary = Color.White,
        secondaryContainer = tint(0.12f),
        onSecondaryContainer = lerp(p, Color.Black, 0.5f),
        tertiary = s.accentLight,
        onTertiary = Color.White,
        tertiaryContainer = lerp(Color.White, s.accentLight, 0.18f),
        onTertiaryContainer = lerp(s.accentLight, Color.Black, 0.55f),
        background = tint(0.03f),
        onBackground = Color(0xFF191C1C),
        surface = tint(0.03f),
        onSurface = Color(0xFF191C1C),
        surfaceVariant = tint(0.11f),
        onSurfaceVariant = Color(0xFF444849),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tint(0.05f),
        surfaceContainer = tint(0.07f),
        surfaceContainerHigh = tint(0.09f),
        surfaceContainerHighest = tint(0.12f),
        surfaceBright = tint(0.03f),
        surfaceDim = tint(0.14f),
        outline = Color(0xFF74797A),
        outlineVariant = Color(0xFFC4C8C9),
    )
}

private fun darkScheme(s: Seed, pureBlack: Boolean): ColorScheme {
    val p = s.dark
    val base = if (pureBlack) Color.Black else Color(0xFF111414)
    fun tint(f: Float) = lerp(base, p, f)
    return darkColorScheme(
        primary = p,
        onPrimary = lerp(s.light, Color.Black, 0.55f),
        primaryContainer = lerp(s.light, Color.Black, 0.3f),
        onPrimaryContainer = lerp(Color.White, p, 0.35f),
        secondary = lerp(p, Color(0xFFBDC1C6), 0.5f),
        onSecondary = Color(0xFF1F2424),
        secondaryContainer = tint(0.20f),
        onSecondaryContainer = lerp(Color.White, p, 0.3f),
        tertiary = s.accentDark,
        onTertiary = lerp(s.accentLight, Color.Black, 0.55f),
        tertiaryContainer = lerp(s.accentLight, Color.Black, 0.35f),
        onTertiaryContainer = lerp(Color.White, s.accentDark, 0.35f),
        background = base,
        onBackground = Color(0xFFE1E3E3),
        surface = base,
        onSurface = Color(0xFFE1E3E3),
        surfaceVariant = tint(0.14f),
        onSurfaceVariant = Color(0xFFC4C8C9),
        surfaceContainerLowest = base,
        surfaceContainerLow = tint(0.05f),
        surfaceContainer = tint(0.08f),
        surfaceContainerHigh = tint(0.11f),
        surfaceContainerHighest = tint(0.14f),
        surfaceBright = tint(0.18f),
        surfaceDim = base,
        outline = Color(0xFF8E9293),
        outlineVariant = Color(0xFF444849),
    )
}

/** Whether the app is currently drawn dark; used for colours outside the Material scheme. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Status colours (pills, overdue text), readable on both light and dark backgrounds. */
object StatusColors {
    val ok: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Color(0xFF81C995) else Color(0xFF2E7D32)
    val warn: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Color(0xFFFFB68F) else Color(0xFFB4541E)
    val bad: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Color(0xFFFFB4AB) else Color(0xFFC62828)
    val muted: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Color(0xFFA9AEAF) else Color(0xFF6F7977)
}

/** The swatch shown for a theme in Settings. */
fun ThemeColor.swatch(dark: Boolean): Color = seed().let { if (dark) it.dark else it.light }

val dynamicColorAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S


@Composable
fun HomeVaultTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    color: ThemeColor = ThemeColor.TEAL,
    pureBlack: Boolean = false,
    largeText: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = if (color == ThemeColor.WALLPAPER && dynamicColorAvailable) {
        val context = LocalContext.current
        if (dark) {
            dynamicDarkColorScheme(context).let {
                if (pureBlack) it.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else it
            }
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        if (dark) darkScheme(color.seed(), pureBlack) else lightScheme(color.seed())
    }

    val base = Typography()
    val density = LocalDensity.current
    // "Larger text" scales every font in the app, on top of the phone's own setting.
    val textDensity = if (largeText) Density(density.density, density.fontScale * AppConfig.LARGE_TEXT_SCALE) else density
    CompositionLocalProvider(LocalDarkTheme provides dark, LocalDensity provides textDensity) {
        MaterialTheme(
            colorScheme = scheme,
            typography = base.copy(
                headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            ),
            content = content,
        )
    }
}
