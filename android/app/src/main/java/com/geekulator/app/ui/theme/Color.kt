package com.geekulator.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.geekulator.app.domain.model.ThemePaletteMode

// Classic Cobalt Blue Fallback Palette (Seed: #1967D2) from DESIGN.md §2

// Light Theme (#F8F9FC base)
val ClassicBlueLightPrimary = Color(0xFF1967D2)
val ClassicBlueLightOnPrimary = Color(0xFFFFFFFF)
val ClassicBlueLightPrimaryContainer = Color(0xFFD3E3FD)
val ClassicBlueLightOnPrimaryContainer = Color(0xFF041E49)

val ClassicBlueLightSecondary = Color(0xFF535E70)
val ClassicBlueLightOnSecondary = Color(0xFFFFFFFF)
val ClassicBlueLightSecondaryContainer = Color(0xFFE1E3E8)
val ClassicBlueLightOnSecondaryContainer = Color(0xFF191C22)

val ClassicBlueLightTertiary = Color(0xFF3E5F8A)
val ClassicBlueLightOnTertiary = Color(0xFFFFFFFF)
val ClassicBlueLightTertiaryContainer = Color(0xFFD7E3F8)
val ClassicBlueLightOnTertiaryContainer = Color(0xFF101C2B)

val ClassicBlueLightSurface = Color(0xFFF8F9FC)
val ClassicBlueLightOnSurface = Color(0xFF191C22)
val ClassicBlueLightSurfaceVariant = Color(0xFFE1E3EC)
val ClassicBlueLightOnSurfaceVariant = Color(0xFF434750)

val ClassicBlueLightSurfaceContainerLowest = Color(0xFFFFFFFF)
val ClassicBlueLightSurfaceContainerLow = Color(0xFFF1F3F8)
val ClassicBlueLightSurfaceContainer = Color(0xFFEBEEF4)
val ClassicBlueLightSurfaceContainerHigh = Color(0xFFE4E8F0)
val ClassicBlueLightSurfaceContainerHighest = Color(0xFFDDE1EA)

val ClassicBlueLightOutline = Color(0xFF747780)
val ClassicBlueLightOutlineVariant = Color(0xFFC4C7D0)
val ClassicBlueLightError = Color(0xFFBA1A1A)
val ClassicBlueLightOnError = Color(0xFFFFFFFF)
val ClassicBlueLightErrorContainer = Color(0xFFFFDAD6)
val ClassicBlueLightOnErrorContainer = Color(0xFF410002)

// Dark Theme (#111318 base)
val ClassicBlueDarkPrimary = Color(0xFFA8C7FA)
val ClassicBlueDarkOnPrimary = Color(0xFF062E6F)
val ClassicBlueDarkPrimaryContainer = Color(0xFF0842A0)
val ClassicBlueDarkOnPrimaryContainer = Color(0xFFD3E3FD)

val ClassicBlueDarkSecondary = Color(0xFFBBC6DC)
val ClassicBlueDarkOnSecondary = Color(0xFF253042)
val ClassicBlueDarkSecondaryContainer = Color(0xFF333740)
val ClassicBlueDarkOnSecondaryContainer = Color(0xFFE2E5EC)

val ClassicBlueDarkTertiary = Color(0xFFB4C8E8)
val ClassicBlueDarkOnTertiary = Color(0xFF1A314C)
val ClassicBlueDarkTertiaryContainer = Color(0xFF2B3A4E)
val ClassicBlueDarkOnTertiaryContainer = Color(0xFFD7E3F8)

val ClassicBlueDarkSurface = Color(0xFF111318)
val ClassicBlueDarkOnSurface = Color(0xFFE2E5EC)
val ClassicBlueDarkSurfaceVariant = Color(0xFF434750)
val ClassicBlueDarkOnSurfaceVariant = Color(0xFFC4C7D0)

val ClassicBlueDarkSurfaceContainerLowest = Color(0xFF0C0E12)
val ClassicBlueDarkSurfaceContainerLow = Color(0xFF191C22)
val ClassicBlueDarkSurfaceContainer = Color(0xFF1E2128)
val ClassicBlueDarkSurfaceContainerHigh = Color(0xFF282C35)
val ClassicBlueDarkSurfaceContainerHighest = Color(0xFF333741)

val ClassicBlueDarkOutline = Color(0xFF8E9099)
val ClassicBlueDarkOutlineVariant = Color(0xFF434750)
val ClassicBlueDarkError = Color(0xFFFFB4AB)
val ClassicBlueDarkOnError = Color(0xFF690005)
val ClassicBlueDarkErrorContainer = Color(0xFF93000A)
val ClassicBlueDarkOnErrorContainer = Color(0xFFFFDAD6)

// Aperture Expressive Named Palettes (from XDanfr/Aperture ThemeOptions.kt & Color.kt)
data class ExpressiveSeedColors(
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondary: Color,
    val darkSecondaryContainer: Color,
    val darkOnSecondaryContainer: Color,
    val darkTertiary: Color,
    val darkTertiaryContainer: Color,
    val darkOnTertiaryContainer: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondary: Color,
    val lightSecondaryContainer: Color,
    val lightOnSecondaryContainer: Color,
    val lightTertiary: Color,
    val lightTertiaryContainer: Color,
    val lightOnTertiaryContainer: Color,
)

val AperturePurpleSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFD0BCFF),
    darkOnPrimary = Color(0xFF381E72),
    darkPrimaryContainer = Color(0xFF4F378B),
    darkOnPrimaryContainer = Color(0xFFEADDFF),
    darkSecondary = Color(0xFFCCC2DC),
    darkSecondaryContainer = Color(0xFF4A4458),
    darkOnSecondaryContainer = Color(0xFFE8DEF8),
    darkTertiary = Color(0xFFEFB8C8),
    darkTertiaryContainer = Color(0xFF633B48),
    darkOnTertiaryContainer = Color(0xFFFFD8E4),
    lightPrimary = Color(0xFF6750A4),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFEADDFF),
    lightOnPrimaryContainer = Color(0xFF21005D),
    lightSecondary = Color(0xFF625B71),
    lightSecondaryContainer = Color(0xFFE8DEF8),
    lightOnSecondaryContainer = Color(0xFF1D192B),
    lightTertiary = Color(0xFF7D5260),
    lightTertiaryContainer = Color(0xFFFFD8E4),
    lightOnTertiaryContainer = Color(0xFF31111D),
)

val EmeraldGreenSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFF7DDA9A),
    darkOnPrimary = Color(0xFF00391C),
    darkPrimaryContainer = Color(0xFF00522B),
    darkOnPrimaryContainer = Color(0xFF99F7B4),
    darkSecondary = Color(0xFFA4DDB5),
    darkSecondaryContainer = Color(0xFF244E33),
    darkOnSecondaryContainer = Color(0xFFC0F9D0),
    darkTertiary = Color(0xFFB9D98B),
    darkTertiaryContainer = Color(0xFF3A4D1B),
    darkOnTertiaryContainer = Color(0xFFD5F6A4),
    lightPrimary = Color(0xFF006D3B),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFF99F7B4),
    lightOnPrimaryContainer = Color(0xFF00210E),
    lightSecondary = Color(0xFF3D6649),
    lightSecondaryContainer = Color(0xFFC0F9D0),
    lightOnSecondaryContainer = Color(0xFF00210E),
    lightTertiary = Color(0xFF516530),
    lightTertiaryContainer = Color(0xFFD5F6A4),
    lightOnTertiaryContainer = Color(0xFF121F00),
)

val CinemaRedSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFFFB4AB),
    darkOnPrimary = Color(0xFF690005),
    darkPrimaryContainer = Color(0xFF93000A),
    darkOnPrimaryContainer = Color(0xFFFFDAD6),
    darkSecondary = Color(0xFFFFC9C3),
    darkSecondaryContainer = Color(0xFF5D3430),
    darkOnSecondaryContainer = Color(0xFFFFDAD6),
    darkTertiary = Color(0xFFFFC17D),
    darkTertiaryContainer = Color(0xFF5C3B00),
    darkOnTertiaryContainer = Color(0xFFFFDEA8),
    lightPrimary = Color(0xFFB3261E),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFDAD6),
    lightOnPrimaryContainer = Color(0xFF410002),
    lightSecondary = Color(0xFF775652),
    lightSecondaryContainer = Color(0xFFFFDAD6),
    lightOnSecondaryContainer = Color(0xFF2C1512),
    lightTertiary = Color(0xFF7A590C),
    lightTertiaryContainer = Color(0xFFFFDEA8),
    lightOnTertiaryContainer = Color(0xFF261900),
)

val SunsetOrangeSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFFFB86B),
    darkOnPrimary = Color(0xFF492900),
    darkPrimaryContainer = Color(0xFF693C00),
    darkOnPrimaryContainer = Color(0xFFFFDCBC),
    darkSecondary = Color(0xFFFFD0A0),
    darkSecondaryContainer = Color(0xFF554026),
    darkOnSecondaryContainer = Color(0xFFFFDCBC),
    darkTertiary = Color(0xFFFFC875),
    darkTertiaryContainer = Color(0xFF584419),
    darkOnTertiaryContainer = Color(0xFFFFE1A9),
    lightPrimary = Color(0xFF8B5000),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFDCBC),
    lightOnPrimaryContainer = Color(0xFF2C1700),
    lightSecondary = Color(0xFF70583C),
    lightSecondaryContainer = Color(0xFFFFDCBC),
    lightOnSecondaryContainer = Color(0xFF271905),
    lightTertiary = Color(0xFF725B2E),
    lightTertiaryContainer = Color(0xFFFFE1A9),
    lightOnTertiaryContainer = Color(0xFF261900),
)

val OceanTealSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFF7CD8D2),
    darkOnPrimary = Color(0xFF003735),
    darkPrimaryContainer = Color(0xFF00504D),
    darkOnPrimaryContainer = Color(0xFF99F5EE),
    darkSecondary = Color(0xFFA4DCD7),
    darkSecondaryContainer = Color(0xFF244C49),
    darkOnSecondaryContainer = Color(0xFFC0F8F3),
    darkTertiary = Color(0xFFB8D6A5),
    darkTertiaryContainer = Color(0xFF394C2C),
    darkOnTertiaryContainer = Color(0xFFD4F2BF),
    lightPrimary = Color(0xFF006A66),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFF99F5EE),
    lightOnPrimaryContainer = Color(0xFF00201E),
    lightSecondary = Color(0xFF4A6360),
    lightSecondaryContainer = Color(0xFFCCE8E4),
    lightOnSecondaryContainer = Color(0xFF051F1D),
    lightTertiary = Color(0xFF506442),
    lightTertiaryContainer = Color(0xFFD4F2BF),
    lightOnTertiaryContainer = Color(0xFF0E2005),
)

val NeonPinkSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFFFB0D0),
    darkOnPrimary = Color(0xFF5E1137),
    darkPrimaryContainer = Color(0xFF7B294E),
    darkOnPrimaryContainer = Color(0xFFFFD8E6),
    darkSecondary = Color(0xFFFFC5D9),
    darkSecondaryContainer = Color(0xFF5B3847),
    darkOnSecondaryContainer = Color(0xFFFFD8E6),
    darkTertiary = Color(0xFFD6BCFF),
    darkTertiaryContainer = Color(0xFF4F378B),
    darkOnTertiaryContainer = Color(0xFFEADDFF),
    lightPrimary = Color(0xFF984066),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFD8E6),
    lightOnPrimaryContainer = Color(0xFF3E0020),
    lightSecondary = Color(0xFF755661),
    lightSecondaryContainer = Color(0xFFFFD8E6),
    lightOnSecondaryContainer = Color(0xFF2B151E),
    lightTertiary = Color(0xFF6750A4),
    lightTertiaryContainer = Color(0xFFEADDFF),
    lightOnTertiaryContainer = Color(0xFF21005D),
)

val DynamicSweepGradientColors: List<Color> = listOf(
    Color(0xFFFFB4AB),
    Color(0xFFFFB86B),
    Color(0xFF7DDA9A),
    Color(0xFF7CD8D2),
    Color(0xFFA8C7FA),
    Color(0xFFD0BCFF),
    Color(0xFFFFB0D0),
    Color(0xFFFFB4AB),
)

fun swatchColorsForPalette(mode: ThemePaletteMode): Triple<Color, Color, Color> =
    when (mode) {
        ThemePaletteMode.DYNAMIC -> Triple(
            ClassicBlueDarkPrimary,
            AperturePurpleSeeds.darkPrimary,
            EmeraldGreenSeeds.darkPrimary,
        )
        ThemePaletteMode.CLASSIC_BLUE -> Triple(
            ClassicBlueLightPrimary,
            ClassicBlueDarkPrimary,
            ClassicBlueLightTertiary,
        )
        ThemePaletteMode.APERTURE_PURPLE -> Triple(
            AperturePurpleSeeds.darkPrimary,
            AperturePurpleSeeds.darkSecondary,
            AperturePurpleSeeds.darkTertiary,
        )
        ThemePaletteMode.EMERALD -> Triple(
            EmeraldGreenSeeds.darkPrimary,
            EmeraldGreenSeeds.darkSecondary,
            EmeraldGreenSeeds.darkTertiary,
        )
        ThemePaletteMode.CINEMA_RED -> Triple(
            CinemaRedSeeds.darkPrimary,
            CinemaRedSeeds.darkSecondary,
            CinemaRedSeeds.darkTertiary,
        )
        ThemePaletteMode.SUNSET_ORANGE -> Triple(
            SunsetOrangeSeeds.darkPrimary,
            SunsetOrangeSeeds.darkSecondary,
            SunsetOrangeSeeds.darkTertiary,
        )
        ThemePaletteMode.OCEAN_TEAL -> Triple(
            OceanTealSeeds.darkPrimary,
            OceanTealSeeds.darkSecondary,
            OceanTealSeeds.darkTertiary,
        )
        ThemePaletteMode.NEON_PINK -> Triple(
            NeonPinkSeeds.darkPrimary,
            NeonPinkSeeds.darkSecondary,
            NeonPinkSeeds.darkTertiary,
        )
    }
