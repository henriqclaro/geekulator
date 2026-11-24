package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.DistributionResult
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.FeaturePointKind
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.PlotPoint
import com.geekulator.app.domain.model.PlotPolyline
import com.geekulator.app.domain.model.PlottedCurve
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.domain.model.SymbolicAction
import com.geekulator.app.domain.model.Viewport2D
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase5PlotStatsTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun selectingGraphingTriggersPlotSamplingAndCancelsPriorViewport() = runTest(testDispatcher) {
        val tokens = mutableListOf<FakeToken>()
        val sampledViewports = mutableListOf<Viewport2D>()
        val fastSampledViewports = mutableListOf<Viewport2D>()
        val gateway = object : CalcEngineGateway {
            override fun createCancelToken(): CancelToken = FakeToken().also { tokens.add(it) }
            override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))
            override fun commitExpression(input: String): EvalOutcome =
                EvalOutcome.Success(CalcValue.Symbolic("x^2 - 1", "x² - 1", listOf("x")))
            override fun samplePlots(
                functions: List<String>,
                viewport: Viewport2D,
                cancelToken: CancelToken,
            ): PlotBatchResult {
                sampledViewports.add(viewport)
                return PlotBatchResult(
                    ok = true,
                    curves = listOf(
                        PlottedCurve(
                            expression = functions.first(),
                            segments = listOf(PlotPolyline(listOf(PlotPoint(-1.0, 0.0), PlotPoint(1.0, 0.0)))),
                            roots = listOf(PlotPoint(-1.0, 0.0), PlotPoint(1.0, 0.0)),
                            extrema = listOf(PlotFeaturePoint(FeaturePointKind.LOCAL_MIN, 0.0, -1.0, 0)),
                            totalPoints = 2,
                        ),
                    ),
                )
            }
            override fun samplePlotsFast(
                functions: List<String>,
                viewport: Viewport2D,
                cancelToken: CancelToken,
            ): PlotBatchResult {
                fastSampledViewports.add(viewport)
                return PlotBatchResult(
                    ok = true,
                    curves = listOf(
                        PlottedCurve(
                            expression = functions.first(),
                            segments = listOf(PlotPolyline(listOf(PlotPoint(-1.0, 0.0), PlotPoint(1.0, 0.0)))),
                            roots = emptyList(),
                            extrema = emptyList(),
                            totalPoints = 2,
                        ),
                    ),
                )
            }
        }

        val vm = CalculatorViewModel(engine = gateway, evalDispatcher = testDispatcher)
        vm.onSelectFeature(CalculatorFeature.GRAPHING)
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.graphing.batch)
        assertEquals(2, vm.uiState.value.graphing.batch?.curves?.first()?.roots?.size)
        // Initial default viewport [-10, 10] is sampled with 3x horizontal overscan -> [-30, 30]
        assertEquals(-30.0, sampledViewports.first().xMin, 1e-9)
        assertEquals(30.0, sampledViewports.first().xMax, 1e-9)
        assertEquals(null, vm.uiState.value.graphing.previousCoveredXRange)

        // Rapid viewport pan cancels previous settle token and resamples the latest viewport with 3x overscan
        vm.onPlotViewportChanged(Viewport2D(xMin = -5.0, xMax = 5.0), debounceMs = 40L)
        vm.onPlotViewportChanged(Viewport2D(xMin = -2.0, xMax = 2.0), debounceMs = 40L)
        advanceUntilIdle()

        assertTrue(tokens.any { it.isCancelled() })
        // [-2, 2] has xSpan = 4 -> 3x overscan is [-6, 6]
        assertEquals(-6.0, sampledViewports.last().xMin, 1e-9)
        assertEquals(6.0, sampledViewports.last().xMax, 1e-9)
        // [-2, 2] stayed inside previous [-30, 30] coverage, so no fallback reveal animation is triggered
        assertEquals(null, vm.uiState.value.graphing.previousCoveredXRange)

        // Abrupt jump far outside [-6, 6] coverage triggers fallback reveal range for newly uncovered regions
        vm.onPlotViewportChanged(Viewport2D(xMin = -50.0, xMax = 50.0), debounceMs = 0L)
        advanceUntilIdle()
        assertEquals(-6.0..6.0, vm.uiState.value.graphing.previousCoveredXRange)
        assertEquals(-150.0, sampledViewports.last().xMin, 1e-9)
        assertEquals(150.0, sampledViewports.last().xMax, 1e-9)

        // Plot 2D symbolic action adds symbolic expression to graphing workspace
        vm.onExpressionChanged("x^2 - 1")
        vm.onCommit()
        advanceUntilIdle()
        vm.onSymbolicAction(SymbolicAction.PLOT_2D)
        advanceUntilIdle()

        assertEquals(CalculatorFeature.GRAPHING, vm.uiState.value.activeFeature)
        assertEquals("x^2 - 1", vm.uiState.value.graphing.functions.first())
    }

    @Test
    fun selectingStatisticsComputesSummaryRegressionAndDistribution() = runTest(testDispatcher) {
        val gateway = object : CalcEngineGateway {
            override fun createCancelToken(): CancelToken = FakeToken()
            override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))
            override fun commitExpression(input: String): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))
            override fun computeDescriptiveStats(
                data: List<Double>,
                cancelToken: CancelToken,
            ): DescriptiveStats = DescriptiveStats(
                count = data.size,
                sum = 30.0,
                mean = 6.0,
                median = 5.8,
                mode = null,
                min = 2.1,
                max = 9.9,
                variance = 9.5,
                stdev = 3.08,
                popStdev = 2.75,
                q1 = 3.05,
                q2 = 5.8,
                q3 = 9.05,
                iqr = 6.0,
            )
            override fun computeRegression(
                xs: List<Double>,
                ys: List<Double>,
                kind: RegressionKind,
                degree: Int,
                cancelToken: CancelToken,
            ): RegressionResult = RegressionResult(
                ok = true,
                coefficients = listOf(0.06, 1.98),
                rSquared = 0.9992,
                equation = "y = 1.9800x + 0.0600",
            )
            override fun computeDistribution(
                kind: DistributionKind,
                x: Double,
                param1: Double,
                param2: Double,
            ): DistributionResult = DistributionResult(ok = true, value = 0.9750021)
        }

        val vm = CalculatorViewModel(engine = gateway, evalDispatcher = testDispatcher)
        vm.onSelectFeature(CalculatorFeature.STATISTICS)
        advanceUntilIdle()

        val st = vm.uiState.value.statistics
        assertNotNull(st.statsY)
        assertEquals(5, st.statsY?.count)
        assertEquals(0.9992, st.regressionResult?.rSquared ?: 0.0, 1e-6)
        assertEquals(0.9750021, st.distributionValue ?: 0.0, 1e-6)
        assertFalse(st.distributionHasError)
    }

    private class FakeToken : CancelToken {
        private val flag = AtomicBoolean(false)
        override fun cancel() {
            flag.set(true)
        }
        override fun isCancelled(): Boolean = flag.get()
    }
}
