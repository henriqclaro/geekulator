package com.geekulator.app.domain.model

import androidx.annotation.StringRes
import com.geekulator.app.R

enum class UnitCategory(
    @StringRes val titleRes: Int,
    val defaultFromUnitId: String,
    val defaultToUnitId: String,
) {
    DIGITAL_STORAGE(R.string.unit_cat_digital_storage, "GiB", "GB"),
    DATA_TRANSFER_RATE(R.string.unit_cat_data_rate, "Mbps", "MB_s"),
    LENGTH(R.string.unit_cat_length, "m", "ft"),
    MASS(R.string.unit_cat_mass, "kg", "lb"),
    TIME(R.string.unit_cat_time, "h", "min"),
    FREQUENCY(R.string.unit_cat_frequency, "MHz", "GHz"),
    AREA(R.string.unit_cat_area, "m2", "ft2"),
    VOLUME(R.string.unit_cat_volume, "L", "gal_us"),
    SPEED(R.string.unit_cat_speed, "km_h", "mph"),
    TEMPERATURE(R.string.unit_cat_temperature, "C", "F"),
    PRESSURE(R.string.unit_cat_pressure, "atm", "psi"),
    ENERGY(R.string.unit_cat_energy, "kWh", "MJ"),
    POWER(R.string.unit_cat_power, "kW", "hp"),
    FORCE(R.string.unit_cat_force, "N", "lbf"),
    ANGLE(R.string.unit_cat_angle, "deg", "rad"),
    FUEL_ECONOMY(R.string.unit_cat_fuel_economy, "km_L", "L_100km"),
}

data class ConvertedUnitItem(
    val unitId: String,
    val symbol: String,
    val exprToken: String,
    val formattedValue: String,
)

data class ConversionBatchResult(
    val ok: Boolean,
    val items: List<ConvertedUnitItem> = emptyList(),
    val error: CalcError? = null,
)

data class ConverterPreferences(
    val category: UnitCategory = UnitCategory.DIGITAL_STORAGE,
    val fromUnitId: String = UnitCategory.DIGITAL_STORAGE.defaultFromUnitId,
    val toUnitId: String = UnitCategory.DIGITAL_STORAGE.defaultToUnitId,
)
