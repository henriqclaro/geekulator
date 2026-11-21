package com.geekulator.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences

val LocalUserThemePreferences = staticCompositionLocalOf { UserThemePreferences() }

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

private fun buildSeededScheme(seeds: ExpressiveSeedColors, isDark: Boolean): ColorScheme =
    if (isDark) {
        ClassicBlueDarkColorScheme.copy(
            primary = seeds.darkPrimary,
            onPrimary = seeds.darkOnPrimary,
            primaryContainer = seeds.darkPrimaryContainer,
            onPrimaryContainer = seeds.darkOnPrimaryContainer,
            secondary = seeds.darkSecondary,
            secondaryContainer = seeds.darkSecondaryContainer,
            onSecondaryContainer = seeds.darkOnSecondaryContainer,
            tertiary = seeds.darkTertiary,
            tertiaryContainer = seeds.darkTertiaryContainer,
            onTertiaryContainer = seeds.darkOnTertiaryContainer,
        )
    } else {
        ClassicBlueLightColorScheme.copy(
            primary = seeds.lightPrimary,
            onPrimary = seeds.lightOnPrimary,
            primaryContainer = seeds.lightPrimaryContainer,
            onPrimaryContainer = seeds.lightOnPrimaryContainer,
            secondary = seeds.lightSecondary,
            secondaryContainer = seeds.lightSecondaryContainer,
            onSecondaryContainer = seeds.lightOnSecondaryContainer,
            tertiary = seeds.lightTertiary,
            tertiaryContainer = seeds.lightTertiaryContainer,
            onTertiaryContainer = seeds.lightOnTertiaryContainer,
        )
    }

fun resolvePaletteColorScheme(
    paletteMode: ThemePaletteMode,
    isDarkTheme: Boolean,
): ColorScheme = when (paletteMode) {
    ThemePaletteMode.DYNAMIC,
    ThemePaletteMode.CLASSIC_BLUE,
    -> resolveStaticColorScheme(isDarkTheme)
    ThemePaletteMode.APERTURE_PURPLE -> buildSeededScheme(AperturePurpleSeeds, isDarkTheme)
    ThemePaletteMode.EMERALD -> buildSeededScheme(EmeraldGreenSeeds, isDarkTheme)
    ThemePaletteMode.CINEMA_RED -> buildSeededScheme(CinemaRedSeeds, isDarkTheme)
    ThemePaletteMode.SUNSET_ORANGE -> buildSeededScheme(SunsetOrangeSeeds, isDarkTheme)
    ThemePaletteMode.OCEAN_TEAL -> buildSeededScheme(OceanTealSeeds, isDarkTheme)
    ThemePaletteMode.NEON_PINK -> buildSeededScheme(NeonPinkSeeds, isDarkTheme)
}

private fun blendColor(base: Color, tint: Color, fraction: Float): Color = Color(
    red = base.red + (tint.red - base.red) * fraction,
    green = base.green + (tint.green - base.green) * fraction,
    blue = base.blue + (tint.blue - base.blue) * fraction,
    alpha = 1f,
)

private fun Color.chromaSpread(): Float {
    val maxChannel = maxOf(red, green, blue)
    val minChannel = minOf(red, green, blue)
    return maxChannel - minChannel
}

private fun Color.averageLuminance(): Float = (red + green + blue) / 3f

/**
 * Protects Material You dynamic schemes from monochrome/neutral wallpapers (which otherwise turn
 * the entire calculator gray-and-white and make `tertiaryContainer` glare at tone 70),
 * and tints neutral surface containers with the active primary accent.
 */
fun ColorScheme.withAccentTintedSurfaces(
    isDark: Boolean,
    amoledPitchBlack: Boolean = false,
): ColorScheme {
    // If dynamic wallpaper scheme is monochrome (chroma < 0.06f), infuse Classic Cobalt Blue accents
    val fallback = resolveStaticColorScheme(isDark)
    val chromaAdjusted = if (primary.chromaSpread() < 0.06f) {
        copy(
            primary = fallback.primary,
            onPrimary = fallback.onPrimary,
            primaryContainer = fallback.primaryContainer,
            onPrimaryContainer = fallback.onPrimaryContainer,
            secondary = fallback.secondary,
            secondaryContainer = fallback.secondaryContainer,
            onSecondaryContainer = fallback.onSecondaryContainer,
            tertiary = fallback.tertiary,
            tertiaryContainer = fallback.tertiaryContainer,
            onTertiaryContainer = fallback.onTertiaryContainer,
        )
    } else {
        this
    }

    val accent = chromaAdjusted.primary
    return if (isDark) {
        val rootSurface = if (amoledPitchBlack) {
            Color.Black
        } else {
            blendColor(chromaAdjusted.surface, accent, 0.025f)
        }
        val highSurface = blendColor(chromaAdjusted.surfaceContainerHigh, accent, 0.085f)
        val highestSurface = blendColor(chromaAdjusted.surfaceContainerHighest, accent, 0.12f)

        // Prevent glaring bright-gray utility/operator containers in dark mode
        val balancedSecondaryContainer = if (chromaAdjusted.secondaryContainer.averageLuminance() > 0.42f) {
            blendColor(highestSurface, accent, 0.24f)
        } else {
            blendColor(chromaAdjusted.secondaryContainer, accent, 0.14f)
        }
        val balancedTertiaryContainer = if (chromaAdjusted.tertiaryContainer.averageLuminance() > 0.42f) {
            blendColor(highestSurface, chromaAdjusted.tertiary, 0.28f)
        } else {
            blendColor(chromaAdjusted.tertiaryContainer, accent, 0.10f)
        }

        chromaAdjusted.copy(
            background = rootSurface,
            surface = rootSurface,
            secondaryContainer = balancedSecondaryContainer,
            onSecondaryContainer = ClassicBlueDarkOnSecondaryContainer,
            tertiaryContainer = balancedTertiaryContainer,
            onTertiaryContainer = ClassicBlueDarkOnTertiaryContainer,
            surfaceContainerLowest = if (amoledPitchBlack) {
                Color.Black
            } else {
                blendColor(chromaAdjusted.surfaceContainerLowest, accent, 0.02f)
            },
            surfaceContainerLow = blendColor(chromaAdjusted.surfaceContainerLow, accent, 0.045f),
            surfaceContainer = blendColor(chromaAdjusted.surfaceContainer, accent, 0.065f),
            surfaceContainerHigh = highSurface,
            surfaceContainerHighest = highestSurface,
        )
    } else {
        chromaAdjusted.copy(
            surfaceContainerLow = blendColor(chromaAdjusted.surfaceContainerLow, accent, 0.025f),
            surfaceContainer = blendColor(chromaAdjusted.surfaceContainer, accent, 0.04f),
            surfaceContainerHigh = blendColor(chromaAdjusted.surfaceContainerHigh, accent, 0.055f),
            surfaceContainerHighest = blendColor(chromaAdjusted.surfaceContainerHighest, accent, 0.075f),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val baseColorScheme = if (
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
        resolvePaletteColorScheme(themePreferences.paletteMode, useDarkTheme)
    }

    val targetScheme = remember(baseColorScheme, useDarkTheme, themePreferences.amoledBlack) {
        baseColorScheme.withAccentTintedSurfaces(
            isDark = useDarkTheme,
            amoledPitchBlack = themePreferences.amoledBlack,
        )
    }

    val motionScheme = remember { MotionScheme.expressive() }
    val colorSpec = remember(motionScheme) { motionScheme.fastEffectsSpec<Color>() }

    @Composable
    fun Color.anim(label: String): Color =
        animateColorAsState(targetValue = this, animationSpec = colorSpec, label = label).value

    val animatedColorScheme = targetScheme.copy(
        primary = targetScheme.primary.anim("primary"),
        primaryContainer = targetScheme.primaryContainer.anim("primaryContainer"),
        secondaryContainer = targetScheme.secondaryContainer.anim("secondaryContainer"),
        tertiaryContainer = targetScheme.tertiaryContainer.anim("tertiaryContainer"),
        background = targetScheme.background.anim("background"),
        surface = targetScheme.surface.anim("surface"),
        surfaceContainerLow = targetScheme.surfaceContainerLow.anim("surfaceContainerLow"),
        surfaceContainer = targetScheme.surfaceContainer.anim("surfaceContainer"),
        surfaceContainerHigh = targetScheme.surfaceContainerHigh.anim("surfaceContainerHigh"),
        surfaceContainerHighest = targetScheme.surfaceContainerHighest.anim("surfaceContainerHighest"),
    )

    CompositionLocalProvider(LocalUserThemePreferences provides themePreferences) {
        MaterialExpressiveTheme(
            colorScheme = animatedColorScheme,
            motionScheme = motionScheme,
            typography = GeekulatorTypography,
            shapes = GeekulatorShapes,
            content = content,
        )
    }
}
