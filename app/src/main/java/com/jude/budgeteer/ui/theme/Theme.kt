package com.jude.budgeteer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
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

// Green throughout: the bars are solid green, the background is mint green
// and cards are white on top of it. Every role is set, because Material fills unset
// ones with its default purple tones.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B57),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9FD0B9),
    onPrimaryContainer = Color(0xFF0A2E24),
    secondary = Color(0xFF444845),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF86C2A7),
    onSecondaryContainer = Color(0xFF0F241B),
    tertiary = Color(0xFF444845),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3E5E1),
    onTertiaryContainer = Color(0xFF1A1C1B),
    background = Color(0xFFBFDDCE),
    onBackground = Color(0xFF1A1C1B),
    surface = Color(0xFFBFDDCE),
    onSurface = Color(0xFF1A1C1B),
    surfaceVariant = Color(0xFFE3E5E1),
    onSurfaceVariant = Color(0xFF444845),
    surfaceDim = Color(0xFFA9CCBB),
    surfaceBright = Color(0xFFD6EBE1),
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
    secondaryContainer = Color(0xFF2F5446),
    onSecondaryContainer = Color(0xFFD6E6DE),
    tertiary = Color(0xFFC4C7C3),
    onTertiary = Color(0xFF121413),
    tertiaryContainer = Color(0xFF2E312F),
    onTertiaryContainer = Color(0xFFE2E3E0),
    background = Color(0xFF12251D),
    onBackground = Color(0xFFE2E3E0),
    surface = Color(0xFF12251D),
    onSurface = Color(0xFFE2E3E0),
    surfaceVariant = Color(0xFF2E312F),
    onSurfaceVariant = Color(0xFFC4C7C3),
    surfaceDim = Color(0xFF12251D),
    surfaceBright = Color(0xFF30443B),
    // Cards use this role, so in dark mode it is lighter than the background
    // (Material's default is darker, which would sink the cards into it).
    surfaceContainerLowest = Color(0xFF203029),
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

// Light mode uses the strong green; dark mode the deep container green, so the white
// status bar icons (set in MainActivity) are readable on both.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun appBarColors(): TopAppBarColors {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme == DarkColors
    val content = if (dark) scheme.onPrimaryContainer else scheme.onPrimary
    return TopAppBarDefaults.topAppBarColors(
        containerColor = if (dark) scheme.primaryContainer else scheme.primary,
        titleContentColor = content,
        navigationIconContentColor = content,
        actionIconContentColor = content,
    )
}

@Composable
fun navigationBarColor(): Color = MaterialTheme.colorScheme.primaryContainer

@Composable
fun navigationBarItemColors(): NavigationBarItemColors {
    val scheme = MaterialTheme.colorScheme
    return NavigationBarItemDefaults.colors(
        selectedIconColor = scheme.onPrimary,
        selectedTextColor = scheme.onPrimaryContainer,
        indicatorColor = scheme.primary,
        unselectedIconColor = scheme.onPrimaryContainer,
        unselectedTextColor = scheme.onPrimaryContainer,
    )
}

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
