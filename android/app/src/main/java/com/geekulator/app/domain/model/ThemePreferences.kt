package com.geekulator.app.domain.model

enum class ThemePaletteMode {
    DYNAMIC,
    CLASSIC_BLUE,
    APERTURE_PURPLE,
    EMERALD,
    CINEMA_RED,
    SUNSET_ORANGE,
    OCEAN_TEAL,
    NEON_PINK,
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
    val cornerRoundness: Float = 0.56f,
    val motionBounceMode: MotionBounceMode = MotionBounceMode.EXPRESSIVE,
    val showKeyBorders: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val languageMode: AppLanguageMode = AppLanguageMode.SYSTEM,
    val numberFormatStyle: NumberFormatStyle = NumberFormatStyle.DOT_DECIMAL,
    val multiplicationSignStyle: MultiplicationSignStyle = MultiplicationSignStyle.CROSS,
    val percentageMode: PercentageMode = PercentageMode.RELATIVE,
)
