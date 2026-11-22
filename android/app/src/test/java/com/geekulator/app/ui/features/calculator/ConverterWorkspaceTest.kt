package com.geekulator.app.ui.features.calculator

import com.geekulator.app.data.local.prefs.InMemoryConverterPreferencesRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.ConversionBatchResult
import com.geekulator.app.domain.model.ConvertedUnitItem
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.UnitCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConverterWorkspaceTest {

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
    fun converterPersistsSelectionSwapsUnitsAndSendsToExpression() = runTest(testDispatcher) {
        val prefsRepo = InMemoryConverterPreferencesRepository()
        val gateway = object : CalcEngineGateway {
            override fun createCancelToken(): CancelToken = object : CancelToken {
                override fun cancel() {}
                override fun isCancelled(): Boolean = false
            }

            override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))

            override fun commitExpression(input: String): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))

            override fun convertUnitBatch(
                valueInput: String,
                fromUnitId: String,
                category: UnitCategory,
            ): ConversionBatchResult = ConversionBatchResult(
                ok = true,
                items = listOf(
                    ConvertedUnitItem("GiB", "GiB", "GiB", valueInput),
                    ConvertedUnitItem("B", "B", "B", "1073741824"),
                    ConvertedUnitItem("GB", "GB", "GB", "1.073741824"),
                ),
            )
        }

        val vm1 = CalculatorViewModel(
            engine = gateway,
            evalDispatcher = testDispatcher,
            converterPreferencesRepository = prefsRepo,
        )
        vm1.onSelectFeature(CalculatorFeature.CONVERTER)
        vm1.onConverterSelectCategory(UnitCategory.TEMPERATURE)
        vm1.onConverterSwapUnits()
        advanceUntilIdle()

        assertEquals(UnitCategory.TEMPERATURE, vm1.uiState.value.converter.category)
        assertEquals("F", vm1.uiState.value.converter.fromUnitId)
        assertEquals("C", vm1.uiState.value.converter.toUnitId)

        // Simulate process death and restore persisted category + from/to units
        val vm2 = CalculatorViewModel(
            engine = gateway,
            evalDispatcher = testDispatcher,
            converterPreferencesRepository = prefsRepo,
        )
        vm2.syncSessionFromStorage()
        advanceUntilIdle()

        assertEquals(UnitCategory.TEMPERATURE, vm2.uiState.value.converter.category)
        assertEquals("F", vm2.uiState.value.converter.fromUnitId)
        assertEquals("C", vm2.uiState.value.converter.toUnitId)

        // Send converted result to main Expression workspace
        vm2.onSendConvertedToExpression("512", "GiB")
        advanceUntilIdle()
        assertEquals(CalculatorFeature.EXPRESSION, vm2.uiState.value.activeFeature)
        assertEquals("512 GiB", vm2.uiState.value.expression)
    }
}
