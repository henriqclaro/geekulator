package com.geekulator.app.ui.features.calculator

import com.geekulator.app.data.repository.InMemorySessionPersistenceRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.DefaultFeatureRegistry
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase6ExtensionAndPersistenceTest {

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
    fun defaultFeatureRegistryRegistersAllFourBuiltInWorkspaces() {
        val plugins = DefaultFeatureRegistry.builtInFeatures()
        assertEquals(6, plugins.size)
        assertEquals(
            listOf(
                CalculatorFeature.EXPRESSION,
                CalculatorFeature.CONVERTER,
                CalculatorFeature.GRAPHING,
                CalculatorFeature.MATRIX,
                CalculatorFeature.STATISTICS,
                CalculatorFeature.FORMULAS,
            ),
            plugins.map { it.feature },
        )
    }

    @Test
    fun plottedFunctionsAndStatRowsSurviveProcessDeathViaRepository() = runTest(testDispatcher) {
        val sharedRepo = InMemorySessionPersistenceRepository()
        val gateway = object : CalcEngineGateway {
            override fun createCancelToken(): CancelToken = object : CancelToken {
                override fun cancel() {}
                override fun isCancelled(): Boolean = false
            }

            override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))

            override fun commitExpression(input: String): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))
        }

        val vm1 = CalculatorViewModel(
            engine = gateway,
            evalDispatcher = testDispatcher,
            sessionPersistenceRepository = sharedRepo,
        )
        val customFunctions = listOf("tan(x)", "x^3 - 2*x")
        val customRows = listOf("10" to "20", "20" to "40", "30" to "60")

        vm1.onPlotFunctionsChanged(customFunctions)
        vm1.onUpdateStatsRows(customRows)
        advanceUntilIdle()

        // Simulate process death by constructing a fresh ViewModel backed by the same repository
        val vm2 = CalculatorViewModel(
            engine = gateway,
            evalDispatcher = testDispatcher,
            sessionPersistenceRepository = sharedRepo,
        )
        vm2.syncSessionFromStorage()
        advanceUntilIdle()

        assertEquals(customFunctions, vm2.uiState.value.graphing.functions)
        assertEquals(customRows, vm2.uiState.value.statistics.rows)
    }
}
