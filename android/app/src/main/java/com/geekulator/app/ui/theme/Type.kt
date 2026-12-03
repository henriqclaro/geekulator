package com.geekulator.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppFontFamily

const val TABULAR_NUMERALS_FEATURE = "tnum"

@OptIn(ExperimentalTextApi::class)
private fun variableFontFamily(
    resId: Int,
    vararg extraSettings: FontVariation.Setting,
): FontFamily {
    val weights = listOf(
        FontWeight.Normal,
        FontWeight.Medium,
        FontWeight.SemiBold,
        FontWeight.Bold,
    )
    return FontFamily(
        weights.map { weight ->
            Font(
                resId = resId,
                weight = weight,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight.weight),
                    *extraSettings,
                ),
            )
        },
    )
}

@OptIn(ExperimentalTextApi::class)
private val InterFontFamily: FontFamily by lazy {
    variableFontFamily(R.font.inter_var)
}

@OptIn(ExperimentalTextApi::class)
private val GoogleSansFontFamily: FontFamily by lazy {
    // Google Sans Display/Standard master uses optical size opsz = 18
    variableFontFamily(
        R.font.google_sans_var,
        FontVariation.Setting("opsz", 18f),
    )
}

@OptIn(ExperimentalTextApi::class)
private val GoogleSansTextFontFamily: FontFamily by lazy {
    // Google Sans Text is encoded in the Google Sans variable master at optical size opsz = 17
    variableFontFamily(
        R.font.google_sans_var,
        FontVariation.Setting("opsz", 17f),
    )
}

@OptIn(ExperimentalTextApi::class)
private val GoogleSansFlexRoundedFontFamily: FontFamily by lazy {
    // Google Sans Flex with maximum roundness axis (ROND = 100) matching Google Calculator
    variableFontFamily(
        R.font.google_sans_flex_var,
        FontVariation.Setting("ROND", 100f),
        FontVariation.Setting("opsz", 18f),
    )
}

@OptIn(ExperimentalTextApi::class)
private val RobotoFontFamily: FontFamily by lazy {
    variableFontFamily(R.font.roboto_var)
}

@OptIn(ExperimentalTextApi::class)
private val RubikFontFamily: FontFamily by lazy {
    variableFontFamily(R.font.rubik_var)
}

fun resolveAppFontFamily(appFont: AppFontFamily): FontFamily = when (appFont) {
    AppFontFamily.INTER -> InterFontFamily
    AppFontFamily.GOOGLE_SANS -> GoogleSansFontFamily
    AppFontFamily.GOOGLE_SANS_TEXT -> GoogleSansTextFontFamily
    AppFontFamily.GOOGLE_SANS_FLEX -> GoogleSansFlexRoundedFontFamily
    AppFontFamily.ROBOTO -> RobotoFontFamily
    AppFontFamily.RUBIK -> RubikFontFamily
    AppFontFamily.DEVICE_DEFAULT -> FontFamily.Default
}

private fun TextStyle.withAppFontAndTabularNumerals(fontFamily: FontFamily): TextStyle =
    copy(
        fontFamily = fontFamily,
        fontFeatureSettings = TABULAR_NUMERALS_FEATURE,
    )

private val BaseTypography = Typography()

fun geekulatorTypography(appFont: AppFontFamily = AppFontFamily.INTER): Typography {
    val family = resolveAppFontFamily(appFont)
    return Typography(
        displayLarge = BaseTypography.displayLarge.withAppFontAndTabularNumerals(family),
        displayMedium = BaseTypography.displayMedium.withAppFontAndTabularNumerals(family),
        // Committed Result: displaySmall (36.sp, FontWeight.SemiBold, tight tracking -0.5.sp)
        displaySmall = BaseTypography.displaySmall.withAppFontAndTabularNumerals(family).copy(
            fontSize = 36.sp,
            lineHeight = 42.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.5).sp,
        ),
        // Active Expression Input tier 1: headlineLarge (32.sp, FontWeight.Normal)
        headlineLarge = BaseTypography.headlineLarge.withAppFontAndTabularNumerals(family).copy(
            fontSize = 32.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.Normal,
        ),
        // Active Expression Input tier 2: headlineMedium (26.sp, FontWeight.Normal)
        headlineMedium = BaseTypography.headlineMedium.withAppFontAndTabularNumerals(family).copy(
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Normal,
        ),
        // Live Ghost Preview: headlineSmall (24.sp, FontWeight.Medium)
        headlineSmall = BaseTypography.headlineSmall.withAppFontAndTabularNumerals(family).copy(
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Medium,
        ),
        // Active Expression Input tier 3 & Keypad Primary Glyphs: titleLarge (22.sp, FontWeight.Medium)
        titleLarge = BaseTypography.titleLarge.withAppFontAndTabularNumerals(family).copy(
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Medium,
        ),
        titleMedium = BaseTypography.titleMedium.withAppFontAndTabularNumerals(family),
        titleSmall = BaseTypography.titleSmall.withAppFontAndTabularNumerals(family),
        bodyLarge = BaseTypography.bodyLarge.withAppFontAndTabularNumerals(family),
        bodyMedium = BaseTypography.bodyMedium.withAppFontAndTabularNumerals(family),
        bodySmall = BaseTypography.bodySmall.withAppFontAndTabularNumerals(family),
        labelLarge = BaseTypography.labelLarge.withAppFontAndTabularNumerals(family),
        labelMedium = BaseTypography.labelMedium.withAppFontAndTabularNumerals(family),
        // Keypad Secondary Hints: labelSmall (11.sp, FontWeight.Normal)
        labelSmall = BaseTypography.labelSmall.withAppFontAndTabularNumerals(family).copy(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Normal,
        ),
    )
}

val GeekulatorTypography: Typography by lazy { geekulatorTypography(AppFontFamily.INTER) }
