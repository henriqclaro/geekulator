package com.geekulator.app.ui.components

import android.graphics.Matrix
import android.graphics.Path
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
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
import androidx.graphics.shapes.toPath
import com.geekulator.app.R
import com.geekulator.app.ui.theme.GeekulatorSprings
import com.geekulator.app.ui.theme.PillShape

private const val MAX_KEYPAD_FONT_SCALE = 1.15f
private const val REST_CORNER_RADIUS = 0.28f
private const val PRESSED_CORNER_RADIUS = 0.48f
private const val EQUALS_GLYPH = "="
private const val CHEVRON_UP_GLYPH = "▴"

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
}

class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val androidPath = morph.toPath(progress = progress.coerceIn(0f, 1f), path = Path())
        matrix.reset()
        // RoundedPolygon.rectangle(width = 2f, height = 2f) spans [-1f..1f]
        matrix.postTranslate(1f, 1f)
        matrix.postScale(size.width / 2f, size.height / 2f)
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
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

    // Clamp fontScale strictly inside keypad button labels per AGENTS.md Rule 8
    CompositionLocalProvider(LocalDensity provides clampedDensity) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DefaultKeypadLayout.rows.forEach { rowSpecs ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MorphingExpressiveKey(
    spec: KeypadKeySpec,
    altMode: AltModeState,
    onPrimaryClick: () -> Unit,
    onSecondarySwipeOrDoubleTap: () -> Unit,
    onSelectVariant: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isSwipingUp by remember { mutableStateOf(false) }
    var showVariantsPopup by remember { mutableStateOf(false) }
    var verticalDragSum by remember { mutableFloatStateOf(0f) }

    // RoundedPolygon morphing on press: cornerRadius = 0.28f at rest -> 0.48f when pressed
    val restPolygon = remember {
        RoundedPolygon.rectangle(
            width = 2f,
            height = 2f,
            rounding = CornerRounding(radius = REST_CORNER_RADIUS * 2f, smoothing = 0.6f),
        )
    }
    val pressedPolygon = remember {
        RoundedPolygon.rectangle(
            width = 2f,
            height = 2f,
            rounding = CornerRounding(radius = PRESSED_CORNER_RADIUS * 2f, smoothing = 0.8f),
        )
    }
    val polygonMorph = remember(restPolygon, pressedPolygon) {
        Morph(restPolygon, pressedPolygon)
    }

    val morphProgress by animateFloatAsState(
        targetValue = if (isPressed || isSwipingUp || showVariantsPopup) 1f else 0f,
        animationSpec = spring(
            dampingRatio = GeekulatorSprings.KEY_PRESS_DAMPING,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "key_shape_morph",
    )

    val isAltActive = altMode != AltModeState.OFF
    val isAltKey = spec.actionType == KeyActionType.ALT_TOGGLE
    val flippedToSecondary = isAltActive && spec.secondaryGlyph != null && !isAltKey

    val restContainerColor = when {
        isAltKey && altMode == AltModeState.LOCKED ->
            MaterialTheme.colorScheme.primaryContainer
        isAltKey && altMode == AltModeState.SINGLE_SHOT ->
            MaterialTheme.colorScheme.primaryContainer
        flippedToSecondary ->
            MaterialTheme.colorScheme.primaryContainer
        spec.toneRole == KeyToneRole.OPERATOR ->
            MaterialTheme.colorScheme.secondaryContainer
        spec.toneRole == KeyToneRole.UTILITY || spec.toneRole == KeyToneRole.ALT_TOGGLE ->
            MaterialTheme.colorScheme.tertiaryContainer
        spec.toneRole == KeyToneRole.SCIENTIFIC ->
            MaterialTheme.colorScheme.surfaceContainer
        else ->
            MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val targetContainerColor = if (isPressed || isSwipingUp) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        restContainerColor
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = GeekulatorSprings.sheetAndAlt(),
        label = "key_container_color",
    )

    val contentColor = when {
        (isAltKey && isAltActive) || flippedToSecondary ->
            MaterialTheme.colorScheme.onPrimaryContainer
        spec.toneRole == KeyToneRole.OPERATOR ->
            MaterialTheme.colorScheme.onSecondaryContainer
        spec.toneRole == KeyToneRole.UTILITY || spec.toneRole == KeyToneRole.ALT_TOGGLE ->
            MaterialTheme.colorScheme.onTertiaryContainer
        else ->
            MaterialTheme.colorScheme.onSurface
    }

    val centerGlyph = if (flippedToSecondary) {
        spec.secondaryGlyph.orEmpty()
    } else {
        spec.primaryGlyph
    }
    val cornerHintGlyph = if (flippedToSecondary) {
        spec.primaryGlyph
    } else {
        spec.secondaryGlyph
    }

    val altStateAnnouncement = when (altMode) {
        AltModeState.OFF -> stringResource(R.string.alt_state_off)
        AltModeState.SINGLE_SHOT -> stringResource(R.string.alt_state_single_shot)
        AltModeState.LOCKED -> stringResource(R.string.alt_state_locked)
    }

    val resolvedContentDescription = when {
        spec.contentDescRes != null -> stringResource(spec.contentDescRes)
        spec.secondaryGlyph != null -> stringResource(
            R.string.cd_key_dual_template,
            centerGlyph,
            cornerHintGlyph.orEmpty(),
        )
        else -> centerGlyph
    }

    val morphShape = remember(polygonMorph, morphProgress) {
        MorphPolygonShape(polygonMorph, morphProgress)
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(morphShape)
            .background(containerColor)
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
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPrimaryClick()
                },
                onDoubleClick = if (isAltKey) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSecondarySwipeOrDoubleTap()
                    }
                } else {
                    null
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isAltKey) {
                        onSecondarySwipeOrDoubleTap()
                    } else if (spec.variants.isNotEmpty()) {
                        showVariantsPopup = true
                    } else if (spec.secondaryInsert != null) {
                        onSecondarySwipeOrDoubleTap()
                    }
                },
            )
            .pointerInput(spec.id) {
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
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
        // Subtle top-right secondary hint glyph (DESIGN.md §3 & §5)
        if (cornerHintGlyph != null) {
            Text(
                text = cornerHintGlyph,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 8.dp),
            )
        }

        // Centered primary glyph
        Text(
            text = centerGlyph,
            style = MaterialTheme.typography.titleLarge,
            color = contentColor,
            modifier = Modifier.align(Alignment.Center),
        )

        // Gboard-style Long-Press Variant Selector Pill
        if (showVariantsPopup && spec.variants.isNotEmpty()) {
            GboardVariantPopup(
                variants = spec.variants,
                onSelectVariant = { chosen ->
                    showVariantsPopup = false
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
    var showVariantsPopup by remember { mutableStateOf(false) }
    val commitDescription = stringResource(R.string.cd_key_commit)
    val variantsDescription = stringResource(R.string.cd_key_commit_variants)
    val equalsLabel = spec.primaryGlyph

    Box(
        modifier = modifier.sizeIn(minWidth = 96.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Material 3 Expressive SplitButtonLayout with 6.dp inner split gap (DESIGN.md §4)
        SplitButtonLayout(
            modifier = Modifier.fillMaxSize(),
            spacing = 6.dp,
            leadingButton = {
                SplitButtonDefaults.LeadingButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCommit()
                    },
                    modifier = Modifier
                        .sizeIn(minWidth = 72.dp, minHeight = 48.dp)
                        .fillMaxHeight()
                        .semantics { contentDescription = commitDescription },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = equalsLabel,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    checked = showVariantsPopup,
                    onCheckedChange = { checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showVariantsPopup = checked
                    },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .fillMaxHeight()
                        .semantics { contentDescription = variantsDescription },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = CHEVRON_UP_GLYPH,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            },
        )

        if (showVariantsPopup && spec.variants.isNotEmpty()) {
            GboardVariantPopup(
                variants = spec.variants,
                onSelectVariant = { chosen ->
                    showVariantsPopup = false
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectVariant(chosen)
                },
                onDismiss = { showVariantsPopup = false },
            )
        }
    }
}

@Composable
fun GboardVariantPopup(
    variants: List<String>,
    onSelectVariant: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val verticalOffsetPx = remember(density) { with(density) { (-56).dp.roundToPx() } }

    Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, verticalOffsetPx),
        onDismissRequest = onDismiss,
    ) {
        // DESIGN.md §5: surfaceContainerHighest pill elevated above touch point with 2.dp tonal separation
        Surface(
            shape = PillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                variants.forEach { variantToken ->
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 40.dp, minHeight = 36.dp)
                            .clip(PillShape)
                            .clickable { onSelectVariant(variantToken) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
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
