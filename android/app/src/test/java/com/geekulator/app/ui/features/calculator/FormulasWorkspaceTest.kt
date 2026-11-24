package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.DefaultFeatureRegistry
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.domain.model.FormulaEvalResult
import com.geekulator.app.domain.model.FormulaSummary
import com.geekulator.app.domain.model.FormulaVarInput
import com.geekulator.app.domain.model.FormulaVarSpec
import com.geekulator.app.domain.model.IsolatedFormula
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
class FormulasWorkspaceTest {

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
    fun formulasDestinationIsRegisteredAsSixthToolbarFeature() {
        val features = DefaultFeatureRegistry.builtInFeatures()
        assertEquals(6, features.size)
        assertEquals(CalculatorFeature.FORMULAS, features.last().feature)
    }

    @Test
    fun selectingFormulaIsolatesVariablesEvaluatesWithUnitsAndSendsToExpression() =
        runTest(testDispatcher) {
            val capturedInputs = mutableListOf<List<FormulaVarInput>>()
            val kineticSummary = FormulaSummary(
                id = "phys_en_kinetic",
                category = FormulaCategory.WORK_ENERGY_POWER,
                canonicalPretty = "Eₖ = ½ · m · v²",
                variables = listOf(
                    FormulaVarSpec("E_k", "Eₖ", "kinetic_energy", "J", listOf("J", "kJ")),
                    FormulaVarSpec("m", "m", "mass", "kg", listOf("kg", "g")),
                    FormulaVarSpec("v", "v", "velocity", "m/s", listOf("m/s", "km/h")),
                ),
            )
            val gateway = object : CalcEngineGateway {
                override fun createCancelToken(): CancelToken = object : CancelToken {
                    private val flag = AtomicBoolean(false)
                    override fun cancel() = flag.set(true)
                    override fun isCancelled(): Boolean = flag.get()
                }

                override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                    EvalOutcome.Success(CalcValue.Scalar("200000"))

                override fun commitExpression(input: String): EvalOutcome =
                    EvalOutcome.Success(CalcValue.Scalar("200000"))

                override fun listFormulas(): List<FormulaSummary> = listOf(kineticSummary)

                override fun isolateFormulaVariable(
                    formulaId: String,
                    targetVar: String,
                ): IsolatedFormula = IsolatedFormula(
                    ok = true,
                    formulaId = formulaId,
                    targetVar = targetVar,
                    targetDisplaySymbol = if (targetVar == "v") "v" else "Eₖ",
                    targetUnit = if (targetVar == "v") "m/s" else "J",
                    isolatedPlain = if (targetVar == "v") "sqrt(2*E_k/m)" else "0.5*m*v^2",
                    isolatedPretty = if (targetVar == "v") "v = √(2·Eₖ/m)" else "Eₖ = 0.5·m·v²",
                )

                override fun evaluateFormula(
                    formulaId: String,
                    targetVar: String,
                    knownInputs: List<FormulaVarInput>,
                    cancelToken: CancelToken,
                ): FormulaEvalResult {
                    capturedInputs.add(knownInputs)
                    return FormulaEvalResult(
                        ok = true,
                        value = CalcValue.Scalar(if (targetVar == "v") "20" else "200000"),
                        targetUnit = if (targetVar == "v") "m/s" else "J",
                        isolatedPretty = if (targetVar == "v") "v = √(2·Eₖ/m)" else "Eₖ = 0.5·m·v²",
                        isolatedPlain = if (targetVar == "v") "sqrt(2*E_k/m)" else "0.5*m*v^2",
                    )
                }
            }

            val vm = CalculatorViewModel(engine = gateway, evalDispatcher = testDispatcher)
            vm.onSelectFeature(CalculatorFeature.FORMULAS)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.formulas.allFormulas.size)

            vm.onOpenFormula("phys_en_kinetic")
            advanceUntilIdle()
            assertEquals("E_k", vm.uiState.value.formulas.targetVar)
            assertEquals("m", vm.uiState.value.formulas.focusedVar)

            // Enter m = 1000 kg and v = 72 km/h
            vm.onFormulaKeypadToken("1000")
            vm.onFormulaFocusVar("v")
            vm.onFormulaKeypadToken("72")
            vm.onFormulaVarUnitSelected("v", "km/h")
            advanceUntilIdle()

            assertEquals(
                CalcValue.Scalar("200000"),
                vm.uiState.value.formulas.evalResult?.value,
            )
            assertEquals("km/h", capturedInputs.last().find { it.symbol == "v" }?.unitId)

            // Switch target variable to `v` -> forward transition
            vm.onFormulaSelectTargetVar("v")
            advanceUntilIdle()
            assertTrue(vm.uiState.value.formulas.isolationTransitionForward)
            assertEquals("v = √(2·Eₖ/m)", vm.uiState.value.formulas.isolatedFormula?.isolatedPretty)

            // Switch back to `E_k` -> backward transition
            vm.onFormulaSelectTargetVar("E_k")
            advanceUntilIdle()
            assertFalse(vm.uiState.value.formulas.isolationTransitionForward)

            // Send to Expression transfers value and navigates to EXPRESSION workspace
            vm.onSendFormulaToExpression("200000")
            advanceUntilIdle()
            assertEquals(CalculatorFeature.EXPRESSION, vm.uiState.value.activeFeature)
            assertEquals("200000", vm.uiState.value.expression)
        }
}
