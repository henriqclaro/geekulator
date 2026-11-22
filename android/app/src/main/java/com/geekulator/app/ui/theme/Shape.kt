package com.geekulator.app.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Corner Radius Hierarchy from DESIGN.md §4
val ExpressionDisplayShape = RoundedCornerShape(
    topStart = 0.dp,
    topEnd = 0.dp,
    bottomStart = 28.dp,
    bottomEnd = 28.dp,
)

val SheetModalShape = RoundedCornerShape(
    topStart = 28.dp,
    topEnd = 28.dp,
    bottomStart = 0.dp,
    bottomEnd = 0.dp,
)

val KeypadRestShape = RoundedCornerShape(20.dp)

val PillShape = CircleShape

val GeekulatorShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = KeypadRestShape,
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// Custom cubic-bezier curves from T8RIN/ImageToolbox (Easing.kt)
val FancyTransitionEasing = CubicBezierEasing(0.48f, 0.19f, 0.05f, 1.03f)
val AlphaEasing = CubicBezierEasing(0.4f, 0.4f, 0.17f, 0.9f)
val PointToPointEasing = CubicBezierEasing(0.55f, 0.55f, 0f, 1f)
val SoftEasing = CubicBezierEasing(0.46f, 0.41f, 0.29f, 0.92f)

// Calibrated Spring Physics from DESIGN.md
object GeekulatorSprings {
    const val KEY_PRESS_DAMPING = 0.80f
    const val KEY_PRESS_STIFFNESS = Spring.StiffnessMedium

    const val SHEET_ALT_DAMPING = 0.85f
    const val SHEET_ALT_STIFFNESS = Spring.StiffnessMediumLow

    const val GRAPH_SETTLE_DAMPING = 0.90f
    const val GRAPH_SETTLE_STIFFNESS = Spring.StiffnessLow

    fun <T> keyPress(): SpringSpec<T> = spring(
        dampingRatio = KEY_PRESS_DAMPING,
        stiffness = KEY_PRESS_STIFFNESS,
    )

    fun <T> sheetAndAlt(): SpringSpec<T> = spring(
        dampingRatio = SHEET_ALT_DAMPING,
        stiffness = SHEET_ALT_STIFFNESS,
    )

    fun <T> graphPanZoom(): SpringSpec<T> = spring(
        dampingRatio = GRAPH_SETTLE_DAMPING,
        stiffness = GRAPH_SETTLE_STIFFNESS,
    )
}

fun <T> expressiveSpringSpec(
    dampingRatio: Float = 0.72f,
    stiffness: Float = Spring.StiffnessMedium,
): SpringSpec<T> = spring(
    dampingRatio = dampingRatio,
    stiffness = stiffness,
)

@Composable
fun Float.animate(
    animationSpec: AnimationSpec<Float> = expressiveSpringSpec(),
    label: String = "FloatAnimation",
): Float = animateFloatAsState(
    targetValue = this,
    animationSpec = animationSpec,
    label = label,
).value

@Composable
fun Dp.animate(
    animationSpec: AnimationSpec<Dp> = expressiveSpringSpec(dampingRatio = 0.78f),
    label: String = "DpAnimation",
): Dp = animateDpAsState(
    targetValue = this,
    animationSpec = animationSpec,
    label = label,
).value

fun expressiveContentTransform(): ContentTransform =
    (fadeIn(animationSpec = tween(180, easing = AlphaEasing)) +
        scaleIn(initialScale = 0.92f, animationSpec = expressiveSpringSpec())) togetherWith
        (fadeOut(animationSpec = tween(120, easing = AlphaEasing)) +
            scaleOut(targetScale = 0.92f, animationSpec = tween(120, easing = PointToPointEasing)))

// Positional Grouped Container Shapes from T8RIN/ImageToolbox (ShapeDefaults.kt)
object ExpressiveShapeDefaults {
    @Composable
    fun byIndex(
        index: Int,
        size: Int,
        outerCorner: Dp = 24.dp,
        innerCorner: Dp = 6.dp,
    ): RoundedCornerShape {
        val allRounded = index == -1 || size <= 1
        val roundTop = allRounded || index == 0
        val roundBottom = allRounded || index == size - 1

        return remember(roundTop, roundBottom, outerCorner, innerCorner) {
            val topCorner = if (roundTop) outerCorner else innerCorner
            val bottomCorner = if (roundBottom) outerCorner else innerCorner
            RoundedCornerShape(
                topStart = topCorner,
                topEnd = topCorner,
                bottomStart = bottomCorner,
                bottomEnd = bottomCorner,
            )
        }
    }
}

/**
 * Layer-phase only press scale: `scaleState.value` is read exclusively inside `graphicsLayer`,
 * preventing Composition-phase invalidation when buttons or chips are tapped.
 */
@Composable
fun Modifier.expressivePressScale(
    isPressed: Boolean,
    pressedScale: Float = 0.93f,
    dampingRatio: Float = 0.65f,
    stiffness: Float = 430f,
): Modifier {
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = dampingRatio, stiffness = stiffness),
        label = "expressive_press_scale",
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

@Composable
fun Modifier.expressiveContainer(
    shape: Shape,
    containerColor: Color,
    drawBorder: Boolean = true,
    borderAlpha: Float = 0.16f,
): Modifier {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = borderAlpha)
    return this
        .clip(shape)
        .background(color = containerColor, shape = shape)
        .then(
            if (drawBorder) {
                Modifier.border(width = 1.dp, color = borderColor, shape = shape)
            } else {
                Modifier
            },
        )
}

/**
 * Theme-agnostic vertical fading edge using an offscreen compositing layer (`BlendMode.DstIn`).
 * Eliminates harsh rectangular clipping edges on scrollable lists and above floating docks
 * across Light, Dark, Material You, and Pure Black AMOLED themes.
 */
fun Modifier.verticalFadingEdge(
    topFade: Dp = 0.dp,
    bottomFade: Dp = 0.dp,
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val height = size.height
        if (height <= 0f) return@drawWithContent
        val topPx = topFade.toPx().coerceIn(0f, height * 0.45f)
        val bottomPx = bottomFade.toPx().coerceIn(0f, height * 0.45f)
        if (topPx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = topPx,
                ),
                topLeft = androidx.compose.ui.geometry.Offset.Zero,
                size = androidx.compose.ui.geometry.Size(size.width, topPx),
                blendMode = BlendMode.DstIn,
            )
        }
        if (bottomPx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = height - bottomPx,
                    endY = height,
                ),
                topLeft = androidx.compose.ui.geometry.Offset(0f, height - bottomPx),
                size = androidx.compose.ui.geometry.Size(size.width, bottomPx),
                blendMode = BlendMode.DstIn,
            )
        }
    }
