package com.geekulator.app.ui.features.calculator

import com.geekulator.app.domain.model.NumberFormatStyle

/**
 * Pure presentation formatter for displaying output numbers with localized grouping and decimal
 * separators (`1,234.56` vs `1.234,56`). Never alters parser input or performs math.
 */
object DisplayNumberFormatter {
    private val NUMERIC_TOKEN_REGEX = Regex("""(?<![A-Za-z_0-9^])(\d+)(?:\.(\d+))?(e[+-]?\d+)?""")

    fun formatForDisplay(raw: String, style: NumberFormatStyle): String {
        if (raw.isBlank()) return raw
        // Do not alter function definitions like `f(x; y) = x^2 + 2*y`
        if (raw.contains('=') && raw.contains('(')) return raw

        val groupingSep = when (style) {
            NumberFormatStyle.DOT_DECIMAL -> ','
            NumberFormatStyle.COMMA_DECIMAL -> '.'
        }
        val decimalSep = when (style) {
            NumberFormatStyle.DOT_DECIMAL -> '.'
            NumberFormatStyle.COMMA_DECIMAL -> ','
        }

        return NUMERIC_TOKEN_REGEX.replace(raw) { match ->
            val intPart = match.groupValues[1]
            val fracPart = match.groupValues[2]
            val expPart = match.groupValues[3]

            val groupedInt = if (intPart.length > 3) {
                insertThousandsSeparator(intPart, groupingSep)
            } else {
                intPart
            }

            buildString {
                append(groupedInt)
                if (fracPart.isNotEmpty()) {
                    append(decimalSep)
                    append(fracPart)
                }
                if (expPart.isNotEmpty()) {
                    append(expPart)
                }
            }
        }
    }

    private fun insertThousandsSeparator(digits: String, separator: Char): String {
        val sb = StringBuilder(digits.length + digits.length / 3)
        val firstGroupLen = digits.length % 3
        var index = 0
        if (firstGroupLen > 0) {
            sb.append(digits, 0, firstGroupLen)
            index = firstGroupLen
        }
        while (index < digits.length) {
            if (sb.isNotEmpty()) {
                sb.append(separator)
            }
            sb.append(digits, index, index + 3)
            index += 3
        }
        return sb.toString()
    }
}
