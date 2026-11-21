package com.geekulator.app.ui.features.calculator

import com.geekulator.app.R
import com.geekulator.app.domain.model.NumberFormatStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationAndNumberFormatTest {

    @Test
    fun displayNumberFormatterHandlesDotAndCommaDecimalStyles() {
        assertEquals(
            "1,234.56",
            DisplayNumberFormatter.formatForDisplay("1234.56", NumberFormatStyle.DOT_DECIMAL),
        )
        assertEquals(
            "1.234,56",
            DisplayNumberFormatter.formatForDisplay("1234.56", NumberFormatStyle.COMMA_DECIMAL),
        )
        assertEquals(
            "1,000,000",
            DisplayNumberFormatter.formatForDisplay("1000000", NumberFormatStyle.DOT_DECIMAL),
        )
        assertEquals(
            "1.000.000",
            DisplayNumberFormatter.formatForDisplay("1000000", NumberFormatStyle.COMMA_DECIMAL),
        )
    }

    @Test
    fun displayNumberFormatterPreservesScientificComplexPolarAndDefinitions() {
        assertEquals(
            "1,2345e7",
            DisplayNumberFormatter.formatForDisplay("1.2345e7", NumberFormatStyle.COMMA_DECIMAL),
        )
        assertEquals(
            "1.234,5 + 6.789,2i",
            DisplayNumberFormatter.formatForDisplay(
                "1234.5 + 6789.2i",
                NumberFormatStyle.COMMA_DECIMAL,
            ),
        )
        assertEquals(
            "2^3 × 3^2 × 5",
            DisplayNumberFormatter.formatForDisplay(
                "2^3 × 3^2 × 5",
                NumberFormatStyle.COMMA_DECIMAL,
            ),
        )
        assertEquals(
            "f(x; y) = x^2 + 2*y",
            DisplayNumberFormatter.formatForDisplay(
                "f(x; y) = x^2 + 2*y",
                NumberFormatStyle.COMMA_DECIMAL,
            ),
        )
    }

    @Test
    fun unitLabelMapperMapsAllCategoriesAndMetrics() {
        val mapper = UnitLabelMapper()
        val mappedCategories = UnitCategory.entries.map { mapper.mapUnitCategory(it) }.toSet()
        assertEquals(UnitCategory.entries.size, mappedCategories.size)
        assertEquals(R.string.unit_category_length, mapper.mapUnitCategory(UnitCategory.LENGTH))
        assertEquals(
            R.string.unit_category_temperature,
            mapper.mapUnitCategory(UnitCategory.TEMPERATURE),
        )

        val mappedMetrics = StatisticalMetric.entries.map { mapper.mapStatisticalMetric(it) }.toSet()
        assertEquals(StatisticalMetric.entries.size, mappedMetrics.size)
        assertTrue(mappedMetrics.contains(R.string.stat_metric_std_dev))
    }
}
