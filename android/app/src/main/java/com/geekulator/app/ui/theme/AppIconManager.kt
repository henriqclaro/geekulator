package com.geekulator.app.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import kotlin.math.roundToInt

/**
 * Statically declared launcher `<activity-alias>` entries in `AndroidManifest.xml`.
 * Every adaptive icon shares `@drawable/ic_launcher_monochrome` so Android's system
 * Themed Icons (Material You) ALWAYS take priority when enabled on the device.
 */
enum class AppIconAlias(val aliasClassName: String) {
    DEFAULT("com.geekulator.app.IconDefault"),
    DYNAMIC("com.geekulator.app.IconDynamic"),
    MONOCHROME("com.geekulator.app.IconMonoWhite"),
    CARBON_ORANGE("com.geekulator.app.IconCarbonOrange"),
    EMERALD("com.geekulator.app.IconEmerald"),
    SUNSET_ORANGE("com.geekulator.app.IconSunsetOrange"),
    ROYAL_INDIGO("com.geekulator.app.IconRoyalIndigo"),
    HUE_000("com.geekulator.app.IconHue000"),
    HUE_020("com.geekulator.app.IconHue020"),
    HUE_040("com.geekulator.app.IconHue040"),
    HUE_060("com.geekulator.app.IconHue060"),
    HUE_080("com.geekulator.app.IconHue080"),
    HUE_100("com.geekulator.app.IconHue100"),
    HUE_120("com.geekulator.app.IconHue120"),
    HUE_140("com.geekulator.app.IconHue140"),
    HUE_160("com.geekulator.app.IconHue160"),
    HUE_180("com.geekulator.app.IconHue180"),
    HUE_200("com.geekulator.app.IconHue200"),
    HUE_220("com.geekulator.app.IconHue220"),
    HUE_240("com.geekulator.app.IconHue240"),
    HUE_260("com.geekulator.app.IconHue260"),
    HUE_280("com.geekulator.app.IconHue280"),
    HUE_300("com.geekulator.app.IconHue300"),
    HUE_320("com.geekulator.app.IconHue320"),
    HUE_340("com.geekulator.app.IconHue340"),
}

object AppIconManager {

    /**
     * Pure deterministic mapping from [UserThemePreferences] to the closest launcher alias.
     * - 18 hue steps (every 20°) guarantee max hue error <= 10° for any custom color.
     * - Dedicated exact aliases for presets >7° from a 20° step (Emerald, Sunset Orange,
     *   Royal Indigo), plus bespoke Carbon Orange, Dynamic (Material You), Monochrome,
     *   and Classic Blue (Default).
     */
    fun resolveTargetAlias(prefs: UserThemePreferences): AppIconAlias {
        if (!prefs.adaptAppIconToTheme) return AppIconAlias.DEFAULT

        if (prefs.paletteMode == ThemePaletteMode.DYNAMIC) {
            return AppIconAlias.DYNAMIC
        }
        if (prefs.paletteMode == ThemePaletteMode.GRAPHITE_MONO ||
            prefs.paletteStyle == PaletteStyle.MONOCHROME
        ) {
            return AppIconAlias.MONOCHROME
        }
        if (prefs.paletteMode == ThemePaletteMode.CLASSIC_BLUE) {
            return AppIconAlias.DEFAULT
        }
        if (prefs.paletteMode == ThemePaletteMode.CARBON_ORANGE) {
            return AppIconAlias.CARBON_ORANGE
        }

        return when (prefs.paletteMode) {
            ThemePaletteMode.EMERALD -> AppIconAlias.EMERALD
            ThemePaletteMode.SUNSET_ORANGE -> AppIconAlias.SUNSET_ORANGE
            ThemePaletteMode.ROYAL_INDIGO -> AppIconAlias.ROYAL_INDIGO
            ThemePaletteMode.CINEMA_RED -> AppIconAlias.HUE_000
            ThemePaletteMode.AMBER_GOLD -> AppIconAlias.HUE_040
            ThemePaletteMode.FOREST_SAGE -> AppIconAlias.HUE_120
            ThemePaletteMode.OCEAN_TEAL -> AppIconAlias.HUE_180
            ThemePaletteMode.MIDNIGHT_CYAN -> AppIconAlias.HUE_200
            ThemePaletteMode.APERTURE_PURPLE -> AppIconAlias.HUE_260
            ThemePaletteMode.NEON_PINK -> AppIconAlias.HUE_340
            ThemePaletteMode.CUSTOM -> {
                if (prefs.customSeedChroma < 0.15f) {
                    AppIconAlias.MONOCHROME
                } else {
                    nearestHueAlias(prefs.customSeedHue)
                }
            }
            ThemePaletteMode.DYNAMIC,
            ThemePaletteMode.CLASSIC_BLUE,
            ThemePaletteMode.CARBON_ORANGE,
            ThemePaletteMode.GRAPHITE_MONO,
            -> AppIconAlias.DEFAULT
        }
    }

    internal fun nearestHueAlias(hueDegrees: Float): AppIconAlias {
        val normalized = ((hueDegrees % 360f) + 360f) % 360f
        val snapped = ((normalized / 20f).roundToInt() * 20) % 360
        return when (snapped) {
            0 -> AppIconAlias.HUE_000
            20 -> AppIconAlias.HUE_020
            40 -> AppIconAlias.HUE_040
            60 -> AppIconAlias.HUE_060
            80 -> AppIconAlias.HUE_080
            100 -> AppIconAlias.HUE_100
            120 -> AppIconAlias.HUE_120
            140 -> AppIconAlias.HUE_140
            160 -> AppIconAlias.HUE_160
            180 -> AppIconAlias.HUE_180
            200 -> AppIconAlias.HUE_200
            220 -> AppIconAlias.HUE_220
            240 -> AppIconAlias.HUE_240
            260 -> AppIconAlias.HUE_260
            280 -> AppIconAlias.HUE_280
            300 -> AppIconAlias.HUE_300
            320 -> AppIconAlias.HUE_320
            else -> AppIconAlias.HUE_340
        }
    }

    private val legacyAliases = listOf("com.geekulator.app.IconMonochrome")

    /**
     * Safely switches the active launcher `<activity-alias>` ONLY if it differs from the
     * currently active alias. Intended to be invoked in `MainActivity.onStop()` so rapid
     * theme/slider previews never disrupt the active session or launcher.
     */
    fun applyIfNeeded(context: Context, prefs: UserThemePreferences) {
        val pm = context.packageManager
        val pkg = context.packageName
        val target = resolveTargetAlias(prefs)

        fun isClassEffectivelyEnabled(className: String, defaultEnabled: Boolean): Boolean {
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, className))
            return when (state) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                else -> defaultEnabled
            }
        }

        fun isAliasEffectivelyEnabled(alias: AppIconAlias): Boolean =
            isClassEffectivelyEnabled(alias.aliasClassName, alias == AppIconAlias.DEFAULT)

        val anyLegacyEnabled = legacyAliases.any { isClassEffectivelyEnabled(it, false) }
        val alreadySynced = !anyLegacyEnabled &&
            isAliasEffectivelyEnabled(target) &&
            AppIconAlias.entries.all { it == target || !isAliasEffectivelyEnabled(it) }
        if (alreadySynced) return

        // 1. Enable target first so the app always has at least one active launcher entry
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        // 2. Disable all other aliases (including legacy aliases) that are currently enabled
        for (alias in AppIconAlias.entries) {
            if (alias == target) continue
            if (isAliasEffectivelyEnabled(alias)) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, alias.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        for (legacy in legacyAliases) {
            if (isClassEffectivelyEnabled(legacy, false)) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, legacy),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
