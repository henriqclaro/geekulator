package com.geekulator.app.domain.model

import androidx.annotation.StringRes
import com.geekulator.app.R

enum class FormulaDomainFilter {
    ALL,
    PHYSICS,
    MATHEMATICS,
}

enum class CustomFormulaDiscipline {
    NONE,
    PHYSICS,
    MATHEMATICS,
}

data class CustomFormulaRecord(
    val id: String,
    val name: String,
    val expression: String,
    val discipline: CustomFormulaDiscipline = CustomFormulaDiscipline.NONE,
    val category: FormulaCategory? = null,
    val varLabels: Map<String, String> = emptyMap(),
    val varUnits: Map<String, String> = emptyMap(),
    val updatedAtMs: Long = 0L,
)

data class CustomFormulaVarInfo(
    val symbol: String,
    val solvable: Boolean,
    val resolvedUnit: String? = null,
    val unitInferred: Boolean = false,
    val unitChoices: List<String> = emptyList(),
)

data class CustomFormulaAnalysis(
    val ok: Boolean,
    val lhs: String = "",
    val rhs: String = "",
    val canonicalPretty: String = "",
    val canonicalAscii: String = "",
    val canonicalLatex: String = "",
    val canonicalVisual: MathVisualTree = MathVisualTree(),
    val hasStandardForm: Boolean = false,
    val variables: List<CustomFormulaVarInfo> = emptyList(),
    val error: CalcError? = null,
)

enum class FormulaCategory(@StringRes val titleRes: Int, val isPhysics: Boolean) {
    KINEMATICS(R.string.formula_cat_kinematics, true),
    DYNAMICS(R.string.formula_cat_dynamics, true),
    WORK_ENERGY_POWER(R.string.formula_cat_work_energy_power, true),
    MOMENTUM_IMPULSE(R.string.formula_cat_momentum_impulse, true),
    CIRCULAR_GRAVITATION(R.string.formula_cat_circular_gravitation, true),
    STATICS_HYDROSTATICS(R.string.formula_cat_statics_hydrostatics, true),
    THERMAL_CALORIMETRY(R.string.formula_cat_thermal_calorimetry, true),
    THERMODYNAMICS_GASES(R.string.formula_cat_thermodynamics_gases, true),
    WAVES_OPTICS(R.string.formula_cat_waves_optics, true),
    ELECTROMAGNETISM(R.string.formula_cat_electromagnetism, true),
    GEOMETRY(R.string.formula_cat_geometry, false),
    ALGEBRA(R.string.formula_cat_algebra, false),
    TRIGONOMETRY(R.string.formula_cat_trigonometry, false),
    STATISTICS_PROBABILITY(R.string.formula_cat_statistics_probability, false),
    COMBINATORICS(R.string.formula_cat_combinatorics, false),
}

data class FormulaVarSpec(
    val symbol: String,
    val displaySymbol: String,
    val labelKey: String,
    val defaultUnit: String? = null,
    val unitChoices: List<String> = emptyList(),
    val defaultValue: String? = null,
    val solvable: Boolean = true,
)

sealed interface MathVisualNode {
    data class Text(val value: String) : MathVisualNode

    data class Identifier(val base: String, val subscript: String? = null) : MathVisualNode

    data class Row(val children: List<Int>) : MathVisualNode

    data class Fraction(val numerator: Int, val denominator: Int) : MathVisualNode

    data class Power(val base: Int, val exponent: Int) : MathVisualNode

    data class Sqrt(val radicand: Int, val index: Int? = null) : MathVisualNode

    data class Paren(val inner: Int, val left: String, val right: String) : MathVisualNode

    data class FunctionCall(val name: String, val arg: Int) : MathVisualNode
}

data class MathVisualTree(
    val nodes: List<MathVisualNode> = emptyList(),
    val root: Int = 0,
) {
    val isNotEmpty: Boolean get() = nodes.isNotEmpty() && root in nodes.indices
}

data class FormulaSummary(
    val id: String,
    val category: FormulaCategory?,
    val canonicalPretty: String,
    val canonicalAscii: String = "",
    val canonicalLatex: String = "",
    val canonicalVisual: MathVisualTree = MathVisualTree(),
    val hasStandardForm: Boolean = false,
    val variables: List<FormulaVarSpec>,
    val customTitle: String? = null,
    val isCustom: Boolean = false,
    val customExpression: String? = null,
    val customDiscipline: CustomFormulaDiscipline? = null,
    val customVarLabels: Map<String, String> = emptyMap(),
    val customVarUnits: Map<String, String> = emptyMap(),
) {
    val isPhysics: Boolean
        get() = category?.isPhysics ?: (customDiscipline == CustomFormulaDiscipline.PHYSICS)

    val isMathematics: Boolean
        get() = category?.let { !it.isPhysics } ?: (customDiscipline == CustomFormulaDiscipline.MATHEMATICS)
}

data class IsolatedFormula(
    val ok: Boolean,
    val formulaId: String = "",
    val targetVar: String = "",
    val targetDisplaySymbol: String = "",
    val targetUnit: String? = null,
    val isolatedPlain: String = "",
    val isolatedPretty: String = "",
    val isolatedAscii: String = "",
    val isolatedLatex: String = "",
    val isolatedVisual: MathVisualTree = MathVisualTree(),
    val secondaryPlain: String? = null,
    val secondaryPretty: String? = null,
    val error: CalcError? = null,
)

data class FormulaVarInput(
    val symbol: String,
    val valueExpr: String,
    val unitId: String? = null,
)

data class FormulaEvalResult(
    val ok: Boolean,
    val value: CalcValue? = null,
    val targetUnit: String? = null,
    val isolatedPretty: String = "",
    val isolatedPlain: String = "",
    val secondaryValue: CalcValue? = null,
    val error: CalcError? = null,
)
