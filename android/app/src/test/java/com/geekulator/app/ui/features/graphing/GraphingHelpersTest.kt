package com.geekulator.app.ui.features.graphing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.geekulator.app.domain.model.FeaturePointKind
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.PlotCurveKind
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.PlotPoint
import com.geekulator.app.domain.model.PlotPolyline
import com.geekulator.app.domain.model.PlottedCurve
import com.geekulator.app.domain.model.Viewport2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class GraphingHelpersTest {

    @Test
    fun formatPiTick_formatsExactFractionsCleanly() {
        assertEquals("0", formatPiTick(0.0))
        assertEquals("π", formatPiTick(PI))
        assertEquals("−π", formatPiTick(-PI))
        assertEquals("π/2", formatPiTick(PI / 2.0))
        assertEquals("−3π/2", formatPiTick(-1.5 * PI))
        assertEquals("2π", formatPiTick(2.0 * PI))
    }

    @Test
    fun formatAxisTick_formatsIntegersAndDecimalsCleanly() {
        assertEquals("0", formatAxisTick(0.0, 1.0))
        assertEquals("5", formatAxisTick(5.0, 1.0))
        assertEquals("-2.5", formatAxisTick(-2.5, 0.5))
    }

    @Test
    fun computeSquareViewport_matchesCanvasAspectRatio() {
        val vp = Viewport2D(xMin = -10.0, xMax = 10.0, yMin = -6.0, yMax = 6.0)
        val sq = computeSquareViewport(vp, IntSize(width = 400, height = 600))
        assertEquals(20.0, sq.xMax - sq.xMin, 1e-6)
        assertEquals(30.0, sq.yMax - sq.yMin, 1e-6)
        assertEquals(0.0, (sq.yMin + sq.yMax) * 0.5, 1e-6)
    }

    @Test
    fun computeAutoFitYViewport_ignoresHiddenCurvesAndPadsBounds() {
        val curve0 = PlottedCurve(
            expression = "sin(x)",
            segments = listOf(PlotPolyline(listOf(PlotPoint(-1.0, -1.0), PlotPoint(1.0, 1.0)))),
            roots = emptyList(),
            extrema = emptyList(),
            totalPoints = 2,
        )
        val curve1 = PlottedCurve(
            expression = "100*x",
            segments = listOf(PlotPolyline(listOf(PlotPoint(-1.0, -100.0), PlotPoint(1.0, 100.0)))),
            roots = emptyList(),
            extrema = emptyList(),
            totalPoints = 2,
        )
        val batch = PlotBatchResult(ok = true, curves = listOf(curve0, curve1), intersections = emptyList())
        val vp = Viewport2D(xMin = -2.0, xMax = 2.0, yMin = -10.0, yMax = 10.0)

        val fitted = computeAutoFitYViewport(vp, batch, hiddenCurves = setOf(1))
        assertNotNull(fitted)
        assertEquals(-1.32, fitted!!.yMin, 1e-3)
        assertEquals(1.32, fitted.yMax, 1e-3)
    }

    @Test
    fun sampleTraceOnBatch_interpolatesAndSkipsHiddenCurves() {
        val curve0 = PlottedCurve(
            expression = "x",
            segments = listOf(PlotPolyline(listOf(PlotPoint(0.0, 0.0), PlotPoint(10.0, 10.0)))),
            roots = emptyList(),
            extrema = emptyList(),
            totalPoints = 2,
        )
        val batch = PlotBatchResult(ok = true, curves = listOf(curve0), intersections = emptyList())
        val vp = Viewport2D(xMin = 0.0, xMax = 10.0, yMin = 0.0, yMax = 10.0)
        val size = IntSize(width = 100, height = 100)

        val hit = sampleTraceOnBatch(
            batch = batch,
            hiddenCurves = emptySet(),
            features = emptyList(),
            viewport = vp,
            canvasSize = size,
            touchOffset = Offset(50f, 50f),
        )
        assertNotNull(hit)
        assertEquals(5.0, hit!!.x, 1e-3)
        assertEquals(5.0, hit.y, 1e-3)

        val hiddenHit = sampleTraceOnBatch(
            batch = batch,
            hiddenCurves = setOf(0),
            features = emptyList(),
            viewport = vp,
            canvasSize = size,
            touchOffset = Offset(50f, 50f),
        )
        assertNull(hiddenHit)
    }

    @Test
    fun sampleTraceOnBatch_magneticallySnapsToVisibleFeature() {
        val fp = PlotFeaturePoint(
            kind = FeaturePointKind.ROOT,
            x = 5.0,
            y = 5.0,
            curveIndex = 0,
        )
        val batch = PlotBatchResult(ok = true, curves = emptyList(), intersections = emptyList())
        val vp = Viewport2D(xMin = 0.0, xMax = 10.0, yMin = 0.0, yMax = 10.0)
        val size = IntSize(width = 100, height = 100)

        val hit = sampleTraceOnBatch(
            batch = batch,
            hiddenCurves = emptySet(),
            features = listOf(fp),
            viewport = vp,
            canvasSize = size,
            touchOffset = Offset(52f, 49f),
        )
        assertNotNull(hit)
        assertEquals(fp, hit!!.snappedFeature)
        assertEquals(5.0, hit.x, 1e-6)
        assertEquals(5.0, hit.y, 1e-6)
    }

    @Test
    fun pickNextDefaultFunction_avoidsDuplicatesIgnoringSpacesAndCase() {
        val first = pickNextDefaultFunction(listOf("sin(x)", "0.25*x^2 - 1"))
        assertEquals("(pi/2; 1)", first)

        val second = pickNextDefaultFunction(listOf("sin(x)", "(PI/2; 1)"))
        assertEquals("2*cos(3*θ)", second)

        val third = pickNextDefaultFunction(listOf("sin(x)", "(pi/2; 1)", "2*COS( 3*θ )"))
        assertEquals("(2*cos(t); sin(2*t))", third)

        val fourth = pickNextDefaultFunction(
            listOf("sin(x)", "(pi/2; 1)", "2*cos(3*θ)", "(2*cos(t); sin(2*t))"),
        )
        assertEquals("cos(x)", fourth)
    }

    @Test
    fun parseGraphPointSyntax_routesParametricExpressionsToRustAndKeepsStaticPoints() {
        // Static points (including identifiers containing 't' such as sqrt/tan/atan)
        assertEquals("pi/2" to "1", parseGraphPointSyntax("(pi/2; 1)"))
        assertEquals("sqrt(2)" to "tan(1)", parseGraphPointSyntax("(sqrt(2); tan(1))"))
        assertEquals("-1,5" to "2,5", parseGraphPointSyntax("(-1,5; 2,5)", useCommaDecimal = true))

        // Parametric curves using standalone parameter `t` must NOT be parsed as static points
        assertNull(parseGraphPointSyntax("(cos(t); sin(t))"))
        assertNull(parseGraphPointSyntax("(2*cos(t); sin(3*t))"))
        assertNull(parseGraphPointSyntax("(t; t^2)"))
        assertNull(parseGraphPointSyntax("(cos(t); 1)", useCommaDecimal = true))
    }

    @Test
    fun sampleTraceOnBatch_findsClosest2DPointForPolarAndParametricCurves() {
        val polarCircle = PlottedCurve(
            expression = "r = 2",
            kind = PlotCurveKind.POLAR,
            segments = listOf(
                PlotPolyline(
                    listOf(
                        PlotPoint(2.0, 0.0),
                        PlotPoint(0.0, 2.0),
                        PlotPoint(-2.0, 0.0),
                        PlotPoint(0.0, -2.0),
                    ),
                ),
            ),
            roots = emptyList(),
            extrema = emptyList(),
            totalPoints = 4,
        )
        val batch = PlotBatchResult(ok = true, curves = listOf(polarCircle), intersections = emptyList())
        val vp = Viewport2D(xMin = -4.0, xMax = 4.0, yMin = -4.0, yMax = 4.0)
        val size = IntSize(width = 100, height = 100)

        // Touch near (0, 2) -> screen (50, 25)
        val hit = sampleTraceOnBatch(
            batch = batch,
            hiddenCurves = emptySet(),
            features = emptyList(),
            viewport = vp,
            canvasSize = size,
            touchOffset = Offset(51f, 24f),
        )
        assertNotNull(hit)
        assertEquals(0.0, hit!!.x, 1e-6)
        assertEquals(2.0, hit.y, 1e-6)
    }
}
