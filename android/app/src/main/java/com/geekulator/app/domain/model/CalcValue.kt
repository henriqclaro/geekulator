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

    data class Quantity(
        val value: String,
        val unit: String,
        val formatted: String,
        val dimension: String,
        val compatibleUnits: List<String> = emptyList(),
    ) : CalcValue

    data class Symbolic(
        val expression: String,
        val pretty: String,
        val variables: List<String> = emptyList(),
        val plottableExpression: String = expression,
    ) : CalcValue

    data class Matrix(
        val rows: Int,
        val cols: Int,
        val cells: List<String>,
    ) : CalcValue

    data class Boolean(
        val value: kotlin.Boolean,
    ) : CalcValue
}

enum class SymbolicAction {
    PLOT_2D,
    DIFFERENTIATE,
    EXPAND,
}
