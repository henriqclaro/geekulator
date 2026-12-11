package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.ConvertedUnitItem
import com.geekulator.app.domain.model.CustomFormulaAnalysis
import com.geekulator.app.domain.model.CustomFormulaDiscipline
import com.geekulator.app.domain.model.CustomFormulaVarInfo
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.FavoriteConversionPair
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.domain.model.FormulaEvalResult
import com.geekulator.app.domain.model.FormulaSummary
import com.geekulator.app.domain.model.HistoryRecord
import com.geekulator.app.domain.model.IsolatedFormula
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.PlotDomainRange
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.domain.model.ResultDisclosureMode
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import com.geekulator.app.domain.model.SolutionStep
import com.geekulator.app.domain.model.UnitCategory
import com.geekulator.app.domain.model.Viewport2D

data class ConverterUiState(
    val category: UnitCategory = UnitCategory.DIGITAL_STORAGE,
    val fromUnitId: String = UnitCategory.DIGITAL_STORAGE.defaultFromUnitId,
    val toUnitId: String = UnitCategory.DIGITAL_STORAGE.defaultToUnitId,
    val inputText: String = "1",
    val inputCursor: Int = 1,
    val items: List<ConvertedUnitItem> = emptyList(),
    val favoritePairs: List<FavoriteConversionPair> = emptyList(),
    val hasError: Boolean = false,
)

data class PlottedPointItem(
    val rowIndex: Int,
    val x: Double,
    val y: Double,
    val error: CalcError? = null,
)

data class GraphingUiState(
    val functions: List<String> = listOf("sin(x)", "(pi/2; 1)"),
    val viewport: Viewport2D = Viewport2D(),
    val batch: PlotBatchResult? = null,
    val curveRowMapping: List<Int> = emptyList(),
    val plottedPoints: Map<Int, PlottedPointItem> = emptyMap(),
    val derivativeOverlayIndices: Set<Int> = emptySet(),
    val derivativeBatch: PlotBatchResult? = null,
    val derivativeCurveMapping: List<Int> = emptyList(),
    val sampledViewport: Viewport2D? = null,
    val batchRevision: Long = 0L,
    val previousCoveredXRange: ClosedFloatingPointRange<Double>? = null,
    val isSampling: Boolean = false,
    val selectedFeature: PlotFeaturePoint? = null,
    val detectedParameters: List<String> = emptyList(),
    val parameterValues: Map<String, Double> = emptyMap(),
    val areaRowIndex: Int? = null,
    val areaLower: Double = 0.0,
    val areaUpper: Double = 2.0,
    val areaValue: Double? = null,
    val curveDomains: Map<Int, PlotDomainRange> = emptyMap(),
    val editingDomainRowIndex: Int? = null,
    val curveColorOverrides: Map<Int, Int> = emptyMap(),
    val curveLineStyleOrdinals: Map<Int, Int> = emptyMap(),
)

data class StatisticsUiState(
    val rows: List<Pair<String, String>> = listOf(
        "1" to "2.1",
        "2" to "4.0",
        "3" to "5.8",
        "4" to "8.2",
        "5" to "9.9",
    ),
    val statsX: DescriptiveStats? = null,
    val statsY: DescriptiveStats? = null,
    val regressionKind: RegressionKind = RegressionKind.LINEAR,
    val regressionDegree: Int = 2,
    val regressionResult: RegressionResult? = null,
    val bestFitKind: RegressionKind? = null,
    val bestFitDegree: Int? = null,
    val bestFitRSquared: Double? = null,
    val distributionKind: DistributionKind = DistributionKind.NORMAL_CDF,
    val distX: String = "1.96",
    val distParam1: String = "0",
    val distParam2: String = "1",
    val distributionValue: Double? = null,
    val distributionHasError: Boolean = false,
)

data class CustomFormulaEditorState(
    val editingId: String? = null,
    val name: String = "",
    val expression: String = "",
    val discipline: CustomFormulaDiscipline = CustomFormulaDiscipline.NONE,
    val category: FormulaCategory? = null,
    val varLabels: Map<String, String> = emptyMap(),
    val varUnits: Map<String, String> = emptyMap(),
    val analysis: CustomFormulaAnalysis? = null,
    val lastValidVariables: List<CustomFormulaVarInfo> = emptyList(),
    val isAnalyzing: Boolean = false,
)

data class FormulasUiState(
    val allFormulas: List<FormulaSummary> = emptyList(),
    val selectedCategory: FormulaCategory? = null,
    val searchQuery: String = "",
    val activeFormulaId: String? = null,
    val targetVar: String? = null,
    val isStandardFormSelected: Boolean = false,
    val isolatedFormula: IsolatedFormula? = null,
    val knownValues: Map<String, String> = emptyMap(),
    val knownUnits: Map<String, String> = emptyMap(),
    val focusedVar: String? = null,
    val focusedCursor: Int = 0,
    val evalResult: FormulaEvalResult? = null,
    val isEvaluating: Boolean = false,
    val isolationTransitionForward: Boolean = true,
    val editorState: CustomFormulaEditorState? = null,
)

data class CalculatorUiState(
    val expression: String = "",
    val cursorPosition: Int = 0,
    val activeSlotRange: IntRange? = null,
    val previewValue: CalcValue? = null,
    val previewDisplay: String? = null,
    val previewExactRational: String? = null,
    val committedValue: CalcValue? = null,
    val committedDisplay: String? = null,
    val committedExactRational: String? = null,
    val committedAlternateDisplay: String? = null,
    val committedDisclosureMode: ResultDisclosureMode = ResultDisclosureMode.DEFAULT,
    val committedSteps: List<SolutionStep> = emptyList(),
    val error: LocalizedError? = null,
    val errorSpan: IntRange? = null,
    val isEvaluating: Boolean = false,
    val keypadContext: KeypadContext = KeypadContext.SCIENTIFIC,
    val angleUnit: AngleUnit = AngleUnit.RAD,
    val activeFeature: CalculatorFeature = CalculatorFeature.EXPRESSION,
    val committedHistory: List<Pair<String, String>> = emptyList(),
    val historyItems: List<HistoryRecord> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val savedVariables: List<SessionVariable> = emptyList(),
    val savedFunctions: List<SessionFunction> = emptyList(),
    val graphing: GraphingUiState = GraphingUiState(),
    val statistics: StatisticsUiState = StatisticsUiState(),
    val converter: ConverterUiState = ConverterUiState(),
    val formulas: FormulasUiState = FormulasUiState(),
)
