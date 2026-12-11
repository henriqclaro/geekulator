package com.geekulator.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.SolutionStep
import com.geekulator.app.domain.model.StepRuleCode
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.features.formulas.MathFormulaView
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressivePressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@StringRes
internal fun stepRuleLabelRes(rule: StepRuleCode): Int = when (rule) {
    StepRuleCode.ORIGINAL_EXPRESSION -> R.string.step_rule_original
    StepRuleCode.EVALUATE_PARENTHESES -> R.string.step_rule_parentheses
    StepRuleCode.APPLY_FUNCTION -> R.string.step_rule_function
    StepRuleCode.APPLY_POWER -> R.string.step_rule_power
    StepRuleCode.MULTIPLY_DIVIDE -> R.string.step_rule_mul_div
    StepRuleCode.ADD_SUBTRACT -> R.string.step_rule_add_sub
    StepRuleCode.DERIVATIVE_CONSTANT_RULE -> R.string.step_rule_deriv_const
    StepRuleCode.DERIVATIVE_SUM_RULE -> R.string.step_rule_deriv_sum
    StepRuleCode.DERIVATIVE_POWER_RULE -> R.string.step_rule_deriv_power
    StepRuleCode.DERIVATIVE_PRODUCT_RULE -> R.string.step_rule_deriv_product
    StepRuleCode.DERIVATIVE_QUOTIENT_RULE -> R.string.step_rule_deriv_quotient
    StepRuleCode.DERIVATIVE_CHAIN_RULE -> R.string.step_rule_deriv_chain
    StepRuleCode.INTEGRAL_LINEARITY -> R.string.step_rule_int_linearity
    StepRuleCode.INTEGRAL_TABLE_RULE -> R.string.step_rule_int_table
    StepRuleCode.ADD_INTEGRATION_CONSTANT -> R.string.step_rule_int_constant
    StepRuleCode.SIMPLIFY -> R.string.step_rule_simplify
    StepRuleCode.ISOLATE_VARIABLE -> R.string.step_rule_isolate
    StepRuleCode.CONVERT_UNITS -> R.string.step_rule_convert_units
    StepRuleCode.SUBSTITUTE_VALUES -> R.string.step_rule_substitute
    StepRuleCode.FINAL_RESULT -> R.string.step_rule_final
}

internal fun formatStepsForClipboard(
    title: String,
    steps: List<SolutionStep>,
    ruleLabels: List<String>,
    numberFormatStyle: NumberFormatStyle,
): String = buildString {
    appendLine(title)
    steps.forEachIndexed { idx, step ->
        val label = ruleLabels.getOrElse(idx) { "" }
        val expr = DisplayNumberFormatter.formatForDisplay(step.expression, numberFormatStyle)
        appendLine("${idx + 1}. $label: $expr")
        if (!step.detail.isNullOrBlank()) {
            val det = DisplayNumberFormatter.formatForDisplay(step.detail, numberFormatStyle)
            appendLine("   ($det)")
        }
    }
}.trimEnd()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepByStepBottomSheet(
    steps: List<SolutionStep>,
    subtitle: String,
    onSendStepToInput: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val dismissAnimated: () -> Unit = {
        scope.launch {
            sheetState.hide()
            onDismiss()
        }
    }

    var studyMode by remember { mutableStateOf(false) }
    var revealedCount by remember(steps) { mutableIntStateOf(1) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val sheetTitle = stringResource(R.string.steps_sheet_title)
    val copiedLabel = stringResource(R.string.history_copied_feedback)
    val resolvedRuleLabels = steps.map { stringResource(stepRuleLabelRes(it.rule)) }
    val visibleCount = if (studyMode) revealedCount.coerceIn(1, steps.size.coerceAtLeast(1)) else steps.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = sheetTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = DisplayNumberFormatter.formatForDisplay(subtitle, prefs.numberFormatStyle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Horizontal segmented toggle: Show all / Step-by-step (Study Mode)
            if (steps.size > 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val modes = listOf(
                        false to stringResource(R.string.steps_mode_all),
                        true to stringResource(R.string.steps_mode_study),
                    )
                    modes.forEachIndexed { idx, (isStudy, label) ->
                        val selected = studyMode == isStudy
                        val shape = if (idx == 0) {
                            RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp, topEnd = 5.dp, bottomEnd = 5.dp)
                        } else {
                            RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 14.dp, bottomEnd = 14.dp)
                        }
                        val bg by animateColorAsState(
                            targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "steps_mode_bg_$idx",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "steps_mode_fg_$idx",
                        )
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        var pulse by remember { mutableStateOf(false) }
                        LaunchedEffect(pulse) {
                            if (pulse) {
                                delay(85L)
                                pulse = false
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .expressivePressScale(
                                    isPressed = pressed || pulse,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(shape)
                                .background(bg)
                                .clickable(interactionSource = interaction, indication = null) {
                                    pulse = true
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    studyMode = isStudy
                                    if (isStudy) revealedCount = 1
                                }
                                .padding(vertical = 8.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Timeline of steps
            if (steps.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.steps_empty_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                val listScroll = rememberScrollState()
                LaunchedEffect(visibleCount, studyMode) {
                    if (studyMode && visibleCount > 1) {
                        delay(80L)
                        listScroll.animateScrollTo(listScroll.maxValue)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .verticalScroll(listScroll),
                ) {
                    steps.forEachIndexed { idx, step ->
                        val isVisible = idx < visibleCount
                        val isFinal = step.rule == StepRuleCode.FINAL_RESULT || idx == steps.lastIndex
                        val cardShape = ExpressiveShapeDefaults.byIndex(
                            index = idx,
                            size = visibleCount.coerceAtLeast(1),
                            outerCorner = 20.dp,
                            innerCorner = 6.dp,
                        )
                        val canSend = onSendStepToInput != null &&
                            idx > 0 &&
                            step.rule != StepRuleCode.CONVERT_UNITS &&
                            step.rule != StepRuleCode.SUBSTITUTE_VALUES
                        val stepInteraction = remember { MutableInteractionSource() }
                        val stepPressed by stepInteraction.collectIsPressedAsState()

                        AnimatedVisibility(
                            visible = isVisible,
                            enter = fadeIn(tween(200)) + expandVertically(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                clip = true,
                            ),
                            exit = fadeOut(tween(130)) + shrinkVertically(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                clip = true,
                            ),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (idx > 0) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .expressivePressScale(
                                            isPressed = stepPressed && canSend,
                                            pressedScale = 0.98f,
                                            dampingRatio = bounce.dampingRatio,
                                            stiffness = bounce.stiffness,
                                        )
                                        .clip(cardShape)
                                        .background(
                                            if (isFinal) colors.primaryContainer else colors.surfaceContainer,
                                        )
                                        .clickable(
                                            enabled = canSend,
                                            interactionSource = stepInteraction,
                                            indication = null,
                                        ) {
                                            if (canSend && onSendStepToInput != null) {
                                                if (prefs.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                val sendExpr = step.expression
                                                    .replace("·", "*")
                                                    .removeSuffix("+ C")
                                                    .trim()
                                                scope.launch {
                                                    sheetState.hide()
                                                    onDismiss()
                                                    onSendStepToInput(sendExpr)
                                                }
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    // Numbered circular step badge
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isFinal) colors.primary else colors.secondaryContainer,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (isFinal) "=" else "${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isFinal) colors.onPrimary else colors.onSecondaryContainer,
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = resolvedRuleLabels[idx],
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = if (isFinal) colors.onPrimaryContainer else colors.primary,
                                        )
                                        val formattedExpr = DisplayNumberFormatter.formatForDisplay(
                                            step.expression,
                                            prefs.numberFormatStyle,
                                        )
                                        val visualTree = step.visual
                                        if (visualTree != null && visualTree.isNotEmpty) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                            ) {
                                                MathFormulaView(
                                                    tree = visualTree,
                                                    fallbackText = formattedExpr,
                                                    baseFontSize = if (isFinal) 19.sp else 17.sp,
                                                    textColor = if (isFinal) colors.onPrimaryContainer else colors.onSurface,
                                                    fontWeight = if (isFinal) FontWeight.SemiBold else FontWeight.Medium,
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = formattedExpr,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = if (isFinal) FontWeight.SemiBold else FontWeight.Medium,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = if (isFinal) colors.onPrimaryContainer else colors.onSurface,
                                            )
                                        }
                                        if (!step.detail.isNullOrBlank()) {
                                            Text(
                                                text = DisplayNumberFormatter.formatForDisplay(
                                                    step.detail,
                                                    prefs.numberFormatStyle,
                                                ),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = if (isFinal) {
                                                    colors.onPrimaryContainer.copy(alpha = 0.82f)
                                                } else {
                                                    colors.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }

                                    if (canSend) {
                                        Text(
                                            text = "↗",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isFinal) colors.onPrimaryContainer else colors.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Study Mode "Next step" button (animated)
            AnimatedVisibility(
                visible = studyMode && revealedCount < steps.size,
                enter = fadeIn(tween(180)) + expandVertically(clip = true),
                exit = fadeOut(tween(130)) + shrinkVertically(clip = true),
            ) {
                val nextInteraction = remember { MutableInteractionSource() }
                val nextPressed by nextInteraction.collectIsPressedAsState()
                var nextPulse by remember { mutableStateOf(false) }
                LaunchedEffect(nextPulse) {
                    if (nextPulse) {
                        delay(85L)
                        nextPulse = false
                    }
                }
                Button(
                    interactionSource = nextInteraction,
                    onClick = {
                        nextPulse = true
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        revealedCount = (revealedCount + 1).coerceAtMost(steps.size)
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .expressivePressScale(
                            isPressed = nextPressed || nextPulse,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.steps_next_button, revealedCount, steps.size),
                    )
                }
            }

            if (onSendStepToInput != null && steps.size > 1) {
                Text(
                    text = stringResource(R.string.steps_tap_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }

            // Footer: Copy steps + Done
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val copyInteraction = remember { MutableInteractionSource() }
                val copyPressed by copyInteraction.collectIsPressedAsState()
                var copyPulse by remember { mutableStateOf(false) }
                LaunchedEffect(copyPulse) {
                    if (copyPulse) {
                        delay(85L)
                        copyPulse = false
                    }
                }
                FilledTonalButton(
                    interactionSource = copyInteraction,
                    enabled = steps.isNotEmpty(),
                    onClick = {
                        copyPulse = true
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val text = formatStepsForClipboard(
                            title = sheetTitle,
                            steps = steps,
                            ruleLabels = resolvedRuleLabels,
                            numberFormatStyle = prefs.numberFormatStyle,
                        )
                        val mgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        mgr?.setPrimaryClip(ClipData.newPlainText(copiedLabel, text))
                        copiedFeedback = true
                        scope.launch {
                            delay(1400L)
                            copiedFeedback = false
                        }
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .weight(1f)
                        .expressivePressScale(
                            isPressed = copyPressed || copyPulse,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        ),
                ) {
                    AnimatedContent(
                        targetState = copiedFeedback,
                        transitionSpec = {
                            (fadeIn(tween(140)) + scaleIn(initialScale = 0.8f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.8f))
                        },
                        label = "steps_copy_feedback",
                    ) { copied ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (copied) GeekulatorIcons.Check else GeekulatorIcons.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (copied) {
                                    stringResource(R.string.history_copied_feedback)
                                } else {
                                    stringResource(R.string.steps_copy_button)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                val doneInteraction = remember { MutableInteractionSource() }
                val donePressed by doneInteraction.collectIsPressedAsState()
                FilledTonalButton(
                    interactionSource = doneInteraction,
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dismissAnimated()
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .weight(1f)
                        .expressivePressScale(
                            isPressed = donePressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        ),
                ) {
                    Text(text = stringResource(R.string.graph_done_editing))
                }
            }
        }
    }
}
