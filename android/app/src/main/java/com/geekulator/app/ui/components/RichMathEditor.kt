package com.geekulator.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.rememberTextMeasurer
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
import com.geekulator.app.domain.model.HistoryRecord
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
import kotlinx.coroutines.delay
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
    onSendCommittedResultToInput: () -> Unit = {},
    onCopyCommittedResultAsLatex: () -> Unit = {},
    onShowSteps: (() -> Unit)? = null,
    onCycleAngleUnit: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    previewValue: CalcValue? = null,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onPasteText: (String) -> Unit = {},
    historyProgress: Float = 0f,
    historyEntries: List<Pair<String, String>> = emptyList(),
    historyItems: List<HistoryRecord> = emptyList(),
    onSelectHistoryEntry: (String) -> Unit = {},
    onInsertHistoryResult: (String) -> Unit = {},
    onDeleteHistoryItem: (Long) -> Unit = {},
    onTogglePinHistoryItem: (Long) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onCloseHistory: () -> Unit = {},
    onHistoryDragDelta: ((Float) -> Unit)? = null,
    onHistoryDragEnd: ((Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val density = LocalDensity.current
    val scrubStepPx = remember(density) { with(density) { 18.dp.toPx() } }
    var dragAccumulatorPx by remember(expression) { mutableFloatStateOf(0f) }
    val resolvedHistoryItems = remember(historyItems, historyEntries) {
        if (historyItems.isNotEmpty()) {
            historyItems
        } else {
            historyEntries.mapIndexed { idx, (expr, res) ->
                HistoryRecord(
                    id = -(idx + 1L),
                    expression = expr,
                    resultDisplay = res,
                    timestampMs = 0L,
                    isPinned = false,
                )
            }
        }
    }
    var expandedHistoryId by remember { mutableStateOf<Long?>(null) }
    var historySearchQuery by remember { mutableStateOf("") }
    LaunchedEffect(historyProgress < 0.05f) {
        if (historyProgress < 0.05f) {
            expandedHistoryId = null
            historySearchQuery = ""
        }
    }
    val filteredHistoryItems = remember(resolvedHistoryItems, historySearchQuery) {
        val q = historySearchQuery.trim()
        if (q.isEmpty()) {
            resolvedHistoryItems
        } else {
            resolvedHistoryItems.filter { item ->
                item.expression.contains(q, ignoreCase = true) ||
                    item.resultDisplay.contains(q, ignoreCase = true)
            }
        }
    }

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

            // Scrollable Formula Area with Horizontal Overflow Indicators, Cursor Scrubbing & Slot Pills
            val inputScrollState = rememberScrollState()
            val inputFadeBg = MaterialTheme.colorScheme.surfaceContainerLow

            LaunchedEffect(expression, cursorPosition, inputScrollState.maxValue) {
                val maxScroll = inputScrollState.maxValue
                if (maxScroll > 0) {
                    val targetScroll = when {
                        cursorPosition >= expression.length -> maxScroll
                        cursorPosition <= 0 -> 0
                        expression.isNotEmpty() ->
                            ((cursorPosition.toFloat() / expression.length.toFloat()) * maxScroll)
                                .toInt()
                                .coerceIn(0, maxScroll)
                        else -> maxScroll
                    }
                    inputScrollState.scrollTo(targetScroll)
                }
            }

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
                                if (inputScrollState.maxValue > 0) return@detectHorizontalDragGestures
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(inputScrollState),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val ghostClosingParens = remember(expression) {
                            val missing = computeMissingClosingParens(expression)
                            if (missing > 0) ")".repeat(missing.coerceAtMost(6)) else ""
                        }
                        CursorEditableMathText(
                            text = expression,
                            annotatedText = annotatedFormula,
                            ghostSuffix = ghostClosingParens,
                            ghostSuffixColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                            cursorPosition = cursorPosition,
                            onCursorChange = onCursorChange,
                            focused = historyProgress < 0.5f,
                            style = expressionStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            placeholder = placeholderText,
                            placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            onLongPress = {
                                readClipboardText(context)?.let { pasted ->
                                    onPasteText(pasted)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = inputScrollState.canScrollBackward,
                        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 2 } +
                            scaleIn(
                                initialScale = 0.88f,
                                transformOrigin = TransformOrigin(0f, 0.5f),
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                            ),
                        exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(150, easing = FastOutSlowInEasing)) { -it / 2 } +
                            scaleOut(
                                targetScale = 0.88f,
                                transformOrigin = TransformOrigin(0f, 0.5f),
                                animationSpec = tween(150, easing = FastOutSlowInEasing),
                            ),
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to inputFadeBg,
                                            0.55f to inputFadeBg,
                                            0.78f to inputFadeBg.copy(alpha = 0.90f),
                                            1.0f to inputFadeBg.copy(alpha = 0f),
                                        ),
                                    ),
                                )
                                .padding(end = 18.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = "…",
                                style = expressionStyle,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = inputScrollState.canScrollForward,
                        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 2 } +
                            scaleIn(
                                initialScale = 0.88f,
                                transformOrigin = TransformOrigin(1f, 0.5f),
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                            ),
                        exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(150, easing = FastOutSlowInEasing)) { it / 2 } +
                            scaleOut(
                                targetScale = 0.88f,
                                transformOrigin = TransformOrigin(1f, 0.5f),
                                animationSpec = tween(150, easing = FastOutSlowInEasing),
                            ),
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to inputFadeBg.copy(alpha = 0f),
                                            0.22f to inputFadeBg.copy(alpha = 0.90f),
                                            0.45f to inputFadeBg,
                                            1.0f to inputFadeBg,
                                        ),
                                    ),
                                )
                                .padding(start = 18.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text(
                                text = "…",
                                style = expressionStyle,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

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
                expression = expression,
                previewValue = previewValue,
                previewDisplay = previewDisplay,
                previewExactRational = previewExactRational,
                committedDisplay = committedDisplay,
                committedExactRational = committedExactRational,
                committedValue = committedValue,
                committedAlternateDisplay = committedAlternateDisplay,
                committedDisclosureMode = committedDisclosureMode,
                error = error,
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = onUndo,
                onRedo = onRedo,
                onPasteText = onPasteText,
                onSelectDisclosureMode = onSelectDisclosureMode,
                onConvertUnit = onConvertUnit,
                onSymbolicAction = onSymbolicAction,
                onSendCommittedResultToInput = onSendCommittedResultToInput,
                onCopyCommittedResultAsLatex = onCopyCommittedResultAsLatex,
                onShowSteps = onShowSteps,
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
                                visible = resolvedHistoryItems.isNotEmpty(),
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

                    AnimatedVisibility(
                        visible = resolvedHistoryItems.isNotEmpty(),
                        enter = expandVertically() + fadeIn(tween(180)),
                        exit = shrinkVertically() + fadeOut(tween(140)),
                    ) {
                        OutlinedTextField(
                            value = historySearchQuery,
                            onValueChange = { historySearchQuery = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.history_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = GeekulatorIcons.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = {
                                AnimatedVisibility(
                                    visible = historySearchQuery.isNotEmpty(),
                                    enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.8f),
                                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f),
                                ) {
                                    IconButton(onClick = { historySearchQuery = "" }) {
                                        Icon(
                                            imageVector = GeekulatorIcons.Close,
                                            contentDescription = closeText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = PillShape,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        )
                    }

                    val historySearchEmpty = stringResource(R.string.history_search_empty)
                    AnimatedContent(
                        targetState = filteredHistoryItems.isEmpty() to historySearchQuery.isNotBlank(),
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
                    ) { (isEmpty, isSearching) ->
                        if (isEmpty) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (isSearching) historySearchEmpty else historyEmpty,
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
                                    items = filteredHistoryItems,
                                    key = { _, item -> item.id },
                                ) { idx, item ->
                                    val cardShape = ExpressiveShapeDefaults.byIndex(
                                        index = idx,
                                        size = filteredHistoryItems.size,
                                        outerCorner = 20.dp,
                                        innerCorner = 6.dp,
                                    )
                                    SwipeableHistoryCard(
                                        item = item,
                                        cardShape = cardShape,
                                        expanded = expandedHistoryId == item.id,
                                        onToggleExpand = {
                                            expandedHistoryId = if (expandedHistoryId == item.id) {
                                                null
                                            } else {
                                                item.id
                                            }
                                        },
                                        onReuseExpression = {
                                            expandedHistoryId = null
                                            onSelectHistoryEntry(item.expression)
                                            onCloseHistory()
                                        },
                                        onInsertResult = {
                                            expandedHistoryId = null
                                            onInsertHistoryResult(item.resultDisplay)
                                            onCloseHistory()
                                        },
                                        onTogglePin = { onTogglePinHistoryItem(item.id) },
                                        onDelete = {
                                            if (expandedHistoryId == item.id) {
                                                expandedHistoryId = null
                                            }
                                            onDeleteHistoryItem(item.id)
                                        },
                                        modifier = Modifier
                                            .animateItem(
                                                placementSpec = spring(
                                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                ),
                                            )
                                            .verticalCarouselEdgeItem(historyListState, idx),
                                    )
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
    expression: String,
    previewValue: CalcValue?,
    previewDisplay: String?,
    previewExactRational: String?,
    committedDisplay: String?,
    committedExactRational: String?,
    committedValue: CalcValue?,
    committedAlternateDisplay: String?,
    committedDisclosureMode: ResultDisclosureMode,
    error: LocalizedError?,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPasteText: (String) -> Unit,
    onSelectDisclosureMode: (ResultDisclosureMode) -> Unit,
    onConvertUnit: (String) -> Unit,
    onSymbolicAction: (SymbolicAction) -> Unit,
    onSendCommittedResultToInput: () -> Unit = {},
    onCopyCommittedResultAsLatex: () -> Unit = {},
    onShowSteps: (() -> Unit)? = null,
) {
    val prefs = LocalUserThemePreferences.current
    val numberStyle = prefs.numberFormatStyle
    val trueLabel = stringResource(R.string.boolean_true)
    val falseLabel = stringResource(R.string.boolean_false)

    val copyableText = remember(
        expression,
        committedDisplay,
        committedValue,
        committedAlternateDisplay,
        previewDisplay,
        previewValue,
        numberStyle,
        trueLabel,
        falseLabel,
    ) {
        when {
            committedDisplay != null -> {
                val boolVal = committedValue as? CalcValue.Boolean
                when {
                    boolVal != null -> if (boolVal.value) trueLabel else falseLabel
                    committedValue is CalcValue.Symbolic -> committedValue.pretty
                    committedAlternateDisplay != null -> DisplayNumberFormatter.formatForDisplay(
                        committedAlternateDisplay,
                        numberStyle,
                    )
                    else -> DisplayNumberFormatter.formatForDisplay(committedDisplay, numberStyle)
                }
            }
            previewDisplay != null -> {
                val boolVal = previewValue as? CalcValue.Boolean
                if (boolVal != null) {
                    if (boolVal.value) trueLabel else falseLabel
                } else {
                    DisplayNumberFormatter.formatForDisplay(previewDisplay, numberStyle)
                }
            }
            expression.isNotBlank() -> expression
            else -> null
        }
    }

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

    val footerKind = when {
        footerState.error != null -> 0 // ERROR
        footerState.committedDisplay != null &&
            footerState.committedDisclosureMode == ResultDisclosureMode.PRIME_FACTORS &&
            footerState.committedAlternateDisplay == null -> 1 // PRIME_FACTORS
        footerState.committedDisplay != null || footerState.previewDisplay != null -> 2 // UNIFIED RESULT (preview <-> committed morph)
        else -> 3 // EMPTY
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
    ) {
        AnimatedContent(
            targetState = footerKind,
            transitionSpec = {
                fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(140, easing = FastOutSlowInEasing))
            },
            label = "readout_footer_anim",
            modifier = Modifier.fillMaxWidth(),
        ) { kind ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
            ) {
                when (kind) {
                    0 -> {
                        val err = footerState.error
                        if (err != null) {
                            val formattedError = if (err.formatArgs.isEmpty()) {
                                stringResource(err.messageRes)
                            } else {
                                stringResource(
                                    err.messageRes,
                                    *err.formatArgs.toTypedArray(),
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
                    }

                    1 -> {
                        SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.result_prime_unavailable),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    2 -> {
                        val isCommitted = footerState.committedDisplay != null
                        val unifiedText = if (isCommitted) {
                            val boolCommitted = footerState.committedValue as? CalcValue.Boolean
                            when {
                                boolCommitted != null -> if (boolCommitted.value) trueLabel else falseLabel
                                footerState.committedValue is CalcValue.Symbolic ->
                                    EQUALS_PREFIX + footerState.committedValue.pretty
                                footerState.committedAlternateDisplay != null ->
                                    EQUALS_PREFIX + DisplayNumberFormatter.formatForDisplay(
                                        footerState.committedAlternateDisplay,
                                        numberStyle,
                                    )
                                else -> EQUALS_PREFIX + DisplayNumberFormatter.formatForDisplay(
                                    footerState.committedDisplay!!,
                                    numberStyle,
                                )
                            }
                        } else {
                            val boolPreview = footerState.previewValue as? CalcValue.Boolean
                            if (boolPreview != null) {
                                EQUALS_PREFIX + if (boolPreview.value) trueLabel else falseLabel
                            } else {
                                EQUALS_PREFIX + DisplayNumberFormatter.formatForDisplay(
                                    footerState.previewDisplay.orEmpty(),
                                    numberStyle,
                                )
                            }
                        }
                        val targetColor = if (isCommitted) {
                            val boolCommitted = footerState.committedValue as? CalcValue.Boolean
                            if (boolCommitted != null && !boolCommitted.value) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        } else {
                            val boolPreview = footerState.previewValue as? CalcValue.Boolean
                            when {
                                boolPreview != null && boolPreview.value ->
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                boolPreview != null ->
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            }
                        }

                        // Morph the exact same text element from preview (24sp -> 0.67x) to committed (36sp -> 1.0x)
                        val animatedScale by animateFloatAsState(
                            targetValue = if (isCommitted) 1f else (24f / 36f),
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            label = "result_morph_scale",
                        )
                        val animatedColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                            label = "result_morph_color",
                        )
                        val animatedHeight by animateDpAsState(
                            targetValue = if (isCommitted) 44.dp else 32.dp,
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            label = "result_morph_height",
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(animatedHeight),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            ScrollableSingleLineResultText(
                                text = unifiedText,
                                style = MaterialTheme.typography.displaySmall,
                                color = animatedColor,
                                fadeBackgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                maxInitialDecimals = if (isCommitted) {
                                    MAX_COMMITTED_VISIBLE_DECIMALS
                                } else {
                                    MAX_PREVIEW_VISIBLE_DECIMALS
                                },
                                visualScale = animatedScale,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        val showPreviewExact = !isCommitted &&
                            footerState.previewExactRational != null &&
                            footerState.previewExactRational != footerState.previewDisplay
                        AnimatedVisibility(
                            visible = showPreviewExact,
                            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                        ) {
                            val exactPreviewText = stringResource(
                                R.string.action_exact_fraction,
                                footerState.previewExactRational.orEmpty(),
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
                    }

                    else -> {
                        Spacer(modifier = Modifier.height(22.dp))
                    }
                }
            }
        }

        val showLeftActions = prefs.showUndoRedoButtons || prefs.showCopyPasteButtons
        val showCommittedDisclosure = error == null &&
            committedDisplay != null &&
            committedValue !is CalcValue.Boolean
        val showPreviewDisclosure = error == null &&
            committedDisplay == null &&
            previewDisplay != null &&
            previewValue != null

        AnimatedVisibility(
            visible = showLeftActions || showCommittedDisclosure || showPreviewDisclosure,
            enter = fadeIn(tween(160)) + expandVertically(expressiveSpringSpec()),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(150)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DisplayQuickActionsBar(
                    showUndoRedo = prefs.showUndoRedoButtons,
                    showCopyPaste = prefs.showCopyPasteButtons,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    copyableText = copyableText,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onPasteText = onPasteText,
                )

                val disclosureSlotKind = when {
                    showCommittedDisclosure -> 1
                    showPreviewDisclosure -> 2
                    else -> 0
                }
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    AnimatedContent(
                        targetState = disclosureSlotKind,
                        transitionSpec = {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                scaleIn(
                                    initialScale = 0.94f,
                                    transformOrigin = TransformOrigin(1f, 0.5f),
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                )) togetherWith fadeOut(tween(130, easing = FastOutSlowInEasing))
                        },
                        label = "result_disclosure_slot_anim",
                    ) { slotKind ->
                        when (slotKind) {
                            1 -> {
                                val committed = committedDisplay
                                if (committed != null) {
                                    ProgressiveDisclosureBar(
                                        committedDisplay = committed,
                                        committedExactRational = committedExactRational,
                                        committedValue = committedValue,
                                        disclosureMode = committedDisclosureMode,
                                        onSelectDisclosureMode = onSelectDisclosureMode,
                                        onConvertUnit = onConvertUnit,
                                        onSymbolicAction = onSymbolicAction,
                                        onSendCommittedResultToInput = onSendCommittedResultToInput,
                onCopyCommittedResultAsLatex = onCopyCommittedResultAsLatex,
                                        onShowSteps = onShowSteps,
                                    )
                                }
                            }
                            2 -> {
                                LivePreviewSuggestionRow(
                                    previewValue = previewValue,
                                    onSelectDisclosureMode = onSelectDisclosureMode,
                                    onConvertUnit = onConvertUnit,
                                    onSymbolicAction = onSymbolicAction,
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayQuickActionsBar(
    showUndoRedo: Boolean,
    showCopyPaste: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    copyableText: String?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPasteText: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var justCopied by remember { mutableStateOf(false) }

    val undoDesc = stringResource(R.string.cd_undo)
    val redoDesc = stringResource(R.string.cd_redo)
    val copyDesc = stringResource(R.string.cd_copy_result)
    val pasteDesc = stringResource(R.string.cd_paste_expression)
    val copiedLabel = stringResource(R.string.history_copied_feedback)

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = showUndoRedo,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f) + expandHorizontally(),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f) + shrinkHorizontally(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SymbolicDisplayActionButton(
                    icon = GeekulatorIcons.Undo,
                    contentDesc = undoDesc,
                    enabled = canUndo,
                    onClick = onUndo,
                )
                SymbolicDisplayActionButton(
                    icon = GeekulatorIcons.Redo,
                    contentDesc = redoDesc,
                    enabled = canRedo,
                    onClick = onRedo,
                )
            }
        }

        AnimatedVisibility(
            visible = showCopyPaste,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f) + expandHorizontally(),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f) + shrinkHorizontally(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SymbolicDisplayActionButton(
                    icon = if (justCopied) GeekulatorIcons.Check else GeekulatorIcons.ContentCopy,
                    contentDesc = if (justCopied) copiedLabel else copyDesc,
                    enabled = !copyableText.isNullOrBlank(),
                    highlighted = justCopied,
                    animateIconSwap = true,
                    onClick = {
                        val toCopy = copyableText ?: return@SymbolicDisplayActionButton
                        copyToClipboard(context, label = copiedLabel, text = toCopy)
                        justCopied = true
                        scope.launch {
                            delay(1400L)
                            justCopied = false
                        }
                    },
                )
                SymbolicDisplayActionButton(
                    icon = GeekulatorIcons.ContentPaste,
                    contentDesc = pasteDesc,
                    enabled = true,
                    onClick = {
                        readClipboardText(context)?.let { onPasteText(it) }
                    },
                )
            }
        }
    }
}

@Composable
private fun SymbolicDisplayActionButton(
    icon: ImageVector,
    contentDesc: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    animateIconSwap: Boolean = false,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetBg = when {
        highlighted -> MaterialTheme.colorScheme.primaryContainer
        enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
    }
    val targetFg = when {
        highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
    }
    val bg by animateColorAsState(targetValue = targetBg, label = "display_action_bg")
    val fg by animateColorAsState(targetValue = targetFg, label = "display_action_fg")

    Box(
        modifier = Modifier
            .size(34.dp)
            .expressivePressScale(
                isPressed = isPressed && enabled,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = PillShape,
                containerColor = bg,
                drawBorder = prefs.showKeyBorders && enabled,
                borderAlpha = if (highlighted) 0.35f else 0.20f,
            )
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
            .clickable(
                enabled = enabled,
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
        if (animateIconSwap) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f)) togetherWith
                        (fadeOut(tween(110)) + scaleOut(targetScale = 0.72f))
                },
                label = "display_action_icon_swap",
            ) { targetIcon ->
                Icon(
                    imageVector = targetIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SwipeableHistoryCard(
    item: HistoryRecord,
    cardShape: androidx.compose.ui.graphics.Shape,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onReuseExpression: () -> Unit,
    onInsertResult: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val formattedResult = remember(item.resultDisplay, prefs.numberFormatStyle) {
        DisplayNumberFormatter.formatForDisplay(item.resultDisplay, prefs.numberFormatStyle)
    }

    val swipeThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }
    val maxDragPx = remember(density) { with(density) { 148.dp.toPx() } }
    val offsetX = remember(item.id) { Animatable(0f) }
    var crossedThreshold by remember(item.id) { mutableStateOf(false) }

    val pinRotation by animateFloatAsState(
        targetValue = if (item.isPinned) -28f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "history_pin_rot",
    )
    val pinTint by animateColorAsState(
        targetValue = if (item.isPinned) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        },
        label = "history_pin_tint",
    )
    val cardBg by animateColorAsState(
        targetValue = if (item.isPinned) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "history_card_bg",
    )

    val pinDesc = stringResource(
        if (item.isPinned) R.string.cd_unpin_history else R.string.cd_pin_history,
    )
    val deleteDesc = stringResource(R.string.cd_delete_history)
    val reuseLabel = stringResource(R.string.action_reuse_expression)
    val insertResultLabel = stringResource(R.string.action_insert_result)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape),
    ) {
        // Swipe Action Background Layer
        val currentOffset = offsetX.value
        val swipingRight = currentOffset > 4f
        val swipingLeft = currentOffset < -4f
        if (swipingRight || swipingLeft) {
            val fraction = (kotlin.math.abs(currentOffset) / swipeThresholdPx).coerceIn(0f, 1f)
            val bgColor = if (swipingLeft) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
            val fgColor = if (swipingLeft) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor.copy(alpha = 0.35f + 0.65f * fraction))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (swipingLeft) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Icon(
                    imageVector = if (swipingLeft) {
                        GeekulatorIcons.Delete
                    } else {
                        GeekulatorIcons.SendToExpression
                    },
                    contentDescription = if (swipingLeft) deleteDesc else insertResultLabel,
                    tint = fgColor,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            val s = 0.72f + 0.34f * fraction
                            scaleX = s
                            scaleY = s
                        },
                )
            }
        }

        // Foreground Card
        Surface(
            color = cardBg,
            shape = cardShape,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .pointerInput(item.id, prefs.hapticsEnabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { crossedThreshold = false },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (offsetX.value + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                            val nowCrossed = kotlin.math.abs(next) >= swipeThresholdPx
                            if (nowCrossed && !crossedThreshold && prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            crossedThreshold = nowCrossed
                            scope.launch { offsetX.snapTo(next) }
                        },
                        onDragEnd = {
                            val finalX = offsetX.value
                            scope.launch {
                                when {
                                    finalX <= -swipeThresholdPx -> {
                                        offsetX.animateTo(
                                            targetValue = -maxDragPx * 2.5f,
                                            animationSpec = tween(170),
                                        )
                                        onDelete()
                                    }
                                    finalX >= swipeThresholdPx -> {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                        onInsertResult()
                                    }
                                    else -> {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                    )
                }
                .clickable {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onToggleExpand()
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.expression,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "$EQUALS_PREFIX$formattedResult",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(PillShape)
                            .semantics {
                                contentDescription = pinDesc
                                role = Role.Button
                            }
                            .clickable {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onTogglePin()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = GeekulatorIcons.Pin,
                            contentDescription = null,
                            tint = pinTint,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = pinRotation },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    ) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(110)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .clip(PillShape)
                                .clickable {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onReuseExpression()
                                },
                        ) {
                            Text(
                                text = reuseLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }

                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .clip(PillShape)
                                .clickable {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onInsertResult()
                                },
                        ) {
                            Text(
                                text = insertResultLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readClipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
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
    onSendCommittedResultToInput: () -> Unit = {},
    onCopyCommittedResultAsLatex: () -> Unit = {},
    onShowSteps: (() -> Unit)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalUserThemePreferences.current.hapticsEnabled
    val triggerMenuHaptic: () -> Unit = {
        if (hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Progressive Disclosure Actions for EvalValue::Symbolic (Send to input, Plot 2D, d/dx, Expand)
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
            Box(modifier = Modifier.carouselEdgeItem(symScrollState, symCarouselViewport)) {
                SendResultToInputButton(onClick = onSendCommittedResultToInput)
            }

            if (onShowSteps != null) {
                AssistChip(
                    onClick = {
                        triggerMenuHaptic()
                        onShowSteps()
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.action_show_steps),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    shape = PillShape,
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        labelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                    border = null,
                    modifier = Modifier.carouselEdgeItem(symScrollState, symCarouselViewport),
                )
            }

            AssistChip(
                onClick = {
                    triggerMenuHaptic()
                    onSymbolicAction(SymbolicAction.PLOT_2D)
                },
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
                            onClick = {
                                triggerMenuHaptic()
                                onSymbolicAction(SymbolicAction.DIFFERENTIATE)
                            },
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
                            onCheckedChange = {
                                triggerMenuHaptic()
                                menuExpanded = it
                            },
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
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSymbolicAction(SymbolicAction.DIFFERENTIATE)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = expandLabel) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSymbolicAction(SymbolicAction.EXPAND)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = plotLabel) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSymbolicAction(SymbolicAction.PLOT_2D)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.action_copy_latex)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onCopyCommittedResultAsLatex()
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
                SendResultToInputButton(onClick = onSendCommittedResultToInput)
            }

            if (onShowSteps != null) {
                AssistChip(
                    onClick = {
                        triggerMenuHaptic()
                        onShowSteps()
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.action_show_steps),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    shape = PillShape,
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    border = null,
                    modifier = Modifier.carouselEdgeItem(qtyScrollState, qtyCarouselViewport),
                )
            }

            Box(modifier = Modifier.carouselEdgeItem(qtyScrollState, qtyCarouselViewport)) {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = {
                                triggerMenuHaptic()
                                menuExpanded = !menuExpanded
                            },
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
                            onCheckedChange = {
                                triggerMenuHaptic()
                                menuExpanded = it
                            },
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
                                triggerMenuHaptic()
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
    val isNonIntegerScalar = committedValue is CalcValue.Scalar &&
        (committedDisplay.contains('.') ||
            committedDisplay.contains(',') ||
            committedDisplay.contains('e', ignoreCase = true) ||
            committedDisplay.contains("×10"))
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

        disclosureMode == ResultDisclosureMode.ROUND ->
            stringResource(R.string.action_round)

        disclosureMode == ResultDisclosureMode.CEIL ->
            stringResource(R.string.action_ceil)

        disclosureMode == ResultDisclosureMode.FLOOR ->
            stringResource(R.string.action_floor)

        isNonIntegerScalar ->
            stringResource(R.string.action_round)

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
        Box(modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport)) {
            SendResultToInputButton(onClick = onSendCommittedResultToInput)
        }

        if (onShowSteps != null) {
            AssistChip(
                onClick = {
                    triggerMenuHaptic()
                    onShowSteps()
                },
                label = {
                    Text(
                        text = stringResource(R.string.action_show_steps),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                shape = PillShape,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                border = null,
                modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport),
            )
        }

        if (committedExactRational != null && committedExactRational != committedDisplay) {
            val exactChipText = stringResource(
                R.string.action_exact_fraction,
                committedExactRational,
            )
            Box(modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport)) {
                ResultMetadataPill(label = exactChipText, highlighted = true)
            }
        }

        Box(modifier = Modifier.carouselEdgeItem(resScrollState, resCarouselViewport)) {
            SplitButtonLayout(
                leadingButton = {
                    SplitButtonDefaults.TonalLeadingButton(
                        onClick = {
                            triggerMenuHaptic()
                            val next = when {
                                isComplex && disclosureMode == ResultDisclosureMode.POLAR ->
                                    ResultDisclosureMode.DEFAULT

                                isComplex -> ResultDisclosureMode.POLAR
                                disclosureMode == ResultDisclosureMode.DEFAULT && isNonIntegerScalar ->
                                    ResultDisclosureMode.ROUND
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
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.DEFAULT)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_polar_form)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.POLAR)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_modulus)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.MODULUS)
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_standard_format)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.DEFAULT)
                        },
                    )
                    if (isNonIntegerScalar) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_round),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                            onClick = {
                                triggerMenuHaptic()
                                menuExpanded = false
                                onSelectDisclosureMode(ResultDisclosureMode.ROUND)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_ceil)) },
                            onClick = {
                                triggerMenuHaptic()
                                menuExpanded = false
                                onSelectDisclosureMode(ResultDisclosureMode.CEIL)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_floor)) },
                            onClick = {
                                triggerMenuHaptic()
                                menuExpanded = false
                                onSelectDisclosureMode(ResultDisclosureMode.FLOOR)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_scientific)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.SCIENTIFIC)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_engineering)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.ENGINEERING)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_prime_factors)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onSelectDisclosureMode(ResultDisclosureMode.PRIME_FACTORS)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_copy_latex)) },
                        onClick = {
                            triggerMenuHaptic()
                            menuExpanded = false
                            onCopyCommittedResultAsLatex()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SendResultToInputButton(
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val desc = stringResource(R.string.cd_send_result_to_input)

    Box(
        modifier = Modifier
            .size(34.dp)
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics {
                role = Role.Button
                contentDescription = desc
            }
            .clickable(
                interactionSource = interaction,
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
            imageVector = GeekulatorIcons.SendToInput,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp),
        )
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

private const val MAX_PREVIEW_VISIBLE_DECIMALS = 14
private const val MAX_COMMITTED_VISIBLE_DECIMALS = 12

/**
 * Purely visual string inspection for single-line decimal presentation:
 * if [text] is a plain decimal number with more than [maxDecimals] fractional digits, returns the
 * prefix up to that fractional digit so extra digits sit right past the right edge
 * and reveal smoothly on horizontal drag.
 */
private fun extractVisibleDecimalPrefix(text: String, maxDecimals: Int): String? {
    val body = text.trim()
    val afterPrefix = body.removePrefix(EQUALS_PREFIX)
    if (afterPrefix.any { it == 'e' || it == 'E' || it == '×' || it == '/' || it == 'i' || it == '∠' || it == ' ' }) {
        return null
    }
    val sepIdx = maxOf(body.lastIndexOf('.'), body.lastIndexOf(','))
    if (sepIdx < 0) return null
    val frac = body.substring(sepIdx + 1)
    if (frac.length <= maxDecimals || !frac.all { it.isDigit() }) return null
    return body.substring(0, sepIdx + 1 + maxDecimals)
}

/**
 * Splits a scientific/engineering formatted display string into `(mantissa, exponentSuffix)`
 * so the exponent suffix (e.g. `×10⁻³` or `e-3`) stays permanently pinned on the right
 * while a long mantissa scrolls horizontally.
 */
private fun splitExponentSuffix(text: String): Pair<String, String?> {
    val trimmed = text.trim()
    val mulIdx = trimmed.lastIndexOf("×10")
    if (mulIdx > 0) {
        return trimmed.substring(0, mulIdx).trimEnd() to trimmed.substring(mulIdx)
    }
    val spacedMulIdx = trimmed.lastIndexOf("× 10")
    if (spacedMulIdx > 0) {
        return trimmed.substring(0, spacedMulIdx).trimEnd() to trimmed.substring(spacedMulIdx)
    }
    val afterPrefix = trimmed.removePrefix(EQUALS_PREFIX)
    val eIdx = maxOf(afterPrefix.lastIndexOf('e'), afterPrefix.lastIndexOf('E'))
    if (eIdx > 0 && eIdx < afterPrefix.lastIndex) {
        val tail = afterPrefix.substring(eIdx + 1)
        val digits = tail.removePrefix("+").removePrefix("-").removePrefix("−")
        if (digits.isNotEmpty() && digits.all { it.isDigit() }) {
            val fullIdx = trimmed.length - afterPrefix.length + eIdx
            return trimmed.substring(0, fullIdx) to trimmed.substring(fullIdx)
        }
    }
    return trimmed to null
}

@Composable
private fun ScrollableSingleLineResultText(
    text: String,
    style: TextStyle,
    color: Color,
    fadeBackgroundColor: Color,
    maxInitialDecimals: Int,
    modifier: Modifier = Modifier,
    visualScale: Float = 1f,
) {
    val scrollState = rememberScrollState()
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val (mantissaText, exponentSuffix) = remember(text) { splitExponentSuffix(text) }
    val visiblePrefix = remember(mantissaText, maxInitialDecimals) {
        extractVisibleDecimalPrefix(mantissaText, maxInitialDecimals)
    }

    LaunchedEffect(text) {
        scrollState.scrollTo(0)
    }

    // Apply visualScale to the outer Row containing BOTH the scrollable mantissa + both
    // ellipsis overlays + any pinned exponent suffix, so start/end indicators always hug
    // the exact visual bounds of the text (including at 0.67x preview scale).
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = visualScale
                scaleY = visualScale
                transformOrigin = TransformOrigin(1f, 0.5f)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val showStartEllipsis = scrollState.canScrollBackward
            val showEndEllipsis = scrollState.canScrollForward
            val ellipsisReservePx = remember(style) {
                textMeasurer.measure("…", style = style, maxLines = 1, softWrap = false).size.width
            }
            val targetLeadingSpacerDp = remember(visiblePrefix, style, maxWidth, density, ellipsisReservePx) {
                if (visiblePrefix == null) {
                    0.dp
                } else {
                    val prefixWidthPx = textMeasurer.measure(
                        text = visiblePrefix,
                        style = style,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width + ellipsisReservePx + with(density) { 4.dp.roundToPx() }
                    val viewportPx = with(density) { maxWidth.roundToPx() }
                    val gapPx = (viewportPx - prefixWidthPx).coerceAtLeast(0)
                    with(density) { gapPx.toDp() }
                }
            }
            val leadingSpacerDp by animateDpAsState(
                targetValue = targetLeadingSpacerDp,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "result_leading_spacer",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = if (visiblePrefix == null) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingSpacerDp > 0.dp) {
                    Spacer(modifier = Modifier.width(leadingSpacerDp))
                }
                SelectionContainer {
                    Text(
                        text = mantissaText,
                        style = style,
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (visiblePrefix != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }

            val isPreviewScaled = visualScale < 0.99f
            androidx.compose.animation.AnimatedVisibility(
                visible = showStartEllipsis,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 2 } +
                    scaleIn(
                        initialScale = 0.88f,
                        transformOrigin = TransformOrigin(0f, 0.5f),
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                    ),
                exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { -it / 2 } +
                    scaleOut(
                        targetScale = 0.88f,
                        transformOrigin = TransformOrigin(0f, 0.5f),
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                    ),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer {
                        if (isPreviewScaled) {
                            translationX = -3.dp.toPx()
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to fadeBackgroundColor,
                                    0.55f to fadeBackgroundColor,
                                    0.78f to fadeBackgroundColor.copy(alpha = 0.90f),
                                    1.0f to fadeBackgroundColor.copy(alpha = 0f),
                                ),
                            ),
                        )
                        .padding(start = if (isPreviewScaled) 3.dp else 0.dp, end = 18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "…",
                        style = style,
                        color = color.copy(alpha = 0.85f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showEndEllipsis,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 2 } +
                    scaleIn(
                        initialScale = 0.88f,
                        transformOrigin = TransformOrigin(1f, 0.5f),
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                    ),
                exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { it / 2 } +
                    scaleOut(
                        targetScale = 0.88f,
                        transformOrigin = TransformOrigin(1f, 0.5f),
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                    ),
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    fadeBackgroundColor.copy(alpha = 0f),
                                    fadeBackgroundColor.copy(alpha = 0.92f),
                                    fadeBackgroundColor,
                                ),
                            ),
                        )
                        .padding(start = 18.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = "…",
                        style = style,
                        color = color.copy(alpha = 0.85f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        if (exponentSuffix != null) {
            SelectionContainer {
                Text(
                    text = exponentSuffix,
                    style = style,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
    }
}
