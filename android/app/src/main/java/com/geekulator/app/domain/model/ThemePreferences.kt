package com.geekulator.app.domain.model

enum class ThemePaletteMode {
    DYNAMIC,
    CLASSIC_BLUE,
}

enum class ThemeAppearanceMode {
    SYSTEM,
    LIGHT,
    DARK,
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
)
