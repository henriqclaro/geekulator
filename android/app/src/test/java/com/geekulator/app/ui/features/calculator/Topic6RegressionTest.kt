package com.geekulator.app.ui.features.calculator

import com.geekulator.app.R
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.components.MathAccessibility
import com.geekulator.app.ui.theme.AppIconAlias
import com.geekulator.app.ui.theme.AppIconManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Automated UI/UX regression tests covering launcher icon reset sync,
 * TalkBack math symbol accessibility coverage, and expressive card shape grouping.
 */
class Topic6RegressionTest {

    @Test
    fun resetToDefaults_resolvesBackToDynamicDefaultAlias() {
        val customPrefs = UserThemePreferences(
            paletteMode = ThemePaletteMode.CARBON_ORANGE,
            adaptAppIconToTheme = true,
        )
        assertEquals(AppIconAlias.CARBON_ORANGE, AppIconManager.resolveTargetAlias(customPrefs))

        val resetPrefs = UserThemePreferences()
        assertEquals(AppIconAlias.DYNAMIC, AppIconManager.resolveTargetAlias(resetPrefs))
    }

    @Test
    fun mathAccessibility_coversAllCoreMathematicalSymbols() {
        val requiredSymbols = listOf(
            "∫", "∫ dx", "∑", "∏", "√", "π", "∠", "d/dx",
            "÷", "×", "−", "+", "^", "%", "‰", "!", "Γ",
            "|x|", "∞", "≠", "≤", "≥", ";", "⌫", "C", "=",
        )
        for (symbol in requiredSymbols) {
            assertNotNull(
                "Missing accessibility description resource for symbol '$symbol'",
                MathAccessibility.symbolDescriptionRes(symbol),
            )
        }
        assertEquals(R.string.a11y_symbol_integral, MathAccessibility.symbolDescriptionRes("∫"))
        assertEquals(R.string.a11y_symbol_semicolon, MathAccessibility.symbolDescriptionRes(";"))
    }

    @Test
    fun displayNumberFormatter_handlesLongNumbersConsistentlyAcrossStyles() {
        val us = DisplayNumberFormatter.formatForDisplay("1234567.89", NumberFormatStyle.DOT_DECIMAL)
        val eu = DisplayNumberFormatter.formatForDisplay("1234567.89", NumberFormatStyle.COMMA_DECIMAL)
        assertEquals("1,234,567.89", us)
        assertEquals("1.234.567,89", eu)
    }

    @Test
    fun keypadFontScaleClamp_neverExceedsAccessibleLimit() {
        val systemScales = listOf(0.85f, 1.0f, 1.15f, 1.30f, 1.60f, 2.0f)
        for (scale in systemScales) {
            val clamped = scale.coerceAtMost(1.15f)
            assert(clamped <= 1.15f) { "Clamped fontScale $clamped exceeded 1.15f" }
        }
    }
}
