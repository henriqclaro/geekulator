package com.geekulator.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppFontFamily

const val TABULAR_NUMERALS_FEATURE = "tnum"

private fun staticFontFamily(
    regular: Int,
    medium: Int,
    semiBold: Int,
    bold: Int,
): FontFamily = FontFamily(
    Font(resId = regular, weight = FontWeight.Normal),
    Font(resId = medium, weight = FontWeight.Medium),
    Font(resId = semiBold, weight = FontWeight.SemiBold),
    Font(resId = bold, weight = FontWeight.Bold),
)

private val InterFontFamily: FontFamily by lazy {
    staticFontFamily(
        regular = R.font.inter_regular,
        medium = R.font.inter_medium,
        semiBold = R.font.inter_semibold,
        bold = R.font.inter_bold,
    )
}

private val RubikFontFamily: FontFamily by lazy {
    // Baked at boosted weights (500 / 600 / 700 / 800) for crisp legibility on dense keys
    staticFontFamily(
        regular = R.font.rubik_regular,
        medium = R.font.rubik_medium,
        semiBold = R.font.rubik_semibold,
        bold = R.font.rubik_bold,
    )
}

private val GoogleSansFontFamily: FontFamily by lazy {
    // Baked at optical size opsz = 18 (Google Sans Display/Standard)
    staticFontFamily(
        regular = R.font.google_sans_regular,
        medium = R.font.google_sans_medium,
        semiBold = R.font.google_sans_semibold,
        bold = R.font.google_sans_bold,
    )
}

private val GoogleSansTextFontFamily: FontFamily by lazy {
    // Baked at optical size opsz = 17 (Google Sans Text)
    staticFontFamily(
        regular = R.font.google_sans_text_regular,
        medium = R.font.google_sans_text_medium,
        semiBold = R.font.google_sans_text_semibold,
        bold = R.font.google_sans_text_bold,
    )
}

private val GoogleSansFlexRoundedFontFamily: FontFamily by lazy {
    // Baked at maximum roundness axis (ROND = 100, opsz = 18) matching Google Calculator
    staticFontFamily(
        regular = R.font.google_sans_flex_regular,
        medium = R.font.google_sans_flex_medium,
        semiBold = R.font.google_sans_flex_semibold,
        bold = R.font.google_sans_flex_bold,
    )
}

val ComputerModernFontFamily: FontFamily by lazy {
    // Authentic LaTeX New Computer Modern Book (heavier screen-optimized Book + Bold weights)
    FontFamily(
        Font(resId = R.font.newcm_book, weight = FontWeight.Normal, style = FontStyle.Normal),
        Font(resId = R.font.newcm_book, weight = FontWeight.Medium, style = FontStyle.Normal),
        Font(resId = R.font.newcm_bold, weight = FontWeight.SemiBold, style = FontStyle.Normal),
        Font(resId = R.font.newcm_bold, weight = FontWeight.Bold, style = FontStyle.Normal),
        Font(resId = R.font.newcm_book_italic, weight = FontWeight.Normal, style = FontStyle.Italic),
        Font(resId = R.font.newcm_book_italic, weight = FontWeight.Medium, style = FontStyle.Italic),
        Font(resId = R.font.newcm_bold_italic, weight = FontWeight.SemiBold, style = FontStyle.Italic),
        Font(resId = R.font.newcm_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic),
    )
}

fun resolveAppFontFamily(
    appFont: AppFontFamily,
    customFontPath: String? = null,
): FontFamily = when (appFont) {
    AppFontFamily.INTER -> InterFontFamily
    AppFontFamily.RUBIK -> RubikFontFamily
    AppFontFamily.GOOGLE_SANS -> GoogleSansFontFamily
    AppFontFamily.GOOGLE_SANS_TEXT -> GoogleSansTextFontFamily
    AppFontFamily.GOOGLE_SANS_FLEX -> GoogleSansFlexRoundedFontFamily
    AppFontFamily.COMPUTER_MODERN -> ComputerModernFontFamily
    AppFontFamily.DEVICE_DEFAULT -> FontFamily.Default
    AppFontFamily.CUSTOM -> CustomFontManager.resolveCustomFontFamily(customFontPath) ?: FontFamily.Default
}

private fun TextStyle.withAppFontAndTabularNumerals(fontFamily: FontFamily): TextStyle =
    copy(
        fontFamily = fontFamily,
        fontFeatureSettings = TABULAR_NUMERALS_FEATURE,
    )

private val BaseTypography = Typography()

fun geekulatorTypography(
    appFont: AppFontFamily = AppFontFamily.INTER,
    customFontPath: String? = null,
): Typography {
    val family = resolveAppFontFamily(appFont, customFontPath)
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
