package com.geekulator.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.zIndex
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import com.geekulator.app.R
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.ui.features.calculator.KeypadContext
import com.geekulator.app.ui.theme.ExpressiveHaptics
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.destructiveKeyContainer
import com.geekulator.app.ui.theme.destructiveKeyContent
import com.geekulator.app.ui.theme.expressiveContentTransform
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.withTimeoutOrNull

private const val MAX_KEYPAD_FONT_SCALE = 1.15f
private const val EQUALS_GLYPH = "="

enum class KeyToneRole {
    NUMERIC,
    OPERATOR,
    UTILITY,
    CONTEXTUAL,
    MODE_CYCLE,
    COMMIT,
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
        lcmLabel: String = "lcm",
        gcdLabel: String = "gcd",
    ): List<List<KeypadKeySpec>> {
        val (slotRow2Col5, slotRow3Col5, slotRow5Col3) = contextualSlotsFor(context)
        val useNumberTheoryOps = context == KeypadContext.SCIENTIFIC ||
            context == KeypadContext.UNITS ||
            context == KeypadContext.LOGIC
        val useRoundingRparen = context != KeypadContext.LOGIC
        val isLogicMode = context == KeypadContext.LOGIC
        val useCommaPrimary = numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
        val useAsteriskPrimary = multiplicationSignStyle == MultiplicationSignStyle.ASTERISK
        val mulPrimary = if (useAsteriskPrimary) "*" else "×"
        val mulAlt = if (useAsteriskPrimary) "×" else "*"
        val multiplyKey = if (useNumberTheoryOps) {
            KeypadKeySpec(
                id = "mul",
                primaryGlyph = mulPrimary,
                primaryInsert = mulPrimary,
                secondaryGlyph = lcmLabel,
                secondaryInsert = "lcm(|; )",
                variants = listOf(mulAlt, "lcm(|; )", "d/dx(|)"),
                toneRole = KeyToneRole.OPERATOR,
            )
        } else {
            KeypadKeySpec(
                id = "mul",
                primaryGlyph = mulPrimary,
                primaryInsert = mulPrimary,
                secondaryGlyph = "d/dx",
                secondaryInsert = "d/dx(|)",
                variants = listOf(mulAlt, "d/dx(|)"),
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
                if (useRoundingRparen) {
                    KeypadKeySpec(
                        id = "rparen",
                        primaryGlyph = ")",
                        primaryInsert = ")",
                        secondaryGlyph = "⌊⌉",
                        secondaryInsert = "round(|)",
                        variants = listOf("round(|)", "floor(|)", "ceil(|)", "; ", "]", "}"),
                        toneRole = KeyToneRole.UTILITY,
                    )
                } else {
                    KeypadKeySpec(
                        id = "rparen",
                        primaryGlyph = ")",
                        primaryInsert = ")",
                        secondaryGlyph = ";",
                        secondaryInsert = "; ",
                        variants = listOf("]", "}", "; "),
                        toneRole = KeyToneRole.UTILITY,
                    )
                },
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
            // Keep trig & log/exp shortcuts across modes so identity verification stays fast
            listOf(
                KeypadKeySpec(
                    id = "num7",
                    primaryGlyph = "7",
                    secondaryGlyph = "sin",
                    secondaryInsert = "sin(",
                    variants = listOf("sin(", "csc(", "sinh(", "asin("),
                    toneRole = KeyToneRole.NUMERIC,
                ),
                KeypadKeySpec(
                    id = "num8",
                    primaryGlyph = "8",
                    secondaryGlyph = "cos",
                    secondaryInsert = "cos(",
                    variants = listOf("cos(", "sec(", "cosh(", "acos("),
                    toneRole = KeyToneRole.NUMERIC,
                ),
                KeypadKeySpec(
                    id = "num9",
                    primaryGlyph = "9",
                    secondaryGlyph = "tan",
                    secondaryInsert = "tan(",
                    variants = listOf("tan(", "cot(", "tanh(", "atan("),
                    toneRole = KeyToneRole.NUMERIC,
                ),
                if (useNumberTheoryOps) {
                    KeypadKeySpec(
                        id = "div",
                        primaryGlyph = "÷",
                        primaryInsert = "÷",
                        secondaryGlyph = gcdLabel,
                        secondaryInsert = "gcd(|; )",
                        variants = listOf("/", "gcd(|; )", " to "),
                        toneRole = KeyToneRole.OPERATOR,
                    )
                } else {
                    KeypadKeySpec(
                        id = "div",
                        primaryGlyph = "÷",
                        primaryInsert = "÷",
                        secondaryGlyph = "to",
                        secondaryInsert = " to ",
                        variants = listOf("/", " to "),
                        toneRole = KeyToneRole.OPERATOR,
                    )
                },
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
                if (isLogicMode) {
                    KeypadKeySpec(
                        id = "num1",
                        primaryGlyph = "1",
                        secondaryGlyph = "<",
                        secondaryInsert = " < ",
                        variants = listOf(" < ", " ≤ "),
                        toneRole = KeyToneRole.NUMERIC,
                    )
                } else {
                    KeypadKeySpec(
                        id = "num1",
                        primaryGlyph = "1",
                        secondaryGlyph = "asin",
                        secondaryInsert = "asin(",
                        variants = listOf("asin(", "acsc(", "asinh(", "acsch("),
                        toneRole = KeyToneRole.NUMERIC,
                    )
                },
                if (isLogicMode) {
                    KeypadKeySpec(
                        id = "num2",
                        primaryGlyph = "2",
                        secondaryGlyph = ">",
                        secondaryInsert = " > ",
                        variants = listOf(" > ", " ≥ "),
                        toneRole = KeyToneRole.NUMERIC,
                    )
                } else {
                    KeypadKeySpec(
                        id = "num2",
                        primaryGlyph = "2",
                        secondaryGlyph = "acos",
                        secondaryInsert = "acos(",
                        variants = listOf("acos(", "asec(", "acosh(", "asech("),
                        toneRole = KeyToneRole.NUMERIC,
                    )
                },
                if (isLogicMode) {
                    KeypadKeySpec(
                        id = "num3",
                        primaryGlyph = "3",
                        secondaryGlyph = "T/F",
                        secondaryInsert = "true",
                        variants = listOf("true", "false", " xor "),
                        toneRole = KeyToneRole.NUMERIC,
                    )
                } else {
                    KeypadKeySpec(
                        id = "num3",
                        primaryGlyph = "3",
                        secondaryGlyph = "atan",
                        secondaryInsert = "atan(",
                        variants = listOf("atan(", "acot(", "atanh(", "acoth("),
                        toneRole = KeyToneRole.NUMERIC,
                    )
                },
                if (useNumberTheoryOps) {
                    KeypadKeySpec(
                        id = "sub",
                        primaryGlyph = "−",
                        primaryInsert = "−",
                        secondaryGlyph = "mod",
                        secondaryInsert = "mod(|; )",
                        variants = listOf("-", "mod(|; )", "∫(|, )  dx"),
                        toneRole = KeyToneRole.OPERATOR,
                    )
                } else {
                    KeypadKeySpec(
                        id = "sub",
                        primaryGlyph = "−",
                        primaryInsert = "−",
                        secondaryGlyph = "∫",
                        secondaryInsert = "∫(|, )  dx",
                        variants = listOf("-", "∫(|, )  dx"),
                        toneRole = KeyToneRole.OPERATOR,
                    )
                },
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
            // Row 5: 0, ., [Contextual Slot 3], % (or `if` in Logic mode), = (uniform 5x5 single-cell grid)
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
                if (isLogicMode) {
                    KeypadKeySpec(
                        id = "percent",
                        primaryGlyph = "if",
                        primaryInsert = "if(|; ; )",
                        secondaryGlyph = "not",
                        secondaryInsert = "not ",
                        variants = listOf("true", "false", "not ", "; "),
                        toneRole = KeyToneRole.CONTEXTUAL,
                    )
                } else {
                    KeypadKeySpec(
                        id = "percent",
                        primaryGlyph = "%",
                        primaryInsert = "%",
                        secondaryGlyph = "‰",
                        secondaryInsert = "‰",
                        variants = listOf("‰"),
                        toneRole = KeyToneRole.OPERATOR,
                    )
                },
                KeypadKeySpec(
                    id = "commit_equals",
                    primaryGlyph = EQUALS_GLYPH,
                    primaryInsert = EQUALS_GLYPH,
                    secondaryGlyph = "≠",
                    secondaryInsert = "≠",
                    variants = listOf("≠", "==", "<", "≤", ">", "≥"),
                    toneRole = KeyToneRole.COMMIT,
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
                primaryGlyph = "!",
                primaryInsert = "!",
                secondaryGlyph = "Γ",
                secondaryInsert = "gamma(",
                variants = listOf("gamma(", "x", "y", "n"),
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

        KeypadContext.LOGIC -> Triple(
            KeypadKeySpec(
                id = "ctx_r2c5",
                primaryGlyph = "==",
                primaryInsert = " == ",
                secondaryGlyph = "≠",
                secondaryInsert = " ≠ ",
                variants = listOf(" ≠ ", " < ", " ≤ ", " > ", " ≥ ", " == "),
                toneRole = KeyToneRole.CONTEXTUAL,
            ),
            KeypadKeySpec(
                id = "ctx_r3c5",
                primaryGlyph = "and",
                primaryInsert = " and ",
                secondaryGlyph = "or",
                secondaryInsert = " or ",
                variants = listOf(" or ", " xor ", " not ", " ∧ ", " ∨ ", " ⊕ "),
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
    val lcmLabel = stringResource(R.string.key_shortcut_lcm)
    val gcdLabel = stringResource(R.string.key_shortcut_gcd)
    val rows = remember(keypadContext, numberFormatStyle, multiplicationSignStyle, lcmLabel, gcdLabel) {
        DefaultKeypadLayout.rowsFor(
            context = keypadContext,
            numberFormatStyle = numberFormatStyle,
            multiplicationSignStyle = multiplicationSignStyle,
            lcmLabel = lcmLabel,
            gcdLabel = gcdLabel,
        )
    }

    var pressedCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }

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
                rows.forEachIndexed { rowIdx, rowSpecs ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        rowSpecs.forEachIndexed { colIdx, spec ->
                            val isNeighborPressed = themePrefs.neighborRippleEnabled &&
                                pressedCell != null &&
                                pressedCell != (rowIdx to colIdx) &&
                                abs(pressedCell!!.first - rowIdx) <= 1 &&
                                abs(pressedCell!!.second - colIdx) <= 1
                            when (spec.toneRole) {
                                KeyToneRole.MODE_CYCLE -> {
                                    ContextualModeCycleKey(
                                        activeContext = keypadContext,
                                        onCycleContext = onCycleKeypadContext,
                                        onSelectContext = onSelectKeypadContext,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }

                                else -> {
                                    MorphingExpressiveKey(
                                        spec = spec,
                                        isNeighborPressed = isNeighborPressed,
                                        onPressStateChanged = { isDown ->
                                            val cell = rowIdx to colIdx
                                            pressedCell = when {
                                                isDown -> cell
                                                pressedCell == cell -> null
                                                else -> pressedCell
                                            }
                                        },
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
                                            .weight(1f)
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
    val hostView = LocalView.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val scheme = MaterialTheme.colorScheme

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isGesturePressed by remember { mutableStateOf(false) }
    var showModePicker by remember { mutableStateOf(false) }
    var hoveredModeIndex by remember { mutableStateOf<Int?>(null) }
    var keyPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var modePopupScreenOrigin by remember { mutableStateOf<(() -> Offset)?>(null) }
    val modeBounds = remember { mutableStateMapOf<Int, Rect>() }

    val enabledContexts = remember(prefs.keypadModeOrder, prefs.disabledKeypadModes) {
        prefs.orderedEnabledKeypadContexts()
    }
    val latestEnabledContexts by rememberUpdatedState(enabledContexts)
    val latestActiveContext by rememberUpdatedState(activeContext)
    val latestOnCycleContext by rememberUpdatedState(onCycleContext)
    val latestOnSelectContext by rememberUpdatedState(onSelectContext)
    val latestHaptics by rememberUpdatedState(prefs.hapticsEnabled)

    // Cache canonical RoundedPolygon Morph and keep spring progress in State<Float>
    // read solely inside graphicsLayer / drawBehind for 120 Hz zero-recomposition smoothness.
    remember { DefaultKeypadLayout.canonicalPolygonMorph }
    val pressProgressState = animateFloatAsState(
        targetValue = if (isPressed || isGesturePressed || showModePicker) 1f else 0f,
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

    val restRadiusFraction = (prefs.cornerRoundness * 0.46f).coerceIn(0.0046f, 0.46f)
    val pressedRadiusFraction = (restRadiusFraction + 0.14f).coerceIn(0.08f, 0.50f)
    val showBorder = prefs.showKeyBorders
    val density = LocalDensity.current
    val modeSwipeThresholdPx = remember(density) { with(density) { 44.dp.toPx() } }
    val dragActivationSlopPx = remember(density) { with(density) { 10.dp.toPx() } }
    val hitTolerancePx = remember(density) { with(density) { 48.dp.toPx() } }

    val activeTitle = stringResource(activeContext.titleRes)
    val keyContentDesc = stringResource(R.string.cd_key_mode_cycle, activeTitle)

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .onGloballyPositioned { coords ->
                keyPosInRoot = coords.positionInRoot()
            }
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
            .pointerInput(Unit) {
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isGesturePressed = true
                    var lastPos = down.position
                    var horizontalAccum = 0f
                    var didHorizontalSwipe = false
                    var pointerReleased = false

                    var currentScrubContext = latestActiveContext
                    val beforeLongPress = withTimeoutOrNull(longPressTimeout) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                pointerReleased = true
                                break
                            }
                            val dx = change.position.x - lastPos.x
                            lastPos = change.position
                            horizontalAccum += dx
                            if (horizontalAccum <= -modeSwipeThresholdPx) {
                                change.consume()
                                horizontalAccum += modeSwipeThresholdPx
                                didHorizontalSwipe = true
                                currentScrubContext = currentScrubContext.previous(latestEnabledContexts)
                                if (latestHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnSelectContext(currentScrubContext)
                                break
                            } else if (horizontalAccum >= modeSwipeThresholdPx) {
                                change.consume()
                                horizontalAccum -= modeSwipeThresholdPx
                                didHorizontalSwipe = true
                                currentScrubContext = currentScrubContext.next(latestEnabledContexts)
                                if (latestHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnSelectContext(currentScrubContext)
                                break
                            }
                        }
                    }

                    if (didHorizontalSwipe) {
                        // Continuous horizontal mode scrubbing for as long as the user drags
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) break
                            val dx = change.position.x - lastPos.x
                            lastPos = change.position
                            horizontalAccum += dx
                            if (horizontalAccum <= -modeSwipeThresholdPx) {
                                change.consume()
                                horizontalAccum += modeSwipeThresholdPx
                                currentScrubContext = currentScrubContext.previous(latestEnabledContexts)
                                if (latestHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnSelectContext(currentScrubContext)
                            } else if (horizontalAccum >= modeSwipeThresholdPx) {
                                change.consume()
                                horizontalAccum -= modeSwipeThresholdPx
                                currentScrubContext = currentScrubContext.next(latestEnabledContexts)
                                if (latestHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnSelectContext(currentScrubContext)
                            }
                        }
                        isGesturePressed = false
                        return@awaitEachGesture
                    }

                    if (pointerReleased || beforeLongPress != null) {
                        isGesturePressed = false
                        if (latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        latestOnCycleContext()
                        return@awaitEachGesture
                    }

                    // Long-press triggered: open mode picker and track Gboard-style drag-to-select
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    modeBounds.clear()
                    showModePicker = true
                    hoveredModeIndex = null
                    val anchorPos = lastPos
                    var hasDraggedAfterLongPress = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            isGesturePressed = false
                            if (hasDraggedAfterLongPress) {
                                val chosenIdx = hoveredModeIndex
                                showModePicker = false
                                hoveredModeIndex = null
                                val list = latestEnabledContexts
                                if (chosenIdx != null && chosenIdx in list.indices) {
                                    if (latestHaptics) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    latestOnSelectContext(list[chosenIdx])
                                }
                            } else {
                                // User held and lifted without dragging: keep picker open for tap
                                hoveredModeIndex = null
                            }
                            break
                        }

                        val distFromAnchor = hypot(
                            (change.position.x - anchorPos.x).toDouble(),
                            (change.position.y - anchorPos.y).toDouble(),
                        ).toFloat()
                        if (!hasDraggedAfterLongPress && distFromAnchor >= dragActivationSlopPx) {
                            hasDraggedAfterLongPress = true
                        }
                        if (hasDraggedAfterLongPress) {
                            change.consume()
                            val popupOrigin = modePopupScreenOrigin?.invoke()
                            if (popupOrigin != null) {
                                val hostLoc = IntArray(2)
                                hostView.getLocationOnScreen(hostLoc)
                                val fingerScreen = Offset(
                                    hostLoc[0] + keyPosInRoot.x + change.position.x,
                                    hostLoc[1] + keyPosInRoot.y + change.position.y,
                                )
                                val fingerInPopup = fingerScreen - popupOrigin
                                val nextHover = findNearestHoveredIndex(
                                    fingerOnScreen = fingerInPopup,
                                    itemBounds = modeBounds,
                                    tolerancePx = hitTolerancePx,
                                )
                                if (nextHover != hoveredModeIndex) {
                                    hoveredModeIndex = nextHover
                                    if (nextHover != null && latestHaptics) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        }
                    }
                }
            },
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

        // Subtle cycle progress indicator dots matching enabled keypad modes
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            enabledContexts.forEach { ctx ->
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
                contexts = enabledContexts,
                activeContext = activeContext,
                hoveredIndex = hoveredModeIndex,
                onPopupOriginReady = { provider -> modePopupScreenOrigin = provider },
                onItemBoundsChanged = { idx, rect -> modeBounds[idx] = rect },
                onSelectContext = { chosen ->
                    showModePicker = false
                    hoveredModeIndex = null
                    modePopupScreenOrigin = null
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectContext(chosen)
                },
                onDismiss = {
                    showModePicker = false
                    hoveredModeIndex = null
                    modePopupScreenOrigin = null
                },
            )
        }
    }
}

@Composable
private fun KeypadContextSelectorPopup(
    contexts: List<KeypadContext>,
    activeContext: KeypadContext,
    hoveredIndex: Int?,
    onPopupOriginReady: (() -> Offset) -> Unit,
    onItemBoundsChanged: (Int, Rect) -> Unit,
    onSelectContext: (KeypadContext) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val estimatedHeightDp = (52 + contexts.size * 50).coerceAtMost(310)
    val verticalOffsetPx = remember(density, estimatedHeightDp) {
        with(density) { (-estimatedHeightDp).dp.roundToPx() }
    }
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(22.dp)
    val pickerTitle = stringResource(R.string.keypad_mode_picker_title)

    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.62f,
                stiffness = 460f,
            ),
        )
    }

    BackHandler(onBack = onDismiss)

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, verticalOffsetPx),
        onDismissRequest = onDismiss,
    ) {
        val popupView = LocalView.current
        LaunchedEffect(popupView) {
            onPopupOriginReady {
                val loc = IntArray(2)
                popupView.getLocationOnScreen(loc)
                Offset(loc[0].toFloat(), loc[1].toFloat())
            }
        }
        Surface(
            shape = cardShape,
            color = colors.surfaceContainerHighest,
            tonalElevation = 6.dp,
            modifier = Modifier
                .width(240.dp)
                .graphicsLayer {
                    val p = enterAnim.value
                    val s = 0.78f + 0.22f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 14.dp.toPx()
                }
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
                contexts.forEachIndexed { idx, ctx ->
                    val isSelected = ctx == activeContext
                    val isHovered = hoveredIndex == idx
                    val hasAnyHover = hoveredIndex != null
                    val rowShape = ExpressiveShapeDefaults.byIndex(
                        index = idx,
                        size = contexts.size,
                        outerCorner = 16.dp,
                        innerCorner = 6.dp,
                    )
                    val rowScale by animateFloatAsState(
                        targetValue = when {
                            isHovered -> 1.05f
                            hasAnyHover -> 0.97f
                            else -> 1f
                        },
                        animationSpec = spring(
                            dampingRatio = 0.56f,
                            stiffness = 480f,
                        ),
                        label = "mode_picker_row_scale",
                    )
                    val rowBg by animateColorAsState(
                        targetValue = when {
                            isHovered -> colors.primary
                            isSelected -> colors.primaryContainer
                            else -> colors.surfaceContainerLow
                        },
                        animationSpec = tween(110),
                        label = "mode_picker_row_bg",
                    )
                    val title = stringResource(ctx.titleRes)
                    val subtitle = stringResource(ctx.subtitleRes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isHovered) 2f else 0f)
                            .onGloballyPositioned { coords ->
                                onItemBoundsChanged(idx, coords.boundsInRoot())
                            }
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                alpha = if (hasAnyHover && !isHovered) 0.72f else 1f
                            }
                            .clip(rowShape)
                            .background(rowBg)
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
                                    when {
                                        isHovered -> colors.onPrimary.copy(alpha = 0.22f)
                                        isSelected -> colors.primary
                                        else -> colors.surfaceContainerHigh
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
                                color = when {
                                    isHovered -> colors.onPrimary
                                    isSelected -> colors.onPrimary
                                    else -> colors.onSurface
                                },
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = when {
                                    isHovered -> colors.onPrimary
                                    isSelected -> colors.onPrimaryContainer
                                    else -> colors.onSurface
                                },
                                maxLines = 1,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isHovered -> colors.onPrimary.copy(alpha = 0.86f)
                                    isSelected -> colors.onPrimaryContainer.copy(alpha = 0.80f)
                                    else -> colors.onSurfaceVariant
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
    isNeighborPressed: Boolean = false,
    onPressStateChanged: (Boolean) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val hostView = LocalView.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }
    val dragActivationSlopPx = remember(density) { with(density) { 10.dp.toPx() } }
    val hitTolerancePx = remember(density) { with(density) { 52.dp.toPx() } }

    var isGesturePressed by remember { mutableStateOf(false) }
    var isSwipingUp by remember { mutableStateOf(false) }
    var showVariantsPopup by remember { mutableStateOf(false) }
    var hoveredVariantIndex by remember { mutableStateOf<Int?>(null) }
    var keyPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var variantPopupScreenOrigin by remember { mutableStateOf<(() -> Offset)?>(null) }
    val variantBounds = remember { mutableStateMapOf<Int, Rect>() }

    val latestSpec by rememberUpdatedState(spec)
    val latestOnPrimaryClick by rememberUpdatedState(onPrimaryClick)
    val latestOnSecondarySwipe by rememberUpdatedState(onSecondarySwipe)
    val latestOnSelectVariant by rememberUpdatedState(onSelectVariant)
    val latestHaptics by rememberUpdatedState(prefs.hapticsEnabled)
    val latestHapticStyle by rememberUpdatedState(prefs.hapticStyle)
    val latestOnPressStateChanged by rememberUpdatedState(onPressStateChanged)

    // Keep neighbor ripple strictly tied to active physical press (never stuck on popups or cancellation)
    LaunchedEffect(isGesturePressed, showVariantsPopup) {
        latestOnPressStateChanged(isGesturePressed && !showVariantsPopup)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnPressStateChanged(false) }
    }

    val activeInteraction = isGesturePressed || isSwipingUp || showVariantsPopup

    // Kept as State<Float> and read only inside drawBehind / graphicsLayer (zero recomposition per frame)
    val pressProgressState = animateFloatAsState(
        targetValue = if (activeInteraction) 1f else 0f,
        animationSpec = spring(
            dampingRatio = bounce.dampingRatio,
            stiffness = bounce.stiffness,
        ),
        label = "key_press_progress",
    )
    val neighborProgressState = animateFloatAsState(
        targetValue = if (isNeighborPressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 460f,
        ),
        label = "key_neighbor_progress",
    )

    val isDestructiveKey = spec.actionType == KeyActionType.CLEAR ||
        spec.actionType == KeyActionType.BACKSPACE
    val hasSecondary = spec.secondaryGlyph != null

    val scheme = MaterialTheme.colorScheme
    remember { DefaultKeypadLayout.canonicalPolygonMorph }

    val colorLayout = prefs.keyColorLayout
    val targetContainerColor = when (colorLayout) {
        KeyColorLayout.MINIMAL -> when {
            spec.toneRole == KeyToneRole.COMMIT -> scheme.primary
            isDestructiveKey && prefs.classicDestructiveColors ->
                scheme.destructiveKeyContainer(true)
            spec.toneRole == KeyToneRole.OPERATOR || spec.toneRole == KeyToneRole.CONTEXTUAL ||
                spec.toneRole == KeyToneRole.UTILITY -> scheme.surfaceContainerHighest
            else -> scheme.surfaceContainerHigh
        }
        KeyColorLayout.BALANCED -> when {
            spec.toneRole == KeyToneRole.COMMIT -> scheme.primary
            isDestructiveKey -> scheme.destructiveKeyContainer(prefs.classicDestructiveColors)
            spec.toneRole == KeyToneRole.UTILITY -> scheme.surfaceContainerHighest
            spec.toneRole == KeyToneRole.OPERATOR -> scheme.secondaryContainer
            spec.toneRole == KeyToneRole.CONTEXTUAL -> lerp(
                scheme.surfaceContainerHigh,
                scheme.tertiaryContainer,
                0.46f,
            )
            else -> scheme.surfaceContainerHigh
        }
        KeyColorLayout.VIBRANT -> when {
            spec.toneRole == KeyToneRole.COMMIT -> scheme.primary
            isDestructiveKey -> scheme.destructiveKeyContainer(prefs.classicDestructiveColors)
            spec.toneRole == KeyToneRole.UTILITY -> lerp(
                scheme.surfaceContainerHighest,
                scheme.secondaryContainer,
                0.55f,
            )
            spec.toneRole == KeyToneRole.OPERATOR -> scheme.secondaryContainer
            spec.toneRole == KeyToneRole.CONTEXTUAL -> scheme.tertiaryContainer
            else -> lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.18f)
        }
    }
    val baseContainerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 180),
        label = "key_container_color",
    )

    val targetContentColor = when (colorLayout) {
        KeyColorLayout.MINIMAL -> when {
            spec.toneRole == KeyToneRole.COMMIT -> scheme.onPrimary
            isDestructiveKey && prefs.classicDestructiveColors ->
                scheme.destructiveKeyContent(true)
            spec.toneRole == KeyToneRole.CONTEXTUAL -> scheme.primary
            else -> scheme.onSurface
        }
        KeyColorLayout.BALANCED -> when {
            spec.toneRole == KeyToneRole.COMMIT -> scheme.onPrimary
            isDestructiveKey -> scheme.destructiveKeyContent(prefs.classicDestructiveColors)
            spec.toneRole == KeyToneRole.OPERATOR -> scheme.onSecondaryContainer
            spec.toneRole == KeyToneRole.CONTEXTUAL -> scheme.primary
            else -> scheme.onSurface
        }
        KeyColorLayout.VIBRANT -> when {
            spec.toneRole == KeyToneRole.COMMIT -> scheme.onPrimary
            isDestructiveKey -> scheme.destructiveKeyContent(prefs.classicDestructiveColors)
            spec.toneRole == KeyToneRole.OPERATOR -> scheme.onSecondaryContainer
            spec.toneRole == KeyToneRole.CONTEXTUAL -> scheme.onTertiaryContainer
            else -> scheme.onSurface
        }
    }
    val primaryContentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(durationMillis = 180),
        label = "key_content_color",
    )

    val restRadiusFraction = (prefs.cornerRoundness * 0.46f).coerceIn(0.0046f, 0.46f)
    val pressedRadiusFraction = (restRadiusFraction + 0.14f).coerceIn(0.08f, 0.50f)
    val showBorder = prefs.showKeyBorders
    val outlineColor = scheme.outlineVariant.copy(alpha = 0.22f)
    val activeOutlineColor = scheme.primary.copy(alpha = 0.50f)

    val speakablePrimary = MathAccessibility.speakableSymbol(spec.primaryGlyph)
    val speakableSecondary = spec.secondaryGlyph?.let { MathAccessibility.speakableSymbol(it) }
    val resolvedContentDescription = when {
        spec.contentDescRes != null -> stringResource(spec.contentDescRes)
        speakableSecondary != null -> stringResource(
            R.string.cd_key_dual_template,
            speakablePrimary,
            speakableSecondary,
        )
        else -> speakablePrimary
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .onGloballyPositioned { coords ->
                keyPosInRoot = coords.positionInRoot()
            }
            .graphicsLayer {
                val p = pressProgressState.value.coerceIn(0f, 1f)
                val n = neighborProgressState.value.coerceIn(0f, 1f)
                val s = (1f - (1f - bounce.pressedScale) * p) * (1f - 0.018f * n)
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                // Executed exclusively in the Draw phase: zero recomposition or relayout!
                val minDim = minOf(size.width, size.height).coerceAtLeast(1f)
                val pressP = pressProgressState.value.coerceIn(0f, 1f)
                val neighborP = neighborProgressState.value.coerceIn(0f, 1f)

                val targetPressedRad = if (spec.toneRole == KeyToneRole.COMMIT) {
                    0.50f
                } else {
                    pressedRadiusFraction
                }
                val radFrac = restRadiusFraction + (targetPressedRad - restRadiusFraction) * pressP
                val radiusPx = (minDim * radFrac).coerceIn(0f, minDim / 2f)
                val corner = CornerRadius(radiusPx, radiusPx)
                val fill = lerp(baseContainerColor, scheme.primary, 0.22f * pressP + 0.07f * neighborP)

                drawRoundRect(
                    color = fill,
                    cornerRadius = corner,
                )

                if (showBorder || neighborP > 0.01f) {
                    val strokeColor = if (showBorder) {
                        lerp(outlineColor, activeOutlineColor, (pressP + 0.35f * neighborP).coerceIn(0f, 1f))
                    } else {
                        activeOutlineColor.copy(alpha = 0.28f * neighborP)
                    }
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
            .pointerInput(spec.id) {
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isGesturePressed = true
                    isSwipingUp = false
                    try {
                    var lastPos = down.position
                    var verticalAccum = 0f
                    var pointerReleased = false

                    val beforeLongPress = withTimeoutOrNull(longPressTimeout) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                pointerReleased = true
                                break
                            }
                            val dy = change.position.y - lastPos.y
                            lastPos = change.position
                            verticalAccum += dy
                            if (latestSpec.secondaryInsert != null &&
                                verticalAccum <= -swipeThresholdPx &&
                                !isSwipingUp
                            ) {
                                change.consume()
                                isSwipingUp = true
                                if (latestHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    }

                    if (pointerReleased || beforeLongPress != null) {
                        isGesturePressed = false
                        if (isSwipingUp) {
                            isSwipingUp = false
                            latestOnSecondarySwipe()
                        } else {
                            val hapticEvent = when {
                                latestSpec.actionType == KeyActionType.COMMIT ->
                                    ExpressiveHaptics.Event.KEY_COMMIT
                                latestSpec.actionType == KeyActionType.CLEAR ||
                                    latestSpec.actionType == KeyActionType.BACKSPACE ->
                                    ExpressiveHaptics.Event.KEY_DESTRUCTIVE
                                latestSpec.toneRole == KeyToneRole.OPERATOR ||
                                    latestSpec.toneRole == KeyToneRole.CONTEXTUAL ->
                                    ExpressiveHaptics.Event.KEY_OPERATOR
                                else -> ExpressiveHaptics.Event.KEY_NUMERIC
                            }
                            ExpressiveHaptics.perform(
                                view = hostView,
                                enabled = latestHaptics,
                                style = latestHapticStyle,
                                event = hapticEvent,
                            )
                            latestOnPrimaryClick()
                        }
                        return@awaitEachGesture
                    }

                    if (isSwipingUp) {
                        // Swipe-up already latched before long-press; wait for release to commit secondary
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                        isGesturePressed = false
                        isSwipingUp = false
                        latestOnSecondarySwipe()
                        return@awaitEachGesture
                    }

                    // Long-press triggered!
                    val currentSpec = latestSpec
                    if (latestHaptics) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    if (currentSpec.variants.isNotEmpty()) {
                        variantBounds.clear()
                        showVariantsPopup = true
                        hoveredVariantIndex = null
                        val anchorPos = lastPos
                        var hasDraggedAfterLongPress = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                isGesturePressed = false
                                if (hasDraggedAfterLongPress) {
                                    val chosenIdx = hoveredVariantIndex
                                    showVariantsPopup = false
                                    hoveredVariantIndex = null
                                    val variantsList = latestSpec.variants
                                    if (chosenIdx != null && chosenIdx in variantsList.indices) {
                                        if (latestHaptics) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        latestOnSelectVariant(variantsList[chosenIdx])
                                    }
                                } else {
                                    // Held and released without dragging: keep popup open awaiting click
                                    hoveredVariantIndex = null
                                }
                                break
                            }

                            val distFromAnchor = hypot(
                                (change.position.x - anchorPos.x).toDouble(),
                                (change.position.y - anchorPos.y).toDouble(),
                            ).toFloat()
                            if (!hasDraggedAfterLongPress && distFromAnchor >= dragActivationSlopPx) {
                                hasDraggedAfterLongPress = true
                            }
                            if (hasDraggedAfterLongPress) {
                                change.consume()
                                val popupOrigin = variantPopupScreenOrigin?.invoke()
                                if (popupOrigin != null) {
                                    val hostLoc = IntArray(2)
                                    hostView.getLocationOnScreen(hostLoc)
                                    val fingerScreen = Offset(
                                        hostLoc[0] + keyPosInRoot.x + change.position.x,
                                        hostLoc[1] + keyPosInRoot.y + change.position.y,
                                    )
                                    val fingerInPopup = fingerScreen - popupOrigin
                                    val nextHover = findNearestHoveredIndex(
                                        fingerOnScreen = fingerInPopup,
                                        itemBounds = variantBounds,
                                        tolerancePx = hitTolerancePx,
                                    )
                                    if (nextHover != hoveredVariantIndex) {
                                        hoveredVariantIndex = nextHover
                                        if (nextHover != null && latestHaptics) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (currentSpec.secondaryInsert != null) {
                        isGesturePressed = false
                        latestOnSecondarySwipe()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                    } else {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                        isGesturePressed = false
                    }
                    } finally {
                        isGesturePressed = false
                    }
                }
            },
    ) {
        val isContextualSlot = spec.toneRole == KeyToneRole.CONTEXTUAL || spec.id == "percent"
        if (hasSecondary) {
            // Smoothly slide the secondary shortcut pill from TopEnd toward TopCenter as key
            // cornerRoundness increases, so it stays cleanly inside highly rounded/circular keys.
            val roundNorm = ((prefs.cornerRoundness - 0.35f) / 0.55f).coerceIn(0f, 1f)
            val secondaryAlignment = BiasAlignment(
                horizontalBias = (1f - roundNorm).coerceIn(0f, 1f),
                verticalBias = -1f,
            )
            val secondaryTopPad = (4f + 1.5f * roundNorm).dp
            val secondaryEndPad = (6f * (1f - roundNorm)).dp
            Box(
                modifier = Modifier
                    .align(secondaryAlignment)
                    .padding(top = secondaryTopPad, end = secondaryEndPad)
                    .clip(PillShape)
                    .background(scheme.surface.copy(alpha = 0.24f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = spec.secondaryGlyph.orEmpty(),
                    transitionSpec = {
                        (fadeIn(tween(150)) + scaleIn(initialScale = 0.86f)) togetherWith
                            (fadeOut(tween(100)) + scaleOut(targetScale = 0.90f))
                    },
                    label = "key_secondary_glyph",
                ) { secGlyph ->
                    Text(
                        text = secGlyph,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (spec.toneRole == KeyToneRole.COMMIT) {
                            scheme.onPrimary.copy(alpha = 0.85f)
                        } else {
                            scheme.onSurfaceVariant.copy(alpha = 0.88f)
                        },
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

        // Gboard-style Long-Press Variant Selector Pill with drag-to-select & expressive spring physics
        if (showVariantsPopup && spec.variants.isNotEmpty()) {
            GboardVariantPopup(
                variants = spec.variants,
                hoveredIndex = hoveredVariantIndex,
                onPopupOriginReady = { provider -> variantPopupScreenOrigin = provider },
                onItemBoundsChanged = { idx, rect -> variantBounds[idx] = rect },
                onSelectVariant = { chosen ->
                    showVariantsPopup = false
                    hoveredVariantIndex = null
                    variantPopupScreenOrigin = null
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectVariant(chosen)
                },
                onDismiss = {
                    showVariantsPopup = false
                    hoveredVariantIndex = null
                    variantPopupScreenOrigin = null
                },
            )
        }
    }
}

private fun findNearestHoveredIndex(
    fingerOnScreen: Offset,
    itemBounds: Map<Int, Rect>,
    tolerancePx: Float,
): Int? {
    if (itemBounds.isEmpty()) return null
    var bestIdx: Int? = null
    var bestDist = Float.MAX_VALUE
    for ((idx, rect) in itemBounds) {
        if (rect.contains(fingerOnScreen)) {
            return idx
        }
        val clampedX = fingerOnScreen.x.coerceIn(rect.left, rect.right)
        val clampedY = fingerOnScreen.y.coerceIn(rect.top, rect.bottom)
        val dist = hypot(
            (fingerOnScreen.x - clampedX).toDouble(),
            (fingerOnScreen.y - clampedY).toDouble(),
        ).toFloat()
        if (dist <= tolerancePx && dist < bestDist) {
            bestDist = dist
            bestIdx = idx
        }
    }
    return bestIdx
}

private fun variantDisplayLabel(
    token: String,
    lcmLabel: String,
    gcdLabel: String,
): String = when (token) {
    "round(|)" -> "⌊⌉"
    "floor(|)" -> "⌊⌋"
    "ceil(|)" -> "⌈⌉"
    "lcm(|; )" -> lcmLabel
    "gcd(|; )" -> gcdLabel
    "mod(|; )" -> "mod"
    "d/dx(|)" -> "d/dx"
    "∫(|, )  dx" -> "∫"
    "expand(|)" -> "expand"
    "simplify(|)" -> "simplify"
    else -> token.trim().ifEmpty { token }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GboardVariantPopup(
    variants: List<String>,
    onSelectVariant: (String) -> Unit,
    onDismiss: () -> Unit,
    hoveredIndex: Int? = null,
    onPopupOriginReady: (() -> Offset) -> Unit = {},
    onItemBoundsChanged: (Int, Rect) -> Unit = { _, _ -> },
) {
    val density = LocalDensity.current
    val lcmLabel = stringResource(R.string.key_shortcut_lcm)
    val gcdLabel = stringResource(R.string.key_shortcut_gcd)
    val isMultiRowGrid = variants.size >= 4
    val verticalOffsetPx = remember(density, isMultiRowGrid) {
        with(density) { (if (isMultiRowGrid) (-122).dp else (-72).dp).roundToPx() }
    }
    val cardShape = if (isMultiRowGrid) RoundedCornerShape(22.dp) else PillShape
    val keyCapShape = RoundedCornerShape(14.dp)

    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.60f,
                stiffness = 460f,
            ),
        )
    }

    BackHandler(onBack = onDismiss)

    Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, verticalOffsetPx),
        onDismissRequest = onDismiss,
    ) {
        val popupView = LocalView.current
        LaunchedEffect(popupView) {
            onPopupOriginReady {
                val loc = IntArray(2)
                popupView.getLocationOnScreen(loc)
                Offset(loc[0].toFloat(), loc[1].toFloat())
            }
        }
        // Outer padding allows the hovered cap's spring jump (-7dp & 1.20x scale) to overflow cleanly without clipping
        Box(
            modifier = Modifier
                .padding(top = 12.dp, start = 8.dp, end = 8.dp, bottom = 6.dp)
                .graphicsLayer {
                    val p = enterAnim.value
                    val s = 0.74f + 0.26f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 16.dp.toPx()
                    clip = false
                }
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = cardShape,
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(
                        alpha = if (hoveredIndex != null) 0.62f else 0.38f,
                    ),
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
                    rows.forEachIndexed { rowIdx, rowTokens ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            rowTokens.forEachIndexed { colIdx, variantToken ->
                                val flatIndex = rowIdx * 3 + colIdx
                                GboardVariantCap(
                                    label = variantDisplayLabel(variantToken, lcmLabel, gcdLabel),
                                    shape = keyCapShape,
                                    isHovered = hoveredIndex == flatIndex,
                                    hasAnyHover = hoveredIndex != null,
                                    onBoundsChanged = { rect -> onItemBoundsChanged(flatIndex, rect) },
                                    onClick = { onSelectVariant(variantToken) },
                                )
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
                    variants.forEachIndexed { idx, variantToken ->
                        GboardVariantCap(
                            label = variantDisplayLabel(variantToken, lcmLabel, gcdLabel),
                            shape = PillShape,
                            isHovered = hoveredIndex == idx,
                            hasAnyHover = hoveredIndex != null,
                            onBoundsChanged = { rect -> onItemBoundsChanged(idx, rect) },
                            onClick = { onSelectVariant(variantToken) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GboardVariantCap(
    label: String,
    shape: Shape,
    isHovered: Boolean,
    hasAnyHover: Boolean,
    onBoundsChanged: (Rect) -> Unit,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val capScale by animateFloatAsState(
        targetValue = when {
            isHovered -> 1.20f
            hasAnyHover -> 0.93f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 500f,
        ),
        label = "gboard_cap_scale",
    )
    val liftDp by animateDpAsState(
        targetValue = if (isHovered) (-7).dp else 0.dp,
        animationSpec = spring(
            dampingRatio = 0.54f,
            stiffness = 480f,
        ),
        label = "gboard_cap_lift",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isHovered) scheme.primary else scheme.surfaceContainer,
        animationSpec = tween(durationMillis = 110),
        label = "gboard_cap_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (isHovered) scheme.onPrimary else scheme.onSurface,
        animationSpec = tween(durationMillis = 110),
        label = "gboard_cap_text",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isHovered) {
            scheme.onPrimary.copy(alpha = 0.45f)
        } else {
            scheme.outlineVariant.copy(alpha = 0.25f)
        },
        animationSpec = tween(durationMillis = 110),
        label = "gboard_cap_border",
    )

    Box(
        modifier = Modifier
            .zIndex(if (isHovered) 2f else 0f)
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .graphicsLayer {
                scaleX = capScale
                scaleY = capScale
                translationY = liftDp.toPx()
                alpha = if (hasAnyHover && !isHovered) 0.72f else 1f
            }
            .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isHovered) 1.5.dp else 1.dp,
                color = borderColor,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Medium,
            ),
            color = textColor,
        )
    }
}
