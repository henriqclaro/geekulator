package com.geekulator.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.font.FontWeight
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
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.ui.features.calculator.KeypadContext
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContentTransform

private const val MAX_KEYPAD_FONT_SCALE = 1.15f
private const val EQUALS_GLYPH = "="

enum class KeyToneRole {
    NUMERIC,
    OPERATOR,
    UTILITY,
    CONTEXTUAL,
    MODE_CYCLE,
    COMMIT_SPLIT,
}

enum class KeyActionType {
    INSERT_TOKEN,
    MODE_CYCLE,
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
    // 20 permanently anchored invariant core keys + 1 Mode Cycle Key + 3 contextual slots = 5x5 grid.
    val rows: List<List<KeypadKeySpec>>
        get() = rowsFor(KeypadContext.SCIENTIFIC)

    fun rowsFor(
        context: KeypadContext,
        numberFormatStyle: NumberFormatStyle = NumberFormatStyle.DOT_DECIMAL,
        multiplicationSignStyle: MultiplicationSignStyle = MultiplicationSignStyle.CROSS,
    ): List<List<KeypadKeySpec>> {
        val (slotRow2Col5, slotRow3Col5, slotRow5Col3) = contextualSlotsFor(context)
        val useCommaPrimary = numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
        val useAsteriskPrimary = multiplicationSignStyle == MultiplicationSignStyle.ASTERISK
        val multiplyKey = if (useAsteriskPrimary) {
            KeypadKeySpec(
                id = "mul",
                primaryGlyph = "*",
                primaryInsert = "*",
                secondaryGlyph = "d/dx",
                secondaryInsert = "d/dx(|)",
                variants = listOf("×", "d/dx(|)"),
                toneRole = KeyToneRole.OPERATOR,
            )
        } else {
            KeypadKeySpec(
                id = "mul",
                primaryGlyph = "×",
                primaryInsert = "×",
                secondaryGlyph = "d/dx",
                secondaryInsert = "d/dx(|)",
                variants = listOf("*", "d/dx(|)"),
                toneRole = KeyToneRole.OPERATOR,
            )
        }
        val decimalKey = if (useCommaPrimary) {
            KeypadKeySpec(
                id = "dot",
                primaryGlyph = ",",
                primaryInsert = ",",
                secondaryGlyph = ".",
                secondaryInsert = ".",
                variants = listOf(".", "1e"),
                toneRole = KeyToneRole.NUMERIC,
            )
        } else {
            KeypadKeySpec(
                id = "dot",
                primaryGlyph = ".",
                primaryInsert = ".",
                secondaryGlyph = ",",
                secondaryInsert = ",",
                variants = listOf(",", "1e"),
                toneRole = KeyToneRole.NUMERIC,
            )
        }

        return listOf(
            // Row 1: Mode Cycle Key, (, ), C, ⌫ (zero duplicate C)
            listOf(
                KeypadKeySpec(
                    id = "mode_cycle",
                    primaryGlyph = context.compactLabel,
                    toneRole = KeyToneRole.MODE_CYCLE,
                    actionType = KeyActionType.MODE_CYCLE,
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
                    toneRole = KeyToneRole.UTILITY,
                    actionType = KeyActionType.BACKSPACE,
                    contentDescRes = R.string.cd_key_backspace,
                ),
            ),
            // Row 2: 7, 8, 9, ÷, [Contextual Slot 1]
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
                slotRow2Col5,
            ),
            // Row 3: 4, 5, 6, ×, [Contextual Slot 2]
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
                multiplyKey,
                slotRow3Col5,
            ),
            // Row 4: 1, 2, 3, −, +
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
                    secondaryInsert = "∫(|, )  dx",
                    variants = listOf("-", "∫(|, )  dx"),
                    toneRole = KeyToneRole.OPERATOR,
                ),
                KeypadKeySpec(
                    id = "add",
                    primaryGlyph = "+",
                    primaryInsert = "+",
                    secondaryGlyph = "expd",
                    secondaryInsert = "expand(|)",
                    variants = listOf("expand(|)", "simplify(|)"),
                    toneRole = KeyToneRole.OPERATOR,
                ),
            ),
            // Row 5: 0, ., [Contextual Slot 3], SplitButton = (zero duplicate ;)
            listOf(
                KeypadKeySpec(
                    id = "num0",
                    primaryGlyph = "0",
                    secondaryGlyph = "ans",
                    secondaryInsert = "ans",
                    variants = listOf("00", "1e"),
                    toneRole = KeyToneRole.NUMERIC,
                ),
                decimalKey,
                slotRow5Col3,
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

    private fun contextualSlotsFor(
        context: KeypadContext,
    ): Triple<KeypadKeySpec, KeypadKeySpec, KeypadKeySpec> = when (context) {
        KeypadContext.SCIENTIFIC -> Triple(
            KeypadKeySpec(
                id = "ctx_r2c5",
                primaryGlyph = "^",
                primaryInsert = "^",
                secondaryGlyph = "√",
                secondaryInsert = "sqrt(",
                variants = listOf("^2", "^3", "sqrt(", "cbrt("),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r3c5",
                primaryGlyph = "π",
                primaryInsert = "π",
                secondaryGlyph = "e",
                secondaryInsert = "e",
                variants = listOf("e", "φ", "τ", "i"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r5c3",
                primaryGlyph = "x",
                primaryInsert = "x",
                secondaryGlyph = "y",
                secondaryInsert = "y",
                variants = listOf("y", "t", "θ", "n"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
        )

        KeypadContext.COMPLEX -> Triple(
            KeypadKeySpec(
                id = "ctx_r2c5",
                primaryGlyph = "^",
                primaryInsert = "^",
                secondaryGlyph = "π",
                secondaryInsert = "π",
                variants = listOf("^2", "^3", "π", "e"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r3c5",
                primaryGlyph = "∠",
                primaryInsert = "∠",
                secondaryGlyph = "°",
                secondaryInsert = "°",
                variants = listOf("°", "arg(", "conj("),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r5c3",
                primaryGlyph = "i",
                primaryInsert = "i",
                secondaryGlyph = "|z|",
                secondaryInsert = "abs(",
                variants = listOf("abs(", "re(", "im(", "conj("),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
        )

        KeypadContext.CALCULUS -> Triple(
            KeypadKeySpec(
                id = "ctx_r2c5",
                primaryGlyph = "^",
                primaryInsert = "^",
                secondaryGlyph = "√",
                secondaryInsert = "sqrt(",
                variants = listOf("^2", "^3", "sqrt(", "cbrt("),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r3c5",
                primaryGlyph = ";",
                primaryInsert = "; ",
                secondaryGlyph = "=",
                secondaryInsert = " = ",
                variants = listOf(" = ", ",", "x", "t"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r5c3",
                primaryGlyph = "x",
                primaryInsert = "x",
                secondaryGlyph = "y",
                secondaryInsert = "y",
                variants = listOf("y", "t", "n", "k"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
        )

        KeypadContext.UNITS -> Triple(
            KeypadKeySpec(
                id = "ctx_r2c5",
                primaryGlyph = "^",
                primaryInsert = "^",
                secondaryGlyph = "e",
                secondaryInsert = "e",
                variants = listOf("^2", "^3", "e", "10^"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r3c5",
                primaryGlyph = "to",
                primaryInsert = " to ",
                secondaryGlyph = "π",
                secondaryInsert = "π",
                variants = listOf(" to ", " in ", "π", "c"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r5c3",
                primaryGlyph = "Ans",
                primaryInsert = "ans",
                secondaryGlyph = "x",
                secondaryInsert = "x",
                variants = listOf("x", "y", "c", "G"),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
        )
    }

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
    keypadContext: KeypadContext,
    onInsertToken: (String, Boolean) -> Unit,
    onCycleKeypadContext: () -> Unit,
    onSelectKeypadContext: (KeypadContext) -> Unit,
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

    val themePrefs = LocalUserThemePreferences.current
    val numberFormatStyle = themePrefs.numberFormatStyle
    val multiplicationSignStyle = themePrefs.multiplicationSignStyle
    val rows = remember(keypadContext, numberFormatStyle, multiplicationSignStyle) {
        DefaultKeypadLayout.rowsFor(keypadContext, numberFormatStyle, multiplicationSignStyle)
    }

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
                rows.forEach { rowSpecs ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        rowSpecs.forEach { spec ->
                            val cellWeight = if (spec.toneRole == KeyToneRole.COMMIT_SPLIT) 2f else 1f
                            when (spec.toneRole) {
                                KeyToneRole.COMMIT_SPLIT -> {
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
                                }

                                KeyToneRole.MODE_CYCLE -> {
                                    ContextualModeCycleKey(
                                        activeContext = keypadContext,
                                        onCycleContext = onCycleKeypadContext,
                                        onSelectContext = onSelectKeypadContext,
                                        modifier = Modifier
                                            .weight(cellWeight)
                                            .fillMaxHeight(),
                                    )
                                }

                                else -> {
                                    MorphingExpressiveKey(
                                        spec = spec,
                                        onPrimaryClick = {
                                            when (spec.actionType) {
                                                KeyActionType.CLEAR -> onClear()
                                                KeyActionType.BACKSPACE -> onBackspace()
                                                KeyActionType.COMMIT -> onCommit()
                                                KeyActionType.MODE_CYCLE -> onCycleKeypadContext()
                                                KeyActionType.INSERT_TOKEN -> {
                                                    onInsertToken(spec.primaryInsert, false)
                                                }
                                            }
                                        },
                                        onSecondarySwipe = {
                                            val sec = spec.secondaryInsert
                                            if (sec != null) {
                                                onInsertToken(sec, true)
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContextualModeCycleKey(
    activeContext: KeypadContext,
    onCycleContext: () -> Unit,
    onSelectContext: (KeypadContext) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val scheme = MaterialTheme.colorScheme

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var showModePicker by remember { mutableStateOf(false) }

    // Cache canonical RoundedPolygon Morph and keep spring progress in State<Float>
    // read solely inside graphicsLayer / drawBehind for 120 Hz zero-recomposition smoothness.
    remember { DefaultKeypadLayout.canonicalPolygonMorph }
    val pressProgressState = animateFloatAsState(
        targetValue = if (isPressed || showModePicker) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "mode_cycle_press_morph",
    )

    val isDefaultScientific = activeContext == KeypadContext.SCIENTIFIC
    val containerColor by animateColorAsState(
        targetValue = if (isDefaultScientific) {
            scheme.primaryContainer
        } else {
            scheme.tertiaryContainer
        },
        animationSpec = tween(durationMillis = 200),
        label = "mode_cycle_container_color",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isDefaultScientific) {
            scheme.onPrimaryContainer
        } else {
            scheme.onTertiaryContainer
        },
        animationSpec = tween(durationMillis = 200),
        label = "mode_cycle_content_color",
    )
    val accentOutline by animateColorAsState(
        targetValue = if (isDefaultScientific) {
            scheme.primary.copy(alpha = 0.42f)
        } else {
            scheme.tertiary.copy(alpha = 0.50f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "mode_cycle_outline_color",
    )

    val restRadiusFraction = (prefs.cornerRoundness * 0.46f).coerceIn(0.14f, 0.46f)
    val pressedRadiusFraction = (restRadiusFraction + 0.18f).coerceIn(0.32f, 0.50f)
    val showBorder = prefs.showKeyBorders
    val density = LocalDensity.current
    val modeSwipeThresholdPx = remember(density) { with(density) { 20.dp.toPx() } }
    var modeHorizontalDragSum by remember { mutableFloatStateOf(0f) }

    val activeTitle = stringResource(activeContext.titleRes)
    val keyContentDesc = stringResource(R.string.cd_key_mode_cycle, activeTitle)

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
                val minDim = minOf(size.width, size.height).coerceAtLeast(1f)
                val p = pressProgressState.value.coerceIn(0f, 1f)
                val radFrac = restRadiusFraction + (pressedRadiusFraction - restRadiusFraction) * p
                val radiusPx = (minDim * radFrac).coerceIn(0f, minDim / 2f)
                val corner = CornerRadius(radiusPx, radiusPx)
                val fill = lerp(containerColor, scheme.primary, 0.18f * p)

                drawRoundRect(
                    color = fill,
                    cornerRadius = corner,
                )
                if (showBorder) {
                    drawRoundRect(
                        color = accentOutline,
                        cornerRadius = corner,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = keyContentDesc
                stateDescription = activeTitle
            }
            .pointerInput(activeContext, prefs.hapticsEnabled) {
                detectHorizontalDragGestures(
                    onDragStart = { modeHorizontalDragSum = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        modeHorizontalDragSum += dragAmount
                        // Natural carousel physics: swipe right-to-left brings next mode,
                        // swipe left-to-right brings previous mode.
                        if (modeHorizontalDragSum <= -modeSwipeThresholdPx) {
                            modeHorizontalDragSum = 0f
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectContext(activeContext.next())
                        } else if (modeHorizontalDragSum >= modeSwipeThresholdPx) {
                            modeHorizontalDragSum = 0f
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectContext(activeContext.previous())
                        }
                    },
                )
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onCycleContext()
                },
                onLongClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    showModePicker = true
                },
            ),
    ) {
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = activeContext.compactLabel,
                transitionSpec = { expressiveContentTransform() },
                label = "mode_cycle_label",
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }

        // Subtle 4-dot cycle progress indicator along the bottom edge
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeypadContext.entries.forEach { ctx ->
                val isActive = ctx == activeContext
                val dotWidth by animateDpAsState(
                    targetValue = if (isActive) 8.dp else 3.dp,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "mode_dot_width",
                )
                val dotColor by animateColorAsState(
                    targetValue = if (isActive) contentColor else contentColor.copy(alpha = 0.30f),
                    animationSpec = tween(durationMillis = 180),
                    label = "mode_dot_color",
                )
                Box(
                    modifier = Modifier
                        .size(width = dotWidth, height = 3.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }

        if (showModePicker) {
            KeypadContextSelectorPopup(
                activeContext = activeContext,
                onSelectContext = { chosen ->
                    showModePicker = false
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectContext(chosen)
                },
                onDismiss = { showModePicker = false },
            )
        }
    }
}

@Composable
private fun KeypadContextSelectorPopup(
    activeContext: KeypadContext,
    onSelectContext: (KeypadContext) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val verticalOffsetPx = remember(density) { with(density) { (-236).dp.roundToPx() } }
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(22.dp)
    val pickerTitle = stringResource(R.string.keypad_mode_picker_title)

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, verticalOffsetPx),
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = cardShape,
            color = colors.surfaceContainerHighest,
            tonalElevation = 6.dp,
            modifier = Modifier
                .width(236.dp)
                .border(
                    width = 1.dp,
                    color = colors.primary.copy(alpha = 0.35f),
                    shape = cardShape,
                ),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = pickerTitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
                val allContexts = KeypadContext.entries
                allContexts.forEachIndexed { idx, ctx ->
                    val isSelected = ctx == activeContext
                    val rowShape = ExpressiveShapeDefaults.byIndex(
                        index = idx,
                        size = allContexts.size,
                        outerCorner = 16.dp,
                        innerCorner = 6.dp,
                    )
                    val title = stringResource(ctx.titleRes)
                    val subtitle = stringResource(ctx.subtitleRes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(
                                if (isSelected) colors.primaryContainer else colors.surfaceContainerLow,
                            )
                            .clickable { onSelectContext(ctx) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 40.dp, minHeight = 28.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) {
                                        colors.primary
                                    } else {
                                        colors.surfaceContainerHigh
                                    },
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ctx.compactLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (isSelected) colors.onPrimary else colors.onSurface,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (isSelected) {
                                    colors.onPrimaryContainer
                                } else {
                                    colors.onSurface
                                },
                                maxLines = 1,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    colors.onPrimaryContainer.copy(alpha = 0.80f)
                                } else {
                                    colors.onSurfaceVariant
                                },
                                maxLines = 1,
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
    onPrimaryClick: () -> Unit,
    onSecondarySwipe: () -> Unit,
    onSelectVariant: (String) -> Unit,
    modifier: Modifier = Modifier,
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

    val isDestructiveKey = spec.actionType == KeyActionType.CLEAR ||
        spec.actionType == KeyActionType.BACKSPACE
    val hasSecondary = spec.secondaryGlyph != null

    val scheme = MaterialTheme.colorScheme
    remember { DefaultKeypadLayout.canonicalPolygonMorph }

    val baseContainerColor = when {
        isDestructiveKey -> lerp(scheme.surfaceContainerHighest, scheme.errorContainer, 0.32f)
        spec.toneRole == KeyToneRole.UTILITY -> scheme.surfaceContainerHighest
        spec.toneRole == KeyToneRole.OPERATOR -> scheme.secondaryContainer
        spec.toneRole == KeyToneRole.CONTEXTUAL -> lerp(
            scheme.surfaceContainerHigh,
            scheme.tertiaryContainer,
            0.46f,
        )
        else -> scheme.surfaceContainerHigh
    }

    val primaryContentColor = when {
        isDestructiveKey -> lerp(scheme.onSurface, scheme.error, 0.55f)
        spec.toneRole == KeyToneRole.OPERATOR -> scheme.onSecondaryContainer
        spec.toneRole == KeyToneRole.CONTEXTUAL -> scheme.primary
        else -> scheme.onSurface
    }

    val restRadiusFraction = (prefs.cornerRoundness * 0.46f).coerceIn(0.14f, 0.46f)
    val pressedRadiusFraction = (restRadiusFraction + 0.18f).coerceIn(0.32f, 0.50f)
    val showBorder = prefs.showKeyBorders
    val outlineColor = scheme.outlineVariant.copy(alpha = 0.22f)
    val activeOutlineColor = scheme.primary.copy(alpha = 0.50f)

    val resolvedContentDescription = when {
        spec.contentDescRes != null -> stringResource(spec.contentDescRes)
        spec.secondaryGlyph != null -> stringResource(
            R.string.cd_key_dual_template,
            spec.primaryGlyph,
            spec.secondaryGlyph,
        )
        else -> spec.primaryGlyph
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

                val radFrac = restRadiusFraction + (pressedRadiusFraction - restRadiusFraction) * pressP
                val radiusPx = (minDim * radFrac).coerceIn(0f, minDim / 2f)
                val corner = CornerRadius(radiusPx, radiusPx)
                val fill = lerp(baseContainerColor, scheme.primary, 0.22f * pressP)

                drawRoundRect(
                    color = fill,
                    cornerRadius = corner,
                )

                if (showBorder) {
                    val strokeColor = lerp(outlineColor, activeOutlineColor, pressP)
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
                onLongClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    if (spec.variants.isNotEmpty()) {
                        showVariantsPopup = true
                    } else if (spec.secondaryInsert != null) {
                        onSecondarySwipe()
                    }
                },
            )
            .pointerInput(spec.id, spec.secondaryInsert, prefs.hapticsEnabled) {
                if (spec.secondaryInsert != null) {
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
                                onSecondarySwipe()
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
        val isContextualSlot = spec.toneRole == KeyToneRole.CONTEXTUAL
        if (hasSecondary) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 6.dp)
                    .clip(PillShape)
                    .background(scheme.surface.copy(alpha = 0.24f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isContextualSlot) {
                    AnimatedContent(
                        targetState = spec.secondaryGlyph.orEmpty(),
                        transitionSpec = {
                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.86f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.90f))
                        },
                        label = "ctx_secondary_glyph",
                    ) { secGlyph ->
                        Text(
                            text = secGlyph,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant.copy(alpha = 0.88f),
                        )
                    }
                } else {
                    Text(
                        text = spec.secondaryGlyph.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.88f),
                    )
                }
            }
        }

        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            if (spec.actionType == KeyActionType.BACKSPACE) {
                Icon(
                    imageVector = GeekulatorIcons.Backspace,
                    contentDescription = null,
                    tint = primaryContentColor,
                    modifier = Modifier.size(22.dp),
                )
            } else if (isContextualSlot) {
                AnimatedContent(
                    targetState = spec.primaryGlyph,
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(initialScale = 0.86f)) togetherWith
                            (fadeOut(tween(100)) + scaleOut(targetScale = 0.92f))
                    },
                    label = "ctx_primary_glyph",
                ) { priGlyph ->
                    Text(
                        text = priGlyph,
                        style = MaterialTheme.typography.titleLarge,
                        color = primaryContentColor,
                    )
                }
            } else {
                Text(
                    text = spec.primaryGlyph,
                    style = MaterialTheme.typography.titleLarge,
                    color = primaryContentColor,
                )
            }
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
