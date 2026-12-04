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

// Industrial High-Contrast Gray & Orange (Dieter Rams / Studio Carbon aesthetic)
val CarbonOrangeSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFFF7A21),
    darkOnPrimary = Color(0xFF1F0D00),
    darkPrimaryContainer = Color(0xFF662A00),
    darkOnPrimaryContainer = Color(0xFFFFDCC4),
    darkSecondary = Color(0xFFB8BDC4),
    darkSecondaryContainer = Color(0xFF32353B),
    darkOnSecondaryContainer = Color(0xFFE5E8EC),
    darkTertiary = Color(0xFFFFA85C),
    darkTertiaryContainer = Color(0xFF3E352E),
    darkOnTertiaryContainer = Color(0xFFFFE1C6),
    lightPrimary = Color(0xFFD84E00),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFDBCA),
    lightOnPrimaryContainer = Color(0xFF381200),
    lightSecondary = Color(0xFF52565E),
    lightSecondaryContainer = Color(0xFFE0E2E7),
    lightOnSecondaryContainer = Color(0xFF1A1C20),
    lightTertiary = Color(0xFF7D5236),
    lightTertiaryContainer = Color(0xFFFFE0CC),
    lightOnTertiaryContainer = Color(0xFF2B1608),
)

val RoyalIndigoSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFBAC3FF),
    darkOnPrimary = Color(0xFF1A2878),
    darkPrimaryContainer = Color(0xFF324090),
    darkOnPrimaryContainer = Color(0xFFDFE2FF),
    darkSecondary = Color(0xFFC3C5DD),
    darkSecondaryContainer = Color(0xFF424659),
    darkOnSecondaryContainer = Color(0xFFE0E1F9),
    darkTertiary = Color(0xFFE5BAD8),
    darkTertiaryContainer = Color(0xFF5D3C55),
    darkOnTertiaryContainer = Color(0xFFFFD7F2),
    lightPrimary = Color(0xFF3F51B5),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFDFE2FF),
    lightOnPrimaryContainer = Color(0xFF000F5C),
    lightSecondary = Color(0xFF5A5D72),
    lightSecondaryContainer = Color(0xFFE0E1F9),
    lightOnSecondaryContainer = Color(0xFF171A2C),
    lightTertiary = Color(0xFF76546E),
    lightTertiaryContainer = Color(0xFFFFD7F2),
    lightOnTertiaryContainer = Color(0xFF2D1228),
)

val AmberGoldSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFF4C554),
    darkOnPrimary = Color(0xFF3E2E00),
    darkPrimaryContainer = Color(0xFF5A4400),
    darkOnPrimaryContainer = Color(0xFFFFE08D),
    darkSecondary = Color(0xFFD9C598),
    darkSecondaryContainer = Color(0xFF524523),
    darkOnSecondaryContainer = Color(0xFFF6E1B2),
    darkTertiary = Color(0xFFB3CFA0),
    darkTertiaryContainer = Color(0xFF354D28),
    darkOnTertiaryContainer = Color(0xFFCFEBB9),
    lightPrimary = Color(0xFF785A00),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFE08D),
    lightOnPrimaryContainer = Color(0xFF251A00),
    lightSecondary = Color(0xFF6A5D3B),
    lightSecondaryContainer = Color(0xFFF4E1B6),
    lightOnSecondaryContainer = Color(0xFF231A03),
    lightTertiary = Color(0xFF4C653E),
    lightTertiaryContainer = Color(0xFFCFEBB9),
    lightOnTertiaryContainer = Color(0xFF0B2003),
)

val ForestSageSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFA7D3A6),
    darkOnPrimary = Color(0xFF123817),
    darkPrimaryContainer = Color(0xFF294F2B),
    darkOnPrimaryContainer = Color(0xFFC2EFC1),
    darkSecondary = Color(0xFFBBCBB8),
    darkSecondaryContainer = Color(0xFF3C4B3B),
    darkOnSecondaryContainer = Color(0xFFD7E8D4),
    darkTertiary = Color(0xFFA3CED5),
    darkTertiaryContainer = Color(0xFF224D53),
    darkOnTertiaryContainer = Color(0xFFBEEAF1),
    lightPrimary = Color(0xFF3B663D),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFBEEDBE),
    lightOnPrimaryContainer = Color(0xFF002106),
    lightSecondary = Color(0xFF536351),
    lightSecondaryContainer = Color(0xFFD7E8D2),
    lightOnSecondaryContainer = Color(0xFF111F11),
    lightTertiary = Color(0xFF38656C),
    lightTertiaryContainer = Color(0xFFBCEBF2),
    lightOnTertiaryContainer = Color(0xFF001F24),
)

val MidnightCyanSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFF66D9FF),
    darkOnPrimary = Color(0xFF003546),
    darkPrimaryContainer = Color(0xFF004D65),
    darkOnPrimaryContainer = Color(0xFFBDE9FF),
    darkSecondary = Color(0xFFB3CBD6),
    darkSecondaryContainer = Color(0xFF344A54),
    darkOnSecondaryContainer = Color(0xFFCFE7F2),
    darkTertiary = Color(0xFFC4C2EA),
    darkTertiaryContainer = Color(0xFF434264),
    darkOnTertiaryContainer = Color(0xFFE2DFFF),
    lightPrimary = Color(0xFF006685),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFBDE9FF),
    lightOnPrimaryContainer = Color(0xFF001F2A),
    lightSecondary = Color(0xFF4C616B),
    lightSecondaryContainer = Color(0xFFCFE6F1),
    lightOnSecondaryContainer = Color(0xFF071E26),
    lightTertiary = Color(0xFF5B5B7E),
    lightTertiaryContainer = Color(0xFFE1DFFF),
    lightOnTertiaryContainer = Color(0xFF181837),
)

val GraphiteMonoSeeds = ExpressiveSeedColors(
    darkPrimary = Color(0xFFE0E2E8),
    darkOnPrimary = Color(0xFF1A1C20),
    darkPrimaryContainer = Color(0xFF3B3E46),
    darkOnPrimaryContainer = Color(0xFFF2F4F8),
    darkSecondary = Color(0xFFBFC3CC),
    darkSecondaryContainer = Color(0xFF2F3238),
    darkOnSecondaryContainer = Color(0xFFE4E7EE),
    darkTertiary = Color(0xFFA2A7B2),
    darkTertiaryContainer = Color(0xFF353840),
    darkOnTertiaryContainer = Color(0xFFDDE0E8),
    lightPrimary = Color(0xFF34373E),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFDDE0E7),
    lightOnPrimaryContainer = Color(0xFF14161A),
    lightSecondary = Color(0xFF5A5E66),
    lightSecondaryContainer = Color(0xFFE5E7EC),
    lightOnSecondaryContainer = Color(0xFF191B20),
    lightTertiary = Color(0xFF6B707A),
    lightTertiaryContainer = Color(0xFFE0E3EA),
    lightOnTertiaryContainer = Color(0xFF1D2026),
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

fun swatchColorsForPalette(
    mode: ThemePaletteMode,
    customHue: Float = 215f,
    customChroma: Float = 0.72f,
): Triple<Color, Color, Color> =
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
        ThemePaletteMode.CARBON_ORANGE -> Triple(
            CarbonOrangeSeeds.darkPrimary,
            Color(0xFF4A4E57),
            Color(0xFF22252A),
        )
        ThemePaletteMode.ROYAL_INDIGO -> Triple(
            RoyalIndigoSeeds.darkPrimary,
            RoyalIndigoSeeds.darkSecondary,
            RoyalIndigoSeeds.darkTertiary,
        )
        ThemePaletteMode.AMBER_GOLD -> Triple(
            AmberGoldSeeds.darkPrimary,
            AmberGoldSeeds.darkSecondary,
            AmberGoldSeeds.darkTertiary,
        )
        ThemePaletteMode.FOREST_SAGE -> Triple(
            ForestSageSeeds.darkPrimary,
            ForestSageSeeds.darkSecondary,
            ForestSageSeeds.darkTertiary,
        )
        ThemePaletteMode.MIDNIGHT_CYAN -> Triple(
            MidnightCyanSeeds.darkPrimary,
            MidnightCyanSeeds.darkSecondary,
            MidnightCyanSeeds.darkTertiary,
        )
        ThemePaletteMode.GRAPHITE_MONO -> Triple(
            GraphiteMonoSeeds.darkPrimary,
            Color(0xFF737882),
            Color(0xFF2B2E35),
        )
        ThemePaletteMode.CUSTOM -> {
            val h = ((customHue % 360f) + 360f) % 360f
            val s = customChroma.coerceIn(0.25f, 1.0f)
            Triple(
                Color.hsl(h, s, 0.54f),
                Color.hsl((h + 28f) % 360f, (s * 0.65f).coerceIn(0.20f, 0.85f), 0.64f),
                Color.hsl((h + 72f) % 360f, (s * 0.78f).coerceIn(0.24f, 0.90f), 0.60f),
            )
        }
    }
