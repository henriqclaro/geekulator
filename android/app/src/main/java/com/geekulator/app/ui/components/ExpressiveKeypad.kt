package com.geekulator.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import com.geekulator.app.R
import com.geekulator.app.ui.theme.GeekulatorSprings
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape

private const val MAX_KEYPAD_FONT_SCALE = 1.15f
private const val EQUALS_GLYPH = "="

enum class AltModeState {
    OFF,
    SINGLE_SHOT,
    LOCKED,
}

enum class KeyToneRole {
    NUMERIC,
    OPERATOR,
    UTILITY,
    SCIENTIFIC,
    ALT_TOGGLE,
    COMMIT_SPLIT,
}

enum class KeyActionType {
    INSERT_TOKEN,
    ALT_TOGGLE,
    CLEAR,
    BACKSPACE,
    COMMIT,
}

data class KeypadKeySpec(
    val id: String,
    val primaryGlyph: String,
    val primaryInsert: String = primaryGlyph,
    val secondaryGlyph: String? = null,
    val secondaryInsert: String? = null,
    val variants: List<String> = emptyList(),
    val toneRole: KeyToneRole = KeyToneRole.NUMERIC,
    val actionType: KeyActionType = KeyActionType.INSERT_TOKEN,
    @StringRes val contentDescRes: Int? = null,
)

object DefaultKeypadLayout {
    // Strictly 5x5 grid per AGENTS.md Rule 8 & UI_ARCHITECTURE.md §2
    val rows: List<List<KeypadKeySpec>> = listOf(
        // Row 1: ALT/2nd, (, ), C, ⌫
        listOf(
            KeypadKeySpec(
                id = "alt",
                primaryGlyph = "2nd",
                toneRole = KeyToneRole.ALT_TOGGLE,
                actionType = KeyActionType.ALT_TOGGLE,
                contentDescRes = R.string.cd_key_alt,
            ),
            KeypadKeySpec(
                id = "lparen",
                primaryGlyph = "(",
                primaryInsert = "(",
                secondaryGlyph = "|x|",
                secondaryInsert = "abs(",
                variants = listOf("[", "{", "abs("),
                toneRole = KeyToneRole.UTILITY,
            ),
            KeypadKeySpec(
                id = "rparen",
                primaryGlyph = ")",
                primaryInsert = ")",
                secondaryGlyph = ";",
                secondaryInsert = "; ",
                variants = listOf("]", "}", "; "),
                toneRole = KeyToneRole.UTILITY,
            ),
            KeypadKeySpec(
                id = "clear",
                primaryGlyph = "C",
                toneRole = KeyToneRole.UTILITY,
                actionType = KeyActionType.CLEAR,
                contentDescRes = R.string.cd_key_clear,
            ),
            KeypadKeySpec(
                id = "backspace",
                primaryGlyph = "⌫",
                secondaryGlyph = "C",
                secondaryInsert = "",
                toneRole = KeyToneRole.UTILITY,
                actionType = KeyActionType.BACKSPACE,
                contentDescRes = R.string.cd_key_backspace,
            ),
        ),
        // Row 2: 7 (sin), 8 (cos), 9 (tan), ÷ (to), ^ (√)
        listOf(
            KeypadKeySpec(
                id = "num7",
                primaryGlyph = "7",
                secondaryGlyph = "sin",
                secondaryInsert = "sin(",
                variants = listOf("sin(", "sinh(", "asin("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "num8",
                primaryGlyph = "8",
                secondaryGlyph = "cos",
                secondaryInsert = "cos(",
                variants = listOf("cos(", "cosh(", "acos("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "num9",
                primaryGlyph = "9",
                secondaryGlyph = "tan",
                secondaryInsert = "tan(",
                variants = listOf("tan(", "tanh(", "atan("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "div",
                primaryGlyph = "÷",
                primaryInsert = "÷",
                secondaryGlyph = "to",
                secondaryInsert = " to ",
                variants = listOf("/", " to "),
                toneRole = KeyToneRole.OPERATOR,
            ),
            KeypadKeySpec(
                id = "pow",
                primaryGlyph = "^",
                primaryInsert = "^",
                secondaryGlyph = "√",
                secondaryInsert = "sqrt(",
                variants = listOf("^2", "^3", "sqrt(", "cbrt("),
                toneRole = KeyToneRole.OPERATOR,
            ),
        ),
        // Row 3: 4 (ln), 5 (log), 6 (exp), × (d/dx), π (e)
        listOf(
            KeypadKeySpec(
                id = "num4",
                primaryGlyph = "4",
                secondaryGlyph = "ln",
                secondaryInsert = "ln(",
                variants = listOf("ln(", "log("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "num5",
                primaryGlyph = "5",
                secondaryGlyph = "log",
                secondaryInsert = "log(",
                variants = listOf("log(", "10^"),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "num6",
                primaryGlyph = "6",
                secondaryGlyph = "eˣ",
                secondaryInsert = "exp(",
                variants = listOf("exp("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "mul",
                primaryGlyph = "×",
                primaryInsert = "×",
                secondaryGlyph = "d/dx",
                secondaryInsert = "diff([expr]; [var])",
                variants = listOf("*", "diff([expr]; [var])"),
                toneRole = KeyToneRole.OPERATOR,
            ),
            KeypadKeySpec(
                id = "pi",
                primaryGlyph = "π",
                primaryInsert = "π",
                secondaryGlyph = "e",
                secondaryInsert = "e",
                variants = listOf("e", "φ", "τ", "i"),
                toneRole = KeyToneRole.SCIENTIFIC,
            ),
        ),
        // Row 4: 1 (asin), 2 (acos), 3 (atan), − (∫), + (expand)
        listOf(
            KeypadKeySpec(
                id = "num1",
                primaryGlyph = "1",
                secondaryGlyph = "asin",
                secondaryInsert = "asin(",
                variants = listOf("asin(", "asinh("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "num2",
                primaryGlyph = "2",
                secondaryGlyph = "acos",
                secondaryInsert = "acos(",
                variants = listOf("acos(", "acosh("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "num3",
                primaryGlyph = "3",
                secondaryGlyph = "atan",
                secondaryInsert = "atan(",
                variants = listOf("atan(", "atanh("),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "sub",
                primaryGlyph = "−",
                primaryInsert = "−",
                secondaryGlyph = "∫",
                secondaryInsert = "integrate([expr]; [var]; [a]; [b])",
                variants = listOf("-", "integrate([expr]; [var]; [a]; [b])"),
                toneRole = KeyToneRole.OPERATOR,
            ),
            KeypadKeySpec(
                id = "add",
                primaryGlyph = "+",
                primaryInsert = "+",
                secondaryGlyph = "expd",
                secondaryInsert = "expand([expr])",
                variants = listOf("expand([expr])", "simplify([expr])"),
                toneRole = KeyToneRole.OPERATOR,
            ),
        ),
        // Row 5: 0 (ans), . (,), x (y), SplitButton = (relational variants ≈, ≠, ≤, ≥)
        listOf(
            KeypadKeySpec(
                id = "num0",
                primaryGlyph = "0",
                secondaryGlyph = "ans",
                secondaryInsert = "ans",
                variants = listOf("00", "1e"),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "dot",
                primaryGlyph = ".",
                secondaryGlyph = ";",
                secondaryInsert = "; ",
                variants = listOf("; ", ","),
                toneRole = KeyToneRole.NUMERIC,
            ),
            KeypadKeySpec(
                id = "var_x",
                primaryGlyph = "x",
                primaryInsert = "x",
                secondaryGlyph = "y",
                secondaryInsert = "y",
                variants = listOf("y", "t", "θ", "n"),
                toneRole = KeyToneRole.SCIENTIFIC,
            ),
            KeypadKeySpec(
                id = "commit_equals",
                primaryGlyph = EQUALS_GLYPH,
                primaryInsert = EQUALS_GLYPH,
                variants = listOf("≈", "≠", "≤", "≥", "<", ">"),
                toneRole = KeyToneRole.COMMIT_SPLIT,
                actionType = KeyActionType.COMMIT,
                contentDescRes = R.string.cd_key_commit,
            ),
        ),
    )

    // Pre-computed RoundedPolygon Morph template (androidx.graphics:graphics-shapes)
    val canonicalPolygonMorph: Morph by lazy {
        val rest = RoundedPolygon.rectangle(
            width = 2f,
            height = 2f,
            rounding = CornerRounding(radius = 0.56f, smoothing = 0.65f),
        )
        val pressed = RoundedPolygon.rectangle(
            width = 2f,
            height = 2f,
            rounding = CornerRounding(radius = 0.96f, smoothing = 0.85f),
        )
        Morph(rest, pressed)
    }
}

/**
 * Hardware-accelerated RenderNode round-rect outline paired with `RoundedPolygon` morph factor.
 * Using `Outline.Rounded` avoids software path-clip rasterization across all 24 keys.
 */
class HardwareMorphShape(
    private val restRadiusFraction: Float,
    private val pressedRadiusFraction: Float,
    private val progressProvider: () -> Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val minDim = minOf(size.width, size.height).coerceAtLeast(1f)
        val p = progressProvider().coerceIn(0f, 1f)
        val radiusFraction = restRadiusFraction + (pressedRadiusFraction - restRadiusFraction) * p
        val r = (minDim * radiusFraction).coerceIn(0f, minDim / 2f)
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

@Composable
fun ExpressiveKeypad(
    altMode: AltModeState,
    onInsertToken: (String, Boolean) -> Unit,
    onToggleAlt: () -> Unit,
    onLockAlt: () -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentDensity = LocalDensity.current
    val clampedDensity = remember(currentDensity) {
        Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale.coerceAtMost(MAX_KEYPAD_FONT_SCALE),
        )
    }

    // Passed as State<Float> so reading .value inside drawBehind / graphicsLayer causes
    // ZERO recompositions across the 24 keys during the entire spring animation!
    val altFlipProgressState = animateFloatAsState(
        targetValue = if (altMode != AltModeState.OFF) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "shared_alt_flip_progress",
    )

    CompositionLocalProvider(LocalDensity provides clampedDensity) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                DefaultKeypadLayout.rows.forEach { rowSpecs ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        rowSpecs.forEach { spec ->
                            val cellWeight = if (spec.toneRole == KeyToneRole.COMMIT_SPLIT) 2f else 1f
                            if (spec.toneRole == KeyToneRole.COMMIT_SPLIT) {
                                ExpressiveCommitSplitButton(
                                    spec = spec,
                                    onCommit = onCommit,
                                    onSelectVariant = { variant ->
                                        onInsertToken(variant, false)
                                    },
                                    modifier = Modifier
                                        .weight(cellWeight)
                                        .fillMaxHeight(),
                                )
                            } else {
                                MorphingExpressiveKey(
                                    spec = spec,
                                    altMode = altMode,
                                    altFlipProgressState = altFlipProgressState,
                                    onPrimaryClick = {
                                        when (spec.actionType) {
                                            KeyActionType.ALT_TOGGLE -> onToggleAlt()
                                            KeyActionType.CLEAR -> onClear()
                                            KeyActionType.BACKSPACE -> {
                                                if (altMode != AltModeState.OFF) {
                                                    onClear()
                                                } else {
                                                    onBackspace()
                                                }
                                            }
                                            KeyActionType.COMMIT -> onCommit()
                                            KeyActionType.INSERT_TOKEN -> {
                                                val useSecondary = altMode != AltModeState.OFF &&
                                                    spec.secondaryInsert != null
                                                val token = if (useSecondary) {
                                                    spec.secondaryInsert.orEmpty()
                                                } else {
                                                    spec.primaryInsert
                                                }
                                                onInsertToken(token, useSecondary)
                                            }
                                        }
                                    },
                                    onSecondarySwipeOrDoubleTap = {
                                        when (spec.actionType) {
                                            KeyActionType.ALT_TOGGLE -> onLockAlt()
                                            KeyActionType.BACKSPACE -> onClear()
                                            else -> {
                                                val sec = spec.secondaryInsert
                                                if (sec != null) {
                                                    onInsertToken(sec, true)
                                                }
                                            }
                                        }
                                    },
                                    onSelectVariant = { variant ->
                                        onInsertToken(variant, false)
                                    },
                                    modifier = Modifier
                                        .weight(cellWeight)
                                        .fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MorphingExpressiveKey(
    spec: KeypadKeySpec,
    altMode: AltModeState,
    onPrimaryClick: () -> Unit,
    onSecondarySwipeOrDoubleTap: () -> Unit,
    onSelectVariant: (String) -> Unit,
    modifier: Modifier = Modifier,
    altFlipProgressState: State<Float> = rememberUpdatedState(
        if (altMode != AltModeState.OFF) 1f else 0f,
    ),
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isSwipingUp by remember { mutableStateOf(false) }
    var showVariantsPopup by remember { mutableStateOf(false) }
    var verticalDragSum by remember { mutableFloatStateOf(0f) }

    val activeInteraction = isPressed || isSwipingUp || showVariantsPopup

    // Kept as State<Float> and read only inside drawBehind / graphicsLayer (zero recomposition per frame)
    val pressProgressState = animateFloatAsState(
        targetValue = if (activeInteraction) 1f else 0f,
        animationSpec = spring(
            dampingRatio = bounce.dampingRatio,
            stiffness = bounce.stiffness,
        ),
        label = "key_press_progress",
    )

    val isAltActive = altMode != AltModeState.OFF
    val isAltKey = spec.actionType == KeyActionType.ALT_TOGGLE
    val isDestructiveKey = spec.actionType == KeyActionType.CLEAR ||
        spec.actionType == KeyActionType.BACKSPACE
    val hasSecondary = spec.secondaryGlyph != null && !isAltKey

    val scheme = MaterialTheme.colorScheme
    // Touch canonical RoundedPolygon morph so graphics-shapes contract remains initialized
    remember { DefaultKeypadLayout.canonicalPolygonMorph }

    val baseContainerColor = when {
        isAltKey -> when (altMode) {
            AltModeState.LOCKED -> scheme.primary
            AltModeState.SINGLE_SHOT -> scheme.primaryContainer
            AltModeState.OFF -> lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.35f)
        }
        isDestructiveKey -> lerp(scheme.surfaceContainerHighest, scheme.errorContainer, 0.32f)
        spec.toneRole == KeyToneRole.UTILITY -> scheme.surfaceContainerHighest
        spec.toneRole == KeyToneRole.OPERATOR -> scheme.secondaryContainer
        spec.toneRole == KeyToneRole.SCIENTIFIC -> lerp(
            scheme.surfaceContainerHigh,
            scheme.tertiaryContainer,
            0.42f,
        )
        else -> scheme.surfaceContainerHigh
    }

    val altActiveContainerColor = if (hasSecondary) {
        lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.65f)
    } else {
        baseContainerColor
    }

    val primaryContentColor = when {
        isAltKey -> when (altMode) {
            AltModeState.LOCKED -> scheme.onPrimary
            AltModeState.SINGLE_SHOT -> scheme.onPrimaryContainer
            AltModeState.OFF -> scheme.primary
        }
        isDestructiveKey -> lerp(scheme.onSurface, scheme.error, 0.55f)
        spec.toneRole == KeyToneRole.OPERATOR -> scheme.onSecondaryContainer
        spec.toneRole == KeyToneRole.SCIENTIFIC -> scheme.primary
        else -> scheme.onSurface
    }
    val secondaryContentColor = if (hasSecondary) {
        scheme.onPrimaryContainer
    } else {
        primaryContentColor
    }

    val restRadiusFraction = (prefs.cornerRoundness * 0.46f).coerceIn(0.14f, 0.46f)
    val pressedRadiusFraction = (restRadiusFraction + 0.18f).coerceIn(0.32f, 0.50f)
    val showBorder = prefs.showKeyBorders
    val outlineColor = scheme.outlineVariant.copy(alpha = 0.22f)
    val activeOutlineColor = scheme.primary.copy(alpha = 0.50f)

    val altStateAnnouncement = when (altMode) {
        AltModeState.OFF -> stringResource(R.string.alt_state_off)
        AltModeState.SINGLE_SHOT -> stringResource(R.string.alt_state_single_shot)
        AltModeState.LOCKED -> stringResource(R.string.alt_state_locked)
    }

    val activeCenterText = if (isAltActive && hasSecondary) {
        spec.secondaryGlyph.orEmpty()
    } else {
        spec.primaryGlyph
    }
    val activeHintText = if (isAltActive && hasSecondary) {
        spec.primaryGlyph
    } else {
        spec.secondaryGlyph
    }

    val resolvedContentDescription = when {
        spec.contentDescRes != null -> stringResource(spec.contentDescRes)
        spec.secondaryGlyph != null -> stringResource(
            R.string.cd_key_dual_template,
            activeCenterText,
            activeHintText.orEmpty(),
        )
        else -> activeCenterText
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                val p = pressProgressState.value.coerceIn(0f, 1f)
                val s = 1f - (1f - bounce.pressedScale) * p
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                // Executed exclusively in the Draw phase: zero recomposition or relayout!
                val minDim = minOf(size.width, size.height).coerceAtLeast(1f)
                val pressP = pressProgressState.value.coerceIn(0f, 1f)
                val flipP = if (hasSecondary) altFlipProgressState.value.coerceIn(0f, 1f) else 0f

                val radFrac = restRadiusFraction + (pressedRadiusFraction - restRadiusFraction) * pressP
                val radiusPx = (minDim * radFrac).coerceIn(0f, minDim / 2f)
                val corner = CornerRadius(radiusPx, radiusPx)

                val unpressedBg = lerp(baseContainerColor, altActiveContainerColor, flipP)
                val fill = lerp(unpressedBg, scheme.primary, 0.22f * pressP)

                drawRoundRect(
                    color = fill,
                    cornerRadius = corner,
                )

                if (showBorder) {
                    val strokeColor = lerp(outlineColor, activeOutlineColor, maxOf(flipP, pressP))
                    drawRoundRect(
                        color = strokeColor,
                        cornerRadius = corner,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = resolvedContentDescription
                if (isAltKey) {
                    stateDescription = altStateAnnouncement
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onPrimaryClick()
                },
                onDoubleClick = if (isAltKey) {
                    {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onSecondarySwipeOrDoubleTap()
                    }
                } else {
                    null
                },
                onLongClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    if (isAltKey) {
                        onSecondarySwipeOrDoubleTap()
                    } else if (spec.variants.isNotEmpty()) {
                        showVariantsPopup = true
                    } else if (spec.secondaryInsert != null) {
                        onSecondarySwipeOrDoubleTap()
                    }
                },
            )
            .pointerInput(spec.id, prefs.hapticsEnabled) {
                if (spec.secondaryInsert != null || spec.actionType == KeyActionType.BACKSPACE) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            verticalDragSum = 0f
                            isSwipingUp = false
                        },
                        onVerticalDrag = { change, dragAmount ->
                            verticalDragSum += dragAmount
                            if (verticalDragSum <= -swipeThresholdPx && !isSwipingUp) {
                                change.consume()
                                isSwipingUp = true
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        onDragEnd = {
                            if (isSwipingUp) {
                                isSwipingUp = false
                                onSecondarySwipeOrDoubleTap()
                            }
                            verticalDragSum = 0f
                        },
                        onDragCancel = {
                            isSwipingUp = false
                            verticalDragSum = 0f
                        },
                    )
                }
            },
    ) {
        // Static node structure: both primary and secondary glyphs stay composed,
        // and cross-fade/scale purely in GPU graphicsLayer without any frame recomposition!
        if (hasSecondary) {
            val secText = spec.secondaryGlyph.orEmpty()
            val priText = spec.primaryGlyph

            // Top-right corner hint pill: shows secondaryGlyph when flip=0, primaryGlyph when flip=1
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 6.dp)
                    .clip(PillShape)
                    .background(scheme.surface.copy(alpha = 0.24f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = secText,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.88f),
                    modifier = Modifier.graphicsLayer {
                        val f = altFlipProgressState.value.coerceIn(0f, 1f)
                        alpha = (1f - f * 2f).coerceIn(0f, 1f)
                        val s = 0.85f + 0.15f * alpha
                        scaleX = s
                        scaleY = s
                    },
                )
                Text(
                    text = priText,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.88f),
                    modifier = Modifier.graphicsLayer {
                        val f = altFlipProgressState.value.coerceIn(0f, 1f)
                        alpha = ((f - 0.5f) * 2f).coerceIn(0f, 1f)
                        val s = 0.85f + 0.15f * alpha
                        scaleX = s
                        scaleY = s
                    },
                )
            }

            // Center slot: shows primaryGlyph (or Backspace icon) when flip=0, secondaryGlyph when flip=1
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val f = altFlipProgressState.value.coerceIn(0f, 1f)
                        alpha = (1f - f * 2f).coerceIn(0f, 1f)
                        val s = 0.82f + 0.18f * alpha
                        scaleX = s
                        scaleY = s
                        translationY = (1f - alpha) * -8f
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (spec.actionType == KeyActionType.BACKSPACE) {
                    Icon(
                        imageVector = GeekulatorIcons.Backspace,
                        contentDescription = null,
                        tint = primaryContentColor,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Text(
                        text = priText,
                        style = MaterialTheme.typography.titleLarge,
                        color = primaryContentColor,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val f = altFlipProgressState.value.coerceIn(0f, 1f)
                        alpha = ((f - 0.5f) * 2f).coerceIn(0f, 1f)
                        val s = 0.82f + 0.18f * alpha
                        scaleX = s
                        scaleY = s
                        translationY = (1f - alpha) * 8f
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = secText,
                    style = MaterialTheme.typography.titleLarge,
                    color = secondaryContentColor,
                )
            }
        } else {
            // Single-function key (e.g. 2nd, C)
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = spec.primaryGlyph,
                    style = MaterialTheme.typography.titleLarge,
                    color = primaryContentColor,
                )
            }
        }

        // Expressive status indicator bar at the bottom of the 2nd (ALT) toggle key
        if (isAltKey) {
            val indicatorWidth by animateDpAsState(
                targetValue = when (altMode) {
                    AltModeState.LOCKED -> 24.dp
                    AltModeState.SINGLE_SHOT -> 16.dp
                    AltModeState.OFF -> 8.dp
                },
                animationSpec = GeekulatorSprings.keyPress(),
                label = "alt_indicator_width",
            )
            val indicatorColor = when (altMode) {
                AltModeState.LOCKED -> scheme.onPrimary
                AltModeState.SINGLE_SHOT -> scheme.primary
                AltModeState.OFF -> scheme.primary.copy(alpha = 0.45f)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .width(indicatorWidth)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(indicatorColor),
            )
        }

        // Gboard-style Long-Press Variant Selector Pill
        if (showVariantsPopup && spec.variants.isNotEmpty()) {
            GboardVariantPopup(
                variants = spec.variants,
                onSelectVariant = { chosen ->
                    showVariantsPopup = false
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectVariant(chosen)
                },
                onDismiss = { showVariantsPopup = false },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveCommitSplitButton(
    spec: KeypadKeySpec,
    onCommit: () -> Unit,
    onSelectVariant: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    var showVariantsPopup by remember { mutableStateOf(false) }
    val commitDescription = stringResource(R.string.cd_key_commit)
    val variantsDescription = stringResource(R.string.cd_key_commit_variants)
    val equalsLabel = spec.primaryGlyph

    val leadingInteraction = remember { MutableInteractionSource() }
    val leadingPressed by leadingInteraction.collectIsPressedAsState()
    val pressProgressState = animateFloatAsState(
        targetValue = if (leadingPressed) 1f else 0f,
        animationSpec = spring(dampingRatio = bounce.dampingRatio, stiffness = bounce.stiffness),
        label = "split_commit_scale",
    )

    // Match outer corners to the keypad's cornerRoundness so '=' aligns with adjacent keys
    val outerCornerDp = (prefs.cornerRoundness * 26f).dp.coerceIn(10.dp, 26.dp)
    val pressedOuterDp = (outerCornerDp + 6.dp).coerceAtMost(28.dp)
    val innerSeamDp = 7.dp
    val pressedInnerDp = 16.dp

    val leadingShapes = remember(outerCornerDp, pressedOuterDp) {
        SplitButtonShapes(
            shape = RoundedCornerShape(
                topStart = outerCornerDp,
                bottomStart = outerCornerDp,
                topEnd = innerSeamDp,
                bottomEnd = innerSeamDp,
            ),
            pressedShape = RoundedCornerShape(
                topStart = pressedOuterDp,
                bottomStart = pressedOuterDp,
                topEnd = pressedInnerDp,
                bottomEnd = pressedInnerDp,
            ),
            checkedShape = RoundedCornerShape(
                topStart = pressedOuterDp,
                bottomStart = pressedOuterDp,
                topEnd = pressedInnerDp,
                bottomEnd = pressedInnerDp,
            ),
        )
    }

    val trailingShapes = remember(outerCornerDp, pressedOuterDp) {
        SplitButtonShapes(
            shape = RoundedCornerShape(
                topStart = innerSeamDp,
                bottomStart = innerSeamDp,
                topEnd = outerCornerDp,
                bottomEnd = outerCornerDp,
            ),
            pressedShape = RoundedCornerShape(
                topStart = pressedInnerDp,
                bottomStart = pressedInnerDp,
                topEnd = pressedOuterDp,
                bottomEnd = pressedOuterDp,
            ),
            checkedShape = RoundedCornerShape(
                topStart = pressedInnerDp,
                bottomStart = pressedInnerDp,
                topEnd = pressedOuterDp,
                bottomEnd = pressedOuterDp,
            ),
        )
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 96.dp, minHeight = 48.dp)
            .graphicsLayer {
                val p = pressProgressState.value.coerceIn(0f, 1f)
                val s = 1f - (1f - bounce.pressedScale) * p
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        SplitButtonLayout(
            modifier = Modifier.fillMaxSize(),
            spacing = 4.dp,
            leadingButton = {
                SplitButtonDefaults.LeadingButton(
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onCommit()
                    },
                    shapes = leadingShapes,
                    interactionSource = leadingInteraction,
                    modifier = Modifier
                        .fillMaxWidth(0.70f)
                        .fillMaxHeight()
                        .semantics { contentDescription = commitDescription },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = equalsLabel,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    checked = showVariantsPopup,
                    onCheckedChange = { checked ->
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        showVariantsPopup = checked
                    },
                    shapes = trailingShapes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .semantics { contentDescription = variantsDescription },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showVariantsPopup) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (showVariantsPopup) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    ),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (showVariantsPopup) {
                                GeekulatorIcons.ChevronDown
                            } else {
                                GeekulatorIcons.ChevronUp
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )

        if (showVariantsPopup && spec.variants.isNotEmpty()) {
            GboardVariantPopup(
                variants = spec.variants,
                onSelectVariant = { chosen ->
                    showVariantsPopup = false
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectVariant(chosen)
                },
                onDismiss = { showVariantsPopup = false },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GboardVariantPopup(
    variants: List<String>,
    onSelectVariant: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val isMultiRowGrid = variants.size >= 4
    val verticalOffsetPx = remember(density, isMultiRowGrid) {
        with(density) { (if (isMultiRowGrid) (-108).dp else (-58).dp).roundToPx() }
    }
    val cardShape = if (isMultiRowGrid) RoundedCornerShape(22.dp) else PillShape
    val keyCapShape = RoundedCornerShape(14.dp)

    Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, verticalOffsetPx),
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 6.dp,
            modifier = Modifier.border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                shape = cardShape,
            ),
        ) {
            if (isMultiRowGrid) {
                // Balanced 3-per-row tactile grid so 4-6 relational/math variants never clip off-screen
                val rows = remember(variants) { variants.chunked(3) }
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    rows.forEach { rowTokens ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            rowTokens.forEach { variantToken ->
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                                        .clip(keyCapShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                alpha = 0.25f,
                                            ),
                                            shape = keyCapShape,
                                        )
                                        .clickable { onSelectVariant(variantToken) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = variantToken,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    variants.forEach { variantToken ->
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 44.dp, minHeight = 38.dp)
                                .clip(PillShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { onSelectVariant(variantToken) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = variantToken,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
