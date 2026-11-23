package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.SymbolicAction
import com.geekulator.app.ui.components.MathSymbolCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase3SymbolicAndCalculusTest {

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
    fun contextualStripContainsCalculusAndCasTemplatesWithArgumentChips() {
        val calculusItems = MathSymbolCatalog.contextualItemsFor(KeypadContext.CALCULUS)
        val labels = calculusItems.map { it.label }.toSet()
        assertTrue(labels.contains("d/dx"))
        assertTrue(labels.contains("∫"))
        assertTrue(labels.contains("∑"))
        assertTrue(labels.contains("∏"))
        assertTrue(labels.contains("expand"))
        assertTrue(labels.contains("solve"))

        val integralTemplate = calculusItems
            .first { it.label == "∫" }.insertToken
        val (cleanIntegral, cursorOffset) = com.geekulator.app.ui.components.unpackCursorTemplate(integralTemplate)
        assertEquals("∫(, )  dx", cleanIntegral)
        assertEquals(2, cursorOffset)
        val slots = MathSymbolCatalog.findArgumentSlots(cleanIntegral)
        assertEquals(3, slots.size)
        assertTrue(slots.all { it.token.isEmpty() })
    }

    @Test
    fun viewModelHandlesSymbolicResultAndProgressiveActions() = runTest(testDispatcher) {
        val fakeEngine = SymbolicFakeEngine()
        val vm = CalculatorViewModel(
            engine = fakeEngine,
            evalDispatcher = testDispatcher,
        )

        vm.onExpressionChanged("(x + 1)^2")
        advanceUntilIdle()
        vm.onCommit()
        advanceUntilIdle()
        assertEquals("(x + 1)²", vm.uiState.value.committedDisplay)

        // Expand action
        vm.onSymbolicAction(SymbolicAction.EXPAND)
        advanceUntilIdle()
        assertEquals("x² + 2·x + 1", vm.uiState.value.committedDisplay)

        // Differentiate action
        vm.onSymbolicAction(SymbolicAction.DIFFERENTIATE)
        advanceUntilIdle()
        assertEquals("2·x + 2", vm.uiState.value.committedDisplay)

        // Plot 2D switches active workspace to Graphing
        vm.onSymbolicAction(SymbolicAction.PLOT_2D)
        assertEquals(CalculatorFeature.GRAPHING, vm.uiState.value.activeFeature)
    }

    @Test
    fun integralComposerFormatsDefiniteAndIndefiniteAndPlotStripsPlusC() = runTest(testDispatcher) {
        assertEquals(
            "∫(0, π) sin(x) dx",
            com.geekulator.app.ui.components.formatComposedIntegral(
                functionExpr = "sin(x)",
                variable = "x",
                lowerBound = "0",
                upperBound = "π",
                isIndefinite = false,
            ),
        )
        assertEquals(
            "∫ t^2 dt",
            com.geekulator.app.ui.components.formatComposedIntegral(
                functionExpr = "t^2",
                variable = "t",
                lowerBound = "0",
                upperBound = "1",
                isIndefinite = true,
            ),
        )
        assertEquals(
            "d/dx(x^2) | x = 2",
            com.geekulator.app.ui.components.formatComposedDerivative(
                functionExpr = "x^2",
                variable = "x",
                evaluationPoint = "2",
                isSymbolic = false,
            ),
        )
        assertEquals(
            "d/dt(sin(t))",
            com.geekulator.app.ui.components.formatComposedDerivative(
                functionExpr = "sin(t)",
                variable = "t",
                evaluationPoint = "0",
                isSymbolic = true,
            ),
        )
        assertEquals(
            "∑(k = 1, 10) k^2",
            com.geekulator.app.ui.components.formatComposedSeries(
                termExpr = "k^2",
                variable = "k",
                startBound = "1",
                endBound = "10",
                isProduct = false,
            ),
        )
        assertEquals(
            "∏(n = 1, 5) n",
            com.geekulator.app.ui.components.formatComposedSeries(
                termExpr = "n",
                variable = "n",
                startBound = "1",
                endBound = "5",
                isProduct = true,
            ),
        )

        val fakeEngine = object : CalcEngineGateway {
            override fun createCancelToken(): CancelToken = object : CancelToken {
                override fun cancel() = Unit
                override fun isCancelled(): Boolean = false
            }

            override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                commitExpression(input)

            override fun commitExpression(input: String): EvalOutcome = EvalOutcome.Success(
                CalcValue.Symbolic(
                    expression = "(1/3)*x^3 + C",
                    pretty = "(1/3)·x³ + C",
                    plottableExpression = "(1/3)*x^3",
                    variables = listOf("x"),
                ),
            )
        }
        val vm = CalculatorViewModel(engine = fakeEngine, evalDispatcher = testDispatcher)
        vm.onExpressionChanged("∫ x^2 dx")
        advanceUntilIdle()
        vm.onCommit()
        advanceUntilIdle()
        assertEquals("(1/3)·x³ + C", vm.uiState.value.committedDisplay)

        // Plot 2D must pass plottableExpression (omitting `+ C`) to Graphing workspace
        vm.onSymbolicAction(SymbolicAction.PLOT_2D)
        assertEquals(CalculatorFeature.GRAPHING, vm.uiState.value.activeFeature)
        assertEquals("(1/3)*x^3", vm.uiState.value.graphing.functions.first())
    }

    private class SymbolicFakeEngine : CalcEngineGateway {
        override fun createCancelToken(): CancelToken = object : CancelToken {
            private var cancelled = false
            override fun cancel() {
                cancelled = true
            }

            override fun isCancelled(): Boolean = cancelled
        }

        override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
            commitExpression(input)

        override fun commitExpression(input: String): EvalOutcome = when {
            input.startsWith("expand(") -> EvalOutcome.Success(
                CalcValue.Symbolic(
                    expression = "x^2 + 2*x + 1",
                    pretty = "x² + 2·x + 1",
                    variables = listOf("x"),
                ),
            )

            input.startsWith("d/d") || input.startsWith("diff(") -> EvalOutcome.Success(
                CalcValue.Symbolic(
                    expression = "2*x + 2",
                    pretty = "2·x + 2",
                    variables = listOf("x"),
                ),
            )

            else -> EvalOutcome.Success(
                CalcValue.Symbolic(
                    expression = "(x + 1)^2",
                    pretty = "(x + 1)²",
                    variables = listOf("x"),
                ),
            )
        }
    }
}
