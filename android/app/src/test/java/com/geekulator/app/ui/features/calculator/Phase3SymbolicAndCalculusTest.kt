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
