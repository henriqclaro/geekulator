package com.geekulator.app.ui.features.calculator

import androidx.annotation.StringRes
import com.geekulator.app.R

enum class UnitCategory {
    LENGTH,
    MASS,
    TIME,
    TEMPERATURE,
    ENERGY,
    POWER,
    PRESSURE,
    DATA,
    ANGLE,
}

enum class StatisticalMetric {
    MEAN,
    MEDIAN,
    STD_DEV,
    VARIANCE,
    REGRESSION,
}

/**
 * Maps unit categories and statistical diagnostics to localized Android string resources
 * while keeping mathematical syntax tokens (`sin`, `cos`, `det`, `integrate`, `to`, etc.)
 * strictly language-invariant.
 */
class UnitLabelMapper {
    @StringRes
    fun mapUnitCategory(category: UnitCategory): Int = when (category) {
        UnitCategory.LENGTH -> R.string.unit_category_length
        UnitCategory.MASS -> R.string.unit_category_mass
        UnitCategory.TIME -> R.string.unit_category_time
        UnitCategory.TEMPERATURE -> R.string.unit_category_temperature
        UnitCategory.ENERGY -> R.string.unit_category_energy
        UnitCategory.POWER -> R.string.unit_category_power
        UnitCategory.PRESSURE -> R.string.unit_category_pressure
        UnitCategory.DATA -> R.string.unit_category_data
        UnitCategory.ANGLE -> R.string.unit_category_angle
    }

    @StringRes
    fun mapStatisticalMetric(metric: StatisticalMetric): Int = when (metric) {
        StatisticalMetric.MEAN -> R.string.stat_metric_mean
        StatisticalMetric.MEDIAN -> R.string.stat_metric_median
        StatisticalMetric.STD_DEV -> R.string.stat_metric_std_dev
        StatisticalMetric.VARIANCE -> R.string.stat_metric_variance
        StatisticalMetric.REGRESSION -> R.string.stat_metric_regression
    }
}
