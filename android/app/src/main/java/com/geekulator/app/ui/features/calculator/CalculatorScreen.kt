package com.geekulator.app.ui.features.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.components.ArgumentSlotSpan
import com.geekulator.app.ui.components.ContextualFunctionStrip
import com.geekulator.app.ui.components.ExpressiveKeypad
import com.geekulator.app.ui.components.HistoryBottomSheet
import com.geekulator.app.ui.components.MathAutocompleteCandidate
import com.geekulator.app.ui.components.MathSymbolCatalog
import com.geekulator.app.ui.components.MoreSymbolsBottomSheet
import com.geekulator.app.ui.components.PersistentScientificSidePanel
import com.geekulator.app.ui.components.RichMathEditor
import com.geekulator.app.ui.components.SavedVariablesBottomSheet
import com.geekulator.app.ui.components.SettingsBottomSheet
import com.geekulator.app.ui.theme.PillShape

private const val ICON_EXPRESSION = "∑"
private const val ICON_GRAPHING = "📈"
private const val ICON_MATRIX = "[A]"
private const val ICON_STATISTICS = "σ"

@Composable
fun CalculatorScreen(
    uiState: CalculatorUiState,
    themePreferences: UserThemePreferences,
    widthSizeClass: WindowWidthSizeClass,
    onInsertToken: (String, Boolean) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCommit: () -> Unit,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onNextArgumentSlot: () -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onToggleAltMode: () -> Unit,
    onLockAltMode: () -> Unit,
    onCycleAngleUnit: () -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    onSelectPaletteMode: (ThemePaletteMode) -> Unit,
    onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onReplaceExpression: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMoreSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showHistorySheet by rememberSaveable { mutableStateOf(false) }
    var showVariablesSheet by rememberSaveable { mutableStateOf(false) }

    val argumentSlots = remember(uiState.expression) {
        MathSymbolCatalog.findArgumentSlots(uiState.expression)
    }
    val autocompleteSuggestions = remember(uiState.expression, uiState.cursorPosition) {
        MathSymbolCatalog.matchingAutocomplete(uiState.expression, uiState.cursorPosition)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        if (widthSizeClass == WindowWidthSizeClass.Compact) {
            CompactPortraitCalculatorLayout(
                uiState = uiState,
                argumentSlots = argumentSlots,
                autocompleteSuggestions = autocompleteSuggestions,
                onInsertToken = onInsertToken,
                onBackspace = onBackspace,
                onClear = onClear,
                onCommit = onCommit,
                onCursorChange = onCursorChange,
                onSelectArgumentSlot = onSelectArgumentSlot,
                onNextArgumentSlot = onNextArgumentSlot,
                onApplyAutocomplete = onApplyAutocomplete,
                onToggleAltMode = onToggleAltMode,
                onLockAltMode = onLockAltMode,
                onCycleAngleUnit = onCycleAngleUnit,
                onSelectFeature = onSelectFeature,
                onOpenMoreSheet = { showMoreSheet = true },
                onOpenHistory = { showHistorySheet = true },
                onOpenVariables = { showVariablesSheet = true },
                onOpenSettings = { showSettingsSheet = true },
            )
        } else {
            ExpandedLandscapeCalculatorLayout(
                uiState = uiState,
                argumentSlots = argumentSlots,
                autocompleteSuggestions = autocompleteSuggestions,
                onInsertToken = onInsertToken,
                onBackspace = onBackspace,
                onClear = onClear,
                onCommit = onCommit,
                onCursorChange = onCursorChange,
                onSelectArgumentSlot = onSelectArgumentSlot,
                onNextArgumentSlot = onNextArgumentSlot,
                onApplyAutocomplete = onApplyAutocomplete,
                onToggleAltMode = onToggleAltMode,
                onLockAltMode = onLockAltMode,
                onCycleAngleUnit = onCycleAngleUnit,
                onSelectFeature = onSelectFeature,
                onOpenMoreSheet = { showMoreSheet = true },
                onOpenHistory = { showHistorySheet = true },
                onOpenVariables = { showVariablesSheet = true },
                onOpenSettings = { showSettingsSheet = true },
            )
        }
    }

    if (showMoreSheet) {
        MoreSymbolsBottomSheet(
            onInsertSymbol = { token -> onInsertToken(token, false) },
            onDismiss = { showMoreSheet = false },
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            themePreferences = themePreferences,
            onSelectPaletteMode = onSelectPaletteMode,
            onSelectAppearanceMode = onSelectAppearanceMode,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showHistorySheet) {
        HistoryBottomSheet(
            historyEntries = uiState.committedHistory,
            onSelectEntry = onReplaceExpression,
            onDismiss = { showHistorySheet = false },
        )
    }

    if (showVariablesSheet) {
        SavedVariablesBottomSheet(
            onInsertVariable = { varToken -> onInsertToken(varToken, false) },
            onDismiss = { showVariablesSheet = false },
        )
    }
}

@Composable
private fun CompactPortraitCalculatorLayout(
    uiState: CalculatorUiState,
    argumentSlots: List<ArgumentSlotSpan>,
    autocompleteSuggestions: List<MathAutocompleteCandidate>,
    onInsertToken: (String, Boolean) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCommit: () -> Unit,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onNextArgumentSlot: () -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onToggleAltMode: () -> Unit,
    onLockAltMode: () -> Unit,
    onCycleAngleUnit: () -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    onOpenMoreSheet: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // UI_ARCHITECTURE.md §1 Compact (Portrait):
    // Expression Display (0.34f) + Contextual Strip (0.07f) + 5x5 Keypad (0.45f) + FloatingToolbar
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        RichMathEditor(
            expression = uiState.expression,
            cursorPosition = uiState.cursorPosition,
            activeSlotRange = uiState.activeSlotRange,
            previewDisplay = uiState.previewDisplay,
            previewExactRational = uiState.previewExactRational,
            committedDisplay = uiState.committedDisplay,
            committedExactRational = uiState.committedExactRational,
            error = uiState.error,
            errorSpan = uiState.errorSpan,
            angleUnit = uiState.angleUnit,
            autocompleteSuggestions = autocompleteSuggestions,
            argumentSlots = argumentSlots,
            onCursorChange = onCursorChange,
            onSelectArgumentSlot = onSelectArgumentSlot,
            onApplyAutocomplete = onApplyAutocomplete,
            onCycleAngleUnit = onCycleAngleUnit,
            onOpenHistory = onOpenHistory,
            onOpenVariables = onOpenVariables,
            onOpenSettings = onOpenSettings,
            modifier = Modifier
                .weight(0.34f)
                .fillMaxWidth(),
        )

        ContextualFunctionStrip(
            hasArgumentSlots = argumentSlots.isNotEmpty(),
            onNextSlot = onNextArgumentSlot,
            onInsertSymbol = { token -> onInsertToken(token, false) },
            onOpenMoreSheet = onOpenMoreSheet,
            modifier = Modifier
                .weight(0.07f)
                .fillMaxWidth(),
        )

        ExpressiveKeypad(
            altMode = uiState.altMode,
            onInsertToken = onInsertToken,
            onToggleAlt = onToggleAltMode,
            onLockAlt = onLockAltMode,
            onClear = onClear,
            onBackspace = onBackspace,
            onCommit = onCommit,
            modifier = Modifier
                .weight(0.45f)
                .fillMaxWidth(),
        )

        Box(
            modifier = Modifier
                .weight(0.14f)
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            WorkspaceFloatingToolbar(
                activeFeature = uiState.activeFeature,
                onSelectFeature = onSelectFeature,
            )
        }
    }
}

@Composable
private fun ExpandedLandscapeCalculatorLayout(
    uiState: CalculatorUiState,
    argumentSlots: List<ArgumentSlotSpan>,
    autocompleteSuggestions: List<MathAutocompleteCandidate>,
    onInsertToken: (String, Boolean) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCommit: () -> Unit,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onNextArgumentSlot: () -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onToggleAltMode: () -> Unit,
    onLockAltMode: () -> Unit,
    onCycleAngleUnit: () -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    onOpenMoreSheet: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // UI_ARCHITECTURE.md §1 Medium/Expanded:
    // GNOME-inspired side-by-side split: Left pane persistent Scientific/Calculus/Units panel,
    // Right pane Expression Display + 5x5 Keypad
    Row(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .padding(start = 12.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PersistentScientificSidePanel(
                onInsertSymbol = { token -> onInsertToken(token, false) },
                hasArgumentSlots = argumentSlots.isNotEmpty(),
                onNextSlot = onNextArgumentSlot,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                WorkspaceFloatingToolbar(
                    activeFeature = uiState.activeFeature,
                    onSelectFeature = onSelectFeature,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight()
                .padding(end = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RichMathEditor(
                expression = uiState.expression,
                cursorPosition = uiState.cursorPosition,
                activeSlotRange = uiState.activeSlotRange,
                previewDisplay = uiState.previewDisplay,
                previewExactRational = uiState.previewExactRational,
                committedDisplay = uiState.committedDisplay,
                committedExactRational = uiState.committedExactRational,
                error = uiState.error,
                errorSpan = uiState.errorSpan,
                angleUnit = uiState.angleUnit,
                autocompleteSuggestions = autocompleteSuggestions,
                argumentSlots = argumentSlots,
                onCursorChange = onCursorChange,
                onSelectArgumentSlot = onSelectArgumentSlot,
                onApplyAutocomplete = onApplyAutocomplete,
                onCycleAngleUnit = onCycleAngleUnit,
                onOpenHistory = onOpenHistory,
                onOpenVariables = onOpenVariables,
                onOpenSettings = onOpenSettings,
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxWidth(),
            )

            ContextualFunctionStrip(
                hasArgumentSlots = argumentSlots.isNotEmpty(),
                onNextSlot = onNextArgumentSlot,
                onInsertSymbol = { token -> onInsertToken(token, false) },
                onOpenMoreSheet = onOpenMoreSheet,
                modifier = Modifier
                    .weight(0.10f)
                    .fillMaxWidth(),
            )

            ExpressiveKeypad(
                altMode = uiState.altMode,
                onInsertToken = onInsertToken,
                onToggleAlt = onToggleAltMode,
                onLockAlt = onLockAltMode,
                onClear = onClear,
                onBackspace = onBackspace,
                onCommit = onCommit,
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkspaceFloatingToolbar(
    activeFeature: CalculatorFeature,
    onSelectFeature: (CalculatorFeature) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current

    // DESIGN.md §5: Centered floating pill (surfaceContainerHigh, 64.dp height, CircleShape)
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier.height(64.dp),
        shape = PillShape,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        CalculatorFeature.entries.forEach { feature ->
            val isSelected = feature == activeFeature
            val labelText = when (feature) {
                CalculatorFeature.EXPRESSION -> stringResource(R.string.nav_expression)
                CalculatorFeature.GRAPHING -> stringResource(R.string.nav_graphing)
                CalculatorFeature.MATRIX -> stringResource(R.string.nav_matrix)
                CalculatorFeature.STATISTICS -> stringResource(R.string.nav_statistics)
            }
            val iconGlyph = when (feature) {
                CalculatorFeature.EXPRESSION -> ICON_EXPRESSION
                CalculatorFeature.GRAPHING -> ICON_GRAPHING
                CalculatorFeature.MATRIX -> ICON_MATRIX
                CalculatorFeature.STATISTICS -> ICON_STATISTICS
            }
            val itemDescription = stringResource(R.string.workspace_preview_label, labelText)

            val pillBg = if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val pillContent = if (isSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(PillShape)
                    .background(pillBg)
                    .semantics {
                        role = Role.Tab
                        contentDescription = itemDescription
                    }
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFeature(feature)
                    }
                    .padding(
                        horizontal = if (isSelected) 16.dp else 12.dp,
                        vertical = 8.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = iconGlyph,
                    style = MaterialTheme.typography.titleMedium,
                    color = pillContent,
                )
                if (isSelected) {
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelLarge,
                        color = pillContent,
                    )
                }
            }
        }
    }
}
