package org.opensourcepos.android.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Clean White Minimalist Palette (Square POS / Apple inspired)
val OsposPrimary = Color(0xFF111827)           // Deep Charcoal
val OsposOnPrimary = Color(0xFFFFFFFF)
val OsposPrimaryContainer = Color(0xFFF3F4F6)  // Soft neutral pill/chip
val OsposOnPrimaryContainer = Color(0xFF111827)

val OsposSecondary = Color(0xFF374151)         // Charcoal Slate
val OsposOnSecondary = Color(0xFFFFFFFF)
val OsposSecondaryContainer = Color(0xFFF9FAFB)
val OsposOnSecondaryContainer = Color(0xFF111827)

val OsposTertiary = Color(0xFF16A34A)          // Crisp Emerald (Success/Available/Paid)
val OsposOnTertiary = Color(0xFFFFFFFF)
val OsposTertiaryContainer = Color(0xFFECFDF5)
val OsposOnTertiaryContainer = Color(0xFF065F46)

val OsposError = Color(0xFFDC2626)             // Crisp Red (Occupied/Void/Error)
val OsposErrorContainer = Color(0xFFFEF2F2)
val OsposOnErrorContainer = Color(0xFF991B1B)

val OsposAmber = Color(0xFFD97706)             // Favorite Star / Warning
val OsposSurface = Color(0xFFFFFFFF)           // Pure White
val OsposSubtleBackground = Color(0xFFFAFAFA)  // Ultra-light canvas
val OsposSurfaceVariant = Color(0xFFFAFAFA)
val OsposHairline = Color(0xFFE5E7EB)          // Crisp 1dp hairline divider/border
val OsposOutlineStrong = Color(0xFFD1D5DB)
val OsposMutedText = Color(0xFF6B7280)

val OsposHairlineBorder = BorderStroke(1.dp, OsposHairline)
val OsposActiveBorder = BorderStroke(1.5.dp, OsposPrimary)

private val LightColors = lightColorScheme(
    primary = OsposPrimary,
    onPrimary = OsposOnPrimary,
    primaryContainer = OsposPrimaryContainer,
    onPrimaryContainer = OsposOnPrimaryContainer,
    secondary = OsposSecondary,
    onSecondary = OsposOnSecondary,
    secondaryContainer = OsposSecondaryContainer,
    onSecondaryContainer = OsposOnSecondaryContainer,
    tertiary = OsposTertiary,
    onTertiary = OsposOnTertiary,
    tertiaryContainer = OsposTertiaryContainer,
    onTertiaryContainer = OsposOnTertiaryContainer,
    error = OsposError,
    errorContainer = OsposErrorContainer,
    onErrorContainer = OsposOnErrorContainer,
    background = OsposSurface,
    onBackground = OsposPrimary,
    surface = OsposSurface,
    onSurface = OsposPrimary,
    surfaceVariant = OsposSurfaceVariant,
    onSurfaceVariant = OsposMutedText,
    surfaceContainerLowest = OsposSubtleBackground,
    surfaceContainerLow = OsposSubtleBackground,
    surfaceContainer = OsposSurface,
    outline = OsposOutlineStrong,
    outlineVariant = OsposHairline
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF9FAFB),
    onPrimary = Color(0xFF111827),
    primaryContainer = Color(0xFF1F2937),
    onPrimaryContainer = Color(0xFFF9FAFB),
    secondary = Color(0xFFD1D5DB),
    tertiary = Color(0xFF22C55E),
    error = Color(0xFFEF4444),
    background = Color(0xFF0F172A),
    surface = Color(0xFF111827),
    outlineVariant = Color(0xFF374151)
)

@Composable
fun OsposTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
