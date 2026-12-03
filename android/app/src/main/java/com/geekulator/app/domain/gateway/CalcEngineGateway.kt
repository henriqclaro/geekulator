package com.geekulator.app.domain.gateway

import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.ConversionBatchResult
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.DistributionResult
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.FormulaEvalResult
import com.geekulator.app.domain.model.FormulaSummary
import com.geekulator.app.domain.model.FormulaVarInput
import com.geekulator.app.domain.model.IsolatedFormula
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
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

    fun evaluateFormula(
        formulaId: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        cancelToken: CancelToken,
    ): FormulaEvalResult = FormulaEvalResult(ok = false)
}
