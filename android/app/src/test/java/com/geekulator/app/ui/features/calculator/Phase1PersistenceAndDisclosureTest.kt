package com.geekulator.app.ui.features.calculator

import com.geekulator.app.R
import com.geekulator.app.data.repository.InMemorySessionPersistenceRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.ResultDisclosureMode
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase1PersistenceAndDisclosureTest {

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
    fun errorMapperCoversAllPhase1ErrorVariants() {
        val mapper = CalcErrorMapper()

        val undef = mapper.mapCommit(CalcError.UndefinedIdentifier("foo"))
        assertEquals(R.string.error_undefined_identifier, undef.messageRes)
        assertEquals(listOf("foo"), undef.formatArgs)

        val wrongArgs = mapper.mapCommit(CalcError.WrongArgumentCount("log", 2, 1))
        assertEquals(R.string.error_wrong_arg_count, wrongArgs.messageRes)
        assertEquals(listOf("log", 2, 1), wrongArgs.formatArgs)

        assertEquals(R.string.error_domain, mapper.mapCommit(CalcError.DomainError).messageRes)
        assertEquals(
            R.string.error_invalid_definition,
            mapper.mapCommit(CalcError.InvalidDefinition).messageRes,
        )
        assertEquals(
            R.string.error_serialization,
            mapper.mapCommit(CalcError.SerializationError).messageRes,
        )
        assertEquals(
            R.string.error_limit_call_depth,
            mapper.mapCommit(CalcError.ResourceLimitExceeded(ResourceLimitKind.CALL_DEPTH)).messageRes,
        )
    }

    @Test
    fun viewModelCyclesAngleModeAndDisclosesComplexPolarAndScalarFormats() = runTest(testDispatcher) {
        val fakeEngine = Phase1FakeEngine()
        val persistence = InMemorySessionPersistenceRepository()
        val vm = CalculatorViewModel(
            engine = fakeEngine,
            evalDispatcher = testDispatcher,
            sessionPersistenceRepository = persistence,
        )

        // 1. Cycle angle unit RAD -> DEG -> GRAD
        assertEquals(AngleUnit.RAD, vm.uiState.value.angleUnit)
        vm.onCycleAngleUnit()
        advanceUntilIdle()
        assertEquals(AngleUnit.DEG, vm.uiState.value.angleUnit)
        assertEquals(AngleUnit.DEG, fakeEngine.currentAngleUnit)

        // 2. Commit scalar and disclose Scientific & Prime Factors
        vm.onExpressionChanged("360")
        advanceUntilIdle()
        vm.onCommit()
        advanceUntilIdle()
        assertEquals("360", vm.uiState.value.committedDisplay)

        vm.onSelectDisclosureMode(ResultDisclosureMode.SCIENTIFIC)
        advanceUntilIdle()
        assertEquals("3.6e2", vm.uiState.value.committedAlternateDisplay)

        vm.onSelectDisclosureMode(ResultDisclosureMode.PRIME_FACTORS)
        advanceUntilIdle()
        assertEquals("2^3 × 3^2 × 5", vm.uiState.value.committedAlternateDisplay)

        // 3. Commit complex and toggle Polar Form
        vm.onExpressionChanged("sqrt(-4)")
        advanceUntilIdle()
        vm.onCommit()
        advanceUntilIdle()
        assertEquals("2i", vm.uiState.value.committedDisplay)

        vm.onSelectDisclosureMode(ResultDisclosureMode.POLAR)
        advanceUntilIdle()
        assertEquals("2 ∠ 90°", vm.uiState.value.committedAlternateDisplay)

        vm.onSelectDisclosureMode(ResultDisclosureMode.DEFAULT)
        advanceUntilIdle()
        assertNull(vm.uiState.value.committedAlternateDisplay)

        // 4. Persistence restore into fresh ViewModel preserves history & scope
        assertTrue(vm.uiState.value.committedHistory.size >= 2)
        val restoredVm = CalculatorViewModel(
            engine = fakeEngine,
            evalDispatcher = testDispatcher,
            sessionPersistenceRepository = persistence,
        )
        restoredVm.syncSessionFromStorage()
        advanceUntilIdle()
        assertEquals(AngleUnit.DEG, restoredVm.uiState.value.angleUnit)
        assertEquals(2, restoredVm.uiState.value.committedHistory.size)

        // 5. Clear history & delete variable
        restoredVm.onClearHistory()
        restoredVm.onDeleteVariable("x")
        advanceUntilIdle()
        assertTrue(restoredVm.uiState.value.committedHistory.isEmpty())
        assertTrue(restoredVm.uiState.value.savedVariables.isEmpty())
    }

    private class Phase1FakeEngine : CalcEngineGateway {
        var currentAngleUnit: AngleUnit = AngleUnit.RAD
        val variables = mutableListOf(SessionVariable("x", "5.2"))
        val functions = mutableListOf(SessionFunction("f", listOf("a", "b"), "a^2 + 2*b"))
        private var exportedJson: String = "{\"version\":1}"

        override fun createCancelToken(): CancelToken = object : CancelToken {
            private var cancelled = false
            override fun cancel() {
                cancelled = true
            }

            override fun isCancelled(): Boolean = cancelled
        }

        override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
            eval(input)

        override fun commitExpression(input: String): EvalOutcome = eval(input)

        private fun eval(input: String): EvalOutcome = when (input) {
            "360" -> EvalOutcome.Success(CalcValue.Scalar("360"))
            "sqrt(-4)" -> EvalOutcome.Success(
                CalcValue.Complex(
                    re = "0",
                    im = "2",
                    formattedRect = "2i",
                    formattedPolar = "2 ∠ 90°",
                    magnitude = "2",
                    angle = "90",
                ),
            )

            else -> EvalOutcome.Success(CalcValue.Scalar("0"))
        }

        override fun setAngleMode(unit: AngleUnit) {
            currentAngleUnit = unit
        }

        override fun getAngleMode(): AngleUnit = currentAngleUnit

        override fun listVariables(): List<SessionVariable> = variables.toList()

        override fun deleteVariable(name: String): Boolean = variables.removeAll { it.name == name }

        override fun listFunctions(): List<SessionFunction> = functions.toList()

        override fun deleteFunction(name: String): Boolean = functions.removeAll { it.name == name }

        override fun exportSessionJson(): String = exportedJson

        override fun importSessionJson(json: String): Boolean {
            exportedJson = json
            return true
        }

        override fun primeFactorize(input: String, cancelToken: CancelToken): String? =
            if (input == "360") "2^3 × 3^2 × 5" else null

        override fun formatScientific(input: String): String? =
            if (input == "360") "3.6e2" else null
    }
}
