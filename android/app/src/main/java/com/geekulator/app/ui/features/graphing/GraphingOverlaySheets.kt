package com.geekulator.app.ui.features.graphing

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.geekulator.app.R
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.PlotCurveKind
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressivePressScale
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

enum class CurveLineStyle {
    SOLID,
    DASHED,
    DOTTED,
}

enum class GraphGridMode {
    CARTESIAN,
    TRIG_PI,
    POLAR,
}

data class GraphTraceSample(
    val curveIndex: Int,
    val x: Double,
    val y: Double,
    val snappedFeature: PlotFeaturePoint? = null,
)

private val standaloneParamTRegex = Regex("""(?<![\p{L}\p{N}_])t(?![\p{L}\p{N}_])""")

private fun horizontalSegmentedShape(
    index: Int,
    size: Int,
    outerCorner: androidx.compose.ui.unit.Dp = 16.dp,
    innerCorner: androidx.compose.ui.unit.Dp = 6.dp,
): RoundedCornerShape {
    if (size <= 1) return RoundedCornerShape(outerCorner)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerCorner,
            bottomStart = outerCorner,
            topEnd = innerCorner,
            bottomEnd = innerCorner,
        )
        size - 1 -> RoundedCornerShape(
            topStart = innerCorner,
            bottomStart = innerCorner,
            topEnd = outerCorner,
            bottomEnd = outerCorner,
        )
        else -> RoundedCornerShape(innerCorner)
    }
}

private val defaultGraphFunctionCandidates = listOf(
    "(pi/2; 1)",
    "2*cos(3*θ)",
    "(2*cos(t); sin(2*t))",
    "cos(x)",
    "0.25*x^2 - 1",
    "x^3/8 - x",
    "sin(x)",
    "exp(-x^2/4)",
)

private val decimalCommaBetweenDigitsRegex = Regex("(?<=\\d),(?=\\d)")
private val leadingDecimalCommaRegex = Regex("(?<![\\d\\w]),(?=\\d)")

/**
 * Converts user-typed decimal commas (e.g. `0,25*x^2` or `,5`) to canonical dot decimals
 * for the Rust math kernel when [useCommaDecimal] is enabled, without altering
 * semicolon or space-separated argument/coordinate delimiters.
 */
fun normalizeGraphExprForRust(expr: String, useCommaDecimal: Boolean): String {
    if (!useCommaDecimal || !expr.contains(',')) return expr
    return expr
        .replace(decimalCommaBetweenDigitsRegex, ".")
        .replace(leadingDecimalCommaRegex, ".")
}

/**
 * Pure structural syntax detector for Desmos-style ordered-pair points such as
 * `(2, 3)`, `(pi/2, 1)`, `(-1.5; sqrt(2))`, or `P = (2, 3)`.
 * Returns `(xExpr, yExpr)` if [raw] represents a 2D point, or `null` if it should
 * be treated as a regular `f(x)` function expression.
 * Performs ZERO mathematical evaluation (all evaluation happens in Rust).
 */
fun parseGraphPointSyntax(
    raw: String,
    useCommaDecimal: Boolean = false,
): Pair<String, String>? {
    var trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    // Optional leading label such as "P = (2, 3)" or "A=(1, 2)"
    val eqIdx = trimmed.indexOf('=')
    if (eqIdx > 0 && !trimmed.substring(0, eqIdx).contains('(')) {
        val afterEq = trimmed.substring(eqIdx + 1).trim()
        if (afterEq.startsWith("(")) {
            trimmed = afterEq
        }
    }
    if (!trimmed.startsWith("(")) return null
    // Auto-close missing trailing ')' for live preview while typing
    val missing = com.geekulator.app.ui.components.computeMissingClosingParens(trimmed)
    val balanced = if (missing > 0) trimmed + ")".repeat(missing) else trimmed
    if (!balanced.endsWith(")")) return null

    // Verify that the opening '(' at index 0 matches the final ')' at lastIndex
    var depth = 0
    val topSemicolons = mutableListOf<Int>()
    val topCommas = mutableListOf<Int>()
    for (i in balanced.indices) {
        when (balanced[i]) {
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0 && i < balanced.lastIndex) {
                    // Outer parens closed before end (e.g. "(x+1)*(x-1)") -> NOT a point
                    return null
                }
                if (depth < 0) return null
            }
            ';' -> if (depth == 1) topSemicolons.add(i)
            ',' -> if (depth == 1) topCommas.add(i)
        }
    }
    if (depth != 0) return null

    val splitIdx = when {
        topSemicolons.size == 1 -> topSemicolons[0]
        topSemicolons.isEmpty() && topCommas.size == 1 -> {
            val cIdx = topCommas[0]
            // In comma-decimal mode, "(0,25)" has a decimal comma tight between digits -> NOT a point
            if (useCommaDecimal &&
                cIdx > 0 &&
                cIdx < balanced.lastIndex &&
                balanced[cIdx - 1].isDigit() &&
                balanced[cIdx + 1].isDigit()
            ) {
                return null
            }
            cIdx
        }
        else -> return null
    }
    val xExpr = balanced.substring(1, splitIdx).trim()
    val yExpr = balanced.substring(splitIdx + 1, balanced.lastIndex).trim()
    if (xExpr.isEmpty() || yExpr.isEmpty()) return null
    // Expressions referencing parameter `t` are parametric curves `(x(t); y(t))`, not static points
    if (standaloneParamTRegex.containsMatchIn(xExpr) || standaloneParamTRegex.containsMatchIn(yExpr)) {
        return null
    }
    return xExpr to yExpr
}

/**
 * Picks a distinct default function expression that is not already plotted,
 * preventing duplicate overlapping curves and excessive intersection markers.
 */
internal fun pickNextDefaultFunction(existingFunctions: List<String>): String {
    val normalizedExisting = existingFunctions
        .map { it.replace(" ", "").lowercase(Locale.US) }
        .toSet()
    return defaultGraphFunctionCandidates.firstOrNull { candidate ->
        candidate.replace(" ", "").lowercase(Locale.US) !in normalizedExisting
    } ?: "x/${existingFunctions.size + 1}"
}

/**
 * High-contrast theme-harmonized color palette for graph curves (zero hardcoded hex literals).
 */
@Composable
internal fun rememberGraphSwatchPalette(): List<Color> {
    val colors = MaterialTheme.colorScheme
    return remember(colors) {
        listOf(
            colors.primary,
            colors.tertiary,
            colors.secondary,
            colors.error,
            Color.hsl(214f, 0.78f, 0.56f),
            Color.hsl(152f, 0.64f, 0.46f),
            Color.hsl(36f, 0.88f, 0.54f),
            Color.hsl(312f, 0.68f, 0.58f),
        )
    }
}

internal fun nicePiGridStep(roughStep: Double): Double {
    if (!roughStep.isFinite() || roughStep <= 0.0) return PI / 2.0
    val candidates = doubleArrayOf(
        PI / 12.0,
        PI / 6.0,
        PI / 4.0,
        PI / 3.0,
        PI / 2.0,
        PI,
        2.0 * PI,
        4.0 * PI,
        8.0 * PI,
        16.0 * PI,
    )
    for (c in candidates) {
        if (c >= roughStep * 0.85) return c
    }
    val k = 10.0.pow(floor(log10(roughStep / PI)))
    return k * PI
}

internal fun formatAxisTick(value: Double, step: Double): String {
    if (abs(value) < step * 1e-4) return "0"
    val absVal = abs(value)
    return when {
        absVal >= 1e5 || (absVal > 0.0 && absVal < 1e-3) ->
            String.format(Locale.US, "%.1e", value)
        step >= 1.0 && abs(value - value.roundToInt()) < 1e-4 ->
            value.roundToInt().toString()
        step >= 0.1 ->
            String.format(Locale.US, "%.1f", value).trimEnd('0').trimEnd('.')
        step >= 0.01 ->
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        else ->
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
    }
}

internal fun formatPiTick(value: Double): String {
    val ratio = value / PI
    if (abs(ratio) < 1e-4) return "0"
    // Check common denominators (1, 2, 3, 4, 6, 12)
    val denominators = intArrayOf(1, 2, 3, 4, 6, 12)
    for (den in denominators) {
        val scaled = ratio * den
        val num = scaled.roundToInt()
        if (abs(scaled - num) < 1e-3) {
            val g = gcd(abs(num), den)
            val sn = num / g
            val sd = den / g
            val sign = if (sn < 0) "−" else ""
            val absNum = abs(sn)
            return when {
                sd == 1 && absNum == 1 -> "${sign}π"
                sd == 1 -> "${sign}${absNum}π"
                absNum == 1 -> "${sign}π/$sd"
                else -> "${sign}${absNum}π/$sd"
            }
        }
    }
    return String.format(Locale.US, "%.1fπ", ratio)
}

private fun gcd(a: Int, b: Int): Int {
    var x = a
    var y = b
    while (y != 0) {
        val t = x % y
        x = y
        y = t
    }
    return if (x == 0) 1 else x
}

internal fun computeSquareViewport(vp: Viewport2D, canvasSize: IntSize): Viewport2D {
    if (canvasSize.width <= 0 || canvasSize.height <= 0) return vp
    val xSpan = vp.xMax - vp.xMin
    val yCenter = (vp.yMin + vp.yMax) * 0.5
    val aspect = canvasSize.height.toDouble() / canvasSize.width.toDouble()
    val targetYSpan = (xSpan * aspect).coerceIn(1e-4, 1e6)
    return vp.copy(
        yMin = yCenter - targetYSpan * 0.5,
        yMax = yCenter + targetYSpan * 0.5,
    )
}

internal fun computeAutoFitYViewport(
    vp: Viewport2D,
    batch: PlotBatchResult?,
    hiddenCurves: Set<Int>,
): Viewport2D? {
    if (batch == null) return null
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    batch.curves.forEachIndexed { idx, curve ->
        if (idx in hiddenCurves) return@forEachIndexed
        for (segment in curve.segments) {
            for (pt in segment.points) {
                if (pt.x in vp.xMin..vp.xMax && pt.y.isFinite() && abs(pt.y) < 1e6) {
                    if (pt.y < minY) minY = pt.y
                    if (pt.y > maxY) maxY = pt.y
                }
            }
        }
    }
    if (!minY.isFinite() || !maxY.isFinite()) return null
    val span = (maxY - minY).let { if (it < 1e-4) 2.0 else it }
    val pad = span * 0.16
    return vp.copy(
        yMin = minY - pad,
        yMax = maxY + pad,
    )
}

internal fun sampleTraceOnBatch(
    batch: PlotBatchResult?,
    hiddenCurves: Set<Int>,
    features: List<PlotFeaturePoint>,
    viewport: Viewport2D,
    canvasSize: IntSize,
    touchOffset: Offset,
): GraphTraceSample? {
    if (batch == null || canvasSize.width <= 0 || canvasSize.height <= 0) return null
    val xSpan = viewport.xMax - viewport.xMin
    val ySpan = viewport.yMax - viewport.yMin
    if (xSpan <= 0.0 || ySpan <= 0.0) return null

    val w = canvasSize.width.toDouble()
    val h = canvasSize.height.toDouble()
    val worldX = viewport.xMin + (touchOffset.x / w) * xSpan
    val worldY = viewport.yMax - (touchOffset.y / h) * ySpan

    // 1. Magnetic snap to any visible notable feature point within ~26px
    var bestFeature: PlotFeaturePoint? = null
    var bestFeatureDist = 28.0
    for (fp in features) {
        if (fp.curveIndex in hiddenCurves) continue
        val sx = ((fp.x - viewport.xMin) / xSpan) * w
        val sy = ((viewport.yMax - fp.y) / ySpan) * h
        val dist = hypot(sx - touchOffset.x, sy - touchOffset.y)
        if (dist < bestFeatureDist) {
            bestFeatureDist = dist
            bestFeature = fp
        }
    }
    if (bestFeature != null) {
        return GraphTraceSample(
            curveIndex = bestFeature.curveIndex,
            x = bestFeature.x,
            y = bestFeature.y,
            snappedFeature = bestFeature,
        )
    }

    // 2. Interpolate y(worldX) on Cartesian curves, or find closest 2D point on Polar/Parametric curves
    var bestCurveIdx = -1
    var bestX = worldX
    var bestY = 0.0
    var bestScreenDist = Double.POSITIVE_INFINITY

    batch.curves.forEachIndexed { idx, curve ->
        if (idx in hiddenCurves) return@forEachIndexed
        if (curve.kind == PlotCurveKind.POLAR || curve.kind == PlotCurveKind.PARAMETRIC) {
            var localBestDist = Double.POSITIVE_INFINITY
            var localBestX = 0.0
            var localBestY = 0.0
            for (seg in curve.segments) {
                for (pt in seg.points) {
                    val sx = ((pt.x - viewport.xMin) / xSpan) * w
                    val sy = ((viewport.yMax - pt.y) / ySpan) * h
                    val d = hypot(sx - touchOffset.x, sy - touchOffset.y)
                    if (d < localBestDist) {
                        localBestDist = d
                        localBestX = pt.x
                        localBestY = pt.y
                    }
                }
            }
            if (localBestDist < bestScreenDist) {
                bestScreenDist = localBestDist
                bestCurveIdx = idx
                bestX = localBestX
                bestY = localBestY
            }
            return@forEachIndexed
        }
        var curveBestY: Double? = null
        var curveBestDiff = Double.POSITIVE_INFINITY
        for (seg in curve.segments) {
            val pts = seg.points
            if (pts.size < 2) continue
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                val loX = minOf(a.x, b.x)
                val hiX = maxOf(a.x, b.x)
                if (worldX in loX..hiX) {
                    val dx = b.x - a.x
                    val yInterp = if (abs(dx) > 1e-12) {
                        val t = ((worldX - a.x) / dx).coerceIn(0.0, 1.0)
                        a.y + (b.y - a.y) * t
                    } else {
                        a.y
                    }
                    if (yInterp.isFinite()) {
                        val diff = abs(yInterp - worldY)
                        if (diff < curveBestDiff) {
                            curveBestDiff = diff
                            curveBestY = yInterp
                        }
                    }
                }
            }
        }
        val yVal = curveBestY ?: return@forEachIndexed
        val sy = ((viewport.yMax - yVal) / ySpan) * h
        val vDist = abs(sy - touchOffset.y)
        if (vDist < bestScreenDist) {
            bestScreenDist = vDist
            bestCurveIdx = idx
            bestX = worldX
            bestY = yVal
        }
    }

    return if (bestCurveIdx >= 0) {
        GraphTraceSample(
            curveIndex = bestCurveIdx,
            x = bestX,
            y = bestY,
            snappedFeature = null,
        )
    } else {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewportSettingsBottomSheet(
    viewport: Viewport2D,
    gridMode: GraphGridMode,
    angleUnit: AngleUnit = AngleUnit.RAD,
    canvasSize: IntSize,
    batch: PlotBatchResult?,
    hiddenCurves: Set<Int>,
    onSelectGridMode: (GraphGridMode) -> Unit,
    onSelectAngleUnit: (AngleUnit) -> Unit = {},
    onApplyViewport: (Viewport2D, GraphGridMode) -> Unit,
    onExportPng: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    val dismissAnimated: () -> Unit = {
        sheetScope.launch {
            sheetState.hide()
            onDismiss()
        }
    }

    var xMinText by remember(viewport) { mutableStateOf(formatBoundForInput(viewport.xMin)) }
    var xMaxText by remember(viewport) { mutableStateOf(formatBoundForInput(viewport.xMax)) }
    var yMinText by remember(viewport) { mutableStateOf(formatBoundForInput(viewport.yMin)) }
    var yMaxText by remember(viewport) { mutableStateOf(formatBoundForInput(viewport.yMax)) }
    var invalidBounds by remember { mutableStateOf(false) }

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.graph_viewport_sheet_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )

            // Quick presets 2x2 grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.graph_viewport_presets),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onApplyViewport(Viewport2D(), GraphGridMode.CARTESIAN)
                            dismissAnimated()
                        },
                        shape = PillShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.graph_preset_standard),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onApplyViewport(
                                Viewport2D(
                                    xMin = -2.0 * PI,
                                    xMax = 2.0 * PI,
                                    yMin = -2.5,
                                    yMax = 2.5,
                                ),
                                GraphGridMode.TRIG_PI,
                            )
                            dismissAnimated()
                        },
                        shape = PillShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.graph_preset_trig),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val sq = computeSquareViewport(viewport, canvasSize)
                            onApplyViewport(sq, gridMode)
                            dismissAnimated()
                        },
                        shape = PillShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.graph_preset_square),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val fitted = computeAutoFitYViewport(viewport, batch, hiddenCurves)
                            if (fitted != null) {
                                onApplyViewport(fitted, gridMode)
                                dismissAnimated()
                            }
                        },
                        shape = PillShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.graph_preset_autofit),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Grid mode selector (Cartesian / Trig π / Polar)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.graph_grid_mode_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
                val gridOptions = listOf(
                    GraphGridMode.CARTESIAN to stringResource(R.string.graph_grid_cartesian),
                    GraphGridMode.TRIG_PI to stringResource(R.string.graph_grid_trig),
                    GraphGridMode.POLAR to stringResource(R.string.graph_grid_polar),
                )
                val bounce = prefs.motionBounceMode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    gridOptions.forEachIndexed { idx, (mode, label) ->
                        val isSelected = mode == gridMode
                        val shape = horizontalSegmentedShape(
                            index = idx,
                            size = gridOptions.size,
                            outerCorner = 16.dp,
                            innerCorner = 6.dp,
                        )
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) colors.primaryContainer else colors.surfaceContainer,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "grid_mode_bg_$idx",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "grid_mode_fg_$idx",
                        )
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .expressivePressScale(
                                    isPressed = pressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(shape)
                                .background(bg)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectGridMode(mode)
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Angle mode selector (RAD / DEG / GRAD) — affects trig & polar curves
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.graph_angle_mode_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
                val angleOptions = listOf(
                    AngleUnit.RAD to "RAD",
                    AngleUnit.DEG to "DEG",
                    AngleUnit.GRAD to "GRAD",
                )
                val bounce = prefs.motionBounceMode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    angleOptions.forEachIndexed { idx, (unit, label) ->
                        val isSelected = unit == angleUnit
                        val shape = horizontalSegmentedShape(
                            index = idx,
                            size = angleOptions.size,
                            outerCorner = 16.dp,
                            innerCorner = 6.dp,
                        )
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) colors.primaryContainer else colors.surfaceContainer,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "angle_mode_bg_$idx",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "angle_mode_fg_$idx",
                        )
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .expressivePressScale(
                                    isPressed = pressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(shape)
                                .background(bg)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectAngleUnit(unit)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Manual axis bounds
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.graph_viewport_bounds),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = xMinText,
                        onValueChange = {
                            xMinText = it
                            invalidBounds = false
                        },
                        label = { Text("x min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = xMaxText,
                        onValueChange = {
                            xMaxText = it
                            invalidBounds = false
                        },
                        label = { Text("x max") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = yMinText,
                        onValueChange = {
                            yMinText = it
                            invalidBounds = false
                        },
                        label = { Text("y min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = yMaxText,
                        onValueChange = {
                            yMaxText = it
                            invalidBounds = false
                        },
                        label = { Text("y max") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (invalidBounds) {
                    Text(
                        text = stringResource(R.string.graph_viewport_invalid_bounds),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dismissAnimated()
                        onExportPng()
                    },
                    shape = PillShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = com.geekulator.app.ui.components.GeekulatorIcons.ExportBackup,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.graph_export_png),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = {
                        val xLo = xMinText.replace(',', '.').trim().toDoubleOrNull()
                        val xHi = xMaxText.replace(',', '.').trim().toDoubleOrNull()
                        val yLo = yMinText.replace(',', '.').trim().toDoubleOrNull()
                        val yHi = yMaxText.replace(',', '.').trim().toDoubleOrNull()
                        if (xLo == null || xHi == null || yLo == null || yHi == null ||
                            xLo >= xHi || yLo >= yHi
                        ) {
                            invalidBounds = true
                        } else {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onApplyViewport(
                                Viewport2D(xMin = xLo, xMax = xHi, yMin = yLo, yMax = yHi),
                                gridMode,
                            )
                            dismissAnimated()
                        }
                    },
                    shape = PillShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.graph_viewport_apply))
                }
            }
        }
    }
}

@Composable
internal fun CurveStyleDialog(
    fnLabel: String,
    swatches: List<Color>,
    selectedColorIndex: Int,
    selectedLineStyle: CurveLineStyle,
    isPoint: Boolean = false,
    showDerivativeOption: Boolean = !isPoint,
    showDerivative: Boolean = false,
    onSelectColorIndex: (Int) -> Unit,
    onSelectLineStyle: (CurveLineStyle) -> Unit,
    onToggleDerivative: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.graph_style_dialog_title, fnLabel),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )

                // Color picker grid (2 rows of 4)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.graph_style_color),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                    swatches.chunked(4).forEachIndexed { rowIdx, rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            rowColors.forEachIndexed { colIdx, swatchColor ->
                                val idx = rowIdx * 4 + colIdx
                                val isSelected = idx == selectedColorIndex
                                val scale by animateFloatAsState(
                                    targetValue = if (isSelected) 1.12f else 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.65f,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                    label = "curve_swatch_scale_$idx",
                                )
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(
                                                    width = 3.dp,
                                                    color = colors.onSurface,
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable {
                                            if (prefs.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onSelectColorIndex(idx)
                                        },
                                )
                            }
                        }
                    }
                }

                // Line style selector (Solid / Dashed / Dotted) — functions only
                if (!isPoint) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.graph_style_line),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                    val activeColor = swatches[selectedColorIndex.coerceIn(0, swatches.lastIndex)]
                    val options = listOf(
                        CurveLineStyle.SOLID to stringResource(R.string.graph_line_solid),
                        CurveLineStyle.DASHED to stringResource(R.string.graph_line_dashed),
                        CurveLineStyle.DOTTED to stringResource(R.string.graph_line_dotted),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        options.forEachIndexed { i, (style, label) ->
                            val isSelected = style == selectedLineStyle
                            val shape = horizontalSegmentedShape(
                                index = i,
                                size = options.size,
                                outerCorner = 16.dp,
                                innerCorner = 6.dp,
                            )
                            val bg by animateColorAsState(
                                targetValue = if (isSelected) {
                                    colors.primaryContainer
                                } else {
                                    colors.surfaceContainer
                                },
                                label = "line_style_bg_$i",
                            )
                            val interaction = remember { MutableInteractionSource() }
                            val pressed by interaction.collectIsPressedAsState()
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .expressivePressScale(pressed)
                                    .clip(shape)
                                    .background(bg)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelectLineStyle(style)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .padding(horizontal = 4.dp),
                                ) {
                                    val effect = when (style) {
                                        CurveLineStyle.SOLID -> null
                                        CurveLineStyle.DASHED -> PathEffect.dashPathEffect(
                                            floatArrayOf(12f, 8f),
                                            0f,
                                        )
                                        CurveLineStyle.DOTTED -> PathEffect.dashPathEffect(
                                            floatArrayOf(3f, 8f),
                                            0f,
                                        )
                                    }
                                    drawLine(
                                        color = activeColor,
                                        start = Offset(0f, size.height / 2f),
                                        end = Offset(size.width, size.height / 2f),
                                        strokeWidth = 3.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = effect,
                                    )
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Derivative overlay toggle f'(x) — Cartesian functions only
                if (showDerivativeOption) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.graph_show_derivative),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = colors.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.graph_show_derivative_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = showDerivative,
                            onCheckedChange = { enabled ->
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleDerivative(enabled)
                            },
                        )
                    }
                }
                }
                }

                Spacer(modifier = Modifier.height(2.dp))
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.graph_done_editing))
                }
            }
        }
    }
}

private fun formatBoundForInput(v: Double): String {
    val rounded = (v * 100.0).roundToInt() / 100.0
    return if (abs(rounded - rounded.roundToInt()) < 1e-6) {
        rounded.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FunctionTableBottomSheet(
    fnLabel: String,
    expression: String,
    accentColor: Color,
    initialStart: Double,
    curveKind: PlotCurveKind = PlotCurveKind.CARTESIAN,
    onEvaluateTable: (String, Double, Double, Int, (com.geekulator.app.domain.model.FunctionTableResult) -> Unit) -> Unit,
    onSendValueToInput: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val hostView = androidx.compose.ui.platform.LocalView.current
    val bounce = prefs.motionBounceMode
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    val dismissAnimated: () -> Unit = {
        sheetScope.launch {
            sheetState.hide()
            onDismiss()
        }
    }

    val isPolarOrParametric = curveKind == PlotCurveKind.POLAR || curveKind == PlotCurveKind.PARAMETRIC
    val stepPresets = remember {
        listOf(
            "0.1" to 0.1,
            "0.25" to 0.25,
            "0.5" to 0.5,
            "1" to 1.0,
            "2" to 2.0,
            "π/4" to (kotlin.math.PI / 4.0),
        )
    }
    var selectedStep by remember(curveKind) {
        mutableStateOf(if (isPolarOrParametric) kotlin.math.PI / 4.0 else 1.0)
    }
    var xStart by remember(initialStart, curveKind) {
        mutableStateOf(
            if (isPolarOrParametric) 0.0
            else kotlin.math.floor(initialStart).coerceIn(-10000.0, 10000.0),
        )
    }
    val rowCount = 21
    var tableRows by remember { mutableStateOf<List<com.geekulator.app.domain.model.FunctionTableRow>>(emptyList()) }
    var resolvedKind by remember(curveKind) { mutableStateOf(curveKind) }

    androidx.compose.runtime.LaunchedEffect(expression, xStart, selectedStep) {
        onEvaluateTable(expression, xStart, selectedStep, rowCount) { res ->
            if (res.ok) {
                tableRows = res.rows
                resolvedKind = res.kind
            } else {
                tableRows = emptyList()
            }
        }
    }

    fun formatCell(v: Double): String {
        val cleaned = if (abs(v) < 1e-11) 0.0 else v
        val raw = if (abs(cleaned - kotlin.math.round(cleaned)) < 1e-7 && abs(cleaned) < 1e12) {
            kotlin.math.round(cleaned).toLong().toString()
        } else {
            String.format(Locale.US, "%.5f", cleaned).trimEnd('0').trimEnd('.')
        }
        return com.geekulator.app.ui.features.calculator.DisplayNumberFormatter.formatForDisplay(
            raw,
            prefs.numberFormatStyle,
        )
    }

    fun rawForInput(v: Double): String {
        val cleaned = if (abs(v) < 1e-11) 0.0 else v
        return if (abs(cleaned - kotlin.math.round(cleaned)) < 1e-7 && abs(cleaned) < 1e12) {
            kotlin.math.round(cleaned).toLong().toString()
        } else {
            String.format(Locale.US, "%.6f", cleaned).trimEnd('0').trimEnd('.')
        }
    }

    // Press-and-hold accelerated stepper matching Settings Display Precision stepper
    val latestXStart by androidx.compose.runtime.rememberUpdatedState(xStart)
    val minusInteraction = remember { MutableInteractionSource() }
    val minusPressed by minusInteraction.collectIsPressedAsState()
    val plusInteraction = remember { MutableInteractionSource() }
    val plusPressed by plusInteraction.collectIsPressedAsState()

    androidx.compose.runtime.LaunchedEffect(minusPressed) {
        if (!minusPressed) return@LaunchedEffect
        kotlinx.coroutines.delay(340L)
        var step = 0
        while (true) {
            val next = (latestXStart - 1.0).coerceAtLeast(-10000.0)
            com.geekulator.app.ui.theme.ExpressiveHaptics.perform(
                hostView,
                prefs.hapticsEnabled,
                prefs.hapticStyle,
                com.geekulator.app.ui.theme.ExpressiveHaptics.Event.SELECTION,
            )
            xStart = next
            step++
            val delayMs = (220L - step * 26L).coerceAtLeast(65L)
            kotlinx.coroutines.delay(delayMs)
        }
    }

    androidx.compose.runtime.LaunchedEffect(plusPressed) {
        if (!plusPressed) return@LaunchedEffect
        kotlinx.coroutines.delay(340L)
        var step = 0
        while (true) {
            val next = (latestXStart + 1.0).coerceAtMost(10000.0)
            com.geekulator.app.ui.theme.ExpressiveHaptics.perform(
                hostView,
                prefs.hapticsEnabled,
                prefs.hapticStyle,
                com.geekulator.app.ui.theme.ExpressiveHaptics.Event.SELECTION,
            )
            xStart = next
            step++
            val delayMs = (220L - step * 26L).coerceAtLeast(65L)
            kotlinx.coroutines.delay(delayMs)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.graph_table_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                Text(
                    text = "$fnLabel = $expression",
                    style = MaterialTheme.typography.bodySmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Expressive x0 Start Stepper (- 1 / + 1 on tap, accelerates when held)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .expressivePressScale(
                            isPressed = minusPressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(CircleShape)
                        .background(colors.secondaryContainer)
                        .clickable(
                            interactionSource = minusInteraction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            xStart = (xStart - 1.0).coerceAtLeast(-10000.0)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val iconColor = colors.onSecondaryContainer
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val strokePx = 2.2.dp.toPx()
                        val cy = size.height / 2f
                        drawLine(
                            color = iconColor,
                            start = Offset(1.dp.toPx(), cy),
                            end = Offset(size.width - 1.dp.toPx(), cy),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = when (resolvedKind) {
                            PlotCurveKind.POLAR -> "θ₀ ="
                            PlotCurveKind.PARAMETRIC -> "t₀ ="
                            PlotCurveKind.CARTESIAN -> "x₀ ="
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                    androidx.compose.animation.AnimatedContent(
                        targetState = xStart,
                        transitionSpec = {
                            val increasing = targetState > initialState
                            val enter = androidx.compose.animation.slideInVertically(
                                animationSpec = androidx.compose.animation.core.tween(160),
                            ) { if (increasing) it / 2 else -it / 2 } +
                                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140))
                            val exit = androidx.compose.animation.slideOutVertically(
                                animationSpec = androidx.compose.animation.core.tween(140),
                            ) { if (increasing) -it / 2 else it / 2 } +
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
                            androidx.compose.animation.ContentTransform(enter, exit)
                        },
                        label = "table_x0_stepper_value",
                    ) { targetX0 ->
                        Text(
                            text = formatCell(targetX0),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .expressivePressScale(
                            isPressed = plusPressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(CircleShape)
                        .background(colors.secondaryContainer)
                        .clickable(
                            interactionSource = plusInteraction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            xStart = (xStart + 1.0).coerceAtMost(10000.0)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val iconColor = colors.onSecondaryContainer
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val strokePx = 2.2.dp.toPx()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawLine(
                            color = iconColor,
                            start = Offset(1.dp.toPx(), cy),
                            end = Offset(size.width - 1.dp.toPx(), cy),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = iconColor,
                            start = Offset(cx, 1.dp.toPx()),
                            end = Offset(cx, size.height - 1.dp.toPx()),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            // Configurable Step Δx selector with expressive spring bounce & color morph
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.graph_table_step_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    stepPresets.forEach { (label, stepVal) ->
                        val isSelected = abs(selectedStep - stepVal) < 1e-6
                        val chipInteraction = remember { MutableInteractionSource() }
                        val chipPressed by chipInteraction.collectIsPressedAsState()
                        val chipBg by animateColorAsState(
                            targetValue = if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "table_step_bg_$label",
                        )
                        val chipFg by animateColorAsState(
                            targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "table_step_fg_$label",
                        )
                        Surface(
                            shape = PillShape,
                            color = chipBg,
                            modifier = Modifier
                                .weight(1f)
                                .expressivePressScale(
                                    isPressed = chipPressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(PillShape)
                                .clickable(
                                    interactionSource = chipInteraction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    selectedStep = stepVal
                                },
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = chipFg,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Table header + animated scrollable rows
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (resolvedKind) {
                            PlotCurveKind.PARAMETRIC -> {
                                Text(
                                    text = "t",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(0.8f),
                                )
                                Text(
                                    text = "x(t)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "y(t)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            PlotCurveKind.POLAR -> {
                                Text(
                                    text = "θ",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = fnLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier.weight(1.3f),
                                )
                            }
                            PlotCurveKind.CARTESIAN -> {
                                Text(
                                    text = "x",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = fnLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier.weight(1.3f),
                                )
                            }
                        }
                        Text(
                            text = "→",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                    androidx.compose.animation.AnimatedContent(
                        targetState = Triple(xStart, selectedStep, tableRows),
                        transitionSpec = {
                            val startChanged = targetState.first != initialState.first
                            if (startChanged) {
                                val increasing = targetState.first > initialState.first
                                val enter = androidx.compose.animation.slideInVertically(
                                    animationSpec = androidx.compose.animation.core.tween(170),
                                ) { if (increasing) it / 8 else -it / 8 } +
                                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150))
                                val exit = androidx.compose.animation.slideOutVertically(
                                    animationSpec = androidx.compose.animation.core.tween(130),
                                ) { if (increasing) -it / 8 else it / 8 } +
                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(110))
                                androidx.compose.animation.ContentTransform(enter, exit)
                            } else {
                                androidx.compose.animation.ContentTransform(
                                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(110)),
                                )
                            }
                        },
                        label = "table_rows_animated_content",
                        modifier = Modifier.fillMaxSize(),
                    ) { (_, _, animatedRows) ->
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(animatedRows.size) { idx ->
                            val row = animatedRows[idx]
                            val yVal = row.y
                            val paramVal = row.param ?: row.x
                            val isParametric = resolvedKind == PlotCurveKind.PARAMETRIC
                            val canSend = if (isParametric) row.x.isFinite() && yVal != null else yVal != null
                            val isOriginParam = abs(paramVal) < 1e-9
                            val rowInteraction = remember { MutableInteractionSource() }
                            val rowPressed by rowInteraction.collectIsPressedAsState()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .expressivePressScale(
                                        isPressed = rowPressed && canSend,
                                        pressedScale = 0.985f,
                                        dampingRatio = bounce.dampingRatio,
                                        stiffness = bounce.stiffness,
                                    )
                                    .background(
                                        when {
                                            isOriginParam -> accentColor.copy(alpha = 0.10f)
                                            idx % 2 == 0 -> Color.Transparent
                                            else -> colors.surfaceContainerLow.copy(alpha = 0.45f)
                                        },
                                    )
                                    .clickable(
                                        enabled = canSend,
                                        interactionSource = rowInteraction,
                                        indication = null,
                                    ) {
                                        if (canSend && yVal != null) {
                                            if (prefs.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            val sendText = if (isParametric) {
                                                "(${rawForInput(row.x)}; ${rawForInput(yVal)})"
                                            } else {
                                                rawForInput(yVal)
                                            }
                                            sheetScope.launch {
                                                sheetState.hide()
                                                onDismiss()
                                                onSendValueToInput(sendText)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isParametric) {
                                    Text(
                                        text = formatCell(paramVal),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isOriginParam) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (isOriginParam) accentColor else colors.onSurfaceVariant,
                                        modifier = Modifier.weight(0.8f),
                                    )
                                    Text(
                                        text = if (row.x.isFinite()) formatCell(row.x) else "—",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (row.x.isFinite()) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = yVal?.let(::formatCell) ?: "—",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (yVal != null) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Text(
                                        text = formatCell(paramVal),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isOriginParam) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (isOriginParam) accentColor else colors.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = yVal?.let(::formatCell) ?: "—",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (yVal != null) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.weight(1.3f),
                                    )
                                }
                                if (canSend) {
                                    Text(
                                        text = "↗",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.primary,
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            Text(
                text = stringResource(R.string.graph_table_tap_hint),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )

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
                    .fillMaxWidth()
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
