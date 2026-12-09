package com.geekulator.app.ui.features.calculator

import com.geekulator.app.data.local.prefs.InMemoryConverterPreferencesRepository
import com.geekulator.app.data.repository.SessionBackupCodec
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.DisplayPrecisionConfig
import com.geekulator.app.domain.model.FavoriteConversionPair
import com.geekulator.app.domain.model.HistoryRecord
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UnitCategory
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.components.computeMissingClosingParens
import com.geekulator.app.ui.features.graphing.normalizeGraphExprForRust
import com.geekulator.app.ui.features.graphing.parseGraphPointSyntax
import com.geekulator.app.ui.features.statistics.extractPlottableRegressionExpr
import com.geekulator.app.ui.theme.AppIconAlias
import com.geekulator.app.ui.theme.AppIconManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturePackPolishTest {

    @Test
    fun computeMissingClosingParens_handlesBalancedNestedAndUnmatched() {
        assertEquals(0, computeMissingClosingParens(""))
        assertEquals(0, computeMissingClosingParens("sin(pi/2)"))
        assertEquals(1, computeMissingClosingParens("sin(pi/2"))
        assertEquals(2, computeMissingClosingParens("sin(cos(x"))
        assertEquals(1, computeMissingClosingParens(")) + sin(x"))
        assertEquals(0, computeMissingClosingParens("(1+2)*(3+4)"))
    }

    @Test
    fun extractPlottableRegressionExpr_normalizesEquations() {
        assertEquals("1.98*x + 0.04", extractPlottableRegressionExpr("y = 1.98*x + 0.04"))
        assertEquals("2.5*x^2 - 1.2*x + 3", extractPlottableRegressionExpr("y = 2.5·x^2 − 1.2×x + 3"))
        assertEquals("exp(0.5*x)", extractPlottableRegressionExpr("exp(0.5*x)"))
    }

    @Test
    fun favoriteConversionPair_roundTripsAndPersistsInRepository() = runBlocking {
        val pair = FavoriteConversionPair(UnitCategory.TEMPERATURE, "C", "F")
        assertEquals(pair, FavoriteConversionPair.decode(pair.encode()))
        assertNull(FavoriteConversionPair.decode("INVALID|C|F"))
        assertNull(FavoriteConversionPair.decode("TEMPERATURE||F"))

        val repo = InMemoryConverterPreferencesRepository()
        val pair2 = FavoriteConversionPair(UnitCategory.LENGTH, "m", "ft")
        repo.saveFavoritePairs(listOf(pair, pair2))
        val saved = repo.getSavedPreferences()
        assertEquals(listOf(pair, pair2), saved.favoritePairs)
    }

    @Test
    fun sessionBackupCodec_roundTripsThemePreferencesAndBackwardsCompat() {
        val customTheme = UserThemePreferences(
            paletteMode = ThemePaletteMode.FOREST_SAGE,
            appearanceMode = ThemeAppearanceMode.DARK,
            amoledBlack = true,
            cornerRoundness = 0.80f,
            fontFamily = AppFontFamily.CUSTOM,
            numberFormatStyle = NumberFormatStyle.COMMA_DECIMAL,
            displayPrecision = DisplayPrecisionConfig(isAuto = false, digits = 8),
            disabledTabs = setOf(CalculatorFeature.MATRIX),
        )
        val history = listOf(
            HistoryRecord(expression = "2+2", resultDisplay = "4", timestampMs = 1234L, isPinned = true),
        )

        val encodedV2 = SessionBackupCodec.encode(
            sessionJson = """{"angle_mode":"Rad"}""",
            history = history,
            themePreferences = customTheme,
        )
        assertTrue(encodedV2.contains("\"formatVersion\": 2"))
        val decodedV2 = SessionBackupCodec.decode(encodedV2)
        assertNotNull(decodedV2)
        val restoredTheme = decodedV2!!.themePreferences
        assertNotNull(restoredTheme)
        assertEquals(ThemePaletteMode.FOREST_SAGE, restoredTheme!!.paletteMode)
        assertEquals(ThemeAppearanceMode.DARK, restoredTheme.appearanceMode)
        assertEquals(true, restoredTheme.amoledBlack)
        assertEquals(0.80f, restoredTheme.cornerRoundness, 0.001f)
        // Device-local custom font safely falls back to INTER in portable backups
        assertEquals(AppFontFamily.INTER, restoredTheme.fontFamily)
        assertEquals(NumberFormatStyle.COMMA_DECIMAL, restoredTheme.numberFormatStyle)
        assertEquals(DisplayPrecisionConfig(isAuto = false, digits = 8), restoredTheme.displayPrecision)
        assertEquals(setOf(CalculatorFeature.MATRIX), restoredTheme.disabledTabs)

        // Backwards compatibility with v1 backup (no themePreferences)
        val encodedV1 = SessionBackupCodec.encode(
            sessionJson = """{"angle_mode":"Deg"}""",
            history = history,
            themePreferences = null,
        )
        assertTrue(encodedV1.contains("\"formatVersion\": 1"))
        val decodedV1 = SessionBackupCodec.decode(encodedV1)
        assertNotNull(decodedV1)
        assertNull(decodedV1!!.themePreferences)
        assertEquals(1, decodedV1.history?.size)
    }

    @Test
    fun parseGraphPointSyntax_detectsPointsAndRejectsFunctions() {
        assertEquals("pi/2" to "1", parseGraphPointSyntax("(pi/2, 1)"))
        assertEquals("-1.5" to "sqrt(2)", parseGraphPointSyntax("(-1.5; sqrt(2))"))
        assertEquals("2" to "3", parseGraphPointSyntax("P = (2, 3)"))
        // Auto-closes unclosed trailing paren for live preview
        assertEquals("pi/2" to "1", parseGraphPointSyntax("(pi/2, 1"))
        // Regular functions must NOT be classified as points
        assertNull(parseGraphPointSyntax("sin(x)"))
        assertNull(parseGraphPointSyntax("(x+1)*(x-1)"))
        assertNull(parseGraphPointSyntax("atan2(x, 2)"))
        assertNull(parseGraphPointSyntax("(2, )"))
        assertNull(parseGraphPointSyntax(""))

        // Semicolon point syntax works unambiguously in both DOT_DECIMAL and COMMA_DECIMAL modes
        assertEquals("pi/2" to "1", parseGraphPointSyntax("(pi/2; 1)", useCommaDecimal = false))
        assertEquals("pi/2" to "1", parseGraphPointSyntax("(pi/2; 1)", useCommaDecimal = true))
        assertEquals("0,5" to "-1,25", parseGraphPointSyntax("(0,5;-1,25)", useCommaDecimal = true))
        assertEquals("0.5" to "-1.25", parseGraphPointSyntax("(0.5;-1.25)", useCommaDecimal = false))

        // Comma-decimal compatibility
        assertNull(parseGraphPointSyntax("(0,25)", useCommaDecimal = true))
        assertEquals("1,5" to "2,5", parseGraphPointSyntax("(1,5; 2,5)", useCommaDecimal = true))
        assertEquals("2" to "3", parseGraphPointSyntax("(2, 3)", useCommaDecimal = true))
        assertEquals("0.25*x^2 - 1.5", normalizeGraphExprForRust("0,25*x^2 - 1,5", useCommaDecimal = true))
        assertEquals("0,25*x^2", normalizeGraphExprForRust("0,25*x^2", useCommaDecimal = false))
    }

    @Test
    fun appIconManager_mapsPresetsAndCustomHuesAccurately() {
        assertEquals(
            AppIconAlias.DEFAULT,
            AppIconManager.resolveTargetAlias(
                UserThemePreferences(
                    paletteMode = ThemePaletteMode.CARBON_ORANGE,
                    adaptAppIconToTheme = false,
                ),
            ),
        )
        assertEquals(
            AppIconAlias.DYNAMIC,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.DYNAMIC)),
        )
        assertEquals(
            AppIconAlias.DEFAULT,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.CLASSIC_BLUE)),
        )
        assertEquals(
            AppIconAlias.CARBON_ORANGE,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.CARBON_ORANGE)),
        )
        assertEquals(
            AppIconAlias.EMERALD,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.EMERALD)),
        )
        assertEquals(
            AppIconAlias.SUNSET_ORANGE,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.SUNSET_ORANGE)),
        )
        assertEquals(
            AppIconAlias.ROYAL_INDIGO,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.ROYAL_INDIGO)),
        )
        assertEquals(
            AppIconAlias.MONOCHROME,
            AppIconManager.resolveTargetAlias(
                UserThemePreferences(
                    paletteMode = ThemePaletteMode.EMERALD,
                    paletteStyle = PaletteStyle.MONOCHROME,
                ),
            ),
        )
        assertEquals(
            AppIconAlias.HUE_260,
            AppIconManager.resolveTargetAlias(
                UserThemePreferences(
                    paletteMode = ThemePaletteMode.CUSTOM,
                    customSeedHue = 255f,
                    customSeedChroma = 0.7f,
                ),
            ),
        )
        assertEquals(
            AppIconAlias.HUE_000,
            AppIconManager.resolveTargetAlias(
                UserThemePreferences(
                    paletteMode = ThemePaletteMode.CUSTOM,
                    customSeedHue = 355f,
                    customSeedChroma = 0.8f,
                ),
            ),
        )
        assertEquals(
            AppIconAlias.MONOCHROME,
            AppIconManager.resolveTargetAlias(UserThemePreferences(paletteMode = ThemePaletteMode.GRAPHITE_MONO)),
        )
        assertEquals(
            AppIconAlias.HUE_120,
            AppIconManager.resolveTargetAlias(
                UserThemePreferences(
                    paletteMode = ThemePaletteMode.CUSTOM,
                    customSeedHue = 120f,
                    customSeedChroma = 0.25f,
                ),
            ),
        )
        assertEquals(
            AppIconAlias.MONOCHROME,
            AppIconManager.resolveTargetAlias(
                UserThemePreferences(
                    paletteMode = ThemePaletteMode.CUSTOM,
                    customSeedHue = 120f,
                    customSeedChroma = 0.05f,
                ),
            ),
        )
    }
}
