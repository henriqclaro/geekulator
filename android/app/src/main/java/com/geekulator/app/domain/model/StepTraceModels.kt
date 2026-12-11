package com.geekulator.app.domain.model

enum class StepRuleCode {
    ORIGINAL_EXPRESSION,
    EVALUATE_PARENTHESES,
    APPLY_FUNCTION,
    APPLY_POWER,
    MULTIPLY_DIVIDE,
    ADD_SUBTRACT,
    DERIVATIVE_CONSTANT_RULE,
    DERIVATIVE_SUM_RULE,
    DERIVATIVE_POWER_RULE,
    DERIVATIVE_PRODUCT_RULE,
    DERIVATIVE_QUOTIENT_RULE,
    DERIVATIVE_CHAIN_RULE,
    INTEGRAL_LINEARITY,
    INTEGRAL_TABLE_RULE,
    ADD_INTEGRATION_CONSTANT,
    SIMPLIFY,
    ISOLATE_VARIABLE,
    CONVERT_UNITS,
    SUBSTITUTE_VALUES,
    FINAL_RESULT,
}

data class SolutionStep(
    val rule: StepRuleCode,
    val expression: String,
    val detail: String? = null,
    val visual: MathVisualTree? = null,
)

data class StepTraceResult(
    val ok: Boolean,
    val steps: List<SolutionStep> = emptyList(),
    val error: CalcError? = null,
)
