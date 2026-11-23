package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import kotlinx.coroutines.launch

private enum class DerivativeFieldFocus {
    FUNCTION,
    POINT,
}

private val DERIVATIVE_VARS = listOf("x", "t", "y", "u")
private val DERIVATIVE_QUICK_POINTS = listOf("0", "1", "π", "-1", "2")

/**
 * Formats the composed derivative into canonical natural inline notation:
 * - Symbolic: `d/d<var>(<expr>)`
 * - Point derivative: `d/d<var>(<expr>) | <var> = <point>`
 */
fun formatComposedDerivative(
    functionExpr: String,
    variable: String,
    evaluationPoint: String,
    isSymbolic: Boolean,
): String {
    val cleanVar = variable.ifBlank { "x" }
    val cleanFn = functionExpr.trim()
    val cleanPt = evaluationPoint.trim()
    return if (isSymbolic) {
        "d/d$cleanVar($cleanFn)"
    } else {
        "d/d$cleanVar($cleanFn) | $cleanVar = $cleanPt"
    }
}

/**
 * Dedicated Derivative Composer Panel matching the layout and rhythm of [IntegralBuilderPanel]:
 * 1. Header Row (`d/dx` badge, title, Close)
 * 2. Function Section (`f(x)` input + tappable `dx` variable pill)
 * 3. Evaluation Point Section (collapsible card with quick point chips `0`, `1`, `π`, `-1`, `2`)
 * 4. Symbolic Toggle (`Checkbox` smoothly collapsing the point card via `expressiveSpringSpec(0.78f)`)
 * 5. Shared Docked Compact Math Keypad with `f(x)` catalog shortcut & primary Insert pill
 */
@Composable
fun DerivativeBuilderPanel(
    onConfirmInsert: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialSymbolic: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode

    var functionExpr by rememberSaveable { mutableStateOf("") }
    var functionCursor by rememberSaveable { mutableStateOf(0) }
    var variable by rememberSaveable { mutableStateOf("x") }
    var evaluationPoint by rememberSaveable { mutableStateOf("0") }
    var pointCursor by rememberSaveable { mutableStateOf(1) }
    var isSymbolic by rememberSaveable { mutableStateOf(initialSymbolic) }
    var activeField by rememberSaveable { mutableStateOf(DerivativeFieldFocus.FUNCTION) }
    var showCatalogSheet by rememberSaveable { mutableStateOf(false) }

    fun appendToActive(token: String) {
        val (clean, _) = unpackCursorTemplate(token)
        when (activeField) {
            DerivativeFieldFocus.FUNCTION -> {
                val (updated, pos) = insertAtCursor(functionExpr, functionCursor, clean)
                functionExpr = updated
                functionCursor = pos
            }
            DerivativeFieldFocus.POINT -> {
                val (updated, pos) = insertAtCursor(evaluationPoint, pointCursor, clean)
                evaluationPoint = updated
                pointCursor = pos
            }
        }
    }

    fun backspaceActive() {
        when (activeField) {
            DerivativeFieldFocus.FUNCTION -> {
                val (updated, pos) = deleteAtCursor(functionExpr, functionCursor)
                functionExpr = updated
                functionCursor = pos
            }
            DerivativeFieldFocus.POINT -> {
                val (updated, pos) = deleteAtCursor(evaluationPoint, pointCursor)
                evaluationPoint = updated
                pointCursor = pos
            }
        }
    }

    fun clearActive() {
        when (activeField) {
            DerivativeFieldFocus.FUNCTION -> {
                functionExpr = ""
                functionCursor = 0
            }
            DerivativeFieldFocus.POINT -> {
                evaluationPoint = ""
                pointCursor = 0
            }
        }
    }

    val titleText = stringResource(R.string.derivative_builder_title)
    val functionHeading = stringResource(R.string.integral_section_function)
    val functionPlaceholder = stringResource(R.string.integral_function_placeholder)
    val pointSectionHeading = stringResource(R.string.derivative_section_point)
    val pointRowLabel = stringResource(R.string.derivative_point_label, variable)
    val symbolicLabel = stringResource(R.string.derivative_symbolic_label)
    val insertLabel = stringResource(R.string.integral_action_insert)
    val closeDesc = stringResource(R.string.cd_derivative_close)
    val varDesc = stringResource(R.string.cd_derivative_variable, variable)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerLow.copy(alpha = 0.85f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "d/d",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.onSurface,
                        )
                    }

                    val closeInteraction = remember { MutableInteractionSource() }
                    val closePressed by closeInteraction.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .expressivePressScale(
                                isPressed = closePressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .semantics {
                                role = Role.Button
                                contentDescription = closeDesc
                            }
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "×",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Function Section + Tappable Differential Variable Chip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fnFocused = activeField == DerivativeFieldFocus.FUNCTION
                    val fnBorderColor by animateColorAsState(
                        targetValue = if (fnFocused) colors.primary else colors.outlineVariant.copy(alpha = 0.28f),
                        animationSpec = tween(160),
                        label = "deriv_fn_border",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surfaceContainer)
                            .border(
                                width = if (fnFocused) 1.5.dp else 1.dp,
                                color = fnBorderColor,
                                shape = RoundedCornerShape(20.dp),
                            )
                            .clickable { activeField = DerivativeFieldFocus.FUNCTION }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = functionHeading,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (fnFocused) colors.primary else colors.onSurfaceVariant,
                        )
                        CursorEditableMathText(
                            text = functionExpr,
                            cursorPosition = functionCursor,
                            onCursorChange = { functionCursor = it },
                            focused = fnFocused,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.onSurface,
                            placeholder = functionPlaceholder,
                            placeholderColor = colors.onSurfaceVariant.copy(alpha = 0.50f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTapContainer = { activeField = DerivativeFieldFocus.FUNCTION },
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp),
                        )
                    }

                    val varInteraction = remember { MutableInteractionSource() }
                    val varPressed by varInteraction.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                            .expressivePressScale(
                                isPressed = varPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .expressiveContainer(
                                shape = PillShape,
                                containerColor = colors.secondaryContainer,
                                drawBorder = prefs.showKeyBorders,
                            )
                            .semantics {
                                role = Role.Button
                                contentDescription = varDesc
                            }
                            .clickable(
                                interactionSource = varInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                val nextIdx = (DERIVATIVE_VARS.indexOf(variable) + 1) %
                                    DERIVATIVE_VARS.size
                                variable = DERIVATIVE_VARS[nextIdx]
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = "d$variable",
                            transitionSpec = { expressiveContentTransform() },
                            label = "deriv_diff_var_anim",
                        ) { diffText ->
                            Text(
                                text = diffText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.onSecondaryContainer,
                            )
                        }
                    }
                }

                // 3. Collapsible Evaluation Point Section (spacing inside AnimatedVisibility)
                AnimatedVisibility(
                    visible = !isSymbolic,
                    enter = fadeIn(tween(150)) + expandVertically(
                        animationSpec = expressiveSpringSpec<IntSize>(dampingRatio = 0.78f),
                    ),
                    exit = fadeOut(tween(110)) + shrinkVertically(
                        animationSpec = expressiveSpringSpec<IntSize>(dampingRatio = 0.78f),
                    ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = pointSectionHeading,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                            val pointsScrollState = rememberScrollState()
                            val pointsCarouselViewport = rememberCarouselViewportState()
                            val pointsScope = rememberCoroutineScope()

                            Row(
                                modifier = Modifier
                                    .carouselViewport(pointsCarouselViewport)
                                    .clip(PillShape)
                                    .horizontalScroll(pointsScrollState),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                DERIVATIVE_QUICK_POINTS.forEach { pt ->
                                    Box(
                                        modifier = Modifier
                                            .carouselEdgeItem(
                                                pointsScrollState,
                                                pointsCarouselViewport,
                                                itemKey = pt,
                                            )
                                            .clip(PillShape)
                                            .background(colors.surfaceContainerHigh)
                                            .clickable {
                                                if (prefs.hapticsEnabled) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                                pointsScope.launch {
                                                    pointsCarouselViewport.centerItem(
                                                        pointsScrollState,
                                                        pt,
                                                    )
                                                }
                                                evaluationPoint = pt
                                                pointCursor = pt.length
                                                activeField = DerivativeFieldFocus.POINT
                                            }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = pt,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val ptFocused = activeField == DerivativeFieldFocus.POINT
                        val ptBorderColor by animateColorAsState(
                            targetValue = if (ptFocused) colors.primary else colors.outlineVariant.copy(alpha = 0.22f),
                            animationSpec = tween(150),
                            label = "deriv_pt_border",
                        )
                        val ptShape = RoundedCornerShape(20.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 46.dp)
                                .clip(ptShape)
                                .background(colors.surfaceContainer)
                                .border(
                                    width = if (ptFocused) 1.5.dp else 1.dp,
                                    color = ptBorderColor,
                                    shape = ptShape,
                                )
                                .clickable { activeField = DerivativeFieldFocus.POINT }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = pointRowLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (ptFocused) colors.primary else colors.onSurfaceVariant,
                            )
                            CursorEditableMathText(
                                text = evaluationPoint,
                                cursorPosition = pointCursor,
                                onCursorChange = { pointCursor = it },
                                focused = ptFocused,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = colors.onSurface,
                                placeholder = "0",
                                placeholderColor = colors.onSurfaceVariant.copy(alpha = 0.45f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                maxLines = 1,
                                onTapContainer = { activeField = DerivativeFieldFocus.POINT },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 10.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 4. Symbolic Toggle Row + Primary Insert Action
                val toggleInteraction = remember { MutableInteractionSource() }
                val togglePressed by toggleInteraction.collectIsPressedAsState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .expressivePressScale(
                            isPressed = togglePressed,
                            pressedScale = 0.985f,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = toggleInteraction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            isSymbolic = !isSymbolic
                            if (isSymbolic && activeField != DerivativeFieldFocus.FUNCTION) {
                                activeField = DerivativeFieldFocus.FUNCTION
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isSymbolic,
                            onCheckedChange = { checked ->
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                isSymbolic = checked
                                if (checked && activeField != DerivativeFieldFocus.FUNCTION) {
                                    activeField = DerivativeFieldFocus.FUNCTION
                                }
                            },
                            modifier = Modifier.size(38.dp),
                        )
                        Text(
                            text = symbolicLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }

                    val insertInteraction = remember { MutableInteractionSource() }
                    val insertPressed by insertInteraction.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .expressivePressScale(
                                isPressed = insertPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(PillShape)
                            .background(colors.primary)
                            .semantics {
                                role = Role.Button
                                contentDescription = insertLabel
                            }
                            .clickable(
                                interactionSource = insertInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                val composed = formatComposedDerivative(
                                    functionExpr = functionExpr,
                                    variable = variable,
                                    evaluationPoint = evaluationPoint,
                                    isSymbolic = isSymbolic,
                                )
                                onConfirmInsert(composed)
                            }
                            .padding(horizontal = 22.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = insertLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.onPrimary,
                        )
                    }
                }
            }

            // 5. Shared Compact Docked Math Keypad with `f(x)` Catalog Shortcut
            IntegralCompactKeypad(
                variable = variable,
                useCommaDecimal = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL,
                onToken = ::appendToActive,
                onBackspace = ::backspaceActive,
                onClear = ::clearActive,
                onOpenCatalog = { showCatalogSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }

    if (showCatalogSheet) {
        MoreSymbolsBottomSheet(
            onInsertSymbol = { token ->
                appendToActive(token)
                showCatalogSheet = false
            },
            onDismiss = { showCatalogSheet = false },
        )
    }
}
