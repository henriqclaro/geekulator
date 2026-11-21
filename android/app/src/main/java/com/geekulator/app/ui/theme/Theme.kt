package com.geekulator.app.ui.theme

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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

/**
 * Tints neutral surface containers with the active primary accent for static palettes,
 * while preserving authentic system Material You dynamic color schemes when `isDynamic == true`.
 */
fun ColorScheme.withAccentTintedSurfaces(
    isDark: Boolean,
    amoledPitchBlack: Boolean = false,
    isDynamic: Boolean = false,
): ColorScheme {
    if (isDynamic) {
        return if (isDark && amoledPitchBlack) {
            copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
            )
        } else {
            this
        }
    }

    val accent = primary
    return if (isDark) {
        val rootSurface = if (amoledPitchBlack) {
            Color.Black
        } else {
            blendColor(surface, accent, 0.025f)
        }
        copy(
            background = rootSurface,
            surface = rootSurface,
            surfaceContainerLowest = if (amoledPitchBlack) {
                Color.Black
            } else {
                blendColor(surfaceContainerLowest, accent, 0.02f)
            },
            surfaceContainerLow = blendColor(surfaceContainerLow, accent, 0.045f),
            surfaceContainer = blendColor(surfaceContainer, accent, 0.065f),
            surfaceContainerHigh = blendColor(surfaceContainerHigh, accent, 0.085f),
            surfaceContainerHighest = blendColor(surfaceContainerHighest, accent, 0.11f),
        )
    } else {
        copy(
            surfaceContainerLow = blendColor(surfaceContainerLow, accent, 0.025f),
            surfaceContainer = blendColor(surfaceContainer, accent, 0.04f),
            surfaceContainerHigh = blendColor(surfaceContainerHigh, accent, 0.055f),
            surfaceContainerHighest = blendColor(surfaceContainerHighest, accent, 0.075f),
        )
    }
}

private fun lerpColorScheme(start: ColorScheme, end: ColorScheme, fraction: Float): ColorScheme {
    val t = fraction.coerceIn(0f, 1f)
    if (t >= 0.999f) return end
    if (t <= 0.001f) return start
    return end.copy(
        primary = lerp(start.primary, end.primary, t),
        onPrimary = lerp(start.onPrimary, end.onPrimary, t),
        primaryContainer = lerp(start.primaryContainer, end.primaryContainer, t),
        onPrimaryContainer = lerp(start.onPrimaryContainer, end.onPrimaryContainer, t),
        secondary = lerp(start.secondary, end.secondary, t),
        onSecondary = lerp(start.onSecondary, end.onSecondary, t),
        secondaryContainer = lerp(start.secondaryContainer, end.secondaryContainer, t),
        onSecondaryContainer = lerp(start.onSecondaryContainer, end.onSecondaryContainer, t),
        tertiary = lerp(start.tertiary, end.tertiary, t),
        onTertiary = lerp(start.onTertiary, end.onTertiary, t),
        tertiaryContainer = lerp(start.tertiaryContainer, end.tertiaryContainer, t),
        onTertiaryContainer = lerp(start.onTertiaryContainer, end.onTertiaryContainer, t),
        background = lerp(start.background, end.background, t),
        onBackground = lerp(start.onBackground, end.onBackground, t),
        surface = lerp(start.surface, end.surface, t),
        onSurface = lerp(start.onSurface, end.onSurface, t),
        surfaceVariant = lerp(start.surfaceVariant, end.surfaceVariant, t),
        onSurfaceVariant = lerp(start.onSurfaceVariant, end.onSurfaceVariant, t),
        surfaceContainerLowest = lerp(start.surfaceContainerLowest, end.surfaceContainerLowest, t),
        surfaceContainerLow = lerp(start.surfaceContainerLow, end.surfaceContainerLow, t),
        surfaceContainer = lerp(start.surfaceContainer, end.surfaceContainer, t),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, end.surfaceContainerHigh, t),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, end.surfaceContainerHighest, t),
        outline = lerp(start.outline, end.outline, t),
        outlineVariant = lerp(start.outlineVariant, end.outlineVariant, t),
    )
}

private data class ThemeVisualKey(
    val paletteMode: ThemePaletteMode,
    val useDarkTheme: Boolean,
    val amoledBlack: Boolean,
    val useDynamic: Boolean,
)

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
    val useDynamic = themePreferences.paletteMode == ThemePaletteMode.DYNAMIC &&
        dynamicColorAvailable &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    // Keyed strictly on structural data class ThemeVisualKey (because androidx.compose.material3.ColorScheme
    // does not implement equals/hashCode). This guarantees targetScheme is only recomputed when
    // the palette or appearance actually changes, never mid-animation.
    val visualKey = remember(
        themePreferences.paletteMode,
        useDarkTheme,
        themePreferences.amoledBlack,
        useDynamic,
    ) {
        ThemeVisualKey(
            paletteMode = themePreferences.paletteMode,
            useDarkTheme = useDarkTheme,
            amoledBlack = themePreferences.amoledBlack,
            useDynamic = useDynamic,
        )
    }

    val targetScheme = remember(visualKey, context) {
        val base = if (visualKey.useDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (visualKey.useDarkTheme) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
        } else {
            resolvePaletteColorScheme(visualKey.paletteMode, visualKey.useDarkTheme)
        }
        base.withAccentTintedSurfaces(
            isDark = visualKey.useDarkTheme,
            amoledPitchBlack = visualKey.amoledBlack,
            isDynamic = visualKey.useDynamic,
        )
    }

    var displayedScheme by remember { mutableStateOf(targetScheme) }

    LaunchedEffect(visualKey) {
        val startScheme = displayedScheme
        if (startScheme === targetScheme) return@LaunchedEffect
        val anim = Animatable(0f)
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 220, easing = AlphaEasing),
        ) {
            displayedScheme = lerpColorScheme(startScheme, targetScheme, value)
        }
        displayedScheme = targetScheme
    }

    val motionScheme = remember { MotionScheme.expressive() }

    CompositionLocalProvider(LocalUserThemePreferences provides themePreferences) {
        MaterialExpressiveTheme(
            colorScheme = displayedScheme,
            motionScheme = motionScheme,
            typography = GeekulatorTypography,
            shapes = GeekulatorShapes,
            content = content,
        )
    }
}
