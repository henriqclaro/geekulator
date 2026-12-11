package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.model.AngleUnit
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.AppUpdateUiState
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CalculatorFeaturePlugin
import com.geekulator.app.domain.model.DefaultFeatureRegistry
import com.geekulator.app.domain.model.DisplayPrecisionConfig
import com.geekulator.app.domain.model.HapticStyle
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.ResultDisclosureMode
import com.geekulator.app.domain.model.SymbolicAction
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemeContrastLevel
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UnitCategory
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ui.components.ArgumentSlotSpan
import com.geekulator.app.ui.components.ContextualFunctionStrip
import com.geekulator.app.ui.components.DerivativeBuilderPanel
import com.geekulator.app.ui.components.ExpressiveKeypad
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.HistoryTopSheet
import com.geekulator.app.ui.components.IntegralBuilderPanel
import com.geekulator.app.ui.components.MathAutocompleteCandidate
import com.geekulator.app.ui.components.MathSymbolCatalog
import com.geekulator.app.ui.components.MoreSymbolsBottomSheet
import com.geekulator.app.ui.components.PersistentScientificSidePanel
import com.geekulator.app.ui.components.RichMathEditor
import com.geekulator.app.ui.components.SavedVariablesBottomSheet
import com.geekulator.app.ui.components.SeriesBuilderPanel
import com.geekulator.app.ui.components.SettingsBottomSheet
import com.geekulator.app.ui.features.converter.ConverterScreen
import com.geekulator.app.ui.features.formulas.FormulasCallbacks
import com.geekulator.app.ui.features.formulas.FormulasScreen
import com.geekulator.app.ui.features.graphing.GraphingWorkspaceScreen
import com.geekulator.app.ui.features.matrix.MatrixWorkspaceScreen
import com.geekulator.app.ui.features.statistics.StatisticsWorkspaceScreen
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TOOLBAR_AUTO_COLLAPSE_MS = 3_000L
private const val INTEGRAL_TEMPLATE_TRIGGER = "∫(|, )  dx"
private const val INTEGRAL_INDEF_TRIGGER = "∫ | dx"
private const val DERIVATIVE_SYM_TRIGGER = "d/dx(|)"
private const val DERIVATIVE_POINT_TRIGGER = "d/dx(|) | x = "
private const val SUM_TEMPLATE_TRIGGER = "∑(k = |, ) "
private const val PROD_TEMPLATE_TRIGGER = "∏(k = |, ) "

private enum class MathComposerMode {
    NONE,
    INTEGRAL,
    INTEGRAL_INDEFINITE,
    DERIVATIVE_POINT,
    DERIVATIVE_SYMBOLIC,
    SUMMATION,
    PRODUCT,
}

@Composable
fun CalculatorScreen(
    uiState: CalculatorUiState,
    themePreferences: UserThemePreferences,
    widthSizeClass: WindowWidthSizeClass,
    onInsertToken: (String, Boolean) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCommit: () -> Unit,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onNextArgumentSlot: () -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onCycleKeypadContext: () -> Unit,
    onSelectKeypadContext: (KeypadContext) -> Unit,
    onCycleAngleUnit: () -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    onSelectPaletteMode: (ThemePaletteMode) -> Unit,
    onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onReplaceExpression: (String) -> Unit,
    modifier: Modifier = Modifier,
    onToggleAmoledBlack: (Boolean) -> Unit = {},
    onSelectContrastLevel: (ThemeContrastLevel) -> Unit = {},
    onChangeSurfaceTintStrength: (Float) -> Unit = {},
    onToggleClassicDestructiveColors: (Boolean) -> Unit = {},
    onChangeCornerRoundness: (Float) -> Unit = {},
    onSelectMotionBounceMode: (MotionBounceMode) -> Unit = {},
    onToggleShowKeyBorders: (Boolean) -> Unit = {},
    onToggleHapticsEnabled: (Boolean) -> Unit = {},
    onToggleShowUndoRedoButtons: (Boolean) -> Unit = {},
    onToggleShowCopyPasteButtons: (Boolean) -> Unit = {},
    onToggleShowFormulaLatexCopyButton: (Boolean) -> Unit = {},
    onTogglePrefillGraphExamples: (Boolean) -> Unit = {},
    onToggleAdaptAppIconToTheme: (Boolean) -> Unit = {},
    onToggleUseLatexFontForFormulas: (Boolean) -> Unit = {},
    onSelectPaletteStyle: (PaletteStyle) -> Unit = {},
    onChangeCustomSeedColor: (Float, Float) -> Unit = { _, _ -> },
    onSelectKeyColorLayout: (KeyColorLayout) -> Unit = {},
    onSelectHapticStyle: (HapticStyle) -> Unit = {},
    onToggleNeighborRippleEnabled: (Boolean) -> Unit = {},
    onSelectDisplayPrecision: (DisplayPrecisionConfig) -> Unit = {},
    onToggleKeepScreenOn: (Boolean) -> Unit = {},
    onSelectFontFamily: (AppFontFamily) -> Unit = {},
    onImportCustomFont: () -> Unit = {},
    onExportSessionBackup: (Boolean) -> Unit = {},
    onImportSessionBackup: () -> Unit = {},
    onSelectLanguageMode: (AppLanguageMode) -> Unit = {},
    onSelectNumberFormatStyle: (NumberFormatStyle) -> Unit = {},
    onSelectMultiplicationSignStyle: (MultiplicationSignStyle) -> Unit = {},
    onSelectPercentageMode: (PercentageMode) -> Unit = {},
    onReorderTabs: (List<CalculatorFeature>) -> Unit = {},
    onToggleTabEnabled: (CalculatorFeature, Boolean) -> Unit = { _, _ -> },
    onReorderKeypadModes: (List<KeypadContext>) -> Unit = {},
    onToggleKeypadModeEnabled: (KeypadContext, Boolean) -> Unit = { _, _ -> },
    onResetThemeDefaults: () -> Unit = {},
    updateUiState: AppUpdateUiState = AppUpdateUiState.Idle,
    onOpenGitHub: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onDownloadOrInstallUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onUnlockDeveloperMenu: () -> Unit = {},
    onOpenDeveloperOptions: () -> Unit = {},
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit = {},
    onConvertUnit: (String) -> Unit = {},
    onSymbolicAction: (SymbolicAction) -> Unit = {},
    onSendCommittedResultToInput: () -> Unit = {},
    onCopyCommittedResultAsLatex: () -> Unit = {},
    onExplainCommittedExpression: ((com.geekulator.app.domain.model.StepTraceResult) -> Unit) -> Unit = {},
    onExplainActiveFormula: ((com.geekulator.app.domain.model.StepTraceResult) -> Unit) -> Unit = {},
    onExecuteDirectExpression: (String) -> Unit = {},
    onPlotViewportChanged: (Viewport2D, Long) -> Unit = { _, _ -> },
    onPlotFunctionsChanged: (List<String>) -> Unit = {},
    onResetPlotViewport: () -> Unit = {},
    onSelectPlotFeature: (PlotFeaturePoint?) -> Unit = {},
    onToggleDerivativeOverlay: (Int) -> Unit = {},
    onPlotParameterChanged: (String, Double, Boolean) -> Unit = { _, _, _ -> },
    onTogglePlotArea: (Int) -> Unit = {},
    onUpdatePlotAreaBounds: (Double, Double) -> Unit = { _, _ -> },
    onTogglePlotDomainEditor: (Int) -> Unit = {},
    onUpdatePlotDomain: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onSetPlotCurveColor: (Int, Int) -> Unit = { _, _ -> },
    onSetPlotCurveLineStyle: (Int, Int) -> Unit = { _, _ -> },
    onShiftPlotRowMetadataAfterRemoval: (Int) -> Unit = {},
    onSelectAngleUnit: (AngleUnit) -> Unit = {},
    onEvaluateFunctionTable: (String, Double, Double, Int, (com.geekulator.app.domain.model.FunctionTableResult) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onSendGraphValueToInput: (String) -> Unit = {},
    onDecomposeMatrixLu: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixLuDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeMatrixQr: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixQrDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeMatrixSvd: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixSvdAnalysis) -> Unit) -> Unit = { _, _, _, _ -> },
    onPlotExpressionInGraphing: (String) -> Unit = {},
    onUpdateStatsRows: (List<Pair<String, String>>) -> Unit = {},
    onImportStatsDataset: (String) -> Boolean = { false },
    onSelectRegressionKind: (RegressionKind) -> Unit = {},
    onSetRegressionDegree: (Int) -> Unit = {},
    onUpdateDistribution: (DistributionKind, String, String, String) -> Unit = { _, _, _, _ -> },
    onConverterSelectCategory: (UnitCategory) -> Unit = {},
    onConverterSelectFromUnit: (String) -> Unit = {},
    onConverterSelectToUnit: (String) -> Unit = {},
    onConverterSwapUnits: () -> Unit = {},
    onConverterInputToken: (String) -> Unit = {},
    onConverterCursorChanged: (Int) -> Unit = {},
    onConverterBackspace: () -> Unit = {},
    onConverterClear: () -> Unit = {},
    onConverterToggleSign: () -> Unit = {},
    onSendConvertedToExpression: (String, String) -> Unit = { _, _ -> },
    onConverterToggleFavorite: () -> Unit = {},
    onConverterApplyFavorite: (com.geekulator.app.domain.model.FavoriteConversionPair) -> Unit = {},
    formulasCallbacks: FormulasCallbacks = FormulasCallbacks(),
    registeredFeatures: List<CalculatorFeaturePlugin> = DefaultFeatureRegistry.builtInFeatures(),
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onPasteText: (String) -> Unit = {},
    onInsertHistoryResult: (String) -> Unit = {},
    onDeleteHistoryItem: (Long) -> Unit = {},
    onTogglePinHistoryItem: (Long) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onDeleteVariable: (String) -> Unit = {},
    onDeleteFunction: (String) -> Unit = {},
    onDefineSymbol: (String, (LocalizedError?) -> Unit) -> Unit = { _, cb -> cb(null) },
) {
    var showMoreSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showHistorySheet by rememberSaveable { mutableStateOf(false) }
    var showVariablesSheet by rememberSaveable { mutableStateOf(false) }
    var activeComposer by rememberSaveable { mutableStateOf(MathComposerMode.NONE) }

    val handleInsertToken: (String, Boolean) -> Unit = { token, consumeAlt ->
        when (token) {
            INTEGRAL_TEMPLATE_TRIGGER -> activeComposer = MathComposerMode.INTEGRAL
            INTEGRAL_INDEF_TRIGGER -> activeComposer = MathComposerMode.INTEGRAL_INDEFINITE
            DERIVATIVE_SYM_TRIGGER -> activeComposer = MathComposerMode.DERIVATIVE_SYMBOLIC
            DERIVATIVE_POINT_TRIGGER -> activeComposer = MathComposerMode.DERIVATIVE_POINT
            SUM_TEMPLATE_TRIGGER -> activeComposer = MathComposerMode.SUMMATION
            PROD_TEMPLATE_TRIGGER -> activeComposer = MathComposerMode.PRODUCT
            else -> onInsertToken(token, consumeAlt)
        }
    }

    val visibleFeatures = remember(
        registeredFeatures,
        themePreferences.tabOrder,
        themePreferences.disabledTabs,
    ) {
        themePreferences.orderedEnabledFeatures(registeredFeatures)
    }

    val argumentSlots = remember(uiState.expression) {
        MathSymbolCatalog.findArgumentSlots(uiState.expression)
    }
    var activeStepTrace by remember {
        mutableStateOf<Triple<String, List<com.geekulator.app.domain.model.SolutionStep>, Boolean>?>(null)
    }
    val triggerExpressionSteps: (() -> Unit)? = if (uiState.committedSteps.isNotEmpty()) {
        {
            activeStepTrace = Triple(uiState.expression.trim(), uiState.committedSteps, true)
        }
    } else {
        null
    }
    val wiredFormulasCallbacks = remember(formulasCallbacks, uiState.formulas.activeFormulaId) {
        formulasCallbacks.copy(
            onExplainFormula = {
                val activeFormula = uiState.formulas.allFormulas.find {
                    it.id == uiState.formulas.activeFormulaId
                }
                val subtitle = activeFormula?.canonicalPretty.orEmpty()
                onExplainActiveFormula { res ->
                    if (res.ok && res.steps.isNotEmpty()) {
                        activeStepTrace = Triple(subtitle, res.steps, false)
                    }
                }
            },
        )
    }
    val autocompleteSuggestions = remember(uiState.expression, uiState.cursorPosition) {
        MathSymbolCatalog.matchingAutocomplete(uiState.expression, uiState.cursorPosition)
    }

    val keyboardFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(uiState.activeFeature, showMoreSheet, showSettingsSheet, showHistorySheet, showVariablesSheet) {
        if (uiState.activeFeature == CalculatorFeature.EXPRESSION &&
            !showMoreSheet && !showSettingsSheet && !showHistorySheet && !showVariablesSheet
        ) {
            runCatching { keyboardFocusRequester.requestFocus() }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(keyboardFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (uiState.activeFeature != CalculatorFeature.EXPRESSION ||
                    showMoreSheet || showSettingsSheet || showHistorySheet || showVariablesSheet ||
                    activeComposer != MathComposerMode.NONE
                ) {
                    return@onPreviewKeyEvent false
                }
                if (keyEvent.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                val ctrl = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                if (ctrl) {
                    return@onPreviewKeyEvent when (keyEvent.key) {
                        androidx.compose.ui.input.key.Key.Z -> {
                            if (keyEvent.isShiftPressed) onRedo() else onUndo()
                            true
                        }
                        androidx.compose.ui.input.key.Key.Y -> {
                            onRedo()
                            true
                        }
                        else -> false
                    }
                }
                when (keyEvent.key) {
                    androidx.compose.ui.input.key.Key.Enter,
                    androidx.compose.ui.input.key.Key.NumPadEnter,
                    -> {
                        onCommit()
                        true
                    }
                    androidx.compose.ui.input.key.Key.Backspace -> {
                        onBackspace()
                        true
                    }
                    androidx.compose.ui.input.key.Key.Delete,
                    androidx.compose.ui.input.key.Key.Escape,
                    -> {
                        onClear()
                        true
                    }
                    androidx.compose.ui.input.key.Key.DirectionLeft -> {
                        onCursorChange((uiState.cursorPosition - 1).coerceAtLeast(0))
                        true
                    }
                    androidx.compose.ui.input.key.Key.DirectionRight -> {
                        onCursorChange((uiState.cursorPosition + 1).coerceAtMost(uiState.expression.length))
                        true
                    }
                    else -> {
                        val unicode = keyEvent.nativeKeyEvent.unicodeChar
                        if (unicode > 0) {
                            val ch = unicode.toChar()
                            when {
                                ch.isDigit() || ch in "+-*/^().,;%=!_" || ch.isLetter() -> {
                                    handleInsertToken(ch.toString(), false)
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
                }
            },
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (widthSizeClass == WindowWidthSizeClass.Compact) {
                CompactPortraitCalculatorLayout(
                    uiState = uiState,
                    argumentSlots = argumentSlots,
                    autocompleteSuggestions = autocompleteSuggestions,
                    activeComposer = activeComposer,
                    onDismissComposer = { activeComposer = MathComposerMode.NONE },
                    onInsertToken = handleInsertToken,
                    onBackspace = onBackspace,
                    onClear = onClear,
                    onCommit = onCommit,
                    onCursorChange = onCursorChange,
                    onSelectArgumentSlot = onSelectArgumentSlot,
                    onNextArgumentSlot = onNextArgumentSlot,
                    onApplyAutocomplete = onApplyAutocomplete,
                    onCycleKeypadContext = onCycleKeypadContext,
                    onSelectKeypadContext = onSelectKeypadContext,
                    onCycleAngleUnit = onCycleAngleUnit,
                    onSelectFeature = onSelectFeature,
                    onSelectDisclosureMode = onSelectDisclosureMode,
                    onConvertUnit = onConvertUnit,
                    onSymbolicAction = onSymbolicAction,
                    onSendCommittedResultToInput = onSendCommittedResultToInput,
                    onCopyCommittedResultAsLatex = onCopyCommittedResultAsLatex,
                    onShowSteps = triggerExpressionSteps,
                    onExecuteDirectExpression = onExecuteDirectExpression,
                    onPlotViewportChanged = onPlotViewportChanged,
                    onPlotFunctionsChanged = onPlotFunctionsChanged,
                    onResetPlotViewport = onResetPlotViewport,
                    onSelectPlotFeature = onSelectPlotFeature,
                    onToggleDerivativeOverlay = onToggleDerivativeOverlay,
                    onPlotParameterChanged = onPlotParameterChanged,
                    onTogglePlotArea = onTogglePlotArea,
                    onUpdatePlotAreaBounds = onUpdatePlotAreaBounds,
                    onTogglePlotDomainEditor = onTogglePlotDomainEditor,
                    onUpdatePlotDomain = onUpdatePlotDomain,
                    onSetPlotCurveColor = onSetPlotCurveColor,
                    onSetPlotCurveLineStyle = onSetPlotCurveLineStyle,
                    onShiftPlotRowMetadataAfterRemoval = onShiftPlotRowMetadataAfterRemoval,
                    onSelectAngleUnit = onSelectAngleUnit,
                        onEvaluateFunctionTable = onEvaluateFunctionTable,
                        onSendGraphValueToInput = onSendGraphValueToInput,
                    onDecomposeMatrixLu = onDecomposeMatrixLu,
                    onDecomposeMatrixQr = onDecomposeMatrixQr,
                    onDecomposeMatrixSvd = onDecomposeMatrixSvd,
                    onPlotExpressionInGraphing = onPlotExpressionInGraphing,
                    onUpdateStatsRows = onUpdateStatsRows,
                    onImportStatsDataset = onImportStatsDataset,
                    onSelectRegressionKind = onSelectRegressionKind,
                    onSetRegressionDegree = onSetRegressionDegree,
                    onUpdateDistribution = onUpdateDistribution,
                    onConverterSelectCategory = onConverterSelectCategory,
                    onConverterSelectFromUnit = onConverterSelectFromUnit,
                    onConverterSelectToUnit = onConverterSelectToUnit,
                    onConverterSwapUnits = onConverterSwapUnits,
                    onConverterInputToken = onConverterInputToken,
                    onConverterCursorChanged = onConverterCursorChanged,
                    onConverterBackspace = onConverterBackspace,
                    onConverterClear = onConverterClear,
                    onConverterToggleSign = onConverterToggleSign,
                    onSendConvertedToExpression = onSendConvertedToExpression,
                    onConverterToggleFavorite = onConverterToggleFavorite,
                    onConverterApplyFavorite = onConverterApplyFavorite,
                    formulasCallbacks = wiredFormulasCallbacks,
                    registeredFeatures = visibleFeatures,
                    onOpenMoreSheet = { showMoreSheet = true },
                    onOpenHistory = { showHistorySheet = true },
                    onOpenVariables = { showVariablesSheet = true },
                    onOpenSettings = { showSettingsSheet = true },
                    onSelectHistoryEntry = onReplaceExpression,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onPasteText = onPasteText,
                    onInsertHistoryResult = onInsertHistoryResult,
                    onDeleteHistoryItem = onDeleteHistoryItem,
                    onTogglePinHistoryItem = onTogglePinHistoryItem,
                    onClearHistory = onClearHistory,
                )
            } else {
                ExpandedLandscapeCalculatorLayout(
                    uiState = uiState,
                    argumentSlots = argumentSlots,
                    autocompleteSuggestions = autocompleteSuggestions,
                    activeComposer = activeComposer,
                    onDismissComposer = { activeComposer = MathComposerMode.NONE },
                    onInsertToken = handleInsertToken,
                    onBackspace = onBackspace,
                    onClear = onClear,
                    onCommit = onCommit,
                    onCursorChange = onCursorChange,
                    onSelectArgumentSlot = onSelectArgumentSlot,
                    onNextArgumentSlot = onNextArgumentSlot,
                    onApplyAutocomplete = onApplyAutocomplete,
                    onCycleKeypadContext = onCycleKeypadContext,
                    onSelectKeypadContext = onSelectKeypadContext,
                    onCycleAngleUnit = onCycleAngleUnit,
                    onSelectFeature = onSelectFeature,
                    onSelectDisclosureMode = onSelectDisclosureMode,
                    onConvertUnit = onConvertUnit,
                    onSymbolicAction = onSymbolicAction,
                    onSendCommittedResultToInput = onSendCommittedResultToInput,
                    onCopyCommittedResultAsLatex = onCopyCommittedResultAsLatex,
                    onShowSteps = triggerExpressionSteps,
                    onExecuteDirectExpression = onExecuteDirectExpression,
                    onPlotViewportChanged = onPlotViewportChanged,
                    onPlotFunctionsChanged = onPlotFunctionsChanged,
                    onResetPlotViewport = onResetPlotViewport,
                    onSelectPlotFeature = onSelectPlotFeature,
                    onToggleDerivativeOverlay = onToggleDerivativeOverlay,
                    onPlotParameterChanged = onPlotParameterChanged,
                    onTogglePlotArea = onTogglePlotArea,
                    onUpdatePlotAreaBounds = onUpdatePlotAreaBounds,
                    onTogglePlotDomainEditor = onTogglePlotDomainEditor,
                    onUpdatePlotDomain = onUpdatePlotDomain,
                    onSetPlotCurveColor = onSetPlotCurveColor,
                    onSetPlotCurveLineStyle = onSetPlotCurveLineStyle,
                    onShiftPlotRowMetadataAfterRemoval = onShiftPlotRowMetadataAfterRemoval,
                    onSelectAngleUnit = onSelectAngleUnit,
                        onEvaluateFunctionTable = onEvaluateFunctionTable,
                        onSendGraphValueToInput = onSendGraphValueToInput,
                    onDecomposeMatrixLu = onDecomposeMatrixLu,
                    onDecomposeMatrixQr = onDecomposeMatrixQr,
                    onDecomposeMatrixSvd = onDecomposeMatrixSvd,
                    onPlotExpressionInGraphing = onPlotExpressionInGraphing,
                    onUpdateStatsRows = onUpdateStatsRows,
                    onImportStatsDataset = onImportStatsDataset,
                    onSelectRegressionKind = onSelectRegressionKind,
                    onSetRegressionDegree = onSetRegressionDegree,
                    onUpdateDistribution = onUpdateDistribution,
                    onConverterSelectCategory = onConverterSelectCategory,
                    onConverterSelectFromUnit = onConverterSelectFromUnit,
                    onConverterSelectToUnit = onConverterSelectToUnit,
                    onConverterSwapUnits = onConverterSwapUnits,
                    onConverterInputToken = onConverterInputToken,
                    onConverterCursorChanged = onConverterCursorChanged,
                    onConverterBackspace = onConverterBackspace,
                    onConverterClear = onConverterClear,
                    onConverterToggleSign = onConverterToggleSign,
                    onSendConvertedToExpression = onSendConvertedToExpression,
                    onConverterToggleFavorite = onConverterToggleFavorite,
                    onConverterApplyFavorite = onConverterApplyFavorite,
                    formulasCallbacks = wiredFormulasCallbacks,
                    registeredFeatures = visibleFeatures,
                    onOpenMoreSheet = { showMoreSheet = true },
                    onOpenHistory = { showHistorySheet = true },
                    onOpenVariables = { showVariablesSheet = true },
                    onOpenSettings = { showSettingsSheet = true },
                    onSelectHistoryEntry = onReplaceExpression,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onPasteText = onPasteText,
                    onClearHistory = onClearHistory,
                )
            }

            // Top-anchored History Drawer (slides down from top + drag-up-to-dismiss)
            HistoryTopSheet(
                visible = showHistorySheet,
                historyEntries = uiState.committedHistory,
                onSelectEntry = onReplaceExpression,
                onClearHistory = onClearHistory,
                onDismiss = { showHistorySheet = false },
                modifier = Modifier.zIndex(4f),
            )
        }
    }

    if (showMoreSheet) {
        MoreSymbolsBottomSheet(
            onInsertSymbol = { token -> handleInsertToken(token, false) },
            onDismiss = { showMoreSheet = false },
        )
    }

    activeStepTrace?.let { (subtitle, steps, allowSend) ->
        com.geekulator.app.ui.components.StepByStepBottomSheet(
            steps = steps,
            subtitle = subtitle,
            onSendStepToInput = if (allowSend) onReplaceExpression else null,
            onDismiss = { activeStepTrace = null },
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            themePreferences = themePreferences,
            onSelectPaletteMode = onSelectPaletteMode,
            onSelectAppearanceMode = onSelectAppearanceMode,
            onToggleAmoledBlack = onToggleAmoledBlack,
            onSelectContrastLevel = onSelectContrastLevel,
            onChangeSurfaceTintStrength = onChangeSurfaceTintStrength,
            onToggleClassicDestructiveColors = onToggleClassicDestructiveColors,
            onChangeCornerRoundness = onChangeCornerRoundness,
            onSelectMotionBounceMode = onSelectMotionBounceMode,
            onToggleShowKeyBorders = onToggleShowKeyBorders,
            onToggleHapticsEnabled = onToggleHapticsEnabled,
            onToggleShowUndoRedoButtons = onToggleShowUndoRedoButtons,
            onToggleShowCopyPasteButtons = onToggleShowCopyPasteButtons,
            onToggleShowFormulaLatexCopyButton = onToggleShowFormulaLatexCopyButton,
            onTogglePrefillGraphExamples = onTogglePrefillGraphExamples,
            onToggleAdaptAppIconToTheme = onToggleAdaptAppIconToTheme,
            onToggleUseLatexFontForFormulas = onToggleUseLatexFontForFormulas,
            onSelectPaletteStyle = onSelectPaletteStyle,
            onChangeCustomSeedColor = onChangeCustomSeedColor,
            onSelectKeyColorLayout = onSelectKeyColorLayout,
            onSelectHapticStyle = onSelectHapticStyle,
            onToggleNeighborRippleEnabled = onToggleNeighborRippleEnabled,
            onSelectDisplayPrecision = onSelectDisplayPrecision,
            onToggleKeepScreenOn = onToggleKeepScreenOn,
            onSelectFontFamily = onSelectFontFamily,
            onImportCustomFont = onImportCustomFont,
            onExportSessionBackup = onExportSessionBackup,
            onImportSessionBackup = onImportSessionBackup,
            onSelectLanguageMode = onSelectLanguageMode,
            onSelectNumberFormatStyle = onSelectNumberFormatStyle,
            onSelectMultiplicationSignStyle = onSelectMultiplicationSignStyle,
            onSelectPercentageMode = onSelectPercentageMode,
            registeredFeatures = registeredFeatures,
            onReorderTabs = onReorderTabs,
            onToggleTabEnabled = onToggleTabEnabled,
            onReorderKeypadModes = onReorderKeypadModes,
            onToggleKeypadModeEnabled = onToggleKeypadModeEnabled,
            onResetDefaults = onResetThemeDefaults,
            updateUiState = updateUiState,
            onOpenGitHub = onOpenGitHub,
            onCheckForUpdates = onCheckForUpdates,
            onDownloadOrInstallUpdate = onDownloadOrInstallUpdate,
            onCancelUpdateDownload = onCancelUpdateDownload,
            onUnlockDeveloperMenu = onUnlockDeveloperMenu,
            onOpenDeveloperOptions = onOpenDeveloperOptions,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showVariablesSheet) {
        SavedVariablesBottomSheet(
            savedVariables = uiState.savedVariables,
            savedFunctions = uiState.savedFunctions,
            onInsertVariable = { varToken -> onInsertToken(varToken, false) },
            onDeleteVariable = onDeleteVariable,
            onDeleteFunction = onDeleteFunction,
            onDefineSymbol = onDefineSymbol,
            onDismiss = { showVariablesSheet = false },
        )
    }
}

@Composable
private fun CompactPortraitCalculatorLayout(
    uiState: CalculatorUiState,
    argumentSlots: List<ArgumentSlotSpan>,
    autocompleteSuggestions: List<MathAutocompleteCandidate>,
    activeComposer: MathComposerMode,
    onDismissComposer: () -> Unit,
    onInsertToken: (String, Boolean) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCommit: () -> Unit,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onNextArgumentSlot: () -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onCycleKeypadContext: () -> Unit,
    onSelectKeypadContext: (KeypadContext) -> Unit,
    onCycleAngleUnit: () -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit,
    onConvertUnit: (String) -> Unit,
    onSymbolicAction: (SymbolicAction) -> Unit,
    onSendCommittedResultToInput: () -> Unit,
    onCopyCommittedResultAsLatex: () -> Unit,
    onShowSteps: (() -> Unit)? = null,
    onExecuteDirectExpression: (String) -> Unit,
    onPlotViewportChanged: (Viewport2D, Long) -> Unit,
    onPlotFunctionsChanged: (List<String>) -> Unit,
    onResetPlotViewport: () -> Unit,
    onSelectPlotFeature: (PlotFeaturePoint?) -> Unit,
    onToggleDerivativeOverlay: (Int) -> Unit = {},
    onPlotParameterChanged: (String, Double, Boolean) -> Unit = { _, _, _ -> },
    onTogglePlotArea: (Int) -> Unit = {},
    onUpdatePlotAreaBounds: (Double, Double) -> Unit = { _, _ -> },
    onTogglePlotDomainEditor: (Int) -> Unit = {},
    onUpdatePlotDomain: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onSetPlotCurveColor: (Int, Int) -> Unit = { _, _ -> },
    onSetPlotCurveLineStyle: (Int, Int) -> Unit = { _, _ -> },
    onShiftPlotRowMetadataAfterRemoval: (Int) -> Unit = {},
    onSelectAngleUnit: (AngleUnit) -> Unit = {},
    onEvaluateFunctionTable: (String, Double, Double, Int, (com.geekulator.app.domain.model.FunctionTableResult) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onSendGraphValueToInput: (String) -> Unit = {},
    onDecomposeMatrixLu: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixLuDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeMatrixQr: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixQrDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeMatrixSvd: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixSvdAnalysis) -> Unit) -> Unit = { _, _, _, _ -> },
    onPlotExpressionInGraphing: (String) -> Unit = {},
    onUpdateStatsRows: (List<Pair<String, String>>) -> Unit,
    onImportStatsDataset: (String) -> Boolean = { false },
    onSelectRegressionKind: (RegressionKind) -> Unit,
    onSetRegressionDegree: (Int) -> Unit,
    onUpdateDistribution: (DistributionKind, String, String, String) -> Unit,
    onConverterSelectCategory: (UnitCategory) -> Unit,
    onConverterSelectFromUnit: (String) -> Unit,
    onConverterSelectToUnit: (String) -> Unit,
    onConverterSwapUnits: () -> Unit,
    onConverterInputToken: (String) -> Unit,
    onConverterCursorChanged: (Int) -> Unit,
    onConverterBackspace: () -> Unit,
    onConverterClear: () -> Unit,
    onConverterToggleSign: () -> Unit,
    onSendConvertedToExpression: (String, String) -> Unit,
    onConverterToggleFavorite: () -> Unit = {},
    onConverterApplyFavorite: (com.geekulator.app.domain.model.FavoriteConversionPair) -> Unit = {},
    formulasCallbacks: FormulasCallbacks,
    registeredFeatures: List<CalculatorFeaturePlugin>,
    onOpenMoreSheet: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectHistoryEntry: (String) -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onPasteText: (String) -> Unit = {},
    onInsertHistoryResult: (String) -> Unit = {},
    onDeleteHistoryItem: (Long) -> Unit = {},
    onTogglePinHistoryItem: (Long) -> Unit = {},
    onClearHistory: () -> Unit = {},
) {
    // Retracted by default so unused bottom space disappears; expands as an overlay over the keypad
    // and auto-retracts after 3 seconds OR on any touch/interaction outside the toolbar container.
    var isToolbarExpanded by rememberSaveable { mutableStateOf(false) }
    var toolbarInteractionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isToolbarExpanded, toolbarInteractionTick) {
        if (isToolbarExpanded) {
            delay(TOOLBAR_AUTO_COLLAPSE_MS)
            isToolbarExpanded = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 10.dp),
    ) {
        val dismissToolbarModifier = Modifier
            .fillMaxSize()
            .padding(bottom = 40.dp)
            .pointerInput(isToolbarExpanded) {
                if (!isToolbarExpanded) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    isToolbarExpanded = false
                }
            }

        // Main workspace sits above the compact 36.dp retracted capsule with minimal gap
        AnimatedContent(
            targetState = uiState.activeFeature,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.98f, animationSpec = tween(180))) togetherWith
                    fadeOut(tween(120))
            },
            label = "portrait_workspace_transition",
            modifier = dismissToolbarModifier,
        ) { feature ->
            when (feature) {
                CalculatorFeature.CONVERTER -> {
                    ConverterScreen(
                        state = uiState.converter,
                        onSelectCategory = onConverterSelectCategory,
                        onSelectFromUnit = onConverterSelectFromUnit,
                        onSelectToUnit = onConverterSelectToUnit,
                        onSwapUnits = onConverterSwapUnits,
                        onInputToken = onConverterInputToken,
                        onCursorChanged = onConverterCursorChanged,
                        onBackspace = onConverterBackspace,
                        onClear = onConverterClear,
                        onToggleSign = onConverterToggleSign,
                        onSendToExpression = onSendConvertedToExpression,
                        onToggleFavorite = onConverterToggleFavorite,
                        onApplyFavorite = onConverterApplyFavorite,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.MATRIX -> {
                    MatrixWorkspaceScreen(
                        resultValue = uiState.committedValue,
                        resultDisplay = uiState.committedDisplay,
                        error = uiState.error,
                        onExecuteExpression = onExecuteDirectExpression,
                        onDecomposeLu = onDecomposeMatrixLu,
                        onDecomposeQr = onDecomposeMatrixQr,
                        onDecomposeSvd = onDecomposeMatrixSvd,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.GRAPHING -> {
                    GraphingWorkspaceScreen(
                        state = uiState.graphing,
                        onViewportChanged = onPlotViewportChanged,
                        onFunctionsChanged = onPlotFunctionsChanged,
                        onResetViewport = onResetPlotViewport,
                        onSelectFeature = onSelectPlotFeature,
                        onToggleDerivativeOverlay = onToggleDerivativeOverlay,
                        onPlotParameterChanged = onPlotParameterChanged,
                        onTogglePlotArea = onTogglePlotArea,
                        onUpdatePlotAreaBounds = onUpdatePlotAreaBounds,
                        onTogglePlotDomainEditor = onTogglePlotDomainEditor,
                        onUpdatePlotDomain = onUpdatePlotDomain,
                        onSetPlotCurveColor = onSetPlotCurveColor,
                        onSetPlotCurveLineStyle = onSetPlotCurveLineStyle,
                        onShiftPlotRowMetadataAfterRemoval = onShiftPlotRowMetadataAfterRemoval,
                        onSelectAngleUnit = onSelectAngleUnit,
                        onEvaluateFunctionTable = onEvaluateFunctionTable,
                        onSendGraphValueToInput = onSendGraphValueToInput,
                        angleUnit = uiState.angleUnit,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.STATISTICS -> {
                    StatisticsWorkspaceScreen(
                        state = uiState.statistics,
                        onUpdateRows = onUpdateStatsRows,
                        onSelectRegressionKind = onSelectRegressionKind,
                        onSetRegressionDegree = onSetRegressionDegree,
                        onUpdateDistribution = onUpdateDistribution,
                        onImportDataset = onImportStatsDataset,
                        onPlotRegression = onPlotExpressionInGraphing,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.FORMULAS -> {
                    FormulasScreen(
                        state = uiState.formulas,
                        onSelectCategory = formulasCallbacks.onSelectCategory,
                        onSearchQueryChanged = formulasCallbacks.onSearchQueryChanged,
                        onOpenFormula = formulasCallbacks.onOpenFormula,
                        onCloseFormula = formulasCallbacks.onCloseFormula,
                        onSelectTargetVar = formulasCallbacks.onSelectTargetVar,
                        onSelectStandardForm = formulasCallbacks.onSelectStandardForm,
                        onFocusVar = formulasCallbacks.onFocusVar,
                        onCursorChanged = formulasCallbacks.onCursorChanged,
                        onKeypadToken = formulasCallbacks.onKeypadToken,
                        onKeypadBackspace = formulasCallbacks.onKeypadBackspace,
                        onKeypadClear = formulasCallbacks.onKeypadClear,
                        onToggleSign = formulasCallbacks.onToggleSign,
                        onUnitSelected = formulasCallbacks.onUnitSelected,
                        onSendToExpression = formulasCallbacks.onSendToExpression,
                        onToggleFavoriteFormula = formulasCallbacks.onToggleFavoriteFormula,
                        onExplainFormula = formulasCallbacks.onExplainFormula,
                        onOpenCreateCustomFormula = formulasCallbacks.onOpenCreateCustomFormula,
                        onOpenEditCustomFormula = formulasCallbacks.onOpenEditCustomFormula,
                        onCloseCustomFormulaEditor = formulasCallbacks.onCloseCustomFormulaEditor,
                        onCustomFormulaNameChanged = formulasCallbacks.onCustomFormulaNameChanged,
                        onCustomFormulaExpressionChanged = formulasCallbacks.onCustomFormulaExpressionChanged,
                        onCustomFormulaDisciplineSelected = formulasCallbacks.onCustomFormulaDisciplineSelected,
                        onCustomFormulaCategorySelected = formulasCallbacks.onCustomFormulaCategorySelected,
                        onCustomFormulaVarLabelChanged = formulasCallbacks.onCustomFormulaVarLabelChanged,
                        onCustomFormulaVarUnitChanged = formulasCallbacks.onCustomFormulaVarUnitChanged,
                        onSaveCustomFormula = formulasCallbacks.onSaveCustomFormula,
                        onDeleteCustomFormula = formulasCallbacks.onDeleteCustomFormula,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.EXPRESSION -> {
                    val coroutineScope = rememberCoroutineScope()
                    val morphDensity = LocalDensity.current
                    val historyProgress = remember {
                        Animatable(initialValue = 0f, visibilityThreshold = 0.0005f)
                    }
                    val morphSpring = remember {
                        spring<Float>(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 380f,
                            visibilityThreshold = 0.0005f,
                        )
                    }

                    // Back closes Math Composers (Integral, Derivative, Summation, Product)
                    BackHandler(enabled = activeComposer != MathComposerMode.NONE) {
                        onDismissComposer()
                    }

                    // Back retracts Portrait Morphing History Drawer completely (higher priority than composer)
                    // Launch on outer coroutineScope so enabled flipping false never cancels animateTo(0f)
                    BackHandler(enabled = historyProgress.value > 0.05f) {
                        coroutineScope.launch {
                            historyProgress.animateTo(0f, morphSpring)
                            historyProgress.snapTo(0f)
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val collapsedDisplayHeight = maxHeight * 0.36f
                        val expandedHistoryHeight = maxHeight * 0.86f
                        val morphRangePx = remember(collapsedDisplayHeight, expandedHistoryHeight, morphDensity) {
                            with(morphDensity) {
                                (expandedHistoryHeight - collapsedDisplayHeight).toPx().coerceAtLeast(1f)
                            }
                        }
                        val currentDisplayHeight = lerp(
                            collapsedDisplayHeight,
                            expandedHistoryHeight,
                            historyProgress.value.coerceIn(0f, 1f),
                        )

                        // Anchored keypad & contextual strip stay stationary underneath the morphing display
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Spacer(
                                modifier = Modifier
                                    .height(collapsedDisplayHeight)
                                    .fillMaxWidth(),
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = activeComposer == MathComposerMode.NONE,
                                enter = fadeIn(tween(150)) + androidx.compose.animation.expandVertically(),
                                exit = fadeOut(tween(110)) + androidx.compose.animation.shrinkVertically(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ContextualFunctionStrip(
                                    keypadContext = uiState.keypadContext,
                                    hasArgumentSlots = argumentSlots.isNotEmpty(),
                                    onNextSlot = onNextArgumentSlot,
                                    onInsertSymbol = { token -> onInsertToken(token, false) },
                                    onOpenMoreSheet = onOpenMoreSheet,
                                    modifier = Modifier
                                        .height(44.dp)
                                        .fillMaxWidth(),
                                )
                            }

                            AnimatedContent(
                                targetState = activeComposer,
                                transitionSpec = { expressiveContentTransform() },
                                label = "portrait_keypad_math_composer",
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) { composerMode ->
                                when (composerMode) {
                                    MathComposerMode.INTEGRAL,
                                    MathComposerMode.INTEGRAL_INDEFINITE,
                                    -> {
                                        IntegralBuilderPanel(
                                            initialIndefinite = composerMode == MathComposerMode.INTEGRAL_INDEFINITE,
                                            onConfirmInsert = { composed ->
                                                onInsertToken(composed, false)
                                                onDismissComposer()
                                            },
                                            onDismiss = onDismissComposer,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    MathComposerMode.DERIVATIVE_POINT,
                                    MathComposerMode.DERIVATIVE_SYMBOLIC,
                                    -> {
                                        DerivativeBuilderPanel(
                                            initialSymbolic = composerMode == MathComposerMode.DERIVATIVE_SYMBOLIC,
                                            onConfirmInsert = { composed ->
                                                onInsertToken(composed, false)
                                                onDismissComposer()
                                            },
                                            onDismiss = onDismissComposer,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    MathComposerMode.SUMMATION,
                                    MathComposerMode.PRODUCT,
                                    -> {
                                        SeriesBuilderPanel(
                                            isProduct = composerMode == MathComposerMode.PRODUCT,
                                            onConfirmInsert = { composed ->
                                                onInsertToken(composed, false)
                                                onDismissComposer()
                                            },
                                            onDismiss = onDismissComposer,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    MathComposerMode.NONE -> {
                                        ExpressiveKeypad(
                                            keypadContext = uiState.keypadContext,
                                            onInsertToken = onInsertToken,
                                            onCycleKeypadContext = onCycleKeypadContext,
                                            onSelectKeypadContext = onSelectKeypadContext,
                                            onClear = onClear,
                                            onBackspace = onBackspace,
                                            onCommit = onCommit,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }

                        // Dimmed scrim over keypad as the display container morphs downward into History
                        if (historyProgress.value > 0.001f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(1f)
                                    .background(
                                        MaterialTheme.colorScheme.scrim.copy(
                                            alpha = historyProgress.value.coerceIn(0f, 1f) * 0.45f,
                                        ),
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        coroutineScope.launch {
                                            historyProgress.animateTo(0f, morphSpring)
                                        }
                                    },
                            )
                        }

                        // Single morphing Surface: seamlessly stretches from Display -> History Drawer
                        RichMathEditor(
                            expression = uiState.expression,
                            cursorPosition = uiState.cursorPosition,
                            activeSlotRange = uiState.activeSlotRange,
                            previewValue = uiState.previewValue,
                            previewDisplay = uiState.previewDisplay,
                            previewExactRational = uiState.previewExactRational,
                            committedDisplay = uiState.committedDisplay,
                            committedExactRational = uiState.committedExactRational,
                            committedValue = uiState.committedValue,
                            committedAlternateDisplay = uiState.committedAlternateDisplay,
                            committedDisclosureMode = uiState.committedDisclosureMode,
                            error = uiState.error,
                            errorSpan = uiState.errorSpan,
                            angleUnit = uiState.angleUnit,
                            autocompleteSuggestions = autocompleteSuggestions,
                            argumentSlots = argumentSlots,
                            onCursorChange = onCursorChange,
                            onSelectArgumentSlot = onSelectArgumentSlot,
                            onApplyAutocomplete = onApplyAutocomplete,
                            onSelectDisclosureMode = onSelectDisclosureMode,
                            onConvertUnit = onConvertUnit,
                            onSymbolicAction = onSymbolicAction,
                            onSendCommittedResultToInput = onSendCommittedResultToInput,
                    onCopyCommittedResultAsLatex = onCopyCommittedResultAsLatex,
                            onShowSteps = onShowSteps,
                            onCycleAngleUnit = onCycleAngleUnit,
                            onOpenHistory = {
                                coroutineScope.launch {
                                    historyProgress.animateTo(1f, morphSpring)
                                }
                            },
                            onOpenVariables = onOpenVariables,
                            onOpenSettings = onOpenSettings,
                            canUndo = uiState.canUndo,
                            canRedo = uiState.canRedo,
                            onUndo = onUndo,
                            onRedo = onRedo,
                            onPasteText = onPasteText,
                            historyProgress = historyProgress.value,
                            historyEntries = uiState.committedHistory,
                            historyItems = uiState.historyItems,
                            onSelectHistoryEntry = onSelectHistoryEntry,
                            onInsertHistoryResult = onInsertHistoryResult,
                            onDeleteHistoryItem = onDeleteHistoryItem,
                            onTogglePinHistoryItem = onTogglePinHistoryItem,
                            onClearHistory = onClearHistory,
                            onCloseHistory = {
                                coroutineScope.launch {
                                    historyProgress.animateTo(0f, morphSpring)
                                    historyProgress.snapTo(0f)
                                }
                            },
                            onHistoryDragDelta = { deltaPx ->
                                coroutineScope.launch {
                                    val target = (historyProgress.value + deltaPx / morphRangePx)
                                        .coerceIn(0f, 1f)
                                    historyProgress.snapTo(target)
                                }
                            },
                            onHistoryDragEnd = { velocityY ->
                                coroutineScope.launch {
                                    val shouldOpen = when {
                                        velocityY > 600f -> true
                                        velocityY < -600f -> false
                                        else -> historyProgress.value > 0.30f
                                    }
                                    val target = if (shouldOpen) 1f else 0f
                                    historyProgress.animateTo(
                                        targetValue = target,
                                        animationSpec = morphSpring,
                                    )
                                    historyProgress.snapTo(target)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .zIndex(2f)
                                .fillMaxWidth()
                                .height(currentDisplayHeight),
                        )
                    }
                }
            }
        }

        // Retract expanded floating toolbar on system Back
        BackHandler(enabled = isToolbarExpanded) {
            isToolbarExpanded = false
        }

        // Floating Toolbar Dock: full-width bottom gesture strip so horizontal tab-switching swipe
        // and vertical expand/collapse work across the entire bottom bar container (not just the pill).
        val dockHaptic = LocalHapticFeedback.current
        val dockPrefs = LocalUserThemePreferences.current
        val dockDensity = LocalDensity.current
        val dockScrubStepPx = remember(dockDensity) { with(dockDensity) { 46.dp.toPx() } }
        val dockVerticalThresholdPx = remember(dockDensity) { with(dockDensity) { 18.dp.toPx() } }
        var dockHorizontalDragSum by remember { mutableFloatStateOf(0f) }
        var dockVerticalDragSum by remember { mutableFloatStateOf(0f) }
        val dockFeatures = registeredFeatures.ifEmpty { DefaultFeatureRegistry.builtInFeatures() }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .zIndex(2f)
                .pointerInput(uiState.activeFeature, isToolbarExpanded, dockPrefs.hapticsEnabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { dockHorizontalDragSum = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dockHorizontalDragSum += dragAmount
                            // Natural carousel physics: swiping left brings the next tab (+1),
                            // swiping right brings the previous tab (-1).
                            val stepCount = (-dockHorizontalDragSum / dockScrubStepPx).toInt()
                            if (stepCount != 0) {
                                dockHorizontalDragSum += stepCount * dockScrubStepPx
                                val curIdx = dockFeatures
                                    .indexOfFirst { it.feature == uiState.activeFeature }
                                    .coerceAtLeast(0)
                                val targetIdx = (curIdx + stepCount).coerceIn(0, dockFeatures.lastIndex)
                                if (targetIdx != curIdx) {
                                    if (dockPrefs.hapticsEnabled) {
                                        dockHaptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectFeature(dockFeatures[targetIdx].feature)
                                    toolbarInteractionTick++
                                }
                            }
                        },
                    )
                }
                .pointerInput(isToolbarExpanded, dockPrefs.hapticsEnabled) {
                    detectVerticalDragGestures(
                        onDragStart = { dockVerticalDragSum = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            dockVerticalDragSum += dragAmount
                            if (dockVerticalDragSum <= -dockVerticalThresholdPx && !isToolbarExpanded) {
                                change.consume()
                                isToolbarExpanded = true
                                toolbarInteractionTick++
                                dockVerticalDragSum = 0f
                                if (dockPrefs.hapticsEnabled) {
                                    dockHaptic.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                }
                            } else if (dockVerticalDragSum >= dockVerticalThresholdPx && isToolbarExpanded) {
                                change.consume()
                                isToolbarExpanded = false
                                toolbarInteractionTick++
                                dockVerticalDragSum = 0f
                                if (dockPrefs.hapticsEnabled) {
                                    dockHaptic.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            WorkspaceFloatingToolbar(
                activeFeature = uiState.activeFeature,
                registeredFeatures = registeredFeatures,
                isExpanded = isToolbarExpanded,
                onExpandedChange = { expanded ->
                    isToolbarExpanded = expanded
                    toolbarInteractionTick++
                },
                onSelectFeature = { feature ->
                    onSelectFeature(feature)
                    toolbarInteractionTick++
                },
            )
        }
    }
}

@Composable
private fun ExpandedLandscapeCalculatorLayout(
    uiState: CalculatorUiState,
    argumentSlots: List<ArgumentSlotSpan>,
    autocompleteSuggestions: List<MathAutocompleteCandidate>,
    activeComposer: MathComposerMode,
    onDismissComposer: () -> Unit,
    onInsertToken: (String, Boolean) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCommit: () -> Unit,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onNextArgumentSlot: () -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onCycleKeypadContext: () -> Unit,
    onSelectKeypadContext: (KeypadContext) -> Unit,
    onCycleAngleUnit: () -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit,
    onConvertUnit: (String) -> Unit,
    onSymbolicAction: (SymbolicAction) -> Unit,
    onSendCommittedResultToInput: () -> Unit,
    onCopyCommittedResultAsLatex: () -> Unit,
    onShowSteps: (() -> Unit)? = null,
    onExecuteDirectExpression: (String) -> Unit,
    onPlotViewportChanged: (Viewport2D, Long) -> Unit,
    onPlotFunctionsChanged: (List<String>) -> Unit,
    onResetPlotViewport: () -> Unit,
    onSelectPlotFeature: (PlotFeaturePoint?) -> Unit,
    onToggleDerivativeOverlay: (Int) -> Unit = {},
    onPlotParameterChanged: (String, Double, Boolean) -> Unit = { _, _, _ -> },
    onTogglePlotArea: (Int) -> Unit = {},
    onUpdatePlotAreaBounds: (Double, Double) -> Unit = { _, _ -> },
    onTogglePlotDomainEditor: (Int) -> Unit = {},
    onUpdatePlotDomain: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onSetPlotCurveColor: (Int, Int) -> Unit = { _, _ -> },
    onSetPlotCurveLineStyle: (Int, Int) -> Unit = { _, _ -> },
    onShiftPlotRowMetadataAfterRemoval: (Int) -> Unit = {},
    onSelectAngleUnit: (AngleUnit) -> Unit = {},
    onEvaluateFunctionTable: (String, Double, Double, Int, (com.geekulator.app.domain.model.FunctionTableResult) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onSendGraphValueToInput: (String) -> Unit = {},
    onDecomposeMatrixLu: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixLuDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeMatrixQr: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixQrDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeMatrixSvd: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixSvdAnalysis) -> Unit) -> Unit = { _, _, _, _ -> },
    onPlotExpressionInGraphing: (String) -> Unit = {},
    onUpdateStatsRows: (List<Pair<String, String>>) -> Unit,
    onImportStatsDataset: (String) -> Boolean = { false },
    onSelectRegressionKind: (RegressionKind) -> Unit,
    onSetRegressionDegree: (Int) -> Unit,
    onUpdateDistribution: (DistributionKind, String, String, String) -> Unit,
    onConverterSelectCategory: (UnitCategory) -> Unit,
    onConverterSelectFromUnit: (String) -> Unit,
    onConverterSelectToUnit: (String) -> Unit,
    onConverterSwapUnits: () -> Unit,
    onConverterInputToken: (String) -> Unit,
    onConverterCursorChanged: (Int) -> Unit,
    onConverterBackspace: () -> Unit,
    onConverterClear: () -> Unit,
    onConverterToggleSign: () -> Unit,
    onSendConvertedToExpression: (String, String) -> Unit,
    onConverterToggleFavorite: () -> Unit = {},
    onConverterApplyFavorite: (com.geekulator.app.domain.model.FavoriteConversionPair) -> Unit = {},
    formulasCallbacks: FormulasCallbacks,
    registeredFeatures: List<CalculatorFeaturePlugin>,
    onOpenMoreSheet: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectHistoryEntry: (String) -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onPasteText: (String) -> Unit = {},
    onInsertHistoryResult: (String) -> Unit = {},
    onDeleteHistoryItem: (Long) -> Unit = {},
    onTogglePinHistoryItem: (Long) -> Unit = {},
    onClearHistory: () -> Unit = {},
) {
    var isToolbarExpanded by rememberSaveable { mutableStateOf(false) }
    var toolbarInteractionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isToolbarExpanded, toolbarInteractionTick) {
        if (isToolbarExpanded) {
            delay(TOOLBAR_AUTO_COLLAPSE_MS)
            isToolbarExpanded = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        ) {
            PersistentScientificSidePanel(
                onInsertSymbol = { token -> onInsertToken(token, false) },
                hasArgumentSlots = argumentSlots.isNotEmpty(),
                onNextSlot = onNextArgumentSlot,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 42.dp),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(2f),
                contentAlignment = Alignment.BottomCenter,
            ) {
                BackHandler(enabled = isToolbarExpanded) {
                    isToolbarExpanded = false
                }
                WorkspaceFloatingToolbar(
                    activeFeature = uiState.activeFeature,
                    registeredFeatures = registeredFeatures,
                    isExpanded = isToolbarExpanded,
                    onExpandedChange = { expanded ->
                        isToolbarExpanded = expanded
                        toolbarInteractionTick++
                    },
                    onSelectFeature = { feature ->
                        onSelectFeature(feature)
                        toolbarInteractionTick++
                    },
                )
            }
        }

        val rightPaneModifier = Modifier
            .weight(0.58f)
            .fillMaxHeight()
            .padding(end = 12.dp, bottom = 8.dp)
            .pointerInput(isToolbarExpanded) {
                if (!isToolbarExpanded) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    isToolbarExpanded = false
                }
            }

        AnimatedContent(
            targetState = uiState.activeFeature,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.98f, animationSpec = tween(180))) togetherWith
                    fadeOut(tween(120))
            },
            label = "landscape_workspace_transition",
            modifier = rightPaneModifier,
        ) { feature ->
            when (feature) {
                CalculatorFeature.CONVERTER -> {
                    ConverterScreen(
                        state = uiState.converter,
                        onSelectCategory = onConverterSelectCategory,
                        onSelectFromUnit = onConverterSelectFromUnit,
                        onSelectToUnit = onConverterSelectToUnit,
                        onSwapUnits = onConverterSwapUnits,
                        onInputToken = onConverterInputToken,
                        onCursorChanged = onConverterCursorChanged,
                        onBackspace = onConverterBackspace,
                        onClear = onConverterClear,
                        onToggleSign = onConverterToggleSign,
                        onSendToExpression = onSendConvertedToExpression,
                        onToggleFavorite = onConverterToggleFavorite,
                        onApplyFavorite = onConverterApplyFavorite,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.MATRIX -> {
                    MatrixWorkspaceScreen(
                        resultValue = uiState.committedValue,
                        resultDisplay = uiState.committedDisplay,
                        error = uiState.error,
                        onExecuteExpression = onExecuteDirectExpression,
                        onDecomposeLu = onDecomposeMatrixLu,
                        onDecomposeQr = onDecomposeMatrixQr,
                        onDecomposeSvd = onDecomposeMatrixSvd,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.GRAPHING -> {
                    GraphingWorkspaceScreen(
                        state = uiState.graphing,
                        onViewportChanged = onPlotViewportChanged,
                        onFunctionsChanged = onPlotFunctionsChanged,
                        onResetViewport = onResetPlotViewport,
                        onSelectFeature = onSelectPlotFeature,
                        onToggleDerivativeOverlay = onToggleDerivativeOverlay,
                        onPlotParameterChanged = onPlotParameterChanged,
                        onTogglePlotArea = onTogglePlotArea,
                        onUpdatePlotAreaBounds = onUpdatePlotAreaBounds,
                        onTogglePlotDomainEditor = onTogglePlotDomainEditor,
                        onUpdatePlotDomain = onUpdatePlotDomain,
                        onSetPlotCurveColor = onSetPlotCurveColor,
                        onSetPlotCurveLineStyle = onSetPlotCurveLineStyle,
                        onShiftPlotRowMetadataAfterRemoval = onShiftPlotRowMetadataAfterRemoval,
                        onSelectAngleUnit = onSelectAngleUnit,
                        onEvaluateFunctionTable = onEvaluateFunctionTable,
                        onSendGraphValueToInput = onSendGraphValueToInput,
                        angleUnit = uiState.angleUnit,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.STATISTICS -> {
                    StatisticsWorkspaceScreen(
                        state = uiState.statistics,
                        onUpdateRows = onUpdateStatsRows,
                        onSelectRegressionKind = onSelectRegressionKind,
                        onSetRegressionDegree = onSetRegressionDegree,
                        onUpdateDistribution = onUpdateDistribution,
                        onImportDataset = onImportStatsDataset,
                        onPlotRegression = onPlotExpressionInGraphing,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.FORMULAS -> {
                    FormulasScreen(
                        state = uiState.formulas,
                        onSelectCategory = formulasCallbacks.onSelectCategory,
                        onSearchQueryChanged = formulasCallbacks.onSearchQueryChanged,
                        onOpenFormula = formulasCallbacks.onOpenFormula,
                        onCloseFormula = formulasCallbacks.onCloseFormula,
                        onSelectTargetVar = formulasCallbacks.onSelectTargetVar,
                        onSelectStandardForm = formulasCallbacks.onSelectStandardForm,
                        onFocusVar = formulasCallbacks.onFocusVar,
                        onCursorChanged = formulasCallbacks.onCursorChanged,
                        onKeypadToken = formulasCallbacks.onKeypadToken,
                        onKeypadBackspace = formulasCallbacks.onKeypadBackspace,
                        onKeypadClear = formulasCallbacks.onKeypadClear,
                        onToggleSign = formulasCallbacks.onToggleSign,
                        onUnitSelected = formulasCallbacks.onUnitSelected,
                        onSendToExpression = formulasCallbacks.onSendToExpression,
                        onToggleFavoriteFormula = formulasCallbacks.onToggleFavoriteFormula,
                        onExplainFormula = formulasCallbacks.onExplainFormula,
                        onOpenCreateCustomFormula = formulasCallbacks.onOpenCreateCustomFormula,
                        onOpenEditCustomFormula = formulasCallbacks.onOpenEditCustomFormula,
                        onCloseCustomFormulaEditor = formulasCallbacks.onCloseCustomFormulaEditor,
                        onCustomFormulaNameChanged = formulasCallbacks.onCustomFormulaNameChanged,
                        onCustomFormulaExpressionChanged = formulasCallbacks.onCustomFormulaExpressionChanged,
                        onCustomFormulaDisciplineSelected = formulasCallbacks.onCustomFormulaDisciplineSelected,
                        onCustomFormulaCategorySelected = formulasCallbacks.onCustomFormulaCategorySelected,
                        onCustomFormulaVarLabelChanged = formulasCallbacks.onCustomFormulaVarLabelChanged,
                        onCustomFormulaVarUnitChanged = formulasCallbacks.onCustomFormulaVarUnitChanged,
                        onSaveCustomFormula = formulasCallbacks.onSaveCustomFormula,
                        onDeleteCustomFormula = formulasCallbacks.onDeleteCustomFormula,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CalculatorFeature.EXPRESSION -> {
                    BackHandler(enabled = activeComposer != MathComposerMode.NONE) {
                        onDismissComposer()
                    }

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
            RichMathEditor(
                expression = uiState.expression,
                cursorPosition = uiState.cursorPosition,
                activeSlotRange = uiState.activeSlotRange,
                previewValue = uiState.previewValue,
                previewDisplay = uiState.previewDisplay,
                previewExactRational = uiState.previewExactRational,
                committedDisplay = uiState.committedDisplay,
                committedExactRational = uiState.committedExactRational,
                committedValue = uiState.committedValue,
                committedAlternateDisplay = uiState.committedAlternateDisplay,
                committedDisclosureMode = uiState.committedDisclosureMode,
                error = uiState.error,
                errorSpan = uiState.errorSpan,
                angleUnit = uiState.angleUnit,
                autocompleteSuggestions = autocompleteSuggestions,
                argumentSlots = argumentSlots,
                onCursorChange = onCursorChange,
                onSelectArgumentSlot = onSelectArgumentSlot,
                onApplyAutocomplete = onApplyAutocomplete,
                onSelectDisclosureMode = onSelectDisclosureMode,
                onConvertUnit = onConvertUnit,
                onSymbolicAction = onSymbolicAction,
                onSendCommittedResultToInput = onSendCommittedResultToInput,
                onCopyCommittedResultAsLatex = onCopyCommittedResultAsLatex,
                onShowSteps = onShowSteps,
                onCycleAngleUnit = onCycleAngleUnit,
                onOpenHistory = onOpenHistory,
                onOpenVariables = onOpenVariables,
                onOpenSettings = onOpenSettings,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                onUndo = onUndo,
                onRedo = onRedo,
                onPasteText = onPasteText,
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxWidth(),
            )

            ContextualFunctionStrip(
                keypadContext = uiState.keypadContext,
                hasArgumentSlots = argumentSlots.isNotEmpty(),
                onNextSlot = onNextArgumentSlot,
                onInsertSymbol = { token -> onInsertToken(token, false) },
                onOpenMoreSheet = onOpenMoreSheet,
                modifier = Modifier
                    .weight(0.10f)
                    .fillMaxWidth(),
            )

            AnimatedContent(
                targetState = activeComposer,
                transitionSpec = { expressiveContentTransform() },
                label = "landscape_keypad_math_composer",
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxWidth(),
            ) { composerMode ->
                when (composerMode) {
                    MathComposerMode.INTEGRAL,
                    MathComposerMode.INTEGRAL_INDEFINITE,
                    -> {
                        IntegralBuilderPanel(
                            initialIndefinite = composerMode == MathComposerMode.INTEGRAL_INDEFINITE,
                            onConfirmInsert = { composed ->
                                onInsertToken(composed, false)
                                onDismissComposer()
                            },
                            onDismiss = onDismissComposer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    MathComposerMode.DERIVATIVE_POINT,
                    MathComposerMode.DERIVATIVE_SYMBOLIC,
                    -> {
                        DerivativeBuilderPanel(
                            initialSymbolic = composerMode == MathComposerMode.DERIVATIVE_SYMBOLIC,
                            onConfirmInsert = { composed ->
                                onInsertToken(composed, false)
                                onDismissComposer()
                            },
                            onDismiss = onDismissComposer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    MathComposerMode.SUMMATION,
                    MathComposerMode.PRODUCT,
                    -> {
                        SeriesBuilderPanel(
                            isProduct = composerMode == MathComposerMode.PRODUCT,
                            onConfirmInsert = { composed ->
                                onInsertToken(composed, false)
                                onDismissComposer()
                            },
                            onDismiss = onDismissComposer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    MathComposerMode.NONE -> {
                        ExpressiveKeypad(
                            keypadContext = uiState.keypadContext,
                            onInsertToken = onInsertToken,
                            onCycleKeypadContext = onCycleKeypadContext,
                            onSelectKeypadContext = onSelectKeypadContext,
                            onClear = onClear,
                            onBackspace = onBackspace,
                            onCommit = onCommit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
                    }
                }
            }
        }
    }
}

/**
 * Retractable & Expandable Gesture-Driven FloatingToolbar (Apple Dynamic Capsule fluidity
 * paired with Material 3 Expressive geometry, colors, and critically damped motion).
 *
 * - Uses a unified centered `Row` inside a `Surface` capsule without `Modifier.animateContentSize()`
 *   so expansion and retraction stay 100% centered on screen (never drifting from a corner) and
 *   tab switching never double-bounces or clips the container.
 * - Retracted capsule state (`36.dp` height): displays ONLY the active workspace icon and the
 *   expansion chevron (`▴`).
 * - Expanded overlay state (`54.dp` height): overlaps the bottom of the keypad with symmetrical
 *   centering for all tab pills and the collapse indicator (`▾`), auto-retracting after 3 seconds
 *   of inactivity or immediately upon any touch outside the dock.
 */
@Composable
fun WorkspaceFloatingToolbar(
    activeFeature: CalculatorFeature,
    onSelectFeature: (CalculatorFeature) -> Unit,
    modifier: Modifier = Modifier,
    registeredFeatures: List<CalculatorFeaturePlugin> = DefaultFeatureRegistry.builtInFeatures(),
    isExpanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val density = LocalDensity.current

    var horizontalDragSum by remember { mutableFloatStateOf(0f) }
    var verticalDragSum by remember { mutableFloatStateOf(0f) }
    val scrubStepPx = remember(density) { with(density) { 46.dp.toPx() } }
    val verticalThresholdPx = remember(density) { with(density) { 18.dp.toPx() } }

    val features = registeredFeatures.ifEmpty { DefaultFeatureRegistry.builtInFeatures() }

    // Critically damped spring (DampingRatioNoBouncy) prevents overshoot clipping and double-bounce
    val layoutSpringDp = remember {
        spring<androidx.compose.ui.unit.Dp>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )
    }
    val layoutSpringIntSize = remember {
        spring<androidx.compose.ui.unit.IntSize>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )
    }

    val toolbarHeight by animateDpAsState(
        targetValue = if (isExpanded) 54.dp else 36.dp,
        animationSpec = layoutSpringDp,
        label = "floating_toolbar_height",
    )
    val outerHorizontalPad by animateDpAsState(
        targetValue = if (isExpanded) 6.dp else 8.dp,
        animationSpec = layoutSpringDp,
        label = "floating_toolbar_hpad",
    )

    val containerColor by animateColorAsState(
        targetValue = if (isExpanded) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 180),
        label = "toolbar_bg_color",
    )

    val expandDesc = stringResource(R.string.cd_toolbar_expand)
    val collapseDesc = stringResource(R.string.cd_toolbar_collapse)

    Surface(
        modifier = modifier
            .height(toolbarHeight)
            .then(
                if (!isExpanded) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onExpandedChange(true)
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (prefs.showKeyBorders) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = if (isExpanded) 0.45f else 0.25f,
                        ),
                        shape = PillShape,
                    )
                } else {
                    Modifier
                },
            )
            .pointerInput(features, activeFeature, isExpanded, prefs.hapticsEnabled) {
                if (features.size <= 1) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { horizontalDragSum = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        horizontalDragSum += dragAmount
                        val stepCount = (-horizontalDragSum / scrubStepPx).toInt()
                        if (stepCount != 0) {
                            horizontalDragSum += stepCount * scrubStepPx
                            val curIdx = features.indexOfFirst { it.feature == activeFeature }
                                .coerceAtLeast(0)
                            val targetIdx = (curIdx + stepCount).coerceIn(0, features.lastIndex)
                            if (targetIdx != curIdx) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectFeature(features[targetIdx].feature)
                            }
                        }
                    },
                )
            }
            .pointerInput(isExpanded, prefs.hapticsEnabled) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragSum = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        verticalDragSum += dragAmount
                        if (verticalDragSum <= -verticalThresholdPx && !isExpanded) {
                            change.consume()
                            onExpandedChange(true)
                            verticalDragSum = 0f
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        } else if (verticalDragSum >= verticalThresholdPx && isExpanded) {
                            change.consume()
                            onExpandedChange(false)
                            verticalDragSum = 0f
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                )
            },
        shape = PillShape,
        color = containerColor,
        tonalElevation = if (isExpanded) 4.dp else 2.dp,
    ) {
        // Unified centered row with zero fixed inter-item spacing: each slot owns its trailing
        // gap inside its AnimatedVisibility so retracted icons never snap closer on exit completion.
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = outerHorizontalPad),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            features.forEach { plugin ->
                val feature = plugin.feature
                val isSelected = feature == activeFeature
                val isTabVisible = isExpanded || isSelected

                androidx.compose.animation.AnimatedVisibility(
                    visible = isTabVisible,
                    enter = fadeIn(tween(150)) + expandHorizontally(
                        expandFrom = Alignment.CenterHorizontally,
                        animationSpec = layoutSpringIntSize,
                    ),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(
                        shrinkTowards = Alignment.CenterHorizontally,
                        animationSpec = layoutSpringIntSize,
                    ),
                ) {
                    val labelText = stringResource(plugin.labelResId)
                    val iconVector = plugin.icon
                    val itemDescription = if (isExpanded) {
                        stringResource(R.string.workspace_preview_label, labelText)
                    } else {
                        expandDesc
                    }

                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()

                    val pillBg by animateColorAsState(
                        targetValue = when {
                            !isExpanded -> Color.Transparent
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> Color.Transparent
                        },
                        animationSpec = tween(durationMillis = 160),
                        label = "nav_pill_bg",
                    )
                    val pillContent by animateColorAsState(
                        targetValue = when {
                            !isExpanded -> MaterialTheme.colorScheme.primary
                            isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 160),
                        label = "nav_pill_fg",
                    )
                    val tabHeight by animateDpAsState(
                        targetValue = if (isExpanded) 42.dp else 28.dp,
                        animationSpec = layoutSpringDp,
                        label = "nav_pill_height",
                    )
                    val tabHorizontalPad by animateDpAsState(
                        targetValue = when {
                            !isExpanded -> 5.dp
                            isSelected -> 14.dp
                            else -> 11.dp
                        },
                        animationSpec = layoutSpringDp,
                        label = "nav_pill_hpad",
                    )
                    val iconSize by animateDpAsState(
                        targetValue = if (isExpanded) 19.dp else 17.dp,
                        animationSpec = layoutSpringDp,
                        label = "nav_icon_size",
                    )
                    val trailingSlotGap by animateDpAsState(
                        targetValue = if (isExpanded) 4.dp else 2.dp,
                        animationSpec = layoutSpringDp,
                        label = "nav_slot_gap",
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .height(tabHeight)
                                .expressivePressScale(
                                    isPressed = isPressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                )
                                .clip(PillShape)
                                .background(pillBg)
                                .semantics {
                                    role = Role.Tab
                                    contentDescription = itemDescription
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    if (!isExpanded) {
                                        onExpandedChange(true)
                                    } else if (isSelected) {
                                        onExpandedChange(false)
                                    } else {
                                        onSelectFeature(feature)
                                    }
                                }
                                .padding(horizontal = tabHorizontalPad),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = pillContent,
                                modifier = Modifier.size(iconSize),
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = isExpanded && isSelected,
                                enter = fadeIn(tween(150)) + expandHorizontally(
                                    expandFrom = Alignment.Start,
                                    animationSpec = layoutSpringIntSize,
                                ),
                                exit = fadeOut(tween(110)) + shrinkHorizontally(
                                    shrinkTowards = Alignment.Start,
                                    animationSpec = layoutSpringIntSize,
                                ),
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = pillContent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 7.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(trailingSlotGap))
                    }
                }
            }

            // Compact dot page indicator visible only in retracted mode when multiple tabs are enabled
            androidx.compose.animation.AnimatedVisibility(
                visible = !isExpanded && features.size > 1,
                enter = fadeIn(tween(150)) + expandHorizontally(
                    expandFrom = Alignment.CenterHorizontally,
                    animationSpec = layoutSpringIntSize,
                ),
                exit = fadeOut(tween(110)) + shrinkHorizontally(
                    shrinkTowards = Alignment.CenterHorizontally,
                    animationSpec = layoutSpringIntSize,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onExpandedChange(true)
                        }
                        .padding(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    features.forEach { plugin ->
                        val isActive = plugin.feature == activeFeature
                        val dotWidth by animateDpAsState(
                            targetValue = if (isActive) 10.dp else 4.dp,
                            animationSpec = layoutSpringDp,
                            label = "toolbar_dot_width",
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
                            },
                            animationSpec = tween(160),
                            label = "toolbar_dot_color",
                        )
                        Box(
                            modifier = Modifier
                                .size(width = dotWidth, height = 4.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }
            }

            // Expand / Collapse indicator button: stays in the same trailing slot in both modes
            val toggleInteraction = remember { MutableInteractionSource() }
            val togglePressed by toggleInteraction.collectIsPressedAsState()
            val toggleSize by animateDpAsState(
                targetValue = if (isExpanded) 42.dp else 24.dp,
                animationSpec = layoutSpringDp,
                label = "toggle_btn_size",
            )
            val toggleIconSize by animateDpAsState(
                targetValue = if (isExpanded) 17.dp else 14.dp,
                animationSpec = layoutSpringDp,
                label = "toggle_icon_size",
            )
            val toggleBg by animateColorAsState(
                targetValue = if (isExpanded) {
                    MaterialTheme.colorScheme.surfaceContainer
                } else {
                    Color.Transparent
                },
                animationSpec = tween(durationMillis = 160),
                label = "toggle_btn_bg",
            )

            Box(
                modifier = Modifier
                    .size(toggleSize)
                    .expressivePressScale(
                        isPressed = togglePressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    )
                    .clip(CircleShape)
                    .background(toggleBg)
                    .semantics {
                        role = Role.Button
                        contentDescription = if (isExpanded) collapseDesc else expandDesc
                    }
                    .clickable(
                        interactionSource = toggleInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onExpandedChange(!isExpanded)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isExpanded) {
                        GeekulatorIcons.ChevronDown
                    } else {
                        GeekulatorIcons.ChevronUp
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(toggleIconSize),
                )
            }
        }
    }
}
