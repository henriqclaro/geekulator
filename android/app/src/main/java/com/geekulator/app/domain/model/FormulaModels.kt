package com.geekulator.app.domain.model

import androidx.annotation.StringRes
import com.geekulator.app.R

enum class FormulaDomainFilter {
    ALL,
    PHYSICS,
    MATHEMATICS,
}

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

data class FormulaSummary(
    val id: String,
    val category: FormulaCategory,
    val canonicalPretty: String,
    val variables: List<FormulaVarSpec>,
)

data class IsolatedFormula(
    val ok: Boolean,
    val formulaId: String = "",
    val targetVar: String = "",
    val targetDisplaySymbol: String = "",
    val targetUnit: String? = null,
    val isolatedPlain: String = "",
    val isolatedPretty: String = "",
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
