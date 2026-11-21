package com.geekulator.app.ui.features.calculator

import com.geekulator.app.R
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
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
class Phase2UnitsAndConversionTest {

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
    fun errorMapperFormatsDimensionMismatch() {
        val mapper = CalcErrorMapper()
        val mapped = mapper.mapCommit(CalcError.DimensionMismatch(expected = "L", found = "T"))
        assertEquals(R.string.error_dimension_mismatch, mapped.messageRes)
        assertEquals(listOf("L", "T"), mapped.formatArgs)
    }

    @Test
    fun viewModelCommitsQuantityAndConvertsViaUnitBadge() = runTest(testDispatcher) {
        val fakeEngine = QuantityFakeEngine()
        val vm = CalculatorViewModel(
            engine = fakeEngine,
            evalDispatcher = testDispatcher,
        )

        vm.onExpressionChanged("120 km / 1.5 h")
        advanceUntilIdle()
        assertEquals("22.2222 m/s", vm.uiState.value.previewDisplay)

        vm.onCommit()
        advanceUntilIdle()
        val committed = vm.uiState.value.committedValue as CalcValue.Quantity
        assertEquals("m/s", committed.unit)
        assertTrue(committed.compatibleUnits.contains("km/h"))

        vm.onConvertCommittedUnit("km/h")
        advanceUntilIdle()
        val converted = vm.uiState.value.committedValue as CalcValue.Quantity
        assertEquals("km/h", converted.unit)
        assertEquals("80 km/h", vm.uiState.value.committedDisplay)
    }

    private class QuantityFakeEngine : CalcEngineGateway {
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
            input.endsWith("to km/h") -> EvalOutcome.Success(
                CalcValue.Quantity(
                    value = "80",
                    unit = "km/h",
                    formatted = "80 km/h",
                    dimension = "L/T",
                    compatibleUnits = listOf("m/s", "km/h", "mph", "knots"),
                ),
            )

            else -> EvalOutcome.Success(
                CalcValue.Quantity(
                    value = "22.2222",
                    unit = "m/s",
                    formatted = "22.2222 m/s",
                    dimension = "L/T",
                    compatibleUnits = listOf("m/s", "km/h", "mph", "knots"),
                ),
            )
        }
    }
}
