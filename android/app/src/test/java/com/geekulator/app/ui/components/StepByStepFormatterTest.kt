package com.geekulator.app.ui.components

import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.SolutionStep
import com.geekulator.app.domain.model.StepRuleCode
import org.junit.Assert.assertTrue
import org.junit.Test

class StepByStepFormatterTest {

    @Test
    fun allStepRuleCodesMapToValidStringResources() {
        for (rule in StepRuleCode.entries) {
            assertTrue("Rule $rule should map to a valid string res", stepRuleLabelRes(rule) != 0)
        }
    }

    @Test
    fun formatStepsForClipboard_formatsNumberedStepsAndDetails() {
        val steps = listOf(
            SolutionStep(StepRuleCode.ORIGINAL_EXPRESSION, "2*(3+4)^2"),
            SolutionStep(StepRuleCode.EVALUATE_PARENTHESES, "2 · 7^2", detail = "3 + 4 = 7"),
            SolutionStep(StepRuleCode.FINAL_RESULT, "98"),
        )
        val formatted = formatStepsForClipboard(
            title = "Steps",
            steps = steps,
            ruleLabels = listOf("Original", "Parentheses", "Result"),
            numberFormatStyle = NumberFormatStyle.DOT_DECIMAL,
        )
        assertTrue(formatted.contains("1. Original: 2*(3+4)^2"))
        assertTrue(formatted.contains("2. Parentheses: 2 · 7^2"))
        assertTrue(formatted.contains("(3 + 4 = 7)"))
        assertTrue(formatted.contains("3. Result: 98"))
    }
}
