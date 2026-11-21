package com.geekulator.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekulator.app.di.CalculatorViewModelFactory
import com.geekulator.app.di.DefaultAppContainer
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.calculator.CalculatorScreen
import com.geekulator.app.ui.features.calculator.CalculatorUiState
import com.geekulator.app.ui.features.calculator.CalculatorViewModel
import com.geekulator.app.ui.theme.GeekulatorTheme

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { DefaultAppContainer(applicationContext) }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val calculatorViewModel: CalculatorViewModel = viewModel(
                factory = CalculatorViewModelFactory(appContainer),
            )
            LaunchedEffect(Unit) {
                calculatorViewModel.syncSessionFromStorage()
            }
            val uiState by calculatorViewModel.uiState.collectAsState()
            val defaultTheme by calculatorViewModel.themePreferences.collectAsState()
            val themePreferences by calculatorViewModel.themePreferencesFlow.collectAsState(
                initial = defaultTheme,
            )

            GeekulatorTheme(themePreferences = themePreferences) {
                CalculatorScreen(
                    uiState = uiState,
                    themePreferences = themePreferences,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    onInsertToken = calculatorViewModel::onInsertToken,
                    onBackspace = calculatorViewModel::onBackspace,
                    onClear = calculatorViewModel::onClear,
                    onCommit = calculatorViewModel::onCommit,
                    onCursorChange = calculatorViewModel::onCursorChanged,
                    onSelectArgumentSlot = calculatorViewModel::onSelectArgumentSlot,
                    onNextArgumentSlot = calculatorViewModel::onNextArgumentSlot,
                    onApplyAutocomplete = calculatorViewModel::onApplyAutocomplete,
                    onToggleAltMode = calculatorViewModel::onToggleAltMode,
                    onLockAltMode = calculatorViewModel::onLockAltMode,
                    onCycleAngleUnit = calculatorViewModel::onCycleAngleUnit,
                    onSelectFeature = calculatorViewModel::onSelectFeature,
                    onSelectPaletteMode = calculatorViewModel::onSetPaletteMode,
                    onSelectAppearanceMode = calculatorViewModel::onSetAppearanceMode,
                    onReplaceExpression = calculatorViewModel::onExpressionChanged,
                    onToggleAmoledBlack = calculatorViewModel::onSetAmoledBlack,
                    onChangeCornerRoundness = calculatorViewModel::onSetCornerRoundness,
                    onSelectMotionBounceMode = calculatorViewModel::onSetMotionBounceMode,
                    onToggleShowKeyBorders = calculatorViewModel::onSetShowKeyBorders,
                    onToggleHapticsEnabled = calculatorViewModel::onSetHapticsEnabled,
                    onResetThemeDefaults = calculatorViewModel::onResetThemeDefaults,
                    onSelectDisclosureMode = calculatorViewModel::onSelectDisclosureMode,
                    onClearHistory = calculatorViewModel::onClearHistory,
                    onDeleteVariable = calculatorViewModel::onDeleteVariable,
                    onDeleteFunction = calculatorViewModel::onDeleteFunction,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GeekulatorScreenPreview() {
    GeekulatorTheme {
        CalculatorScreen(
            uiState = CalculatorUiState(
                expression = "2(3+4)",
                cursorPosition = 6,
                previewDisplay = "14",
            ),
            themePreferences = UserThemePreferences(),
            widthSizeClass = WindowWidthSizeClass.Compact,
            onInsertToken = { _, _ -> },
            onBackspace = {},
            onClear = {},
            onCommit = {},
            onCursorChange = {},
            onSelectArgumentSlot = {},
            onNextArgumentSlot = {},
            onApplyAutocomplete = {},
            onToggleAltMode = {},
            onLockAltMode = {},
            onCycleAngleUnit = {},
            onSelectFeature = {},
            onSelectPaletteMode = {},
            onSelectAppearanceMode = {},
            onReplaceExpression = {},
            modifier = Modifier,
        )
    }
}
