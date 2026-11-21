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

data class PlottedCurve(
    val expression: String,
    val segments: List<PlotPolyline>,
    val roots: List<PlotPoint>,
    val extrema: List<PlotFeaturePoint>,
    val totalPoints: Int,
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
