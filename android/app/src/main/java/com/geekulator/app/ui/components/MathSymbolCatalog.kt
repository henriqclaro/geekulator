package com.geekulator.app.ui.components

import androidx.annotation.StringRes
import com.geekulator.app.R
import com.geekulator.app.ui.features.calculator.KeypadContext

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
        CatalogSymbolItem("ln", "ln(", SymbolCategory.CAS, "natural logarithm"),
        CatalogSymbolItem("log", "log(", SymbolCategory.CAS, "logarithm base 10"),
        CatalogSymbolItem("√", "sqrt(", SymbolCategory.CAS, "square root radical"),
    )

    private val complexQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("re", "re(", SymbolCategory.CAS, "real part complex"),
        CatalogSymbolItem("im", "im(", SymbolCategory.CAS, "imaginary part complex"),
        CatalogSymbolItem("conj", "conj(", SymbolCategory.CAS, "complex conjugate"),
        CatalogSymbolItem("arg", "arg(", SymbolCategory.CAS, "complex argument phase"),
        CatalogSymbolItem("|z|", "abs(", SymbolCategory.CAS, "modulus magnitude"),
        CatalogSymbolItem("polar", "∠", SymbolCategory.CAS, "polar angle phasor"),
    )

    private val calculusQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("d/dx", "diff([expr]; [var])", SymbolCategory.CALCULUS, "derivative diff"),
        CatalogSymbolItem("∫", "integrate([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "integral integrate"),
        CatalogSymbolItem("∑", "sum([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "summation sum sigma"),
        CatalogSymbolItem("∏", "prod([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "product prod pi"),
        CatalogSymbolItem("solve", "solve([expr]; [var]; [a])", SymbolCategory.CALCULUS, "root finding solve equation"),
        CatalogSymbolItem("expand", "expand([expr])", SymbolCategory.CAS, "polynomial expand cas"),
    )

    private val unitsQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("km", " km", SymbolCategory.UNITS, "kilometer distance length"),
        CatalogSymbolItem("m/s", " m/s", SymbolCategory.UNITS, "meters per second velocity"),
        CatalogSymbolItem("N", " N", SymbolCategory.UNITS, "newton force"),
        CatalogSymbolItem("J", " J", SymbolCategory.UNITS, "joule energy work"),
        CatalogSymbolItem("W", " W", SymbolCategory.UNITS, "watt power"),
        CatalogSymbolItem("c", "c", SymbolCategory.CONSTANTS, "speed of light constant"),
    )

    fun contextualItemsFor(context: KeypadContext): List<CatalogSymbolItem> = when (context) {
        KeypadContext.SCIENTIFIC -> contextualQuickItems
        KeypadContext.COMPLEX -> complexQuickItems
        KeypadContext.CALCULUS -> calculusQuickItems
        KeypadContext.UNITS -> unitsQuickItems
    }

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
        MathAutocompleteCandidate("nderiv", "nderiv(expr; var; a)", "nderiv([expr]; [var]; [a])"),
        MathAutocompleteCandidate(
            "integrate",
            "integrate(expr; var; a; b)",
            "integrate([expr]; [var]; [a]; [b])",
        ),
        MathAutocompleteCandidate("sum", "sum(expr; var; a; b)", "sum([expr]; [var]; [a]; [b])"),
        MathAutocompleteCandidate("prod", "prod(expr; var; a; b)", "prod([expr]; [var]; [a]; [b])"),
        MathAutocompleteCandidate("solve", "solve(expr; var; a)", "solve([expr]; [var]; [a])"),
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
        CatalogSymbolItem("nderiv(expr; var; a)", "nderiv([expr]; [var]; [a])", SymbolCategory.CALCULUS, "numerical derivative ridders"),
        CatalogSymbolItem(
            "integrate(expr; var; a; b)",
            "integrate([expr]; [var]; [a]; [b])",
            SymbolCategory.CALCULUS,
            "definite integral quadrature",
        ),
        CatalogSymbolItem("sum(expr; var; a; b)", "sum([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "summation sigma"),
        CatalogSymbolItem("prod(expr; var; a; b)", "prod([expr]; [var]; [a]; [b])", SymbolCategory.CALCULUS, "product pi series"),
        CatalogSymbolItem("solve(expr; var; a)", "solve([expr]; [var]; [a])", SymbolCategory.CALCULUS, "root finder solve equation brent newton"),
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
        CatalogSymbolItem("to", " to ", SymbolCategory.UNITS, "unit conversion operator to"),
        CatalogSymbolItem("in", " in ", SymbolCategory.UNITS, "unit conversion operator in"),
        CatalogSymbolItem("m", " m", SymbolCategory.UNITS, "meter length si"),
        CatalogSymbolItem("km", " km", SymbolCategory.UNITS, "kilometer length"),
        CatalogSymbolItem("cm", " cm", SymbolCategory.UNITS, "centimeter length"),
        CatalogSymbolItem("mm", " mm", SymbolCategory.UNITS, "millimeter length"),
        CatalogSymbolItem("mi", " mi", SymbolCategory.UNITS, "mile length imperial"),
        CatalogSymbolItem("ft", " ft", SymbolCategory.UNITS, "foot feet length"),
        CatalogSymbolItem("inch", " inch", SymbolCategory.UNITS, "inch length imperial"),
        CatalogSymbolItem("kg", " kg", SymbolCategory.UNITS, "kilogram mass si"),
        CatalogSymbolItem("g", " g", SymbolCategory.UNITS, "gram mass"),
        CatalogSymbolItem("lb", " lb", SymbolCategory.UNITS, "pound mass imperial"),
        CatalogSymbolItem("s", " s", SymbolCategory.UNITS, "second time si"),
        CatalogSymbolItem("min", " min", SymbolCategory.UNITS, "minute time"),
        CatalogSymbolItem("h", " h", SymbolCategory.UNITS, "hour time"),
        CatalogSymbolItem("m/s", " m/s", SymbolCategory.UNITS, "meters per second velocity"),
        CatalogSymbolItem("km/h", " km/h", SymbolCategory.UNITS, "kilometers per hour speed"),
        CatalogSymbolItem("mph", " mph", SymbolCategory.UNITS, "miles per hour speed"),
        CatalogSymbolItem("knots", " knots", SymbolCategory.UNITS, "nautical speed knots"),
        CatalogSymbolItem("N", " N", SymbolCategory.UNITS, "newton force"),
        CatalogSymbolItem("J", " J", SymbolCategory.UNITS, "joule energy"),
        CatalogSymbolItem("kWh", " kWh", SymbolCategory.UNITS, "kilowatt hour energy"),
        CatalogSymbolItem("W", " W", SymbolCategory.UNITS, "watt power"),
        CatalogSymbolItem("Pa", " Pa", SymbolCategory.UNITS, "pascal pressure"),
        CatalogSymbolItem("bar", " bar", SymbolCategory.UNITS, "bar pressure"),
        CatalogSymbolItem("atm", " atm", SymbolCategory.UNITS, "atmosphere pressure"),
        CatalogSymbolItem("psi", " psi", SymbolCategory.UNITS, "pound square inch pressure"),
        CatalogSymbolItem("°C", " °C", SymbolCategory.UNITS, "celsius temperature"),
        CatalogSymbolItem("°F", " °F", SymbolCategory.UNITS, "fahrenheit temperature"),
        CatalogSymbolItem("K", " K", SymbolCategory.UNITS, "kelvin temperature"),
        CatalogSymbolItem("L", " L", SymbolCategory.UNITS, "liter volume"),
        CatalogSymbolItem("Hz", " Hz", SymbolCategory.UNITS, "hertz frequency"),
        CatalogSymbolItem("B", " B", SymbolCategory.UNITS, "byte data information"),
        CatalogSymbolItem("KiB", " KiB", SymbolCategory.UNITS, "kibibyte binary data iec"),
        CatalogSymbolItem("MiB", " MiB", SymbolCategory.UNITS, "mebibyte binary data iec"),
        CatalogSymbolItem("GiB", " GiB", SymbolCategory.UNITS, "gibibyte binary data iec"),
        // Constants (Mathematical & Physical)
        CatalogSymbolItem("π", "π", SymbolCategory.CONSTANTS, "pi Archimedes constant"),
        CatalogSymbolItem("e", "e", SymbolCategory.CONSTANTS, "Euler number constant"),
        CatalogSymbolItem("φ", "φ", SymbolCategory.CONSTANTS, "golden ratio phi"),
        CatalogSymbolItem("τ", "τ", SymbolCategory.CONSTANTS, "tau 2pi"),
        CatalogSymbolItem("i", "i", SymbolCategory.CONSTANTS, "imaginary unit complex"),
        CatalogSymbolItem("c", "c", SymbolCategory.CONSTANTS, "speed of light physical constant"),
        CatalogSymbolItem("G", "G", SymbolCategory.CONSTANTS, "gravitational constant newton"),
        CatalogSymbolItem("h", "h", SymbolCategory.CONSTANTS, "planck constant quantum"),
        CatalogSymbolItem("ħ", "ħ", SymbolCategory.CONSTANTS, "reduced planck hbar"),
        CatalogSymbolItem("k_B", "k_B", SymbolCategory.CONSTANTS, "boltzmann constant thermodynamics"),
        CatalogSymbolItem("N_A", "N_A", SymbolCategory.CONSTANTS, "avogadro constant chemistry"),
        CatalogSymbolItem("q_e", "q_e", SymbolCategory.CONSTANTS, "elementary charge electron"),
        CatalogSymbolItem("eps_0", "eps_0", SymbolCategory.CONSTANTS, "vacuum permittivity epsilon"),
        CatalogSymbolItem("mu_0", "mu_0", SymbolCategory.CONSTANTS, "vacuum permeability mu"),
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
