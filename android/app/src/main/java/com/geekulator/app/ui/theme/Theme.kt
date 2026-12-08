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
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemeContrastLevel
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
    customSeedHue: Float = 215f,
    customSeedChroma: Float = 0.72f,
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
    ThemePaletteMode.CUSTOM -> buildCustomSeedColorScheme(customSeedHue, customSeedChroma, isDarkTheme)
}

fun buildCustomSeedColorScheme(
    hue: Float,
    chroma: Float,
    isDark: Boolean,
): ColorScheme {
    val h = ((hue % 360f) + 360f) % 360f
    val s = chroma.coerceIn(0.25f, 1.0f)
    val secHue = (h + 24f) % 360f
    val terHue = (h + 68f) % 360f
    return if (isDark) {
        ClassicBlueDarkColorScheme.copy(
            primary = Color.hsl(h, (s * 0.92f).coerceIn(0.25f, 0.96f), 0.76f),
            onPrimary = Color.hsl(h, (s * 0.75f).coerceIn(0.20f, 0.85f), 0.14f),
            primaryContainer = Color.hsl(h, (s * 0.72f).coerceIn(0.22f, 0.80f), 0.28f),
            onPrimaryContainer = Color.hsl(h, (s * 0.90f).coerceIn(0.25f, 0.96f), 0.92f),
            secondary = Color.hsl(secHue, (s * 0.48f).coerceIn(0.14f, 0.58f), 0.78f),
            secondaryContainer = Color.hsl(secHue, (s * 0.36f).coerceIn(0.12f, 0.48f), 0.27f),
            onSecondaryContainer = Color.hsl(secHue, (s * 0.55f).coerceIn(0.16f, 0.70f), 0.90f),
            tertiary = Color.hsl(terHue, (s * 0.62f).coerceIn(0.20f, 0.76f), 0.78f),
            tertiaryContainer = Color.hsl(terHue, (s * 0.48f).coerceIn(0.16f, 0.60f), 0.28f),
            onTertiaryContainer = Color.hsl(terHue, (s * 0.70f).coerceIn(0.22f, 0.84f), 0.92f),
        )
    } else {
        ClassicBlueLightColorScheme.copy(
            primary = Color.hsl(h, (s * 0.88f).coerceIn(0.25f, 0.92f), 0.40f),
            onPrimary = Color.White,
            primaryContainer = Color.hsl(h, (s * 0.86f).coerceIn(0.24f, 0.94f), 0.90f),
            onPrimaryContainer = Color.hsl(h, (s * 0.82f).coerceIn(0.24f, 0.90f), 0.16f),
            secondary = Color.hsl(secHue, (s * 0.44f).coerceIn(0.14f, 0.54f), 0.40f),
            secondaryContainer = Color.hsl(secHue, (s * 0.50f).coerceIn(0.16f, 0.62f), 0.90f),
            onSecondaryContainer = Color.hsl(secHue, (s * 0.55f).coerceIn(0.18f, 0.68f), 0.18f),
            tertiary = Color.hsl(terHue, (s * 0.58f).coerceIn(0.18f, 0.72f), 0.42f),
            tertiaryContainer = Color.hsl(terHue, (s * 0.64f).coerceIn(0.20f, 0.78f), 0.90f),
            onTertiaryContainer = Color.hsl(terHue, (s * 0.68f).coerceIn(0.22f, 0.80f), 0.16f),
        )
    }
}

private fun Color.toHsl(): Triple<Float, Float, Float> {
    val maxC = max(red, max(green, blue))
    val minC = min(red, min(green, blue))
    val delta = maxC - minC
    val l = (maxC + minC) / 2f
    val s = if (delta < 0.0001f) 0f else delta / (1f - abs(2f * l - 1f))
    val h = when {
        delta < 0.0001f -> 0f
        maxC == red -> 60f * (((green - blue) / delta) % 6f)
        maxC == green -> 60f * (((blue - red) / delta) + 2f)
        else -> 60f * (((red - green) / delta) + 4f)
    }
    return Triple((h + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

private fun ColorScheme.applyPaletteStyle(
    style: PaletteStyle,
    isDark: Boolean,
): ColorScheme = when (style) {
    PaletteStyle.TONAL_SPOT -> this
    PaletteStyle.VIBRANT -> {
        val (ph, ps, pl) = primary.toHsl()
        val (sh, ss, sl) = secondaryContainer.toHsl()
        val (th, ts, tl) = tertiaryContainer.toHsl()
        copy(
            primary = Color.hsl(ph, (ps * 1.24f).coerceIn(0f, 0.98f), pl),
            primaryContainer = Color.hsl(
                ph,
                (ps * 1.18f).coerceIn(0f, 0.95f),
                if (isDark) 0.30f else 0.88f,
            ),
            secondaryContainer = Color.hsl(
                sh,
                (ss * 1.35f).coerceIn(0.18f, 0.72f),
                sl,
            ),
            tertiaryContainer = Color.hsl(
                th,
                (ts * 1.35f).coerceIn(0.22f, 0.78f),
                tl,
            ),
        )
    }
    PaletteStyle.EXPRESSIVE -> {
        val (ph, ps, _) = primary.toHsl()
        val expressiveChroma = ps.coerceIn(0.45f, 0.92f)
        val secHue = (ph + 48f) % 360f
        val terHue = (ph + 150f) % 360f
        if (isDark) {
            copy(
                secondary = Color.hsl(secHue, (expressiveChroma * 0.82f).coerceIn(0.35f, 0.88f), 0.78f),
                secondaryContainer = Color.hsl(secHue, (expressiveChroma * 0.65f).coerceIn(0.28f, 0.74f), 0.28f),
                onSecondaryContainer = Color.hsl(secHue, 0.85f, 0.92f),
                tertiary = Color.hsl(terHue, (expressiveChroma * 0.86f).coerceIn(0.38f, 0.90f), 0.78f),
                tertiaryContainer = Color.hsl(terHue, (expressiveChroma * 0.68f).coerceIn(0.30f, 0.76f), 0.28f),
                onTertiaryContainer = Color.hsl(terHue, 0.88f, 0.92f),
            )
        } else {
            copy(
                secondary = Color.hsl(secHue, (expressiveChroma * 0.80f).coerceIn(0.34f, 0.86f), 0.40f),
                secondaryContainer = Color.hsl(secHue, (expressiveChroma * 0.82f).coerceIn(0.36f, 0.88f), 0.89f),
                onSecondaryContainer = Color.hsl(secHue, 0.80f, 0.16f),
                tertiary = Color.hsl(terHue, (expressiveChroma * 0.84f).coerceIn(0.36f, 0.88f), 0.40f),
                tertiaryContainer = Color.hsl(terHue, (expressiveChroma * 0.85f).coerceIn(0.38f, 0.90f), 0.89f),
                onTertiaryContainer = Color.hsl(terHue, 0.82f, 0.15f),
            )
        }
    }
    PaletteStyle.MONOCHROME -> if (isDark) {
        copy(
            primary = Color(0xFFE4E4E7),
            onPrimary = Color(0xFF18181B),
            primaryContainer = Color(0xFF34353A),
            onPrimaryContainer = Color(0xFFF4F4F5),
            secondary = Color(0xFFC4C4CC),
            secondaryContainer = Color(0xFF2B2C30),
            onSecondaryContainer = Color(0xFFE4E4E7),
            tertiary = Color(0xFFA1A1AA),
            tertiaryContainer = Color(0xFF27272A),
            onTertiaryContainer = Color(0xFFE4E4E7),
        )
    } else {
        copy(
            primary = Color(0xFF27272A),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE4E4E7),
            onPrimaryContainer = Color(0xFF18181B),
            secondary = Color(0xFF52525B),
            secondaryContainer = Color(0xFFECECF0),
            onSecondaryContainer = Color(0xFF27272A),
            tertiary = Color(0xFF3F3F46),
            tertiaryContainer = Color(0xFFE2E2E8),
            onTertiaryContainer = Color(0xFF18181B),
        )
    }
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
    val paletteStyle: PaletteStyle,
    val customSeedHue: Float,
    val customSeedChroma: Float,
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
        themePreferences.paletteStyle,
        themePreferences.customSeedHue,
        themePreferences.customSeedChroma,
        useDarkTheme,
        themePreferences.amoledBlack,
        themePreferences.contrastLevel,
        themePreferences.surfaceTintStrength,
        useDynamic,
    ) {
        ThemeVisualKey(
            paletteMode = themePreferences.paletteMode,
            paletteStyle = themePreferences.paletteStyle,
            customSeedHue = themePreferences.customSeedHue,
            customSeedChroma = themePreferences.customSeedChroma,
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
            resolvePaletteColorScheme(
                paletteMode = visualKey.paletteMode,
                isDarkTheme = visualKey.useDarkTheme,
                customSeedHue = visualKey.customSeedHue,
                customSeedChroma = visualKey.customSeedChroma,
            ).applyPaletteStyle(
                style = visualKey.paletteStyle,
                isDark = visualKey.useDarkTheme,
            )
        }
        val isNeutralGrayTheme = visualKey.paletteMode == ThemePaletteMode.CARBON_ORANGE ||
            visualKey.paletteMode == ThemePaletteMode.GRAPHITE_MONO ||
            (!visualKey.useDynamic && visualKey.paletteStyle == PaletteStyle.MONOCHROME)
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
    val typography = remember(themePreferences.fontFamily, themePreferences.customFontPath) {
        geekulatorTypography(
            appFont = themePreferences.fontFamily,
            customFontPath = themePreferences.customFontPath,
        )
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
