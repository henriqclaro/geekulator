package com.geekulator.app.domain.model

sealed interface CalcValue {
    data class Scalar(
        val formatted: String,
        val exactRational: String? = null,
    ) : CalcValue
}
