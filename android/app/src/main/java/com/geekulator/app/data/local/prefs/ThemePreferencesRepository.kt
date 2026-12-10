package com.geekulator.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.DisplayPrecisionConfig
import com.geekulator.app.domain.model.HapticStyle
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemeContrastLevel
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.calculator.KeypadContext
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "geekulator_theme_preferences",
)

interface ThemePreferencesRepository {
    val preferencesFlow: Flow<UserThemePreferences>

    suspend fun setPaletteMode(mode: ThemePaletteMode)

    suspend fun setPaletteStyle(style: PaletteStyle)

    suspend fun setCustomSeedColor(hue: Float, chroma: Float)

    suspend fun setKeyColorLayout(layout: KeyColorLayout)

    suspend fun setHapticStyle(style: HapticStyle)

    suspend fun setNeighborRippleEnabled(enabled: Boolean)

    suspend fun setAppearanceMode(mode: ThemeAppearanceMode)

    suspend fun setAmoledBlack(enabled: Boolean)

    suspend fun setContrastLevel(level: ThemeContrastLevel)

    suspend fun setSurfaceTintStrength(strength: Float)

    suspend fun setClassicDestructiveColors(enabled: Boolean)

    suspend fun setCornerRoundness(roundness: Float)

    suspend fun setMotionBounceMode(mode: MotionBounceMode)

    suspend fun setShowKeyBorders(enabled: Boolean)

    suspend fun setHapticsEnabled(enabled: Boolean)

    suspend fun setLanguageMode(mode: AppLanguageMode)

    suspend fun setNumberFormatStyle(style: NumberFormatStyle)

    suspend fun setMultiplicationSignStyle(style: MultiplicationSignStyle)

    suspend fun setPercentageMode(mode: PercentageMode)

    suspend fun setTabOrder(order: List<CalculatorFeature>)

    suspend fun setDisabledTabs(disabled: Set<CalculatorFeature>)

    suspend fun setKeypadModeOrder(order: List<KeypadContext>)

    suspend fun setDisabledKeypadModes(disabled: Set<KeypadContext>)

    suspend fun setShowUndoRedoButtons(enabled: Boolean)

    suspend fun setShowCopyPasteButtons(enabled: Boolean)

    suspend fun setShowFormulaLatexCopyButton(enabled: Boolean)

    suspend fun setPrefillGraphExamples(enabled: Boolean)

    suspend fun setAdaptAppIconToTheme(enabled: Boolean)

    suspend fun setManualAppIconAlias(aliasName: String?)

    suspend fun setDeveloperMenuUnlocked(unlocked: Boolean)

    suspend fun setShowGraphDebugOverlay(enabled: Boolean)

    suspend fun setUseLatexFontForFormulas(enabled: Boolean)

    suspend fun setDisplayPrecision(config: DisplayPrecisionConfig)

    suspend fun setKeepScreenOn(enabled: Boolean)

    suspend fun setFontFamily(fontFamily: AppFontFamily)

    suspend fun setCustomFont(path: String, displayName: String)

    suspend fun setFavoriteFormulaIds(ids: Set<String>)

    suspend fun setRecentFormulaIds(ids: List<String>)

    suspend fun resetToDefaults()

    suspend fun applyBackupPreferences(prefs: UserThemePreferences) {
        setPaletteMode(prefs.paletteMode)
        setPaletteStyle(prefs.paletteStyle)
        setCustomSeedColor(prefs.customSeedHue, prefs.customSeedChroma)
        setKeyColorLayout(prefs.keyColorLayout)
        setAppearanceMode(prefs.appearanceMode)
        setAmoledBlack(prefs.amoledBlack)
        setContrastLevel(prefs.contrastLevel)
        setSurfaceTintStrength(prefs.surfaceTintStrength)
        setClassicDestructiveColors(prefs.classicDestructiveColors)
        setCornerRoundness(prefs.cornerRoundness)
        setMotionBounceMode(prefs.motionBounceMode)
        setShowKeyBorders(prefs.showKeyBorders)
        setHapticsEnabled(prefs.hapticsEnabled)
        setHapticStyle(prefs.hapticStyle)
        setNeighborRippleEnabled(prefs.neighborRippleEnabled)
        setShowUndoRedoButtons(prefs.showUndoRedoButtons)
        setShowCopyPasteButtons(prefs.showCopyPasteButtons)
        setShowFormulaLatexCopyButton(prefs.showFormulaLatexCopyButton)
        setPrefillGraphExamples(prefs.prefillGraphExamples)
        setAdaptAppIconToTheme(prefs.adaptAppIconToTheme)
        setUseLatexFontForFormulas(prefs.useLatexFontForFormulas)
        if (prefs.fontFamily != AppFontFamily.CUSTOM) {
            setFontFamily(prefs.fontFamily)
        }
        setLanguageMode(prefs.languageMode)
        setNumberFormatStyle(prefs.numberFormatStyle)
        setMultiplicationSignStyle(prefs.multiplicationSignStyle)
        setPercentageMode(prefs.percentageMode)
        setDisplayPrecision(prefs.displayPrecision)
        setKeepScreenOn(prefs.keepScreenOn)
        setTabOrder(prefs.tabOrder)
        setDisabledTabs(prefs.disabledTabs)
        setKeypadModeOrder(prefs.keypadModeOrder)
        setDisabledKeypadModes(prefs.disabledKeypadModes)
    }
}

class DataStoreThemePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : ThemePreferencesRepository {

    constructor(context: Context) : this(context.applicationContext.themeDataStore)

    override val preferencesFlow: Flow<UserThemePreferences> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                val palette = prefs[KEY_PALETTE_MODE]
                    ?.let { raw -> ThemePaletteMode.entries.firstOrNull { it.name == raw } }
                    ?: ThemePaletteMode.DYNAMIC
                val paletteStyle = prefs[KEY_PALETTE_STYLE]
                    ?.let { raw -> PaletteStyle.entries.firstOrNull { it.name == raw } }
                    ?: PaletteStyle.TONAL_SPOT
                val customSeedHue = (prefs[KEY_CUSTOM_SEED_HUE] ?: 215f).coerceIn(0f, 360f)
                val customSeedChroma = (prefs[KEY_CUSTOM_SEED_CHROMA] ?: 0.72f).coerceIn(0.25f, 1.0f)
                val keyColorLayout = prefs[KEY_KEY_COLOR_LAYOUT]
                    ?.let { raw -> KeyColorLayout.entries.firstOrNull { it.name == raw } }
                    ?: KeyColorLayout.BALANCED
                val hapticStyle = prefs[KEY_HAPTIC_STYLE]
                    ?.let { raw -> HapticStyle.entries.firstOrNull { it.name == raw } }
                    ?: HapticStyle.CRISP
                val neighborRippleEnabled = prefs[KEY_NEIGHBOR_RIPPLE_ENABLED] ?: true
                val appearance = prefs[KEY_APPEARANCE_MODE]
                    ?.let { raw -> ThemeAppearanceMode.entries.firstOrNull { it.name == raw } }
                    ?: ThemeAppearanceMode.SYSTEM
                val amoled = prefs[KEY_AMOLED_BLACK] ?: false
                val contrast = prefs[KEY_CONTRAST_LEVEL]
                    ?.let { raw -> ThemeContrastLevel.entries.firstOrNull { it.name == raw } }
                    ?: ThemeContrastLevel.STANDARD
                val surfaceTint = (prefs[KEY_SURFACE_TINT_STRENGTH] ?: 0.55f).coerceIn(0f, 1f)
                val classicDestructive = prefs[KEY_CLASSIC_DESTRUCTIVE_COLORS] ?: false
                val roundness = (prefs[KEY_CORNER_ROUNDNESS] ?: 0.56f).coerceIn(0.01f, 1.00f)
                val bounce = prefs[KEY_MOTION_BOUNCE]
                    ?.let { raw -> MotionBounceMode.entries.firstOrNull { it.name == raw } }
                    ?: MotionBounceMode.EXPRESSIVE
                val borders = prefs[KEY_SHOW_BORDERS] ?: true
                val haptics = prefs[KEY_HAPTICS_ENABLED] ?: true
                val language = prefs[KEY_LANGUAGE_MODE]
                    ?.let { raw -> AppLanguageMode.entries.firstOrNull { it.name == raw } }
                    ?: AppLanguageMode.SYSTEM
                val numberFormat = prefs[KEY_NUMBER_FORMAT]
                    ?.let { raw -> NumberFormatStyle.entries.firstOrNull { it.name == raw } }
                    ?: NumberFormatStyle.DOT_DECIMAL
                val multiplicationSign = prefs[KEY_MULTIPLICATION_SIGN]
                    ?.let { raw -> MultiplicationSignStyle.entries.firstOrNull { it.name == raw } }
                    ?: MultiplicationSignStyle.CROSS
                val percentageMode = prefs[KEY_PERCENTAGE_MODE]
                    ?.let { raw -> PercentageMode.entries.firstOrNull { it.name == raw } }
                    ?: PercentageMode.RELATIVE
                val parsedOrder = prefs[KEY_TAB_ORDER]
                    ?.split(",")
                    ?.mapNotNull { name -> CalculatorFeature.entries.firstOrNull { it.name == name } }
                    ?.distinct()
                    .orEmpty()
                val tabOrder = (parsedOrder + CalculatorFeature.entries).distinct()
                val disabledTabs = prefs[KEY_DISABLED_TABS]
                    ?.split(",")
                    ?.mapNotNull { name -> CalculatorFeature.entries.firstOrNull { it.name == name } }
                    ?.filter { it != CalculatorFeature.EXPRESSION }
                    ?.toSet()
                    ?: emptySet()
                val parsedKeypadOrder = prefs[KEY_KEYPAD_MODE_ORDER]
                    ?.split(",")
                    ?.mapNotNull { name -> KeypadContext.entries.firstOrNull { it.name == name } }
                    ?.distinct()
                    .orEmpty()
                val keypadModeOrder = (parsedKeypadOrder + KeypadContext.entries).distinct()
                val parsedDisabledKeypad = prefs[KEY_DISABLED_KEYPAD_MODES]
                    ?.split(",")
                    ?.mapNotNull { name -> KeypadContext.entries.firstOrNull { it.name == name } }
                    ?.toSet()
                    ?: emptySet()
                val disabledKeypadModes = if (parsedDisabledKeypad.size >= KeypadContext.entries.size) {
                    parsedDisabledKeypad - keypadModeOrder.first()
                } else {
                    parsedDisabledKeypad
                }

                val showUndoRedoButtons = prefs[KEY_SHOW_UNDO_REDO] ?: true
                val showCopyPasteButtons = prefs[KEY_SHOW_COPY_PASTE] ?: false
                val showFormulaLatexCopyButton = prefs[KEY_SHOW_FORMULA_LATEX_COPY] ?: false
                val prefillGraphExamples = prefs[KEY_PREFILL_GRAPH_EXAMPLES] ?: true
                val adaptAppIconToTheme = prefs[KEY_ADAPT_APP_ICON] ?: true
                val useLatexFontForFormulas = prefs[KEY_USE_LATEX_FONT_FOR_FORMULAS] ?: false
                val displayPrecision = DisplayPrecisionConfig.fromStorageString(
                    prefs[KEY_DISPLAY_PRECISION],
                )
                val keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: false
                val fontFamily = prefs[KEY_FONT_FAMILY]
                    ?.let { raw -> AppFontFamily.entries.firstOrNull { it.name == raw } }
                    ?: AppFontFamily.INTER
                val customFontPath = prefs[KEY_CUSTOM_FONT_PATH]?.takeIf { it.isNotBlank() }
                val customFontName = prefs[KEY_CUSTOM_FONT_NAME]?.takeIf { it.isNotBlank() }
                val favoriteFormulaIds = prefs[KEY_FAVORITE_FORMULAS]
                    ?.split(",")
                    ?.filter { it.isNotBlank() }
                    ?.toSet()
                    ?: emptySet()
                val recentFormulaIds = prefs[KEY_RECENT_FORMULAS]
                    ?.split(",")
                    ?.filter { it.isNotBlank() }
                    ?.distinct()
                    ?.take(5)
                    ?: emptyList()

                UserThemePreferences(
                    paletteMode = palette,
                    paletteStyle = paletteStyle,
                    customSeedHue = customSeedHue,
                    customSeedChroma = customSeedChroma,
                    keyColorLayout = keyColorLayout,
                    appearanceMode = appearance,
                    amoledBlack = amoled,
                    contrastLevel = contrast,
                    surfaceTintStrength = surfaceTint,
                    classicDestructiveColors = classicDestructive,
                    cornerRoundness = roundness,
                    motionBounceMode = bounce,
                    showKeyBorders = borders,
                    hapticsEnabled = haptics,
                    hapticStyle = hapticStyle,
                    neighborRippleEnabled = neighborRippleEnabled,
                    languageMode = language,
                    numberFormatStyle = numberFormat,
                    multiplicationSignStyle = multiplicationSign,
                    percentageMode = percentageMode,
                    displayPrecision = displayPrecision,
                    keepScreenOn = keepScreenOn,
                    fontFamily = fontFamily,
                    customFontPath = customFontPath,
                    customFontName = customFontName,
                    favoriteFormulaIds = favoriteFormulaIds,
                    recentFormulaIds = recentFormulaIds,
                    tabOrder = tabOrder,
                    disabledTabs = disabledTabs,
                    keypadModeOrder = keypadModeOrder,
                    disabledKeypadModes = disabledKeypadModes,
                    showUndoRedoButtons = showUndoRedoButtons,
                    showCopyPasteButtons = showCopyPasteButtons,
                    showFormulaLatexCopyButton = showFormulaLatexCopyButton,
                    prefillGraphExamples = prefillGraphExamples,
                    adaptAppIconToTheme = adaptAppIconToTheme,
                    manualAppIconAlias = prefs[KEY_MANUAL_APP_ICON_ALIAS]?.takeIf { it.isNotBlank() },
                    developerMenuUnlocked = prefs[KEY_DEVELOPER_MENU_UNLOCKED] ?: false,
                    showGraphDebugOverlay = prefs[KEY_SHOW_GRAPH_DEBUG_OVERLAY] ?: false,
                    useLatexFontForFormulas = useLatexFontForFormulas,
                )
            }

    override suspend fun setPaletteMode(mode: ThemePaletteMode) {
        dataStore.edit { prefs -> prefs[KEY_PALETTE_MODE] = mode.name }
    }

    override suspend fun setPaletteStyle(style: PaletteStyle) {
        dataStore.edit { prefs -> prefs[KEY_PALETTE_STYLE] = style.name }
    }

    override suspend fun setCustomSeedColor(hue: Float, chroma: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_CUSTOM_SEED_HUE] = hue.coerceIn(0f, 360f)
            prefs[KEY_CUSTOM_SEED_CHROMA] = chroma.coerceIn(0.25f, 1.0f)
        }
    }

    override suspend fun setKeyColorLayout(layout: KeyColorLayout) {
        dataStore.edit { prefs -> prefs[KEY_KEY_COLOR_LAYOUT] = layout.name }
    }

    override suspend fun setHapticStyle(style: HapticStyle) {
        dataStore.edit { prefs -> prefs[KEY_HAPTIC_STYLE] = style.name }
    }

    override suspend fun setNeighborRippleEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_NEIGHBOR_RIPPLE_ENABLED] = enabled }
    }

    override suspend fun setAppearanceMode(mode: ThemeAppearanceMode) {
        dataStore.edit { prefs -> prefs[KEY_APPEARANCE_MODE] = mode.name }
    }

    override suspend fun setAmoledBlack(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AMOLED_BLACK] = enabled }
    }

    override suspend fun setContrastLevel(level: ThemeContrastLevel) {
        dataStore.edit { prefs -> prefs[KEY_CONTRAST_LEVEL] = level.name }
    }

    override suspend fun setSurfaceTintStrength(strength: Float) {
        dataStore.edit { prefs -> prefs[KEY_SURFACE_TINT_STRENGTH] = strength.coerceIn(0f, 1f) }
    }

    override suspend fun setClassicDestructiveColors(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_CLASSIC_DESTRUCTIVE_COLORS] = enabled }
    }

    override suspend fun setCornerRoundness(roundness: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_CORNER_ROUNDNESS] = roundness.coerceIn(0.01f, 1.00f)
        }
    }

    override suspend fun setMotionBounceMode(mode: MotionBounceMode) {
        dataStore.edit { prefs -> prefs[KEY_MOTION_BOUNCE] = mode.name }
    }

    override suspend fun setShowKeyBorders(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SHOW_BORDERS] = enabled }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setLanguageMode(mode: AppLanguageMode) {
        dataStore.edit { prefs -> prefs[KEY_LANGUAGE_MODE] = mode.name }
    }

    override suspend fun setNumberFormatStyle(style: NumberFormatStyle) {
        dataStore.edit { prefs -> prefs[KEY_NUMBER_FORMAT] = style.name }
    }

    override suspend fun setMultiplicationSignStyle(style: MultiplicationSignStyle) {
        dataStore.edit { prefs -> prefs[KEY_MULTIPLICATION_SIGN] = style.name }
    }

    override suspend fun setPercentageMode(mode: PercentageMode) {
        dataStore.edit { prefs -> prefs[KEY_PERCENTAGE_MODE] = mode.name }
    }

    override suspend fun setTabOrder(order: List<CalculatorFeature>) {
        val normalized = (order + CalculatorFeature.entries).distinct()
        dataStore.edit { prefs -> prefs[KEY_TAB_ORDER] = normalized.joinToString(",") { it.name } }
    }

    override suspend fun setDisabledTabs(disabled: Set<CalculatorFeature>) {
        val sanitized = disabled.filter { it != CalculatorFeature.EXPRESSION }
        dataStore.edit { prefs ->
            prefs[KEY_DISABLED_TABS] = sanitized.joinToString(",") { it.name }
        }
    }

    override suspend fun setKeypadModeOrder(order: List<KeypadContext>) {
        val normalized = (order + KeypadContext.entries).distinct()
        dataStore.edit { prefs ->
            prefs[KEY_KEYPAD_MODE_ORDER] = normalized.joinToString(",") { it.name }
        }
    }

    override suspend fun setDisabledKeypadModes(disabled: Set<KeypadContext>) {
        val sanitized = if (disabled.size >= KeypadContext.entries.size) {
            disabled - KeypadContext.SCIENTIFIC
        } else {
            disabled
        }
        dataStore.edit { prefs ->
            prefs[KEY_DISABLED_KEYPAD_MODES] = sanitized.joinToString(",") { it.name }
        }
    }

    override suspend fun setShowUndoRedoButtons(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SHOW_UNDO_REDO] = enabled }
    }

    override suspend fun setShowCopyPasteButtons(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SHOW_COPY_PASTE] = enabled }
    }

    override suspend fun setShowFormulaLatexCopyButton(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SHOW_FORMULA_LATEX_COPY] = enabled }
    }

    override suspend fun setPrefillGraphExamples(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_PREFILL_GRAPH_EXAMPLES] = enabled }
    }

    override suspend fun setAdaptAppIconToTheme(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ADAPT_APP_ICON] = enabled }
    }

    override suspend fun setManualAppIconAlias(aliasName: String?) {
        dataStore.edit { prefs ->
            if (aliasName.isNullOrBlank()) {
                prefs.remove(KEY_MANUAL_APP_ICON_ALIAS)
            } else {
                prefs[KEY_MANUAL_APP_ICON_ALIAS] = aliasName
            }
        }
    }

    override suspend fun setDeveloperMenuUnlocked(unlocked: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_DEVELOPER_MENU_UNLOCKED] = unlocked }
    }

    override suspend fun setShowGraphDebugOverlay(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SHOW_GRAPH_DEBUG_OVERLAY] = enabled }
    }

    override suspend fun setUseLatexFontForFormulas(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_USE_LATEX_FONT_FOR_FORMULAS] = enabled }
    }

    override suspend fun setDisplayPrecision(config: DisplayPrecisionConfig) {
        dataStore.edit { prefs -> prefs[KEY_DISPLAY_PRECISION] = config.toStorageString() }
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setFontFamily(fontFamily: AppFontFamily) {
        dataStore.edit { prefs -> prefs[KEY_FONT_FAMILY] = fontFamily.name }
    }

    override suspend fun setCustomFont(path: String, displayName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CUSTOM_FONT_PATH] = path
            prefs[KEY_CUSTOM_FONT_NAME] = displayName
            prefs[KEY_FONT_FAMILY] = AppFontFamily.CUSTOM.name
        }
    }

    override suspend fun setFavoriteFormulaIds(ids: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_FAVORITE_FORMULAS] = ids.filter { it.isNotBlank() }.joinToString(",")
        }
    }

    override suspend fun setRecentFormulaIds(ids: List<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_RECENT_FORMULAS] = ids.filter { it.isNotBlank() }.distinct().take(5).joinToString(",")
        }
    }

    override suspend fun resetToDefaults() {
        dataStore.edit { prefs -> prefs.clear() }
    }

    private companion object {
        val KEY_PALETTE_MODE = stringPreferencesKey("palette_mode")
        val KEY_APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val KEY_CONTRAST_LEVEL = stringPreferencesKey("contrast_level")
        val KEY_SURFACE_TINT_STRENGTH = floatPreferencesKey("surface_tint_strength")
        val KEY_CLASSIC_DESTRUCTIVE_COLORS = booleanPreferencesKey("classic_destructive_colors")
        val KEY_CORNER_ROUNDNESS = floatPreferencesKey("corner_roundness")
        val KEY_MOTION_BOUNCE = stringPreferencesKey("motion_bounce")
        val KEY_SHOW_BORDERS = booleanPreferencesKey("show_key_borders")
        val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEY_LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val KEY_NUMBER_FORMAT = stringPreferencesKey("number_format_style")
        val KEY_MULTIPLICATION_SIGN = stringPreferencesKey("multiplication_sign_style")
        val KEY_PERCENTAGE_MODE = stringPreferencesKey("percentage_mode")
        val KEY_TAB_ORDER = stringPreferencesKey("tab_order")
        val KEY_DISABLED_TABS = stringPreferencesKey("disabled_tabs")
        val KEY_KEYPAD_MODE_ORDER = stringPreferencesKey("keypad_mode_order")
        val KEY_DISABLED_KEYPAD_MODES = stringPreferencesKey("disabled_keypad_modes")
        val KEY_SHOW_UNDO_REDO = booleanPreferencesKey("show_undo_redo_buttons")
        val KEY_SHOW_COPY_PASTE = booleanPreferencesKey("show_copy_paste_buttons")
        val KEY_SHOW_FORMULA_LATEX_COPY = booleanPreferencesKey("show_formula_latex_copy_button")
        val KEY_PREFILL_GRAPH_EXAMPLES = booleanPreferencesKey("prefill_graph_examples")
        val KEY_ADAPT_APP_ICON = booleanPreferencesKey("adapt_app_icon_to_theme")
        val KEY_MANUAL_APP_ICON_ALIAS = stringPreferencesKey("manual_app_icon_alias")
        val KEY_DEVELOPER_MENU_UNLOCKED = booleanPreferencesKey("developer_menu_unlocked")
        val KEY_SHOW_GRAPH_DEBUG_OVERLAY = booleanPreferencesKey("show_graph_debug_overlay")
        val KEY_USE_LATEX_FONT_FOR_FORMULAS = booleanPreferencesKey("use_latex_font_for_formulas")
        val KEY_PALETTE_STYLE = stringPreferencesKey("palette_style")
        val KEY_CUSTOM_SEED_HUE = floatPreferencesKey("custom_seed_hue")
        val KEY_CUSTOM_SEED_CHROMA = floatPreferencesKey("custom_seed_chroma")
        val KEY_KEY_COLOR_LAYOUT = stringPreferencesKey("key_color_layout")
        val KEY_HAPTIC_STYLE = stringPreferencesKey("haptic_style")
        val KEY_NEIGHBOR_RIPPLE_ENABLED = booleanPreferencesKey("neighbor_ripple_enabled")
        val KEY_DISPLAY_PRECISION = stringPreferencesKey("display_precision")
        val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val KEY_FONT_FAMILY = stringPreferencesKey("app_font_family")
        val KEY_CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val KEY_CUSTOM_FONT_NAME = stringPreferencesKey("custom_font_name")
        val KEY_FAVORITE_FORMULAS = stringPreferencesKey("favorite_formula_ids")
        val KEY_RECENT_FORMULAS = stringPreferencesKey("recent_formula_ids")
    }
}

class InMemoryThemePreferencesRepository(
    initial: UserThemePreferences = UserThemePreferences(),
) : ThemePreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferencesFlow: Flow<UserThemePreferences> = state.asStateFlow()

    override suspend fun setPaletteMode(mode: ThemePaletteMode) {
        state.update { it.copy(paletteMode = mode) }
    }

    override suspend fun setPaletteStyle(style: PaletteStyle) {
        state.update { it.copy(paletteStyle = style) }
    }

    override suspend fun setCustomSeedColor(hue: Float, chroma: Float) {
        state.update {
            it.copy(
                customSeedHue = hue.coerceIn(0f, 360f),
                customSeedChroma = chroma.coerceIn(0.25f, 1.0f),
            )
        }
    }

    override suspend fun setKeyColorLayout(layout: KeyColorLayout) {
        state.update { it.copy(keyColorLayout = layout) }
    }

    override suspend fun setHapticStyle(style: HapticStyle) {
        state.update { it.copy(hapticStyle = style) }
    }

    override suspend fun setNeighborRippleEnabled(enabled: Boolean) {
        state.update { it.copy(neighborRippleEnabled = enabled) }
    }

    override suspend fun setAppearanceMode(mode: ThemeAppearanceMode) {
        state.update { it.copy(appearanceMode = mode) }
    }

    override suspend fun setAmoledBlack(enabled: Boolean) {
        state.update { it.copy(amoledBlack = enabled) }
    }

    override suspend fun setContrastLevel(level: ThemeContrastLevel) {
        state.update { it.copy(contrastLevel = level) }
    }

    override suspend fun setSurfaceTintStrength(strength: Float) {
        state.update { it.copy(surfaceTintStrength = strength.coerceIn(0f, 1f)) }
    }

    override suspend fun setClassicDestructiveColors(enabled: Boolean) {
        state.update { it.copy(classicDestructiveColors = enabled) }
    }

    override suspend fun setCornerRoundness(roundness: Float) {
        state.update { it.copy(cornerRoundness = roundness.coerceIn(0.01f, 1.00f)) }
    }

    override suspend fun setMotionBounceMode(mode: MotionBounceMode) {
        state.update { it.copy(motionBounceMode = mode) }
    }

    override suspend fun setShowKeyBorders(enabled: Boolean) {
        state.update { it.copy(showKeyBorders = enabled) }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        state.update { it.copy(hapticsEnabled = enabled) }
    }

    override suspend fun setLanguageMode(mode: AppLanguageMode) {
        state.update { it.copy(languageMode = mode) }
    }

    override suspend fun setNumberFormatStyle(style: NumberFormatStyle) {
        state.update { it.copy(numberFormatStyle = style) }
    }

    override suspend fun setMultiplicationSignStyle(style: MultiplicationSignStyle) {
        state.update { it.copy(multiplicationSignStyle = style) }
    }

    override suspend fun setPercentageMode(mode: PercentageMode) {
        state.update { it.copy(percentageMode = mode) }
    }

    override suspend fun setTabOrder(order: List<CalculatorFeature>) {
        val normalized = (order + CalculatorFeature.entries).distinct()
        state.update { it.copy(tabOrder = normalized) }
    }

    override suspend fun setDisabledTabs(disabled: Set<CalculatorFeature>) {
        val sanitized = disabled - CalculatorFeature.EXPRESSION
        state.update { it.copy(disabledTabs = sanitized) }
    }

    override suspend fun setKeypadModeOrder(order: List<KeypadContext>) {
        val normalized = (order + KeypadContext.entries).distinct()
        state.update { it.copy(keypadModeOrder = normalized) }
    }

    override suspend fun setDisabledKeypadModes(disabled: Set<KeypadContext>) {
        val sanitized = if (disabled.size >= KeypadContext.entries.size) {
            disabled - KeypadContext.SCIENTIFIC
        } else {
            disabled
        }
        state.update { it.copy(disabledKeypadModes = sanitized) }
    }

    override suspend fun setShowUndoRedoButtons(enabled: Boolean) {
        state.update { it.copy(showUndoRedoButtons = enabled) }
    }

    override suspend fun setShowCopyPasteButtons(enabled: Boolean) {
        state.update { it.copy(showCopyPasteButtons = enabled) }
    }

    override suspend fun setShowFormulaLatexCopyButton(enabled: Boolean) {
        state.update { it.copy(showFormulaLatexCopyButton = enabled) }
    }

    override suspend fun setPrefillGraphExamples(enabled: Boolean) {
        state.update { it.copy(prefillGraphExamples = enabled) }
    }

    override suspend fun setAdaptAppIconToTheme(enabled: Boolean) {
        state.update { it.copy(adaptAppIconToTheme = enabled) }
    }

    override suspend fun setManualAppIconAlias(aliasName: String?) {
        state.update { it.copy(manualAppIconAlias = aliasName?.takeIf { s -> s.isNotBlank() }) }
    }

    override suspend fun setDeveloperMenuUnlocked(unlocked: Boolean) {
        state.update { it.copy(developerMenuUnlocked = unlocked) }
    }

    override suspend fun setShowGraphDebugOverlay(enabled: Boolean) {
        state.update { it.copy(showGraphDebugOverlay = enabled) }
    }

    override suspend fun setUseLatexFontForFormulas(enabled: Boolean) {
        state.update { it.copy(useLatexFontForFormulas = enabled) }
    }

    override suspend fun setDisplayPrecision(config: DisplayPrecisionConfig) {
        state.update { it.copy(displayPrecision = config) }
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        state.update { it.copy(keepScreenOn = enabled) }
    }

    override suspend fun setFontFamily(fontFamily: AppFontFamily) {
        state.update { it.copy(fontFamily = fontFamily) }
    }

    override suspend fun setCustomFont(path: String, displayName: String) {
        state.update {
            it.copy(
                fontFamily = AppFontFamily.CUSTOM,
                customFontPath = path,
                customFontName = displayName,
            )
        }
    }

    override suspend fun setFavoriteFormulaIds(ids: Set<String>) {
        state.update { it.copy(favoriteFormulaIds = ids) }
    }

    override suspend fun setRecentFormulaIds(ids: List<String>) {
        state.update { it.copy(recentFormulaIds = ids.distinct().take(5)) }
    }

    override suspend fun resetToDefaults() {
        state.value = UserThemePreferences()
    }
}
