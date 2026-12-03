package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import com.geekulator.app.R
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.ResultDisclosureMode
import com.geekulator.app.domain.model.SymbolicAction
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.features.calculator.LocalizedError
import com.geekulator.app.ui.theme.ExpressionDisplayShape
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import com.geekulator.app.ui.theme.verticalCarouselEdgeItem
import kotlinx.coroutines.launch

private const val EQUALS_PREFIX = "= "

@Composable
fun selectDynamicExpressionTextStyle(length: Int): TextStyle {
    val typography = MaterialTheme.typography
    return when {
        length <= 14 -> typography.headlineLarge
        length <= 28 -> typography.headlineMedium
        else -> typography.titleLarge
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichMathEditor(
    expression: String,
    cursorPosition: Int,
    activeSlotRange: IntRange?,
    previewDisplay: String?,
    previewExactRational: String?,
    committedDisplay: String?,
    committedExactRational: String?,
    committedValue: CalcValue? = null,
    committedAlternateDisplay: String? = null,
    committedDisclosureMode: ResultDisclosureMode = ResultDisclosureMode.DEFAULT,
    error: LocalizedError?,
    errorSpan: IntRange?,
    angleUnit: AngleUnit,
    autocompleteSuggestions: List<MathAutocompleteCandidate>,
    argumentSlots: List<ArgumentSlotSpan>,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit = {},
    onConvertUnit: (String) -> Unit = {},
    onSymbolicAction: (SymbolicAction) -> Unit = {},
    onCycleAngleUnit: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    previewValue: CalcValue? = null,
    historyProgress: Float = 0f,
    historyEntries: List<Pair<String, String>> = emptyList(),
    onSelectHistoryEntry: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onCloseHistory: () -> Unit = {},
    onHistoryDragDelta: ((Float) -> Unit)? = null,
    onHistoryDragEnd: ((Float) -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val density = LocalDensity.current
    val scrubStepPx = remember(density) { with(density) { 18.dp.toPx() } }
    var dragAccumulatorPx by remember(expression) { mutableFloatStateOf(0f) }

    val formulaEditorDescription = stringResource(R.string.cd_formula_editor)
    val placeholderText = stringResource(R.string.expression_placeholder)
    val historyTitle = stringResource(R.string.history_sheet_title)
    val historyEmpty = stringResource(R.string.history_empty)
    val historyClear = stringResource(R.string.history_clear_all)
    val closeText = stringResource(R.string.action_close)
    val expressionStyle = selectDynamicExpressionTextStyle(expression.length)
    val verticalScrollState = rememberScrollState()

    val p = historyProgress.coerceIn(0f, 1f)
    val morphedBg = lerp(
        MaterialTheme.colorScheme.surfaceContainerLow,
        MaterialTheme.colorScheme.surfaceContainerHigh,
        p,
    )
    val morphedElevation = lerp(0.dp, 6.dp, p)
    val expressionAlpha = (1f - p * 2.15f).coerceIn(0f, 1f)
    val historyAlpha = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)

    // Coordinates vertical pull-down across the ENTIRE display (including the scrollable formula
    // area) and pull-up dismissal inside the morphed history list.
    val currentProgress by rememberUpdatedState(p)
    val currentDragDelta by rememberUpdatedState(onHistoryDragDelta)
    val currentDragEnd by rememberUpdatedState(onHistoryDragEnd)
    val morphNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val deltaCb = currentDragDelta ?: return Offset.Zero
                val dy = available.y
                val prog = currentProgress
                // While actively mid-morph, consume vertical drag to track finger 1:1
                if (prog > 0.001f && prog < 0.999f && dy != 0f) {
                    deltaCb(dy)
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val deltaCb = currentDragDelta ?: return Offset.Zero
                val dy = available.y
                val prog = currentProgress
                // Pull down from top of expression scroll -> morph display into history.
                // When fully expanded (prog >= 0.999f), return Offset.Zero so the LazyColumn
                // receives 100% of Android's native stretch overscroll spring at top and bottom.
                if (dy > 0f && prog < 0.999f) {
                    deltaCb(dy)
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val endCb = currentDragEnd ?: return Velocity.Zero
                val prog = currentProgress
                if (prog > 0.001f && prog < 0.999f) {
                    endCb(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val directDragModifier = if (onHistoryDragDelta != null) {
        Modifier
            .nestedScroll(morphNestedScroll)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        currentDragDelta?.invoke(dragAmount)
                    },
                    onDragEnd = { currentDragEnd?.invoke(0f) },
                    onDragCancel = { currentDragEnd?.invoke(0f) },
                )
            }
    } else {
        Modifier
    }

    // Expressive accent-tinted surface container that physically expands & morphs into History
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .expressiveContainer(
                shape = ExpressionDisplayShape,
                containerColor = morphedBg,
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.22f,
            )
            .then(directDragModifier),
        shape = ExpressionDisplayShape,
        color = morphedBg,
        tonalElevation = morphedElevation,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Layer 1: Expression Display (fades & drifts slightly as container morphs into History)
            if (p < 0.65f) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = expressionAlpha
                            translationY = p * 26f
                        }
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
            // Top Utility Row with animated Angle Unit Pill & Tonal Vector Icon Wells
            TopUtilityRow(
                angleUnit = angleUnit,
                onCycleAngleUnit = onCycleAngleUnit,
                onOpenHistory = onOpenHistory,
                onOpenVariables = onOpenVariables,
                onOpenSettings = onOpenSettings,
            )

            // Scrollable Formula Area with Horizontal Cursor Scrubbing, Animated Size & Slot Pills
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(verticalScrollState)
                    .animateContentSize(animationSpec = expressiveSpringSpec())
                    .semantics {
                        contentDescription = formulaEditorDescription
                    }
                    .pointerInput(expression, cursorPosition, prefs.hapticsEnabled) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumulatorPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumulatorPx += dragAmount
                                val deltaChars = (dragAccumulatorPx / scrubStepPx).toInt()
                                if (deltaChars != 0) {
                                    dragAccumulatorPx -= deltaChars * scrubStepPx
                                    val target = (cursorPosition + deltaChars)
                                        .coerceIn(0, expression.length)
                                    if (target != cursorPosition) {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                        }
                                        onCursorChange(target)
                                    }
                                }
                            },
                        )
                    },
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
            ) {
                val annotatedFormula = if (expression.isEmpty()) {
                    null
                } else {
                    buildFormulaAnnotatedString(
                        expression = expression,
                        cursorPosition = cursorPosition,
                        activeSlotRange = activeSlotRange,
                        errorSpan = errorSpan,
                    )
                }
                CursorEditableMathText(
                    text = expression,
                    annotatedText = annotatedFormula,
                    cursorPosition = cursorPosition,
                    onCursorChange = onCursorChange,
                    focused = historyProgress < 0.5f,
                    style = expressionStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    placeholder = placeholderText,
                    placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    textAlign = TextAlign.End,
                    maxLines = Int.MAX_VALUE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                )

                // Clickable legacy Argument Slot Pills ([expr], [var], [a], [b]) when present
                val legacySlots = remember(argumentSlots) {
                    argumentSlots.filter { it.token.isNotEmpty() }
                }
                AnimatedVisibility(
                    visible = legacySlots.isNotEmpty(),
                    enter = fadeIn() + scaleIn(initialScale = 0.90f),
                    exit = fadeOut() + scaleOut(targetScale = 0.90f),
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            legacySlots.forEach { slot ->
                                val isSelected = activeSlotRange == slot.range
                                val containerColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    label = "slot_pill_bg",
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    label = "slot_pill_fg",
                                )
                                val slotLabel = slot.token
                                Box(
                                    modifier = Modifier
                                        .expressiveContainer(
                                            shape = PillShape,
                                            containerColor = containerColor,
                                            drawBorder = prefs.showKeyBorders,
                                        )
                                        .clickable {
                                            if (prefs.hapticsEnabled) {
                                                haptic.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove,
                                                )
                                            }
                                            onSelectArgumentSlot(slot)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = slotLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Inline Function Autocomplete Suggestions
            AnimatedVisibility(
                visible = autocompleteSuggestions.isNotEmpty(),
                enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f),
            ) {
                val acScrollState = rememberScrollState()
                val acCarouselViewport = rememberCarouselViewportState()
                val acScope = rememberCoroutineScope()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .carouselViewport(acCarouselViewport)
                        .clip(PillShape)
                        .horizontalScroll(acScrollState)
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    autocompleteSuggestions.forEach { candidate ->
                        val signatureText = candidate.displaySignature
                        AssistChip(
                            onClick = {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                acScope.launch { acCarouselViewport.centerItem(acScrollState, signatureText) }
                                onApplyAutocomplete(candidate)
                            },
                            label = {
                                Text(
                                    text = signatureText,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            shape = PillShape,
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            border = null,
                            modifier = Modifier.carouselEdgeItem(
                                acScrollState,
                                acCarouselViewport,
                                itemKey = signatureText,
                            ),
                        )
                    }
                }
            }

            // Bottom Readout Area with mandatory AnimatedContent transitions
            ReadoutFooter(
                previewValue = previewValue,
                previewDisplay = previewDisplay,
                previewExactRational = previewExactRational,
                committedDisplay = committedDisplay,
                committedExactRational = committedExactRational,
                committedValue = committedValue,
                committedAlternateDisplay = committedAlternateDisplay,
                committedDisclosureMode = committedDisclosureMode,
                error = error,
                onSelectDisclosureMode = onSelectDisclosureMode,
                onConvertUnit = onConvertUnit,
                onSymbolicAction = onSymbolicAction,
            )
                }
            }

            // Layer 2: Morphed History Content (emerges smoothly as display stretches downward)
            if (p > 0.12f) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = historyAlpha
                            translationY = (1f - historyAlpha) * -22f
                        }
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 26.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = historyTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnimatedVisibility(
                                visible = historyEntries.isNotEmpty(),
                                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.86f),
                                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.86f),
                            ) {
                                TextButton(onClick = onClearHistory) {
                                    Text(text = historyClear)
                                }
                            }
                            TextButton(onClick = onCloseHistory) {
                                Text(text = closeText)
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = historyEntries.isEmpty(),
                        transitionSpec = {
                            (
                                fadeIn(tween(240)) + scaleIn(
                                    initialScale = 0.93f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                                ) togetherWith (
                                fadeOut(tween(180)) + scaleOut(
                                    targetScale = 0.90f,
                                    animationSpec = tween(180),
                                )
                                )
                        },
                        label = "history_clear_transition",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) { isEmpty ->
                        if (isEmpty) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = historyEmpty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            val historyListState = rememberLazyListState()
                            LazyColumn(
                                state = historyListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(20.dp)),
                                contentPadding = PaddingValues(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                itemsIndexed(
                                    items = historyEntries,
                                    key = { idx, (expr, res) -> "${idx}_${expr}_$res" },
                                ) { idx, (expr, result) ->
                                    val formattedResult = DisplayNumberFormatter.formatForDisplay(
                                        result,
                                        prefs.numberFormatStyle,
                                    )
                                    val entryText = "$expr = $formattedResult"
                                    val cardShape = ExpressiveShapeDefaults.byIndex(
                                        index = idx,
                                        size = historyEntries.size,
                                        outerCorner = 20.dp,
                                        innerCorner = 6.dp,
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        shape = cardShape,
                                        modifier = Modifier
                                            .verticalCarouselEdgeItem(historyListState, idx)
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .clickable {
                                                if (prefs.hapticsEnabled) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                                onSelectHistoryEntry(expr)
                                                onCloseHistory()
                                            },
                                    ) {
                                        Text(
                                            text = entryText,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Drag Handle anchored to the morphing container's bottom edge
            // Tap-to-close is enabled only when expanded (p > 0.5f) to avoid accidental opens.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(min = 20.dp)
                    .then(
                        if (p > 0.5f) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onCloseHistory,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 3.5.dp)
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = 0.28f + 0.16f * p,
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun TopUtilityRow(
    angleUnit: AngleUnit,
    onCycleAngleUnit: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode

    val angleLabel = when (angleUnit) {
        AngleUnit.RAD -> stringResource(R.string.angle_rad)
        AngleUnit.DEG -> stringResource(R.string.angle_deg)
        AngleUnit.GRAD -> stringResource(R.string.angle_grad)
    }
    val angleDesc = stringResource(R.string.cd_angle_unit, angleLabel)
    val historyDesc = stringResource(R.string.cd_history)
    val variablesDesc = stringResource(R.string.cd_saved_variables)
    val settingsDesc = stringResource(R.string.cd_settings)

    val angleInteraction = remember { MutableInteractionSource() }
    val anglePressed by angleInteraction.collectIsPressedAsState()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Expressive Angle Unit Pill with AnimatedContent label flip
        Row(
            modifier = Modifier
                .expressivePressScale(
                    isPressed = anglePressed,
                    pressedScale = bounce.pressedScale,
                    dampingRatio = bounce.dampingRatio,
                    stiffness = bounce.stiffness,
                )
                .expressiveContainer(
                    shape = PillShape,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    drawBorder = prefs.showKeyBorders,
                    borderAlpha = 0.24f,
                )
                .semantics {
                    contentDescription = angleDesc
                    role = Role.Button
                }
                .clickable(
                    interactionSource = angleInteraction,
                    indication = null,
                ) {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onCycleAngleUnit()
                }
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = angleLabel,
                transitionSpec = { expressiveContentTransform() },
                label = "angle_unit_anim",
            ) { targetLabel ->
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveUtilityIconButton(
                icon = GeekulatorIcons.History,
                contentDesc = historyDesc,
                onClick = onOpenHistory,
            )
            ExpressiveUtilityIconButton(
                icon = GeekulatorIcons.Variables,
                contentDesc = variablesDesc,
                onClick = onOpenVariables,
            )
            ExpressiveUtilityIconButton(
                icon = GeekulatorIcons.Settings,
                contentDesc = settingsDesc,
                onClick = onOpenSettings,
                emphasized = true,
            )
        }
    }
}

@Composable
fun WorkspaceSettingsButton(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        ExpressiveUtilityIconButton(
            icon = GeekulatorIcons.Settings,
            contentDesc = stringResource(R.string.cd_settings),
            onClick = onOpenSettings,
            emphasized = true,
        )
    }
}

@Composable
private fun ExpressiveUtilityIconButton(
    icon: ImageVector,
    contentDesc: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val bg = if (emphasized) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (emphasized) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .size(40.dp)
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = PillShape,
                containerColor = bg,
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.22f,
            )
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                if (prefs.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(19.dp),
        )
    }
}

private data class ReadoutFooterState(
    val previewValue: CalcValue?,
    val previewDisplay: String?,
    val previewExactRational: String?,
    val committedDisplay: String?,
    val committedExactRational: String?,
    val committedValue: CalcValue?,
    val committedAlternateDisplay: String?,
    val committedDisclosureMode: ResultDisclosureMode,
    val error: LocalizedError?,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReadoutFooter(
    previewValue: CalcValue?,
    previewDisplay: String?,
    previewExactRational: String?,
    committedDisplay: String?,
    committedExactRational: String?,
    committedValue: CalcValue?,
    committedAlternateDisplay: String?,
    committedDisclosureMode: ResultDisclosureMode,
    error: LocalizedError?,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit,
    onConvertUnit: (String) -> Unit,
    onSymbolicAction: (SymbolicAction) -> Unit,
) {
    val footerState = remember(
        previewValue,
        previewDisplay,
        previewExactRational,
        committedDisplay,
        committedExactRational,
        committedValue,
        committedAlternateDisplay,
        committedDisclosureMode,
        error,
    ) {
        ReadoutFooterState(
            previewValue = previewValue,
            previewDisplay = previewDisplay,
            previewExactRational = previewExactRational,
            committedDisplay = committedDisplay,
            committedExactRational = committedExactRational,
            committedValue = committedValue,
            committedAlternateDisplay = committedAlternateDisplay,
            committedDisclosureMode = committedDisclosureMode,
            error = error,
        )
    }

    AnimatedContent(
        targetState = footerState,
        transitionSpec = { expressiveContentTransform() },
        label = "readout_footer_anim",
        modifier = Modifier.fillMaxWidth(),
    ) { state ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
        ) {
            when {
                state.error != null -> {
                    val formattedError = if (state.error.formatArgs.isEmpty()) {
                        stringResource(state.error.messageRes)
                    } else {
                        stringResource(
                            state.error.messageRes,
                            *state.error.formatArgs.toTypedArray(),
                        )
                    }
                    Text(
                        text = formattedError,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                state.committedDisplay != null -> {
                    val numberStyle = LocalUserThemePreferences.current.numberFormatStyle
                    val boolCommitted = state.committedValue as? CalcValue.Boolean
                    val activeDisplay = when {
                        boolCommitted != null -> stringResource(
                            if (boolCommitted.value) R.string.boolean_true else R.string.boolean_false,
                        )

                        state.committedDisclosureMode == ResultDisclosureMode.PRIME_FACTORS &&
                            state.committedAlternateDisplay == null ->
                            stringResource(R.string.result_prime_unavailable)

                        state.committedValue is CalcValue.Symbolic ->
                            EQUALS_PREFIX + state.committedValue.pretty

                        state.committedAlternateDisplay != null ->
                            EQUALS_PREFIX + DisplayNumberFormatter.formatForDisplay(
                                state.committedAlternateDisplay,
                                numberStyle,
                            )

                        else -> EQUALS_PREFIX + DisplayNumberFormatter.formatForDisplay(
                            state.committedDisplay,
                            numberStyle,
                        )
                    }
                    val committedColor = when {
                        boolCommitted != null && !boolCommitted.value ->
                            MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = activeDisplay,
                            style = if (state.committedDisclosureMode == ResultDisclosureMode.PRIME_FACTORS &&
                                state.committedAlternateDisplay == null
                            ) {
                                MaterialTheme.typography.bodyLarge
                            } else {
                                MaterialTheme.typography.displaySmall
                            },
                            color = committedColor,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (boolCommitted == null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        ProgressiveDisclosureBar(
                            committedDisplay = state.committedDisplay,
                            committedExactRational = state.committedExactRational,
                            committedValue = state.committedValue,
                            disclosureMode = state.committedDisclosureMode,
                            onSelectDisclosureMode = onSelectDisclosureMode,
                            onConvertUnit = onConvertUnit,
                            onSymbolicAction = onSymbolicAction,
                        )
                    }
                }

                state.previewDisplay != null -> {
                    val numberStyle = LocalUserThemePreferences.current.numberFormatStyle
                    val boolPreview = state.previewValue as? CalcValue.Boolean
                    val previewText = if (boolPreview != null) {
                        EQUALS_PREFIX + stringResource(
                            if (boolPreview.value) R.string.boolean_true else R.string.boolean_false,
                        )
                    } else {
                        EQUALS_PREFIX + DisplayNumberFormatter.formatForDisplay(
                            state.previewDisplay,
                            numberStyle,
                        )
                    }
                    val previewColor = when {
                        boolPreview != null && boolPreview.value ->
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        boolPreview != null ->
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    }
                    SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.headlineSmall,
                            color = previewColor,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.previewExactRational != null &&
                        state.previewExactRational != state.previewDisplay
                    ) {
                        val exactPreviewText = stringResource(
                            R.string.action_exact_fraction,
                            state.previewExactRational,
                        )
                        SelectionContainer {
                            Text(
                                text = exactPreviewText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                    LivePreviewSuggestionRow(
                        previewValue = state.previewValue,
                        onSelectDisclosureMode = onSelectDisclosureMode,
                        onConvertUnit = onConvertUnit,
                        onSymbolicAction = onSymbolicAction,
                    )
                }

                else -> {
                    Spacer(modifier = Modifier.height(30.dp))
                }
            }
        }
    }
}

@Composable
private fun LivePreviewSuggestionRow(
    previewValue: CalcValue?,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit,
    onConvertUnit: (String) -> Unit,
    onSymbolicAction: (SymbolicAction) -> Unit,
) {
    if (previewValue == null) return

    when (previewValue) {
        is CalcValue.Scalar -> {
            val isFactorizableInt = previewValue.formatted.length >= 2 &&
                previewValue.formatted.all { it.isDigit() }
            if (!isFactorizableInt) return
            val factorsLabel = stringResource(R.string.action_prime_factors)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveSuggestionChip(
                    label = factorsLabel,
                    onClick = { onSelectDisclosureMode(ResultDisclosureMode.PRIME_FACTORS) },
                )
            }
        }

        is CalcValue.Symbolic -> {
            val diffLabel = stringResource(R.string.action_differentiate)
            val plotLabel = stringResource(R.string.action_plot_2d)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveSuggestionChip(
                    label = diffLabel,
                    onClick = { onSymbolicAction(SymbolicAction.DIFFERENTIATE) },
                )
                LiveSuggestionChip(
                    label = plotLabel,
                    onClick = { onSymbolicAction(SymbolicAction.PLOT_2D) },
                )
            }
        }

        is CalcValue.Complex -> {
            val polarLabel = stringResource(R.string.action_polar_form)
            val modulusLabel = stringResource(R.string.action_modulus)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveSuggestionChip(
                    label = modulusLabel,
                    onClick = { onSelectDisclosureMode(ResultDisclosureMode.MODULUS) },
                )
                LiveSuggestionChip(
                    label = polarLabel,
                    onClick = { onSelectDisclosureMode(ResultDisclosureMode.POLAR) },
                )
            }
        }

        is CalcValue.Quantity -> {
            val quickTarget = previewValue.compatibleUnits.firstOrNull { it != previewValue.unit }
                ?: return
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveSuggestionChip(
                    label = quickTarget,
                    onClick = { onConvertUnit(quickTarget) },
                )
            }
        }

        is CalcValue.Matrix -> Unit
        is CalcValue.Boolean -> Unit
    }
}

@Composable
private fun LiveSuggestionChip(
    label: String,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier = Modifier
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
            ) {
                if (prefs.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .padding(horizontal = 11.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProgressiveDisclosureBar(
    committedDisplay: String,
    committedExactRational: String?,
    committedValue: CalcValue?,
    disclosureMode: ResultDisclosureMode,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit,
    onConvertUnit: (String) -> Unit,
    onSymbolicAction: (SymbolicAction) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    // Progressive Disclosure Actions for EvalValue::Symbolic (Plot 2D, d/dx, Expand)
    if (committedValue is CalcValue.Symbolic) {
        val plotLabel = stringResource(R.string.action_plot_2d)
        val diffLabel = stringResource(R.string.action_differentiate)
        val expandLabel = stringResource(R.string.action_expand)
        val symbolicMenuDesc = stringResource(R.string.cd_symbolic_actions)

        val symScrollState = rememberScrollState()
        val symCarouselViewport = rememberCarouselViewportState()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .carouselViewport(symCarouselViewport)
                .clip(PillShape)
                .horizontalScroll(symScrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistChip(
                onClick = { onSymbolicAction(SymbolicAction.PLOT_2D) },
                label = { Text(text = plotLabel, style = MaterialTheme.typography.labelMedium) },
                shape = PillShape,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                border = null,
                modifier = Modifier.carouselEdgeItem(symScrollState, symCarouselViewport),
            )

            Box(modifier = Modifier.carouselEdgeItem(symScrollState, symCarouselViewport)) {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = { onSymbolicAction(SymbolicAction.DIFFERENTIATE) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Text(
                                text = diffLabel,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TonalTrailingButton(
                            checked = menuExpanded,
                            onCheckedChange = { menuExpanded = it },
                            modifier = Modifier.semantics {
                                contentDescription = symbolicMenuDesc
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = if (menuExpanded) {
                                    GeekulatorIcons.ChevronUp
                                } else {
                                    GeekulatorIcons.ChevronDown
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                )

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(text = diffLabel) },
                        onClick = {
                            menuExpanded = false
                            onSymbolicAction(SymbolicAction.DIFFERENTIATE)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = expandLabel) },
                        onClick = {
                            menuExpanded = false
                            onSymbolicAction(SymbolicAction.EXPAND)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = plotLabel) },
                        onClick = {
                            menuExpanded = false
                            onSymbolicAction(SymbolicAction.PLOT_2D)
                        },
                    )
                }
            }
        }
        return
    }

    // Clickable Unit Badge for EvalValue::Quantity with compatible unit conversion menu
    if (committedValue is CalcValue.Quantity) {
        val badgeDesc = stringResource(R.string.cd_unit_conversion_badge, committedValue.unit)
        val unitLabel = committedValue.unit
        val qtyScrollState = rememberScrollState()
        val qtyCarouselViewport = rememberCarouselViewportState()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .carouselViewport(qtyCarouselViewport)
                .clip(PillShape)
                .horizontalScroll(qtyScrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.carouselEdgeItem(qtyScrollState, qtyCarouselViewport)) {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = { menuExpanded = !menuExpanded },
                            modifier = Modifier.semantics {
                                contentDescription = badgeDesc
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        ) {
                            Text(
                                text = unitLabel,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TonalTrailingButton(
                            checked = menuExpanded,
                            onCheckedChange = { menuExpanded = it },
                            modifier = Modifier.semantics {
                                contentDescription = badgeDesc
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = if (menuExpanded) {
                                    GeekulatorIcons.ChevronUp
                                } else {
                                    GeekulatorIcons.ChevronDown
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                )

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    committedValue.compatibleUnits.forEach { targetUnit ->
                        val unitText = targetUnit
                        DropdownMenuItem(
                            text = { Text(text = unitText) },
                            onClick = {
                                menuExpanded = false
                                onConvertUnit(targetUnit)
                            },
                        )
                    }
                }
            }
        }
        return
    }

    val isComplex = committedValue is CalcValue.Complex
    val menuDesc = stringResource(R.string.cd_result_format_menu)

    val leadingLabel = when {
        isComplex && disclosureMode == ResultDisclosureMode.POLAR ->
            stringResource(R.string.action_rectangular_form)

        isComplex && disclosureMode == ResultDisclosureMode.MODULUS ->
            stringResource(R.string.action_modulus)

        isComplex ->
            stringResource(R.string.action_polar_form)

        disclosureMode == ResultDisclosureMode.SCIENTIFIC ->
            stringResource(R.string.action_scientific)

        disclosureMode == ResultDisclosureMode.ENGINEERING ->
            stringResource(R.string.action_engineering)

        disclosureMode == ResultDisclosureMode.PRIME_FACTORS ->
            stringResource(R.string.action_prime_factors)

        else ->
            stringResource(R.string.action_scientific)
    }

    val resScrollState = rememberScrollState()
    val resCarouselViewport = rememberCarouselViewportState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .carouselViewport(resCarouselViewport)
            .clip(PillShape)
            .horizontalScroll(resScrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (committedExactRational != null && committedExactRational != committedDisplay) {
            val exactChipText = stringResource(
                R.string.action_exact_fraction,
                committedExactRational,
            )
            Box(modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport)) {
                ResultMetadataPill(label = exactChipText, highlighted = true)
            }
        }

        if (!isComplex) {
            val engActive = disclosureMode == ResultDisclosureMode.ENGINEERING
            val engChipLabel = stringResource(R.string.action_engineering_short)
            Box(modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport)) {
                ResultMetadataPill(
                    label = engChipLabel,
                    highlighted = engActive,
                    onClick = {
                        onSelectDisclosureMode(
                            if (engActive) {
                                ResultDisclosureMode.DEFAULT
                            } else {
                                ResultDisclosureMode.ENGINEERING
                            },
                        )
                    },
                )
            }
        }

        Box(modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport)) {
            SplitButtonLayout(
                leadingButton = {
                    SplitButtonDefaults.TonalLeadingButton(
                        onClick = {
                            val next = when {
                                isComplex && disclosureMode == ResultDisclosureMode.POLAR ->
                                    ResultDisclosureMode.DEFAULT

                                isComplex -> ResultDisclosureMode.POLAR
                                disclosureMode == ResultDisclosureMode.DEFAULT ->
                                    ResultDisclosureMode.SCIENTIFIC

                                else -> ResultDisclosureMode.DEFAULT
                            }
                            onSelectDisclosureMode(next)
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Text(
                            text = leadingLabel,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                },
                trailingButton = {
                    SplitButtonDefaults.TonalTrailingButton(
                        checked = menuExpanded,
                        onCheckedChange = { menuExpanded = it },
                        modifier = Modifier.semantics {
                            contentDescription = menuDesc
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = if (menuExpanded) {
                                GeekulatorIcons.ChevronUp
                            } else {
                                GeekulatorIcons.ChevronDown
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                },
            )

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                if (isComplex) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rectangular_form)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.DEFAULT)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_polar_form)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.POLAR)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_modulus)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.MODULUS)
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_standard_format)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.DEFAULT)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_scientific)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.SCIENTIFIC)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_engineering)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.ENGINEERING)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_prime_factors)) },
                        onClick = {
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.PRIME_FACTORS)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultMetadataPill(
    label: String,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val bg = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(bg)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f),
                shape = PillShape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = if (onClick != null) 7.dp else 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
        )
    }
}

/**
 * Non-destructive [VisualTransformation] for natural mathematical syntax:
 * - Scales tall integral operators (`∫` at `1.25.em`)
 * - Softly dims structural template delimiters (`,`, `;`, `|`, trailing `dx`/`dt` differentials)
 * - Highlights empty template slot wells with subtle `surfaceContainerHighest` pill fills
 * - Highlights matching parentheses adjacent to [cursorPosition]
 *
 * Keeps a strict 1-to-1 [OffsetMapping.Identity] so the underlying plain-text expression is never altered.
 */
internal class MathFormulaVisualTransformation(
    private val cursorPosition: Int,
    private val emptySlotBg: Color,
    private val delimiterColor: Color,
    private val parenMatchColor: Color,
    private val parenMatchBg: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val n = raw.length
        val styled = buildAnnotatedString {
            append(raw)

            // 1. Scale tall integral sign and softly dim template delimiters
            var i = 0
            while (i < n) {
                when (val ch = raw[i]) {
                    '∫' -> {
                        addStyle(
                            style = SpanStyle(fontSize = 1.25.em, fontWeight = FontWeight.Normal),
                            start = i,
                            end = i + 1,
                        )
                    }

                    ',', ';', '|' -> {
                        addStyle(
                            style = SpanStyle(color = delimiterColor),
                            start = i,
                            end = i + 1,
                        )
                    }

                    'd' -> {
                        // Softly dim trailing differential (`dx`, `dt`, `du`, `dy`) inside integrals
                        if (i > 0 && raw[i - 1] == ' ' && i + 1 < n && raw[i + 1].isLetter() &&
                            (i + 2 == n || !raw[i + 2].isLetterOrDigit()) &&
                            raw.contains('∫')
                        ) {
                            addStyle(
                                style = SpanStyle(color = delimiterColor),
                                start = i,
                                end = i + 2,
                            )
                        }
                    }
                }
                i++
            }

            // 2. Highlight empty template slots with subtle surfaceContainerHighest well fills
            val emptySlots = MathSymbolCatalog.findEmptySlotPositions(raw)
            for (slotPos in emptySlots) {
                val wellStart = (slotPos - 1).coerceAtLeast(0)
                val wellEnd = (slotPos + 1).coerceAtMost(n)
                if (wellEnd > wellStart) {
                    addStyle(
                        style = SpanStyle(background = emptySlotBg),
                        start = wellStart,
                        end = wellEnd,
                    )
                }
            }

            // 3. Highlight matching parentheses adjacent to the cursor
            val matchedPair = findMatchingParenPair(raw, cursorPosition)
            if (matchedPair != null) {
                val (openIdx, closeIdx) = matchedPair
                val matchStyle = SpanStyle(
                    color = parenMatchColor,
                    background = parenMatchBg,
                    fontWeight = FontWeight.Bold,
                )
                addStyle(matchStyle, openIdx, openIdx + 1)
                addStyle(matchStyle, closeIdx, closeIdx + 1)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

internal fun findMatchingParenPair(expression: String, cursorPosition: Int): Pair<Int, Int>? {
    if (expression.isEmpty()) return null
    val candidateIndices = listOf(cursorPosition - 1, cursorPosition)
        .filter { it in expression.indices }
    for (idx in candidateIndices) {
        when (expression[idx]) {
            '(' -> {
                var depth = 0
                for (j in idx until expression.length) {
                    if (expression[j] == '(') depth++
                    else if (expression[j] == ')') {
                        depth--
                        if (depth == 0) return idx to j
                    }
                }
            }

            ')' -> {
                var depth = 0
                for (j in idx downTo 0) {
                    if (expression[j] == ')') depth++
                    else if (expression[j] == '(') {
                        depth--
                        if (depth == 0) return j to idx
                    }
                }
            }
        }
    }
    return null
}

@Composable
private fun buildFormulaAnnotatedString(
    expression: String,
    cursorPosition: Int,
    activeSlotRange: IntRange?,
    errorSpan: IntRange?,
): AnnotatedString {
    val errorColor = MaterialTheme.colorScheme.error
    val errorBg = MaterialTheme.colorScheme.errorContainer
    val slotColor = MaterialTheme.colorScheme.onPrimaryContainer
    val slotBg = MaterialTheme.colorScheme.primaryContainer
    val cursorColor = MaterialTheme.colorScheme.primary
    val emptySlotBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val delimiterColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
    val parenMatchColor = MaterialTheme.colorScheme.primary
    val parenMatchBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)

    val clampedCursor = cursorPosition.coerceIn(0, expression.length)
    val visualTransformation = remember(
        clampedCursor,
        emptySlotBg,
        delimiterColor,
        parenMatchColor,
        parenMatchBg,
    ) {
        MathFormulaVisualTransformation(
            cursorPosition = clampedCursor,
            emptySlotBg = emptySlotBg,
            delimiterColor = delimiterColor,
            parenMatchColor = parenMatchColor,
            parenMatchBg = parenMatchBg,
        )
    }
    val transformed = visualTransformation.filter(AnnotatedString(expression)).text

    return buildAnnotatedString {
        append(expression)

        // Apply all non-destructive VisualTransformation spans directly (1:1 index parity)
        for (span in transformed.spanStyles) {
            if (span.end > span.start && span.end <= expression.length) {
                addStyle(style = span.item, start = span.start, end = span.end)
            }
        }

        if (activeSlotRange != null) {
            val start = activeSlotRange.first.coerceIn(0, expression.length)
            val endExcl = (activeSlotRange.last + 1).coerceIn(start, expression.length)
            if (endExcl > start) {
                addStyle(
                    style = SpanStyle(
                        color = slotColor,
                        background = slotBg,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    start = start,
                    end = endExcl,
                )
            }
        }

        if (errorSpan != null) {
            val start = errorSpan.first.coerceIn(0, expression.length)
            val endExcl = (errorSpan.last + 1).coerceIn(start, expression.length)
            if (endExcl > start) {
                addStyle(
                    style = SpanStyle(
                        color = errorColor,
                        background = errorBg,
                        textDecoration = TextDecoration.Underline,
                    ),
                    start = start,
                    end = endExcl,
                )
            }
        }
    }
}
