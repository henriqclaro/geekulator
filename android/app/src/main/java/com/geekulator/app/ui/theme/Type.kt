package com.geekulator.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

const val TABULAR_NUMERALS_FEATURE = "tnum"

private fun TextStyle.withTabularNumerals(): TextStyle =
    copy(
        fontFamily = FontFamily.SansSerif,
        fontFeatureSettings = TABULAR_NUMERALS_FEATURE,
    )

private val BaseTypography = Typography()

val GeekulatorTypography = Typography(
    displayLarge = BaseTypography.displayLarge.withTabularNumerals(),
    displayMedium = BaseTypography.displayMedium.withTabularNumerals(),
    // Committed Result: displaySmall (36.sp, FontWeight.SemiBold, tight tracking -0.5.sp)
    displaySmall = BaseTypography.displaySmall.withTabularNumerals().copy(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
    ),
    // Active Expression Input tier 1: headlineLarge (32.sp, FontWeight.Normal)
    headlineLarge = BaseTypography.headlineLarge.withTabularNumerals().copy(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Normal,
    ),
    // Active Expression Input tier 2: headlineMedium (26.sp, FontWeight.Normal)
    headlineMedium = BaseTypography.headlineMedium.withTabularNumerals().copy(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Normal,
    ),
    // Live Ghost Preview: headlineSmall (24.sp, FontWeight.Medium)
    headlineSmall = BaseTypography.headlineSmall.withTabularNumerals().copy(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Medium,
    ),
    // Active Expression Input tier 3 & Keypad Primary Glyphs: titleLarge (22.sp, FontWeight.Medium)
    titleLarge = BaseTypography.titleLarge.withTabularNumerals().copy(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium,
    ),
    titleMedium = BaseTypography.titleMedium.withTabularNumerals(),
    titleSmall = BaseTypography.titleSmall.withTabularNumerals(),
    bodyLarge = BaseTypography.bodyLarge.withTabularNumerals(),
    bodyMedium = BaseTypography.bodyMedium.withTabularNumerals(),
    bodySmall = BaseTypography.bodySmall.withTabularNumerals(),
    labelLarge = BaseTypography.labelLarge.withTabularNumerals(),
    labelMedium = BaseTypography.labelMedium.withTabularNumerals(),
    // Keypad Secondary Hints: labelSmall (11.sp, FontWeight.Normal)
    labelSmall = BaseTypography.labelSmall.withTabularNumerals().copy(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal,
    ),
)
