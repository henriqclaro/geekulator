package com.geekulator.app.domain.model

import com.geekulator.app.ui.features.calculator.KeypadContext

enum class ThemePaletteMode {
    DYNAMIC,
    CLASSIC_BLUE,
    CARBON_ORANGE,
    APERTURE_PURPLE,
    EMERALD,
    CINEMA_RED,
    SUNSET_ORANGE,
    OCEAN_TEAL,
    NEON_PINK,
    ROYAL_INDIGO,
    AMBER_GOLD,
    FOREST_SAGE,
    MIDNIGHT_CYAN,
    GRAPHITE_MONO,
}

enum class ThemeContrastLevel {
    STANDARD,
    MEDIUM,
    HIGH,
}

enum class ThemeAppearanceMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AppLanguageMode(val localeTag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    PORTUGUESE_BR("pt-BR"),
    SPANISH("es"),
    FRENCH("fr"),
    GERMAN("de"),
}

enum class NumberFormatStyle {
    DOT_DECIMAL,
    COMMA_DECIMAL,
}

enum class MultiplicationSignStyle {
    CROSS,
    ASTERISK,
}

enum class PercentageMode {
    RELATIVE,
    LITERAL,
}

enum class DisplayPrecisionPreset(val digits: Int) {
    AUTO(24),
    DIGITS_4(4),
    DIGITS_6(6),
    DIGITS_8(8),
    DIGITS_12(12),
}

enum class AppFontFamily {
    INTER,
    RUBIK,
    GOOGLE_SANS,
    GOOGLE_SANS_TEXT,
    GOOGLE_SANS_FLEX,
    DEVICE_DEFAULT,
}

enum class MotionBounceMode(
    val pressedScale: Float,
    val dampingRatio: Float,
    val stiffness: Float,
) {
    SUBTLE(pressedScale = 0.96f, dampingRatio = 0.84f, stiffness = 500f),
    EXPRESSIVE(pressedScale = 0.92f, dampingRatio = 0.64f, stiffness = 430f),
    BOUNCY(pressedScale = 0.87f, dampingRatio = 0.45f, stiffness = 360f),
}

enum class AngleUnit {
    RAD,
    DEG,
    GRAD,
    ;

    fun next(): AngleUnit = when (this) {
        RAD -> DEG
        DEG -> GRAD
        GRAD -> RAD
    }
}

data class UserThemePreferences(
    val paletteMode: ThemePaletteMode = ThemePaletteMode.DYNAMIC,
    val appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val surfaceTintStrength: Float = 0.55f,
    val classicDestructiveColors: Boolean = false,
    val cornerRoundness: Float = 0.56f,
    val motionBounceMode: MotionBounceMode = MotionBounceMode.EXPRESSIVE,
    val showKeyBorders: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showUndoRedoButtons: Boolean = true,
    val showCopyPasteButtons: Boolean = false,
    val showFormulaLatexCopyButton: Boolean = false,
    val fontFamily: AppFontFamily = AppFontFamily.INTER,
    val languageMode: AppLanguageMode = AppLanguageMode.SYSTEM,
    val numberFormatStyle: NumberFormatStyle = NumberFormatStyle.DOT_DECIMAL,
    val multiplicationSignStyle: MultiplicationSignStyle = MultiplicationSignStyle.CROSS,
    val percentageMode: PercentageMode = PercentageMode.RELATIVE,
    val displayPrecision: DisplayPrecisionPreset = DisplayPrecisionPreset.AUTO,
    val keepScreenOn: Boolean = false,
    val favoriteFormulaIds: Set<String> = emptySet(),
    val recentFormulaIds: List<String> = emptyList(),
    val tabOrder: List<CalculatorFeature> = CalculatorFeature.entries,
    val disabledTabs: Set<CalculatorFeature> = emptySet(),
    val keypadModeOrder: List<KeypadContext> = KeypadContext.entries,
    val disabledKeypadModes: Set<KeypadContext> = emptySet(),
) {
    fun orderedAllFeatures(
        allPlugins: List<CalculatorFeaturePlugin>,
    ): List<CalculatorFeaturePlugin> {
        val byFeature = allPlugins.associateBy { it.feature }
        return (tabOrder + allPlugins.map { it.feature })
            .distinct()
            .mapNotNull { byFeature[it] }
    }

    fun orderedEnabledFeatures(
        allPlugins: List<CalculatorFeaturePlugin>,
    ): List<CalculatorFeaturePlugin> {
        val enabled = orderedAllFeatures(allPlugins).filter {
            it.feature == CalculatorFeature.EXPRESSION || it.feature !in disabledTabs
        }
        return enabled.ifEmpty {
            allPlugins.filter { it.feature == CalculatorFeature.EXPRESSION }
        }
    }

    fun orderedAllKeypadContexts(): List<KeypadContext> =
        (keypadModeOrder + KeypadContext.entries).distinct()

    fun orderedEnabledKeypadContexts(): List<KeypadContext> {
        val enabled = orderedAllKeypadContexts().filter { it !in disabledKeypadModes }
        return enabled.ifEmpty { listOf(KeypadContext.SCIENTIFIC) }
    }
}
