package com.geekulator.app.ui.features.calculator

import com.geekulator.app.R
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.ui.features.matrix.formatMatrixLiteral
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
class Phase4MatrixTest {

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
    fun errorMapperCoversMatrixDiagnostics() {
        val mapper = CalcErrorMapper()
        assertEquals(
            R.string.error_singular_matrix,
            mapper.mapCommit(CalcError.SingularMatrix).messageRes,
        )
        assertEquals(
            R.string.error_invalid_matrix_dimensions,
            mapper.mapCommit(CalcError.InvalidMatrixDimensions).messageRes,
        )
        assertEquals(
            R.string.error_limit_matrix_too_large,
            mapper.mapCommit(CalcError.ResourceLimitExceeded(ResourceLimitKind.MATRIX_TOO_LARGE))
                .messageRes,
        )
    }

    @Test
    fun formatMatrixLiteralSerializesGridCleanly() {
        val grid = arrayOf(arrayOf("1", "2"), arrayOf("3", ""))
        val literal = formatMatrixLiteral(2, 2) { r, c -> grid[r][c] }
        assertEquals("[[1, 2], [3, 0]]", literal)
    }

    @Test
    fun viewModelExecutesDirectMatrixExpression() = runTest(testDispatcher) {
        val vm = CalculatorViewModel(
            engine = MatrixFakeEngine(),
            evalDispatcher = testDispatcher,
        )

        vm.onExecuteDirectExpression("inv([[1, 2], [3, 4]])")
        advanceUntilIdle()
        val committed = vm.uiState.value.committedValue as CalcValue.Matrix
        assertEquals(2, committed.rows)
        assertEquals(2, committed.cols)
        assertEquals(listOf("-2", "1", "1.5", "-0.5"), committed.cells)
    }

    private class MatrixFakeEngine : CalcEngineGateway {
        override fun createCancelToken(): CancelToken = object : CancelToken {
            private var cancelled = false
            override fun cancel() {
                cancelled = true
            }

            override fun isCancelled(): Boolean = cancelled
        }

        override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
            commitExpression(input)

        override fun commitExpression(input: String): EvalOutcome = EvalOutcome.Success(
            CalcValue.Matrix(
                rows = 2,
                cols = 2,
                cells = listOf("-2", "1", "1.5", "-0.5"),
            ),
        )
    }
}
