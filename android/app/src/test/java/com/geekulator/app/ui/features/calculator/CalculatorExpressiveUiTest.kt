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
import com.geekulator.app.ui.components.AltModeState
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

        // Verify monochrome dynamic scheme protection infuses Classic Cobalt Blue chroma
        val monochromeScheme = ClassicBlueDarkColorScheme.copy(
            primary = Color.White,
            secondaryContainer = Color.LightGray,
            tertiaryContainer = Color.LightGray,
        )
        val protectedScheme = monochromeScheme.withAccentTintedSurfaces(
            isDark = true,
            amoledPitchBlack = false,
        )
        assertEquals(ClassicBlueDarkPrimary, protectedScheme.primary)
        // Top-row utility container luminance is balanced (never glaring white/light-gray)
        val tertiaryLum = (protectedScheme.tertiaryContainer.red +
            protectedScheme.tertiaryContainer.green +
            protectedScheme.tertiaryContainer.blue) / 3f
        assertTrue("tertiaryContainer luminance ($tertiaryLum) must be balanced in dark mode", tertiaryLum < 0.45f)
    }

    @Test
    fun keypad_grid_respects_5x5_spatial_constraint_and_three_way_input_parity() {
        val rows = DefaultKeypadLayout.rows
        assertEquals(5, rows.size)

        // Rows 1..4 have 5 keys; Row 5 has 3 single keys + 1 double-width SplitButtonLayout (= 5 columns)
        rows.forEachIndexed { index, row ->
            var totalColumnUnits = 0
            for (spec in row) {
                totalColumnUnits += if (spec.toneRole == KeyToneRole.COMMIT_SPLIT) 2 else 1
            }
            assertEquals("Row $index must span 5 column units", 5, totalColumnUnits)
        }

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
    fun alt_mode_supports_single_shot_auto_reset_and_double_tap_lock() {
        val vm = createViewModel()

        assertEquals(AltModeState.OFF, vm.uiState.value.altMode)

        // Single tap activates SINGLE_SHOT
        vm.onToggleAltMode()
        assertEquals(AltModeState.SINGLE_SHOT, vm.uiState.value.altMode)

        // Pressing a dual key consumes SINGLE_SHOT and resets to OFF
        vm.onInsertToken("sin(", consumeSingleShotAlt = true)
        scheduler.advanceUntilIdle()
        assertEquals(AltModeState.OFF, vm.uiState.value.altMode)
        assertEquals("sin(", vm.uiState.value.expression)

        // Double-tap locks ALT mode; dual keys do not reset LOCKED state
        vm.onLockAltMode()
        assertEquals(AltModeState.LOCKED, vm.uiState.value.altMode)
        vm.onInsertToken("cos(", consumeSingleShotAlt = true)
        scheduler.advanceUntilIdle()
        assertEquals(AltModeState.LOCKED, vm.uiState.value.altMode)
        assertEquals("sin(cos(", vm.uiState.value.expression)

        // Single tap while locked unlocks back to OFF
        vm.onToggleAltMode()
        assertEquals(AltModeState.OFF, vm.uiState.value.altMode)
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

        assertEquals("integrate([expr]; [var]; [a]; [b])", vm.uiState.value.expression)
        assertNotNull(vm.uiState.value.activeSlotRange)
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
