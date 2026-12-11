package com.geekulator.app.ui.features.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geekulator.app.data.local.prefs.ConverterPreferencesRepository
import com.geekulator.app.data.local.prefs.InMemoryConverterPreferencesRepository
import com.geekulator.app.data.local.prefs.InMemoryThemePreferencesRepository
import com.geekulator.app.data.local.prefs.ThemePreferencesRepository
import com.geekulator.app.data.repository.InMemorySessionPersistenceRepository
import com.geekulator.app.data.repository.SessionBackupCodec
import com.geekulator.app.data.repository.SessionPersistenceRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.DisplayPrecisionConfig
import com.geekulator.app.domain.model.HapticStyle
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.domain.model.FormulaVarInput
import com.geekulator.app.domain.model.HistoryRecord
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.PlotBatchResult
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
import com.geekulator.app.ui.components.MathAutocompleteCandidate
import com.geekulator.app.ui.components.MathSymbolCatalog
import com.geekulator.app.ui.components.unpackCursorTemplate
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CalculatorViewModel(
    private val engine: CalcEngineGateway,
    private val errorMapper: CalcErrorMapper = CalcErrorMapper(),
    private val evalDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val themePreferencesRepository: ThemePreferencesRepository =
        InMemoryThemePreferencesRepository(),
    private val converterPreferencesRepository: ConverterPreferencesRepository =
        InMemoryConverterPreferencesRepository(),
    private val sessionPersistenceRepository: SessionPersistenceRepository =
        InMemorySessionPersistenceRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalculatorUiState())
    val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

    private val _themePreferences = MutableStateFlow(UserThemePreferences())
    val themePreferences: StateFlow<UserThemePreferences> = _themePreferences.asStateFlow()
    val themePreferencesFlow = themePreferencesRepository.preferencesFlow

    private var evalJob: Job? = null
    private var disclosureJob: Job? = null
    private var plotJob: Job? = null
    private var plotInteractiveJob: Job? = null
    private var statsJob: Job? = null
    private var formulaEvalJob: Job? = null
    private var activeCancelToken: CancelToken? = null
    private var activePlotCancelToken: CancelToken? = null
    private var activeInteractivePlotToken: CancelToken? = null
    private var activeStatsCancelToken: CancelToken? = null
    private var activeFormulaCancelToken: CancelToken? = null
    private val requestGeneration = AtomicLong(0L)
    private val plotGeneration = AtomicLong(0L)
    private val interactivePlotGeneration = AtomicLong(0L)
    private val statsGeneration = AtomicLong(0L)
    private val formulaGeneration = AtomicLong(0L)
    private var lastInteractivePlotStartMs: Long = 0L

    private data class ExpressionSnapshot(
        val expression: String,
        val cursorPosition: Int,
    )

    private val undoStack = ArrayDeque<ExpressionSnapshot>()
    private val redoStack = ArrayDeque<ExpressionSnapshot>()

    private fun pushUndoSnapshot(expression: String, cursorPosition: Int) {
        if (undoStack.lastOrNull()?.expression == expression) return
        undoStack.addLast(ExpressionSnapshot(expression, cursorPosition.coerceIn(0, expression.length)))
        while (undoStack.size > MAX_UNDO_HISTORY) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun syncSessionFromStorage() {
        viewModelScope.launch {
            val (restored, convPrefs) = withContext(evalDispatcher) {
                val savedTheme = themePreferencesRepository.preferencesFlow.first()
                _themePreferences.value = savedTheme
                engine.setPercentageMode(savedTheme.percentageMode)
                engine.setDisplayPrecision(savedTheme.displayPrecision.effectiveDigits)
                sessionPersistenceRepository.restoreIntoEngine(engine) to
                    converterPreferencesRepository.getSavedPreferences()
            }
            _uiState.update { state ->
                val enabledModes = _themePreferences.value.orderedEnabledKeypadContexts()
                val validContext = if (state.keypadContext in enabledModes) {
                    state.keypadContext
                } else {
                    enabledModes.first()
                }
                state.copy(
                    angleUnit = restored.angleUnit,
                    keypadContext = validContext,
                    committedHistory = restored.history.map { it.expression to it.resultDisplay },
                    historyItems = restored.history,
                    savedVariables = restored.variables,
                    savedFunctions = restored.functions,
                    graphing = if (restored.plottedFunctions.isNotEmpty()) {
                        state.graphing.copy(functions = restored.plottedFunctions)
                    } else {
                        state.graphing
                    },
                    statistics = if (restored.statRows.isNotEmpty()) {
                        state.statistics.copy(rows = restored.statRows)
                    } else {
                        state.statistics
                    },
                    converter = state.converter.copy(
                        category = convPrefs.category,
                        fromUnitId = convPrefs.fromUnitId,
                        toUnitId = convPrefs.toUnitId,
                        favoritePairs = convPrefs.favoritePairs,
                    ),
                )
            }
            recomputeConverterBatch()
        }
    }

    fun onExpressionChanged(newExpression: String) {
        updateExpressionInternal(
            newExpression = newExpression,
            newCursor = newExpression.length,
            newActiveSlot = MathSymbolCatalog.findArgumentSlots(newExpression)
                .firstOrNull()
                ?.range,
        )
    }

    fun onInsertToken(token: String, consumeSingleShotAlt: Boolean = false) {
        val _ignored = consumeSingleShotAlt
        val current = _uiState.value
        val expr = current.expression
        val slotRange = current.activeSlotRange

        val replaceStart: Int
        val replaceEndExclusive: Int
        if (slotRange != null &&
            !slotRange.isEmpty() &&
            slotRange.first >= 0 &&
            slotRange.last + 1 <= expr.length
        ) {
            replaceStart = slotRange.first
            replaceEndExclusive = slotRange.last + 1
        } else {
            val clamped = current.cursorPosition.coerceIn(0, expr.length)
            replaceStart = clamped
            replaceEndExclusive = clamped
        }

        val (cleanToken, cursorOffsetInToken) = unpackCursorTemplate(token)
        val updatedExpr = expr.substring(0, replaceStart) +
            cleanToken +
            expr.substring(replaceEndExclusive)

        val insertedLegacySlots = MathSymbolCatalog.findArgumentSlots(cleanToken)
            .filter { it.token.isNotEmpty() }
        val nextActiveSlot = if (insertedLegacySlots.isNotEmpty()) {
            val first = insertedLegacySlots.first()
            (replaceStart + first.startIndex) until (replaceStart + first.endExclusive)
        } else {
            null
        }
        val finalCursor = nextActiveSlot?.let { it.last + 1 } ?: (replaceStart + cursorOffsetInToken)

        updateExpressionInternal(
            newExpression = updatedExpr,
            newCursor = finalCursor,
            newActiveSlot = nextActiveSlot,
        )
    }

    fun onBackspace() {
        val current = _uiState.value
        val expr = current.expression
        if (expr.isEmpty()) return

        val slotRange = current.activeSlotRange
        if (slotRange != null &&
            slotRange.first >= 0 &&
            slotRange.last + 1 <= expr.length
        ) {
            val updated = expr.substring(0, slotRange.first) +
                expr.substring(slotRange.last + 1)
            updateExpressionInternal(
                newExpression = updated,
                newCursor = slotRange.first,
                newActiveSlot = null,
            )
            return
        }

        val cursor = current.cursorPosition.coerceIn(0, expr.length)
        if (cursor <= 0) return
        val updated = expr.substring(0, cursor - 1) + expr.substring(cursor)
        updateExpressionInternal(
            newExpression = updated,
            newCursor = cursor - 1,
            newActiveSlot = null,
        )
    }

    fun onCursorChanged(newCursorPosition: Int) {
        _uiState.update { state ->
            state.copy(
                cursorPosition = newCursorPosition.coerceIn(0, state.expression.length),
                activeSlotRange = null,
            )
        }
    }

    fun onSelectArgumentSlot(slot: ArgumentSlotSpan) {
        _uiState.update { state ->
            val clampedEnd = slot.endExclusive.coerceIn(0, state.expression.length)
            state.copy(
                cursorPosition = clampedEnd,
                activeSlotRange = if (slot.token.isNotEmpty()) slot.range else null,
            )
        }
    }

    fun onNextArgumentSlot() {
        val current = _uiState.value
        val nextSlot = MathSymbolCatalog.findNextArgumentSlot(
            expression = current.expression,
            currentSelection = current.activeSlotRange,
            cursorPosition = current.cursorPosition,
        ) ?: return
        onSelectArgumentSlot(nextSlot)
    }

    fun onApplyAutocomplete(candidate: MathAutocompleteCandidate) {
        val current = _uiState.value
        val expr = current.expression
        val prefixMatch = MathSymbolCatalog.extractAutocompletePrefix(
            expression = expr,
            cursorPosition = current.cursorPosition,
        )
        val replaceStart = prefixMatch?.second?.first
            ?: current.cursorPosition.coerceIn(0, expr.length)
        val replaceEnd = prefixMatch?.second?.let { it.last + 1 }
            ?: current.cursorPosition.coerceIn(0, expr.length)

        val (cleanTemplate, cursorOffset) = unpackCursorTemplate(candidate.insertTemplate)
        val updatedExpr = expr.substring(0, replaceStart) +
            cleanTemplate +
            expr.substring(replaceEnd)
        val templateSlots = MathSymbolCatalog.findArgumentSlots(cleanTemplate)
            .filter { it.token.isNotEmpty() }
        val firstSlot = templateSlots.firstOrNull()?.let { slot ->
            (replaceStart + slot.startIndex) until (replaceStart + slot.endExclusive)
        }
        val newCursor = firstSlot?.let { it.last + 1 } ?: (replaceStart + cursorOffset)

        updateExpressionInternal(
            newExpression = updatedExpr,
            newCursor = newCursor,
            newActiveSlot = firstSlot,
        )
    }

    fun onCycleKeypadContext() {
        val enabled = _themePreferences.value.orderedEnabledKeypadContexts()
        _uiState.update { state ->
            state.copy(keypadContext = state.keypadContext.next(enabled))
        }
    }

    fun onSelectKeypadContext(context: KeypadContext) {
        _uiState.update { state ->
            state.copy(keypadContext = context)
        }
    }

    fun onCycleAngleUnit() {
        onSelectAngleUnit(_uiState.value.angleUnit.next())
    }

    fun onSelectAngleUnit(unit: AngleUnit) {
        if (_uiState.value.angleUnit == unit) return
        _uiState.update { state ->
            state.copy(angleUnit = unit)
        }
        viewModelScope.launch {
            withContext(evalDispatcher) {
                engine.setAngleMode(unit)
                sessionPersistenceRepository.persistEngineScope(engine)
            }
            val currentExpr = _uiState.value.expression
            if (currentExpr.isNotBlank()) {
                updateExpressionInternal(
                    newExpression = currentExpr,
                    newCursor = _uiState.value.cursorPosition,
                    newActiveSlot = _uiState.value.activeSlotRange,
                )
            }
            if (_uiState.value.graphing.functions.any { it.isNotBlank() }) {
                cancelInteractivePlotSample()
                schedulePlotSample(debounceMs = 0L, allowRevealFallback = false)
            }
        }
    }

    fun onSelectDisclosureMode(mode: ResultDisclosureMode) {
        disclosureJob?.cancel()
        val state = _uiState.value
        val targetValue = state.committedValue ?: state.previewValue ?: return
        val baseDisplay = state.committedDisplay ?: state.previewDisplay ?: when (targetValue) {
            is CalcValue.Scalar -> targetValue.formatted
            is CalcValue.Complex -> targetValue.formattedRect
            is CalcValue.Quantity -> targetValue.formatted
            is CalcValue.Symbolic -> targetValue.pretty
            is CalcValue.Matrix -> "[${targetValue.rows}×${targetValue.cols}]"
            is CalcValue.Boolean -> targetValue.value.toString()
        }
        val baseExact = state.committedExactRational ?: state.previewExactRational

        when (mode) {
            ResultDisclosureMode.DEFAULT -> {
                _uiState.update {
                    it.copy(
                        committedValue = targetValue,
                        committedDisplay = baseDisplay,
                        committedExactRational = baseExact,
                        committedDisclosureMode = ResultDisclosureMode.DEFAULT,
                        committedAlternateDisplay = null,
                    )
                }
            }

            ResultDisclosureMode.POLAR -> {
                if (targetValue is CalcValue.Complex) {
                    _uiState.update {
                        it.copy(
                            committedValue = targetValue,
                            committedDisplay = baseDisplay,
                            committedDisclosureMode = ResultDisclosureMode.POLAR,
                            committedAlternateDisplay = targetValue.formattedPolar,
                        )
                    }
                }
            }

            ResultDisclosureMode.MODULUS -> {
                if (targetValue is CalcValue.Complex) {
                    _uiState.update {
                        it.copy(
                            committedValue = targetValue,
                            committedDisplay = baseDisplay,
                            committedDisclosureMode = ResultDisclosureMode.MODULUS,
                            committedAlternateDisplay = targetValue.magnitude,
                        )
                    }
                }
            }

            ResultDisclosureMode.SCIENTIFIC -> {
                if (targetValue is CalcValue.Scalar) {
                    disclosureJob = viewModelScope.launch {
                        val sci = withContext(evalDispatcher) {
                            engine.formatScientific(targetValue.formatted)
                        }
                        if (!isActive) return@launch
                        _uiState.update {
                            it.copy(
                                committedValue = targetValue,
                                committedDisplay = baseDisplay,
                                committedExactRational = baseExact,
                                committedDisclosureMode = ResultDisclosureMode.SCIENTIFIC,
                                committedAlternateDisplay = sci ?: targetValue.formatted,
                            )
                        }
                    }
                }
            }

            ResultDisclosureMode.ENGINEERING -> {
                if (targetValue is CalcValue.Scalar) {
                    disclosureJob = viewModelScope.launch {
                        val eng = withContext(evalDispatcher) {
                            engine.formatEngineering(targetValue.formatted)
                        }
                        if (!isActive) return@launch
                        _uiState.update {
                            it.copy(
                                committedValue = targetValue,
                                committedDisplay = baseDisplay,
                                committedExactRational = baseExact,
                                committedDisclosureMode = ResultDisclosureMode.ENGINEERING,
                                committedAlternateDisplay = eng ?: targetValue.formatted,
                            )
                        }
                    }
                }
            }

            ResultDisclosureMode.PRIME_FACTORS -> {
                if (targetValue is CalcValue.Scalar) {
                    val token = engine.createCancelToken()
                    disclosureJob = viewModelScope.launch {
                        val factors = withContext(evalDispatcher) {
                            engine.primeFactorize(targetValue.formatted, token)
                        }
                        if (!isActive) return@launch
                        _uiState.update {
                            it.copy(
                                committedValue = targetValue,
                                committedDisplay = baseDisplay,
                                committedExactRational = baseExact,
                                committedDisclosureMode = ResultDisclosureMode.PRIME_FACTORS,
                                committedAlternateDisplay = factors,
                            )
                        }
                    }
                }
            }

            ResultDisclosureMode.ROUND,
            ResultDisclosureMode.CEIL,
            ResultDisclosureMode.FLOOR,
            -> {
                if (targetValue is CalcValue.Scalar) {
                    val fnName = when (mode) {
                        ResultDisclosureMode.ROUND -> "round"
                        ResultDisclosureMode.CEIL -> "ceil"
                        ResultDisclosureMode.FLOOR -> "floor"
                        else -> "round"
                    }
                    val token = engine.createCancelToken()
                    disclosureJob = viewModelScope.launch {
                        val outcome = withContext(evalDispatcher) {
                            engine.evaluatePreview("$fnName(${targetValue.formatted})", token)
                        }
                        if (!isActive) return@launch
                        val altDisplay = when (outcome) {
                            is EvalOutcome.Success -> when (val v = outcome.value) {
                                is CalcValue.Scalar -> v.formatted
                                else -> targetValue.formatted
                            }
                            else -> targetValue.formatted
                        }
                        _uiState.update {
                            it.copy(
                                committedValue = targetValue,
                                committedDisplay = baseDisplay,
                                committedExactRational = baseExact,
                                committedDisclosureMode = mode,
                                committedAlternateDisplay = altDisplay,
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Replaces the current input expression with the active committed result (respecting
     * any disclosure/dropdown transformation such as Scientific, Engineering, Round, Ceil,
     * Floor, Polar, Modulus, Prime Factors, unit conversions, or symbolic results).
     */
    fun onSendCommittedResultToInput() {
        val state = _uiState.value
        val raw = when {
            state.committedValue is CalcValue.Symbolic ->
                state.committedValue.plottableExpression?.takeIf { it.isNotBlank() }
                    ?: state.committedValue.pretty
            !state.committedAlternateDisplay.isNullOrBlank() ->
                state.committedAlternateDisplay
            !state.committedDisplay.isNullOrBlank() ->
                state.committedDisplay
            else -> return
        }
        val reusable = normalizeCommittedResultForInput(raw)
        if (reusable.isNotBlank()) {
            onExpressionChanged(reusable)
        }
    }

    fun formatCommittedResultAsLatex(onFormatted: (String) -> Unit) {
        val state = _uiState.value
        val raw = when {
            state.committedValue is CalcValue.Symbolic ->
                state.committedValue.pretty.ifBlank { state.committedValue.expression }
            !state.committedAlternateDisplay.isNullOrBlank() ->
                state.committedAlternateDisplay
            !state.committedDisplay.isNullOrBlank() ->
                state.committedDisplay
            else -> return
        }
        val normalized = normalizeCommittedResultForInput(raw)
        if (normalized.isBlank()) return
        viewModelScope.launch(evalDispatcher) {
            val latex = engine.formatLatex(normalized)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onFormatted(latex)
            }
        }
    }

    fun onPlotParameterChanged(name: String, value: Double, isDragging: Boolean) {
        if (!value.isFinite()) return
        _uiState.update { state ->
            state.copy(
                graphing = state.graphing.copy(
                    parameterValues = state.graphing.parameterValues + (name to value),
                ),
            )
        }
        schedulePlotSample(debounceMs = if (isDragging) 24L else 0L)
    }

    fun onTogglePlotArea(rowIndex: Int) {
        _uiState.update { state ->
            val current = state.graphing.areaRowIndex
            if (current == rowIndex) {
                state.copy(
                    graphing = state.graphing.copy(
                        areaRowIndex = null,
                        areaValue = null,
                    ),
                )
            } else {
                val vp = state.graphing.viewport
                val span = (vp.xMax - vp.xMin).coerceAtLeast(1.0)
                val defaultLower = (vp.xMin + span * 0.35).coerceIn(vp.xMin, vp.xMax)
                val defaultUpper = (vp.xMin + span * 0.65).coerceIn(vp.xMin, vp.xMax)
                state.copy(
                    graphing = state.graphing.copy(
                        areaRowIndex = rowIndex,
                        areaLower = defaultLower,
                        areaUpper = defaultUpper,
                        areaValue = null,
                    ),
                )
            }
        }
        schedulePlotSample(debounceMs = 0L)
    }

    fun onUpdatePlotAreaBounds(lower: Double, upper: Double) {
        if (!lower.isFinite() || !upper.isFinite()) return
        val lo = minOf(lower, upper)
        val hi = maxOf(lower, upper)
        _uiState.update { state ->
            state.copy(
                graphing = state.graphing.copy(
                    areaLower = lo,
                    areaUpper = hi,
                ),
            )
        }
        schedulePlotSample(debounceMs = 40L)
    }

    fun onEvaluateFunctionTable(
        rawExpression: String,
        xStart: Double,
        xStep: Double,
        count: Int,
        onResult: (com.geekulator.app.domain.model.FunctionTableResult) -> Unit,
    ) {
        val useCommaDec = _themePreferences.value.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
        val missing = com.geekulator.app.ui.components.computeMissingClosingParens(rawExpression.trim())
        val balanced = if (missing > 0) rawExpression.trim() + ")".repeat(missing) else rawExpression.trim()
        val normalized = com.geekulator.app.ui.features.graphing.normalizeGraphExprForRust(balanced, useCommaDec)
        val params = _uiState.value.graphing.parameterValues
        viewModelScope.launch(evalDispatcher) {
            val token = engine.createCancelToken()
            val res = engine.evaluateFunctionTable(normalized, xStart, xStep, count, params, token)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun onSendGraphValueToInput(valueText: String) {
        val clean = valueText.trim()
        if (clean.isBlank()) return
        onSelectFeature(CalculatorFeature.EXPRESSION)
        onExpressionChanged(clean)
    }

    fun onDecomposeMatrixLu(
        rows: Int,
        cols: Int,
        data: List<Double>,
        onResult: (com.geekulator.app.domain.model.MatrixLuDecomposition) -> Unit,
    ) {
        viewModelScope.launch(evalDispatcher) {
            val token = engine.createCancelToken()
            val res = engine.decomposeMatrixLu(rows, cols, data, token)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun onDecomposeMatrixQr(
        rows: Int,
        cols: Int,
        data: List<Double>,
        onResult: (com.geekulator.app.domain.model.MatrixQrDecomposition) -> Unit,
    ) {
        viewModelScope.launch(evalDispatcher) {
            val token = engine.createCancelToken()
            val res = engine.decomposeMatrixQr(rows, cols, data, token)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun onDecomposeMatrixSvd(
        rows: Int,
        cols: Int,
        data: List<Double>,
        onResult: (com.geekulator.app.domain.model.MatrixSvdAnalysis) -> Unit,
    ) {
        viewModelScope.launch(evalDispatcher) {
            val token = engine.createCancelToken()
            val res = engine.decomposeMatrixSvd(rows, cols, data, token)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    private fun normalizeCommittedResultForInput(raw: String): String {
        val stripped = raw
            .trim()
            .removePrefix("=")
            .removePrefix("≈")
            .trim()
        val sb = StringBuilder(stripped.length + 4)
        var i = 0
        while (i < stripped.length) {
            val ch = stripped[i]
            val supDigit = when (ch) {
                '⁰' -> '0'
                '¹' -> '1'
                '²' -> '2'
                '³' -> '3'
                '⁴' -> '4'
                '⁵' -> '5'
                '⁶' -> '6'
                '⁷' -> '7'
                '⁸' -> '8'
                '⁹' -> '9'
                else -> null
            }
            if (supDigit != null) {
                if (sb.isNotEmpty() && sb.last() != '^' && !sb.endsWith("^(")) {
                    sb.append('^')
                }
                sb.append(supDigit)
            } else {
                when (ch) {
                    '·', '×' -> sb.append('*')
                    '−' -> sb.append('-')
                    '÷' -> sb.append('/')
                    else -> sb.append(ch)
                }
            }
            i++
        }
        return sb.toString().trim()
    }

    fun onConvertCommittedUnit(targetUnit: String) {
        if (targetUnit.isBlank()) return
        disclosureJob?.cancel()
        val expr = _uiState.value.expression.trim()
        val convertExpr = if (expr.isNotEmpty()) "($expr) to $targetUnit" else "ans to $targetUnit"

        disclosureJob = viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                engine.commitExpression(convertExpr)
            }
            if (!isActive) return@launch
            if (outcome is EvalOutcome.Success) {
                val value = outcome.value
                val displayStr = when (value) {
                    is CalcValue.Scalar -> value.formatted
                    is CalcValue.Complex -> value.formattedRect
                    is CalcValue.Quantity -> value.formatted
                    is CalcValue.Symbolic -> value.pretty
                    is CalcValue.Matrix -> "[${value.rows}×${value.cols}]"
                    is CalcValue.Boolean -> value.value.toString()
                }
                _uiState.update {
                    it.copy(
                        committedValue = value,
                        committedDisplay = displayStr,
                        committedAlternateDisplay = null,
                        committedDisclosureMode = ResultDisclosureMode.DEFAULT,
                        error = null,
                        errorSpan = null,
                    )
                }
            }
        }
    }

    fun onSymbolicAction(action: SymbolicAction) {
        val sym = (_uiState.value.committedValue ?: _uiState.value.previewValue) as? CalcValue.Symbolic
            ?: return
        when (action) {
            SymbolicAction.PLOT_2D -> {
                val exprToPlot = sym.plottableExpression
                _uiState.update { state ->
                    val existing = state.graphing.functions
                    val updated = if (existing.contains(exprToPlot)) {
                        existing
                    } else {
                        listOf(exprToPlot) + existing.take(3)
                    }
                    state.copy(
                        activeFeature = CalculatorFeature.GRAPHING,
                        graphing = state.graphing.copy(
                            functions = updated,
                            selectedFeature = null,
                        ),
                    )
                }
                schedulePlotSample(debounceMs = 0L)
            }

            SymbolicAction.DIFFERENTIATE -> {
                val targetVar = sym.variables.firstOrNull() ?: "x"
                val diffExpr = "d/d$targetVar(${sym.expression})"
                onExpressionChanged(diffExpr)
                onCommit()
            }

            SymbolicAction.EXPAND -> {
                val expandExpr = "expand(${sym.expression})"
                onExpressionChanged(expandExpr)
                onCommit()
            }
        }
    }

    fun onExecuteDirectExpression(expression: String) {
        onExpressionChanged(expression)
        onCommit()
    }

    fun onDefineSymbol(
        definition: String,
        onResult: (LocalizedError?) -> Unit,
    ) {
        viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                engine.commitExpression(definition)
            }
            when (outcome) {
                is EvalOutcome.Success -> {
                    val (vars, funcs) = withContext(evalDispatcher) {
                        sessionPersistenceRepository.persistEngineScope(engine)
                        engine.listVariables() to engine.listFunctions()
                    }
                    _uiState.update {
                        it.copy(savedVariables = vars, savedFunctions = funcs)
                    }
                    onResult(null)
                }

                is EvalOutcome.Failure -> {
                    onResult(errorMapper.mapCommit(outcome.error))
                }
            }
        }
    }

    fun onDeleteVariable(name: String) {
        viewModelScope.launch {
            val (vars, funcs) = withContext(evalDispatcher) {
                engine.deleteVariable(name)
                sessionPersistenceRepository.persistEngineScope(engine)
                engine.listVariables() to engine.listFunctions()
            }
            _uiState.update {
                it.copy(savedVariables = vars, savedFunctions = funcs)
            }
        }
    }

    fun onDeleteFunction(name: String) {
        viewModelScope.launch {
            val (vars, funcs) = withContext(evalDispatcher) {
                engine.deleteFunction(name)
                sessionPersistenceRepository.persistEngineScope(engine)
                engine.listVariables() to engine.listFunctions()
            }
            _uiState.update {
                it.copy(savedVariables = vars, savedFunctions = funcs)
            }
        }
    }

    fun onUndo() {
        val previous = undoStack.removeLastOrNull() ?: return
        val current = _uiState.value
        redoStack.addLast(
            ExpressionSnapshot(
                expression = current.expression,
                cursorPosition = current.cursorPosition.coerceIn(0, current.expression.length),
            ),
        )
        while (redoStack.size > MAX_UNDO_HISTORY) {
            redoStack.removeFirst()
        }
        updateExpressionInternal(
            newExpression = previous.expression,
            newCursor = previous.cursorPosition,
            newActiveSlot = null,
            recordUndo = false,
        )
    }

    fun onRedo() {
        val next = redoStack.removeLastOrNull() ?: return
        val current = _uiState.value
        undoStack.addLast(
            ExpressionSnapshot(
                expression = current.expression,
                cursorPosition = current.cursorPosition.coerceIn(0, current.expression.length),
            ),
        )
        while (undoStack.size > MAX_UNDO_HISTORY) {
            undoStack.removeFirst()
        }
        updateExpressionInternal(
            newExpression = next.expression,
            newCursor = next.cursorPosition,
            newActiveSlot = null,
            recordUndo = false,
        )
    }

    fun onPasteText(raw: String) {
        val sanitized = raw.replace("\r", "").replace("\n", " ").trim()
        if (sanitized.isEmpty()) return
        insertLiteralAtCursor(sanitized)
    }

    fun onInsertHistoryResult(resultDisplay: String) {
        val cleaned = resultDisplay.trim()
        if (cleaned.isEmpty()) return
        insertLiteralAtCursor(cleaned)
    }

    private fun insertLiteralAtCursor(text: String) {
        val current = _uiState.value
        val expr = current.expression
        val slotRange = current.activeSlotRange
        val replaceStart: Int
        val replaceEndExclusive: Int
        if (slotRange != null &&
            !slotRange.isEmpty() &&
            slotRange.first >= 0 &&
            slotRange.last + 1 <= expr.length
        ) {
            replaceStart = slotRange.first
            replaceEndExclusive = slotRange.last + 1
        } else {
            val clamped = current.cursorPosition.coerceIn(0, expr.length)
            replaceStart = clamped
            replaceEndExclusive = clamped
        }
        val updated = expr.substring(0, replaceStart) + text + expr.substring(replaceEndExclusive)
        updateExpressionInternal(
            newExpression = updated,
            newCursor = replaceStart + text.length,
            newActiveSlot = null,
        )
    }

    fun onClearHistory() {
        _uiState.update { state ->
            val keptPinned = state.historyItems.filter { it.isPinned }
            state.copy(
                committedHistory = keptPinned.map { it.expression to it.resultDisplay },
                historyItems = keptPinned,
            )
        }
        viewModelScope.launch(evalDispatcher) {
            sessionPersistenceRepository.clearHistory()
        }
    }

    fun onDeleteHistoryItem(id: Long) {
        _uiState.update { state ->
            val filtered = state.historyItems.filterNot { it.id == id }
            state.copy(
                historyItems = filtered,
                committedHistory = filtered.map { it.expression to it.resultDisplay },
            )
        }
        viewModelScope.launch {
            val updated = withContext(evalDispatcher) {
                sessionPersistenceRepository.deleteHistoryItem(id)
            }
            _uiState.update { state ->
                state.copy(
                    historyItems = updated,
                    committedHistory = updated.map { it.expression to it.resultDisplay },
                )
            }
        }
    }

    fun onTogglePinHistoryItem(id: Long) {
        val target = _uiState.value.historyItems.firstOrNull { it.id == id } ?: return
        val nextPinned = !target.isPinned
        _uiState.update { state ->
            val updated = state.historyItems
                .map { if (it.id == id) it.copy(isPinned = nextPinned) else it }
                .sortedWith(
                    compareByDescending<HistoryRecord> { it.isPinned }
                        .thenByDescending { it.timestampMs }
                        .thenByDescending { it.id },
                )
            state.copy(
                historyItems = updated,
                committedHistory = updated.map { it.expression to it.resultDisplay },
            )
        }
        viewModelScope.launch {
            val persisted = withContext(evalDispatcher) {
                sessionPersistenceRepository.setHistoryItemPinned(id, nextPinned)
            }
            _uiState.update { state ->
                state.copy(
                    historyItems = persisted,
                    committedHistory = persisted.map { it.expression to it.resultDisplay },
                )
            }
        }
    }

    fun onSelectFeature(feature: CalculatorFeature) {
        _uiState.update { state ->
            state.copy(activeFeature = feature)
        }
        when (feature) {
            CalculatorFeature.GRAPHING -> {
                if (_uiState.value.graphing.batch == null) {
                    schedulePlotSample(debounceMs = 0L)
                }
            }

            CalculatorFeature.STATISTICS -> {
                if (_uiState.value.statistics.statsX == null) {
                    recomputeStatistics()
                    recomputeDistribution()
                }
            }

            CalculatorFeature.CONVERTER -> {
                if (_uiState.value.converter.items.isEmpty()) {
                    recomputeConverterBatch()
                }
            }

            CalculatorFeature.FORMULAS -> {
                if (_uiState.value.formulas.allFormulas.isEmpty()) {
                    loadFormulaCatalog()
                }
            }

            else -> Unit
        }
    }

    fun onConverterSelectCategory(category: UnitCategory) {
        val from = category.defaultFromUnitId
        val to = category.defaultToUnitId
        _uiState.update { state ->
            state.copy(
                converter = state.converter.copy(
                    category = category,
                    fromUnitId = from,
                    toUnitId = to,
                ),
            )
        }
        persistConverterSelection(category, from, to)
        recomputeConverterBatch()
    }

    fun onConverterSelectFromUnit(unitId: String) {
        val cur = _uiState.value.converter
        _uiState.update { state ->
            state.copy(converter = state.converter.copy(fromUnitId = unitId))
        }
        persistConverterSelection(cur.category, unitId, cur.toUnitId)
        recomputeConverterBatch()
    }

    fun onConverterSelectToUnit(unitId: String) {
        val cur = _uiState.value.converter
        _uiState.update { state ->
            state.copy(converter = state.converter.copy(toUnitId = unitId))
        }
        persistConverterSelection(cur.category, cur.fromUnitId, unitId)
    }

    fun onConverterSwapUnits() {
        val cur = _uiState.value.converter
        val newFrom = cur.toUnitId
        val newTo = cur.fromUnitId
        _uiState.update { state ->
            state.copy(
                converter = state.converter.copy(
                    fromUnitId = newFrom,
                    toUnitId = newTo,
                ),
            )
        }
        persistConverterSelection(cur.category, newFrom, newTo)
        recomputeConverterBatch()
    }

    fun onConverterToggleFavorite() {
        val cur = _uiState.value.converter
        val pair = com.geekulator.app.domain.model.FavoriteConversionPair(
            category = cur.category,
            fromUnitId = cur.fromUnitId,
            toUnitId = cur.toUnitId,
        )
        val updated = if (pair in cur.favoritePairs) {
            cur.favoritePairs.filterNot { it == pair }
        } else {
            (listOf(pair) + cur.favoritePairs).take(12)
        }
        _uiState.update { state ->
            state.copy(converter = state.converter.copy(favoritePairs = updated))
        }
        viewModelScope.launch(evalDispatcher) {
            converterPreferencesRepository.saveFavoritePairs(updated)
        }
    }

    fun onConverterApplyFavorite(pair: com.geekulator.app.domain.model.FavoriteConversionPair) {
        _uiState.update { state ->
            state.copy(
                converter = state.converter.copy(
                    category = pair.category,
                    fromUnitId = pair.fromUnitId,
                    toUnitId = pair.toUnitId,
                ),
            )
        }
        persistConverterSelection(pair.category, pair.fromUnitId, pair.toUnitId)
        recomputeConverterBatch()
    }

    fun onConverterCursorChanged(cursor: Int) {
        _uiState.update { state ->
            val clamped = cursor.coerceIn(0, state.converter.inputText.length)
            state.copy(converter = state.converter.copy(inputCursor = clamped))
        }
    }

    fun onConverterInputToken(token: String) {
        val conv = _uiState.value.converter
        val cur = conv.inputText
        val pos = conv.inputCursor.coerceIn(0, cur.length)
        val (updated, newCursor) = when (token) {
            "." -> {
                if (cur.contains(".")) {
                    cur to pos
                } else if (cur.isEmpty() || cur == "-") {
                    ("${cur}0.") to (cur.length + 2)
                } else {
                    val ins = cur.substring(0, pos) + "." + cur.substring(pos)
                    ins to (pos + 1)
                }
            }
            "00" -> {
                if (cur == "0") {
                    "0" to 1
                } else {
                    val ins = cur.substring(0, pos) + "00" + cur.substring(pos)
                    ins to (pos + 2)
                }
            }
            else -> {
                if (cur == "0" && pos == 1) {
                    token to token.length
                } else if (cur == "-0" && pos == 2) {
                    "-$token" to (token.length + 1)
                } else {
                    val ins = cur.substring(0, pos) + token + cur.substring(pos)
                    ins to (pos + token.length)
                }
            }
        }
        val capped = updated.take(24)
        _uiState.update { state ->
            state.copy(
                converter = state.converter.copy(
                    inputText = capped,
                    inputCursor = newCursor.coerceIn(0, capped.length),
                ),
            )
        }
        recomputeConverterBatch()
    }

    fun onConverterBackspace() {
        val conv = _uiState.value.converter
        val cur = conv.inputText
        val pos = conv.inputCursor.coerceIn(0, cur.length)
        val (updated, newCursor) = if (pos == 0) {
            cur to 0
        } else {
            val removed = cur.substring(0, pos - 1) + cur.substring(pos)
            if (removed.isEmpty() || removed == "-") {
                "0" to 1
            } else {
                removed to (pos - 1)
            }
        }
        _uiState.update { state ->
            state.copy(
                converter = state.converter.copy(
                    inputText = updated,
                    inputCursor = newCursor.coerceIn(0, updated.length),
                ),
            )
        }
        recomputeConverterBatch()
    }

    fun onConverterClear() {
        _uiState.update { state ->
            state.copy(converter = state.converter.copy(inputText = "0", inputCursor = 1))
        }
        recomputeConverterBatch()
    }

    fun onConverterToggleSign() {
        val conv = _uiState.value.converter
        val cur = conv.inputText
        val pos = conv.inputCursor.coerceIn(0, cur.length)
        val (updated, newCursor) = when {
            cur == "0" || cur.isEmpty() -> cur to pos
            cur.startsWith("-") -> cur.removePrefix("-") to (pos - 1).coerceAtLeast(0)
            else -> "-$cur" to (pos + 1)
        }
        _uiState.update { state ->
            state.copy(
                converter = state.converter.copy(
                    inputText = updated,
                    inputCursor = newCursor.coerceIn(0, updated.length),
                ),
            )
        }
        recomputeConverterBatch()
    }

    fun onSendConvertedToExpression(valueText: String, exprToken: String) {
        val cleanVal = valueText.trim().ifEmpty { "0" }
        val expr = "$cleanVal $exprToken"
        _uiState.update { state ->
            state.copy(activeFeature = CalculatorFeature.EXPRESSION)
        }
        onExpressionChanged(expr)
    }

    private fun persistConverterSelection(
        category: UnitCategory,
        fromUnitId: String,
        toUnitId: String,
    ) {
        viewModelScope.launch(evalDispatcher) {
            converterPreferencesRepository.saveSelection(category, fromUnitId, toUnitId)
        }
    }

    private fun recomputeConverterBatch() {
        val snap = _uiState.value.converter
        viewModelScope.launch {
            val res = withContext(evalDispatcher) {
                engine.convertUnitBatch(snap.inputText, snap.fromUnitId, snap.category)
            }
            _uiState.update { state ->
                state.copy(
                    converter = state.converter.copy(
                        items = if (res.ok) res.items else state.converter.items,
                        hasError = !res.ok,
                    ),
                )
            }
        }
    }

    fun onPlotViewportChanged(viewport: Viewport2D, debounceMs: Long = 45L) {
        _uiState.update { state ->
            state.copy(
                graphing = state.graphing.copy(
                    viewport = viewport,
                    selectedFeature = null,
                ),
            )
        }
        if (debounceMs <= 0L) {
            schedulePlotSample(debounceMs = 0L, allowRevealFallback = true)
            return
        }

        // Only trigger an interactive fast pass when approaching the overscan edge or changing zoom significantly
        val sampledVp = _uiState.value.graphing.sampledViewport
        if (!isViewportComfortablyCovered(viewport, sampledVp)) {
            maybeLaunchInteractivePlotSample()
        }

        // Schedule full high-resolution settle pass (with roots/extrema/intersections) once gesture pauses
        schedulePlotSample(
            debounceMs = debounceMs.coerceAtLeast(120L),
            allowRevealFallback = true,
        )
    }

    fun onPlotFunctionsChanged(functions: List<String>) {
        _uiState.update { state ->
            val prunedDerivs = state.graphing.derivativeOverlayIndices
                .filter { it in functions.indices }
                .toSet()
            val prunedDomains = state.graphing.curveDomains
                .filterKeys { it in functions.indices }
            val prunedEditDomain = state.graphing.editingDomainRowIndex
                ?.takeIf { it in functions.indices }
            val prunedColors = state.graphing.curveColorOverrides
                .filterKeys { it in functions.indices }
            val prunedStyles = state.graphing.curveLineStyleOrdinals
                .filterKeys { it in functions.indices }
            state.copy(
                graphing = state.graphing.copy(
                    functions = functions,
                    derivativeOverlayIndices = prunedDerivs,
                    curveDomains = prunedDomains,
                    editingDomainRowIndex = prunedEditDomain,
                    curveColorOverrides = prunedColors,
                    curveLineStyleOrdinals = prunedStyles,
                    selectedFeature = null,
                    previousCoveredXRange = null,
                ),
            )
        }
        viewModelScope.launch(evalDispatcher) {
            sessionPersistenceRepository.persistPlottedFunctions(functions)
        }
        cancelInteractivePlotSample()
        schedulePlotSample(debounceMs = 120L, allowRevealFallback = false)
    }

    fun onSetPlotCurveColor(rowIndex: Int, colorIndex: Int) {
        _uiState.update { state ->
            state.copy(
                graphing = state.graphing.copy(
                    curveColorOverrides = state.graphing.curveColorOverrides + (rowIndex to colorIndex),
                ),
            )
        }
    }

    fun onSetPlotCurveLineStyle(rowIndex: Int, styleOrdinal: Int) {
        _uiState.update { state ->
            state.copy(
                graphing = state.graphing.copy(
                    curveLineStyleOrdinals = state.graphing.curveLineStyleOrdinals + (rowIndex to styleOrdinal),
                ),
            )
        }
    }

    fun onShiftPlotRowMetadataAfterRemoval(removedIndex: Int) {
        _uiState.update { state ->
            val g = state.graphing
            state.copy(
                graphing = g.copy(
                    curveColorOverrides = g.curveColorOverrides
                        .filterKeys { it != removedIndex }
                        .mapKeys { (k, _) -> if (k > removedIndex) k - 1 else k },
                    curveLineStyleOrdinals = g.curveLineStyleOrdinals
                        .filterKeys { it != removedIndex }
                        .mapKeys { (k, _) -> if (k > removedIndex) k - 1 else k },
                    curveDomains = g.curveDomains
                        .filterKeys { it != removedIndex }
                        .mapKeys { (k, _) -> if (k > removedIndex) k - 1 else k },
                    derivativeOverlayIndices = g.derivativeOverlayIndices
                        .filter { it != removedIndex }
                        .map { if (it > removedIndex) it - 1 else it }
                        .toSet(),
                ),
            )
        }
    }

    fun onTogglePlotDomainEditor(rowIndex: Int) {
        _uiState.update { state ->
            val next = if (state.graphing.editingDomainRowIndex == rowIndex) null else rowIndex
            state.copy(
                graphing = state.graphing.copy(
                    editingDomainRowIndex = next,
                ),
            )
        }
    }

    fun onUpdatePlotDomain(rowIndex: Int, tMin: Double, tMax: Double) {
        if (!tMin.isFinite() || !tMax.isFinite() || tMax <= tMin) return
        _uiState.update { state ->
            state.copy(
                graphing = state.graphing.copy(
                    curveDomains = state.graphing.curveDomains + (
                        rowIndex to com.geekulator.app.domain.model.PlotDomainRange(tMin, tMax)
                    ),
                ),
            )
        }
        cancelInteractivePlotSample()
        schedulePlotSample(debounceMs = 60L, allowRevealFallback = false)
    }

    fun onToggleDerivativeOverlay(curveIndex: Int) {
        _uiState.update { state ->
            val current = state.graphing.derivativeOverlayIndices
            val next = if (curveIndex in current) current - curveIndex else current + curveIndex
            state.copy(
                graphing = state.graphing.copy(
                    derivativeOverlayIndices = next,
                ),
            )
        }
        cancelInteractivePlotSample()
        schedulePlotSample(debounceMs = 0L, allowRevealFallback = false)
    }

    fun onPlotExpressionInGraphing(expr: String) {
        val cleaned = expr.trim()
        if (cleaned.isEmpty()) return
        _uiState.update { state ->
            val existing = state.graphing.functions
            val updated = if (existing.any { it.trim() == cleaned }) {
                existing
            } else {
                listOf(cleaned) + existing.take(5)
            }
            state.copy(
                activeFeature = CalculatorFeature.GRAPHING,
                graphing = state.graphing.copy(
                    functions = updated,
                    selectedFeature = null,
                    previousCoveredXRange = null,
                ),
            )
        }
        val persisted = _uiState.value.graphing.functions
        viewModelScope.launch(evalDispatcher) {
            sessionPersistenceRepository.persistPlottedFunctions(persisted)
        }
        cancelInteractivePlotSample()
        schedulePlotSample(debounceMs = 0L, allowRevealFallback = false)
    }

    fun onResetPlotViewport() {
        cancelInteractivePlotSample()
        onPlotViewportChanged(Viewport2D(), debounceMs = 0L)
    }

    fun onSelectPlotFeature(feature: PlotFeaturePoint?) {
        _uiState.update { state ->
            state.copy(graphing = state.graphing.copy(selectedFeature = feature))
        }
    }

    // =========================================================================
    // Math & Physics Formulas Workspace + Interactive Variable Isolation
    // =========================================================================

    private var customFormulaAnalyzeJob: Job? = null
    private var activeCustomFormulaCancelToken: CancelToken? = null
    private val customFormulaAnalyzeGeneration = AtomicLong(0L)

    private fun buildCustomFormulaSummary(
        record: com.geekulator.app.domain.model.CustomFormulaRecord,
    ): com.geekulator.app.domain.model.FormulaSummary {
        val token = engine.createCancelToken()
        val analysis = engine.analyzeCustomFormula(record.expression, record.varUnits, token)
        val vars = if (analysis.ok && analysis.variables.isNotEmpty()) {
            analysis.variables.map { v ->
                com.geekulator.app.domain.model.FormulaVarSpec(
                    symbol = v.symbol,
                    displaySymbol = v.symbol,
                    labelKey = record.varLabels[v.symbol].orEmpty(),
                    defaultUnit = v.resolvedUnit,
                    unitChoices = v.unitChoices,
                    solvable = v.solvable,
                )
            }
        } else {
            emptyList()
        }
        return com.geekulator.app.domain.model.FormulaSummary(
            id = record.id,
            category = record.category,
            canonicalPretty = if (analysis.ok && analysis.canonicalPretty.isNotBlank()) {
                analysis.canonicalPretty
            } else {
                record.expression
            },
            canonicalAscii = if (analysis.ok && analysis.canonicalAscii.isNotBlank()) {
                analysis.canonicalAscii
            } else {
                record.expression
            },
            canonicalLatex = if (analysis.ok) analysis.canonicalLatex else record.expression,
            canonicalVisual = if (analysis.ok) analysis.canonicalVisual else com.geekulator.app.domain.model.MathVisualTree(),
            hasStandardForm = analysis.ok && analysis.hasStandardForm,
            variables = vars,
            customTitle = record.name,
            isCustom = true,
            customExpression = record.expression,
            customDiscipline = record.discipline,
            customVarLabels = record.varLabels,
            customVarUnits = record.varUnits,
        )
    }

    private fun loadFormulaCatalog() {
        viewModelScope.launch {
            val all = withContext(evalDispatcher) {
                val builtIn = engine.listFormulas()
                val customRecords = sessionPersistenceRepository.getCustomFormulas()
                val customSummaries = customRecords.map { buildCustomFormulaSummary(it) }
                customSummaries + builtIn
            }
            _uiState.update { state ->
                state.copy(formulas = state.formulas.copy(allFormulas = all))
            }
        }
    }

    fun onOpenCreateCustomFormula(
        prefillDiscipline: com.geekulator.app.domain.model.CustomFormulaDiscipline =
            com.geekulator.app.domain.model.CustomFormulaDiscipline.NONE,
        prefillCategory: FormulaCategory? = null,
    ) {
        val resolvedDiscipline = when {
            prefillCategory != null && prefillCategory.isPhysics ->
                com.geekulator.app.domain.model.CustomFormulaDiscipline.PHYSICS
            prefillCategory != null ->
                com.geekulator.app.domain.model.CustomFormulaDiscipline.MATHEMATICS
            else -> prefillDiscipline
        }
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    editorState = CustomFormulaEditorState(
                        editingId = null,
                        name = "",
                        expression = "",
                        discipline = resolvedDiscipline,
                        category = prefillCategory,
                        varLabels = emptyMap(),
                        analysis = null,
                        isAnalyzing = false,
                    ),
                ),
            )
        }
    }

    fun onOpenEditCustomFormula(formulaId: String) {
        val summary = _uiState.value.formulas.allFormulas.find { it.id == formulaId && it.isCustom } ?: return
        val expr = summary.customExpression ?: summary.canonicalAscii
        val disc = summary.customDiscipline ?: when {
            summary.category == null -> com.geekulator.app.domain.model.CustomFormulaDiscipline.NONE
            summary.category.isPhysics -> com.geekulator.app.domain.model.CustomFormulaDiscipline.PHYSICS
            else -> com.geekulator.app.domain.model.CustomFormulaDiscipline.MATHEMATICS
        }
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    editorState = CustomFormulaEditorState(
                        editingId = summary.id,
                        name = summary.customTitle.orEmpty(),
                        expression = expr,
                        discipline = disc,
                        category = summary.category,
                        varLabels = summary.customVarLabels,
                        varUnits = summary.customVarUnits,
                        analysis = null,
                        lastValidVariables = emptyList(),
                        isAnalyzing = expr.isNotBlank(),
                    ),
                ),
            )
        }
        analyzeCustomFormulaEditorExpression(expr, summary.customVarUnits)
    }

    fun onCloseCustomFormulaEditor() {
        activeCustomFormulaCancelToken?.cancel()
        activeCustomFormulaCancelToken = null
        customFormulaAnalyzeJob?.cancel()
        _uiState.update { state ->
            state.copy(formulas = state.formulas.copy(editorState = null))
        }
    }

    fun onCustomFormulaNameChanged(name: String) {
        _uiState.update { state ->
            val ed = state.formulas.editorState ?: return@update state
            state.copy(formulas = state.formulas.copy(editorState = ed.copy(name = name)))
        }
    }

    fun onCustomFormulaExpressionChanged(expression: String) {
        val currentUnits = _uiState.value.formulas.editorState?.varUnits.orEmpty()
        _uiState.update { state ->
            val ed = state.formulas.editorState ?: return@update state
            state.copy(
                formulas = state.formulas.copy(
                    editorState = ed.copy(
                        expression = expression,
                        isAnalyzing = expression.isNotBlank(),
                        analysis = if (expression.isBlank()) null else ed.analysis,
                        lastValidVariables = if (expression.isBlank()) emptyList() else ed.lastValidVariables,
                    ),
                ),
            )
        }
        analyzeCustomFormulaEditorExpression(expression, currentUnits)
    }

    fun onCustomFormulaDisciplineSelected(
        discipline: com.geekulator.app.domain.model.CustomFormulaDiscipline,
    ) {
        _uiState.update { state ->
            val ed = state.formulas.editorState ?: return@update state
            val validCategory = ed.category?.takeIf { cat ->
                when (discipline) {
                    com.geekulator.app.domain.model.CustomFormulaDiscipline.NONE -> false
                    com.geekulator.app.domain.model.CustomFormulaDiscipline.PHYSICS -> cat.isPhysics
                    com.geekulator.app.domain.model.CustomFormulaDiscipline.MATHEMATICS -> !cat.isPhysics
                }
            }
            state.copy(
                formulas = state.formulas.copy(
                    editorState = ed.copy(
                        discipline = discipline,
                        category = validCategory,
                    ),
                ),
            )
        }
    }

    fun onCustomFormulaCategorySelected(category: FormulaCategory?) {
        _uiState.update { state ->
            val ed = state.formulas.editorState ?: return@update state
            val nextDiscipline = when {
                category == null -> ed.discipline
                category.isPhysics -> com.geekulator.app.domain.model.CustomFormulaDiscipline.PHYSICS
                else -> com.geekulator.app.domain.model.CustomFormulaDiscipline.MATHEMATICS
            }
            state.copy(
                formulas = state.formulas.copy(
                    editorState = ed.copy(
                        discipline = nextDiscipline,
                        category = category,
                    ),
                ),
            )
        }
    }

    fun onCustomFormulaVarLabelChanged(symbol: String, label: String) {
        _uiState.update { state ->
            val ed = state.formulas.editorState ?: return@update state
            val updated = if (label.isBlank()) {
                ed.varLabels - symbol
            } else {
                ed.varLabels + (symbol to label)
            }
            state.copy(formulas = state.formulas.copy(editorState = ed.copy(varLabels = updated)))
        }
    }

    fun onCustomFormulaVarUnitChanged(symbol: String, unit: String?) {
        val ed = _uiState.value.formulas.editorState ?: return
        val updated = if (unit.isNullOrBlank()) {
            ed.varUnits - symbol
        } else {
            ed.varUnits + (symbol to unit.trim())
        }
        _uiState.update { state ->
            val cur = state.formulas.editorState ?: return@update state
            state.copy(
                formulas = state.formulas.copy(
                    editorState = cur.copy(varUnits = updated, isAnalyzing = cur.expression.isNotBlank()),
                ),
            )
        }
        analyzeCustomFormulaEditorExpression(ed.expression, updated)
    }

    private fun analyzeCustomFormulaEditorExpression(
        expression: String,
        assignedUnits: Map<String, String> = emptyMap(),
    ) {
        activeCustomFormulaCancelToken?.cancel()
        activeCustomFormulaCancelToken = null
        customFormulaAnalyzeJob?.cancel()
        val gen = customFormulaAnalyzeGeneration.incrementAndGet()
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { state ->
                val ed = state.formulas.editorState ?: return@update state
                state.copy(
                    formulas = state.formulas.copy(
                        editorState = ed.copy(
                            analysis = null,
                            lastValidVariables = emptyList(),
                            isAnalyzing = false,
                        ),
                    ),
                )
            }
            return
        }
        val token = engine.createCancelToken()
        activeCustomFormulaCancelToken = token
        customFormulaAnalyzeJob = viewModelScope.launch {
            val res = withContext(evalDispatcher) {
                engine.analyzeCustomFormula(trimmed, assignedUnits, token)
            }
            if (!isActive || gen != customFormulaAnalyzeGeneration.get()) return@launch
            if (activeCustomFormulaCancelToken === token) {
                activeCustomFormulaCancelToken = null
            }
            _uiState.update { state ->
                val ed = state.formulas.editorState ?: return@update state
                val nextValidVars = when {
                    res.ok && res.variables.isNotEmpty() -> res.variables
                    res.error is CalcError.DimensionMismatch -> ed.lastValidVariables
                    else -> emptyList()
                }
                state.copy(
                    formulas = state.formulas.copy(
                        editorState = ed.copy(
                            analysis = res,
                            lastValidVariables = nextValidVars,
                            isAnalyzing = false,
                        ),
                    ),
                )
            }
        }
    }

    fun onSaveCustomFormula() {
        val ed = _uiState.value.formulas.editorState ?: return
        val cleanName = ed.name.trim()
        val cleanExpr = ed.expression.trim()
        val analysis = ed.analysis
        if (cleanName.isEmpty() || cleanExpr.isEmpty() || analysis == null || !analysis.ok || analysis.variables.isEmpty()) {
            return
        }
        val validSymbols = analysis.variables.map { it.symbol }.toSet()
        val cleanedLabels = ed.varLabels
            .filterKeys { it in validSymbols }
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }
        val cleanedUnits = ed.varUnits
            .filterKeys { it in validSymbols }
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }
        val recordId = ed.editingId ?: "custom_${java.util.UUID.randomUUID()}"
        val record = com.geekulator.app.domain.model.CustomFormulaRecord(
            id = recordId,
            name = cleanName,
            expression = cleanExpr,
            discipline = ed.discipline,
            category = if (ed.discipline == com.geekulator.app.domain.model.CustomFormulaDiscipline.NONE) null else ed.category,
            varLabels = cleanedLabels,
            varUnits = cleanedUnits,
        )
        viewModelScope.launch {
            val updatedAll = withContext(evalDispatcher) {
                val savedRecords = sessionPersistenceRepository.upsertCustomFormula(record)
                val builtIn = engine.listFormulas()
                savedRecords.map { buildCustomFormulaSummary(it) } + builtIn
            }
            val wasEditingActive = _uiState.value.formulas.activeFormulaId == recordId
            _uiState.update { state ->
                state.copy(
                    formulas = state.formulas.copy(
                        allFormulas = updatedAll,
                        editorState = null,
                    ),
                )
            }
            if (wasEditingActive) {
                onOpenFormula(recordId)
            }
        }
    }

    fun onDeleteCustomFormula(formulaId: String) {
        viewModelScope.launch {
            val updatedAll = withContext(evalDispatcher) {
                val remainingRecords = sessionPersistenceRepository.deleteCustomFormula(formulaId)
                val builtIn = engine.listFormulas()
                remainingRecords.map { buildCustomFormulaSummary(it) } + builtIn
            }
            _uiState.update { state ->
                val closingActive = state.formulas.activeFormulaId == formulaId
                state.copy(
                    formulas = state.formulas.copy(
                        allFormulas = updatedAll,
                        editorState = null,
                        activeFormulaId = if (closingActive) null else state.formulas.activeFormulaId,
                        targetVar = if (closingActive) null else state.formulas.targetVar,
                        isolatedFormula = if (closingActive) null else state.formulas.isolatedFormula,
                        evalResult = if (closingActive) null else state.formulas.evalResult,
                        focusedVar = if (closingActive) null else state.formulas.focusedVar,
                    ),
                )
            }
        }
    }

    fun onFormulasSelectCategory(category: FormulaCategory?) {
        _uiState.update { state ->
            state.copy(formulas = state.formulas.copy(selectedCategory = category))
        }
    }

    fun onFormulasSearchQueryChanged(query: String) {
        _uiState.update { state ->
            state.copy(formulas = state.formulas.copy(searchQuery = query))
        }
    }

    fun onOpenFormula(formulaId: String) {
        val summary = _uiState.value.formulas.allFormulas.find { it.id == formulaId } ?: return
        val initialTarget = summary.variables.firstOrNull { it.solvable }?.symbol
            ?: summary.variables.firstOrNull()?.symbol
            ?: return
        val defaultValues = buildMap {
            for (v in summary.variables) {
                if (v.defaultValue != null) {
                    put(v.symbol, v.defaultValue)
                }
            }
        }
        val defaultUnits = buildMap {
            for (v in summary.variables) {
                if (v.defaultUnit != null) {
                    put(v.symbol, v.defaultUnit)
                }
            }
        }
        val firstInputVar = summary.variables.firstOrNull {
            it.symbol != initialTarget && defaultValues[it.symbol].isNullOrEmpty()
        }?.symbol ?: summary.variables.firstOrNull { it.symbol != initialTarget }?.symbol

        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    activeFormulaId = formulaId,
                    targetVar = initialTarget,
                    isStandardFormSelected = false,
                    isolatedFormula = null,
                    knownValues = defaultValues,
                    knownUnits = defaultUnits,
                    focusedVar = firstInputVar,
                    focusedCursor = (defaultValues[firstInputVar] ?: "").length,
                    evalResult = null,
                    isEvaluating = false,
                    isolationTransitionForward = true,
                ),
            )
        }
        recordRecentFormula(formulaId)
        isolateAndEvaluateFormula()
    }

    fun onToggleFavoriteFormula(formulaId: String) {
        val current = _themePreferences.value.favoriteFormulaIds
        val updated = if (formulaId in current) current - formulaId else current + formulaId
        _themePreferences.update { it.copy(favoriteFormulaIds = updated) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setFavoriteFormulaIds(updated)
        }
    }

    private fun recordRecentFormula(formulaId: String) {
        val updated = (listOf(formulaId) + _themePreferences.value.recentFormulaIds)
            .distinct()
            .take(5)
        _themePreferences.update { it.copy(recentFormulaIds = updated) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setRecentFormulaIds(updated)
        }
    }

    fun onCloseFormula() {
        activeFormulaCancelToken?.cancel()
        activeFormulaCancelToken = null
        formulaEvalJob?.cancel()
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    activeFormulaId = null,
                    targetVar = null,
                    isStandardFormSelected = false,
                    isolatedFormula = null,
                    focusedVar = null,
                    evalResult = null,
                    isEvaluating = false,
                ),
            )
        }
    }

    fun onFormulaSelectStandardForm() {
        val snap = _uiState.value.formulas
        val summary = snap.allFormulas.find { it.id == snap.activeFormulaId } ?: return
        if (!summary.hasStandardForm || snap.isStandardFormSelected) return
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    isStandardFormSelected = true,
                    isolationTransitionForward = false,
                ),
            )
        }
    }

    fun onFormulaSelectTargetVar(symbol: String) {
        val snap = _uiState.value.formulas
        val summary = snap.allFormulas.find { it.id == snap.activeFormulaId } ?: return
        val targetSpec = summary.variables.find { it.symbol == symbol } ?: return
        if (!targetSpec.solvable) return
        if (snap.targetVar == symbol && !snap.isStandardFormSelected) return
        val oldIdx = if (snap.isStandardFormSelected) {
            -1
        } else {
            summary.variables.indexOfFirst { it.symbol == snap.targetVar }
        }
        val newIdx = summary.variables.indexOfFirst { it.symbol == symbol }
        val forward = newIdx >= oldIdx
        val nextFocused = if (snap.focusedVar == symbol) {
            summary.variables.firstOrNull {
                it.symbol != symbol && snap.knownValues[it.symbol].isNullOrBlank()
            }?.symbol ?: summary.variables.firstOrNull { it.symbol != symbol }?.symbol
        } else {
            snap.focusedVar
        }
        val nextCursor = (snap.knownValues[nextFocused] ?: "").length

        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    targetVar = symbol,
                    isStandardFormSelected = false,
                    focusedVar = nextFocused,
                    focusedCursor = nextCursor,
                    isolationTransitionForward = forward,
                    evalResult = null,
                ),
            )
        }
        isolateAndEvaluateFormula()
    }

    fun onFormulaFocusVar(symbol: String?) {
        val value = if (symbol != null) _uiState.value.formulas.knownValues[symbol].orEmpty() else ""
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    focusedVar = symbol,
                    focusedCursor = value.length,
                ),
            )
        }
    }

    fun onFormulaCursorChanged(cursor: Int) {
        val snap = _uiState.value.formulas
        val sym = snap.focusedVar ?: return
        val len = snap.knownValues[sym].orEmpty().length
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    focusedCursor = cursor.coerceIn(0, len),
                ),
            )
        }
    }

    fun onFormulaKeypadToken(token: String) {
        val snap = _uiState.value.formulas
        val sym = snap.focusedVar ?: return
        val cur = snap.knownValues[sym].orEmpty()
        val pos = snap.focusedCursor.coerceIn(0, cur.length)
        val normalized = if (token == ",") "." else token
        val updated = cur.substring(0, pos) + normalized + cur.substring(pos)
        updateFormulaKnownValue(sym, updated, pos + normalized.length)
    }

    fun onFormulaKeypadBackspace() {
        val snap = _uiState.value.formulas
        val sym = snap.focusedVar ?: return
        val cur = snap.knownValues[sym].orEmpty()
        val pos = snap.focusedCursor.coerceIn(0, cur.length)
        if (pos <= 0 || cur.isEmpty()) return
        val updated = cur.removeRange(pos - 1, pos)
        updateFormulaKnownValue(sym, updated, pos - 1)
    }

    fun onFormulaKeypadClear() {
        val sym = _uiState.value.formulas.focusedVar ?: return
        updateFormulaKnownValue(sym, "", 0)
    }

    fun onFormulaToggleSign() {
        val snap = _uiState.value.formulas
        val sym = snap.focusedVar ?: return
        val cur = snap.knownValues[sym].orEmpty()
        val (updated, newPos) = if (cur.startsWith("-")) {
            cur.drop(1) to (snap.focusedCursor - 1).coerceAtLeast(0)
        } else {
            "-$cur" to (snap.focusedCursor + 1)
        }
        updateFormulaKnownValue(sym, updated, newPos)
    }

    fun onFormulaVarUnitSelected(symbol: String, unit: String) {
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    knownUnits = state.formulas.knownUnits + (symbol to unit),
                ),
            )
        }
        isolateAndEvaluateFormula()
    }

    fun onSendFormulaToExpression(expressionText: String) {
        if (expressionText.isBlank()) return
        _uiState.update { state ->
            state.copy(activeFeature = CalculatorFeature.EXPRESSION)
        }
        updateExpressionInternal(
            newExpression = expressionText,
            newCursor = expressionText.length,
            newActiveSlot = null,
        )
    }

    fun onExplainCommittedExpression(
        onResult: (com.geekulator.app.domain.model.StepTraceResult) -> Unit,
    ) {
        val raw = _uiState.value.expression.trim()
        if (raw.isEmpty()) {
            onResult(com.geekulator.app.domain.model.StepTraceResult(ok = false))
            return
        }
        viewModelScope.launch {
            val token = engine.createCancelToken()
            val res = withContext(evalDispatcher) {
                engine.explainExpression(raw, token)
            }
            onResult(res)
        }
    }

    fun onExplainActiveFormula(
        onResult: (com.geekulator.app.domain.model.StepTraceResult) -> Unit,
    ) {
        val snap = _uiState.value.formulas
        val formulaId = snap.activeFormulaId ?: return
        val targetVar = snap.targetVar ?: return
        val summary = snap.allFormulas.find { it.id == formulaId } ?: return
        val knownInputs = summary.variables
            .filter { it.symbol != targetVar }
            .map { spec ->
                FormulaVarInput(
                    symbol = spec.symbol,
                    valueExpr = snap.knownValues[spec.symbol].orEmpty(),
                    unitId = snap.knownUnits[spec.symbol] ?: spec.defaultUnit,
                )
            }
        viewModelScope.launch {
            val token = engine.createCancelToken()
            val res = withContext(evalDispatcher) {
                if (summary.isCustom && !summary.customExpression.isNullOrBlank()) {
                    engine.explainCustomFormula(
                        summary.customExpression,
                        targetVar,
                        knownInputs,
                        summary.customVarUnits,
                        token,
                    )
                } else {
                    engine.explainFormula(formulaId, targetVar, knownInputs, token)
                }
            }
            onResult(res)
        }
    }

    private fun updateFormulaKnownValue(symbol: String, value: String, cursor: Int) {
        _uiState.update { state ->
            state.copy(
                formulas = state.formulas.copy(
                    knownValues = state.formulas.knownValues + (symbol to value),
                    focusedCursor = cursor.coerceIn(0, value.length),
                ),
            )
        }
        isolateAndEvaluateFormula()
    }

    private fun isolateAndEvaluateFormula() {
        activeFormulaCancelToken?.cancel()
        activeFormulaCancelToken = null
        formulaEvalJob?.cancel()

        val gen = formulaGeneration.incrementAndGet()
        val snap = _uiState.value.formulas
        val formulaId = snap.activeFormulaId ?: return
        val targetVar = snap.targetVar ?: return
        val summary = snap.allFormulas.find { it.id == formulaId } ?: return

        val knownInputs = summary.variables
            .filter { it.symbol != targetVar }
            .map { spec ->
                FormulaVarInput(
                    symbol = spec.symbol,
                    valueExpr = snap.knownValues[spec.symbol].orEmpty(),
                    unitId = snap.knownUnits[spec.symbol] ?: spec.defaultUnit,
                )
            }
        val allKnownFilled = knownInputs.all { it.valueExpr.isNotBlank() }

        val token = engine.createCancelToken()
        activeFormulaCancelToken = token

        _uiState.update { state ->
            state.copy(formulas = state.formulas.copy(isEvaluating = allKnownFilled))
        }

        formulaEvalJob = viewModelScope.launch {
            val (isolated, evalRes) = withContext(evalDispatcher) {
                val iso = if (summary.isCustom && !summary.customExpression.isNullOrBlank()) {
                    engine.isolateCustomFormulaVariable(summary.customExpression, targetVar)
                } else {
                    engine.isolateFormulaVariable(formulaId, targetVar)
                }
                val res = if (iso.ok && allKnownFilled) {
                    if (summary.isCustom && !summary.customExpression.isNullOrBlank()) {
                        engine.evaluateCustomFormula(
                            summary.customExpression,
                            targetVar,
                            knownInputs,
                            summary.customVarUnits,
                            token,
                        )
                    } else {
                        engine.evaluateFormula(formulaId, targetVar, knownInputs, token)
                    }
                } else {
                    null
                }
                iso to res
            }
            if (!isActive || gen != formulaGeneration.get()) return@launch
            if (activeFormulaCancelToken === token) {
                activeFormulaCancelToken = null
            }
            _uiState.update { state ->
                state.copy(
                    formulas = state.formulas.copy(
                        isolatedFormula = if (isolated.ok) isolated else state.formulas.isolatedFormula,
                        evalResult = evalRes,
                        isEvaluating = false,
                    ),
                )
            }
        }
    }

    private fun buildOverscanViewport(visible: Viewport2D, maxPoints: Int): Viewport2D {
        val xSpan = (visible.xMax - visible.xMin).coerceAtLeast(1e-6)
        val halfOverscan = xSpan * 0.5
        // 50% horizontal overscan on each side (total 2x visible width) for crisp density + seamless pan
        return visible.copy(
            xMin = visible.xMin - halfOverscan,
            xMax = visible.xMax + halfOverscan,
            maxPointsPerCurve = maxPoints,
        )
    }

    private fun isViewportComfortablyCovered(visible: Viewport2D, sampled: Viewport2D?): Boolean {
        if (sampled == null) return false
        val xSpan = visible.xMax - visible.xMin
        val ySpan = visible.yMax - visible.yMin
        val sXSpan = sampled.xMax - sampled.xMin
        val sYSpan = sampled.yMax - sampled.yMin
        if (xSpan <= 0.0 || ySpan <= 0.0 || sXSpan <= 0.0 || sYSpan <= 0.0) return false
        val edgeMargin = xSpan * 0.18
        val insideX =
            visible.xMin >= sampled.xMin + edgeMargin && visible.xMax <= sampled.xMax - edgeMargin
        val xZoomRatio = sXSpan / (2.0 * xSpan)
        val yZoomRatio = sYSpan / ySpan
        return insideX && xZoomRatio in 0.72..1.40 && yZoomRatio in 0.65..1.55
    }

    private fun didVisibleExceedSampled(visible: Viewport2D, sampled: Viewport2D?): Boolean {
        if (sampled == null) return false
        val tol = (visible.xMax - visible.xMin) * 0.01
        return visible.xMin < sampled.xMin - tol || visible.xMax > sampled.xMax + tol
    }

    private fun cancelInteractivePlotSample() {
        activeInteractivePlotToken?.cancel()
        activeInteractivePlotToken = null
        plotInteractiveJob?.cancel()
        plotInteractiveJob = null
        interactivePlotGeneration.incrementAndGet()
    }

    private fun maybeLaunchInteractivePlotSample() {
        // Let an in-flight fast pass finish so overscan refreshes continuously during rapid gestures
        if (plotInteractiveJob?.isActive == true) return
        val now = System.currentTimeMillis()
        val waitMs = (50L - (now - lastInteractivePlotStartMs)).coerceAtLeast(0L)

        val gen = interactivePlotGeneration.incrementAndGet()
        val token = engine.createCancelToken()
        activeInteractivePlotToken = token

        plotInteractiveJob = viewModelScope.launch {
            if (waitMs > 0L) {
                delay(waitMs)
            }
            if (!isActive || gen != interactivePlotGeneration.get()) return@launch

            val snapshot = _uiState.value.graphing
            val useCommaDec = _themePreferences.value.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
            val functionRows = snapshot.functions.mapIndexedNotNull { rowIdx, raw ->
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) return@mapIndexedNotNull null
                if (com.geekulator.app.ui.features.graphing.parseGraphPointSyntax(trimmed, useCommaDec) != null) {
                    null
                } else {
                    val missing = com.geekulator.app.ui.components.computeMissingClosingParens(trimmed)
                    val balanced = if (missing > 0) trimmed + ")".repeat(missing) else trimmed
                    val normalized = com.geekulator.app.ui.features.graphing.normalizeGraphExprForRust(
                        balanced,
                        useCommaDec,
                    )
                    rowIdx to normalized
                }
            }
            if (functionRows.isEmpty()) return@launch
            if (isViewportComfortablyCovered(snapshot.viewport, snapshot.sampledViewport)) return@launch

            lastInteractivePlotStartMs = System.currentTimeMillis()
            val overscanVp = buildOverscanViewport(snapshot.viewport, maxPoints = 960)
            val functionRowMap = functionRows.toMap()
            val derivMapping = snapshot.derivativeOverlayIndices
                .filter { it in functionRowMap }
                .sorted()
            val currentParams = snapshot.parameterValues
            val domainOverrides = buildMap {
                functionRows.forEachIndexed { curveIdx, (rowIdx, _) ->
                    snapshot.curveDomains[rowIdx]?.let { put(curveIdx, it) }
                }
            }
            val (batch, derivBatch, resolvedDerivMapping) = withContext(evalDispatcher) {
                val mainBatch = engine.samplePlotsWithParams(
                    functions = functionRows.map { it.second },
                    viewport = overscanVp,
                    includeFeatures = false,
                    params = currentParams,
                    cancelToken = token,
                    domains = domainOverrides,
                )
                if (mainBatch.ok && derivMapping.isNotEmpty() && !token.isCancelled()) {
                    val resolvedPairs = derivMapping.mapNotNull { rowIdx ->
                        functionRowMap[rowIdx]?.let { expr ->
                            resolveDerivativePlotExpression(expr, token)?.let { rowIdx to it }
                        }
                    }
                    if (resolvedPairs.isNotEmpty() && !token.isCancelled()) {
                        val dBatch = engine.samplePlotsWithParams(
                            functions = resolvedPairs.map { it.second },
                            viewport = overscanVp,
                            includeFeatures = false,
                            params = currentParams,
                            cancelToken = token,
                        )
                        Triple(mainBatch, dBatch, resolvedPairs.map { it.first })
                    } else {
                        Triple(mainBatch, null, emptyList())
                    }
                } else {
                    Triple(mainBatch, null, emptyList())
                }
            }
            if (!isActive || gen != interactivePlotGeneration.get()) return@launch
            if (activeInteractivePlotToken === token) {
                activeInteractivePlotToken = null
            }
            if (batch.ok) {
                _uiState.update { state ->
                    val prevSampled = state.graphing.sampledViewport
                    val hadVisibleGap = didVisibleExceedSampled(state.graphing.viewport, prevSampled)
                    state.copy(
                        graphing = state.graphing.copy(
                            batch = batch,
                            curveRowMapping = functionRows.map { it.first },
                            derivativeBatch = when {
                                derivMapping.isEmpty() -> null
                                derivBatch?.ok == true -> derivBatch
                                else -> state.graphing.derivativeBatch
                            },
                            derivativeCurveMapping = when {
                                derivMapping.isEmpty() -> emptyList()
                                derivBatch?.ok == true -> resolvedDerivMapping
                                else -> state.graphing.derivativeCurveMapping
                            },
                            sampledViewport = overscanVp,
                            batchRevision = state.graphing.batchRevision + 1L,
                            previousCoveredXRange = if (hadVisibleGap && prevSampled != null) {
                                prevSampled.xMin..prevSampled.xMax
                            } else {
                                null
                            },
                        ),
                    )
                }
                // If user moved even further while this fast pass ran, immediately refresh overscan again
                val after = _uiState.value.graphing
                if (!isViewportComfortablyCovered(after.viewport, after.sampledViewport)) {
                    plotInteractiveJob = null
                    maybeLaunchInteractivePlotSample()
                }
            }
        }
    }

    private fun resolveDerivativePlotExpression(
        rawExpr: String,
        token: CancelToken,
    ): String? {
        val cleaned = rawExpr.trim()
        if (cleaned.isEmpty()) return null
        val outcome = engine.evaluatePreview("d/dx($cleaned)", token)
        return when (outcome) {
            is EvalOutcome.Success -> when (val v = outcome.value) {
                is CalcValue.Symbolic -> v.plottableExpression.takeIf { it.isNotBlank() }
                is CalcValue.Scalar -> v.formatted.takeIf { it.isNotBlank() }
                else -> null
            }
            is EvalOutcome.Failure -> null
        }
    }

    private fun evaluateGraphPoint(
        rowIndex: Int,
        xExpr: String,
        yExpr: String,
        token: CancelToken,
    ): PlottedPointItem {
        fun evalCoord(expr: String): Pair<Double?, CalcError?> {
            val outcome = engine.evaluatePreview(expr, token)
            return when (outcome) {
                is EvalOutcome.Success -> when (val v = outcome.value) {
                    is CalcValue.Scalar -> {
                        val num = v.formatted.replace(",", ".").toDoubleOrNull()
                        if (num != null && num.isFinite()) num to null else null to CalcError.DomainError
                    }
                    else -> null to CalcError.DomainError
                }
                is EvalOutcome.Failure -> null to outcome.error
            }
        }
        val (xv, xErr) = evalCoord(xExpr)
        if (xv == null) return PlottedPointItem(rowIndex, Double.NaN, Double.NaN, xErr ?: CalcError.DomainError)
        val (yv, yErr) = evalCoord(yExpr)
        if (yv == null) return PlottedPointItem(rowIndex, Double.NaN, Double.NaN, yErr ?: CalcError.DomainError)
        return PlottedPointItem(rowIndex, xv, yv, null)
    }

    private fun schedulePlotSample(debounceMs: Long, allowRevealFallback: Boolean = false) {
        activePlotCancelToken?.cancel()
        activePlotCancelToken = null
        plotJob?.cancel()

        val gen = plotGeneration.incrementAndGet()
        val snapshot = _uiState.value.graphing
        val hasAnyNonBlank = snapshot.functions.any { it.isNotBlank() }

        if (!hasAnyNonBlank) {
            cancelInteractivePlotSample()
            _uiState.update { state ->
                state.copy(
                    graphing = state.graphing.copy(
                        batch = null,
                        curveRowMapping = emptyList(),
                        plottedPoints = emptyMap(),
                        derivativeBatch = null,
                        derivativeCurveMapping = emptyList(),
                        sampledViewport = null,
                        previousCoveredXRange = null,
                        isSampling = false,
                        selectedFeature = null,
                        detectedParameters = emptyList(),
                        parameterValues = emptyMap(),
                        areaRowIndex = null,
                        areaValue = null,
                    ),
                )
            }
            return
        }

        _uiState.update { state ->
            state.copy(graphing = state.graphing.copy(isSampling = true))
        }

        val token = engine.createCancelToken()
        activePlotCancelToken = token

        plotJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            if (!isActive || gen != plotGeneration.get()) return@launch

            // Settle pass supersedes any still-running interactive fast pass
            cancelInteractivePlotSample()

            val currentGraphing = _uiState.value.graphing
            val useCommaDec = _themePreferences.value.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
            val functionRows = mutableListOf<Pair<Int, String>>()
            val pointRows = mutableListOf<Triple<Int, String, String>>()
            currentGraphing.functions.forEachIndexed { rowIdx, raw ->
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) return@forEachIndexed
                val pt = com.geekulator.app.ui.features.graphing.parseGraphPointSyntax(trimmed, useCommaDec)
                if (pt != null) {
                    val normX = com.geekulator.app.ui.features.graphing.normalizeGraphExprForRust(
                        pt.first,
                        useCommaDec,
                    )
                    val normY = com.geekulator.app.ui.features.graphing.normalizeGraphExprForRust(
                        pt.second,
                        useCommaDec,
                    )
                    pointRows.add(Triple(rowIdx, normX, normY))
                } else {
                    val missing = com.geekulator.app.ui.components.computeMissingClosingParens(trimmed)
                    val balanced = if (missing > 0) trimmed + ")".repeat(missing) else trimmed
                    val normalized = com.geekulator.app.ui.features.graphing.normalizeGraphExprForRust(
                        balanced,
                        useCommaDec,
                    )
                    functionRows.add(rowIdx to normalized)
                }
            }
            if (functionRows.isEmpty() && pointRows.isEmpty()) return@launch

            val overscanVp = buildOverscanViewport(currentGraphing.viewport, maxPoints = 2560)
            val functionRowMap = functionRows.toMap()
            val derivMapping = currentGraphing.derivativeOverlayIndices
                .filter { it in functionRowMap }
                .sorted()

            data class PlotSampleOutcome(
                val mainBatch: PlotBatchResult?,
                val derivBatch: PlotBatchResult?,
                val resolvedDerivMapping: List<Int>,
                val points: Map<Int, PlottedPointItem>,
                val detectedParams: List<String>,
                val areaVal: Double?,
            )

            val currentParams = _uiState.value.graphing.parameterValues
            val activeAreaRow = _uiState.value.graphing.areaRowIndex
            val activeAreaLower = _uiState.value.graphing.areaLower
            val activeAreaUpper = _uiState.value.graphing.areaUpper

            val result = withContext(evalDispatcher) {
                val evaluatedPoints = buildMap<Int, PlottedPointItem> {
                    for ((rowIdx, xExpr, yExpr) in pointRows) {
                        if (token.isCancelled()) break
                        put(rowIdx, evaluateGraphPoint(rowIdx, xExpr, yExpr, token))
                    }
                }
                val functionExprs = functionRows.map { it.second }
                val detectedParams = if (functionExprs.isNotEmpty()) {
                    engine.detectPlotParameters(functionExprs)
                } else {
                    emptyList()
                }
                val effectiveParams = buildMap {
                    for (p in detectedParams) {
                        put(p, currentParams[p] ?: 1.0)
                    }
                }
                val domainOverrides = buildMap {
                    functionRows.forEachIndexed { curveIdx, (rowIdx, _) ->
                        currentGraphing.curveDomains[rowIdx]?.let { put(curveIdx, it) }
                    }
                }
                val mainBatch = if (functionRows.isNotEmpty() && !token.isCancelled()) {
                    engine.samplePlotsWithParams(
                        functions = functionExprs,
                        viewport = overscanVp,
                        includeFeatures = true,
                        params = effectiveParams,
                        cancelToken = token,
                        domains = domainOverrides,
                    )
                } else {
                    null
                }
                val (dBatch, dMapping) = if (
                    mainBatch?.ok == true &&
                    derivMapping.isNotEmpty() &&
                    !token.isCancelled()
                ) {
                    val resolvedPairs = derivMapping.mapNotNull { rowIdx ->
                        functionRowMap[rowIdx]?.let { expr ->
                            resolveDerivativePlotExpression(expr, token)?.let { rowIdx to it }
                        }
                    }
                    if (resolvedPairs.isNotEmpty() && !token.isCancelled()) {
                        engine.samplePlotsWithParams(
                            functions = resolvedPairs.map { it.second },
                            viewport = overscanVp,
                            includeFeatures = false,
                            params = effectiveParams,
                            cancelToken = token,
                        ) to resolvedPairs.map { it.first }
                    } else {
                        null to emptyList()
                    }
                } else {
                    null to emptyList()
                }
                val areaVal = if (activeAreaRow != null && !token.isCancelled()) {
                    val expr = functionRowMap[activeAreaRow]
                    if (expr != null) {
                        val integral = engine.integratePlotCurve(
                            expression = expr,
                            a = activeAreaLower,
                            b = activeAreaUpper,
                            params = effectiveParams,
                            cancelToken = token,
                        )
                        if (integral.ok && integral.area.isFinite()) integral.area else null
                    } else {
                        null
                    }
                } else {
                    null
                }
                PlotSampleOutcome(mainBatch, dBatch, dMapping, evaluatedPoints, detectedParams, areaVal)
            }
            if (!isActive || gen != plotGeneration.get()) return@launch
            if (activePlotCancelToken === token) {
                activePlotCancelToken = null
            }
            _uiState.update { state ->
                val prevSampled = state.graphing.sampledViewport
                val hadVisibleGap =
                    allowRevealFallback && didVisibleExceedSampled(state.graphing.viewport, prevSampled)
                val mainOk = result.mainBatch?.ok == true
                state.copy(
                    graphing = state.graphing.copy(
                        batch = when {
                            functionRows.isEmpty() -> null
                            mainOk -> result.mainBatch
                            else -> state.graphing.batch
                        },
                        curveRowMapping = if (functionRows.isEmpty()) emptyList() else functionRows.map { it.first },
                        plottedPoints = result.points,
                        derivativeBatch = when {
                            derivMapping.isEmpty() -> null
                            result.derivBatch?.ok == true -> result.derivBatch
                            else -> state.graphing.derivativeBatch
                        },
                        derivativeCurveMapping = when {
                            derivMapping.isEmpty() -> emptyList()
                            result.derivBatch?.ok == true -> result.resolvedDerivMapping
                            else -> state.graphing.derivativeCurveMapping
                        },
                        sampledViewport = when {
                            functionRows.isEmpty() -> overscanVp
                            mainOk -> overscanVp
                            else -> state.graphing.sampledViewport
                        },
                        batchRevision = if (mainOk || functionRows.isEmpty()) {
                            state.graphing.batchRevision + 1L
                        } else {
                            state.graphing.batchRevision
                        },
                        detectedParameters = result.detectedParams,
                        parameterValues = buildMap {
                            for (p in result.detectedParams) {
                                put(p, state.graphing.parameterValues[p] ?: 1.0)
                            }
                        },
                        areaRowIndex = state.graphing.areaRowIndex?.takeIf { it in functionRowMap },
                        areaValue = result.areaVal,
                        previousCoveredXRange = if (mainOk && hadVisibleGap && prevSampled != null) {
                            prevSampled.xMin..prevSampled.xMax
                        } else {
                            null
                        },
                        isSampling = false,
                    ),
                )
            }
        }
    }

    fun onUpdateStatsRows(rows: List<Pair<String, String>>) {
        _uiState.update { state ->
            state.copy(statistics = state.statistics.copy(rows = rows))
        }
        viewModelScope.launch(evalDispatcher) {
            sessionPersistenceRepository.persistStatRows(rows)
        }
        recomputeStatistics()
    }

    fun onSelectRegressionKind(kind: RegressionKind) {
        _uiState.update { state ->
            val targetDegree = if (
                kind == RegressionKind.POLYNOMIAL &&
                state.statistics.bestFitKind == RegressionKind.POLYNOMIAL &&
                state.statistics.bestFitDegree != null
            ) {
                state.statistics.bestFitDegree
            } else {
                state.statistics.regressionDegree
            }
            state.copy(
                statistics = state.statistics.copy(
                    regressionKind = kind,
                    regressionDegree = targetDegree,
                ),
            )
        }
        recomputeStatistics()
    }

    fun onSetRegressionDegree(degree: Int) {
        _uiState.update { state ->
            state.copy(statistics = state.statistics.copy(regressionDegree = degree.coerceIn(1, 6)))
        }
        recomputeStatistics()
    }

    fun onUpdateDistribution(
        kind: DistributionKind,
        x: String,
        param1: String,
        param2: String,
    ) {
        _uiState.update { state ->
            state.copy(
                statistics = state.statistics.copy(
                    distributionKind = kind,
                    distX = x,
                    distParam1 = param1,
                    distParam2 = param2,
                ),
            )
        }
        recomputeDistribution()
    }

    private fun recomputeStatistics() {
        activeStatsCancelToken?.cancel()
        activeStatsCancelToken = null
        statsJob?.cancel()

        val gen = statsGeneration.incrementAndGet()
        val snap = _uiState.value.statistics
        val xsAll = snap.rows.mapNotNull { it.first.trim().replace(',', '.').toDoubleOrNull() }
        val ysAll = snap.rows.mapNotNull { it.second.trim().replace(',', '.').toDoubleOrNull() }
        val paired = snap.rows.mapNotNull { (xStr, yStr) ->
            val x = xStr.trim().replace(',', '.').toDoubleOrNull()
            val y = yStr.trim().replace(',', '.').toDoubleOrNull()
            if (x != null && y != null) x to y else null
        }

        val token = engine.createCancelToken()
        activeStatsCancelToken = token

        data class StatsOutcome(
            val statsX: DescriptiveStats?,
            val statsY: DescriptiveStats?,
            val reg: RegressionResult?,
            val bestKind: RegressionKind?,
            val bestDegree: Int?,
            val bestR2: Double?,
        )

        statsJob = viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                val statsX = if (xsAll.isNotEmpty()) {
                    engine.computeDescriptiveStats(xsAll, token)
                } else {
                    null
                }
                val statsY = if (ysAll.isNotEmpty()) {
                    engine.computeDescriptiveStats(ysAll, token)
                } else {
                    null
                }
                val pairedXs = paired.map { it.first }
                val pairedYs = paired.map { it.second }
                val regRes = if (paired.size >= 2) {
                    val deg = if (snap.regressionKind == RegressionKind.POLYNOMIAL) {
                        snap.regressionDegree
                    } else {
                        1
                    }
                    engine.computeRegression(
                        xs = pairedXs,
                        ys = pairedYs,
                        kind = snap.regressionKind,
                        degree = deg,
                        cancelToken = token,
                    )
                } else {
                    null
                }
                var bestKind: RegressionKind? = null
                var bestDeg: Int? = null
                var bestR2 = Double.NEGATIVE_INFINITY
                if (paired.size >= 2 && !token.isCancelled()) {
                    // Evaluate all models including polynomial degrees 2, 3, and 4 in simplicity order;
                    // require > 1e-4 R² improvement so simpler models win ties.
                    val candidates = listOf(
                        RegressionKind.LINEAR to 1,
                        RegressionKind.EXPONENTIAL to 1,
                        RegressionKind.LOGARITHMIC to 1,
                        RegressionKind.POWER to 1,
                        RegressionKind.POLYNOMIAL to 2,
                        RegressionKind.POLYNOMIAL to 3,
                        RegressionKind.POLYNOMIAL to 4,
                    )
                    for ((candKind, candDeg) in candidates) {
                        if (token.isCancelled()) break
                        val matchesCurrent = candKind == snap.regressionKind &&
                            (candKind != RegressionKind.POLYNOMIAL || candDeg == snap.regressionDegree)
                        val r = if (matchesCurrent && regRes != null) {
                            regRes
                        } else {
                            engine.computeRegression(
                                xs = pairedXs,
                                ys = pairedYs,
                                kind = candKind,
                                degree = candDeg,
                                cancelToken = token,
                            )
                        }
                        if (r.ok && r.rSquared.isFinite() && r.rSquared > bestR2 + 1e-4) {
                            bestR2 = r.rSquared
                            bestKind = candKind
                            bestDeg = if (candKind == RegressionKind.POLYNOMIAL) candDeg else null
                        }
                    }
                }
                StatsOutcome(
                    statsX = statsX,
                    statsY = statsY,
                    reg = regRes,
                    bestKind = bestKind,
                    bestDegree = bestDeg,
                    bestR2 = if (bestKind != null) bestR2 else null,
                )
            }
            if (!isActive || gen != statsGeneration.get()) return@launch
            if (activeStatsCancelToken === token) {
                activeStatsCancelToken = null
            }
            _uiState.update { state ->
                state.copy(
                    statistics = state.statistics.copy(
                        statsX = outcome.statsX,
                        statsY = outcome.statsY,
                        regressionResult = outcome.reg,
                        bestFitKind = outcome.bestKind,
                        bestFitDegree = outcome.bestDegree,
                        bestFitRSquared = outcome.bestR2,
                    ),
                )
            }
        }
    }

    private fun recomputeDistribution() {
        val snap = _uiState.value.statistics
        val x = snap.distX.trim().toDoubleOrNull()
        val p1 = snap.distParam1.trim().toDoubleOrNull()
        val p2 = snap.distParam2.trim().toDoubleOrNull() ?: 1.0
        if (x == null || p1 == null) {
            _uiState.update { state ->
                state.copy(
                    statistics = state.statistics.copy(
                        distributionValue = null,
                        distributionHasError = true,
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            val res = withContext(evalDispatcher) {
                engine.computeDistribution(snap.distributionKind, x, p1, p2)
            }
            _uiState.update { state ->
                state.copy(
                    statistics = state.statistics.copy(
                        distributionValue = if (res.ok) res.value else null,
                        distributionHasError = !res.ok,
                    ),
                )
            }
        }
    }

    fun onSetPaletteMode(mode: ThemePaletteMode) {
        _themePreferences.update { it.copy(paletteMode = mode) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setPaletteMode(mode)
        }
    }

    fun onSetAppearanceMode(mode: ThemeAppearanceMode) {
        _themePreferences.update { it.copy(appearanceMode = mode) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setAppearanceMode(mode)
        }
    }

    fun onSetAmoledBlack(enabled: Boolean) {
        _themePreferences.update { it.copy(amoledBlack = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setAmoledBlack(enabled)
        }
    }

    fun onSetContrastLevel(level: ThemeContrastLevel) {
        _themePreferences.update { it.copy(contrastLevel = level) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setContrastLevel(level)
        }
    }

    fun onSetSurfaceTintStrength(strength: Float) {
        val clamped = strength.coerceIn(0f, 1f)
        _themePreferences.update { it.copy(surfaceTintStrength = clamped) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setSurfaceTintStrength(clamped)
        }
    }

    fun onSetClassicDestructiveColors(enabled: Boolean) {
        _themePreferences.update { it.copy(classicDestructiveColors = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setClassicDestructiveColors(enabled)
        }
    }

    fun onSetCornerRoundness(roundness: Float) {
        val clamped = roundness.coerceIn(0.01f, 1.00f)
        _themePreferences.update { it.copy(cornerRoundness = clamped) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setCornerRoundness(clamped)
        }
    }

    fun onSetMotionBounceMode(mode: MotionBounceMode) {
        _themePreferences.update { it.copy(motionBounceMode = mode) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setMotionBounceMode(mode)
        }
    }

    fun onSetShowKeyBorders(enabled: Boolean) {
        _themePreferences.update { it.copy(showKeyBorders = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setShowKeyBorders(enabled)
        }
    }

    fun onSetHapticsEnabled(enabled: Boolean) {
        _themePreferences.update { it.copy(hapticsEnabled = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setHapticsEnabled(enabled)
        }
    }

    fun onSetLanguageMode(mode: AppLanguageMode) {
        _themePreferences.update { it.copy(languageMode = mode) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setLanguageMode(mode)
        }
    }

    fun onSetNumberFormatStyle(style: NumberFormatStyle) {
        _themePreferences.update { it.copy(numberFormatStyle = style) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setNumberFormatStyle(style)
        }
    }

    fun onSetMultiplicationSignStyle(style: MultiplicationSignStyle) {
        _themePreferences.update { it.copy(multiplicationSignStyle = style) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setMultiplicationSignStyle(style)
        }
    }

    fun onSetPercentageMode(mode: PercentageMode) {
        _themePreferences.update { it.copy(percentageMode = mode) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setPercentageMode(mode)
            engine.setPercentageMode(mode)
            val expr = _uiState.value.expression
            if (expr.isNotBlank()) {
                withContext(Dispatchers.Main.immediate) {
                    updateExpressionInternal(
                        newExpression = expr,
                        newCursor = _uiState.value.cursorPosition,
                        newActiveSlot = _uiState.value.activeSlotRange,
                    )
                }
            }
        }
    }

    fun onReorderTabs(newOrder: List<CalculatorFeature>) {
        val normalized = (newOrder + CalculatorFeature.entries).distinct()
        _themePreferences.update { it.copy(tabOrder = normalized) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setTabOrder(normalized)
        }
    }

    fun onToggleTabEnabled(feature: CalculatorFeature, enabled: Boolean) {
        if (feature == CalculatorFeature.EXPRESSION) return
        val nextDisabled = if (enabled) {
            _themePreferences.value.disabledTabs - feature
        } else {
            _themePreferences.value.disabledTabs + feature
        }
        _themePreferences.update { it.copy(disabledTabs = nextDisabled) }
        // Never leave the user stranded on a tab they just disabled
        if (!enabled && _uiState.value.activeFeature == feature) {
            _uiState.update { state ->
                state.copy(activeFeature = CalculatorFeature.EXPRESSION)
            }
        }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setDisabledTabs(nextDisabled)
        }
    }

    fun onReorderKeypadModes(newOrder: List<KeypadContext>) {
        val normalized = (newOrder + KeypadContext.entries).distinct()
        _themePreferences.update { it.copy(keypadModeOrder = normalized) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setKeypadModeOrder(normalized)
        }
    }

    fun onToggleKeypadModeEnabled(context: KeypadContext, enabled: Boolean) {
        val currentDisabled = _themePreferences.value.disabledKeypadModes
        val nextDisabled = if (enabled) {
            currentDisabled - context
        } else {
            val candidate = currentDisabled + context
            // Always keep at least one keypad mode enabled
            if (candidate.size >= KeypadContext.entries.size) return
            candidate
        }
        _themePreferences.update { it.copy(disabledKeypadModes = nextDisabled) }
        val enabledList = _themePreferences.value.orderedEnabledKeypadContexts()
        if (!enabled && _uiState.value.keypadContext == context) {
            _uiState.update { state ->
                state.copy(keypadContext = enabledList.first())
            }
        }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setDisabledKeypadModes(nextDisabled)
        }
    }

    fun onSetShowUndoRedoButtons(enabled: Boolean) {
        _themePreferences.update { it.copy(showUndoRedoButtons = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setShowUndoRedoButtons(enabled)
        }
    }

    fun onSetShowCopyPasteButtons(enabled: Boolean) {
        _themePreferences.update { it.copy(showCopyPasteButtons = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setShowCopyPasteButtons(enabled)
        }
    }

    fun onSetShowFormulaLatexCopyButton(enabled: Boolean) {
        _themePreferences.update { it.copy(showFormulaLatexCopyButton = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setShowFormulaLatexCopyButton(enabled)
        }
    }

    fun onSetPrefillGraphExamples(enabled: Boolean) {
        _themePreferences.update { it.copy(prefillGraphExamples = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setPrefillGraphExamples(enabled)
        }
    }

    fun onSetAdaptAppIconToTheme(enabled: Boolean) {
        _themePreferences.update { it.copy(adaptAppIconToTheme = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setAdaptAppIconToTheme(enabled)
        }
    }

    fun onSetManualAppIconAlias(aliasName: String?) {
        val clean = aliasName?.takeIf { it.isNotBlank() }
        _themePreferences.update { it.copy(manualAppIconAlias = clean) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setManualAppIconAlias(clean)
        }
    }

    fun onSetDeveloperMenuUnlocked(unlocked: Boolean) {
        _themePreferences.update { it.copy(developerMenuUnlocked = unlocked) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setDeveloperMenuUnlocked(unlocked)
        }
    }

    fun onSetShowGraphDebugOverlay(enabled: Boolean) {
        _themePreferences.update { it.copy(showGraphDebugOverlay = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setShowGraphDebugOverlay(enabled)
        }
    }

    fun runDeveloperStressTest(
        expression: String,
        onCompleted: (elapsedMs: Long, summary: String) -> Unit,
    ) {
        viewModelScope.launch(evalDispatcher) {
            val token = engine.createCancelToken()
            val startNs = System.nanoTime()
            val outcome = engine.evaluatePreview(expression, token)
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            val summary = when (outcome) {
                is EvalOutcome.Success -> when (val v = outcome.value) {
                    is CalcValue.Scalar -> v.formatted
                    is CalcValue.Symbolic -> v.pretty
                    is CalcValue.Quantity -> "${v.formatted} ${v.unit}"
                    is CalcValue.Complex -> v.formattedRect
                    is CalcValue.Matrix -> "${v.rows}×${v.cols}"
                    is CalcValue.Boolean -> v.value.toString()
                }
                is EvalOutcome.Failure -> outcome.error::class.simpleName ?: "Error"
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                onCompleted(elapsedMs, summary)
            }
        }
    }

    fun formatExpressionAsLatex(expression: String, onFormatted: (String) -> Unit) {
        if (expression.isBlank()) {
            onFormatted("")
            return
        }
        viewModelScope.launch(evalDispatcher) {
            val latex = engine.formatLatex(expression)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                onFormatted(latex)
            }
        }
    }

    fun onClearSessionVariablesAndFunctions() {
        viewModelScope.launch(evalDispatcher) {
            engine.listVariables().forEach { engine.deleteVariable(it.name) }
            engine.listFunctions().forEach { engine.deleteFunction(it.name) }
            syncSessionFromStorage()
        }
    }

    fun onSetUseLatexFontForFormulas(enabled: Boolean) {
        _themePreferences.update { it.copy(useLatexFontForFormulas = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setUseLatexFontForFormulas(enabled)
        }
    }

    fun onSetPaletteStyle(style: PaletteStyle) {
        _themePreferences.update { it.copy(paletteStyle = style) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setPaletteStyle(style)
        }
    }

    fun onSetCustomSeedColor(hue: Float, chroma: Float) {
        val h = hue.coerceIn(0f, 360f)
        val c = chroma.coerceIn(0.25f, 1.0f)
        _themePreferences.update {
            it.copy(
                paletteMode = ThemePaletteMode.CUSTOM,
                customSeedHue = h,
                customSeedChroma = c,
            )
        }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setPaletteMode(ThemePaletteMode.CUSTOM)
            themePreferencesRepository.setCustomSeedColor(h, c)
        }
    }

    fun onSetKeyColorLayout(layout: KeyColorLayout) {
        _themePreferences.update { it.copy(keyColorLayout = layout) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setKeyColorLayout(layout)
        }
    }

    fun onSetHapticStyle(style: HapticStyle) {
        _themePreferences.update { it.copy(hapticStyle = style) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setHapticStyle(style)
        }
    }

    fun onSetNeighborRippleEnabled(enabled: Boolean) {
        _themePreferences.update { it.copy(neighborRippleEnabled = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setNeighborRippleEnabled(enabled)
        }
    }

    fun onSetDisplayPrecision(config: DisplayPrecisionConfig) {
        val clamped = config.copy(
            digits = config.digits.coerceIn(
                DisplayPrecisionConfig.MIN_DIGITS,
                DisplayPrecisionConfig.MAX_DIGITS,
            ),
        )
        _themePreferences.update { it.copy(displayPrecision = clamped) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setDisplayPrecision(clamped)
            engine.setDisplayPrecision(clamped.effectiveDigits)
            val expr = _uiState.value.expression
            if (expr.isNotBlank()) {
                withContext(Dispatchers.Main.immediate) {
                    updateExpressionInternal(
                        newExpression = expr,
                        newCursor = _uiState.value.cursorPosition,
                        newActiveSlot = _uiState.value.activeSlotRange,
                        recordUndo = false,
                    )
                }
            }
            if (_uiState.value.activeFeature == CalculatorFeature.CONVERTER) {
                recomputeConverterBatch()
            }
        }
    }

    fun onSetKeepScreenOn(enabled: Boolean) {
        _themePreferences.update { it.copy(keepScreenOn = enabled) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setKeepScreenOn(enabled)
        }
    }

    fun onSetFontFamily(fontFamily: AppFontFamily) {
        _themePreferences.update { it.copy(fontFamily = fontFamily) }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setFontFamily(fontFamily)
        }
    }

    fun onSetCustomFont(path: String, displayName: String) {
        _themePreferences.update {
            it.copy(
                fontFamily = AppFontFamily.CUSTOM,
                customFontPath = path,
                customFontName = displayName,
            )
        }
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.setCustomFont(path, displayName)
        }
    }

    suspend fun exportSessionBackupJson(includeTheme: Boolean = false): String = withContext(evalDispatcher) {
        val sessionJson = engine.exportSessionJson()
        SessionBackupCodec.encode(
            sessionJson = sessionJson,
            history = _uiState.value.historyItems,
            themePreferences = if (includeTheme) _themePreferences.value else null,
        )
    }

    suspend fun importSessionBackupJson(rawJson: String): Boolean {
        val payload = SessionBackupCodec.decode(rawJson) ?: return false
        val imported = withContext(evalDispatcher) {
            if (payload.sessionJson != null) {
                if (!engine.importSessionJson(payload.sessionJson)) {
                    return@withContext null
                }
                sessionPersistenceRepository.persistEngineScope(engine)
            }
            if (payload.themePreferences != null) {
                themePreferencesRepository.applyBackupPreferences(payload.themePreferences)
                engine.setPercentageMode(payload.themePreferences.percentageMode)
                engine.setDisplayPrecision(payload.themePreferences.displayPrecision.effectiveDigits)
            }
            val updatedHistory = if (payload.history != null) {
                sessionPersistenceRepository.replaceHistory(payload.history)
            } else {
                _uiState.value.historyItems
            }
            Triple(
                updatedHistory,
                engine.listVariables() to engine.listFunctions(),
                engine.getAngleMode(),
            )
        } ?: return false

        val (history, scopePair, angleUnit) = imported
        if (payload.themePreferences != null) {
            val restoredPrefs = payload.themePreferences.copy(
                customFontPath = _themePreferences.value.customFontPath,
                customFontName = _themePreferences.value.customFontName,
            )
            _themePreferences.value = restoredPrefs
        }
        _uiState.update { state ->
            state.copy(
                angleUnit = angleUnit,
                historyItems = history,
                committedHistory = history.map { it.expression to it.resultDisplay },
                savedVariables = scopePair.first,
                savedFunctions = scopePair.second,
            )
        }
        return true
    }

    fun onImportStatsDataset(rawText: String): Boolean {
        val parsed = parseImportedStatsRows(rawText)
        if (parsed.isEmpty()) return false
        onUpdateStatsRows(parsed)
        return true
    }

    private fun parseImportedStatsRows(raw: String): List<Pair<String, String>> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        // Normalize a single numeric token (allow comma decimals when unambiguous)
        fun normalizeNumberToken(tok: String): String? {
            val cleaned = tok.trim().replace(',', '.')
            return if (cleaned.toDoubleOrNull() != null) cleaned else null
        }

        // Check if multi-line 2-column X/Y data (separated by tab, semicolon, whitespace, or comma)
        if (lines.size >= 2) {
            val multiColRows = mutableListOf<Pair<String, String>>()
            var allTwoCol = true
            for (line in lines) {
                val parts = when {
                    '\t' in line -> line.split('\t')
                    ';' in line -> line.split(';')
                    ',' in line && line.split(',').size == 2 &&
                        line.split(',').all { it.trim().toDoubleOrNull() != null } -> line.split(',')
                    else -> line.split(Regex("\\s+"))
                }.map { it.trim() }.filter { it.isNotEmpty() }

                if (parts.size == 2) {
                    val x = normalizeNumberToken(parts[0])
                    val y = normalizeNumberToken(parts[1])
                    if (x != null && y != null) {
                        multiColRows.add(x to y)
                    } else {
                        allTwoCol = false
                        break
                    }
                } else {
                    allTwoCol = false
                    break
                }
            }
            if (allTwoCol && multiColRows.isNotEmpty()) {
                return multiColRows.take(100)
            }
        }

        // Otherwise parse as 1D list of numbers (space, newline, semicolon, tab, or comma separated)
        val hasDecimalDot = '.' in raw
        val splitRegex = if (hasDecimalDot || ';' !in raw) {
            Regex("[\\s,;]+")
        } else {
            Regex("[\\s;]+")
        }
        val tokens = raw.split(splitRegex)
            .mapNotNull { tok -> normalizeNumberToken(tok) }
            .take(100)
        return tokens.map { x -> x to "" }
    }

    fun onResetThemeDefaults() {
        val preservedFavorites = _themePreferences.value.favoriteFormulaIds
        val preservedRecents = _themePreferences.value.recentFormulaIds
        _themePreferences.value = UserThemePreferences(
            favoriteFormulaIds = preservedFavorites,
            recentFormulaIds = preservedRecents,
        )
        viewModelScope.launch(evalDispatcher) {
            themePreferencesRepository.resetToDefaults()
            themePreferencesRepository.setFavoriteFormulaIds(preservedFavorites)
            themePreferencesRepository.setRecentFormulaIds(preservedRecents)
            engine.setPercentageMode(PercentageMode.RELATIVE)
            engine.setDisplayPrecision(DisplayPrecisionConfig.AUTO.effectiveDigits)
        }
    }

    private fun updateExpressionInternal(
        newExpression: String,
        newCursor: Int,
        newActiveSlot: IntRange?,
        recordUndo: Boolean = true,
    ) {
        cancelInFlightEvaluation()
        val generation = requestGeneration.incrementAndGet()
        val clampedCursor = newCursor.coerceIn(0, newExpression.length)
        val previousState = _uiState.value
        if (recordUndo && previousState.expression != newExpression) {
            pushUndoSnapshot(previousState.expression, previousState.cursorPosition)
        }
        val canUndoNow = undoStack.isNotEmpty()
        val canRedoNow = redoStack.isNotEmpty()

        if (newExpression.isBlank()) {
            _uiState.update {
                it.copy(
                    expression = newExpression,
                    cursorPosition = clampedCursor,
                    activeSlotRange = null,
                    previewValue = null,
                    previewDisplay = null,
                    previewExactRational = null,
                    committedValue = null,
                    committedDisplay = null,
                    committedExactRational = null,
                    committedAlternateDisplay = null,
                    committedDisclosureMode = ResultDisclosureMode.DEFAULT,
                    committedSteps = emptyList(),
                    error = null,
                    errorSpan = null,
                    isEvaluating = false,
                    canUndo = canUndoNow,
                    canRedo = canRedoNow,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                expression = newExpression,
                cursorPosition = clampedCursor,
                activeSlotRange = newActiveSlot,
                previewValue = null,
                previewDisplay = null,
                previewExactRational = null,
                committedValue = null,
                committedDisplay = null,
                committedExactRational = null,
                committedAlternateDisplay = null,
                committedDisclosureMode = ResultDisclosureMode.DEFAULT,
                committedSteps = emptyList(),
                error = null,
                errorSpan = null,
                isEvaluating = true,
                canUndo = canUndoNow,
                canRedo = canRedoNow,
            )
        }

        val token = engine.createCancelToken()
        activeCancelToken = token

        evalJob = viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                engine.evaluatePreview(newExpression, token)
            }

            if (!isActive || generation != requestGeneration.get()) {
                return@launch
            }

            if (activeCancelToken === token) {
                activeCancelToken = null
            }

            when (outcome) {
                is EvalOutcome.Success -> {
                    if (token.isCancelled()) {
                        _uiState.update { it.copy(isEvaluating = false) }
                        return@launch
                    }
                    when (val value = outcome.value) {
                        is CalcValue.Scalar -> {
                            _uiState.update {
                                it.copy(
                                    previewValue = value,
                                    previewDisplay = value.formatted,
                                    previewExactRational = value.exactRational,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }

                        is CalcValue.Complex -> {
                            _uiState.update {
                                it.copy(
                                    previewValue = value,
                                    previewDisplay = value.formattedRect,
                                    previewExactRational = null,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }

                        is CalcValue.Quantity -> {
                            _uiState.update {
                                it.copy(
                                    previewValue = value,
                                    previewDisplay = value.formatted,
                                    previewExactRational = null,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }

                        is CalcValue.Symbolic -> {
                            _uiState.update {
                                it.copy(
                                    previewValue = value,
                                    previewDisplay = value.pretty,
                                    previewExactRational = null,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }

                        is CalcValue.Matrix -> {
                            _uiState.update {
                                it.copy(
                                    previewValue = value,
                                    previewDisplay = "[${value.rows}×${value.cols}]",
                                    previewExactRational = null,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }

                        is CalcValue.Boolean -> {
                            _uiState.update {
                                it.copy(
                                    previewValue = value,
                                    previewDisplay = value.value.toString(),
                                    previewExactRational = null,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }
                    }
                }

                is EvalOutcome.Failure -> {
                    val mappedError = errorMapper.mapPreview(outcome.error)
                    if (mappedError == null) {
                        _uiState.update {
                            it.copy(
                                previewValue = null,
                                previewDisplay = null,
                                previewExactRational = null,
                                error = null,
                                errorSpan = null,
                                isEvaluating = false,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                previewValue = null,
                                previewDisplay = null,
                                previewExactRational = null,
                                error = mappedError,
                                errorSpan = spanOrNull(outcome.error),
                                isEvaluating = false,
                            )
                        }
                    }
                }
            }
        }
    }

    fun onCommit() {
        cancelInFlightEvaluation()
        val generation = requestGeneration.incrementAndGet()
        val rawExpression = _uiState.value.expression
        val missingParens = com.geekulator.app.ui.components.computeMissingClosingParens(rawExpression)
        val expression = if (rawExpression.isNotBlank() && missingParens > 0) {
            rawExpression + ")".repeat(missingParens)
        } else {
            rawExpression
        }

        _uiState.update {
            it.copy(
                expression = expression,
                cursorPosition = if (expression != rawExpression) expression.length else it.cursorPosition,
                activeSlotRange = if (expression != rawExpression) null else it.activeSlotRange,
                error = null,
                errorSpan = null,
                isEvaluating = true,
            )
        }

        evalJob = viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                engine.commitExpression(expression)
            }

            if (!isActive || generation != requestGeneration.get()) {
                return@launch
            }

            when (outcome) {
                is EvalOutcome.Success -> {
                    val value = outcome.value
                    val displayStr = when (value) {
                        is CalcValue.Scalar -> value.formatted
                        is CalcValue.Complex -> value.formattedRect
                        is CalcValue.Quantity -> value.formatted
                        is CalcValue.Symbolic -> value.pretty
                        is CalcValue.Matrix -> "[${value.rows}×${value.cols}]"
                        is CalcValue.Boolean -> value.value.toString()
                    }
                    val exactRational = (value as? CalcValue.Scalar)?.exactRational

                    val stepsToken = engine.createCancelToken()
                    val (persistedHistory, vars, funcs, computedSteps) = withContext(evalDispatcher) {
                        val hist = if (expression.isNotBlank()) {
                            sessionPersistenceRepository.recordHistory(expression, displayStr)
                        } else {
                            emptyList()
                        }
                        sessionPersistenceRepository.persistEngineScope(engine)
                        val stepTrace = if (expression.isNotBlank()) {
                            runCatching { engine.explainExpression(expression, stepsToken) }
                                .getOrNull()
                                ?.takeIf { it.ok && it.steps.size >= 2 }
                                ?.steps
                                .orEmpty()
                        } else {
                            emptyList()
                        }
                        CommitSideEffects(hist, engine.listVariables(), engine.listFunctions(), stepTrace)
                    }

                    if (!isActive || generation != requestGeneration.get()) {
                        return@launch
                    }

                    _uiState.update { state ->
                        val updatedItems = if (persistedHistory.isNotEmpty()) {
                            persistedHistory
                        } else {
                            state.historyItems
                        }
                        val updatedHistory = if (persistedHistory.isNotEmpty()) {
                            persistedHistory.map { it.expression to it.resultDisplay }
                        } else if (expression.isNotBlank()) {
                            (listOf(expression to displayStr) + state.committedHistory).take(100)
                        } else {
                            state.committedHistory
                        }
                        state.copy(
                            previewDisplay = null,
                            previewExactRational = null,
                            committedValue = value,
                            committedDisplay = displayStr,
                            committedExactRational = exactRational,
                            committedAlternateDisplay = null,
                            committedDisclosureMode = ResultDisclosureMode.DEFAULT,
                            committedSteps = computedSteps,
                            error = null,
                            errorSpan = null,
                            isEvaluating = false,
                            committedHistory = updatedHistory,
                            historyItems = updatedItems,
                            savedVariables = vars,
                            savedFunctions = funcs,
                        )
                    }
                }

                is EvalOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            previewDisplay = null,
                            previewExactRational = null,
                            committedSteps = emptyList(),
                            error = errorMapper.mapCommit(outcome.error),
                            errorSpan = spanOrNull(outcome.error),
                            isEvaluating = false,
                        )
                    }
                }
            }
        }
    }

    fun onClear() {
        cancelInFlightEvaluation()
        requestGeneration.incrementAndGet()
        val current = _uiState.value
        if (current.expression.isNotEmpty()) {
            pushUndoSnapshot(current.expression, current.cursorPosition)
        }
        val canUndoNow = undoStack.isNotEmpty()
        val canRedoNow = redoStack.isNotEmpty()
        _uiState.update { state ->
            CalculatorUiState(
                keypadContext = state.keypadContext,
                angleUnit = state.angleUnit,
                activeFeature = state.activeFeature,
                committedHistory = state.committedHistory,
                historyItems = state.historyItems,
                canUndo = canUndoNow,
                canRedo = canRedoNow,
                savedVariables = state.savedVariables,
                savedFunctions = state.savedFunctions,
                graphing = state.graphing,
                statistics = state.statistics,
                converter = state.converter,
                formulas = state.formulas,
            )
        }
    }

    override fun onCleared() {
        cancelInFlightEvaluation()
        cancelInteractivePlotSample()
        activeFormulaCancelToken?.cancel()
        activeFormulaCancelToken = null
        formulaEvalJob?.cancel()
        activePlotCancelToken?.cancel()
        activePlotCancelToken = null
        plotJob?.cancel()
        activeStatsCancelToken?.cancel()
        activeStatsCancelToken = null
        statsJob?.cancel()
        activeCustomFormulaCancelToken?.cancel()
        activeCustomFormulaCancelToken = null
        customFormulaAnalyzeJob?.cancel()
        super.onCleared()
    }

    private fun cancelInFlightEvaluation() {
        activeCancelToken?.cancel()
        activeCancelToken = null
        evalJob?.cancel()
        evalJob = null
        disclosureJob?.cancel()
        disclosureJob = null
    }

    private fun spanOrNull(error: CalcError): IntRange? {
        if (error !is CalcError.Syntax || error.length <= 0 || error.position < 0) {
            return null
        }
        val endExclusive = (error.position.toLong() + error.length.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        return if (endExclusive > error.position) {
            error.position until endExclusive
        } else {
            null
        }
    }

    private data class CommitSideEffects(
        val history: List<com.geekulator.app.domain.model.HistoryRecord>,
        val variables: List<com.geekulator.app.domain.model.SessionVariable>,
        val functions: List<com.geekulator.app.domain.model.SessionFunction>,
        val steps: List<com.geekulator.app.domain.model.SolutionStep>,
    )

    private companion object {
        const val MAX_UNDO_HISTORY = 50
    }
}
