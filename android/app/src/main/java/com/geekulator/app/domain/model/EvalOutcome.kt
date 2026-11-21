package com.geekulator.app.domain.model

sealed interface EvalOutcome {
    data class Success(val value: CalcValue) : EvalOutcome

    data class Failure(val error: CalcError) : EvalOutcome
}
