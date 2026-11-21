package com.geekulator.app.domain.model

sealed interface CalcValue {
    data class Scalar(
        val formatted: String,
        val exactRational: String? = null,
    ) : CalcValue

    data class Complex(
        val re: String,
        val im: String,
        val formattedRect: String,
        val formattedPolar: String,
        val magnitude: String,
        val angle: String,
    ) : CalcValue
}
