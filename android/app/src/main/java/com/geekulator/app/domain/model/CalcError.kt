package com.geekulator.app.domain.model

sealed interface CalcError {
    data object EmptyInput : CalcError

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

    data object InternalError : CalcError
}
