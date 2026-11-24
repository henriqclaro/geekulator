package com.geekulator.app.ui.features.calculator

import com.geekulator.app.data.local.prefs.InMemoryThemePreferencesRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.DefaultFeatureRegistry
import com.geekulator.app.domain.model.EvalOutcome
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationTabsPreferencesTest {

    private val testDispatcher = StandardTestDispatcher()

    private val dummyGateway = object : CalcEngineGateway {
        override fun createCancelToken(): CancelToken = object : CancelToken {
            private val flag = AtomicBoolean(false)
            override fun cancel() = flag.set(true)
            override fun isCancelled(): Boolean = flag.get()
        }

        override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
            EvalOutcome.Success(CalcValue.Scalar("0"))

        override fun commitExpression(input: String): EvalOutcome =
            EvalOutcome.Success(CalcValue.Scalar("0"))
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun reorderTabsPersistsOrderAndAppliesToEnabledFeatures() = runTest(testDispatcher) {
        val prefsRepo = InMemoryThemePreferencesRepository()
        val vm = CalculatorViewModel(
            engine = dummyGateway,
            themePreferencesRepository = prefsRepo,
            evalDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        val customOrder = listOf(
            CalculatorFeature.FORMULAS,
            CalculatorFeature.GRAPHING,
            CalculatorFeature.EXPRESSION,
            CalculatorFeature.CONVERTER,
            CalculatorFeature.MATRIX,
            CalculatorFeature.STATISTICS,
        )
        vm.onReorderTabs(customOrder)
        advanceUntilIdle()

        val allPlugins = DefaultFeatureRegistry.builtInFeatures()
        val ordered = vm.themePreferences.value.orderedEnabledFeatures(allPlugins).map { it.feature }
        assertEquals(customOrder, ordered)
    }

    @Test
    fun disablingActiveTabSwitchesBackToExpressionAndHidesTab() = runTest(testDispatcher) {
        val prefsRepo = InMemoryThemePreferencesRepository()
        val vm = CalculatorViewModel(
            engine = dummyGateway,
            themePreferencesRepository = prefsRepo,
            evalDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.onSelectFeature(CalculatorFeature.FORMULAS)
        advanceUntilIdle()
        assertEquals(CalculatorFeature.FORMULAS, vm.uiState.value.activeFeature)

        vm.onToggleTabEnabled(CalculatorFeature.FORMULAS, enabled = false)
        advanceUntilIdle()

        assertEquals(CalculatorFeature.EXPRESSION, vm.uiState.value.activeFeature)
        assertTrue(CalculatorFeature.FORMULAS in vm.themePreferences.value.disabledTabs)

        val visible = vm.themePreferences.value
            .orderedEnabledFeatures(DefaultFeatureRegistry.builtInFeatures())
            .map { it.feature }
        assertFalse(CalculatorFeature.FORMULAS in visible)
        assertTrue(CalculatorFeature.EXPRESSION in visible)
    }

    @Test
    fun expressionTabCannotBeDisabled() = runTest(testDispatcher) {
        val prefsRepo = InMemoryThemePreferencesRepository()
        val vm = CalculatorViewModel(
            engine = dummyGateway,
            themePreferencesRepository = prefsRepo,
            evalDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.onToggleTabEnabled(CalculatorFeature.EXPRESSION, enabled = false)
        advanceUntilIdle()

        assertFalse(CalculatorFeature.EXPRESSION in vm.themePreferences.value.disabledTabs)
        val visible = vm.themePreferences.value
            .orderedEnabledFeatures(DefaultFeatureRegistry.builtInFeatures())
            .map { it.feature }
        assertTrue(CalculatorFeature.EXPRESSION in visible)
    }
}
