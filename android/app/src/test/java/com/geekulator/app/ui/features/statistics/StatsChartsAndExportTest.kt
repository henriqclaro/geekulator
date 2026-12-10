package com.geekulator.app.ui.features.statistics

import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsChartsAndExportTest {

    @Test
    fun computeHistogramBins_preservesTotalCountAndHandlesConstantData() {
        val data = listOf(1.0, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 10.0)
        val bins = computeHistogramBins(data)
        assertTrue(bins.size in 4..8)
        assertEquals(data.size, bins.sumOf { it.count })
        assertEquals(1.0, bins.first().start, 1e-9)
        assertEquals(10.0, bins.last().end, 1e-9)

        val constantBins = computeHistogramBins(listOf(5.0, 5.0, 5.0))
        assertEquals(1, constantBins.size)
        assertEquals(3, constantBins.first().count)
    }

    @Test
    fun buildStatsCsv_includesDatasetSummaryAndRegression() {
        val rows = listOf("1" to "2,5", "2" to "4,5")
        val statsY = DescriptiveStats(
            count = 2,
            sum = 7.0,
            mean = 3.5,
            median = 3.5,
            mode = null,
            min = 2.5,
            max = 4.5,
            variance = 2.0,
            stdev = 1.414213,
            popStdev = 1.0,
            q1 = 2.5,
            q2 = 3.5,
            q3 = 4.5,
            iqr = 2.0,
        )
        val reg = RegressionResult(
            ok = true,
            coefficients = listOf(2.5, 1.0),
            rSquared = 0.9999,
            equation = "y = 2.5000·x^(1.0000)",
        )
        val csv = buildStatsCsv(
            rows = rows,
            statsX = null,
            statsY = statsY,
            regressionKind = RegressionKind.POWER,
            regressionResult = reg,
        )
        assertTrue(csv.contains("x,y"))
        assertTrue(csv.contains("1,2.5"))
        assertTrue(csv.contains("2,4.5"))
        assertTrue(csv.contains("# Summary"))
        assertTrue(csv.contains("# Regression"))
        assertTrue(csv.contains("POWER"))
        assertTrue(csv.contains("y = 2.5000·x^(1.0000)"))
    }
}
