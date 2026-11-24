package com.geekulator.app.domain.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.geekulator.app.R
import com.geekulator.app.ui.components.GeekulatorIcons

/**
 * Plugin contract for top-level calculator workspaces displayed in the bottom `FloatingToolbar`.
 *
 * Future specialized workspaces (e.g., Programmer Mode for bitwise/radix/IEEE-754 and
 * Financial Mode for TVM/NPV/IRR/amortization) implement this interface and register via
 * [com.geekulator.app.di.AppContainer.registeredFeatures] without modifying the toolbar shell.
 */
interface CalculatorFeaturePlugin {
    val id: String
    val feature: CalculatorFeature

    @get:StringRes
    val labelResId: Int

    val icon: ImageVector
}

data class StandardFeaturePlugin(
    override val id: String,
    override val feature: CalculatorFeature,
    @StringRes override val labelResId: Int,
    override val icon: ImageVector,
) : CalculatorFeaturePlugin

object DefaultFeatureRegistry {
    fun builtInFeatures(): List<CalculatorFeaturePlugin> = listOf(
        StandardFeaturePlugin(
            id = "expression",
            feature = CalculatorFeature.EXPRESSION,
            labelResId = R.string.nav_expression,
            icon = GeekulatorIcons.Expression,
        ),
        StandardFeaturePlugin(
            id = "converter",
            feature = CalculatorFeature.CONVERTER,
            labelResId = R.string.nav_converter,
            icon = GeekulatorIcons.Converter,
        ),
        StandardFeaturePlugin(
            id = "graphing",
            feature = CalculatorFeature.GRAPHING,
            labelResId = R.string.nav_graphing,
            icon = GeekulatorIcons.Graphing,
        ),
        StandardFeaturePlugin(
            id = "matrix",
            feature = CalculatorFeature.MATRIX,
            labelResId = R.string.nav_matrix,
            icon = GeekulatorIcons.Matrix,
        ),
        StandardFeaturePlugin(
            id = "statistics",
            feature = CalculatorFeature.STATISTICS,
            labelResId = R.string.nav_statistics,
            icon = GeekulatorIcons.Statistics,
        ),
        StandardFeaturePlugin(
            id = "formulas",
            feature = CalculatorFeature.FORMULAS,
            labelResId = R.string.nav_formulas,
            icon = GeekulatorIcons.Formulas,
        ),
    )
}
