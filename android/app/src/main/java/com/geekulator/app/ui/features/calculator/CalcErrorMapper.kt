package com.geekulator.app.ui.features.calculator

import androidx.annotation.StringRes
import com.geekulator.app.R
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.SyntaxErrorKind

data class LocalizedError(
    @StringRes val messageRes: Int,
    val formatArgs: List<Any> = emptyList(),
)

enum class EvalMode {
    PREVIEW,
    COMMIT,
}

class CalcErrorMapper {
    fun map(error: CalcError, mode: EvalMode = EvalMode.COMMIT): LocalizedError? =
        when (error) {
            CalcError.EmptyInput -> when (mode) {
                EvalMode.PREVIEW -> null
                EvalMode.COMMIT -> LocalizedError(R.string.error_empty_input)
            }

            CalcError.Incomplete -> when (mode) {
                EvalMode.PREVIEW -> null
                EvalMode.COMMIT -> LocalizedError(R.string.error_incomplete_template)
            }

            CalcError.Cancelled -> when (mode) {
                EvalMode.PREVIEW -> null
                EvalMode.COMMIT -> LocalizedError(R.string.error_cancelled)
            }

            is CalcError.Syntax -> when {
                mode == EvalMode.PREVIEW && isTransientPreviewSyntax(error.kind) -> null
                else -> mapSyntax(error)
            }
            CalcError.DivisionByZero -> LocalizedError(R.string.error_division_by_zero)
            is CalcError.ResourceLimitExceeded -> mapResourceLimit(error.kind)
            CalcError.IndeterminateOrNonReal ->
                LocalizedError(R.string.error_indeterminate_or_non_real)

            is CalcError.UndefinedIdentifier -> when (mode) {
                EvalMode.PREVIEW -> null
                EvalMode.COMMIT -> LocalizedError(
                    messageRes = R.string.error_undefined_identifier,
                    formatArgs = listOf(error.name),
                )
            }

            is CalcError.WrongArgumentCount -> when (mode) {
                EvalMode.PREVIEW -> null
                EvalMode.COMMIT -> LocalizedError(
                    messageRes = R.string.error_wrong_arg_count,
                    formatArgs = listOf(error.name, error.expected, error.found),
                )
            }

            CalcError.DomainError -> LocalizedError(R.string.error_domain)
            CalcError.InvalidDefinition -> LocalizedError(R.string.error_invalid_definition)
            is CalcError.DimensionMismatch -> LocalizedError(
                messageRes = R.string.error_dimension_mismatch,
                formatArgs = listOf(error.expected, error.found),
            )

            CalcError.SingularMatrix -> LocalizedError(R.string.error_singular_matrix)
            CalcError.InvalidMatrixDimensions ->
                LocalizedError(R.string.error_invalid_matrix_dimensions)

            CalcError.SerializationError -> LocalizedError(R.string.error_serialization)
            CalcError.NoClosedFormAntiderivative ->
                LocalizedError(R.string.error_no_closed_form_antiderivative)
            CalcError.OrderingUndefinedForType ->
                LocalizedError(R.string.error_ordering_undefined)
            CalcError.UnboundVariableInInequality ->
                LocalizedError(R.string.error_unbound_variable_in_inequality)
            CalcError.InternalError -> LocalizedError(R.string.error_internal)
        }

    fun mapPreview(error: CalcError): LocalizedError? = map(error, EvalMode.PREVIEW)

    fun mapCommit(error: CalcError): LocalizedError =
        requireNotNull(map(error, EvalMode.COMMIT))

    private fun isTransientPreviewSyntax(kind: SyntaxErrorKind): Boolean = when (kind) {
        SyntaxErrorKind.TRAILING_OPERATOR,
        SyntaxErrorKind.UNEXPECTED_EOF,
        SyntaxErrorKind.UNCLOSED_PARENTHESIS,
        -> true

        SyntaxErrorKind.UNEXPECTED_TOKEN,
        SyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS,
        SyntaxErrorKind.INVALID_NUMBER,
        -> false
    }

    private fun mapSyntax(error: CalcError.Syntax): LocalizedError {
        val displayPosition = error.position.coerceIn(0, Int.MAX_VALUE - 1) + 1
        return when (error.kind) {
            SyntaxErrorKind.UNEXPECTED_TOKEN -> LocalizedError(
                messageRes = R.string.error_syntax_unexpected_token,
                formatArgs = listOf(displayPosition),
            )

            SyntaxErrorKind.UNEXPECTED_EOF -> LocalizedError(
                messageRes = R.string.error_syntax_unexpected_eof,
            )

            SyntaxErrorKind.UNCLOSED_PARENTHESIS -> LocalizedError(
                messageRes = R.string.error_syntax_unclosed_parenthesis,
                formatArgs = listOf(displayPosition),
            )

            SyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS -> LocalizedError(
                messageRes = R.string.error_syntax_unexpected_closing_parenthesis,
                formatArgs = listOf(displayPosition),
            )

            SyntaxErrorKind.INVALID_NUMBER -> LocalizedError(
                messageRes = R.string.error_syntax_invalid_number,
                formatArgs = listOf(displayPosition),
            )

            SyntaxErrorKind.TRAILING_OPERATOR -> LocalizedError(
                messageRes = R.string.error_syntax_trailing_operator,
                formatArgs = listOf(displayPosition),
            )
        }
    }

    private fun mapResourceLimit(kind: ResourceLimitKind): LocalizedError =
        when (kind) {
            ResourceLimitKind.AST_DEPTH -> LocalizedError(R.string.error_limit_ast_depth)
            ResourceLimitKind.EXPONENT_TOO_LARGE ->
                LocalizedError(R.string.error_limit_exponent_too_large)

            ResourceLimitKind.OPERAND_TOO_LARGE ->
                LocalizedError(R.string.error_limit_operand_too_large)

            ResourceLimitKind.STEP_BUDGET -> LocalizedError(R.string.error_limit_step_budget)
            ResourceLimitKind.CALL_DEPTH -> LocalizedError(R.string.error_limit_call_depth)
            ResourceLimitKind.MATRIX_TOO_LARGE ->
                LocalizedError(R.string.error_limit_matrix_too_large)
        }
}
