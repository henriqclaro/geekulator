package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import kotlinx.coroutines.launch

private enum class SeriesFieldFocus {
    FUNCTION,
    START_LIMIT,
    END_LIMIT,
}

private val SERIES_INDEX_VARS = listOf("k", "n", "i", "j")
private val SERIES_QUICK_BOUNDS = listOf("0", "1", "5", "10", "20")

/**
 * Formats a finite summation or product into canonical natural inline notation:
 * - Summation: `∑(<var> = <start>, <end>) <expr>`
 * - Product: `∏(<var> = <start>, <end>) <expr>`
 */
fun formatComposedSeries(
    termExpr: String,
    variable: String,
    startBound: String,
    endBound: String,
    isProduct: Boolean,
): String {
    val op = if (isProduct) "∏" else "∑"
    val cleanVar = variable.ifBlank { "k" }
    val cleanStart = startBound.trim()
    val cleanEnd = endBound.trim()
    val cleanTerm = termExpr.trim()
    return if (cleanTerm.isEmpty()) {
        "$op($cleanVar = $cleanStart, $cleanEnd) "
    } else {
        "$op($cleanVar = $cleanStart, $cleanEnd) $cleanTerm"
    }
}

/**
 * Dedicated Summation (`∑`) & Product (`∏`) Composer Panel matching [IntegralBuilderPanel]
 * and [DerivativeBuilderPanel]:
 * 1. Header Row (`∑`/`∏` badge, localized title, Close)
 * 2. Function Section (`f(k)` term input + cycling index variable chip `k`/`n`/`i`/`j`)
 * 3. Limits Section (stacked `Start (k =)` and `End (b)` cards + quick chips `0`, `1`, `5`, `10`, `20`)
 * 4. Summary Preview + Primary Insert Pill
 * 5. Shared Docked Compact Math Keypad with animated dynamic variable keys (`k`, `eᵏ`, `1/k`, `k²`)
 */
@Composable
fun SeriesBuilderPanel(
    isProduct: Boolean,
    onConfirmInsert: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode

    var termExpr by rememberSaveable(isProduct) { mutableStateOf("") }
    var termCursor by rememberSaveable(isProduct) { mutableStateOf(0) }
    var variable by rememberSaveable(isProduct) { mutableStateOf("k") }
    var startBound by rememberSaveable(isProduct) { mutableStateOf("1") }
    var startCursor by rememberSaveable(isProduct) { mutableStateOf(1) }
    var endBound by rememberSaveable(isProduct) { mutableStateOf(if (isProduct) "5" else "10") }
    var endCursor by rememberSaveable(isProduct) { mutableStateOf(if (isProduct) 1 else 2) }
    var activeField by rememberSaveable(isProduct) { mutableStateOf(SeriesFieldFocus.FUNCTION) }
    var showCatalogSheet by rememberSaveable { mutableStateOf(false) }

    fun appendToActive(token: String) {
        val (clean, _) = unpackCursorTemplate(token)
        when (activeField) {
            SeriesFieldFocus.FUNCTION -> {
                val (updated, pos) = insertAtCursor(termExpr, termCursor, clean)
                termExpr = updated
                termCursor = pos
            }
            SeriesFieldFocus.START_LIMIT -> {
                val (updated, pos) = insertAtCursor(startBound, startCursor, clean)
                startBound = updated
                startCursor = pos
            }
            SeriesFieldFocus.END_LIMIT -> {
                val (updated, pos) = insertAtCursor(endBound, endCursor, clean)
                endBound = updated
                endCursor = pos
            }
        }
    }

    fun backspaceActive() {
        when (activeField) {
            SeriesFieldFocus.FUNCTION -> {
                val (updated, pos) = deleteAtCursor(termExpr, termCursor)
                termExpr = updated
                termCursor = pos
            }
            SeriesFieldFocus.START_LIMIT -> {
                val (updated, pos) = deleteAtCursor(startBound, startCursor)
                startBound = updated
                startCursor = pos
            }
            SeriesFieldFocus.END_LIMIT -> {
                val (updated, pos) = deleteAtCursor(endBound, endCursor)
                endBound = updated
                endCursor = pos
            }
        }
    }

    fun clearActive() {
        when (activeField) {
            SeriesFieldFocus.FUNCTION -> {
                termExpr = ""
                termCursor = 0
            }
            SeriesFieldFocus.START_LIMIT -> {
                startBound = ""
                startCursor = 0
            }
            SeriesFieldFocus.END_LIMIT -> {
                endBound = ""
                endCursor = 0
            }
        }
    }

    val badgeGlyph = if (isProduct) "∏" else "∑"
    val titleText = stringResource(
        if (isProduct) R.string.series_prod_title else R.string.series_sum_title,
    )
    val functionHeading = stringResource(R.string.integral_section_function)
    val limitsHeading = stringResource(R.string.integral_section_limits)
    val startLabel = stringResource(R.string.series_start_limit, variable)
    val endLabel = stringResource(R.string.series_end_limit)
    val insertLabel = stringResource(R.string.integral_action_insert)
    val closeDesc = stringResource(R.string.cd_series_close)
    val varDesc = stringResource(R.string.cd_series_variable, variable)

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
                                text = badgeGlyph,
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

                // 2. Function Section + Tappable Index Variable Chip (`k`/`n`/`i`/`j`)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fnFocused = activeField == SeriesFieldFocus.FUNCTION
                    val fnBorderColor by animateColorAsState(
                        targetValue = if (fnFocused) colors.primary else colors.outlineVariant.copy(alpha = 0.28f),
                        animationSpec = tween(160),
                        label = "series_fn_border",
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
                            .clickable { activeField = SeriesFieldFocus.FUNCTION }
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
                            text = termExpr,
                            cursorPosition = termCursor,
                            onCursorChange = { termCursor = it },
                            focused = fnFocused,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.onSurface,
                            placeholder = "f($variable)",
                            placeholderColor = colors.onSurfaceVariant.copy(alpha = 0.50f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTapContainer = { activeField = SeriesFieldFocus.FUNCTION },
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
                                val nextIdx = (SERIES_INDEX_VARS.indexOf(variable) + 1) %
                                    SERIES_INDEX_VARS.size
                                variable = SERIES_INDEX_VARS[nextIdx]
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = variable,
                            transitionSpec = { expressiveContentTransform() },
                            label = "series_index_var_anim",
                        ) { idxVar ->
                            Text(
                                text = idxVar,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.onSecondaryContainer,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 3. Limits Section (Start & End bounds + Quick chips)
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
                        SERIES_QUICK_BOUNDS.forEach { bound ->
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
                                        if (activeField == SeriesFieldFocus.END_LIMIT) {
                                            endBound = bound
                                            endCursor = bound.length
                                        } else {
                                            startBound = bound
                                            startCursor = bound.length
                                            activeField = SeriesFieldFocus.END_LIMIT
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
                    SeriesBoundRow(
                        label = startLabel,
                        value = startBound,
                        cursorPosition = startCursor,
                        onCursorChange = { startCursor = it },
                        focused = activeField == SeriesFieldFocus.START_LIMIT,
                        shape = ExpressiveShapeDefaults.byIndex(
                            index = 0,
                            size = 2,
                            outerCorner = 20.dp,
                            innerCorner = 6.dp,
                        ),
                        onClick = { activeField = SeriesFieldFocus.START_LIMIT },
                    )
                    SeriesBoundRow(
                        label = endLabel,
                        value = endBound,
                        cursorPosition = endCursor,
                        onCursorChange = { endCursor = it },
                        focused = activeField == SeriesFieldFocus.END_LIMIT,
                        shape = ExpressiveShapeDefaults.byIndex(
                            index = 1,
                            size = 2,
                            outerCorner = 20.dp,
                            innerCorner = 6.dp,
                        ),
                        onClick = { activeField = SeriesFieldFocus.END_LIMIT },
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 4. Compact Notation Preview + Primary Insert Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$badgeGlyph($variable = ${startBound.ifEmpty { "a" }}, ${endBound.ifEmpty { "b" }})",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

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
                                val composed = formatComposedSeries(
                                    termExpr = termExpr,
                                    variable = variable,
                                    startBound = startBound,
                                    endBound = endBound,
                                    isProduct = isProduct,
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

            // 5. Shared Compact Docked Math Keypad with animated dynamic variable keys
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
private fun SeriesBoundRow(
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
        label = "series_bound_border",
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
