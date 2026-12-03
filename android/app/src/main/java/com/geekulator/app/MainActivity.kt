package com.geekulator.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekulator.app.di.CalculatorViewModelFactory
import com.geekulator.app.di.DefaultAppContainer
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.calculator.CalculatorScreen
import com.geekulator.app.ui.features.calculator.CalculatorUiState
import com.geekulator.app.ui.features.calculator.CalculatorViewModel
import com.geekulator.app.ui.features.formulas.FormulasCallbacks
import com.geekulator.app.ui.theme.GeekulatorTheme

class MainActivity : AppCompatActivity() {
    private val appContainer by lazy { DefaultAppContainer(applicationContext) }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val calculatorViewModel: CalculatorViewModel = viewModel(
                factory = CalculatorViewModelFactory(appContainer),
            )
            LaunchedEffect(Unit) {
                calculatorViewModel.syncSessionFromStorage()
            }
            val uiState by calculatorViewModel.uiState.collectAsState()
            val defaultTheme by calculatorViewModel.themePreferences.collectAsState()
            val themePreferences by calculatorViewModel.themePreferencesFlow.collectAsState(
                initial = defaultTheme,
            )

            GeekulatorTheme(themePreferences = themePreferences) {
                CalculatorScreen(
                    uiState = uiState,
                    themePreferences = themePreferences,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    onInsertToken = calculatorViewModel::onInsertToken,
                    onBackspace = calculatorViewModel::onBackspace,
                    onClear = calculatorViewModel::onClear,
                    onCommit = calculatorViewModel::onCommit,
                    onCursorChange = calculatorViewModel::onCursorChanged,
                    onSelectArgumentSlot = calculatorViewModel::onSelectArgumentSlot,
                    onNextArgumentSlot = calculatorViewModel::onNextArgumentSlot,
                    onApplyAutocomplete = calculatorViewModel::onApplyAutocomplete,
                    onCycleKeypadContext = calculatorViewModel::onCycleKeypadContext,
                    onSelectKeypadContext = calculatorViewModel::onSelectKeypadContext,
                    onCycleAngleUnit = calculatorViewModel::onCycleAngleUnit,
                    onSelectFeature = calculatorViewModel::onSelectFeature,
                    onSelectPaletteMode = calculatorViewModel::onSetPaletteMode,
                    onSelectAppearanceMode = calculatorViewModel::onSetAppearanceMode,
                    onReplaceExpression = calculatorViewModel::onExpressionChanged,
                    onToggleAmoledBlack = calculatorViewModel::onSetAmoledBlack,
                    onSelectContrastLevel = calculatorViewModel::onSetContrastLevel,
                    onChangeSurfaceTintStrength = calculatorViewModel::onSetSurfaceTintStrength,
                    onToggleClassicDestructiveColors = calculatorViewModel::onSetClassicDestructiveColors,
                    onChangeCornerRoundness = calculatorViewModel::onSetCornerRoundness,
                    onSelectMotionBounceMode = calculatorViewModel::onSetMotionBounceMode,
                    onToggleShowKeyBorders = calculatorViewModel::onSetShowKeyBorders,
                    onToggleHapticsEnabled = calculatorViewModel::onSetHapticsEnabled,
                    onToggleShowUndoRedoButtons = calculatorViewModel::onSetShowUndoRedoButtons,
                    onToggleShowCopyPasteButtons = calculatorViewModel::onSetShowCopyPasteButtons,
                    onSelectLanguageMode = { mode ->
                        calculatorViewModel.onSetLanguageMode(mode)
                        applyAppLanguage(mode)
                    },
                    onSelectNumberFormatStyle = calculatorViewModel::onSetNumberFormatStyle,
                    onSelectMultiplicationSignStyle = calculatorViewModel::onSetMultiplicationSignStyle,
                    onSelectPercentageMode = calculatorViewModel::onSetPercentageMode,
                    onReorderTabs = calculatorViewModel::onReorderTabs,
                    onToggleTabEnabled = calculatorViewModel::onToggleTabEnabled,
                    onReorderKeypadModes = calculatorViewModel::onReorderKeypadModes,
                    onToggleKeypadModeEnabled = calculatorViewModel::onToggleKeypadModeEnabled,
                    onResetThemeDefaults = {
                        calculatorViewModel.onResetThemeDefaults()
                        applyAppLanguage(AppLanguageMode.SYSTEM)
                    },
                    onSelectDisclosureMode = calculatorViewModel::onSelectDisclosureMode,
                    onConvertUnit = calculatorViewModel::onConvertCommittedUnit,
                    onSymbolicAction = calculatorViewModel::onSymbolicAction,
                    onExecuteDirectExpression = calculatorViewModel::onExecuteDirectExpression,
                    onPlotViewportChanged = calculatorViewModel::onPlotViewportChanged,
                    onPlotFunctionsChanged = calculatorViewModel::onPlotFunctionsChanged,
                    onResetPlotViewport = calculatorViewModel::onResetPlotViewport,
                    onSelectPlotFeature = calculatorViewModel::onSelectPlotFeature,
                    onUpdateStatsRows = calculatorViewModel::onUpdateStatsRows,
                    onSelectRegressionKind = calculatorViewModel::onSelectRegressionKind,
                    onSetRegressionDegree = calculatorViewModel::onSetRegressionDegree,
                    onUpdateDistribution = calculatorViewModel::onUpdateDistribution,
                    onConverterSelectCategory = calculatorViewModel::onConverterSelectCategory,
                    onConverterSelectFromUnit = calculatorViewModel::onConverterSelectFromUnit,
                    onConverterSelectToUnit = calculatorViewModel::onConverterSelectToUnit,
                    onConverterSwapUnits = calculatorViewModel::onConverterSwapUnits,
                    onConverterInputToken = calculatorViewModel::onConverterInputToken,
                    onConverterCursorChanged = calculatorViewModel::onConverterCursorChanged,
                    onConverterBackspace = calculatorViewModel::onConverterBackspace,
                    onConverterClear = calculatorViewModel::onConverterClear,
                    onConverterToggleSign = calculatorViewModel::onConverterToggleSign,
                    onSendConvertedToExpression = calculatorViewModel::onSendConvertedToExpression,
                    formulasCallbacks = FormulasCallbacks(
                        onSelectCategory = calculatorViewModel::onFormulasSelectCategory,
                        onSearchQueryChanged = calculatorViewModel::onFormulasSearchQueryChanged,
                        onOpenFormula = calculatorViewModel::onOpenFormula,
                        onCloseFormula = calculatorViewModel::onCloseFormula,
                        onSelectTargetVar = calculatorViewModel::onFormulaSelectTargetVar,
                        onFocusVar = calculatorViewModel::onFormulaFocusVar,
                        onCursorChanged = calculatorViewModel::onFormulaCursorChanged,
                        onKeypadToken = calculatorViewModel::onFormulaKeypadToken,
                        onKeypadBackspace = calculatorViewModel::onFormulaKeypadBackspace,
                        onKeypadClear = calculatorViewModel::onFormulaKeypadClear,
                        onToggleSign = calculatorViewModel::onFormulaToggleSign,
                        onUnitSelected = calculatorViewModel::onFormulaVarUnitSelected,
                        onSendToExpression = calculatorViewModel::onSendFormulaToExpression,
                    ),
                    registeredFeatures = appContainer.registeredFeatures,
                    onUndo = calculatorViewModel::onUndo,
                    onRedo = calculatorViewModel::onRedo,
                    onPasteText = calculatorViewModel::onPasteText,
                    onInsertHistoryResult = calculatorViewModel::onInsertHistoryResult,
                    onDeleteHistoryItem = calculatorViewModel::onDeleteHistoryItem,
                    onTogglePinHistoryItem = calculatorViewModel::onTogglePinHistoryItem,
                    onClearHistory = calculatorViewModel::onClearHistory,
                    onDeleteVariable = calculatorViewModel::onDeleteVariable,
                    onDeleteFunction = calculatorViewModel::onDeleteFunction,
                )
            }
        }
    }

    private fun applyAppLanguage(mode: AppLanguageMode) {
        val locales = if (mode.localeTag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(mode.localeTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}

@Preview(showBackground = true)
@Composable
private fun GeekulatorScreenPreview() {
    GeekulatorTheme {
        CalculatorScreen(
            uiState = CalculatorUiState(
                expression = "2(3+4)",
                cursorPosition = 6,
                previewDisplay = "14",
            ),
            themePreferences = UserThemePreferences(),
            widthSizeClass = WindowWidthSizeClass.Compact,
            onInsertToken = { _, _ -> },
            onBackspace = {},
            onClear = {},
            onCommit = {},
            onCursorChange = {},
            onSelectArgumentSlot = {},
            onNextArgumentSlot = {},
            onApplyAutocomplete = {},
            onCycleKeypadContext = {},
            onSelectKeypadContext = {},
            onCycleAngleUnit = {},
            onSelectFeature = {},
            onSelectPaletteMode = {},
            onSelectAppearanceMode = {},
            onReplaceExpression = {},
            modifier = Modifier,
        )
    }
}
