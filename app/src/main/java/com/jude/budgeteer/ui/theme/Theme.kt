package com.jude.budgeteer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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

// One green accent. Secondary, tertiary and the surface shades are green-tinted greys:
// left unset, Material fills them with its default purple tones.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B57),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE8DE),
    onPrimaryContainer = Color(0xFF0A2E24),
    secondary = Color(0xFF444845),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE8E2),
    onSecondaryContainer = Color(0xFF16201C),
    tertiary = Color(0xFF444845),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3E5E1),
    onTertiaryContainer = Color(0xFF1A1C1B),
    background = Color(0xFFF7FAF8),
    onBackground = Color(0xFF1A1C1B),
    surface = Color(0xFFF7FAF8),
    onSurface = Color(0xFF1A1C1B),
    surfaceVariant = Color(0xFFE3E5E1),
    onSurfaceVariant = Color(0xFF444845),
    surfaceDim = Color(0xFFD7DBD8),
    surfaceBright = Color(0xFFF7FAF8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5F2),
    surfaceContainer = Color(0xFFEBF0EC),
    surfaceContainerHigh = Color(0xFFE5EBE7),
    surfaceContainerHighest = Color(0xFFDFE5E1),
    inverseSurface = Color(0xFF2E3230),
    inverseOnSurface = Color(0xFFEFF1EE),
    inversePrimary = Color(0xFF8ED3BC),
    outline = Color(0xFF747874),
    outlineVariant = Color(0xFFC3C8C4),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8ED3BC),
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF15513F),
    onPrimaryContainer = Color(0xFFCDE8DE),
    secondary = Color(0xFFC4C7C3),
    onSecondary = Color(0xFF121413),
    secondaryContainer = Color(0xFF2B3A34),
    onSecondaryContainer = Color(0xFFD6E6DE),
    tertiary = Color(0xFFC4C7C3),
    onTertiary = Color(0xFF121413),
    tertiaryContainer = Color(0xFF2E312F),
    onTertiaryContainer = Color(0xFFE2E3E0),
    background = Color(0xFF111413),
    onBackground = Color(0xFFE2E3E0),
    surface = Color(0xFF111413),
    onSurface = Color(0xFFE2E3E0),
    surfaceVariant = Color(0xFF2E312F),
    onSurfaceVariant = Color(0xFFC4C7C3),
    surfaceDim = Color(0xFF111413),
    surfaceBright = Color(0xFF373B39),
    surfaceContainerLowest = Color(0xFF0C0F0E),
    surfaceContainerLow = Color(0xFF191C1B),
    surfaceContainer = Color(0xFF1D211F),
    surfaceContainerHigh = Color(0xFF272B29),
    surfaceContainerHighest = Color(0xFF323634),
    inverseSurface = Color(0xFFE0E3E0),
    inverseOnSurface = Color(0xFF2E3230),
    inversePrimary = Color(0xFF1F6B57),
    outline = Color(0xFF8E918D),
    outlineVariant = Color(0xFF434845),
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

// Rounder than the Material defaults (12dp cards) for a softer look.
private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

// No dynamic colour, so the app looks the same on every phone.
@Composable
fun BudgeteerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
