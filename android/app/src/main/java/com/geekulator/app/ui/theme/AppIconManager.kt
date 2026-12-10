package com.geekulator.app.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.geekulator.app.R
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import kotlin.math.roundToInt

/**
 * Statically declared launcher `<activity-alias>` entries in `AndroidManifest.xml`.
 * Every adaptive icon shares `@drawable/ic_launcher_monochrome` so Android's system
 * Themed Icons (Material You) ALWAYS take priority when enabled on the device.
 */
enum class AppIconAlias(
    val aliasClassName: String,
    @DrawableRes val mipmapRes: Int,
    val label: String,
) {
    DEFAULT("com.geekulator.app.IconDefault", R.mipmap.ic_launcher, "Classic Cobalt"),
    DYNAMIC("com.geekulator.app.IconDynamic", R.mipmap.ic_launcher_dynamic, "Material You"),
    MONOCHROME("com.geekulator.app.IconMonoWhite", R.mipmap.ic_launcher_monochrome, "Mono White"),
    CARBON_ORANGE("com.geekulator.app.IconCarbonOrange", R.mipmap.ic_launcher_carbon_orange, "Carbon Orange"),
    EMERALD("com.geekulator.app.IconEmerald", R.mipmap.ic_launcher_emerald, "Emerald"),
    SUNSET_ORANGE("com.geekulator.app.IconSunsetOrange", R.mipmap.ic_launcher_sunset_orange, "Sunset Orange"),
    ROYAL_INDIGO("com.geekulator.app.IconRoyalIndigo", R.mipmap.ic_launcher_royal_indigo, "Royal Indigo"),
    HUE_000("com.geekulator.app.IconHue000", R.mipmap.ic_launcher_hue_000, "Hue 0°"),
    HUE_020("com.geekulator.app.IconHue020", R.mipmap.ic_launcher_hue_020, "Hue 20°"),
    HUE_040("com.geekulator.app.IconHue040", R.mipmap.ic_launcher_hue_040, "Hue 40°"),
    HUE_060("com.geekulator.app.IconHue060", R.mipmap.ic_launcher_hue_060, "Hue 60°"),
    HUE_080("com.geekulator.app.IconHue080", R.mipmap.ic_launcher_hue_080, "Hue 80°"),
    HUE_100("com.geekulator.app.IconHue100", R.mipmap.ic_launcher_hue_100, "Hue 100°"),
    HUE_120("com.geekulator.app.IconHue120", R.mipmap.ic_launcher_hue_120, "Hue 120°"),
    HUE_140("com.geekulator.app.IconHue140", R.mipmap.ic_launcher_hue_140, "Hue 140°"),
    HUE_160("com.geekulator.app.IconHue160", R.mipmap.ic_launcher_hue_160, "Hue 160°"),
    HUE_180("com.geekulator.app.IconHue180", R.mipmap.ic_launcher_hue_180, "Hue 180°"),
    HUE_200("com.geekulator.app.IconHue200", R.mipmap.ic_launcher_hue_200, "Hue 200°"),
    HUE_220("com.geekulator.app.IconHue220", R.mipmap.ic_launcher_hue_220, "Hue 220°"),
    HUE_240("com.geekulator.app.IconHue240", R.mipmap.ic_launcher_hue_240, "Hue 240°"),
    HUE_260("com.geekulator.app.IconHue260", R.mipmap.ic_launcher_hue_260, "Hue 260°"),
    HUE_280("com.geekulator.app.IconHue280", R.mipmap.ic_launcher_hue_280, "Hue 280°"),
    HUE_300("com.geekulator.app.IconHue300", R.mipmap.ic_launcher_hue_300, "Hue 300°"),
    HUE_320("com.geekulator.app.IconHue320", R.mipmap.ic_launcher_hue_320, "Hue 320°"),
    HUE_340("com.geekulator.app.IconHue340", R.mipmap.ic_launcher_hue_340, "Hue 340°"),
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
        prefs.manualAppIconAlias?.let { overrideName ->
            AppIconAlias.entries.firstOrNull { it.name == overrideName }?.let { return it }
        }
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

    fun getCurrentlyEnabledAlias(context: Context): AppIconAlias? {
        val pm = context.packageManager
        val pkg = context.packageName
        return AppIconAlias.entries.firstOrNull { alias ->
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, alias.aliasClassName))
            when (state) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                else -> alias == AppIconAlias.DEFAULT
            }
        }
    }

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
