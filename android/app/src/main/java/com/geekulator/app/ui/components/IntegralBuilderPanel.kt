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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.destructiveKeyContainer
import com.geekulator.app.ui.theme.destructiveKeyContent
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import kotlinx.coroutines.launch

private enum class IntegralFieldFocus {
    FUNCTION,
    LOWER_LIMIT,
    UPPER_LIMIT,
}

private val DIFFERENTIAL_VARS = listOf("x", "t", "y", "u")
private val QUICK_BOUNDS = listOf("0", "1", "π", "-1", "2")

/**
 * Formats the composed integral into canonical natural inline notation:
 * - Indefinite: `∫ <expr> d<var>`
 * - Definite: `∫(<lower>, <upper>) <expr> d<var>`
 */
fun formatComposedIntegral(
    functionExpr: String,
    variable: String,
    lowerBound: String,
    upperBound: String,
    isIndefinite: Boolean,
): String {
    val cleanVar = variable.ifBlank { "x" }
    val cleanFn = functionExpr.trim()
    return if (isIndefinite) {
        if (cleanFn.isEmpty()) "∫  d$cleanVar" else "∫ $cleanFn d$cleanVar"
    } else {
        val a = lowerBound.trim()
        val b = upperBound.trim()
        if (cleanFn.isEmpty()) "∫($a, $b)  d$cleanVar" else "∫($a, $b) $cleanFn d$cleanVar"
    }
}

/**
 * Dedicated Integral Composer Panel that smoothly replaces the 5x5 keypad when `∫` is selected.
 *
 * Vertical structure (`UI_ARCHITECTURE.md` §3):
 * 1. Header Row (integral badge, title, Close)
 * 2. Function Section (`f(x)` input + tappable `dx` variable pill)
 * 3. Limits Section (collapsible positional cards `a`, `b` + quick bound chips)
 * 4. Indefinite Toggle (`Checkbox` smoothly collapsing Limits via `expressiveSpringSpec(0.78f)`)
 * 5. Docked Compact Math Keypad + Primary Insert action (zero system QWERTY popup)
 */
@Composable
fun IntegralBuilderPanel(
    onConfirmInsert: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialIndefinite: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode

    var functionExpr by rememberSaveable { mutableStateOf("") }
    var functionCursor by rememberSaveable { mutableStateOf(0) }
    var variable by rememberSaveable { mutableStateOf("x") }
    var lowerBound by rememberSaveable { mutableStateOf("0") }
    var lowerCursor by rememberSaveable { mutableStateOf(1) }
    var upperBound by rememberSaveable { mutableStateOf("π") }
    var upperCursor by rememberSaveable { mutableStateOf(1) }
    var isIndefinite by rememberSaveable { mutableStateOf(initialIndefinite) }
    var activeField by rememberSaveable { mutableStateOf(IntegralFieldFocus.FUNCTION) }
    var showCatalogSheet by rememberSaveable { mutableStateOf(false) }

    fun appendToActive(token: String) {
        val (clean, _) = unpackCursorTemplate(token)
        when (activeField) {
            IntegralFieldFocus.FUNCTION -> {
                val (updated, pos) = insertAtCursor(functionExpr, functionCursor, clean)
                functionExpr = updated
                functionCursor = pos
            }
            IntegralFieldFocus.LOWER_LIMIT -> {
                val (updated, pos) = insertAtCursor(lowerBound, lowerCursor, clean)
                lowerBound = updated
                lowerCursor = pos
            }
            IntegralFieldFocus.UPPER_LIMIT -> {
                val (updated, pos) = insertAtCursor(upperBound, upperCursor, clean)
                upperBound = updated
                upperCursor = pos
            }
        }
    }

    fun backspaceActive() {
        when (activeField) {
            IntegralFieldFocus.FUNCTION -> {
                val (updated, pos) = deleteAtCursor(functionExpr, functionCursor)
                functionExpr = updated
                functionCursor = pos
            }
            IntegralFieldFocus.LOWER_LIMIT -> {
                val (updated, pos) = deleteAtCursor(lowerBound, lowerCursor)
                lowerBound = updated
                lowerCursor = pos
            }
            IntegralFieldFocus.UPPER_LIMIT -> {
                val (updated, pos) = deleteAtCursor(upperBound, upperCursor)
                upperBound = updated
                upperCursor = pos
            }
        }
    }

    fun clearActive() {
        when (activeField) {
            IntegralFieldFocus.FUNCTION -> {
                functionExpr = ""
                functionCursor = 0
            }
            IntegralFieldFocus.LOWER_LIMIT -> {
                lowerBound = ""
                lowerCursor = 0
            }
            IntegralFieldFocus.UPPER_LIMIT -> {
                upperBound = ""
                upperCursor = 0
            }
        }
    }

    val titleText = stringResource(R.string.integral_builder_title)
    val functionHeading = stringResource(R.string.integral_section_function)
    val functionPlaceholder = stringResource(R.string.integral_function_placeholder)
    val limitsHeading = stringResource(R.string.integral_section_limits)
    val lowerLabel = stringResource(R.string.integral_lower_limit)
    val upperLabel = stringResource(R.string.integral_upper_limit)
    val indefiniteLabel = stringResource(R.string.integral_indefinite_label)
    val insertLabel = stringResource(R.string.integral_action_insert)
    val closeDesc = stringResource(R.string.cd_integral_close)
    val varDesc = stringResource(R.string.cd_integral_variable, variable)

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
            // Top Form Section (Header, Function, Collapsible Limits, Indefinite Toggle)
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
                                text = "∫",
                                style = MaterialTheme.typography.titleMedium,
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
                    val fnFocused = activeField == IntegralFieldFocus.FUNCTION
                    val fnBorderColor by animateColorAsState(
                        targetValue = if (fnFocused) colors.primary else colors.outlineVariant.copy(alpha = 0.28f),
                        animationSpec = tween(160),
                        label = "integral_fn_border",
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
                            .clickable { activeField = IntegralFieldFocus.FUNCTION }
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
                            onTapContainer = { activeField = IntegralFieldFocus.FUNCTION },
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp),
                        )
                    }

                    // Differential variable chip (`dx` -> cycles x, t, y, u)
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
                                val nextIdx = (DIFFERENTIAL_VARS.indexOf(variable) + 1) %
                                    DIFFERENTIAL_VARS.size
                                variable = DIFFERENTIAL_VARS[nextIdx]
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = "d$variable",
                            transitionSpec = { expressiveContentTransform() },
                            label = "integral_diff_var_anim",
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

                // 3. Collapsible Limits Section (spacing lives INSIDE AnimatedVisibility for zero jump)
                AnimatedVisibility(
                    visible = !isIndefinite,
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
                                text = limitsHeading,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                            val boundsScrollState = rememberScrollState()
                            val boundsCarouselViewport = rememberCarouselViewportState()
                            val boundsScope = rememberCoroutineScope()

                            Row(
                                modifier = Modifier
                                    .carouselViewport(boundsCarouselViewport)
                                    .clip(PillShape)
                                    .horizontalScroll(boundsScrollState),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                QUICK_BOUNDS.forEach { bound ->
                                    Box(
                                        modifier = Modifier
                                            .carouselEdgeItem(
                                                boundsScrollState,
                                                boundsCarouselViewport,
                                                itemKey = bound,
                                            )
                                            .clip(PillShape)
                                            .background(colors.surfaceContainerHigh)
                                            .clickable {
                                                if (prefs.hapticsEnabled) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                                boundsScope.launch {
                                                    boundsCarouselViewport.centerItem(
                                                        boundsScrollState,
                                                        bound,
                                                    )
                                                }
                                                if (activeField == IntegralFieldFocus.UPPER_LIMIT) {
                                                    upperBound = bound
                                                    upperCursor = bound.length
                                                } else {
                                                    lowerBound = bound
                                                    lowerCursor = bound.length
                                                    activeField = IntegralFieldFocus.UPPER_LIMIT
                                                }
                                            }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = bound,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            IntegralBoundRow(
                                label = lowerLabel,
                                value = lowerBound,
                                cursorPosition = lowerCursor,
                                onCursorChange = { lowerCursor = it },
                                focused = activeField == IntegralFieldFocus.LOWER_LIMIT,
                                shape = ExpressiveShapeDefaults.byIndex(
                                    index = 0,
                                    size = 2,
                                    outerCorner = 20.dp,
                                    innerCorner = 6.dp,
                                ),
                                onClick = { activeField = IntegralFieldFocus.LOWER_LIMIT },
                            )
                            IntegralBoundRow(
                                label = upperLabel,
                                value = upperBound,
                                cursorPosition = upperCursor,
                                onCursorChange = { upperCursor = it },
                                focused = activeField == IntegralFieldFocus.UPPER_LIMIT,
                                shape = ExpressiveShapeDefaults.byIndex(
                                    index = 1,
                                    size = 2,
                                    outerCorner = 20.dp,
                                    innerCorner = 6.dp,
                                ),
                                onClick = { activeField = IntegralFieldFocus.UPPER_LIMIT },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 4. Indefinite Toggle Row directly below Limits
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
                            isIndefinite = !isIndefinite
                            if (isIndefinite && activeField != IntegralFieldFocus.FUNCTION) {
                                activeField = IntegralFieldFocus.FUNCTION
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isIndefinite,
                            onCheckedChange = { checked ->
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                isIndefinite = checked
                                if (checked && activeField != IntegralFieldFocus.FUNCTION) {
                                    activeField = IntegralFieldFocus.FUNCTION
                                }
                            },
                            modifier = Modifier.size(38.dp),
                        )
                        Text(
                            text = indefiniteLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }

                    // Primary Insert Action Pill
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
                                val composed = formatComposedIntegral(
                                    functionExpr = functionExpr,
                                    variable = variable,
                                    lowerBound = lowerBound,
                                    upperBound = upperBound,
                                    isIndefinite = isIndefinite,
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

            // 5. Compact Docked Math Keypad filling remaining height comfortably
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

@Composable
private fun IntegralBoundRow(
    label: String,
    value: String,
    cursorPosition: Int,
    onCursorChange: (Int) -> Unit,
    focused: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.primary else colors.outlineVariant.copy(alpha = 0.22f),
        animationSpec = tween(150),
        label = "integral_bound_border",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 42.dp)
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = borderColor,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (focused) colors.primary else colors.onSurfaceVariant,
        )
        CursorEditableMathText(
            text = value,
            cursorPosition = cursorPosition,
            onCursorChange = onCursorChange,
            focused = focused,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = colors.onSurface,
            placeholder = "0",
            placeholderColor = colors.onSurfaceVariant.copy(alpha = 0.45f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1,
            onTapContainer = onClick,
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
        )
    }
}

private fun variableExponentLabel(variable: String): String {
    val sup = when (variable) {
        "x" -> "ˣ"
        "t" -> "ᵗ"
        "y" -> "ʸ"
        "u" -> "ᵘ"
        "k" -> "ᵏ"
        "n" -> "ⁿ"
        "i" -> "ⁱ"
        "j" -> "ʲ"
        else -> "^$variable"
    }
    return "e$sup"
}

@Composable
internal fun IntegralCompactKeypad(
    variable: String,
    useCommaDecimal: Boolean,
    onToken: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onOpenCatalog: () -> Unit,
    modifier: Modifier = Modifier,
    catalogKeyOverride: Pair<String, String>? = null,
    replaceSqrtWithSemicolon: Boolean = false,
    emitCommaDecimalToken: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val decGlyph = if (useCommaDecimal) "," else "."
    val decToken = if (useCommaDecimal && emitCommaDecimalToken) "," else "."
    val sqrtOrSeparatorKey = if (replaceSqrtWithSemicolon) {
        ";" to ";"
    } else {
        "√" to "sqrt("
    }
    val mulGlyph = if (prefs.multiplicationSignStyle == MultiplicationSignStyle.ASTERISK) "*" else "×"
    val backspaceDesc = stringResource(R.string.cd_key_backspace)
    val catalogDesc = stringResource(R.string.cd_more_symbols)
    val expVarLabel = remember(variable) { variableExponentLabel(variable) }
    val invVarLabel = "1/$variable"
    val sqVarLabel = "${variable}²"
    val cubeVarLabel = "${variable}³"
    val altVarLabel = if (variable == "y") "x" else "y"
    val bottomRightKey = catalogKeyOverride ?: ("f(x)" to "CATALOG")
    var secondaryMode by rememberSaveable { mutableStateOf(false) }

    val primaryRows = remember(
        variable,
        decGlyph,
        decToken,
        sqrtOrSeparatorKey,
        mulGlyph,
        expVarLabel,
        invVarLabel,
        sqVarLabel,
        bottomRightKey,
    ) {
        listOf(
            listOf(variable to variable, "(" to "(", ")" to ")", bottomRightKey, "C" to "CLR", "BS" to "BS"),
            listOf("7" to "7", "8" to "8", "9" to "9", "÷" to "/", "−" to "-", "^" to "^"),
            listOf("4" to "4", "5" to "5", "6" to "6", mulGlyph to mulGlyph, "+" to "+", sqVarLabel to "$variable^2"),
            listOf("1" to "1", "2" to "2", "3" to "3", "sin" to "sin(", "cos" to "cos(", "π" to "π"),
            listOf("0" to "0", decGlyph to decToken, sqrtOrSeparatorKey, expVarLabel to "e^(", invVarLabel to "1/$variable", "MODE" to "MODE"),
        )
    }

    val secondaryRows = remember(
        altVarLabel,
        decGlyph,
        decToken,
        sqrtOrSeparatorKey,
        cubeVarLabel,
        variable,
        bottomRightKey,
    ) {
        listOf(
            listOf(altVarLabel to altVarLabel, "(" to "(", ")" to ")", bottomRightKey, "C" to "CLR", "BS" to "BS"),
            listOf("a" to "a", "b" to "b", "c" to "c", "<" to "<", "≤" to "<=", "√" to "sqrt("),
            listOf("k" to "k", "m" to "m", "n" to "n", ">" to ">", "≥" to ">=", cubeVarLabel to "$variable^3"),
            listOf("t" to "t", "r" to "r", "θ" to "θ", "tan" to "tan(", "log" to "log(", "e" to "e"),
            listOf("=" to "=", decGlyph to decToken, sqrtOrSeparatorKey, "ln" to "ln(", "|x|" to "abs(", "MODE" to "MODE"),
        )
    }

    val rows = if (secondaryMode) secondaryRows else primaryRows

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        rows.forEachIndexed { rowIdx, rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = 38.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                rowItems.forEachIndexed { colIdx, (label, token) ->
                    val isUtility = token == "BS" || token == "CLR"
                    val isCatalog = token == "CATALOG"
                    val isModeToggle = token == "MODE"
                    val isAccent = label == variable || label == altVarLabel
                    val isFixedKey = token == "BS" || token == "CLR" || token == "CATALOG" ||
                        label == "(" || label == ")" || label == decGlyph || token == sqrtOrSeparatorKey.second
                    val targetBg = when {
                        isUtility -> colors.destructiveKeyContainer(prefs.classicDestructiveColors)
                        isModeToggle -> if (secondaryMode) colors.primary else colors.tertiaryContainer
                        isCatalog -> colors.secondaryContainer
                        isAccent -> colors.primaryContainer.copy(alpha = 0.80f)
                        else -> colors.surfaceContainerHigh
                    }
                    val targetFg = when {
                        isUtility -> colors.destructiveKeyContent(prefs.classicDestructiveColors)
                        isModeToggle -> if (secondaryMode) colors.onPrimary else colors.onTertiaryContainer
                        isCatalog -> colors.onSecondaryContainer
                        isAccent -> colors.onPrimaryContainer
                        else -> colors.onSurface
                    }
                    val bg by animateColorAsState(
                        targetValue = targetBg,
                        animationSpec = tween(160),
                        label = "composer_key_bg_${rowIdx}_$colIdx",
                    )
                    val fg by animateColorAsState(
                        targetValue = targetFg,
                        animationSpec = tween(160),
                        label = "composer_key_fg_${rowIdx}_$colIdx",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val speakable = MathAccessibility.speakableSymbol(
                        if (isModeToggle) (if (secondaryMode) "123" else "abc") else label,
                    )

                    val composerKeyShape = RoundedCornerShape((prefs.cornerRoundness * 22f).coerceIn(0.5f, 22f).dp)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .expressivePressScale(
                                isPressed = pressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(composerKeyShape)
                            .background(bg)
                            .then(
                                if (prefs.showKeyBorders) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = colors.outlineVariant.copy(alpha = 0.28f),
                                        shape = composerKeyShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .semantics {
                                role = Role.Button
                                contentDescription = when {
                                    token == "BS" -> backspaceDesc
                                    isCatalog -> catalogDesc
                                    else -> speakable
                                }
                            }
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                when (token) {
                                    "BS" -> onBackspace()
                                    "CLR" -> onClear()
                                    "CATALOG" -> onOpenCatalog()
                                    "MODE" -> secondaryMode = !secondaryMode
                                    else -> onToken(token)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (token == "BS") {
                            Icon(
                                imageVector = GeekulatorIcons.Backspace,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(19.dp),
                            )
                        } else if (isModeToggle) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                AnimatedContent(
                                    targetState = if (secondaryMode) "123" else "abc",
                                    transitionSpec = { expressiveContentTransform() },
                                    label = "composer_mode_toggle_label",
                                ) { modeText ->
                                    Text(
                                        text = modeText,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = fg,
                                        maxLines = 1,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    repeat(2) { dotIdx ->
                                        val active = (dotIdx == 1) == secondaryMode
                                        Box(
                                            modifier = Modifier
                                                .size(if (active) 5.dp else 4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (active) fg else fg.copy(alpha = 0.35f),
                                                ),
                                        )
                                    }
                                }
                            }
                        } else if (!isFixedKey) {
                            AnimatedContent(
                                targetState = label,
                                transitionSpec = { expressiveContentTransform() },
                                label = "composer_key_${rowIdx}_$colIdx",
                            ) { animLabel ->
                                Text(
                                    text = animLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = fg,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (isCatalog) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
