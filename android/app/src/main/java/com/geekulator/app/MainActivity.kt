package com.geekulator.app

import android.content.res.Configuration
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekulator.app.di.CalculatorViewModelFactory
import com.geekulator.app.di.DefaultAppContainer
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.components.AppTransitionOverlayReason
import com.geekulator.app.ui.components.FullscreenExpressiveLoadingOverlay
import com.geekulator.app.ui.features.calculator.CalculatorScreen
import com.geekulator.app.ui.features.calculator.CalculatorUiState
import com.geekulator.app.ui.features.calculator.CalculatorViewModel
import com.geekulator.app.ui.features.formulas.FormulasCallbacks
import com.geekulator.app.ui.theme.GeekulatorTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            val ioScope = rememberCoroutineScope()
            var transitionOverlayReason by remember {
                mutableStateOf<AppTransitionOverlayReason?>(null)
            }
            var transitionTargetLocaleTag by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(themePreferences.keepScreenOn) {
                if (themePreferences.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json"),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                ioScope.launch {
                    val ok = try {
                        val json = calculatorViewModel.exportSessionBackupJson()
                        withContext(Dispatchers.IO) {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(json.toByteArray(Charsets.UTF_8))
                            } != null
                        }
                    } catch (_: Exception) {
                        false
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(
                            if (ok) R.string.settings_backup_export_success else R.string.settings_backup_error,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                ioScope.launch {
                    val ok = try {
                        val raw = withContext(Dispatchers.IO) {
                            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                                ?.use { it.readText() }
                        }
                        if (raw != null) {
                            calculatorViewModel.importSessionBackupJson(raw)
                        } else {
                            false
                        }
                    } catch (_: Exception) {
                        false
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(
                            if (ok) R.string.settings_backup_import_success else R.string.settings_backup_error,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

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
                    onToggleShowFormulaLatexCopyButton = calculatorViewModel::onSetShowFormulaLatexCopyButton,
                    onToggleUseLatexFontForFormulas = calculatorViewModel::onSetUseLatexFontForFormulas,
                    onSelectPaletteStyle = calculatorViewModel::onSetPaletteStyle,
                    onChangeCustomSeedColor = calculatorViewModel::onSetCustomSeedColor,
                    onSelectKeyColorLayout = calculatorViewModel::onSetKeyColorLayout,
                    onSelectHapticStyle = calculatorViewModel::onSetHapticStyle,
                    onToggleNeighborRippleEnabled = calculatorViewModel::onSetNeighborRippleEnabled,
                    onSelectDisplayPrecision = calculatorViewModel::onSetDisplayPrecision,
                    onToggleKeepScreenOn = calculatorViewModel::onSetKeepScreenOn,
                    onSelectFontFamily = { font ->
                        ioScope.launch {
                            transitionOverlayReason = AppTransitionOverlayReason.FONT
                            delay(200L)
                            calculatorViewModel.onSetFontFamily(font)
                            delay(550L)
                            transitionOverlayReason = null
                        }
                    },
                    onExportSessionBackup = {
                        exportBackupLauncher.launch("geekulator-session.json")
                    },
                    onImportSessionBackup = {
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onSelectLanguageMode = { mode ->
                        ioScope.launch {
                            transitionTargetLocaleTag = mode.localeTag
                            transitionOverlayReason = AppTransitionOverlayReason.LANGUAGE
                            delay(240L)
                            calculatorViewModel.onSetLanguageMode(mode)
                            applyAppLanguage(mode)
                            delay(520L)
                            transitionOverlayReason = null
                        }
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
                    onImportStatsDataset = calculatorViewModel::onImportStatsDataset,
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
                        onSelectStandardForm = calculatorViewModel::onFormulaSelectStandardForm,
                        onFocusVar = calculatorViewModel::onFormulaFocusVar,
                        onCursorChanged = calculatorViewModel::onFormulaCursorChanged,
                        onKeypadToken = calculatorViewModel::onFormulaKeypadToken,
                        onKeypadBackspace = calculatorViewModel::onFormulaKeypadBackspace,
                        onKeypadClear = calculatorViewModel::onFormulaKeypadClear,
                        onToggleSign = calculatorViewModel::onFormulaToggleSign,
                        onUnitSelected = calculatorViewModel::onFormulaVarUnitSelected,
                        onSendToExpression = calculatorViewModel::onSendFormulaToExpression,
                        onToggleFavoriteFormula = calculatorViewModel::onToggleFavoriteFormula,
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

                FullscreenExpressiveLoadingOverlay(
                    reason = transitionOverlayReason,
                    targetLocaleTag = transitionTargetLocaleTag,
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val contentRoot = window.decorView.findViewById<ViewGroup>(android.R.id.content)
        val composeView = contentRoot?.getChildAt(0) as? ComposeView
        composeView?.dispatchConfigurationChanged(newConfig)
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
