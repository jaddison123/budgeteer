package com.jude.budgeteer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

object Spacing {
    val small = 8.dp
    val medium = 16.dp
    val large = 24.dp
}

// One green accent; secondary/tertiary are greys so no other colours sneak in.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B57),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE8DE),
    onPrimaryContainer = Color(0xFF0A2E24),
    secondary = Color(0xFF444845),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E5E1),
    onSecondaryContainer = Color(0xFF1A1C1B),
    tertiary = Color(0xFF444845),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAFAF8),
    onBackground = Color(0xFF1A1C1B),
    surface = Color(0xFFFAFAF8),
    onSurface = Color(0xFF1A1C1B),
    surfaceVariant = Color(0xFFE3E5E1),
    onSurfaceVariant = Color(0xFF444845),
    outline = Color(0xFF747874),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8ED3BC),
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF15513F),
    onPrimaryContainer = Color(0xFFCDE8DE),
    secondary = Color(0xFFC4C7C3),
    onSecondary = Color(0xFF121413),
    secondaryContainer = Color(0xFF2E312F),
    onSecondaryContainer = Color(0xFFE2E3E0),
    tertiary = Color(0xFFC4C7C3),
    onTertiary = Color(0xFF121413),
    background = Color(0xFF121413),
    onBackground = Color(0xFFE2E3E0),
    surface = Color(0xFF121413),
    onSurface = Color(0xFFE2E3E0),
    surfaceVariant = Color(0xFF2E312F),
    onSurfaceVariant = Color(0xFFC4C7C3),
    outline = Color(0xFF8E918D),
    error = Color(0xFFF2B8B5),
)

private val default = Typography()

private val AppTypography = Typography(
    headlineLarge = default.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = default.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = default.titleLarge.copy(fontWeight = FontWeight.Medium),
    titleMedium = default.titleMedium.copy(fontWeight = FontWeight.Medium),
    labelLarge = default.labelLarge.copy(fontWeight = FontWeight.Medium),
)

// No dynamic colour, so the app looks the same on every phone.
@Composable
fun BudgeteerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
