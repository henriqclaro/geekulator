package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.ui.features.calculator.LocalizedError
import com.geekulator.app.ui.theme.ExpressionDisplayShape
import com.geekulator.app.ui.theme.PillShape

private const val CURSOR_GLYPH = "│"
private const val HISTORY_GLYPH = "⟲"
private const val VARIABLES_GLYPH = "𝑥"
private const val SETTINGS_GLYPH = "⚙"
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
    error: LocalizedError?,
    errorSpan: IntRange?,
    angleUnit: AngleUnit,
    autocompleteSuggestions: List<MathAutocompleteCandidate>,
    argumentSlots: List<ArgumentSlotSpan>,
    onCursorChange: (Int) -> Unit,
    onSelectArgumentSlot: (ArgumentSlotSpan) -> Unit,
    onApplyAutocomplete: (MathAutocompleteCandidate) -> Unit,
    onCycleAngleUnit: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVariables: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrubStepPx = remember(density) { with(density) { 18.dp.toPx() } }
    var dragAccumulatorPx by remember(expression) { mutableFloatStateOf(0f) }

    val formulaEditorDescription = stringResource(R.string.cd_formula_editor)
    val placeholderText = stringResource(R.string.expression_placeholder)
    val expressionStyle = selectDynamicExpressionTextStyle(expression.length)
    val verticalScrollState = rememberScrollState()

    // Borderless surfaceContainerLow container with 28.dp bottom corners & zero decorative status badges
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ExpressionDisplayShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Utility Row: only Angular Unit cycler, History, Saved Variables, and Settings
            TopUtilityRow(
                angleUnit = angleUnit,
                onCycleAngleUnit = onCycleAngleUnit,
                onOpenHistory = onOpenHistory,
                onOpenVariables = onOpenVariables,
                onOpenSettings = onOpenSettings,
            )

            // Scrollable Formula Area with Horizontal Cursor Scrubbing & Argument Slot Pills
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(verticalScrollState)
                    .semantics {
                        contentDescription = formulaEditorDescription
                    }
                    .pointerInput(expression, cursorPosition) {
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
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                        onCursorChange(target)
                                    }
                                }
                            },
                        )
                    },
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
            ) {
                if (expression.isEmpty()) {
                    Text(
                        text = placeholderText,
                        style = expressionStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    val annotatedFormula = buildFormulaAnnotatedString(
                        expression = expression,
                        cursorPosition = cursorPosition,
                        activeSlotRange = activeSlotRange,
                        errorSpan = errorSpan,
                    )
                    Text(
                        text = annotatedFormula,
                        style = expressionStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Clickable Argument Slot Pills ([expr], [var], [a], [b]) when present
                if (argumentSlots.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        argumentSlots.forEach { slot ->
                            val isSelected = activeSlotRange == slot.range
                            val containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                            val contentColor = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val slotLabel = slot.token
                            Box(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(containerColor)
                                    .clickable {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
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

            // Inline Function Autocomplete Suggestions
            AnimatedVisibility(visible = autocompleteSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    autocompleteSuggestions.forEach { candidate ->
                        val signatureText = candidate.displaySignature
                        AssistChip(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            border = null,
                        )
                    }
                }
            }

            // Bottom Readout Area: Quiet Error, Live Ghost Preview, or Committed Result Card
            ReadoutFooter(
                previewDisplay = previewDisplay,
                previewExactRational = previewExactRational,
                committedDisplay = committedDisplay,
                committedExactRational = committedExactRational,
                error = error,
            )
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
    val angleLabel = when (angleUnit) {
        AngleUnit.RAD -> stringResource(R.string.angle_rad)
        AngleUnit.DEG -> stringResource(R.string.angle_deg)
        AngleUnit.GRAD -> stringResource(R.string.angle_grad)
    }
    val angleDesc = stringResource(R.string.cd_angle_unit, angleLabel)
    val historyDesc = stringResource(R.string.cd_history)
    val variablesDesc = stringResource(R.string.cd_saved_variables)
    val settingsDesc = stringResource(R.string.cd_settings)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = onCycleAngleUnit,
            shape = PillShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            modifier = Modifier.semantics {
                contentDescription = angleDesc
                role = Role.Button
            },
        ) {
            Text(
                text = angleLabel,
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier.semantics { contentDescription = historyDesc },
            ) {
                Text(
                    text = HISTORY_GLYPH,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onOpenVariables,
                modifier = Modifier.semantics { contentDescription = variablesDesc },
            ) {
                Text(
                    text = VARIABLES_GLYPH,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.semantics { contentDescription = settingsDesc },
            ) {
                Text(
                    text = SETTINGS_GLYPH,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReadoutFooter(
    previewDisplay: String?,
    previewExactRational: String?,
    committedDisplay: String?,
    committedExactRational: String?,
    error: LocalizedError?,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
    ) {
        when {
            error != null -> {
                val formattedError = if (error.formatArgs.isEmpty()) {
                    stringResource(error.messageRes)
                } else {
                    stringResource(error.messageRes, *error.formatArgs.toTypedArray())
                }
                Text(
                    text = formattedError,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            committedDisplay != null -> {
                val committedText = EQUALS_PREFIX + committedDisplay
                Text(
                    text = committedText,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Type-Driven Result Card contextual actions (UI_ARCHITECTURE.md §3)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (committedExactRational != null && committedExactRational != committedDisplay) {
                        val exactChipText = stringResource(
                            R.string.action_exact_fraction,
                            committedExactRational,
                        )
                        ResultMetadataPill(label = exactChipText)
                    }
                    ResultMetadataPill(label = stringResource(R.string.action_scientific))
                    ResultMetadataPill(label = stringResource(R.string.action_prime_factors))
                }
            }

            previewDisplay != null -> {
                val previewText = EQUALS_PREFIX + previewDisplay
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (previewExactRational != null && previewExactRational != previewDisplay) {
                    val exactPreviewText = stringResource(
                        R.string.action_exact_fraction,
                        previewExactRational,
                    )
                    Text(
                        text = exactPreviewText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f),
                        textAlign = TextAlign.End,
                    )
                }
            }

            else -> {
                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun ResultMetadataPill(label: String) {
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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

    val clampedCursor = cursorPosition.coerceIn(0, expression.length)

    return buildAnnotatedString {
        val beforeCursor = expression.substring(0, clampedCursor)
        val afterCursor = expression.substring(clampedCursor)
        append(beforeCursor)
        pushStyle(SpanStyle(color = cursorColor, fontWeight = FontWeight.Bold))
        append(CURSOR_GLYPH)
        pop()
        append(afterCursor)

        fun mapIndex(rawIndex: Int): Int =
            if (rawIndex < clampedCursor) rawIndex else rawIndex + CURSOR_GLYPH.length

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
                    start = mapIndex(start),
                    end = mapIndex(endExcl),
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
                    start = mapIndex(start),
                    end = mapIndex(endExcl),
                )
            }
        }
    }
}
