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
    CUSTOM,
}

enum class PaletteStyle {
    TONAL_SPOT,
    VIBRANT,
    EXPRESSIVE,
    MONOCHROME,
}

enum class KeyColorLayout {
    MINIMAL,
    BALANCED,
    VIBRANT,
}

enum class HapticStyle {
    SOFT,
    CRISP,
    TACTILE,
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

data class DisplayPrecisionConfig(
    val isAuto: Boolean = true,
    val digits: Int = DEFAULT_MANUAL_DIGITS,
) {
    val effectiveDigits: Int
        get() = if (isAuto) AUTO_DIGITS else digits.coerceIn(MIN_DIGITS, MAX_DIGITS)

    fun toStorageString(): String =
        if (isAuto) "AUTO:${digits.coerceIn(MIN_DIGITS, MAX_DIGITS)}"
        else "MANUAL:${digits.coerceIn(MIN_DIGITS, MAX_DIGITS)}"

    companion object {
        const val MIN_DIGITS = 1
        const val MAX_DIGITS = 12
        const val DEFAULT_MANUAL_DIGITS = 6
        const val AUTO_DIGITS = 24
        val AUTO = DisplayPrecisionConfig(isAuto = true, digits = DEFAULT_MANUAL_DIGITS)

        fun fromStorageString(raw: String?): DisplayPrecisionConfig {
            if (raw.isNullOrBlank()) return AUTO
            if (raw.startsWith("AUTO:")) {
                val parsed = raw.removePrefix("AUTO:").toIntOrNull()?.coerceIn(MIN_DIGITS, MAX_DIGITS)
                    ?: DEFAULT_MANUAL_DIGITS
                return DisplayPrecisionConfig(isAuto = true, digits = parsed)
            }
            if (raw.startsWith("MANUAL:")) {
                val parsed = raw.removePrefix("MANUAL:").toIntOrNull()?.coerceIn(MIN_DIGITS, MAX_DIGITS)
                    ?: DEFAULT_MANUAL_DIGITS
                return DisplayPrecisionConfig(isAuto = false, digits = parsed)
            }
            // Legacy preset migration
            return when (raw) {
                "AUTO" -> AUTO
                "DIGITS_4" -> DisplayPrecisionConfig(isAuto = false, digits = 4)
                "DIGITS_6" -> DisplayPrecisionConfig(isAuto = false, digits = 6)
                "DIGITS_8" -> DisplayPrecisionConfig(isAuto = false, digits = 8)
                "DIGITS_12" -> DisplayPrecisionConfig(isAuto = false, digits = 12)
                else -> AUTO
            }
        }
    }
}

enum class AppFontFamily {
    INTER,
    RUBIK,
    GOOGLE_SANS,
    GOOGLE_SANS_TEXT,
    GOOGLE_SANS_FLEX,
    COMPUTER_MODERN,
    DEVICE_DEFAULT,
    CUSTOM,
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
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val customSeedHue: Float = 215f,
    val customSeedChroma: Float = 0.72f,
    val keyColorLayout: KeyColorLayout = KeyColorLayout.BALANCED,
    val appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val surfaceTintStrength: Float = 0.55f,
    val classicDestructiveColors: Boolean = false,
    val cornerRoundness: Float = 0.56f,
    val motionBounceMode: MotionBounceMode = MotionBounceMode.EXPRESSIVE,
    val showKeyBorders: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hapticStyle: HapticStyle = HapticStyle.CRISP,
    val neighborRippleEnabled: Boolean = true,
    val showUndoRedoButtons: Boolean = true,
    val showCopyPasteButtons: Boolean = false,
    val showFormulaLatexCopyButton: Boolean = false,
    val prefillGraphExamples: Boolean = true,
    val adaptAppIconToTheme: Boolean = true,
    val manualAppIconAlias: String? = null,
    val developerMenuUnlocked: Boolean = false,
    val showGraphDebugOverlay: Boolean = false,
    val useLatexFontForFormulas: Boolean = false,
    val fontFamily: AppFontFamily = AppFontFamily.INTER,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val languageMode: AppLanguageMode = AppLanguageMode.SYSTEM,
    val numberFormatStyle: NumberFormatStyle = NumberFormatStyle.DOT_DECIMAL,
    val multiplicationSignStyle: MultiplicationSignStyle = MultiplicationSignStyle.CROSS,
    val percentageMode: PercentageMode = PercentageMode.RELATIVE,
    val displayPrecision: DisplayPrecisionConfig = DisplayPrecisionConfig.AUTO,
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
