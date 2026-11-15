package com.jude.budgeteer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Default = Typography()

/**
 * Type scale built on Material's defaults. Headlines are used for money amounts, so they
 * get a heavier weight; titles and labels are medium so section headings stand apart from
 * body text without needing colour.
 */
val Typography = Typography(
    headlineLarge = Default.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = Default.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Default.titleLarge.copy(fontWeight = FontWeight.Medium),
    titleMedium = Default.titleMedium.copy(fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    bodyMedium = Default.bodyMedium,
    labelLarge = Default.labelLarge.copy(fontWeight = FontWeight.Medium),
)
