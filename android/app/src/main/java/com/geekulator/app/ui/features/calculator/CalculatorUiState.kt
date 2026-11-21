package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.ResultDisclosureMode
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import com.geekulator.app.ui.components.AltModeState

data class CalculatorUiState(
    val expression: String = "",
    val cursorPosition: Int = 0,
    val activeSlotRange: IntRange? = null,
    val previewDisplay: String? = null,
    val previewExactRational: String? = null,
    val committedValue: CalcValue? = null,
    val committedDisplay: String? = null,
    val committedExactRational: String? = null,
    val committedAlternateDisplay: String? = null,
    val committedDisclosureMode: ResultDisclosureMode = ResultDisclosureMode.DEFAULT,
    val error: LocalizedError? = null,
    val errorSpan: IntRange? = null,
    val isEvaluating: Boolean = false,
    val altMode: AltModeState = AltModeState.OFF,
    val angleUnit: AngleUnit = AngleUnit.RAD,
    val activeFeature: CalculatorFeature = CalculatorFeature.EXPRESSION,
    val committedHistory: List<Pair<String, String>> = emptyList(),
    val savedVariables: List<SessionVariable> = emptyList(),
    val savedFunctions: List<SessionFunction> = emptyList(),
)
