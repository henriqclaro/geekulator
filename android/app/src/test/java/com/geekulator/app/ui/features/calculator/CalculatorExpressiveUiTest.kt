package com.geekulator.app.ui.features.calculator

import androidx.compose.ui.graphics.Color
import com.geekulator.app.data.local.prefs.InMemoryThemePreferencesRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.ui.components.DefaultKeypadLayout
import com.geekulator.app.ui.components.KeyToneRole
import com.geekulator.app.ui.components.MathSymbolCatalog
import com.geekulator.app.ui.theme.AperturePurpleSeeds
import com.geekulator.app.ui.theme.ClassicBlueDarkColorScheme
import com.geekulator.app.ui.theme.ClassicBlueDarkPrimary
import com.geekulator.app.ui.theme.ClassicBlueDarkSurface
import com.geekulator.app.ui.theme.ClassicBlueLightColorScheme
import com.geekulator.app.ui.theme.ClassicBlueLightPrimary
import com.geekulator.app.ui.theme.ClassicBlueLightSurface
import com.geekulator.app.ui.theme.EmeraldGreenSeeds
import com.geekulator.app.ui.theme.GeekulatorTypography
import com.geekulator.app.ui.theme.TABULAR_NUMERALS_FEATURE
import com.geekulator.app.ui.theme.resolvePaletteColorScheme
import com.geekulator.app.ui.theme.resolveStaticColorScheme
import com.geekulator.app.ui.theme.swatchColorsForPalette
import com.geekulator.app.ui.theme.withAccentTintedSurfaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorExpressiveUiTest {

    private val scheduler = TestCoroutineScheduler()
    private val testDispatcher = StandardTestDispatcher(scheduler)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun typography_enforces_tabular_numerals_across_all_math_styles() {
        val styles = listOf(
            GeekulatorTypography.displayLarge,
            GeekulatorTypography.displayMedium,
            GeekulatorTypography.displaySmall,
            GeekulatorTypography.headlineLarge,
            GeekulatorTypography.headlineMedium,
            GeekulatorTypography.headlineSmall,
            GeekulatorTypography.titleLarge,
            GeekulatorTypography.titleMedium,
            GeekulatorTypography.bodyLarge,
            GeekulatorTypography.labelLarge,
            GeekulatorTypography.labelSmall,
        )
        styles.forEach { style ->
            assertEquals(TABULAR_NUMERALS_FEATURE, style.fontFeatureSettings)
        }
    }

    @Test
    fun classic_blue_and_aperture_expressive_palettes_resolve_distinct_schemes_and_swatches() {
        val light = resolveStaticColorScheme(isDarkTheme = false)
        val dark = resolveStaticColorScheme(isDarkTheme = true)

        assertEquals(ClassicBlueLightColorScheme, light)
        assertEquals(ClassicBlueLightPrimary, light.primary)
        assertEquals(ClassicBlueLightSurface, light.surface)

        assertEquals(ClassicBlueDarkColorScheme, dark)
        assertEquals(ClassicBlueDarkPrimary, dark.primary)
        assertEquals(ClassicBlueDarkSurface, dark.surface)

        // Verify all 8 Aperture palettes resolve valid schemes and swatches
        ThemePaletteMode.entries.forEach { mode ->
            val darkScheme = resolvePaletteColorScheme(mode, isDarkTheme = true)
            val lightScheme = resolvePaletteColorScheme(mode, isDarkTheme = false)
            val swatch = swatchColorsForPalette(mode)
            assertNotNull(darkScheme.primary)
            assertNotNull(lightScheme.primary)
            assertNotNull(swatch.first)
        }

        val purpleDark = resolvePaletteColorScheme(ThemePaletteMode.APERTURE_PURPLE, isDarkTheme = true)
        val emeraldLight = resolvePaletteColorScheme(ThemePaletteMode.EMERALD, isDarkTheme = false)
        assertEquals(AperturePurpleSeeds.darkPrimary, purpleDark.primary)
        assertEquals(EmeraldGreenSeeds.lightPrimary, emeraldLight.primary)

        // Verify accent-tinted surfaces and Pure Black AMOLED mode
        val tintedDark = purpleDark.withAccentTintedSurfaces(isDark = true, amoledPitchBlack = false)
        assertNotEquals(purpleDark.surfaceContainerHigh, tintedDark.surfaceContainerHigh)

        val amoledDark = purpleDark.withAccentTintedSurfaces(isDark = true, amoledPitchBlack = true)
        assertEquals(Color.Black, amoledDark.surface)
        assertEquals(Color.Black, amoledDark.surfaceContainerLowest)

        // Verify authentic Material You dynamic schemes are preserved when isDynamic = true
        val customDynamicScheme = ClassicBlueDarkColorScheme.copy(
            primary = Color.White,
            secondaryContainer = Color.LightGray,
        )
        val preservedDynamic = customDynamicScheme.withAccentTintedSurfaces(
            isDark = true,
            amoledPitchBlack = false,
            isDynamic = true,
        )
        assertEquals(Color.White, preservedDynamic.primary)
        assertEquals(Color.LightGray, preservedDynamic.secondaryContainer)
    }

    @Test
    fun keypad_grid_respects_5x5_spatial_constraint_and_three_way_input_parity() {
        val rows = DefaultKeypadLayout.rows
        assertEquals(5, rows.size)

        // All 5 rows have exactly 5 uniform 1x1 keys (25 total keys)
        rows.forEachIndexed { index, row ->
            assertEquals("Row $index must contain 5 uniform 1x1 keys", 5, row.size)
        }
        val percentKey = rows[4][3]
        assertEquals("%", percentKey.primaryGlyph)
        assertEquals("‰", percentKey.secondaryGlyph)
        val commitKey = rows[4][4]
        assertEquals("=", commitKey.primaryGlyph)
        assertEquals("≠", commitKey.secondaryGlyph)
        assertEquals(KeyToneRole.COMMIT, commitKey.toneRole)
        assertTrue(commitKey.variants.containsAll(listOf("≠", "==", "<", "≤", ">", "≥")))

        // Verify every secondary corner symbol on the keypad is also reachable via variants or More catalog
        val catalogTokens = MathSymbolCatalog.allCatalogSymbols.map { it.insertToken }.toSet()
        rows.flatten().forEach { spec ->
            val secondary = spec.secondaryInsert
            if (!secondary.isNullOrEmpty()) {
                val inVariants = spec.variants.contains(secondary)
                val inCatalog = catalogTokens.contains(secondary) ||
                    secondary == "; " ||
                    secondary == "ans" ||
                    secondary == "y"
                assertTrue(
                    "Secondary token '$secondary' on key '${spec.id}' must be reachable by tap",
                    inVariants || inCatalog,
                )
            }
        }
    }

    @Test
    fun keypad_context_modes_keep_20_core_keys_invariant_and_swap_contextual_slots_and_strip() {
        val vm = createViewModel()
        assertEquals(KeypadContext.SCIENTIFIC, vm.uiState.value.keypadContext)

        // Single tap cycles SCIENTIFIC -> COMPLEX -> CALCULUS -> UNITS -> LOGIC -> SCIENTIFIC
        vm.onCycleKeypadContext()
        assertEquals(KeypadContext.COMPLEX, vm.uiState.value.keypadContext)
        vm.onCycleKeypadContext()
        assertEquals(KeypadContext.CALCULUS, vm.uiState.value.keypadContext)
        vm.onCycleKeypadContext()
        assertEquals(KeypadContext.UNITS, vm.uiState.value.keypadContext)
        vm.onCycleKeypadContext()
        assertEquals(KeypadContext.LOGIC, vm.uiState.value.keypadContext)
        vm.onCycleKeypadContext()
        assertEquals(KeypadContext.SCIENTIFIC, vm.uiState.value.keypadContext)

        // Direct selection jumps immediately to chosen context
        vm.onSelectKeypadContext(KeypadContext.CALCULUS)
        assertEquals(KeypadContext.CALCULUS, vm.uiState.value.keypadContext)

        // Verify the 20 invariant core keys stay at identical coordinates across all 5 modes
        // (except Row 5 Col 4 where Logic mode swaps `%` for `if`)
        val baseRows = DefaultKeypadLayout.rowsFor(KeypadContext.SCIENTIFIC)
        val contextualCoords = setOf(0 to 0, 1 to 4, 2 to 4, 4 to 2)
        KeypadContext.entries.forEach { ctx ->
            val rows = DefaultKeypadLayout.rowsFor(ctx)
            assertEquals(5, rows.size)
            for (r in rows.indices) {
                for (c in rows[r].indices) {
                    val isLogicIfSwap = ctx == KeypadContext.LOGIC && r == 4 && c == 3
                    if ((r to c) !in contextualCoords && !isLogicIfSwap) {
                        assertEquals(
                            "Core key at ($r,$c) must remain invariant in $ctx",
                            baseRows[r][c].primaryGlyph,
                            rows[r][c].primaryGlyph,
                        )
                    }
                }
            }
            // Verify mode cycle key label and rich contextual strip items per mode
            assertEquals(ctx.compactLabel, rows[0][0].primaryGlyph)
            assertTrue(MathSymbolCatalog.contextualItemsFor(ctx).size >= 6)
        }
        assertTrue(MathSymbolCatalog.contextualItemsFor(KeypadContext.UNITS).size >= 12)
        assertTrue(MathSymbolCatalog.contextualItemsFor(KeypadContext.LOGIC).size >= 10)

        // Verify exact contextual slots for each mode
        val sciRows = DefaultKeypadLayout.rowsFor(KeypadContext.SCIENTIFIC)
        assertEquals("!", sciRows[4][2].primaryGlyph)
        assertEquals("Γ", sciRows[4][2].secondaryGlyph)

        val complexRows = DefaultKeypadLayout.rowsFor(KeypadContext.COMPLEX)
        assertEquals("∠", complexRows[2][4].primaryGlyph)
        assertEquals("i", complexRows[4][2].primaryGlyph)

        val calculusRows = DefaultKeypadLayout.rowsFor(KeypadContext.CALCULUS)
        assertEquals(";", calculusRows[2][4].primaryGlyph)
        assertEquals("x", calculusRows[4][2].primaryGlyph)

        val unitsRows = DefaultKeypadLayout.rowsFor(KeypadContext.UNITS)
        assertEquals("to", unitsRows[2][4].primaryGlyph)
        assertEquals("Ans", unitsRows[4][2].primaryGlyph)

        val logicRows = DefaultKeypadLayout.rowsFor(KeypadContext.LOGIC)
        assertEquals("==", logicRows[1][4].primaryGlyph)
        assertEquals("and", logicRows[2][4].primaryGlyph)
        assertEquals("x", logicRows[4][2].primaryGlyph)
        assertEquals("y", logicRows[4][2].secondaryGlyph)
        assertEquals("if", logicRows[4][3].primaryGlyph)
        assertEquals("not", logicRows[4][3].secondaryGlyph)
        assertEquals("sin", logicRows[1][0].secondaryGlyph)
        assertEquals("ln", logicRows[2][0].secondaryGlyph)
        assertEquals("<", logicRows[3][0].secondaryGlyph)

        // Verify previous() wraps in reverse order (for horizontal swipe left-to-right on mode key)
        assertEquals(KeypadContext.LOGIC, KeypadContext.SCIENTIFIC.previous())
        assertEquals(KeypadContext.SCIENTIFIC, KeypadContext.COMPLEX.previous())

        // Verify keypad mode reordering and toggling (including guarding last active mode)
        vm.onReorderKeypadModes(listOf(KeypadContext.LOGIC, KeypadContext.UNITS))
        assertEquals(
            KeypadContext.LOGIC,
            vm.themePreferences.value.orderedAllKeypadContexts().first(),
        )
        vm.onSelectKeypadContext(KeypadContext.LOGIC)
        vm.onToggleKeypadModeEnabled(KeypadContext.LOGIC, false)
        assertTrue(KeypadContext.LOGIC in vm.themePreferences.value.disabledKeypadModes)
        assertEquals(KeypadContext.UNITS, vm.uiState.value.keypadContext)

        // Verify decimal key swaps `.` <-> `,` with NumberFormatStyle
        val dotDecimalKey = DefaultKeypadLayout.rowsFor(
            KeypadContext.SCIENTIFIC,
            com.geekulator.app.domain.model.NumberFormatStyle.DOT_DECIMAL,
        )[4][1]
        assertEquals(".", dotDecimalKey.primaryGlyph)
        assertEquals(",", dotDecimalKey.secondaryGlyph)

        val commaDecimalKey = DefaultKeypadLayout.rowsFor(
            KeypadContext.SCIENTIFIC,
            com.geekulator.app.domain.model.NumberFormatStyle.COMMA_DECIMAL,
        )[4][1]
        assertEquals(",", commaDecimalKey.primaryGlyph)
        assertEquals(".", commaDecimalKey.secondaryGlyph)

        // Verify multiplication key swaps `×` <-> `*` with MultiplicationSignStyle
        val crossMulKey = DefaultKeypadLayout.rowsFor(
            KeypadContext.SCIENTIFIC,
            multiplicationSignStyle = com.geekulator.app.domain.model.MultiplicationSignStyle.CROSS,
        )[2][3]
        assertEquals("×", crossMulKey.primaryGlyph)
        assertEquals("×", crossMulKey.primaryInsert)
        assertEquals("*", crossMulKey.variants.first())

        val asteriskMulKey = DefaultKeypadLayout.rowsFor(
            KeypadContext.SCIENTIFIC,
            multiplicationSignStyle = com.geekulator.app.domain.model.MultiplicationSignStyle.ASTERISK,
        )[2][3]
        assertEquals("*", asteriskMulKey.primaryGlyph)
        assertEquals("*", asteriskMulKey.primaryInsert)
        assertEquals("×", asteriskMulKey.variants.first())

        vm.onSetMultiplicationSignStyle(com.geekulator.app.domain.model.MultiplicationSignStyle.ASTERISK)
        scheduler.advanceUntilIdle()
        assertEquals(
            com.geekulator.app.domain.model.MultiplicationSignStyle.ASTERISK,
            vm.themePreferences.value.multiplicationSignStyle,
        )
    }

    @Test
    fun template_argument_slots_and_next_slot_navigation_replace_placeholders_in_order() {
        val vm = createViewModel()

        vm.onInsertToken("integrate([expr]; [var]; [a]; [b])")
        scheduler.advanceUntilIdle()

        val firstSlot = vm.uiState.value.activeSlotRange
        assertNotNull(firstSlot)
        assertEquals(
            "[expr]",
            vm.uiState.value.expression.substring(firstSlot!!.first, firstSlot.last + 1),
        )

        vm.onInsertToken("x^2")
        scheduler.advanceUntilIdle()
        assertEquals("integrate(x^2; [var]; [a]; [b])", vm.uiState.value.expression)

        vm.onNextArgumentSlot()
        val secondSlot = vm.uiState.value.activeSlotRange
        assertNotNull(secondSlot)
        assertEquals(
            "[var]",
            vm.uiState.value.expression.substring(secondSlot!!.first, secondSlot.last + 1),
        )

        vm.onInsertToken("x")
        scheduler.advanceUntilIdle()
        assertEquals("integrate(x^2; x; [a]; [b])", vm.uiState.value.expression)
    }

    @Test
    fun inline_autocomplete_matches_prefix_and_replaces_with_function_template() {
        val vm = createViewModel()

        vm.onInsertToken("int")
        scheduler.advanceUntilIdle()

        val candidates = MathSymbolCatalog.matchingAutocomplete(
            expression = vm.uiState.value.expression,
            cursorPosition = vm.uiState.value.cursorPosition,
        )
        val integrateCandidate = candidates.firstOrNull { it.triggerName == "integrate" }
        assertNotNull(integrateCandidate)

        vm.onApplyAutocomplete(integrateCandidate!!)
        scheduler.advanceUntilIdle()

        assertEquals("∫(, )  dx", vm.uiState.value.expression)
        assertEquals(2, vm.uiState.value.cursorPosition)
        assertTrue(MathSymbolCatalog.findEmptySlotPositions(vm.uiState.value.expression).size >= 3)
    }

    @Test
    fun clean_cursor_templates_jump_across_empty_slots_and_suppress_incomplete_preview_error() {
        val vm = createViewModel()

        // Insert natural definite integral template with cursor marker `|`
        vm.onInsertToken("∫(|, )  dx")
        scheduler.advanceUntilIdle()
        assertEquals("∫(, )  dx", vm.uiState.value.expression)
        assertEquals(2, vm.uiState.value.cursorPosition)

        // Fill lower bound, jump to upper bound, fill upper bound, jump to integrand
        vm.onInsertToken("0")
        scheduler.advanceUntilIdle()
        assertEquals("∫(0, )  dx", vm.uiState.value.expression)

        vm.onNextArgumentSlot()
        vm.onInsertToken("π")
        scheduler.advanceUntilIdle()
        assertEquals("∫(0, π)  dx", vm.uiState.value.expression)

        vm.onNextArgumentSlot()
        vm.onInsertToken("sin(x)")
        scheduler.advanceUntilIdle()
        assertEquals("∫(0, π) sin(x) dx", vm.uiState.value.expression)
        assertTrue(MathSymbolCatalog.findEmptySlotPositions(vm.uiState.value.expression).isEmpty())

        // Verify unpackCursorTemplate preserves the mathematical evaluation bar ` | `
        assertEquals(
            "d/dx(6x^2) | x = 3" to "d/dx(6x^2) | x = 3".length,
            com.geekulator.app.ui.components.unpackCursorTemplate("d/dx(6x^2) | x = 3"),
        )
        assertEquals(
            "d/dx() | x = " to 5,
            com.geekulator.app.ui.components.unpackCursorTemplate("d/dx(|) | x = "),
        )

        // Verify CalcError.Incomplete stays quiet in PREVIEW and shows localized message on COMMIT
        val mapper = CalcErrorMapper()
        assertNull(mapper.map(com.geekulator.app.domain.model.CalcError.Incomplete, EvalMode.PREVIEW))
        assertNotNull(mapper.map(com.geekulator.app.domain.model.CalcError.Incomplete, EvalMode.COMMIT))
    }

    @Test
    fun cursor_scrubbing_and_backspace_edit_at_cursor_offset() {
        val vm = createViewModel()

        vm.onInsertToken("24")
        scheduler.advanceUntilIdle()
        assertEquals(2, vm.uiState.value.cursorPosition)

        vm.onCursorChanged(1)
        assertEquals(1, vm.uiState.value.cursorPosition)

        vm.onInsertToken("+3")
        scheduler.advanceUntilIdle()
        assertEquals("2+34", vm.uiState.value.expression)
        assertEquals(3, vm.uiState.value.cursorPosition)

        vm.onBackspace()
        scheduler.advanceUntilIdle()
        assertEquals("2+4", vm.uiState.value.expression)
        assertEquals(2, vm.uiState.value.cursorPosition)
        assertNull(vm.uiState.value.activeSlotRange)
    }

    @Test
    fun expressive_studio_preferences_and_reset_update_cleanly() {
        val repo = InMemoryThemePreferencesRepository()
        val vm = createViewModel(repo)
        scheduler.advanceUntilIdle()

        assertEquals(ThemePaletteMode.DYNAMIC, vm.themePreferences.value.paletteMode)
        assertEquals(ThemeAppearanceMode.SYSTEM, vm.themePreferences.value.appearanceMode)
        assertFalse(vm.themePreferences.value.amoledBlack)
        assertTrue(vm.themePreferences.value.showKeyBorders)
        assertTrue(vm.themePreferences.value.hapticsEnabled)

        vm.onSetPaletteMode(ThemePaletteMode.APERTURE_PURPLE)
        vm.onSetAppearanceMode(ThemeAppearanceMode.DARK)
        vm.onSetAmoledBlack(true)
        vm.onSetCornerRoundness(0.85f)
        vm.onSetMotionBounceMode(MotionBounceMode.BOUNCY)
        vm.onSetShowKeyBorders(false)
        vm.onSetHapticsEnabled(false)
        scheduler.advanceUntilIdle()

        val updated = vm.themePreferences.value
        assertEquals(ThemePaletteMode.APERTURE_PURPLE, updated.paletteMode)
        assertEquals(ThemeAppearanceMode.DARK, updated.appearanceMode)
        assertTrue(updated.amoledBlack)
        assertEquals(0.85f, updated.cornerRoundness, 0.001f)
        assertEquals(MotionBounceMode.BOUNCY, updated.motionBounceMode)
        assertFalse(updated.showKeyBorders)
        assertFalse(updated.hapticsEnabled)

        vm.onResetThemeDefaults()
        scheduler.advanceUntilIdle()
        assertEquals(ThemePaletteMode.DYNAMIC, vm.themePreferences.value.paletteMode)
        assertFalse(vm.themePreferences.value.amoledBlack)
        assertTrue(vm.themePreferences.value.showKeyBorders)

        assertEquals(AngleUnit.RAD, vm.uiState.value.angleUnit)
        vm.onCycleAngleUnit()
        assertEquals(AngleUnit.DEG, vm.uiState.value.angleUnit)
        vm.onCycleAngleUnit()
        assertEquals(AngleUnit.GRAD, vm.uiState.value.angleUnit)
        vm.onCycleAngleUnit()
        assertEquals(AngleUnit.RAD, vm.uiState.value.angleUnit)

        vm.onSelectFeature(CalculatorFeature.GRAPHING)
        scheduler.advanceUntilIdle()
        assertEquals(CalculatorFeature.GRAPHING, vm.uiState.value.activeFeature)
    }

    private fun createViewModel(
        repo: InMemoryThemePreferencesRepository = InMemoryThemePreferencesRepository(),
    ): CalculatorViewModel {
        val fakeGateway = object : CalcEngineGateway {
            override fun createCancelToken(): CancelToken = object : CancelToken {
                private var cancelled = false
                override fun cancel() {
                    cancelled = true
                }
                override fun isCancelled(): Boolean = cancelled
            }

            override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))

            override fun commitExpression(input: String): EvalOutcome =
                EvalOutcome.Success(CalcValue.Scalar("0"))
        }
        return CalculatorViewModel(
            engine = fakeGateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = testDispatcher,
            themePreferencesRepository = repo,
        )
    }
}
