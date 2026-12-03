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
import com.geekulator.app.domain.model.ThemeContrastLevel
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
    ThemePaletteMode.CARBON_ORANGE -> buildSeededScheme(CarbonOrangeSeeds, isDarkTheme)
    ThemePaletteMode.APERTURE_PURPLE -> buildSeededScheme(AperturePurpleSeeds, isDarkTheme)
    ThemePaletteMode.EMERALD -> buildSeededScheme(EmeraldGreenSeeds, isDarkTheme)
    ThemePaletteMode.CINEMA_RED -> buildSeededScheme(CinemaRedSeeds, isDarkTheme)
    ThemePaletteMode.SUNSET_ORANGE -> buildSeededScheme(SunsetOrangeSeeds, isDarkTheme)
    ThemePaletteMode.OCEAN_TEAL -> buildSeededScheme(OceanTealSeeds, isDarkTheme)
    ThemePaletteMode.NEON_PINK -> buildSeededScheme(NeonPinkSeeds, isDarkTheme)
    ThemePaletteMode.ROYAL_INDIGO -> buildSeededScheme(RoyalIndigoSeeds, isDarkTheme)
    ThemePaletteMode.AMBER_GOLD -> buildSeededScheme(AmberGoldSeeds, isDarkTheme)
    ThemePaletteMode.FOREST_SAGE -> buildSeededScheme(ForestSageSeeds, isDarkTheme)
    ThemePaletteMode.MIDNIGHT_CYAN -> buildSeededScheme(MidnightCyanSeeds, isDarkTheme)
    ThemePaletteMode.GRAPHITE_MONO -> buildSeededScheme(GraphiteMonoSeeds, isDarkTheme)
}

private fun blendColor(base: Color, tint: Color, fraction: Float): Color = Color(
    red = base.red + (tint.red - base.red) * fraction,
    green = base.green + (tint.green - base.green) * fraction,
    blue = base.blue + (tint.blue - base.blue) * fraction,
    alpha = 1f,
)

/**
 * Resolves the container color for Clear (`C`) and Backspace (`⌫`) keys:
 * - Default (`classicRed == false`): harmonizes with the active theme / Material You via `tertiaryContainer`.
 * - Classic (`classicRed == true`): reverts to the classic red-tinted `errorContainer` styling.
 */
fun ColorScheme.destructiveKeyContainer(classicRed: Boolean): Color =
    if (classicRed) {
        lerp(surfaceContainerHighest, errorContainer, 0.42f)
    } else {
        tertiaryContainer
    }

/**
 * Resolves the high-contrast foreground color for Clear (`C`) and Backspace (`⌫`) keys.
 */
fun ColorScheme.destructiveKeyContent(classicRed: Boolean): Color =
    if (classicRed) {
        lerp(onSurface, error, 0.58f)
    } else {
        onTertiaryContainer
    }

/**
 * Applies balanced OLED pitch-black stepping, customizable surface tint strength, and
 * contrast tuning while preserving authentic Material You system colors when `isDynamic == true`.
 */
fun ColorScheme.withAccentTintedSurfaces(
    isDark: Boolean,
    amoledPitchBlack: Boolean = false,
    isDynamic: Boolean = false,
    contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    surfaceTintStrength: Float = 0.55f,
    neutralSurfaceBias: Boolean = false,
): ColorScheme {
    val tintScale = (surfaceTintStrength.coerceIn(0f, 1f) / 0.55f).let { raw ->
        if (neutralSurfaceBias) raw * 0.28f else raw
    }
    val accent = primary

    val surfaced = if (isDark && amoledPitchBlack) {
        // Balanced AMOLED dark hierarchy:
        // - Root background, surface, lowest & low containers are pure #000000 (OLED pixels off)
        // - Digit keys / cards (`surfaceContainer`) use deep obsidian (#0A0B0D) with subtle accent tint
        // - Elevated cards / display / toolbar (`High` & `Highest`) step cleanly (#13151A / #1D2027)
        // - Outlines are crispened so borders stay legible against true black
        val obsidian = Color(0xFF0A0B0D)
        val deepElevated = Color(0xFF13151A)
        val topElevated = Color(0xFF1D2027)
        val amoledTint = if (isDynamic) 0.5f else tintScale
        copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = blendColor(obsidian, accent, (0.032f * amoledTint).coerceIn(0f, 0.12f)),
            surfaceContainerHigh = blendColor(deepElevated, accent, (0.055f * amoledTint).coerceIn(0f, 0.16f)),
            surfaceContainerHighest = blendColor(topElevated, accent, (0.082f * amoledTint).coerceIn(0f, 0.22f)),
            outlineVariant = blendColor(Color(0xFF2D313A), accent, (0.14f * amoledTint).coerceIn(0f, 0.28f)),
            secondaryContainer = blendColor(Color(0xFF17191F), secondaryContainer, 0.62f),
        )
    } else if (isDynamic) {
        this
    } else if (isDark) {
        val rootSurface = blendColor(surface, accent, (0.025f * tintScale).coerceIn(0f, 0.09f))
        copy(
            background = rootSurface,
            surface = rootSurface,
            surfaceContainerLowest = blendColor(surfaceContainerLowest, accent, (0.02f * tintScale).coerceIn(0f, 0.08f)),
            surfaceContainerLow = blendColor(surfaceContainerLow, accent, (0.045f * tintScale).coerceIn(0f, 0.14f)),
            surfaceContainer = blendColor(surfaceContainer, accent, (0.065f * tintScale).coerceIn(0f, 0.18f)),
            surfaceContainerHigh = blendColor(surfaceContainerHigh, accent, (0.085f * tintScale).coerceIn(0f, 0.22f)),
            surfaceContainerHighest = blendColor(surfaceContainerHighest, accent, (0.11f * tintScale).coerceIn(0f, 0.26f)),
        )
    } else {
        copy(
            surfaceContainerLow = blendColor(surfaceContainerLow, accent, (0.025f * tintScale).coerceIn(0f, 0.09f)),
            surfaceContainer = blendColor(surfaceContainer, accent, (0.04f * tintScale).coerceIn(0f, 0.12f)),
            surfaceContainerHigh = blendColor(surfaceContainerHigh, accent, (0.055f * tintScale).coerceIn(0f, 0.16f)),
            surfaceContainerHighest = blendColor(surfaceContainerHighest, accent, (0.075f * tintScale).coerceIn(0f, 0.20f)),
        )
    }

    return when (contrastLevel) {
        ThemeContrastLevel.STANDARD -> surfaced
        ThemeContrastLevel.MEDIUM -> if (isDark) {
            if (amoledPitchBlack) {
                surfaced.copy(
                    onSurface = Color.White,
                    onBackground = Color.White,
                    onSurfaceVariant = blendColor(surfaced.onSurfaceVariant, Color.White, 0.35f),
                    surfaceContainer = blendColor(Color(0xFF101217), accent, (0.05f * tintScale).coerceIn(0f, 0.14f)),
                    surfaceContainerHigh = blendColor(Color(0xFF1A1E26), accent, (0.08f * tintScale).coerceIn(0f, 0.18f)),
                    surfaceContainerHighest = blendColor(Color(0xFF252A36), accent, (0.11f * tintScale).coerceIn(0f, 0.24f)),
                    outline = blendColor(surfaced.outline, Color.White, 0.32f),
                    outlineVariant = blendColor(Color(0xFF4B5160), accent, 0.18f),
                    primary = blendColor(surfaced.primary, Color.White, 0.18f),
                    primaryContainer = blendColor(surfaced.primaryContainer, surfaced.primary, 0.22f),
                    onPrimaryContainer = Color.White,
                )
            } else {
                surfaced.copy(
                    background = blendColor(surfaced.background, Color.Black, 0.28f),
                    surface = blendColor(surfaced.surface, Color.Black, 0.28f),
                    onSurface = Color.White,
                    onBackground = Color.White,
                    onSurfaceVariant = blendColor(surfaced.onSurfaceVariant, Color.White, 0.35f),
                    surfaceContainer = blendColor(surfaced.surfaceContainer, Color.White, 0.04f),
                    surfaceContainerHigh = blendColor(surfaced.surfaceContainerHigh, Color.White, 0.06f),
                    surfaceContainerHighest = blendColor(surfaced.surfaceContainerHighest, Color.White, 0.08f),
                    outline = blendColor(surfaced.outline, Color.White, 0.32f),
                    outlineVariant = blendColor(surfaced.outlineVariant, Color.White, 0.26f),
                    primary = blendColor(surfaced.primary, Color.White, 0.18f),
                    primaryContainer = blendColor(surfaced.primaryContainer, surfaced.primary, 0.20f),
                    onPrimaryContainer = Color.White,
                )
            }
        } else {
            surfaced.copy(
                onSurface = blendColor(surfaced.onSurface, Color.Black, 0.45f),
                onSurfaceVariant = blendColor(surfaced.onSurfaceVariant, Color.Black, 0.35f),
                outline = blendColor(surfaced.outline, Color.Black, 0.30f),
                outlineVariant = blendColor(surfaced.outlineVariant, Color.Black, 0.26f),
                primary = blendColor(surfaced.primary, Color.Black, 0.16f),
                primaryContainer = blendColor(surfaced.primaryContainer, surfaced.primary, 0.14f),
            )
        }
        ThemeContrastLevel.HIGH -> if (isDark) {
            if (amoledPitchBlack) {
                surfaced.copy(
                    onSurface = Color.White,
                    onBackground = Color.White,
                    onSurfaceVariant = blendColor(surfaced.onSurfaceVariant, Color.White, 0.72f),
                    surfaceContainer = blendColor(Color(0xFF161920), accent, (0.07f * tintScale).coerceIn(0f, 0.18f)),
                    surfaceContainerHigh = blendColor(Color(0xFF232833), accent, (0.11f * tintScale).coerceIn(0f, 0.24f)),
                    surfaceContainerHighest = blendColor(Color(0xFF303746), accent, (0.15f * tintScale).coerceIn(0f, 0.30f)),
                    outline = Color.White,
                    outlineVariant = blendColor(Color(0xFF7B8396), accent, 0.22f),
                    primary = blendColor(surfaced.primary, Color.White, 0.36f),
                    onPrimary = Color.Black,
                    primaryContainer = blendColor(surfaced.primaryContainer, surfaced.primary, 0.40f),
                    onPrimaryContainer = Color.White,
                    secondaryContainer = blendColor(Color(0xFF282D38), surfaced.secondaryContainer, 0.55f),
                    onSecondaryContainer = Color.White,
                )
            } else {
                surfaced.copy(
                    background = blendColor(surfaced.background, Color.Black, 0.55f),
                    surface = blendColor(surfaced.surface, Color.Black, 0.55f),
                    surfaceContainerLowest = blendColor(surfaced.surfaceContainerLowest, Color.Black, 0.65f),
                    surfaceContainerLow = blendColor(surfaced.surfaceContainerLow, Color.Black, 0.30f),
                    surfaceContainer = blendColor(surfaced.surfaceContainer, Color.White, 0.08f),
                    surfaceContainerHigh = blendColor(surfaced.surfaceContainerHigh, Color.White, 0.12f),
                    surfaceContainerHighest = blendColor(surfaced.surfaceContainerHighest, Color.White, 0.16f),
                    onSurface = Color.White,
                    onBackground = Color.White,
                    onSurfaceVariant = blendColor(surfaced.onSurfaceVariant, Color.White, 0.70f),
                    outline = Color.White,
                    outlineVariant = blendColor(surfaced.outlineVariant, Color.White, 0.52f),
                    primary = blendColor(surfaced.primary, Color.White, 0.36f),
                    onPrimary = Color.Black,
                    primaryContainer = blendColor(surfaced.primaryContainer, surfaced.primary, 0.38f),
                    onPrimaryContainer = Color.White,
                    onSecondaryContainer = Color.White,
                )
            }
        } else {
            surfaced.copy(
                background = Color.White,
                surface = Color.White,
                onSurface = Color.Black,
                onBackground = Color.Black,
                onSurfaceVariant = blendColor(surfaced.onSurfaceVariant, Color.Black, 0.68f),
                outline = Color.Black,
                outlineVariant = blendColor(surfaced.outlineVariant, Color.Black, 0.52f),
                primary = blendColor(surfaced.primary, Color.Black, 0.32f),
                onPrimary = Color.White,
                primaryContainer = blendColor(surfaced.primaryContainer, surfaced.primary, 0.28f),
                onPrimaryContainer = Color.Black,
                onSecondaryContainer = Color.Black,
            )
        }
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
    val contrastLevel: ThemeContrastLevel,
    val surfaceTintStrength: Float,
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
        themePreferences.contrastLevel,
        themePreferences.surfaceTintStrength,
        useDynamic,
    ) {
        ThemeVisualKey(
            paletteMode = themePreferences.paletteMode,
            useDarkTheme = useDarkTheme,
            amoledBlack = themePreferences.amoledBlack,
            contrastLevel = themePreferences.contrastLevel,
            surfaceTintStrength = themePreferences.surfaceTintStrength,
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
        val isNeutralGrayTheme = visualKey.paletteMode == ThemePaletteMode.CARBON_ORANGE ||
            visualKey.paletteMode == ThemePaletteMode.GRAPHITE_MONO
        base.withAccentTintedSurfaces(
            isDark = visualKey.useDarkTheme,
            amoledPitchBlack = visualKey.amoledBlack,
            isDynamic = visualKey.useDynamic,
            contrastLevel = visualKey.contrastLevel,
            surfaceTintStrength = visualKey.surfaceTintStrength,
            neutralSurfaceBias = isNeutralGrayTheme,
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
    val typography = remember(themePreferences.fontFamily) {
        geekulatorTypography(themePreferences.fontFamily)
    }

    CompositionLocalProvider(LocalUserThemePreferences provides themePreferences) {
        MaterialExpressiveTheme(
            colorScheme = displayedScheme,
            motionScheme = motionScheme,
            typography = typography,
            shapes = GeekulatorShapes,
            content = content,
        )
    }
}
