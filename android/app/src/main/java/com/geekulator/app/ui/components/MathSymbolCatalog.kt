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
    CALCULUS(R.string.category_calculus),
    CAS(R.string.category_cas),
    LOGIC(R.string.category_logic),
    TRIG(R.string.category_trig),
    HYPERBOLIC(R.string.category_hyperbolic),
    LINALG(R.string.category_linalg),
    STATISTICS(R.string.category_statistics),
    UNITS(R.string.category_units),
    CONSTANTS(R.string.category_constants),
}

data class SiUnitPrefix(
    val symbol: String,
    val tokenPrefix: String,
    val name: String,
    val exponentLabel: String,
)

data class CatalogSymbolItem(
    val label: String,
    /** Supports optional `|` cursor marker (stripped on insertion, placing cursor at `|`). */
    val insertToken: String,
    val category: SymbolCategory,
    val keywords: String,
    @StringRes val titleRes: Int? = null,
    @StringRes val descRes: Int? = null,
    val signature: String? = null,
    val exampleExpression: String? = null,
    val isMultiArgCard: Boolean = false,
    val acceptsSiPrefix: Boolean = false,
)

fun CatalogSymbolItem.withSiPrefix(prefix: SiUnitPrefix?): Pair<String, String> {
    if (prefix == null || !acceptsSiPrefix) return label to insertToken
    val trimmed = insertToken.trimStart()
    val leadingSpace = if (insertToken.startsWith(" ")) " " else ""
    return "${prefix.symbol}$label" to "$leadingSpace${prefix.tokenPrefix}$trimmed"
}

/**
 * Clean cursor-marker helper: splits `"d/dx(|)"` into `("d/dx()", 5)`.
 * Preserves the mathematical point-evaluation bar operator `" | "` (surrounded by spaces),
 * e.g. `"d/dx(6x^2) | x = 3"` stays intact with cursor at the end.
 */
fun unpackCursorTemplate(template: String): Pair<String, Int> {
    var marker = -1
    for (i in template.indices) {
        if (template[i] == '|') {
            val isEvalBarOperator = i > 0 && template[i - 1] == ' ' &&
                i + 1 < template.length && template[i + 1] == ' '
            if (!isEvalBarOperator) {
                marker = i
                break
            }
        }
    }
    return if (marker >= 0) {
        val clean = template.removeRange(marker, marker + 1)
        clean to marker
    } else {
        template to template.length
    }
}

object MathSymbolCatalog {
    val argumentSlotTokens: List<String> = listOf("[expr]", "[var]", "[a]", "[b]")

    val contextualQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("sin", "sin(|)", SymbolCategory.TRIG, "sine trig"),
        CatalogSymbolItem("cos", "cos(|)", SymbolCategory.TRIG, "cosine trig"),
        CatalogSymbolItem("tan", "tan(|)", SymbolCategory.TRIG, "tangent trig"),
        CatalogSymbolItem("ln", "ln(|)", SymbolCategory.CAS, "natural logarithm"),
        CatalogSymbolItem("log", "log(|)", SymbolCategory.CAS, "logarithm base 10"),
        CatalogSymbolItem("√", "sqrt(|)", SymbolCategory.CAS, "square root radical"),
        CatalogSymbolItem("∛", "cbrt(|)", SymbolCategory.CAS, "cube root radical"),
        CatalogSymbolItem("|x|", "abs(|)", SymbolCategory.CAS, "absolute value"),
        CatalogSymbolItem("eˣ", "exp(|)", SymbolCategory.CAS, "exponential"),
    )

    private val complexQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("re", "re(|)", SymbolCategory.CAS, "real part complex"),
        CatalogSymbolItem("im", "im(|)", SymbolCategory.CAS, "imaginary part complex"),
        CatalogSymbolItem("conj", "conj(|)", SymbolCategory.CAS, "complex conjugate"),
        CatalogSymbolItem("arg", "arg(|)", SymbolCategory.CAS, "complex argument phase"),
        CatalogSymbolItem("|z|", "abs(|)", SymbolCategory.CAS, "modulus magnitude"),
        CatalogSymbolItem("∠", "∠", SymbolCategory.CAS, "polar angle phasor"),
        CatalogSymbolItem("eⁱ", "e^(i*|)", SymbolCategory.CAS, "euler formula complex exponential"),
        CatalogSymbolItem("°", "°", SymbolCategory.UNITS, "degree angle"),
    )

    private val calculusQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("d/dx", "d/dx(|)", SymbolCategory.CALCULUS, "derivative diff"),
        CatalogSymbolItem("∫", "∫(|, )  dx", SymbolCategory.CALCULUS, "integral integrate"),
        CatalogSymbolItem("∫ dx", "∫ | dx", SymbolCategory.CALCULUS, "indefinite integral antiderivative"),
        CatalogSymbolItem("∑", "∑(k = |, ) ", SymbolCategory.CALCULUS, "summation sum sigma"),
        CatalogSymbolItem("∏", "∏(k = |, ) ", SymbolCategory.CALCULUS, "product prod pi"),
        CatalogSymbolItem("solve", "solve(| = 0, x)", SymbolCategory.CALCULUS, "root finding solve equation"),
        CatalogSymbolItem("lim", "lim(|, x, 0)", SymbolCategory.CALCULUS, "limit lim infinity"),
        CatalogSymbolItem("taylor", "taylor(|, x, 5)", SymbolCategory.CALCULUS, "taylor maclaurin series polynomial"),
        CatalogSymbolItem("expand", "expand(|)", SymbolCategory.CAS, "polynomial expand cas"),
        CatalogSymbolItem("simplify", "simplify(|)", SymbolCategory.CAS, "algebraic simplify cas"),
    )

    private val unitsQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("to", " to ", SymbolCategory.UNITS, "convert unit to"),
        CatalogSymbolItem("km", " km", SymbolCategory.UNITS, "kilometer distance length"),
        CatalogSymbolItem("m/s", " m/s", SymbolCategory.UNITS, "meters per second velocity"),
        CatalogSymbolItem("m/s²", " m/s^2", SymbolCategory.UNITS, "meters per second squared acceleration"),
        CatalogSymbolItem("kg", " kg", SymbolCategory.UNITS, "kilogram mass"),
        CatalogSymbolItem("N", " N", SymbolCategory.UNITS, "newton force"),
        CatalogSymbolItem("Pa", " Pa", SymbolCategory.UNITS, "pascal pressure"),
        CatalogSymbolItem("J", " J", SymbolCategory.UNITS, "joule energy work"),
        CatalogSymbolItem("W", " W", SymbolCategory.UNITS, "watt power"),
        CatalogSymbolItem("Hz", " Hz", SymbolCategory.UNITS, "hertz frequency"),
        CatalogSymbolItem("V", " V", SymbolCategory.UNITS, "volt electric potential"),
        CatalogSymbolItem("Ω", " ohm", SymbolCategory.UNITS, "ohm electrical resistance"),
        CatalogSymbolItem("°C", " °C", SymbolCategory.UNITS, "celsius temperature"),
        CatalogSymbolItem("c", "c", SymbolCategory.CONSTANTS, "speed of light constant"),
        CatalogSymbolItem("g₀", "g_0", SymbolCategory.CONSTANTS, "standard gravity constant"),
    )

    private val logicQuickItems: List<CatalogSymbolItem> = listOf(
        CatalogSymbolItem("and", " and ", SymbolCategory.LOGIC, "logical conjunction and"),
        CatalogSymbolItem("or", " or ", SymbolCategory.LOGIC, "logical disjunction or"),
        CatalogSymbolItem("xor", " xor ", SymbolCategory.LOGIC, "exclusive or xor"),
        CatalogSymbolItem("not", "not ", SymbolCategory.LOGIC, "logical negation not"),
        CatalogSymbolItem("if", "if(|; ; )", SymbolCategory.LOGIC, "conditional if piecewise"),
        CatalogSymbolItem("==", " == ", SymbolCategory.LOGIC, "equality comparison"),
        CatalogSymbolItem("≠", " ≠ ", SymbolCategory.LOGIC, "not equal comparison"),
        CatalogSymbolItem("≤", " ≤ ", SymbolCategory.LOGIC, "less than or equal"),
        CatalogSymbolItem("≥", " ≥ ", SymbolCategory.LOGIC, "greater than or equal"),
        CatalogSymbolItem("true", "true", SymbolCategory.LOGIC, "boolean true"),
        CatalogSymbolItem("false", "false", SymbolCategory.LOGIC, "boolean false"),
    )

    fun contextualItemsFor(context: KeypadContext): List<CatalogSymbolItem> = when (context) {
        KeypadContext.SCIENTIFIC -> contextualQuickItems
        KeypadContext.COMPLEX -> complexQuickItems
        KeypadContext.CALCULUS -> calculusQuickItems
        KeypadContext.UNITS -> unitsQuickItems
        KeypadContext.LOGIC -> logicQuickItems
    }

    val autocompleteCandidates: List<MathAutocompleteCandidate> = listOf(
        MathAutocompleteCandidate("sin", "sin()", "sin(|)"),
        MathAutocompleteCandidate("cos", "cos()", "cos(|)"),
        MathAutocompleteCandidate("tan", "tan()", "tan(|)"),
        MathAutocompleteCandidate("csc", "csc()", "csc(|)"),
        MathAutocompleteCandidate("sec", "sec()", "sec(|)"),
        MathAutocompleteCandidate("cot", "cot()", "cot(|)"),
        MathAutocompleteCandidate("asin", "asin()", "asin(|)"),
        MathAutocompleteCandidate("acos", "acos()", "acos(|)"),
        MathAutocompleteCandidate("atan", "atan()", "atan(|)"),
        MathAutocompleteCandidate("atan2", "atan2(y; x)", "atan2(|; )"),
        MathAutocompleteCandidate("acsc", "acsc()", "acsc(|)"),
        MathAutocompleteCandidate("asec", "asec()", "asec(|)"),
        MathAutocompleteCandidate("acot", "acot()", "acot(|)"),
        MathAutocompleteCandidate("sinh", "sinh()", "sinh(|)"),
        MathAutocompleteCandidate("cosh", "cosh()", "cosh(|)"),
        MathAutocompleteCandidate("tanh", "tanh()", "tanh(|)"),
        MathAutocompleteCandidate("csch", "csch()", "csch(|)"),
        MathAutocompleteCandidate("sech", "sech()", "sech(|)"),
        MathAutocompleteCandidate("coth", "coth()", "coth(|)"),
        MathAutocompleteCandidate("asinh", "asinh()", "asinh(|)"),
        MathAutocompleteCandidate("acosh", "acosh()", "acosh(|)"),
        MathAutocompleteCandidate("atanh", "atanh()", "atanh(|)"),
        MathAutocompleteCandidate("acsch", "acsch()", "acsch(|)"),
        MathAutocompleteCandidate("asech", "asech()", "asech(|)"),
        MathAutocompleteCandidate("acoth", "acoth()", "acoth(|)"),
        MathAutocompleteCandidate("factorial", "factorial()", "factorial(|)"),
        MathAutocompleteCandidate("gamma", "gamma()", "gamma(|)"),
        MathAutocompleteCandidate("sqrt", "sqrt()", "sqrt(|)"),
        MathAutocompleteCandidate("cbrt", "cbrt()", "cbrt(|)"),
        MathAutocompleteCandidate("ln", "ln()", "ln(|)"),
        MathAutocompleteCandidate("log", "log(x; base)", "log(|)"),
        MathAutocompleteCandidate("log2", "log2()", "log2(|)"),
        MathAutocompleteCandidate("exp", "exp()", "exp(|)"),
        MathAutocompleteCandidate("abs", "abs()", "abs(|)"),
        MathAutocompleteCandidate("floor", "floor()", "floor(|)"),
        MathAutocompleteCandidate("ceil", "ceil()", "ceil(|)"),
        MathAutocompleteCandidate("round", "round(x; n)", "round(|)"),
        MathAutocompleteCandidate("sign", "sign()", "sign(|)"),
        MathAutocompleteCandidate("nCr", "nCr(n; k)", "nCr(|; )"),
        MathAutocompleteCandidate("comb", "comb(n; k)", "comb(|; )"),
        MathAutocompleteCandidate("nPr", "nPr(n; k)", "nPr(|; )"),
        MathAutocompleteCandidate("perm", "perm(n; k)", "perm(|; )"),
        MathAutocompleteCandidate("gcd", "gcd(a; b)", "gcd(|; )"),
        MathAutocompleteCandidate("lcm", "lcm(a; b)", "lcm(|; )"),
        MathAutocompleteCandidate("mod", "mod(a; b)", "mod(|; )"),
        MathAutocompleteCandidate("diff", "d/dx()", "d/dx(|)"),
        MathAutocompleteCandidate("nderiv", "d/dx() | x = ", "d/dx(|) | x = "),
        MathAutocompleteCandidate("integrate", "∫(a, b)  dx", "∫(|, )  dx"),
        MathAutocompleteCandidate("sum", "∑(k = a, b) ", "∑(k = |, ) "),
        MathAutocompleteCandidate("prod", "∏(k = a, b) ", "∏(k = |, ) "),
        MathAutocompleteCandidate("solve", "solve( = 0, x)", "solve(| = 0, x)"),
        MathAutocompleteCandidate("lim", "lim(expr, x, a)", "lim(|, x, 0)"),
        MathAutocompleteCandidate("taylor", "taylor(expr, x, n)", "taylor(|, x, 5)"),
        MathAutocompleteCandidate("expand", "expand()", "expand(|)"),
        MathAutocompleteCandidate("simplify", "simplify()", "simplify(|)"),
        MathAutocompleteCandidate("det", "det(A)", "det(|)"),
        MathAutocompleteCandidate("inv", "inv(A)", "inv(|)"),
        MathAutocompleteCandidate("rref", "rref(A)", "rref(|)"),
    )

    val siUnitPrefixes: List<SiUnitPrefix> = listOf(
        SiUnitPrefix("Q", "Q", "quetta", "10³⁰"),
        SiUnitPrefix("R", "R", "ronna", "10²⁷"),
        SiUnitPrefix("Y", "Y", "yotta", "10²⁴"),
        SiUnitPrefix("Z", "Z", "zetta", "10²¹"),
        SiUnitPrefix("E", "E", "exa", "10¹⁸"),
        SiUnitPrefix("P", "P", "peta", "10¹⁵"),
        SiUnitPrefix("T", "T", "tera", "10¹²"),
        SiUnitPrefix("G", "G", "giga", "10⁹"),
        SiUnitPrefix("M", "M", "mega", "10⁶"),
        SiUnitPrefix("k", "k", "kilo", "10³"),
        SiUnitPrefix("h", "h", "hecto", "10²"),
        SiUnitPrefix("da", "da", "deca", "10¹"),
        SiUnitPrefix("d", "d", "deci", "10⁻¹"),
        SiUnitPrefix("c", "c", "centi", "10⁻²"),
        SiUnitPrefix("m", "m", "milli", "10⁻³"),
        SiUnitPrefix("µ", "µ", "micro", "10⁻⁶"),
        SiUnitPrefix("n", "n", "nano", "10⁻⁹"),
        SiUnitPrefix("p", "p", "pico", "10⁻¹²"),
        SiUnitPrefix("f", "f", "femto", "10⁻¹⁵"),
        SiUnitPrefix("a", "a", "atto", "10⁻¹⁸"),
        SiUnitPrefix("z", "z", "zepto", "10⁻²¹"),
        SiUnitPrefix("y", "y", "yocto", "10⁻²⁴"),
        SiUnitPrefix("r", "r", "ronto", "10⁻²⁷"),
        SiUnitPrefix("q", "q", "quecto", "10⁻³⁰"),
    )

    val allCatalogSymbols: List<CatalogSymbolItem> = listOf(
        // 1. Calculus (Rich Multi-Arg Cards with Ready-to-Run Examples)
        CatalogSymbolItem(
            label = "d/dx",
            insertToken = "d/dx(|)",
            category = SymbolCategory.CALCULUS,
            keywords = "derivative differentiate diff symbolic d/dx",
            titleRes = R.string.cat_fn_diff_title,
            descRes = R.string.cat_fn_diff_desc,
            signature = "d/dx(f(x))",
            exampleExpression = "d/dx(x^3 * sin(x))",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "d/dx | x=a",
            insertToken = "d/dx(|) | x = ",
            category = SymbolCategory.CALCULUS,
            keywords = "numerical derivative slope point nderiv",
            titleRes = R.string.cat_fn_nderiv_title,
            descRes = R.string.cat_fn_nderiv_desc,
            signature = "d/dx(f(x)) | x = a",
            exampleExpression = "d/dx(x^3 * sin(x)) | x = 2",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "∫",
            insertToken = "∫(|, )  dx",
            category = SymbolCategory.CALCULUS,
            keywords = "definite integral quadrature area integrate",
            titleRes = R.string.cat_fn_integrate_title,
            descRes = R.string.cat_fn_integrate_desc,
            signature = "∫(a, b) f(x) dx",
            exampleExpression = "∫(0, π) sin(x) dx",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "∫ dx",
            insertToken = "∫ | dx",
            category = SymbolCategory.CALCULUS,
            keywords = "indefinite integral antiderivative primitive symbolic + C",
            titleRes = R.string.cat_fn_indef_integrate_title,
            descRes = R.string.cat_fn_indef_integrate_desc,
            signature = "∫ f(x) dx",
            exampleExpression = "∫ x^2 + sin(x) dx",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "∑",
            insertToken = "∑(k = |, ) ",
            category = SymbolCategory.CALCULUS,
            keywords = "summation sum sigma series",
            titleRes = R.string.cat_fn_sum_title,
            descRes = R.string.cat_fn_sum_desc,
            signature = "∑(k = a, b) f(k)",
            exampleExpression = "∑(k = 1, 10) k^2",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "∏",
            insertToken = "∏(k = |, ) ",
            category = SymbolCategory.CALCULUS,
            keywords = "product prod pi series",
            titleRes = R.string.cat_fn_prod_title,
            descRes = R.string.cat_fn_prod_desc,
            signature = "∏(k = a, b) f(k)",
            exampleExpression = "∏(k = 1, 5) k",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "solve",
            insertToken = "solve(| = 0, x)",
            category = SymbolCategory.CALCULUS,
            keywords = "root finder equation solver brent newton",
            titleRes = R.string.cat_fn_solve_title,
            descRes = R.string.cat_fn_solve_desc,
            signature = "solve(lhs = rhs, x)",
            exampleExpression = "solve(x^2 - 2 = 0, x)",
            isMultiArgCard = true,
        ),

        // 2. Symbolic CAS (Rich Cards + Elementary Pills)
        CatalogSymbolItem(
            label = "expand",
            insertToken = "expand(|)",
            category = SymbolCategory.CAS,
            keywords = "polynomial expand distribute cas",
            titleRes = R.string.cat_fn_expand_title,
            descRes = R.string.cat_fn_expand_desc,
            signature = "expand(expr)",
            exampleExpression = "expand((x + 1)^3)",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "simplify",
            insertToken = "simplify(|)",
            category = SymbolCategory.CAS,
            keywords = "algebraic simplify reduce cas",
            titleRes = R.string.cat_fn_simplify_title,
            descRes = R.string.cat_fn_simplify_desc,
            signature = "simplify(expr)",
            exampleExpression = "simplify(sin(x)^2 + cos(x)^2)",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem("√()", "sqrt(|)", SymbolCategory.CAS, "square root sqrt"),
        CatalogSymbolItem("∛()", "cbrt(|)", SymbolCategory.CAS, "cube root cbrt"),
        CatalogSymbolItem("ln()", "ln(|)", SymbolCategory.CAS, "natural log ln"),
        CatalogSymbolItem("log()", "log(|)", SymbolCategory.CAS, "log10 logarithm"),
        CatalogSymbolItem("log₂()", "log2(|)", SymbolCategory.CAS, "log2 binary logarithm base 2"),
        CatalogSymbolItem("log(x;b)", "log(|; )", SymbolCategory.CAS, "logarithm arbitrary base log"),
        CatalogSymbolItem("exp()", "exp(|)", SymbolCategory.CAS, "exponential e^x"),
        CatalogSymbolItem("abs()", "abs(|)", SymbolCategory.CAS, "absolute value modulus"),
        CatalogSymbolItem("floor()", "floor(|)", SymbolCategory.CAS, "floor round down integer"),
        CatalogSymbolItem("ceil()", "ceil(|)", SymbolCategory.CAS, "ceil ceiling round up integer"),
        CatalogSymbolItem("round()", "round(|)", SymbolCategory.CAS, "round nearest integer decimals"),
        CatalogSymbolItem("sign()", "sign(|)", SymbolCategory.CAS, "sign sgn positive negative"),
        CatalogSymbolItem("nCr()", "nCr(|; )", SymbolCategory.CAS, "combinations ncr comb binomial"),
        CatalogSymbolItem("nPr()", "nPr(|; )", SymbolCategory.CAS, "permutations npr perm arrangements"),
        CatalogSymbolItem("gcd()", "gcd(|; )", SymbolCategory.CAS, "gcd mdc greatest common divisor"),
        CatalogSymbolItem("lcm()", "lcm(|; )", SymbolCategory.CAS, "lcm mmc least common multiple"),
        CatalogSymbolItem("mod()", "mod(|; )", SymbolCategory.CAS, "mod modulo remainder"),
        CatalogSymbolItem("x!", "!", SymbolCategory.CAS, "factorial gamma expanded domain"),
        CatalogSymbolItem("gamma()", "gamma(|)", SymbolCategory.CAS, "gamma factorial special"),
        CatalogSymbolItem("re()", "re(|)", SymbolCategory.CAS, "real part complex"),
        CatalogSymbolItem("im()", "im(|)", SymbolCategory.CAS, "imaginary part complex"),
        CatalogSymbolItem("conj()", "conj(|)", SymbolCategory.CAS, "complex conjugate"),
        CatalogSymbolItem("arg()", "arg(|)", SymbolCategory.CAS, "complex argument phase"),
        CatalogSymbolItem("∠", "∠", SymbolCategory.CAS, "polar angle phasor complex"),

        // 3. Trigonometry (Complete Circular + Reciprocal + Inverse)
        CatalogSymbolItem("sin()", "sin(|)", SymbolCategory.TRIG, "sine sin trig"),
        CatalogSymbolItem("cos()", "cos(|)", SymbolCategory.TRIG, "cosine cos trig"),
        CatalogSymbolItem("tan()", "tan(|)", SymbolCategory.TRIG, "tangent tan trig"),
        CatalogSymbolItem("csc()", "csc(|)", SymbolCategory.TRIG, "cosecant csc reciprocal trig"),
        CatalogSymbolItem("sec()", "sec(|)", SymbolCategory.TRIG, "secant sec reciprocal trig"),
        CatalogSymbolItem("cot()", "cot(|)", SymbolCategory.TRIG, "cotangent cot reciprocal trig"),
        CatalogSymbolItem("asin()", "asin(|)", SymbolCategory.TRIG, "arcsine asin inverse trig"),
        CatalogSymbolItem("acos()", "acos(|)", SymbolCategory.TRIG, "arccosine acos inverse trig"),
        CatalogSymbolItem("atan()", "atan(|)", SymbolCategory.TRIG, "arctangent atan inverse trig"),
        CatalogSymbolItem("acsc()", "acsc(|)", SymbolCategory.TRIG, "arccosecant acsc inverse trig"),
        CatalogSymbolItem("asec()", "asec(|)", SymbolCategory.TRIG, "arcsecant asec inverse trig"),
        CatalogSymbolItem("acot()", "acot(|)", SymbolCategory.TRIG, "arccotangent acot inverse trig"),
        CatalogSymbolItem("atan2()", "atan2(|; )", SymbolCategory.TRIG, "two argument arctangent atan2 quadrant trig"),

        // 4. Hyperbolic (Complete Direct + Reciprocal + Inverse)
        CatalogSymbolItem("sinh()", "sinh(|)", SymbolCategory.HYPERBOLIC, "hyperbolic sine sinh"),
        CatalogSymbolItem("cosh()", "cosh(|)", SymbolCategory.HYPERBOLIC, "hyperbolic cosine cosh"),
        CatalogSymbolItem("tanh()", "tanh(|)", SymbolCategory.HYPERBOLIC, "hyperbolic tangent tanh"),
        CatalogSymbolItem("csch()", "csch(|)", SymbolCategory.HYPERBOLIC, "hyperbolic cosecant csch"),
        CatalogSymbolItem("sech()", "sech(|)", SymbolCategory.HYPERBOLIC, "hyperbolic secant sech"),
        CatalogSymbolItem("coth()", "coth(|)", SymbolCategory.HYPERBOLIC, "hyperbolic cotangent coth"),
        CatalogSymbolItem("asinh()", "asinh(|)", SymbolCategory.HYPERBOLIC, "inverse hyperbolic sine asinh"),
        CatalogSymbolItem("acosh()", "acosh(|)", SymbolCategory.HYPERBOLIC, "inverse hyperbolic cosine acosh"),
        CatalogSymbolItem("atanh()", "atanh(|)", SymbolCategory.HYPERBOLIC, "inverse hyperbolic tangent atanh"),
        CatalogSymbolItem("acsch()", "acsch(|)", SymbolCategory.HYPERBOLIC, "inverse hyperbolic cosecant acsch"),
        CatalogSymbolItem("asech()", "asech(|)", SymbolCategory.HYPERBOLIC, "inverse hyperbolic secant asech"),
        CatalogSymbolItem("acoth()", "acoth(|)", SymbolCategory.HYPERBOLIC, "inverse hyperbolic cotangent acoth"),

        // 5. Linear Algebra (Rich Cards)
        CatalogSymbolItem(
            label = "det",
            insertToken = "det(|)",
            category = SymbolCategory.LINALG,
            keywords = "determinant matrix linalg",
            titleRes = R.string.cat_fn_det_title,
            descRes = R.string.cat_fn_det_desc,
            signature = "det(A)",
            exampleExpression = "det([[1, 2], [3, 4]])",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "inv",
            insertToken = "inv(|)",
            category = SymbolCategory.LINALG,
            keywords = "inverse matrix gauss jordan linalg",
            titleRes = R.string.cat_fn_inv_title,
            descRes = R.string.cat_fn_inv_desc,
            signature = "inv(A)",
            exampleExpression = "inv([[4, 7], [2, 6]])",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "rref",
            insertToken = "rref(|)",
            category = SymbolCategory.LINALG,
            keywords = "reduced row echelon form matrix linalg",
            titleRes = R.string.cat_fn_rref_title,
            descRes = R.string.cat_fn_rref_desc,
            signature = "rref(A)",
            exampleExpression = "rref([[1, 2, 3], [4, 5, 6]])",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "linsolve",
            insertToken = "linsolve(|; )",
            category = SymbolCategory.LINALG,
            keywords = "linear system solver matrix ax=b",
            titleRes = R.string.cat_fn_linsolve_title,
            descRes = R.string.cat_fn_linsolve_desc,
            signature = "linsolve(A; b)",
            exampleExpression = "linsolve([[2, 1], [1, 3]]; [[5], [7]])",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem("transpose()", "transpose(|)", SymbolCategory.LINALG, "transpose matrix"),
        CatalogSymbolItem("trace()", "trace(|)", SymbolCategory.LINALG, "trace diagonal matrix"),
        CatalogSymbolItem("rank()", "rank(|)", SymbolCategory.LINALG, "rank matrix"),
        CatalogSymbolItem("eigenvals()", "eigenvals(|)", SymbolCategory.LINALG, "eigenvalues matrix"),
        CatalogSymbolItem("norm()", "norm(|)", SymbolCategory.LINALG, "frobenius norm matrix"),
        CatalogSymbolItem("cond()", "cond(|)", SymbolCategory.LINALG, "condition number matrix"),

        // 6. Statistics (Rich Cards + Elementary Pills)
        CatalogSymbolItem(
            label = "mean",
            insertToken = "mean([|])",
            category = SymbolCategory.STATISTICS,
            keywords = "average mean statistics",
            titleRes = R.string.cat_fn_mean_title,
            descRes = R.string.cat_fn_mean_desc,
            signature = "mean([x1, x2, ...])",
            exampleExpression = "mean([2, 4, 4, 5, 7, 9])",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "stdev",
            insertToken = "stdev([|])",
            category = SymbolCategory.STATISTICS,
            keywords = "standard deviation stdev statistics",
            titleRes = R.string.cat_fn_stdev_title,
            descRes = R.string.cat_fn_stdev_desc,
            signature = "stdev([x1, x2, ...])",
            exampleExpression = "stdev([2, 4, 4, 5, 7, 9])",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "normal_cdf",
            insertToken = "normal_cdf(|; 0; 1)",
            category = SymbolCategory.STATISTICS,
            keywords = "normal gaussian distribution cdf probability",
            titleRes = R.string.cat_fn_normal_cdf_title,
            descRes = R.string.cat_fn_normal_cdf_desc,
            signature = "normal_cdf(x; μ; σ)",
            exampleExpression = "normal_cdf(1.96; 0; 1)",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem("median()", "median([|])", SymbolCategory.STATISTICS, "median statistics"),
        CatalogSymbolItem("variance()", "variance([|])", SymbolCategory.STATISTICS, "variance statistics"),
        CatalogSymbolItem("binomial_pmf()", "binomial_pmf(|; 10; 0.5)", SymbolCategory.STATISTICS, "binomial probability distribution"),
        CatalogSymbolItem("poisson_pmf()", "poisson_pmf(|; 3)", SymbolCategory.STATISTICS, "poisson probability distribution"),

        // 7. Units (Grouped cleanly: SI prefixable units together by domain, then compound/non-SI by domain)
        CatalogSymbolItem("to", " to ", SymbolCategory.UNITS, "convert unit to"),
        // SI Base & Mechanics (Length, Area, Volume, Time, Frequency, Mass, Force)
        CatalogSymbolItem("m", " m", SymbolCategory.UNITS, "meter km cm mm nm um length distance", acceptsSiPrefix = true),
        CatalogSymbolItem("m²", " m^2", SymbolCategory.UNITS, "square meter cm2 mm2 km2 area", acceptsSiPrefix = true),
        CatalogSymbolItem("m³", " m^3", SymbolCategory.UNITS, "cubic meter cm3 mm3 volume", acceptsSiPrefix = true),
        CatalogSymbolItem("L", " L", SymbolCategory.UNITS, "liter mL uL dL volume", acceptsSiPrefix = true),
        CatalogSymbolItem("s", " s", SymbolCategory.UNITS, "second ms us ns ps fs as time", acceptsSiPrefix = true),
        CatalogSymbolItem("Hz", " Hz", SymbolCategory.UNITS, "hertz kHz MHz GHz THz frequency", acceptsSiPrefix = true),
        CatalogSymbolItem("g", " g", SymbolCategory.UNITS, "gram kg mg ug kilogram milligram mass", acceptsSiPrefix = true),
        CatalogSymbolItem("N", " N", SymbolCategory.UNITS, "newton kN mN force", acceptsSiPrefix = true),
        // SI Energy, Power, Pressure & Substance
        CatalogSymbolItem("J", " J", SymbolCategory.UNITS, "joule kJ MJ energy work heat", acceptsSiPrefix = true),
        CatalogSymbolItem("cal", " cal", SymbolCategory.UNITS, "calorie kcal heat energy", acceptsSiPrefix = true),
        CatalogSymbolItem("Wh", " Wh", SymbolCategory.UNITS, "watt hour kWh MWh energy", acceptsSiPrefix = true),
        CatalogSymbolItem("eV", " eV", SymbolCategory.UNITS, "electronvolt keV MeV GeV energy", acceptsSiPrefix = true),
        CatalogSymbolItem("W", " W", SymbolCategory.UNITS, "watt kW MW GW mW power", acceptsSiPrefix = true),
        CatalogSymbolItem("Pa", " Pa", SymbolCategory.UNITS, "pascal kPa MPa GPa pressure", acceptsSiPrefix = true),
        CatalogSymbolItem("bar", " bar", SymbolCategory.UNITS, "bar mbar pressure", acceptsSiPrefix = true),
        CatalogSymbolItem("mol", " mol", SymbolCategory.UNITS, "mole mmol umol amount substance chemistry", acceptsSiPrefix = true),
        // SI Electromagnetism
        CatalogSymbolItem("C", " C", SymbolCategory.UNITS, "coulomb mC uC nC pC electric charge", acceptsSiPrefix = true),
        CatalogSymbolItem("A", " A", SymbolCategory.UNITS, "ampere mA uA nA electric current", acceptsSiPrefix = true),
        CatalogSymbolItem("V", " V", SymbolCategory.UNITS, "volt mV kV MV voltage potential", acceptsSiPrefix = true),
        CatalogSymbolItem("Ω", " ohm", SymbolCategory.UNITS, "ohm kohm Mohm resistance", acceptsSiPrefix = true),
        CatalogSymbolItem("F", " F", SymbolCategory.UNITS, "farad mF uF nF pF capacitance", acceptsSiPrefix = true),
        CatalogSymbolItem("T", " T", SymbolCategory.UNITS, "tesla mT uT nT magnetic field", acceptsSiPrefix = true),
        CatalogSymbolItem("Wb", " Wb", SymbolCategory.UNITS, "weber mWb magnetic flux", acceptsSiPrefix = true),
        CatalogSymbolItem("H", " H", SymbolCategory.UNITS, "henry mH uH nH inductance coil", acceptsSiPrefix = true),
        // SI Digital Storage & Data Rate
        CatalogSymbolItem("B", " B", SymbolCategory.UNITS, "byte kB MB GB TB PB storage", acceptsSiPrefix = true),
        CatalogSymbolItem("b", " b", SymbolCategory.UNITS, "bit kb Mb Gb storage", acceptsSiPrefix = true),
        CatalogSymbolItem("bps", " bps", SymbolCategory.UNITS, "bits per second kbps Mbps Gbps data rate", acceptsSiPrefix = true),
        // Non-SI Length, Time & Angle
        CatalogSymbolItem("ft", " ft", SymbolCategory.UNITS, "foot feet length"),
        CatalogSymbolItem("inch", " inch", SymbolCategory.UNITS, "inch length"),
        CatalogSymbolItem("mi", " mi", SymbolCategory.UNITS, "mile distance length"),
        CatalogSymbolItem("min", " min", SymbolCategory.UNITS, "minute time"),
        CatalogSymbolItem("h", " h", SymbolCategory.UNITS, "hour time"),
        CatalogSymbolItem("deg", " deg", SymbolCategory.UNITS, "degree angle"),
        CatalogSymbolItem("rad", " rad", SymbolCategory.UNITS, "radian angle"),
        CatalogSymbolItem("rpm", " rpm", SymbolCategory.UNITS, "revolutions per minute frequency"),
        // Kinematics & Flow
        CatalogSymbolItem("m/s", " m/s", SymbolCategory.UNITS, "meters per second speed velocity"),
        CatalogSymbolItem("km/h", " km/h", SymbolCategory.UNITS, "kilometers per hour speed"),
        CatalogSymbolItem("mph", " mph", SymbolCategory.UNITS, "miles per hour speed"),
        CatalogSymbolItem("m/s²", " m/s^2", SymbolCategory.UNITS, "meters per second squared acceleration"),
        CatalogSymbolItem("rad/s", " rad/s", SymbolCategory.UNITS, "radians per second angular velocity"),
        CatalogSymbolItem("m³/s", " m^3/s", SymbolCategory.UNITS, "cubic meter per second flow rate"),
        CatalogSymbolItem("L/s", " L/s", SymbolCategory.UNITS, "liter per second flow rate"),
        // Mass, Density, Force & Mechanics (Compound / Non-SI)
        CatalogSymbolItem("t", " t", SymbolCategory.UNITS, "metric tonne ton mass"),
        CatalogSymbolItem("lb", " lb", SymbolCategory.UNITS, "pound mass"),
        CatalogSymbolItem("kg/m³", " kg/m^3", SymbolCategory.UNITS, "kilogram per cubic meter density"),
        CatalogSymbolItem("g/cm³", " g/cm^3", SymbolCategory.UNITS, "gram per cubic centimeter density"),
        CatalogSymbolItem("lbf", " lbf", SymbolCategory.UNITS, "pound force"),
        CatalogSymbolItem("kgf", " kgf", SymbolCategory.UNITS, "kilogram force"),
        CatalogSymbolItem("N/m", " N/m", SymbolCategory.UNITS, "newton per meter spring constant"),
        CatalogSymbolItem("N·m", " N*m", SymbolCategory.UNITS, "newton meter torque"),
        CatalogSymbolItem("N·s", " N*s", SymbolCategory.UNITS, "newton second impulse"),
        CatalogSymbolItem("kg·m/s", " kg*m/s", SymbolCategory.UNITS, "kilogram meter per second momentum"),
        // Temperature, Pressure, Power & Molar
        CatalogSymbolItem("°C", " °C", SymbolCategory.UNITS, "celsius temperature"),
        CatalogSymbolItem("°F", " °F", SymbolCategory.UNITS, "fahrenheit temperature"),
        CatalogSymbolItem("K", " K", SymbolCategory.UNITS, "kelvin temperature"),
        CatalogSymbolItem("atm", " atm", SymbolCategory.UNITS, "atmosphere pressure"),
        CatalogSymbolItem("psi", " psi", SymbolCategory.UNITS, "pounds per square inch pressure"),
        CatalogSymbolItem("mmHg", " mmHg", SymbolCategory.UNITS, "millimeters mercury torr pressure"),
        CatalogSymbolItem("hp", " hp", SymbolCategory.UNITS, "horsepower power"),
        CatalogSymbolItem("W/m²", " W/m^2", SymbolCategory.UNITS, "watt per square meter intensity irradiance"),
        CatalogSymbolItem("J/mol", " J/mol", SymbolCategory.UNITS, "joule per mole activation energy"),
        // Binary Storage
        CatalogSymbolItem("GiB", " GiB", SymbolCategory.UNITS, "gibibyte binary storage"),

        // 8. Constants (48dp Elementary Pills — Mathematical + Complete Physics Constants)
        CatalogSymbolItem("π", "π", SymbolCategory.CONSTANTS, "pi circle constant"),
        CatalogSymbolItem("e", "e", SymbolCategory.CONSTANTS, "euler number constant"),
        CatalogSymbolItem("i", "i", SymbolCategory.CONSTANTS, "imaginary unit complex"),
        CatalogSymbolItem("τ", "τ", SymbolCategory.CONSTANTS, "tau 2pi constant"),
        CatalogSymbolItem("φ", "φ", SymbolCategory.CONSTANTS, "phi golden ratio"),
        CatalogSymbolItem("g₀", "g_0", SymbolCategory.CONSTANTS, "standard gravity acceleration 9.80665"),
        CatalogSymbolItem("c", "c", SymbolCategory.CONSTANTS, "speed of light"),
        CatalogSymbolItem("G", "G", SymbolCategory.CONSTANTS, "gravitational constant newton"),
        CatalogSymbolItem("k₀", "k_0", SymbolCategory.CONSTANTS, "coulomb electrostatic constant"),
        CatalogSymbolItem("R", "R_gas", SymbolCategory.CONSTANTS, "universal molar gas constant clapeyron"),
        CatalogSymbolItem("qₑ", "q_e", SymbolCategory.CONSTANTS, "elementary electron charge"),
        CatalogSymbolItem("h", "h", SymbolCategory.CONSTANTS, "planck constant"),
        CatalogSymbolItem("ħ", "hbar", SymbolCategory.CONSTANTS, "reduced planck constant hbar"),
        CatalogSymbolItem("k_B", "k_B", SymbolCategory.CONSTANTS, "boltzmann constant"),
        CatalogSymbolItem("N_A", "N_A", SymbolCategory.CONSTANTS, "avogadro constant"),
        CatalogSymbolItem("ε₀", "eps_0", SymbolCategory.CONSTANTS, "vacuum permittivity epsilon"),
        CatalogSymbolItem("μ₀", "mu_0", SymbolCategory.CONSTANTS, "vacuum permeability mu"),
        CatalogSymbolItem("σ", "sigma_sb", SymbolCategory.CONSTANTS, "stefan boltzmann radiation constant"),
        CatalogSymbolItem("I₀", "I_0", SymbolCategory.CONSTANTS, "hearing threshold sound intensity 1e-12"),

        // 9. Logic & Relations (Elementary Pills + Multi-Argument Cards)
        CatalogSymbolItem("≠", "≠", SymbolCategory.LOGIC, "not equal inequality relation"),
        CatalogSymbolItem("<", "<", SymbolCategory.LOGIC, "less than inequality relation"),
        CatalogSymbolItem("≤", "≤", SymbolCategory.LOGIC, "less than or equal inequality"),
        CatalogSymbolItem(">", ">", SymbolCategory.LOGIC, "greater than inequality relation"),
        CatalogSymbolItem("≥", "≥", SymbolCategory.LOGIC, "greater than or equal inequality"),
        CatalogSymbolItem("==", " == ", SymbolCategory.LOGIC, "equality check compare"),
        CatalogSymbolItem("and", " and ", SymbolCategory.LOGIC, "logical conjunction and"),
        CatalogSymbolItem("or", " or ", SymbolCategory.LOGIC, "logical disjunction or"),
        CatalogSymbolItem("xor", " xor ", SymbolCategory.LOGIC, "exclusive or xor"),
        CatalogSymbolItem("not", "not ", SymbolCategory.LOGIC, "logical negation not"),
        CatalogSymbolItem("%", "%", SymbolCategory.LOGIC, "percent percentage"),
        CatalogSymbolItem("‰", "‰", SymbolCategory.LOGIC, "per mille permille"),
        CatalogSymbolItem(
            label = "if",
            insertToken = "if(|; ; )",
            category = SymbolCategory.LOGIC,
            keywords = "if conditional piecewise branch logic",
            titleRes = R.string.cat_fn_if_title,
            descRes = R.string.cat_fn_if_desc,
            signature = "if(cond; a; b)",
            exampleExpression = "if(2 < 3; 10; 20)",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "a < b ≤ c",
            insertToken = "0 <= | < 1",
            category = SymbolCategory.LOGIC,
            keywords = "chained inequality range bounds units",
            titleRes = R.string.cat_fn_chained_ineq_title,
            descRes = R.string.cat_fn_chained_ineq_desc,
            signature = "a < b <= c",
            exampleExpression = "0 <= 50 cm < 1 m",
            isMultiArgCard = true,
        ),
        CatalogSymbolItem(
            label = "lhs == rhs",
            insertToken = "| == ",
            category = SymbolCategory.LOGIC,
            keywords = "symbolic identity verify trig cas equality",
            titleRes = R.string.cat_fn_identity_title,
            descRes = R.string.cat_fn_identity_desc,
            signature = "lhs == rhs",
            exampleExpression = "sin(x)^2 + cos(x)^2 == 1",
            isMultiArgCard = true,
        ),
    )

    /**
     * Detects empty cursor slots in clean natural templates (e.g. `∫(, )  dx`, `∑(k = , ) `,
     * `d/dx()`, `solve( = 0, x)`) as well as legacy `[expr]`/`[var]` placeholders if present.
     */
    fun findEmptySlotPositions(expression: String): List<Int> {
        val positions = mutableListOf<Int>()
        val n = expression.length
        var i = 0
        while (i < n) {
            val ch = expression[i]
            // Empty parens: `()`
            if (ch == '(' && i + 1 < n && expression[i + 1] == ')') {
                positions.add(i + 1)
            }
            // Empty first bound: `(,` or `(;`
            if (ch == '(' && i + 1 < n && (expression[i + 1] == ',' || expression[i + 1] == ';')) {
                positions.add(i + 1)
            }
            // Empty LHS in solve: `solve( =`
            if (ch == '(' && expression.startsWith(" =", i + 1)) {
                positions.add(i + 1)
            }
            // Empty start bound in series: `= ,` or `= ;`
            if (ch == '=' && i + 2 < n && expression[i + 1] == ' ' &&
                (expression[i + 2] == ',' || expression[i + 2] == ';')
            ) {
                positions.add(i + 2)
            }
            // Empty upper bound: `, )` or `; )` or `,)`
            if ((ch == ',' || ch == ';')) {
                var j = i + 1
                while (j < n && expression[j] == ' ') j++
                if (j < n && expression[j] == ')') {
                    positions.add(j)
                }
            }
            // Empty integrand before differential: `)  dx`
            if (ch == ')' && i + 3 < n && expression[i + 1] == ' ' && expression[i + 2] == ' ' &&
                expression[i + 3] == 'd'
            ) {
                positions.add(i + 2)
            }
            i++
        }
        // Empty trailing body for series (`∑(k = 1, 10) `) or point deriv (`d/dx(x^2) | x = `)
        if ((expression.startsWith("∑(") || expression.startsWith("∏(")) && expression.endsWith(") ")) {
            positions.add(n)
        }
        if (expression.contains("|") && expression.endsWith("= ")) {
            positions.add(n)
        }
        return positions.distinct().sorted()
    }

    fun findArgumentSlots(expression: String): List<ArgumentSlotSpan> {
        val legacy = mutableListOf<ArgumentSlotSpan>()
        var searchFrom = 0
        while (searchFrom < expression.length) {
            var earliestMatch: ArgumentSlotSpan? = null
            for (token in argumentSlotTokens) {
                val idx = expression.indexOf(token, startIndex = searchFrom)
                if (idx >= 0 && (earliestMatch == null || idx < earliestMatch.startIndex)) {
                    earliestMatch = ArgumentSlotSpan(
                        token = token,
                        startIndex = idx,
                        endExclusive = idx + token.length,
                    )
                }
            }
            if (earliestMatch == null) break
            legacy.add(earliestMatch)
            searchFrom = earliestMatch.endExclusive
        }
        if (legacy.isNotEmpty()) return legacy

        return findEmptySlotPositions(expression).map { pos ->
            ArgumentSlotSpan(token = "", startIndex = pos, endExclusive = pos)
        }
    }

    fun findNextArgumentSlot(
        expression: String,
        currentSelection: IntRange?,
        cursorPosition: Int,
    ): ArgumentSlotSpan? {
        val slots = findArgumentSlots(expression)
        if (slots.isEmpty()) return null
        val pivot = currentSelection?.let { it.last + 1 } ?: cursorPosition
        return slots.firstOrNull { it.startIndex > pivot }
            ?: slots.firstOrNull { it.startIndex != cursorPosition }
            ?: slots.first()
    }

    fun extractAutocompletePrefix(expression: String, cursorPosition: Int): Pair<String, IntRange>? {
        val clamped = cursorPosition.coerceIn(0, expression.length)
        var start = clamped
        while (start > 0 && expression[start - 1].isLetter()) {
            start--
        }
        if (start == clamped) return null
        val prefix = expression.substring(start, clamped)
        return if (prefix.length >= 2) prefix to (start until clamped) else null
    }

    fun matchingAutocomplete(
        expression: String,
        cursorPosition: Int,
        maxResults: Int = 5,
    ): List<MathAutocompleteCandidate> {
        val (prefix, _) = extractAutocompletePrefix(expression, cursorPosition) ?: return emptyList()
        val lowered = prefix.lowercase()
        return autocompleteCandidates
            .filter { it.triggerName.startsWith(lowered) && it.triggerName != lowered }
            .take(maxResults)
    }
}
