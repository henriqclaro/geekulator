package com.geekulator.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences

val ClassicBlueLightColorScheme: ColorScheme = lightColorScheme(
    primary = ClassicBlueLightPrimary,
    onPrimary = ClassicBlueLightOnPrimary,
    primaryContainer = ClassicBlueLightPrimaryContainer,
    onPrimaryContainer = ClassicBlueLightOnPrimaryContainer,
    secondary = ClassicBlueLightSecondary,
    onSecondary = ClassicBlueLightOnSecondary,
    secondaryContainer = ClassicBlueLightSecondaryContainer,
    onSecondaryContainer = ClassicBlueLightOnSecondaryContainer,
    tertiary = ClassicBlueLightTertiary,
    onTertiary = ClassicBlueLightOnTertiary,
    tertiaryContainer = ClassicBlueLightTertiaryContainer,
    onTertiaryContainer = ClassicBlueLightOnTertiaryContainer,
    background = ClassicBlueLightSurface,
    onBackground = ClassicBlueLightOnSurface,
    surface = ClassicBlueLightSurface,
    onSurface = ClassicBlueLightOnSurface,
    surfaceVariant = ClassicBlueLightSurfaceVariant,
    onSurfaceVariant = ClassicBlueLightOnSurfaceVariant,
    surfaceContainerLowest = ClassicBlueLightSurfaceContainerLowest,
    surfaceContainerLow = ClassicBlueLightSurfaceContainerLow,
    surfaceContainer = ClassicBlueLightSurfaceContainer,
    surfaceContainerHigh = ClassicBlueLightSurfaceContainerHigh,
    surfaceContainerHighest = ClassicBlueLightSurfaceContainerHighest,
    outline = ClassicBlueLightOutline,
    outlineVariant = ClassicBlueLightOutlineVariant,
    error = ClassicBlueLightError,
    onError = ClassicBlueLightOnError,
    errorContainer = ClassicBlueLightErrorContainer,
    onErrorContainer = ClassicBlueLightOnErrorContainer,
)

val ClassicBlueDarkColorScheme: ColorScheme = darkColorScheme(
    primary = ClassicBlueDarkPrimary,
    onPrimary = ClassicBlueDarkOnPrimary,
    primaryContainer = ClassicBlueDarkPrimaryContainer,
    onPrimaryContainer = ClassicBlueDarkOnPrimaryContainer,
    secondary = ClassicBlueDarkSecondary,
    onSecondary = ClassicBlueDarkOnSecondary,
    secondaryContainer = ClassicBlueDarkSecondaryContainer,
    onSecondaryContainer = ClassicBlueDarkOnSecondaryContainer,
    tertiary = ClassicBlueDarkTertiary,
    onTertiary = ClassicBlueDarkOnTertiary,
    tertiaryContainer = ClassicBlueDarkTertiaryContainer,
    onTertiaryContainer = ClassicBlueDarkOnTertiaryContainer,
    background = ClassicBlueDarkSurface,
    onBackground = ClassicBlueDarkOnSurface,
    surface = ClassicBlueDarkSurface,
    onSurface = ClassicBlueDarkOnSurface,
    surfaceVariant = ClassicBlueDarkSurfaceVariant,
    onSurfaceVariant = ClassicBlueDarkOnSurfaceVariant,
    surfaceContainerLowest = ClassicBlueDarkSurfaceContainerLowest,
    surfaceContainerLow = ClassicBlueDarkSurfaceContainerLow,
    surfaceContainer = ClassicBlueDarkSurfaceContainer,
    surfaceContainerHigh = ClassicBlueDarkSurfaceContainerHigh,
    surfaceContainerHighest = ClassicBlueDarkSurfaceContainerHighest,
    outline = ClassicBlueDarkOutline,
    outlineVariant = ClassicBlueDarkOutlineVariant,
    error = ClassicBlueDarkError,
    onError = ClassicBlueDarkOnError,
    errorContainer = ClassicBlueDarkErrorContainer,
    onErrorContainer = ClassicBlueDarkOnErrorContainer,
)

fun resolveStaticColorScheme(isDarkTheme: Boolean): ColorScheme =
    if (isDarkTheme) ClassicBlueDarkColorScheme else ClassicBlueLightColorScheme

@Composable
fun GeekulatorTheme(
    themePreferences: UserThemePreferences = UserThemePreferences(),
    dynamicColorAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themePreferences.appearanceMode) {
        ThemeAppearanceMode.SYSTEM -> systemDark
        ThemeAppearanceMode.LIGHT -> false
        ThemeAppearanceMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = if (
        themePreferences.paletteMode == ThemePaletteMode.DYNAMIC &&
        dynamicColorAvailable &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        if (useDarkTheme) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        resolveStaticColorScheme(useDarkTheme)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = GeekulatorTypography,
        shapes = GeekulatorShapes,
        content = content,
    )
}
