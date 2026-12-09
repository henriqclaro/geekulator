package com.geekulator.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.geekulator.app.R

/**
 * Maps mathematical symbols and operator glyphs to localized, TalkBack-friendly
 * string resources so screen readers announce meaningful names instead of raw
 * Unicode glyphs.
 */
object MathAccessibility {

    @StringRes
    fun symbolDescriptionRes(rawGlyph: String): Int? = when (rawGlyph.trim()) {
        "∫", "∫ dx" -> R.string.a11y_symbol_integral
        "∑" -> R.string.a11y_symbol_summation
        "∏" -> R.string.a11y_symbol_product
        "√" -> R.string.a11y_symbol_sqrt
        "π" -> R.string.a11y_symbol_pi
        "∠" -> R.string.a11y_symbol_angle
        "d/dx" -> R.string.a11y_symbol_derivative
        "÷", "/" -> R.string.a11y_symbol_divide
        "×", "·", "*" -> R.string.a11y_symbol_multiply
        "−", "-" -> R.string.a11y_symbol_minus
        "+" -> R.string.a11y_symbol_plus
        "^" -> R.string.a11y_symbol_power
        "%" -> R.string.a11y_symbol_percent
        "‰" -> R.string.a11y_symbol_permille
        "!" -> R.string.a11y_symbol_factorial
        "Γ" -> R.string.a11y_symbol_gamma
        "|x|" -> R.string.a11y_symbol_abs
        "∞" -> R.string.a11y_symbol_infinity
        "≠", "!=" -> R.string.a11y_symbol_not_equal
        "≤", "<=" -> R.string.a11y_symbol_less_equal
        "≥", ">=" -> R.string.a11y_symbol_greater_equal
        ";" -> R.string.a11y_symbol_semicolon
        "⌫" -> R.string.a11y_symbol_backspace
        "C" -> R.string.a11y_symbol_clear
        "=" -> R.string.a11y_symbol_equals
        else -> null
    }

    @Composable
    fun speakableSymbol(rawGlyph: String): String {
        val resId = symbolDescriptionRes(rawGlyph)
        return if (resId != null) stringResource(resId) else rawGlyph
    }
}
