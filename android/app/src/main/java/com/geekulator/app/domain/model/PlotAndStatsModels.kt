package com.geekulator.app.domain.model

data class Viewport2D(
    val xMin: Double = -10.0,
    val xMax: Double = 10.0,
    val yMin: Double = -6.0,
    val yMax: Double = 6.0,
    val maxPointsPerCurve: Int = 2048,
)

data class PlotPoint(
    val x: Double,
    val y: Double,
)

data class PlotPolyline(
    val points: List<PlotPoint>,
)

enum class FeaturePointKind {
    ROOT,
    LOCAL_MIN,
    LOCAL_MAX,
    INTERSECTION,
}

data class PlotFeaturePoint(
    val kind: FeaturePointKind,
    val x: Double,
    val y: Double,
    val curveIndex: Int,
    val otherCurveIndex: Int? = null,
)

enum class PlotInequalityKind {
    NONE,
    LESS,
    LESS_EQUAL,
    GREATER,
    GREATER_EQUAL,
    X_LESS,
    X_LESS_EQUAL,
    X_GREATER,
    X_GREATER_EQUAL,
}

enum class PlotCurveKind {
    CARTESIAN,
    POLAR,
    PARAMETRIC,
}

data class PlotDomainRange(
    val tMin: Double,
    val tMax: Double,
)

data class PlottedCurve(
    val expression: String,
    val kind: PlotCurveKind = PlotCurveKind.CARTESIAN,
    val inequality: PlotInequalityKind = PlotInequalityKind.NONE,
    val verticalX: Double? = null,
    val segments: List<PlotPolyline>,
    val roots: List<PlotPoint>,
    val extrema: List<PlotFeaturePoint>,
    val totalPoints: Int,
    val error: CalcError? = null,
)

data class PlotIntegralResult(
    val ok: Boolean,
    val area: Double = 0.0,
    val error: CalcError? = null,
)

data class FunctionTableRow(
    val param: Double? = null,
    val x: Double,
    val y: Double?,
)

data class FunctionTableResult(
    val ok: Boolean,
    val kind: PlotCurveKind = PlotCurveKind.CARTESIAN,
    val rows: List<FunctionTableRow> = emptyList(),
    val error: CalcError? = null,
)

data class MatrixGridData(
    val rows: Int,
    val cols: Int,
    val values: List<Double>,
)

data class MatrixLuDecomposition(
    val ok: Boolean,
    val p: MatrixGridData? = null,
    val l: MatrixGridData? = null,
    val u: MatrixGridData? = null,
    val error: CalcError? = null,
)

data class MatrixQrDecomposition(
    val ok: Boolean,
    val q: MatrixGridData? = null,
    val r: MatrixGridData? = null,
    val error: CalcError? = null,
)

data class MatrixSvdAnalysis(
    val ok: Boolean,
    val singularValues: List<Double> = emptyList(),
    val frobeniusNorm: Double = 0.0,
    val spectralNorm: Double = 0.0,
    val conditionNumber: Double? = null,
    val error: CalcError? = null,
)

data class PlotBatchResult(
    val ok: Boolean,
    val curves: List<PlottedCurve> = emptyList(),
    val intersections: List<PlotFeaturePoint> = emptyList(),
    val error: CalcError? = null,
)

data class DescriptiveStats(
    val count: Int,
    val sum: Double,
    val mean: Double,
    val median: Double,
    val mode: Double?,
    val min: Double,
    val max: Double,
    val variance: Double?,
    val stdev: Double?,
    val popStdev: Double,
    val q1: Double,
    val q2: Double,
    val q3: Double,
    val iqr: Double,
)

enum class RegressionKind {
    LINEAR,
    POLYNOMIAL,
    EXPONENTIAL,
    LOGARITHMIC,
    POWER,
}

data class RegressionResult(
    val ok: Boolean,
    val coefficients: List<Double> = emptyList(),
    val rSquared: Double = 0.0,
    val equation: String = "",
    val error: CalcError? = null,
)

enum class DistributionKind {
    NORMAL_PDF,
    NORMAL_CDF,
    BINOMIAL_PMF,
    POISSON_PMF,
}

data class DistributionResult(
    val ok: Boolean,
    val value: Double = 0.0,
    val error: CalcError? = null,
)
