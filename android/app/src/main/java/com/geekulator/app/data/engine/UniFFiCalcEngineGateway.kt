package com.geekulator.app.data.engine

import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.ConversionBatchResult
import com.geekulator.app.domain.model.ConvertedUnitItem
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.DistributionResult
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.FeaturePointKind
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.domain.model.FormulaEvalResult
import com.geekulator.app.domain.model.FormulaSummary
import com.geekulator.app.domain.model.FormulaVarInput
import com.geekulator.app.domain.model.FormulaVarSpec
import com.geekulator.app.domain.model.IsolatedFormula
import com.geekulator.app.domain.model.MathVisualNode
import com.geekulator.app.domain.model.MathVisualTree
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.PlotPoint
import com.geekulator.app.domain.model.PlotPolyline
import com.geekulator.app.domain.model.PlottedCurve
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import com.geekulator.app.domain.model.SyntaxErrorKind
import com.geekulator.app.domain.model.UnitCategory
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ffi.CalcEngine
import com.geekulator.app.ffi.CancelHandle
import com.geekulator.app.ffi.EvalResult
import com.geekulator.app.ffi.FfiAngleMode
import com.geekulator.app.ffi.FfiCalcError
import com.geekulator.app.ffi.FfiDistributionKind
import com.geekulator.app.ffi.FfiEvalValue
import com.geekulator.app.ffi.FfiFeaturePointKind
import com.geekulator.app.ffi.FfiFormulaCategory
import com.geekulator.app.ffi.FfiFormulaVarInput
import com.geekulator.app.ffi.FfiMathVisualNode
import com.geekulator.app.ffi.FfiMathVisualTree
import com.geekulator.app.ffi.FfiPercentageMode
import com.geekulator.app.ffi.FfiPlotFeaturePoint
import com.geekulator.app.ffi.FfiRegressionKind
import com.geekulator.app.ffi.FfiResourceLimitKind
import com.geekulator.app.ffi.FfiSyntaxErrorKind
import com.geekulator.app.ffi.FfiUnitCategory
import com.geekulator.app.ffi.FfiViewport2D
import com.geekulator.app.ffi.InternalException
import java.util.concurrent.atomic.AtomicBoolean

class UniFFiCalcEngineGateway(
    engineFactory: () -> CalcEngine = { CalcEngine() },
) : CalcEngineGateway, AutoCloseable {

    private val engineLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED, engineFactory)

    override fun createCancelToken(): CancelToken = UniFFiCancelToken()

    override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome {
        if (cancelToken.isCancelled()) {
            return EvalOutcome.Failure(CalcError.Cancelled)
        }

        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return EvalOutcome.Failure(CalcError.InternalError)
        }

        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return EvalOutcome.Failure(CalcError.Cancelled)
        }

        return try {
            if (cancelToken.isCancelled()) {
                EvalOutcome.Failure(CalcError.Cancelled)
            } else {
                mapResult(engineLazy.value.evaluatePreview(input, ffiHandle))
            }
        } catch (_: InternalException) {
            EvalOutcome.Failure(CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun commitExpression(input: String): EvalOutcome {
        return try {
            mapResult(engineLazy.value.commitExpression(input))
        } catch (_: InternalException) {
            EvalOutcome.Failure(CalcError.InternalError)
        }
    }

    override fun setAngleMode(unit: AngleUnit) {
        try {
            engineLazy.value.setAngleMode(mapAngleToFfi(unit))
        } catch (_: InternalException) {
            // No-op if native engine failed to initialize
        }
    }

    override fun getAngleMode(): AngleUnit {
        return try {
            mapAngleFromFfi(engineLazy.value.getAngleMode())
        } catch (_: InternalException) {
            AngleUnit.RAD
        }
    }

    override fun setPercentageMode(mode: PercentageMode) {
        try {
            val ffiMode = when (mode) {
                PercentageMode.RELATIVE -> FfiPercentageMode.RELATIVE
                PercentageMode.LITERAL -> FfiPercentageMode.LITERAL
            }
            engineLazy.value.setPercentageMode(ffiMode)
        } catch (_: InternalException) {
            // No-op if native engine failed to initialize
        }
    }

    override fun getPercentageMode(): PercentageMode {
        return try {
            when (engineLazy.value.getPercentageMode()) {
                FfiPercentageMode.RELATIVE -> PercentageMode.RELATIVE
                FfiPercentageMode.LITERAL -> PercentageMode.LITERAL
            }
        } catch (_: InternalException) {
            PercentageMode.RELATIVE
        }
    }

    override fun setDisplayPrecision(digits: Int) {
        try {
            engineLazy.value.setDisplayPrecision(digits.coerceIn(1, 64).toUInt())
        } catch (_: InternalException) {
            // No-op if native engine failed to initialize
        }
    }

    override fun getDisplayPrecision(): Int {
        return try {
            engineLazy.value.getDisplayPrecision().toInt()
        } catch (_: InternalException) {
            24
        }
    }

    override fun listVariables(): List<SessionVariable> {
        return try {
            engineLazy.value.listVariables().map {
                SessionVariable(name = it.name, displayValue = it.displayValue)
            }
        } catch (_: InternalException) {
            emptyList()
        }
    }

    override fun deleteVariable(name: String): Boolean {
        return try {
            engineLazy.value.deleteVariable(name)
        } catch (_: InternalException) {
            false
        }
    }

    override fun listFunctions(): List<SessionFunction> {
        return try {
            engineLazy.value.listFunctions().map {
                SessionFunction(name = it.name, params = it.params, body = it.body)
            }
        } catch (_: InternalException) {
            emptyList()
        }
    }

    override fun deleteFunction(name: String): Boolean {
        return try {
            engineLazy.value.deleteFunction(name)
        } catch (_: InternalException) {
            false
        }
    }

    override fun exportSessionJson(): String? {
        return try {
            engineLazy.value.exportSessionJson()
        } catch (_: InternalException) {
            null
        }
    }

    override fun importSessionJson(json: String): Boolean {
        return try {
            engineLazy.value.importSessionJson(json)
        } catch (_: InternalException) {
            false
        }
    }

    override fun primeFactorize(input: String, cancelToken: CancelToken): String? {
        if (cancelToken.isCancelled()) return null
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return null
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return null
        }
        return try {
            engineLazy.value.primeFactorize(input, ffiHandle)
        } catch (_: InternalException) {
            null
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun formatScientific(input: String): String? {
        return try {
            engineLazy.value.formatScientific(input)
        } catch (_: InternalException) {
            null
        }
    }

    override fun formatEngineering(input: String): String? {
        return try {
            engineLazy.value.formatEngineering(input)
        } catch (_: InternalException) {
            null
        }
    }

    override fun formatLatex(input: String): String {
        return try {
            engineLazy.value.formatLatex(input)
        } catch (_: InternalException) {
            input
        }
    }

    override fun samplePlots(
        functions: List<String>,
        viewport: Viewport2D,
        cancelToken: CancelToken,
    ): PlotBatchResult = samplePlotsInternal(functions, viewport, cancelToken, fast = false, params = emptyMap())

    override fun samplePlotsFast(
        functions: List<String>,
        viewport: Viewport2D,
        cancelToken: CancelToken,
    ): PlotBatchResult = samplePlotsInternal(functions, viewport, cancelToken, fast = true, params = emptyMap())

    override fun samplePlotsWithParams(
        functions: List<String>,
        viewport: Viewport2D,
        includeFeatures: Boolean,
        params: Map<String, Double>,
        cancelToken: CancelToken,
        domains: Map<Int, com.geekulator.app.domain.model.PlotDomainRange>,
    ): PlotBatchResult = samplePlotsInternal(
        functions = functions,
        viewport = viewport,
        cancelToken = cancelToken,
        fast = !includeFeatures,
        params = params,
        domains = domains,
    )

    override fun detectPlotParameters(functions: List<String>): List<String> {
        return try {
            engineLazy.value.detectPlotParameters(functions)
        } catch (_: InternalException) {
            emptyList()
        }
    }

    override fun integratePlotCurve(
        expression: String,
        a: Double,
        b: Double,
        params: Map<String, Double>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.PlotIntegralResult {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.PlotIntegralResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.PlotIntegralResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.PlotIntegralResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiParams = params.entries.map { (k, v) -> com.geekulator.app.ffi.FfiPlotParam(k, v) }
            val res = engineLazy.value.integratePlotCurve(expression, a, b, ffiParams, ffiHandle)
            com.geekulator.app.domain.model.PlotIntegralResult(
                ok = res.ok,
                area = res.area,
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.PlotIntegralResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun evaluateFunctionTable(
        expression: String,
        xStart: Double,
        xStep: Double,
        count: Int,
        params: Map<String, Double>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.FunctionTableResult {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.FunctionTableResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.FunctionTableResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.FunctionTableResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiParams = params.entries.map { (k, v) -> com.geekulator.app.ffi.FfiPlotParam(k, v) }
            val res = engineLazy.value.evaluateFunctionTable(
                expression,
                xStart,
                xStep,
                count.coerceIn(1, 201).toUInt(),
                ffiParams,
                ffiHandle,
            )
            com.geekulator.app.domain.model.FunctionTableResult(
                ok = res.ok,
                kind = when (res.kind) {
                    com.geekulator.app.ffi.FfiPlotCurveKind.CARTESIAN -> com.geekulator.app.domain.model.PlotCurveKind.CARTESIAN
                    com.geekulator.app.ffi.FfiPlotCurveKind.POLAR -> com.geekulator.app.domain.model.PlotCurveKind.POLAR
                    com.geekulator.app.ffi.FfiPlotCurveKind.PARAMETRIC -> com.geekulator.app.domain.model.PlotCurveKind.PARAMETRIC
                },
                rows = res.rows.map {
                    com.geekulator.app.domain.model.FunctionTableRow(
                        param = it.param,
                        x = it.x,
                        y = it.y,
                    )
                },
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.FunctionTableResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun decomposeMatrixLu(
        rows: Int,
        cols: Int,
        data: List<Double>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.MatrixLuDecomposition {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.MatrixLuDecomposition(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.MatrixLuDecomposition(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.MatrixLuDecomposition(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val res = engineLazy.value.decomposeMatrixLu(rows.toUInt(), cols.toUInt(), data, ffiHandle)
            com.geekulator.app.domain.model.MatrixLuDecomposition(
                ok = res.ok,
                p = res.p?.let { com.geekulator.app.domain.model.MatrixGridData(it.rows.toInt(), it.cols.toInt(), it.values) },
                l = res.l?.let { com.geekulator.app.domain.model.MatrixGridData(it.rows.toInt(), it.cols.toInt(), it.values) },
                u = res.u?.let { com.geekulator.app.domain.model.MatrixGridData(it.rows.toInt(), it.cols.toInt(), it.values) },
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.MatrixLuDecomposition(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun decomposeMatrixQr(
        rows: Int,
        cols: Int,
        data: List<Double>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.MatrixQrDecomposition {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.MatrixQrDecomposition(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.MatrixQrDecomposition(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.MatrixQrDecomposition(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val res = engineLazy.value.decomposeMatrixQr(rows.toUInt(), cols.toUInt(), data, ffiHandle)
            com.geekulator.app.domain.model.MatrixQrDecomposition(
                ok = res.ok,
                q = res.q?.let { com.geekulator.app.domain.model.MatrixGridData(it.rows.toInt(), it.cols.toInt(), it.values) },
                r = res.r?.let { com.geekulator.app.domain.model.MatrixGridData(it.rows.toInt(), it.cols.toInt(), it.values) },
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.MatrixQrDecomposition(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun decomposeMatrixSvd(
        rows: Int,
        cols: Int,
        data: List<Double>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.MatrixSvdAnalysis {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.MatrixSvdAnalysis(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.MatrixSvdAnalysis(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.MatrixSvdAnalysis(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val res = engineLazy.value.decomposeMatrixSvd(rows.toUInt(), cols.toUInt(), data, ffiHandle)
            com.geekulator.app.domain.model.MatrixSvdAnalysis(
                ok = res.ok,
                singularValues = res.singularValues,
                frobeniusNorm = res.frobeniusNorm,
                spectralNorm = res.spectralNorm,
                conditionNumber = res.conditionNumber,
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.MatrixSvdAnalysis(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    private fun samplePlotsInternal(
        functions: List<String>,
        viewport: Viewport2D,
        cancelToken: CancelToken,
        fast: Boolean,
        params: Map<String, Double>,
        domains: Map<Int, com.geekulator.app.domain.model.PlotDomainRange> = emptyMap(),
    ): PlotBatchResult {
        if (cancelToken.isCancelled()) {
            return PlotBatchResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return PlotBatchResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return PlotBatchResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiVp = FfiViewport2D(
                xMin = viewport.xMin,
                xMax = viewport.xMax,
                yMin = viewport.yMin,
                yMax = viewport.yMax,
                maxPointsPerCurve = viewport.maxPointsPerCurve.coerceIn(64, 4096).toUInt(),
            )
            val batch = if (params.isNotEmpty() || domains.isNotEmpty()) {
                val ffiParams = params.entries.map { (k, v) -> com.geekulator.app.ffi.FfiPlotParam(k, v) }
                val ffiDomains = domains.entries.map { (idx, range) ->
                    com.geekulator.app.ffi.FfiPlotDomainOverride(
                        curveIndex = idx.coerceAtLeast(0).toUInt(),
                        tMin = range.tMin,
                        tMax = range.tMax,
                    )
                }
                engineLazy.value.samplePlotsWithDomains(
                    functions,
                    ffiVp,
                    !fast,
                    ffiParams,
                    ffiDomains,
                    ffiHandle,
                )
            } else if (fast) {
                engineLazy.value.samplePlotsFast(functions, ffiVp, ffiHandle)
            } else {
                engineLazy.value.samplePlots(functions, ffiVp, ffiHandle)
            }
            PlotBatchResult(
                ok = batch.ok,
                curves = batch.curves.map { curve ->
                    PlottedCurve(
                        expression = curve.expression,
                        kind = when (curve.kind) {
                            com.geekulator.app.ffi.FfiPlotCurveKind.CARTESIAN -> com.geekulator.app.domain.model.PlotCurveKind.CARTESIAN
                            com.geekulator.app.ffi.FfiPlotCurveKind.POLAR -> com.geekulator.app.domain.model.PlotCurveKind.POLAR
                            com.geekulator.app.ffi.FfiPlotCurveKind.PARAMETRIC -> com.geekulator.app.domain.model.PlotCurveKind.PARAMETRIC
                        },
                        inequality = when (curve.inequality) {
                            com.geekulator.app.ffi.FfiPlotInequalityKind.NONE -> com.geekulator.app.domain.model.PlotInequalityKind.NONE
                            com.geekulator.app.ffi.FfiPlotInequalityKind.LESS -> com.geekulator.app.domain.model.PlotInequalityKind.LESS
                            com.geekulator.app.ffi.FfiPlotInequalityKind.LESS_EQUAL -> com.geekulator.app.domain.model.PlotInequalityKind.LESS_EQUAL
                            com.geekulator.app.ffi.FfiPlotInequalityKind.GREATER -> com.geekulator.app.domain.model.PlotInequalityKind.GREATER
                            com.geekulator.app.ffi.FfiPlotInequalityKind.GREATER_EQUAL -> com.geekulator.app.domain.model.PlotInequalityKind.GREATER_EQUAL
                            com.geekulator.app.ffi.FfiPlotInequalityKind.X_LESS -> com.geekulator.app.domain.model.PlotInequalityKind.X_LESS
                            com.geekulator.app.ffi.FfiPlotInequalityKind.X_LESS_EQUAL -> com.geekulator.app.domain.model.PlotInequalityKind.X_LESS_EQUAL
                            com.geekulator.app.ffi.FfiPlotInequalityKind.X_GREATER -> com.geekulator.app.domain.model.PlotInequalityKind.X_GREATER
                            com.geekulator.app.ffi.FfiPlotInequalityKind.X_GREATER_EQUAL -> com.geekulator.app.domain.model.PlotInequalityKind.X_GREATER_EQUAL
                        },
                        verticalX = curve.verticalX,
                        segments = curve.segments.map { seg ->
                            PlotPolyline(seg.points.map { p -> PlotPoint(p.x, p.y) })
                        },
                        roots = curve.roots.map { r -> PlotPoint(r.x, r.y) },
                        extrema = curve.extrema.map(::mapFeaturePoint),
                        totalPoints = curve.totalPoints.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                        error = curve.error?.let(::mapError),
                    )
                },
                intersections = batch.intersections.map(::mapFeaturePoint),
                error = batch.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            PlotBatchResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun computeDescriptiveStats(
        data: List<Double>,
        cancelToken: CancelToken,
    ): DescriptiveStats? {
        if (cancelToken.isCancelled()) return null
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return null
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return null
        }
        return try {
            val res = engineLazy.value.computeDescriptiveStats(data, ffiHandle)
            val s = res.stats
            if (res.ok && s != null) {
                DescriptiveStats(
                    count = s.count.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                    sum = s.sum,
                    mean = s.mean,
                    median = s.median,
                    mode = s.mode,
                    min = s.min,
                    max = s.max,
                    variance = s.variance,
                    stdev = s.stdev,
                    popStdev = s.popStdev,
                    q1 = s.q1,
                    q2 = s.q2,
                    q3 = s.q3,
                    iqr = s.iqr,
                )
            } else {
                null
            }
        } catch (_: InternalException) {
            null
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun computeRegression(
        xs: List<Double>,
        ys: List<Double>,
        kind: RegressionKind,
        degree: Int,
        cancelToken: CancelToken,
    ): RegressionResult {
        if (cancelToken.isCancelled()) {
            return RegressionResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return RegressionResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return RegressionResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiKind = when (kind) {
                RegressionKind.LINEAR -> FfiRegressionKind.LINEAR
                RegressionKind.POLYNOMIAL -> FfiRegressionKind.POLYNOMIAL
                RegressionKind.EXPONENTIAL -> FfiRegressionKind.EXPONENTIAL
                RegressionKind.LOGARITHMIC -> FfiRegressionKind.LOGARITHMIC
                RegressionKind.POWER -> FfiRegressionKind.POWER
            }
            val res = engineLazy.value.computeRegression(
                xs = xs,
                ys = ys,
                kind = ffiKind,
                degree = degree.coerceIn(1, 8).toUInt(),
                cancel = ffiHandle,
            )
            RegressionResult(
                ok = res.ok,
                coefficients = res.coefficients,
                rSquared = res.rSquared,
                equation = res.equation,
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            RegressionResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun computeDistribution(
        kind: DistributionKind,
        x: Double,
        param1: Double,
        param2: Double,
    ): DistributionResult {
        return try {
            val ffiKind = when (kind) {
                DistributionKind.NORMAL_PDF -> FfiDistributionKind.NORMAL_PDF
                DistributionKind.NORMAL_CDF -> FfiDistributionKind.NORMAL_CDF
                DistributionKind.BINOMIAL_PMF -> FfiDistributionKind.BINOMIAL_PMF
                DistributionKind.POISSON_PMF -> FfiDistributionKind.POISSON_PMF
            }
            val res = engineLazy.value.computeDistribution(ffiKind, x, param1, param2)
            DistributionResult(
                ok = res.ok,
                value = res.value,
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            DistributionResult(ok = false, error = CalcError.InternalError)
        }
    }

    override fun convertUnitBatch(
        valueInput: String,
        fromUnitId: String,
        category: UnitCategory,
    ): ConversionBatchResult {
        return try {
            val ffiCat = when (category) {
                UnitCategory.DIGITAL_STORAGE -> FfiUnitCategory.DIGITAL_STORAGE
                UnitCategory.DATA_TRANSFER_RATE -> FfiUnitCategory.DATA_TRANSFER_RATE
                UnitCategory.LENGTH -> FfiUnitCategory.LENGTH
                UnitCategory.MASS -> FfiUnitCategory.MASS
                UnitCategory.TIME -> FfiUnitCategory.TIME
                UnitCategory.FREQUENCY -> FfiUnitCategory.FREQUENCY
                UnitCategory.AREA -> FfiUnitCategory.AREA
                UnitCategory.VOLUME -> FfiUnitCategory.VOLUME
                UnitCategory.SPEED -> FfiUnitCategory.SPEED
                UnitCategory.TEMPERATURE -> FfiUnitCategory.TEMPERATURE
                UnitCategory.PRESSURE -> FfiUnitCategory.PRESSURE
                UnitCategory.ENERGY -> FfiUnitCategory.ENERGY
                UnitCategory.POWER -> FfiUnitCategory.POWER
                UnitCategory.FORCE -> FfiUnitCategory.FORCE
                UnitCategory.ANGLE -> FfiUnitCategory.ANGLE
                UnitCategory.FUEL_ECONOMY -> FfiUnitCategory.FUEL_ECONOMY
            }
            val res = engineLazy.value.convertUnitBatch(valueInput, fromUnitId, ffiCat)
            ConversionBatchResult(
                ok = res.ok,
                items = res.items.map {
                    ConvertedUnitItem(
                        unitId = it.unitId,
                        symbol = it.symbol,
                        exprToken = it.exprToken,
                        formattedValue = it.formattedValue,
                    )
                },
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            ConversionBatchResult(ok = false, error = CalcError.InternalError)
        }
    }

    override fun listFormulas(): List<FormulaSummary> {
        return try {
            engineLazy.value.listFormulas().map { f ->
                FormulaSummary(
                    id = f.id,
                    category = mapFormulaCategory(f.category),
                    canonicalPretty = f.canonicalPretty,
                    canonicalAscii = f.canonicalAscii,
                    canonicalLatex = f.canonicalLatex,
                    canonicalVisual = mapMathVisualTree(f.canonicalVisual),
                    hasStandardForm = f.hasStandardForm,
                    variables = f.variables.map { v ->
                        FormulaVarSpec(
                            symbol = v.symbol,
                            displaySymbol = v.displaySymbol,
                            labelKey = v.labelKey,
                            defaultUnit = v.defaultUnit,
                            unitChoices = v.unitChoices,
                            defaultValue = v.defaultValue,
                            solvable = v.solvable,
                        )
                    },
                )
            }
        } catch (_: InternalException) {
            emptyList()
        }
    }

    override fun isolateFormulaVariable(formulaId: String, targetVar: String): IsolatedFormula {
        return try {
            val res = engineLazy.value.isolateFormulaVariable(formulaId, targetVar)
            IsolatedFormula(
                ok = res.ok,
                formulaId = res.formulaId,
                targetVar = res.targetVar,
                targetDisplaySymbol = res.targetDisplaySymbol,
                targetUnit = res.targetUnit,
                isolatedPlain = res.isolatedPlain,
                isolatedPretty = res.isolatedPretty,
                isolatedAscii = res.isolatedAscii,
                isolatedLatex = res.isolatedLatex,
                isolatedVisual = mapMathVisualTree(res.isolatedVisual),
                secondaryPlain = res.secondaryPlain,
                secondaryPretty = res.secondaryPretty,
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            IsolatedFormula(ok = false, error = CalcError.InternalError)
        }
    }

    private fun mapMathVisualTree(tree: FfiMathVisualTree): MathVisualTree =
        MathVisualTree(
            nodes = tree.nodes.map { node ->
                when (node) {
                    is FfiMathVisualNode.Text -> MathVisualNode.Text(node.value)
                    is FfiMathVisualNode.Identifier -> MathVisualNode.Identifier(
                        base = node.base,
                        subscript = node.subscript,
                    )
                    is FfiMathVisualNode.Row -> MathVisualNode.Row(
                        children = node.children.map { it.toInt() },
                    )
                    is FfiMathVisualNode.Fraction -> MathVisualNode.Fraction(
                        numerator = node.numerator.toInt(),
                        denominator = node.denominator.toInt(),
                    )
                    is FfiMathVisualNode.Power -> MathVisualNode.Power(
                        base = node.base.toInt(),
                        exponent = node.exponent.toInt(),
                    )
                    is FfiMathVisualNode.Sqrt -> MathVisualNode.Sqrt(
                        radicand = node.radicand.toInt(),
                        index = node.index?.toInt(),
                    )
                    is FfiMathVisualNode.Paren -> MathVisualNode.Paren(
                        inner = node.inner.toInt(),
                        left = node.left,
                        right = node.right,
                    )
                    is FfiMathVisualNode.FunctionCall -> MathVisualNode.FunctionCall(
                        name = node.name,
                        arg = node.arg.toInt(),
                    )
                }
            },
            root = tree.root.toInt(),
        )

    override fun evaluateFormula(
        formulaId: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        cancelToken: CancelToken,
    ): FormulaEvalResult {
        if (cancelToken.isCancelled()) {
            return FormulaEvalResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return FormulaEvalResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return FormulaEvalResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiInputs = knownInputs.map { inp ->
                FfiFormulaVarInput(
                    symbol = inp.symbol,
                    valueExpr = inp.valueExpr,
                    unitId = inp.unitId,
                )
            }
            val res = engineLazy.value.evaluateFormula(formulaId, targetVar, ffiInputs, ffiHandle)
            FormulaEvalResult(
                ok = res.ok,
                value = res.value?.let(::mapValue),
                targetUnit = res.targetUnit,
                isolatedPretty = res.isolatedPretty,
                isolatedPlain = res.isolatedPlain,
                secondaryValue = res.secondaryValue?.let(::mapValue),
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            FormulaEvalResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun explainExpression(
        input: String,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.StepTraceResult {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val res = engineLazy.value.explainExpression(input, ffiHandle)
            mapStepTraceResult(res)
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun explainFormula(
        formulaId: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.StepTraceResult {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiInputs = knownInputs.map { inp ->
                FfiFormulaVarInput(
                    symbol = inp.symbol,
                    valueExpr = inp.valueExpr,
                    unitId = inp.unitId,
                )
            }
            val res = engineLazy.value.explainFormula(formulaId, targetVar, ffiInputs, ffiHandle)
            mapStepTraceResult(res)
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun analyzeCustomFormula(
        equation: String,
        assignedUnits: Map<String, String>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.CustomFormulaAnalysis {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.CustomFormulaAnalysis(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.CustomFormulaAnalysis(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.CustomFormulaAnalysis(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiUnits = assignedUnits.entries
                .filter { it.value.isNotBlank() }
                .map { (sym, u) ->
                    com.geekulator.app.ffi.FfiCustomFormulaUnitAssignment(symbol = sym, unit = u)
                }
            val res = engineLazy.value.analyzeCustomFormula(equation, ffiUnits, ffiHandle)
            com.geekulator.app.domain.model.CustomFormulaAnalysis(
                ok = res.ok,
                lhs = res.lhs,
                rhs = res.rhs,
                canonicalPretty = res.canonicalPretty,
                canonicalAscii = res.canonicalAscii,
                canonicalLatex = res.canonicalLatex,
                canonicalVisual = mapMathVisualTree(res.canonicalVisual),
                hasStandardForm = res.hasStandardForm,
                variables = res.variables.map {
                    com.geekulator.app.domain.model.CustomFormulaVarInfo(
                        symbol = it.symbol,
                        solvable = it.solvable,
                        resolvedUnit = it.resolvedUnit,
                        unitInferred = it.unitInferred,
                        unitChoices = it.unitChoices,
                    )
                },
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.CustomFormulaAnalysis(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun isolateCustomFormulaVariable(
        equation: String,
        targetVar: String,
    ): IsolatedFormula = try {
        val iso = engineLazy.value.isolateCustomFormulaVariable(equation, targetVar)
        IsolatedFormula(
            ok = iso.ok,
            formulaId = iso.formulaId,
            targetVar = iso.targetVar,
            targetDisplaySymbol = iso.targetDisplaySymbol,
            targetUnit = iso.targetUnit,
            isolatedPlain = iso.isolatedPlain,
            isolatedPretty = iso.isolatedPretty,
            isolatedAscii = iso.isolatedAscii,
            isolatedLatex = iso.isolatedLatex,
            isolatedVisual = mapMathVisualTree(iso.isolatedVisual),
            secondaryPlain = iso.secondaryPlain,
            secondaryPretty = iso.secondaryPretty,
            error = iso.error?.let(::mapError),
        )
    } catch (_: InternalException) {
        IsolatedFormula(ok = false, error = CalcError.InternalError)
    }

    override fun evaluateCustomFormula(
        equation: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        assignedUnits: Map<String, String>,
        cancelToken: CancelToken,
    ): FormulaEvalResult {
        if (cancelToken.isCancelled()) {
            return FormulaEvalResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return FormulaEvalResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return FormulaEvalResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiInputs = knownInputs.map { inp ->
                FfiFormulaVarInput(
                    symbol = inp.symbol,
                    valueExpr = inp.valueExpr,
                    unitId = inp.unitId,
                )
            }
            val ffiUnits = assignedUnits.entries
                .filter { it.value.isNotBlank() }
                .map { (sym, u) ->
                    com.geekulator.app.ffi.FfiCustomFormulaUnitAssignment(symbol = sym, unit = u)
                }
            val res = engineLazy.value.evaluateCustomFormula(equation, targetVar, ffiInputs, ffiUnits, ffiHandle)
            FormulaEvalResult(
                ok = res.ok,
                value = res.value?.let(::mapValue),
                targetUnit = res.targetUnit,
                isolatedPretty = res.isolatedPretty,
                isolatedPlain = res.isolatedPlain,
                secondaryValue = res.secondaryValue?.let(::mapValue),
                error = res.error?.let(::mapError),
            )
        } catch (_: InternalException) {
            FormulaEvalResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    override fun explainCustomFormula(
        equation: String,
        targetVar: String,
        knownInputs: List<FormulaVarInput>,
        assignedUnits: Map<String, String>,
        cancelToken: CancelToken,
    ): com.geekulator.app.domain.model.StepTraceResult {
        if (cancelToken.isCancelled()) {
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.Cancelled)
        }
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.InternalError)
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.Cancelled)
        }
        return try {
            val ffiInputs = knownInputs.map { inp ->
                FfiFormulaVarInput(
                    symbol = inp.symbol,
                    valueExpr = inp.valueExpr,
                    unitId = inp.unitId,
                )
            }
            val ffiUnits = assignedUnits.entries
                .filter { it.value.isNotBlank() }
                .map { (sym, u) ->
                    com.geekulator.app.ffi.FfiCustomFormulaUnitAssignment(symbol = sym, unit = u)
                }
            val res = engineLazy.value.explainCustomFormula(equation, targetVar, ffiInputs, ffiUnits, ffiHandle)
            mapStepTraceResult(res)
        } catch (_: InternalException) {
            com.geekulator.app.domain.model.StepTraceResult(ok = false, error = CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) cancelToken.detach()
            ffiHandle.close()
        }
    }

    private fun mapStepTraceResult(
        res: com.geekulator.app.ffi.FfiStepTraceResult,
    ): com.geekulator.app.domain.model.StepTraceResult =
        com.geekulator.app.domain.model.StepTraceResult(
            ok = res.ok,
            steps = res.steps.map { step ->
                com.geekulator.app.domain.model.SolutionStep(
                    rule = when (step.rule) {
                        com.geekulator.app.ffi.FfiStepRuleCode.ORIGINAL_EXPRESSION -> com.geekulator.app.domain.model.StepRuleCode.ORIGINAL_EXPRESSION
                        com.geekulator.app.ffi.FfiStepRuleCode.EVALUATE_PARENTHESES -> com.geekulator.app.domain.model.StepRuleCode.EVALUATE_PARENTHESES
                        com.geekulator.app.ffi.FfiStepRuleCode.APPLY_FUNCTION -> com.geekulator.app.domain.model.StepRuleCode.APPLY_FUNCTION
                        com.geekulator.app.ffi.FfiStepRuleCode.APPLY_POWER -> com.geekulator.app.domain.model.StepRuleCode.APPLY_POWER
                        com.geekulator.app.ffi.FfiStepRuleCode.MULTIPLY_DIVIDE -> com.geekulator.app.domain.model.StepRuleCode.MULTIPLY_DIVIDE
                        com.geekulator.app.ffi.FfiStepRuleCode.ADD_SUBTRACT -> com.geekulator.app.domain.model.StepRuleCode.ADD_SUBTRACT
                        com.geekulator.app.ffi.FfiStepRuleCode.DERIVATIVE_CONSTANT_RULE -> com.geekulator.app.domain.model.StepRuleCode.DERIVATIVE_CONSTANT_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.DERIVATIVE_SUM_RULE -> com.geekulator.app.domain.model.StepRuleCode.DERIVATIVE_SUM_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.DERIVATIVE_POWER_RULE -> com.geekulator.app.domain.model.StepRuleCode.DERIVATIVE_POWER_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.DERIVATIVE_PRODUCT_RULE -> com.geekulator.app.domain.model.StepRuleCode.DERIVATIVE_PRODUCT_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.DERIVATIVE_QUOTIENT_RULE -> com.geekulator.app.domain.model.StepRuleCode.DERIVATIVE_QUOTIENT_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.DERIVATIVE_CHAIN_RULE -> com.geekulator.app.domain.model.StepRuleCode.DERIVATIVE_CHAIN_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.INTEGRAL_LINEARITY -> com.geekulator.app.domain.model.StepRuleCode.INTEGRAL_LINEARITY
                        com.geekulator.app.ffi.FfiStepRuleCode.INTEGRAL_TABLE_RULE -> com.geekulator.app.domain.model.StepRuleCode.INTEGRAL_TABLE_RULE
                        com.geekulator.app.ffi.FfiStepRuleCode.ADD_INTEGRATION_CONSTANT -> com.geekulator.app.domain.model.StepRuleCode.ADD_INTEGRATION_CONSTANT
                        com.geekulator.app.ffi.FfiStepRuleCode.SIMPLIFY -> com.geekulator.app.domain.model.StepRuleCode.SIMPLIFY
                        com.geekulator.app.ffi.FfiStepRuleCode.ISOLATE_VARIABLE -> com.geekulator.app.domain.model.StepRuleCode.ISOLATE_VARIABLE
                        com.geekulator.app.ffi.FfiStepRuleCode.CONVERT_UNITS -> com.geekulator.app.domain.model.StepRuleCode.CONVERT_UNITS
                        com.geekulator.app.ffi.FfiStepRuleCode.SUBSTITUTE_VALUES -> com.geekulator.app.domain.model.StepRuleCode.SUBSTITUTE_VALUES
                        com.geekulator.app.ffi.FfiStepRuleCode.FINAL_RESULT -> com.geekulator.app.domain.model.StepRuleCode.FINAL_RESULT
                    },
                    expression = step.expression,
                    detail = step.detail,
                    visual = step.visual?.let(::mapMathVisualTree),
                )
            },
            error = res.error?.let(::mapError),
        )

    private fun mapFormulaCategory(cat: FfiFormulaCategory): FormulaCategory = when (cat) {
        FfiFormulaCategory.KINEMATICS -> FormulaCategory.KINEMATICS
        FfiFormulaCategory.DYNAMICS -> FormulaCategory.DYNAMICS
        FfiFormulaCategory.WORK_ENERGY_POWER -> FormulaCategory.WORK_ENERGY_POWER
        FfiFormulaCategory.MOMENTUM_IMPULSE -> FormulaCategory.MOMENTUM_IMPULSE
        FfiFormulaCategory.CIRCULAR_GRAVITATION -> FormulaCategory.CIRCULAR_GRAVITATION
        FfiFormulaCategory.STATICS_HYDROSTATICS -> FormulaCategory.STATICS_HYDROSTATICS
        FfiFormulaCategory.THERMAL_CALORIMETRY -> FormulaCategory.THERMAL_CALORIMETRY
        FfiFormulaCategory.THERMODYNAMICS_GASES -> FormulaCategory.THERMODYNAMICS_GASES
        FfiFormulaCategory.WAVES_OPTICS -> FormulaCategory.WAVES_OPTICS
        FfiFormulaCategory.ELECTROMAGNETISM -> FormulaCategory.ELECTROMAGNETISM
        FfiFormulaCategory.GEOMETRY -> FormulaCategory.GEOMETRY
        FfiFormulaCategory.ALGEBRA -> FormulaCategory.ALGEBRA
        FfiFormulaCategory.TRIGONOMETRY -> FormulaCategory.TRIGONOMETRY
        FfiFormulaCategory.STATISTICS_PROBABILITY -> FormulaCategory.STATISTICS_PROBABILITY
        FfiFormulaCategory.COMBINATORICS -> FormulaCategory.COMBINATORICS
    }

    private fun mapFeaturePoint(p: FfiPlotFeaturePoint): PlotFeaturePoint =
        PlotFeaturePoint(
            kind = when (p.kind) {
                FfiFeaturePointKind.ROOT -> FeaturePointKind.ROOT
                FfiFeaturePointKind.LOCAL_MIN -> FeaturePointKind.LOCAL_MIN
                FfiFeaturePointKind.LOCAL_MAX -> FeaturePointKind.LOCAL_MAX
                FfiFeaturePointKind.INTERSECTION -> FeaturePointKind.INTERSECTION
            },
            x = p.x,
            y = p.y,
            curveIndex = p.curveIndex.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
            otherCurveIndex = p.otherCurveIndex?.coerceAtMost(Int.MAX_VALUE.toUInt())?.toInt(),
        )

    override fun close() {
        if (engineLazy.isInitialized()) {
            engineLazy.value.close()
        }
    }

    private fun mapAngleToFfi(unit: AngleUnit): FfiAngleMode =
        when (unit) {
            AngleUnit.RAD -> FfiAngleMode.RADIANS
            AngleUnit.DEG -> FfiAngleMode.DEGREES
            AngleUnit.GRAD -> FfiAngleMode.GRADIANS
        }

    private fun mapAngleFromFfi(mode: FfiAngleMode): AngleUnit =
        when (mode) {
            FfiAngleMode.RADIANS -> AngleUnit.RAD
            FfiAngleMode.DEGREES -> AngleUnit.DEG
            FfiAngleMode.GRADIANS -> AngleUnit.GRAD
        }

    private fun mapResult(result: EvalResult): EvalOutcome {
        val value = result.value
        if (result.ok && value != null) {
            return EvalOutcome.Success(mapValue(value))
        }
        val error = result.error?.let(::mapError) ?: CalcError.InternalError
        return EvalOutcome.Failure(error)
    }

    private fun mapValue(value: FfiEvalValue): CalcValue =
        when (value) {
            is FfiEvalValue.Scalar -> CalcValue.Scalar(
                formatted = value.formatted,
                exactRational = value.exactRational,
            )

            is FfiEvalValue.Complex -> CalcValue.Complex(
                re = value.re,
                im = value.im,
                formattedRect = value.formattedRect,
                formattedPolar = value.formattedPolar,
                magnitude = value.magnitude,
                angle = value.angle,
            )

            is FfiEvalValue.Quantity -> CalcValue.Quantity(
                value = value.value,
                unit = value.unit,
                formatted = value.formatted,
                dimension = value.dimension,
                compatibleUnits = value.compatibleUnits,
            )

            is FfiEvalValue.Symbolic -> CalcValue.Symbolic(
                expression = value.expression,
                pretty = value.pretty,
                plottableExpression = value.plottableExpression,
                variables = value.variables,
            )

            is FfiEvalValue.Matrix -> CalcValue.Matrix(
                rows = value.rows.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                cols = value.cols.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                cells = value.cells,
            )

            is FfiEvalValue.Boolean -> CalcValue.Boolean(value = value.value)
        }

    private fun mapError(error: FfiCalcError): CalcError =
        when (error) {
            FfiCalcError.EmptyInput -> CalcError.EmptyInput
            FfiCalcError.Incomplete -> CalcError.Incomplete
            is FfiCalcError.Syntax -> CalcError.Syntax(
                kind = mapSyntaxKind(error.kind),
                position = error.position.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                length = error.length.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
            )

            FfiCalcError.DivisionByZero -> CalcError.DivisionByZero
            is FfiCalcError.ResourceLimitExceeded -> CalcError.ResourceLimitExceeded(
                kind = mapResourceLimitKind(error.kind),
            )

            FfiCalcError.Cancelled -> CalcError.Cancelled
            FfiCalcError.IndeterminateOrNonReal -> CalcError.IndeterminateOrNonReal
            is FfiCalcError.UndefinedIdentifier -> CalcError.UndefinedIdentifier(
                name = error.name,
            )

            is FfiCalcError.WrongArgumentCount -> CalcError.WrongArgumentCount(
                name = error.name,
                expected = error.expected.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                found = error.found.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
            )

            FfiCalcError.DomainError -> CalcError.DomainError
            FfiCalcError.InvalidDefinition -> CalcError.InvalidDefinition
            is FfiCalcError.DimensionMismatch -> CalcError.DimensionMismatch(
                expected = error.expected,
                found = error.found,
            )

            FfiCalcError.SingularMatrix -> CalcError.SingularMatrix
            FfiCalcError.InvalidMatrixDimensions -> CalcError.InvalidMatrixDimensions
            FfiCalcError.SerializationError -> CalcError.SerializationError
            FfiCalcError.NoClosedFormAntiderivative -> CalcError.NoClosedFormAntiderivative
            FfiCalcError.OrderingUndefinedForType -> CalcError.OrderingUndefinedForType
            FfiCalcError.UnboundVariableInInequality -> CalcError.UnboundVariableInInequality
            FfiCalcError.InternalError -> CalcError.InternalError
        }

    private fun mapSyntaxKind(kind: FfiSyntaxErrorKind): SyntaxErrorKind =
        when (kind) {
            FfiSyntaxErrorKind.UNEXPECTED_TOKEN -> SyntaxErrorKind.UNEXPECTED_TOKEN
            FfiSyntaxErrorKind.UNEXPECTED_EOF -> SyntaxErrorKind.UNEXPECTED_EOF
            FfiSyntaxErrorKind.UNCLOSED_PARENTHESIS -> SyntaxErrorKind.UNCLOSED_PARENTHESIS
            FfiSyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS ->
                SyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS

            FfiSyntaxErrorKind.INVALID_NUMBER -> SyntaxErrorKind.INVALID_NUMBER
            FfiSyntaxErrorKind.TRAILING_OPERATOR -> SyntaxErrorKind.TRAILING_OPERATOR
        }

    private fun mapResourceLimitKind(kind: FfiResourceLimitKind): ResourceLimitKind =
        when (kind) {
            FfiResourceLimitKind.AST_DEPTH -> ResourceLimitKind.AST_DEPTH
            FfiResourceLimitKind.EXPONENT_TOO_LARGE -> ResourceLimitKind.EXPONENT_TOO_LARGE
            FfiResourceLimitKind.OPERAND_TOO_LARGE -> ResourceLimitKind.OPERAND_TOO_LARGE
            FfiResourceLimitKind.STEP_BUDGET -> ResourceLimitKind.STEP_BUDGET
            FfiResourceLimitKind.CALL_DEPTH -> ResourceLimitKind.CALL_DEPTH
            FfiResourceLimitKind.MATRIX_TOO_LARGE -> ResourceLimitKind.MATRIX_TOO_LARGE
        }

    private class UniFFiCancelToken : CancelToken {
        private val cancelled = AtomicBoolean(false)
        private val lock = Any()
        private var handle: CancelHandle? = null
        private var released: Boolean = false

        override fun cancel() {
            cancelled.set(true)
            synchronized(lock) {
                if (!released) {
                    handle?.cancel()
                }
            }
        }

        override fun isCancelled(): Boolean = cancelled.get()

        fun attach(ffiHandle: CancelHandle): Boolean =
            synchronized(lock) {
                if (cancelled.get()) {
                    false
                } else {
                    handle = ffiHandle
                    released = false
                    true
                }
            }

        fun detach() {
            synchronized(lock) {
                handle = null
                released = true
            }
        }
    }
}
