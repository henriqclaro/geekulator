package com.geekulator.app.ui.features.calculator

import com.geekulator.app.R
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.SyntaxErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcErrorMapperTest {

    private val mapper = CalcErrorMapper()

    @Test
    fun commit_mode_maps_all_15_error_leaves_to_expected_strings_and_args() {
        val cases = listOf(
            CalcError.EmptyInput to LocalizedError(R.string.error_empty_input),
            CalcError.Syntax(SyntaxErrorKind.UNEXPECTED_TOKEN, position = 3, length = 1) to
                LocalizedError(R.string.error_syntax_unexpected_token, listOf(4)),
            CalcError.Syntax(SyntaxErrorKind.UNEXPECTED_EOF, position = 2, length = 0) to
                LocalizedError(R.string.error_syntax_unexpected_eof),
            CalcError.Syntax(SyntaxErrorKind.UNCLOSED_PARENTHESIS, position = 0, length = 1) to
                LocalizedError(R.string.error_syntax_unclosed_parenthesis, listOf(1)),
            CalcError.Syntax(
                SyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS,
                position = 4,
                length = 1,
            ) to LocalizedError(
                R.string.error_syntax_unexpected_closing_parenthesis,
                listOf(5),
            ),
            CalcError.Syntax(SyntaxErrorKind.INVALID_NUMBER, position = 1, length = 3) to
                LocalizedError(R.string.error_syntax_invalid_number, listOf(2)),
            CalcError.Syntax(SyntaxErrorKind.TRAILING_OPERATOR, position = 1, length = 1) to
                LocalizedError(R.string.error_syntax_trailing_operator, listOf(2)),
            CalcError.DivisionByZero to LocalizedError(R.string.error_division_by_zero),
            CalcError.ResourceLimitExceeded(ResourceLimitKind.AST_DEPTH) to
                LocalizedError(R.string.error_limit_ast_depth),
            CalcError.ResourceLimitExceeded(ResourceLimitKind.EXPONENT_TOO_LARGE) to
                LocalizedError(R.string.error_limit_exponent_too_large),
            CalcError.ResourceLimitExceeded(ResourceLimitKind.OPERAND_TOO_LARGE) to
                LocalizedError(R.string.error_limit_operand_too_large),
            CalcError.ResourceLimitExceeded(ResourceLimitKind.STEP_BUDGET) to
                LocalizedError(R.string.error_limit_step_budget),
            CalcError.Cancelled to LocalizedError(R.string.error_cancelled),
            CalcError.IndeterminateOrNonReal to
                LocalizedError(R.string.error_indeterminate_or_non_real),
            CalcError.InternalError to LocalizedError(R.string.error_internal),
        )

        val mappedIds = mutableListOf<Int>()
        for ((error, expected) in cases) {
            val actual = mapper.mapCommit(error)
            assertEquals("Mismatch for $error", expected, actual)
            assertEquals("Default mode mismatch for $error", expected, mapper.map(error))
            mappedIds += actual.messageRes
        }

        assertEquals(15, mappedIds.toSet().size)
    }

    @Test
    fun preview_mode_suppresses_transient_typing_errors() {
        assertNull(mapper.map(CalcError.Cancelled, EvalMode.PREVIEW))
        assertNull(mapper.mapPreview(CalcError.Cancelled))
        assertNull(mapper.map(CalcError.EmptyInput, EvalMode.PREVIEW))
        assertNull(mapper.mapPreview(CalcError.EmptyInput))
        assertNull(mapper.mapPreview(CalcError.Incomplete))
        assertNull(
            mapper.mapPreview(
                CalcError.Syntax(SyntaxErrorKind.TRAILING_OPERATOR, position = 1, length = 1),
            ),
        )
        assertNull(
            mapper.mapPreview(
                CalcError.Syntax(SyntaxErrorKind.UNEXPECTED_EOF, position = 2, length = 0),
            ),
        )
        assertNull(
            mapper.mapPreview(
                CalcError.Syntax(SyntaxErrorKind.UNCLOSED_PARENTHESIS, position = 0, length = 1),
            ),
        )
        assertNull(mapper.mapPreview(CalcError.UndefinedIdentifier("sq")))
        assertNull(mapper.mapPreview(CalcError.WrongArgumentCount("if", expected = 3, found = 1)))
    }

    @Test
    fun preview_mode_maps_fundamental_errors() {
        assertEquals(
            LocalizedError(R.string.error_division_by_zero),
            mapper.mapPreview(CalcError.DivisionByZero),
        )
        assertEquals(
            LocalizedError(R.string.error_syntax_unexpected_token, listOf(1)),
            mapper.mapPreview(
                CalcError.Syntax(SyntaxErrorKind.UNEXPECTED_TOKEN, position = 0, length = 1),
            ),
        )
        assertEquals(
            LocalizedError(R.string.error_syntax_unexpected_closing_parenthesis, listOf(4)),
            mapper.mapPreview(
                CalcError.Syntax(
                    SyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS,
                    position = 3,
                    length = 1,
                ),
            ),
        )
        assertEquals(
            LocalizedError(R.string.error_limit_exponent_too_large),
            mapper.mapPreview(CalcError.ResourceLimitExceeded(ResourceLimitKind.EXPONENT_TOO_LARGE)),
        )
        assertEquals(
            LocalizedError(R.string.error_indeterminate_or_non_real),
            mapper.mapPreview(CalcError.IndeterminateOrNonReal),
        )
        assertEquals(
            LocalizedError(R.string.error_internal),
            mapper.mapPreview(CalcError.InternalError),
        )
    }

    @Test
    fun syntax_position_overflow_and_negative_values_are_clamped_safely() {
        val maxPositionResult = mapper.mapCommit(
            CalcError.Syntax(
                kind = SyntaxErrorKind.UNEXPECTED_TOKEN,
                position = Int.MAX_VALUE,
                length = 1,
            ),
        )
        assertEquals(listOf(Int.MAX_VALUE), maxPositionResult.formatArgs)

        val negativePositionResult = mapper.mapCommit(
            CalcError.Syntax(
                kind = SyntaxErrorKind.UNEXPECTED_TOKEN,
                position = -5,
                length = 1,
            ),
        )
        assertEquals(listOf(1), negativePositionResult.formatArgs)
    }
}
