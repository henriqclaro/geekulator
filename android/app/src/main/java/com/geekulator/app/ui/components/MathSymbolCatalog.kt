package com.geekulator.app.ui.components

import androidx.annotation.StringRes
import com.geekulator.app.R

data class ArgumentSlotSpan(
    val token: String,
    val startIndex: Int,
    val endExclusive: Int,
) {
    val range: IntRange
        get() = startIndex until endExclusive
}

data class MathAutocompleteCandidate(
    val triggerName: String,
    val displaySignature: String,
    val insertTemplate: String,
)

enum class SymbolCategory(@StringRes val titleRes: Int) {
    TRIG(R.string.category_trig),
    HYPERBOLIC(R.string.category_hyperbolic),
    CALCULUS(R.string.category_calculus),
    CAS(R.string.category_cas),
    UNITS(R.string.category_units),
    CONSTANTS(R.string.category_constants),
    GREEK(R.string.category_greek),
}

data class CatalogSymbolItem(
    val label: String,
    val insertToken: String,
    val category: SymbolCategory,
    val keywords: String,
)

object MathSymbolCatalog {
    val argumentSlotTokens: List<String> = listOf("[expr]", "[var]", "[a]", "[b]")

    val contextualQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("sin", "sin(", SymbolCategory.TRIG, "sine trig"),
        CatalogSymbolItem("cos", "cos(", SymbolCategory.TRIG, "cosine trig"),
        CatalogSymbolItem("tan", "tan(", SymbolCategory.TRIG, "tangent trig"),
        CatalogSymbolItem("√", "sqrt(", SymbolCategory.CAS, "square root radical"),
        CatalogSymbolItem("ln", "ln(", SymbolCategory.CAS, "natural logarithm"),
        CatalogSymbolItem("d/dx", "diff([expr]; [var])", SymbolCategory.CALCULUS, "derivative diff"),
        CatalogSymbolItem("∫", "integrate([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "integral integrate"),
    )

    val autocompleteCandidates: List<MathAutocompleteCandidate> = listOf(
        MathAutocompleteCandidate("sin", "sin(x)", "sin("),
        MathAutocompleteCandidate("cos", "cos(x)", "cos("),
        MathAutocompleteCandidate("tan", "tan(x)", "tan("),
        MathAutocompleteCandidate("asin", "asin(x)", "asin("),
        MathAutocompleteCandidate("acos", "acos(x)", "acos("),
        MathAutocompleteCandidate("atan", "atan(x)", "atan("),
        MathAutocompleteCandidate("sinh", "sinh(x)", "sinh("),
        MathAutocompleteCandidate("cosh", "cosh(x)", "cosh("),
        MathAutocompleteCandidate("tanh", "tanh(x)", "tanh("),
        MathAutocompleteCandidate("sqrt", "sqrt(x)", "sqrt("),
        MathAutocompleteCandidate("cbrt", "cbrt(x)", "cbrt("),
        MathAutocompleteCandidate("ln", "ln(x)", "ln("),
        MathAutocompleteCandidate("log", "log(x)", "log("),
        MathAutocompleteCandidate("exp", "exp(x)", "exp("),
        MathAutocompleteCandidate("abs", "abs(x)", "abs("),
        MathAutocompleteCandidate("diff", "diff(expr; var)", "diff([expr]; [var])"),
        MathAutocompleteCandidate(
            "integrate",
            "integrate(expr; var; a; b)",
            "integrate([expr]; [var]; [a]; [b])",
        ),
        MathAutocompleteCandidate("expand", "expand(expr)", "expand([expr])"),
        MathAutocompleteCandidate("simplify", "simplify(expr)", "simplify([expr])"),
        MathAutocompleteCandidate("det", "det(A)", "det([expr])"),
        MathAutocompleteCandidate("inv", "inv(A)", "inv([expr])"),
        MathAutocompleteCandidate("rref", "rref(A)", "rref([expr])"),
    )

    val allCatalogSymbols: List<CatalogSymbolItem> = listOf(
        // Trig
        CatalogSymbolItem("sin(x)", "sin(", SymbolCategory.TRIG, "sine sin"),
        CatalogSymbolItem("cos(x)", "cos(", SymbolCategory.TRIG, "cosine cos"),
        CatalogSymbolItem("tan(x)", "tan(", SymbolCategory.TRIG, "tangent tan"),
        CatalogSymbolItem("asin(x)", "asin(", SymbolCategory.TRIG, "arcsine asin inverse"),
        CatalogSymbolItem("acos(x)", "acos(", SymbolCategory.TRIG, "arccosine acos inverse"),
        CatalogSymbolItem("atan(x)", "atan(", SymbolCategory.TRIG, "arctangent atan inverse"),
        // Hyperbolic
        CatalogSymbolItem("sinh(x)", "sinh(", SymbolCategory.HYPERBOLIC, "hyperbolic sine sinh"),
        CatalogSymbolItem("cosh(x)", "cosh(", SymbolCategory.HYPERBOLIC, "hyperbolic cosine cosh"),
        CatalogSymbolItem("tanh(x)", "tanh(", SymbolCategory.HYPERBOLIC, "hyperbolic tangent tanh"),
        CatalogSymbolItem("asinh(x)", "asinh(", SymbolCategory.HYPERBOLIC, "inverse hyperbolic sine"),
        CatalogSymbolItem("acosh(x)", "acosh(", SymbolCategory.HYPERBOLIC, "inverse hyperbolic cosine"),
        CatalogSymbolItem("atanh(x)", "atanh(", SymbolCategory.HYPERBOLIC, "inverse hyperbolic tangent"),
        // Calculus
        CatalogSymbolItem("diff(expr; var)", "diff([expr]; [var])", SymbolCategory.CALCULUS, "derivative differentiate d/dx"),
        CatalogSymbolItem(
            "integrate(expr; var; a; b)",
            "integrate([expr]; [var]; [a]; [b])",
            SymbolCategory.CALCULUS,
            "definite integral quadrature",
        ),
        CatalogSymbolItem("sum(expr; var; a; b)", "sum([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "summation sigma"),
        // CAS & Algebra
        CatalogSymbolItem("expand(expr)", "expand([expr])", SymbolCategory.CAS, "polynomial expand cas"),
        CatalogSymbolItem("simplify(expr)", "simplify([expr])", SymbolCategory.CAS, "algebraic simplify cas"),
        CatalogSymbolItem("√(x)", "sqrt(", SymbolCategory.CAS, "square root sqrt"),
        CatalogSymbolItem("∛(x)", "cbrt(", SymbolCategory.CAS, "cube root cbrt"),
        CatalogSymbolItem("ln(x)", "ln(", SymbolCategory.CAS, "natural log ln"),
        CatalogSymbolItem("log(x)", "log(", SymbolCategory.CAS, "base 10 logarithm"),
        CatalogSymbolItem("exp(x)", "exp(", SymbolCategory.CAS, "exponential e^x"),
        CatalogSymbolItem("abs(x)", "abs(", SymbolCategory.CAS, "absolute value magnitude"),
        CatalogSymbolItem("det(A)", "det([expr])", SymbolCategory.CAS, "matrix determinant linalg"),
        CatalogSymbolItem("inv(A)", "inv([expr])", SymbolCategory.CAS, "matrix inverse linalg"),
        CatalogSymbolItem("rref(A)", "rref([expr])", SymbolCategory.CAS, "reduced row echelon form"),
        // Units
        CatalogSymbolItem("to", " to ", SymbolCategory.UNITS, "unit conversion operator"),
        CatalogSymbolItem("m", " m", SymbolCategory.UNITS, "meter length"),
        CatalogSymbolItem("km", " km", SymbolCategory.UNITS, "kilometer length"),
        CatalogSymbolItem("kg", " kg", SymbolCategory.UNITS, "kilogram mass"),
        CatalogSymbolItem("s", " s", SymbolCategory.UNITS, "second time"),
        CatalogSymbolItem("N", " N", SymbolCategory.UNITS, "newton force"),
        CatalogSymbolItem("J", " J", SymbolCategory.UNITS, "joule energy"),
        CatalogSymbolItem("Pa", " Pa", SymbolCategory.UNITS, "pascal pressure"),
        CatalogSymbolItem("degC", " degC", SymbolCategory.UNITS, "celsius temperature"),
        CatalogSymbolItem("K", " K", SymbolCategory.UNITS, "kelvin temperature"),
        // Constants
        CatalogSymbolItem("π", "π", SymbolCategory.CONSTANTS, "pi Archimedes constant"),
        CatalogSymbolItem("e", "e", SymbolCategory.CONSTANTS, "Euler number constant"),
        CatalogSymbolItem("φ", "φ", SymbolCategory.CONSTANTS, "golden ratio phi"),
        CatalogSymbolItem("τ", "τ", SymbolCategory.CONSTANTS, "tau 2pi"),
        CatalogSymbolItem("i", "i", SymbolCategory.CONSTANTS, "imaginary unit complex"),
        // Greek & Variables
        CatalogSymbolItem("θ", "θ", SymbolCategory.GREEK, "theta angle variable"),
        CatalogSymbolItem("α", "α", SymbolCategory.GREEK, "alpha greek"),
        CatalogSymbolItem("β", "β", SymbolCategory.GREEK, "beta greek"),
        CatalogSymbolItem("γ", "γ", SymbolCategory.GREEK, "gamma greek"),
        CatalogSymbolItem("λ", "λ", SymbolCategory.GREEK, "lambda eigenvalue"),
        CatalogSymbolItem("ω", "ω", SymbolCategory.GREEK, "omega angular frequency"),
    )

    fun findArgumentSlots(expression: String): List<ArgumentSlotSpan> {
        if (expression.isEmpty()) return emptyList()
        val found = mutableListOf<ArgumentSlotSpan>()
        var searchIndex = 0
        while (searchIndex < expression.length) {
            var earliestSlot: ArgumentSlotSpan? = null
            for (token in argumentSlotTokens) {
                val idx = expression.indexOf(token, startIndex = searchIndex)
                if (idx >= 0) {
                    val candidate = ArgumentSlotSpan(
                        token = token,
                        startIndex = idx,
                        endExclusive = idx + token.length,
                    )
                    if (earliestSlot == null || candidate.startIndex < earliestSlot.startIndex) {
                        earliestSlot = candidate
                    }
                }
            }
            if (earliestSlot == null) {
                break
            }
            found += earliestSlot
            searchIndex = earliestSlot.endExclusive
        }
        return found
    }

    fun findNextArgumentSlot(
        expression: String,
        currentSelection: IntRange?,
        cursorPosition: Int,
    ): ArgumentSlotSpan? {
        val slots = findArgumentSlots(expression)
        if (slots.isEmpty()) return null
        val anchor = currentSelection?.let { it.last + 1 } ?: cursorPosition
        return slots.firstOrNull { it.startIndex >= anchor } ?: slots.first()
    }

    fun extractAutocompletePrefix(expression: String, cursorPosition: Int): Pair<String, IntRange>? {
        if (expression.isEmpty()) return null
        val safeCursor = cursorPosition.coerceIn(0, expression.length)
        var start = safeCursor
        while (start > 0 && expression[start - 1].isLetter()) {
            start--
        }
        if (start == safeCursor) return null
        // Avoid triggering inside a bracketed slot like [expr]
        if (start > 0 && expression[start - 1] == '[') return null
        val prefix = expression.substring(start, safeCursor)
        return prefix to (start until safeCursor)
    }

    fun matchingAutocomplete(expression: String, cursorPosition: Int): List<MathAutocompleteCandidate> {
        val (prefix, _) = extractAutocompletePrefix(expression, cursorPosition) ?: return emptyList()
        val lower = prefix.lowercase()
        return autocompleteCandidates.filter { candidate ->
            candidate.triggerName.startsWith(lower)
        }
    }
}
