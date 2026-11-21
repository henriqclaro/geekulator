package com.geekulator.app.ui.features.calculator

data class CalculatorUiState(
    val expression: String = "",
    val previewDisplay: String? = null,
    val previewExactRational: String? = null,
    val committedDisplay: String? = null,
    val committedExactRational: String? = null,
    val error: LocalizedError? = null,
    val errorSpan: IntRange? = null,
    val isEvaluating: Boolean = false,
)
