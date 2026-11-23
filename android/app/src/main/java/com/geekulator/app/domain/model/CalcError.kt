package com.geekulator.app.domain.model

sealed interface CalcError {
    data object EmptyInput : CalcError
    data object Incomplete : CalcError

    data class Syntax(
        val kind: SyntaxErrorKind,
        val position: Int,
        val length: Int,
    ) : CalcError

    data object DivisionByZero : CalcError

    data class ResourceLimitExceeded(
        val kind: ResourceLimitKind,
    ) : CalcError

    data object Cancelled : CalcError

    data object IndeterminateOrNonReal : CalcError

    data class UndefinedIdentifier(
        val name: String,
    ) : CalcError

    data class WrongArgumentCount(
        val name: String,
        val expected: Int,
        val found: Int,
    ) : CalcError

    data object DomainError : CalcError

    data object InvalidDefinition : CalcError

    data class DimensionMismatch(
        val expected: String,
        val found: String,
    ) : CalcError

    data object SingularMatrix : CalcError

    data object InvalidMatrixDimensions : CalcError

    data object SerializationError : CalcError

    data object NoClosedFormAntiderivative : CalcError

    data object OrderingUndefinedForType : CalcError

    data object UnboundVariableInInequality : CalcError

    data object InternalError : CalcError
}
