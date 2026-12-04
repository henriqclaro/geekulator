package com.geekulator.app.ui.features.formulas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.MathVisualNode
import com.geekulator.app.domain.model.MathVisualTree
import com.geekulator.app.ui.theme.ComputerModernFontFamily
import com.geekulator.app.ui.theme.LocalUserThemePreferences

private val LocalMathUseLatexFont = staticCompositionLocalOf { false }

/**
 * Native Jetpack Compose 2D mathematical renderer driven by Rust's [MathVisualTree].
 *
 * Automatically inherits the user's selected offline font family and Material You colors,
 * rendering stacked fractions, custom-drawn square/cube roots with adaptive vinculum bars,
 * raised exponents, subscripts, and height-adaptive parentheses at 120 fps.
 */
@Composable
fun MathFormulaView(
    tree: MathVisualTree,
    fallbackText: String,
    baseFontSize: TextUnit = 22.sp,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    lhsAccentColor: Color = textColor,
    highlightLhs: Boolean = false,
    fontWeight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalUserThemePreferences.current
    val useLatexFont = prefs.useLatexFontForFormulas ||
        prefs.fontFamily == AppFontFamily.COMPUTER_MODERN

    if (!tree.isNotEmpty) {
        Text(
            text = fallbackText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = baseFontSize,
                fontWeight = fontWeight,
                fontFamily = if (useLatexFont) {
                    ComputerModernFontFamily
                } else {
                    MaterialTheme.typography.titleLarge.fontFamily
                },
            ),
            color = textColor,
            modifier = modifier,
        )
        return
    }

    CompositionLocalProvider(LocalMathUseLatexFont provides useLatexFont) {
        Box(modifier = modifier) {
            RenderVisualNode(
                tree = tree,
                nodeIndex = tree.root,
                fontSize = baseFontSize,
                color = textColor,
                lhsAccentColor = lhsAccentColor,
                highlightLhs = highlightLhs,
                fontWeight = fontWeight,
                isRoot = true,
                depth = 0,
            )
        }
    }
}

@Composable
private fun RenderVisualNode(
    tree: MathVisualTree,
    nodeIndex: Int,
    fontSize: TextUnit,
    color: Color,
    lhsAccentColor: Color,
    highlightLhs: Boolean,
    fontWeight: FontWeight,
    isRoot: Boolean = false,
    depth: Int = 0,
) {
    if (nodeIndex !in tree.nodes.indices || depth > 24) return
    val node = tree.nodes[nodeIndex]
    val minFontSize = 10.sp
    val useLatexFont = LocalMathUseLatexFont.current
    val baseStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = fontSize,
        lineHeight = (fontSize.value * 1.18f).sp,
        fontWeight = fontWeight,
        fontFamily = if (useLatexFont) {
            ComputerModernFontFamily
        } else {
            MaterialTheme.typography.bodyLarge.fontFamily
        },
    )

    when (node) {
        is MathVisualNode.Text -> {
            Text(
                text = node.value,
                style = baseStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
            )
        }

        is MathVisualNode.Identifier -> {
            val identifierStyle = if (useLatexFont && node.base.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                baseStyle.copy(fontStyle = FontStyle.Italic)
            } else {
                baseStyle
            }
            if (node.subscript.isNullOrEmpty()) {
                Text(
                    text = node.base,
                    style = identifierStyle,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                val subSize = (fontSize.value * 0.64f).coerceAtLeast(minFontSize.value).sp
                val subStyle = baseStyle.copy(
                    fontSize = subSize,
                    lineHeight = (subSize.value * 1.05f).sp,
                    fontStyle = if (useLatexFont && node.subscript.all { it in 'a'..'z' || it in 'A'..'Z' }) {
                        FontStyle.Italic
                    } else {
                        FontStyle.Normal
                    },
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = node.base,
                        style = identifierStyle,
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = node.subscript,
                        style = subStyle,
                        color = color.copy(alpha = 0.90f),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.offset(y = (fontSize.value * 0.12f).dp.coerceAtMost(3.dp)),
                    )
                }
            }
        }

        is MathVisualNode.Row -> {
            val isEquationRow = isRoot &&
                highlightLhs &&
                node.children.size == 3 &&
                (tree.nodes.getOrNull(node.children[1]) as? MathVisualNode.Text)?.value?.trim() == "="

            Row(verticalAlignment = Alignment.CenterVertically) {
                node.children.forEachIndexed { idx, childIdx ->
                    val childColor = if (isEquationRow && idx == 0) lhsAccentColor else color
                    val childWeight = if (isEquationRow && idx == 0) FontWeight.SemiBold else fontWeight
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = childIdx,
                        fontSize = fontSize,
                        color = childColor,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = childWeight,
                        depth = depth + 1,
                    )
                }
            }
        }

        is MathVisualNode.Fraction -> {
            val childSize = (fontSize.value * 0.80f).coerceAtLeast(minFontSize.value).sp
            val barThickness = (fontSize.value * 0.065f).coerceIn(1.2f, 2.0f).dp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 2.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                ) {
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.numerator,
                        fontSize = childSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barThickness)
                        .background(color.copy(alpha = 0.85f)),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                ) {
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.denominator,
                        fontSize = childSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                }
            }
        }

        is MathVisualNode.Power -> {
            val expSize = (fontSize.value * 0.64f).coerceAtLeast(minFontSize.value).sp
            Row(verticalAlignment = Alignment.Top) {
                RenderVisualNode(
                    tree = tree,
                    nodeIndex = node.base,
                    fontSize = fontSize,
                    color = color,
                    lhsAccentColor = lhsAccentColor,
                    highlightLhs = false,
                    fontWeight = fontWeight,
                    depth = depth + 1,
                )
                Box(
                    modifier = Modifier
                        .padding(start = 0.5.dp)
                        .offset(y = (-fontSize.value * 0.18f).dp.coerceAtLeast((-5).dp)),
                ) {
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.exponent,
                        fontSize = expSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                }
            }
        }

        is MathVisualNode.Sqrt -> {
            val radicalPadStart = (fontSize.value * 0.62f).coerceIn(10f, 18f).dp
            val strokeWidthDp = (fontSize.value * 0.072f).coerceIn(1.3f, 2.2f).dp
            val barColor = color.copy(alpha = 0.90f)

            Box(
                modifier = Modifier.padding(horizontal = 1.dp),
            ) {
                if (node.index != null) {
                    val idxSize = (fontSize.value * 0.52f).coerceAtLeast(9.sp.value).sp
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = 1.dp, y = (-1).dp),
                    ) {
                        RenderVisualNode(
                            tree = tree,
                            nodeIndex = node.index,
                            fontSize = idxSize,
                            color = color,
                            lhsAccentColor = lhsAccentColor,
                            highlightLhs = false,
                            fontWeight = FontWeight.SemiBold,
                            depth = depth + 1,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .drawBehind {
                            val sw = strokeWidthDp.toPx()
                            val startX = radicalPadStart.toPx()
                            val topY = sw * 1.1f
                            val bottomY = size.height - sw
                            val midY = size.height * 0.58f
                            val hookStartX = startX * 0.08f
                            val hookKneeX = startX * 0.30f
                            val valleyX = startX * 0.58f

                            val path = Path().apply {
                                moveTo(hookStartX, midY)
                                lineTo(hookKneeX, midY - sw * 0.6f)
                                lineTo(valleyX, bottomY)
                                lineTo(startX * 0.94f, topY)
                                lineTo(size.width, topY)
                            }
                            drawPath(
                                path = path,
                                color = barColor,
                                style = Stroke(
                                    width = sw,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                        .padding(
                            start = radicalPadStart + 2.dp,
                            top = 3.5.dp,
                            end = 3.dp,
                            bottom = 1.dp,
                        ),
                ) {
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.radicand,
                        fontSize = fontSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                }
            }
        }

        is MathVisualNode.Paren -> {
            val tall = containsTallNode(tree, node.inner, depth = 0)
            if (!tall) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = node.left, style = baseStyle, color = color, maxLines = 1, softWrap = false)
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.inner,
                        fontSize = fontSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                    Text(text = node.right, style = baseStyle, color = color, maxLines = 1, softWrap = false)
                }
            } else {
                val bracketW = (fontSize.value * 0.36f).coerceIn(6f, 10f).dp
                val swDp = (fontSize.value * 0.068f).coerceIn(1.2f, 2.0f).dp
                val strokeColor = color.copy(alpha = 0.85f)
                val isAbs = node.left == "|"
                Box(
                    modifier = Modifier
                        .drawBehind {
                            val sw = swDp.toPx()
                            val bw = bracketW.toPx()
                            val topY = sw
                            val botY = size.height - sw
                            if (isAbs) {
                                drawLine(strokeColor, Offset(bw * 0.5f, topY), Offset(bw * 0.5f, botY), sw, StrokeCap.Round)
                                drawLine(strokeColor, Offset(size.width - bw * 0.5f, topY), Offset(size.width - bw * 0.5f, botY), sw, StrokeCap.Round)
                            } else {
                                val leftPath = Path().apply {
                                    moveTo(bw * 0.88f, topY)
                                    quadraticTo(bw * 0.05f, size.height * 0.5f, bw * 0.88f, botY)
                                }
                                val rightPath = Path().apply {
                                    moveTo(size.width - bw * 0.88f, topY)
                                    quadraticTo(size.width - bw * 0.05f, size.height * 0.5f, size.width - bw * 0.88f, botY)
                                }
                                val style = Stroke(width = sw, cap = StrokeCap.Round)
                                drawPath(leftPath, strokeColor, style = style)
                                drawPath(rightPath, strokeColor, style = style)
                            }
                        }
                        .padding(horizontal = bracketW + 1.5.dp, vertical = 1.dp),
                ) {
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.inner,
                        fontSize = fontSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                }
            }
        }

        is MathVisualNode.FunctionCall -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = node.name,
                    style = baseStyle,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
                val tall = containsTallNode(tree, node.arg, depth = 0)
                if (!tall) {
                    Text(text = "(", style = baseStyle, color = color, maxLines = 1, softWrap = false)
                    RenderVisualNode(
                        tree = tree,
                        nodeIndex = node.arg,
                        fontSize = fontSize,
                        color = color,
                        lhsAccentColor = lhsAccentColor,
                        highlightLhs = false,
                        fontWeight = fontWeight,
                        depth = depth + 1,
                    )
                    Text(text = ")", style = baseStyle, color = color, maxLines = 1, softWrap = false)
                } else {
                    val bracketW = (fontSize.value * 0.34f).coerceIn(6f, 10f).dp
                    val swDp = (fontSize.value * 0.068f).coerceIn(1.2f, 2.0f).dp
                    val strokeColor = color.copy(alpha = 0.85f)
                    Box(
                        modifier = Modifier
                            .drawBehind {
                                val sw = swDp.toPx()
                                val bw = bracketW.toPx()
                                val topY = sw
                                val botY = size.height - sw
                                val style = Stroke(width = sw, cap = StrokeCap.Round)
                                drawPath(
                                    Path().apply {
                                        moveTo(bw * 0.88f, topY)
                                        quadraticTo(bw * 0.05f, size.height * 0.5f, bw * 0.88f, botY)
                                    },
                                    strokeColor,
                                    style = style,
                                )
                                drawPath(
                                    Path().apply {
                                        moveTo(size.width - bw * 0.88f, topY)
                                        quadraticTo(size.width - bw * 0.05f, size.height * 0.5f, size.width - bw * 0.88f, botY)
                                    },
                                    strokeColor,
                                    style = style,
                                )
                            }
                            .padding(horizontal = bracketW + 1.5.dp, vertical = 1.dp),
                    ) {
                        RenderVisualNode(
                            tree = tree,
                            nodeIndex = node.arg,
                            fontSize = fontSize,
                            color = color,
                            lhsAccentColor = lhsAccentColor,
                            highlightLhs = false,
                            fontWeight = fontWeight,
                            depth = depth + 1,
                        )
                    }
                }
            }
        }
    }
}

private fun containsTallNode(tree: MathVisualTree, index: Int, depth: Int): Boolean {
    if (index !in tree.nodes.indices || depth > 12) return false
    return when (val n = tree.nodes[index]) {
        is MathVisualNode.Fraction -> true
        is MathVisualNode.Sqrt -> true
        is MathVisualNode.Row -> n.children.any { containsTallNode(tree, it, depth + 1) }
        is MathVisualNode.Power -> containsTallNode(tree, n.base, depth + 1)
        is MathVisualNode.Paren -> containsTallNode(tree, n.inner, depth + 1)
        is MathVisualNode.FunctionCall -> containsTallNode(tree, n.arg, depth + 1)
        is MathVisualNode.Text, is MathVisualNode.Identifier -> false
    }
}
