package com.jude.budgeteer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Secondary and tertiary roles are set to neutrals on purpose: Material's defaults would
// introduce extra hues, and the design calls for a single accent colour.
private val LightColors = lightColorScheme(
    primary = AccentLight,
    onPrimary = OnAccentLight,
    primaryContainer = AccentContainerLight,
    onPrimaryContainer = OnAccentContainerLight,
    secondary = NeutralOnSurfaceVariantLight,
    onSecondary = OnAccentLight,
    secondaryContainer = NeutralSurfaceVariantLight,
    onSecondaryContainer = NeutralOnSurfaceLight,
    tertiary = NeutralOnSurfaceVariantLight,
    onTertiary = OnAccentLight,
    background = NeutralBackgroundLight,
    onBackground = NeutralOnSurfaceLight,
    surface = NeutralBackgroundLight,
    onSurface = NeutralOnSurfaceLight,
    surfaceVariant = NeutralSurfaceVariantLight,
    onSurfaceVariant = NeutralOnSurfaceVariantLight,
    outline = NeutralOutlineLight,
    error = ErrorLight,
)

private val DarkColors = darkColorScheme(
    primary = AccentDark,
    onPrimary = OnAccentDark,
    primaryContainer = AccentContainerDark,
    onPrimaryContainer = OnAccentContainerDark,
    secondary = NeutralOnSurfaceVariantDark,
    onSecondary = NeutralBackgroundDark,
    secondaryContainer = NeutralSurfaceVariantDark,
    onSecondaryContainer = NeutralOnSurfaceDark,
    tertiary = NeutralOnSurfaceVariantDark,
    onTertiary = NeutralBackgroundDark,
    background = NeutralBackgroundDark,
    onBackground = NeutralOnSurfaceDark,
    surface = NeutralBackgroundDark,
    onSurface = NeutralOnSurfaceDark,
    surfaceVariant = NeutralSurfaceVariantDark,
    onSurfaceVariant = NeutralOnSurfaceVariantDark,
    outline = NeutralOutlineDark,
    error = ErrorDark,
)

/**
 * App-wide Material 3 theme. Dynamic (wallpaper) colour is deliberately not used so the
 * app looks the same on every device and keeps its single accent colour.
 */
@Composable
fun BudgeteerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}
