package org.opensourcepos.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OsposPrimary = Color(0xFF1B4F72)
val OsposOnPrimary = Color(0xFFFFFFFF)
val OsposPrimaryContainer = Color(0xFFD4E6F1)
val OsposOnPrimaryContainer = Color(0xFF0B2545)

val OsposSecondary = Color(0xFF1F618D)
val OsposOnSecondary = Color(0xFFFFFFFF)
val OsposSecondaryContainer = Color(0xFFD6EAF8)
val OsposOnSecondaryContainer = Color(0xFF154360)

val OsposTertiary = Color(0xFF1E8449)
val OsposError = Color(0xFFC0392B)
val OsposSurface = Color(0xFFF8FAFC)
val OsposSurfaceVariant = Color(0xFFEBF1F5)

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
    error = OsposError,
    background = OsposSurface,
    surface = Color.White,
    surfaceVariant = OsposSurfaceVariant
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FB3D5),
    onPrimary = Color(0xFF0A2239),
    primaryContainer = Color(0xFF1B4F72),
    onPrimaryContainer = Color(0xFFD4E6F1),
    secondary = Color(0xFF85C1E9),
    tertiary = Color(0xFF52BE80),
    error = Color(0xFFE74C3C)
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
