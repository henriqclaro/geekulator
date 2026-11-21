package com.geekulator.app.ui.features.calculator

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.geekulator.app.R
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.components.ArgumentSlotSpan
import com.geekulator.app.ui.components.ContextualFunctionStrip
import com.geekulator.app.ui.components.ExpressiveKeypad
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.HistoryBottomSheet
import com.geekulator.app.ui.components.MathAutocompleteCandidate
import com.geekulator.app.ui.components.MathSymbolCatalog
import com.geekulator.app.ui.components.MoreSymbolsBottomSheet
import com.geekulator.app.ui.components.PersistentScientificSidePanel
import com.geekulator.app.ui.components.RichMathEditor
import com.geekulator.app.ui.components.SavedVariablesBottomSheet
import com.geekulator.app.ui.components.SettingsBottomSheet
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import kotlinx.coroutines.delay

private const val TOOLBAR_AUTO_COLLAPSE_MS = 3_000L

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
    onToggleAmoledBlack: (Boolean) -> Unit = {},
    onChangeCornerRoundness: (Float) -> Unit = {},
    onSelectMotionBounceMode: (MotionBounceMode) -> Unit = {},
    onToggleShowKeyBorders: (Boolean) -> Unit = {},
    onToggleHapticsEnabled: (Boolean) -> Unit = {},
    onResetThemeDefaults: () -> Unit = {},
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
            onToggleAmoledBlack = onToggleAmoledBlack,
            onChangeCornerRoundness = onChangeCornerRoundness,
            onSelectMotionBounceMode = onSelectMotionBounceMode,
            onToggleShowKeyBorders = onToggleShowKeyBorders,
            onToggleHapticsEnabled = onToggleHapticsEnabled,
            onResetDefaults = onResetThemeDefaults,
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
    // Retracted by default so unused bottom space disappears; expands as an overlay over the keypad
    // and auto-retracts after 3 seconds OR on any touch/interaction outside the toolbar container.
    var isToolbarExpanded by rememberSaveable { mutableStateOf(false) }
    var toolbarInteractionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isToolbarExpanded, toolbarInteractionTick) {
        if (isToolbarExpanded) {
            delay(TOOLBAR_AUTO_COLLAPSE_MS)
            isToolbarExpanded = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 10.dp),
    ) {
        // Main calculator stack sits above the compact 36.dp retracted capsule with minimal gap
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 40.dp)
                .pointerInput(isToolbarExpanded) {
                    if (!isToolbarExpanded) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        isToolbarExpanded = false
                    }
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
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
                    .weight(0.36f)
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
                    .weight(0.57f)
                    .fillMaxWidth(),
            )
        }

        // Floating Toolbar Dock: compact minimal pill at rest (36.dp), overlaps the keypad when expanded
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(2f),
            contentAlignment = Alignment.BottomCenter,
        ) {
            WorkspaceFloatingToolbar(
                activeFeature = uiState.activeFeature,
                isExpanded = isToolbarExpanded,
                onExpandedChange = { expanded ->
                    isToolbarExpanded = expanded
                    toolbarInteractionTick++
                },
                onSelectFeature = { feature ->
                    onSelectFeature(feature)
                    toolbarInteractionTick++
                },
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
    var isToolbarExpanded by rememberSaveable { mutableStateOf(false) }
    var toolbarInteractionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isToolbarExpanded, toolbarInteractionTick) {
        if (isToolbarExpanded) {
            delay(TOOLBAR_AUTO_COLLAPSE_MS)
            isToolbarExpanded = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        ) {
            PersistentScientificSidePanel(
                onInsertSymbol = { token -> onInsertToken(token, false) },
                hasArgumentSlots = argumentSlots.isNotEmpty(),
                onNextSlot = onNextArgumentSlot,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 42.dp),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(2f),
                contentAlignment = Alignment.BottomCenter,
            ) {
                WorkspaceFloatingToolbar(
                    activeFeature = uiState.activeFeature,
                    isExpanded = isToolbarExpanded,
                    onExpandedChange = { expanded ->
                        isToolbarExpanded = expanded
                        toolbarInteractionTick++
                    },
                    onSelectFeature = { feature ->
                        onSelectFeature(feature)
                        toolbarInteractionTick++
                    },
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight()
                .padding(end = 12.dp, bottom = 8.dp)
                .pointerInput(isToolbarExpanded) {
                    if (!isToolbarExpanded) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        isToolbarExpanded = false
                    }
                },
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

/**
 * Retractable & Expandable Gesture-Driven FloatingToolbar (Apple Dynamic Capsule fluidity
 * paired with Material 3 Expressive geometry, colors, and spring motion).
 *
 * - Retracted capsule state (`36.dp` height): compact minimal pill displaying ONLY the active
 *   workspace icon and the expansion chevron (`▴`). Tapping or swiping up expands the dock;
 *   swiping left/right switches workspaces directly.
 * - Expanded overlay state (`54.dp` height): overlaps the bottom of the keypad with symmetrical
 *   centering for all tab pills and the collapse indicator (`▾`), auto-retracting after 3 seconds
 *   of inactivity or immediately upon any touch outside the dock.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkspaceFloatingToolbar(
    activeFeature: CalculatorFeature,
    onSelectFeature: (CalculatorFeature) -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val density = LocalDensity.current

    var horizontalDragSum by remember { mutableFloatStateOf(0f) }
    var verticalDragSum by remember { mutableFloatStateOf(0f) }
    val scrubStepPx = remember(density) { with(density) { 46.dp.toPx() } }
    val verticalThresholdPx = remember(density) { with(density) { 18.dp.toPx() } }

    val features = CalculatorFeature.entries

    val toolbarHeight by animateDpAsState(
        targetValue = if (isExpanded) 54.dp else 36.dp,
        animationSpec = expressiveSpringSpec(),
        label = "floating_toolbar_height",
    )

    val expandDesc = stringResource(R.string.cd_toolbar_expand)
    val collapseDesc = stringResource(R.string.cd_toolbar_collapse)

    HorizontalFloatingToolbar(
        expanded = isExpanded,
        modifier = modifier
            .height(toolbarHeight)
            .animateContentSize(animationSpec = expressiveSpringSpec())
            .then(
                if (prefs.showKeyBorders) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = if (isExpanded) 0.45f else 0.25f,
                        ),
                        shape = PillShape,
                    )
                } else {
                    Modifier
                },
            )
            .pointerInput(activeFeature, isExpanded, prefs.hapticsEnabled) {
                detectHorizontalDragGestures(
                    onDragStart = { horizontalDragSum = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        horizontalDragSum += dragAmount
                        val stepCount = (horizontalDragSum / scrubStepPx).toInt()
                        if (stepCount != 0) {
                            horizontalDragSum -= stepCount * scrubStepPx
                            val curIdx = features.indexOf(activeFeature).coerceAtLeast(0)
                            val targetIdx = (curIdx + stepCount).coerceIn(0, features.lastIndex)
                            if (targetIdx != curIdx) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectFeature(features[targetIdx])
                            }
                        }
                    },
                )
            }
            .pointerInput(isExpanded, prefs.hapticsEnabled) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragSum = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        verticalDragSum += dragAmount
                        if (verticalDragSum <= -verticalThresholdPx && !isExpanded) {
                            change.consume()
                            onExpandedChange(true)
                            verticalDragSum = 0f
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        } else if (verticalDragSum >= verticalThresholdPx && isExpanded) {
                            change.consume()
                            onExpandedChange(false)
                            verticalDragSum = 0f
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                )
            },
        shape = PillShape,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = if (isExpanded) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(
            horizontal = if (isExpanded) 6.dp else 12.dp,
            vertical = if (isExpanded) 6.dp else 4.dp,
        ),
    ) {
        if (!isExpanded) {
            // Compact Retracted Pill: ONLY the active workspace icon and the expansion chevron
            val activeIcon = featureIconVector(activeFeature)
            val capsuleInteraction = remember { MutableInteractionSource() }
            val capsulePressed by capsuleInteraction.collectIsPressedAsState()

            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .expressivePressScale(
                        isPressed = capsulePressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .clip(PillShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = expandDesc
                    }
                    .clickable(
                        interactionSource = capsuleInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onExpandedChange(true)
                    }
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(
                    targetState = activeIcon,
                    transitionSpec = { expressiveContentTransform() },
                    label = "compact_capsule_icon",
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                }

                Icon(
                    imageVector = GeekulatorIcons.ChevronUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        } else {
            // Expanded Overlay Dock: symmetrically centered tabs and collapse button
            Row(
                modifier = Modifier.fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                features.forEach { feature ->
                    val isSelected = feature == activeFeature
                    val labelText = featureDisplayName(feature)
                    val iconVector = featureIconVector(feature)
                    val itemDescription = stringResource(R.string.workspace_preview_label, labelText)

                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()

                    val pillBg by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        label = "nav_pill_bg",
                    )
                    val pillContent by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "nav_pill_fg",
                    )

                    Row(
                        modifier = Modifier
                            .height(42.dp)
                            .sizeIn(minWidth = 42.dp)
                            .expressivePressScale(
                                isPressed = isPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(PillShape)
                            .background(pillBg)
                            .semantics {
                                role = Role.Tab
                                contentDescription = itemDescription
                            }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (isSelected) {
                                    onExpandedChange(false)
                                } else {
                                    onSelectFeature(feature)
                                }
                            }
                            .padding(
                                horizontal = if (isSelected) 14.dp else 11.dp,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = null,
                            tint = pillContent,
                            modifier = Modifier.size(19.dp),
                        )
                        AnimatedVisibility(
                            visible = isSelected,
                            enter = fadeIn() + expandHorizontally(animationSpec = expressiveSpringSpec()),
                            exit = fadeOut() + shrinkHorizontally(animationSpec = expressiveSpringSpec()),
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelLarge,
                                color = pillContent,
                            )
                        }
                    }
                }

                // Centered collapse button with mathematically centered ChevronDown vector
                val collapseInteraction = remember { MutableInteractionSource() }
                val collapsePressed by collapseInteraction.collectIsPressedAsState()
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .expressivePressScale(
                            isPressed = collapsePressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .semantics {
                            role = Role.Button
                            contentDescription = collapseDesc
                        }
                        .clickable(
                            interactionSource = collapseInteraction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onExpandedChange(false)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = GeekulatorIcons.ChevronDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun featureDisplayName(feature: CalculatorFeature): String = when (feature) {
    CalculatorFeature.EXPRESSION -> stringResource(R.string.nav_expression)
    CalculatorFeature.GRAPHING -> stringResource(R.string.nav_graphing)
    CalculatorFeature.MATRIX -> stringResource(R.string.nav_matrix)
    CalculatorFeature.STATISTICS -> stringResource(R.string.nav_statistics)
}

private fun featureIconVector(feature: CalculatorFeature) = when (feature) {
    CalculatorFeature.EXPRESSION -> GeekulatorIcons.Expression
    CalculatorFeature.GRAPHING -> GeekulatorIcons.Graphing
    CalculatorFeature.MATRIX -> GeekulatorIcons.Matrix
    CalculatorFeature.STATISTICS -> GeekulatorIcons.Statistics
}
