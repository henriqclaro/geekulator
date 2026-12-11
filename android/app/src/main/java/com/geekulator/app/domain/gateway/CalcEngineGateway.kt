package com.geekulator.app.domain.gateway

import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.ConversionBatchResult
import com.geekulator.app.domain.model.CustomFormulaAnalysis
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.DistributionResult
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.FormulaEvalResult
import com.geekulator.app.domain.model.FormulaSummary
import com.geekulator.app.domain.model.FormulaVarInput
import com.geekulator.app.domain.model.FunctionTableResult
import com.geekulator.app.domain.model.IsolatedFormula
import com.geekulator.app.domain.model.MatrixLuDecomposition
import com.geekulator.app.domain.model.MatrixQrDecomposition
import com.geekulator.app.domain.model.MatrixSvdAnalysis
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.PlotDomainRange
import com.geekulator.app.domain.model.PlotIntegralResult
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import com.geekulator.app.domain.model.StepTraceResult
import com.geekulator.app.domain.model.UnitCategory
import com.geekulator.app.domain.model.Viewport2D

interface CalcEngineGateway {
    fun createCancelToken(): CancelToken

    fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome

    fun commitExpression(input: String): EvalOutcome

    fun setAngleMode(unit: AngleUnit) {}

    fun getAngleMode(): AngleUnit = AngleUnit.RAD

    fun setPercentageMode(mode: PercentageMode) {}

    fun getPercentageMode(): PercentageMode = PercentageMode.RELATIVE

    fun setDisplayPrecision(digits: Int) {}

    fun getDisplayPrecision(): Int = 24

    fun listVariables(): List<SessionVariable> = emptyList()

    fun deleteVariable(name: String): Boolean = false

    fun listFunctions(): List<SessionFunction> = emptyList()

    fun deleteFunction(name: String): Boolean = false

    fun exportSessionJson(): String? = null

    fun importSessionJson(json: String): Boolean = false

    fun primeFactorize(input: String, cancelToken: CancelToken): String? = null

    fun formatScientific(input: String): String? = null

    fun formatEngineering(input: String): String? = null

    fun formatLatex(input: String): String = input

    fun samplePlots(
        functions: List<String>,
        viewport: Viewport2D,
        cancelToken: CancelToken,
    ): PlotBatchResult = PlotBatchResult(ok = false)

    fun samplePlotsFast(
        functions: List<String>,
        viewport: Viewport2D,
        cancelToken: CancelToken,
    ): PlotBatchResult = samplePlots(functions, viewport, cancelToken)

    fun samplePlotsWithParams(
        functions: List<String>,
        viewport: Viewport2D,
        includeFeatures: Boolean,
        params: Map<String, Double>,
        cancelToken: CancelToken,
        domains: Map<Int, PlotDomainRange> = emptyMap(),
    ): PlotBatchResult = if (includeFeatures) {
        samplePlots(functions, viewport, cancelToken)
    } else {
        samplePlotsFast(functions, viewport, cancelToken)
    }

    fun detectPlotParameters(functions: List<String>): List<String> = emptyList()

    fun integratePlotCurve(
        expression: String,
        a: Double,
        b: Double,
        params: Map<String, Double>,
        cancelToken: CancelToken,
    ): PlotIntegralResult = PlotIntegralResult(ok = false)

    fun evaluateFunctionTable(
        expression: String,
        xStart: Double,
        xStep: Double,
        count: Int,
        params: Map<String, Double>,
        cancelToken: CancelToken,
    ): FunctionTableResult = FunctionTableResult(ok = false)

    fun decomposeMatrixLu(
        rows: Int,
        cols: Int,
        data: List<Double>,
        cancelToken: CancelToken,
    ): MatrixLuDecomposition = MatrixLuDecomposition(ok = false)

    fun decomposeMatrixQr(
        rows: Int,
        cols: Int,
        data: List<Double>,
        cancelToken: CancelToken,
    ): MatrixQrDecomposition = MatrixQrDecomposition(ok = false)

    fun decomposeMatrixSvd(
        rows: Int,
        cols: Int,
        data: List<Double>,
        cancelToken: CancelToken,
    ): MatrixSvdAnalysis = MatrixSvdAnalysis(ok = false)

    fun computeDescriptiveStats(
        data: List<Double>,
        cancelToken: CancelToken,
    ): DescriptiveStats? = null

    fun computeRegression(
        xs: List<Double>,
        ys: List<Double>,
        kind: RegressionKind,
        degree: Int,
        cancelToken: CancelToken,
    ): RegressionResult = RegressionResult(ok = false)

    fun computeDistribution(
        kind: DistributionKind,
        x: Double,
        param1: Double,
        param2: Double,
    ): DistributionResult = DistributionResult(ok = false)

    fun convertUnitBatch(
        valueInput: String,
        fromUnitId: String,
        category: UnitCategory,
    ): ConversionBatchResult = ConversionBatchResult(ok = false)

    fun listFormulas(): List<FormulaSummary> = emptyList()

    fun isolateFormulaVariable(formulaId: String, targetVar: String): IsolatedFormula =
        IsolatedFormula(ok = false)

    fun explainExpression(
        input: String,
        cancelToken: CancelToken,
    ): StepTraceResult = StepTraceResult(ok = false)

    fun explainFormula(
        formulaId: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        cancelToken: CancelToken,
    ): StepTraceResult = StepTraceResult(ok = false)

    fun evaluateFormula(
        formulaId: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        cancelToken: CancelToken,
    ): FormulaEvalResult = FormulaEvalResult(ok = false)

    fun analyzeCustomFormula(
        equation: String,
        assignedUnits: Map<String, String> = emptyMap(),
        cancelToken: CancelToken,
    ): CustomFormulaAnalysis = CustomFormulaAnalysis(ok = false)

    fun isolateCustomFormulaVariable(
        equation: String,
        targetVar: String,
    ): IsolatedFormula = IsolatedFormula(ok = false)

    fun evaluateCustomFormula(
        equation: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        assignedUnits: Map<String, String> = emptyMap(),
        cancelToken: CancelToken,
    ): FormulaEvalResult = FormulaEvalResult(ok = false)

    fun explainCustomFormula(
        equation: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        assignedUnits: Map<String, String> = emptyMap(),
        cancelToken: CancelToken,
    ): StepTraceResult = StepTraceResult(ok = false)
}
