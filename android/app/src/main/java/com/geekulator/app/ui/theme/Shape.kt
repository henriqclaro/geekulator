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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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

/**
 * Flat top edge with concave (inverted) bottom corners so the bottom dock container beneath
 * visually appears to rise up with smooth rounded top corners.
 */
fun invertedBottomCornersShape(cornerRadius: Dp = 24.dp): Shape = GenericShape { size, _ ->
    val r = (cornerRadius.value * (size.width / 360f).coerceIn(0.75f, 3.5f))
        .coerceAtMost(size.minDimension / 4f)
    val w = size.width
    val h = size.height
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, h)
    // Concave bottom-right corner curving upward & inward so the dock below appears rounded
    arcTo(
        rect = Rect(left = w - 2f * r, top = h - r, right = w, bottom = h + r),
        startAngleDegrees = 0f,
        sweepAngleDegrees = -90f,
        forceMoveTo = false,
    )
    lineTo(r, h - r)
    // Concave bottom-left corner curving downward to (0, h)
    arcTo(
        rect = Rect(left = 0f, top = h - r, right = 2f * r, bottom = h + r),
        startAngleDegrees = -90f,
        sweepAngleDegrees = -90f,
        forceMoveTo = false,
    )
    close()
}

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
 * Material 3 Expressive Motion Tokens (`m3.material.io/styles/motion`):
 * - Spatial springs animate position, scale, and bounds with controlled expressive overshoot.
 * - Effects springs animate opacity and color with critical damping (zero overshoot).
 */
object M3MotionTokens {
    fun <T> fastSpatial(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 700f)
    fun <T> defaultSpatial(): SpringSpec<T> = spring(dampingRatio = 0.75f, stiffness = 380f)
    fun <T> slowSpatial(): SpringSpec<T> = spring(dampingRatio = 0.80f, stiffness = 200f)

    fun <T> fastEffects(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 1600f)
    fun <T> defaultEffects(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 800f)
    fun <T> slowEffects(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 400f)
}

/** M3 Shared-Axis X transition for peer lateral navigation (tabs, modes, steppers). */
fun sharedAxisXTransform(forward: Boolean = true): ContentTransform {
    val direction = if (forward) 1 else -1
    val spatial = M3MotionTokens.defaultSpatial<IntOffset>()
    val effects = M3MotionTokens.fastEffects<Float>()
    return (
        slideInHorizontally(animationSpec = spatial) { fullWidth -> (fullWidth * 0.14f * direction).toInt() } +
            fadeIn(animationSpec = effects)
        ) togetherWith (
        slideOutHorizontally(animationSpec = spatial) { fullWidth -> (-fullWidth * 0.14f * direction).toInt() } +
            fadeOut(animationSpec = effects)
        )
}

/** M3 Shared-Axis Y transition for hierarchical vertical drill-down or category swaps. */
fun sharedAxisYTransform(forward: Boolean = true): ContentTransform {
    val direction = if (forward) 1 else -1
    val spatial = M3MotionTokens.defaultSpatial<IntOffset>()
    val effects = M3MotionTokens.fastEffects<Float>()
    return (
        slideInVertically(animationSpec = spatial) { fullHeight -> (fullHeight * 0.12f * direction).toInt() } +
            fadeIn(animationSpec = effects)
        ) togetherWith (
        slideOutVertically(animationSpec = spatial) { fullHeight -> (-fullHeight * 0.12f * direction).toInt() } +
            fadeOut(animationSpec = effects)
        )
}

/** M3 Fade-Through transition for structurally unrelated top-level destinations or empty-to-content swaps. */
fun fadeThroughTransform(): ContentTransform =
    (
        fadeIn(animationSpec = tween(durationMillis = 210, delayMillis = 90, easing = AlphaEasing)) +
            scaleIn(
                initialScale = 0.94f,
                animationSpec = M3MotionTokens.defaultSpatial(),
            )
        ) togetherWith fadeOut(animationSpec = tween(durationMillis = 90, easing = AlphaEasing))

/**
 * Scroll-frame-only state holder for Material 3 Carousel lateral edge transitions and
 * tap-to-center smooth scrolling. Stores viewport/item coordinates without triggering
 * Compose recomposition during scroll.
 */
class CarouselViewportState {
    var leftInRoot: Float = 0f
    var widthPx: Float = 0f
    var topInRoot: Float = 0f
    var heightPx: Float = 0f
    private val horizontalItemBounds = HashMap<Any, Pair<Float, Float>>()

    internal fun recordHorizontalItem(key: Any, contentLeftPx: Float, itemWidthPx: Float) {
        horizontalItemBounds[key] = contentLeftPx to itemWidthPx
    }

    /**
     * Smoothly scrolls [scrollState] so the tapped item centers inside the horizontal viewport,
     * naturally clamping to `[0, scrollState.maxValue]` when near either edge.
     */
    suspend fun centerItem(scrollState: ScrollState, key: Any) {
        val (contentLeft, itemWidth) = horizontalItemBounds[key] ?: return
        if (widthPx <= 0f || scrollState.maxValue <= 0) return
        val itemCenter = contentLeft + itemWidth * 0.5f
        val targetScroll = (itemCenter - widthPx * 0.5f)
            .roundToInt()
            .coerceIn(0, scrollState.maxValue)
        if (targetScroll != scrollState.value) {
            scrollState.animateScrollTo(
                value = targetScroll,
                animationSpec = M3MotionTokens.defaultSpatial(),
            )
        }
    }
}

private class CarouselItemMetrics {
    var contentOffsetPx: Float = 0f
    var sizePx: Float = 0f
    var measured: Boolean = false
}

@Composable
fun rememberCarouselViewportState(): CarouselViewportState = remember { CarouselViewportState() }

/**
 * Records the visible viewport bounds for child [carouselEdgeItem] and [verticalCarouselEdgeItem]
 * transforms. Apply BEFORE `horizontalScroll(scrollState)` or `verticalScroll(scrollState)`.
 */
fun Modifier.carouselViewport(state: CarouselViewportState): Modifier =
    this.onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        state.leftInRoot = pos.x
        state.widthPx = coords.size.width.toFloat()
        state.topInRoot = pos.y
        state.heightPx = coords.size.height.toFloat()
    }

/**
 * Material 3 Carousel lateral edge transition (100% GPU layer-phase, zero recomposition).
 * Smoothly scales down (`1.0f -> 0.86f`) and softens (`1.0f -> 0.65f`) items as they enter or
 * exit the lateral edges of a horizontal scrollable container, while keeping the first/last items
 * crisp at scroll rest bounds. When [itemKey] is provided, [CarouselViewportState.centerItem] can
 * smoothly center this item on tap when not clamped at a scroll boundary.
 */
@Composable
fun Modifier.carouselEdgeItem(
    scrollState: ScrollState,
    viewportState: CarouselViewportState,
    itemKey: Any? = null,
    minEdgeScale: Float = 0.86f,
    minEdgeAlpha: Float = 0.65f,
): Modifier {
    val metrics = remember { CarouselItemMetrics() }
    return this
        .onGloballyPositioned { coords ->
            val contentLeft =
                coords.positionInRoot().x - viewportState.leftInRoot + scrollState.value.toFloat()
            val itemWidth = coords.size.width.toFloat()
            metrics.contentOffsetPx = contentLeft
            metrics.sizePx = itemWidth
            metrics.measured = true
            if (itemKey != null) {
                viewportState.recordHorizontalItem(itemKey, contentLeft, itemWidth)
            }
        }
        .graphicsLayer {
            val scroll = scrollState.value.toFloat()
            val maxScroll = scrollState.maxValue.toFloat()
            val viewportWidth = viewportState.widthPx
            if (!metrics.measured || viewportWidth <= 0f || maxScroll <= 0f || metrics.sizePx <= 0f) {
                scaleX = 1f
                scaleY = 1f
                alpha = 1f
                return@graphicsLayer
            }

            val visibleLeft = metrics.contentOffsetPx - scroll
            val visibleRight = visibleLeft + metrics.sizePx
            val edgeZone = (viewportWidth * 0.16f).coerceIn(28f, 76f)
            val denom = edgeZone + metrics.sizePx * 0.55f

            val leftWeight = (scroll / edgeZone).coerceIn(0f, 1f)
            val leftProgress = if (visibleLeft < edgeZone && leftWeight > 0f) {
                ((edgeZone - visibleLeft) / denom).coerceIn(0f, 1f) * leftWeight
            } else {
                0f
            }

            val rightWeight = ((maxScroll - scroll) / edgeZone).coerceIn(0f, 1f)
            val rightProgress = if (visibleRight > viewportWidth - edgeZone && rightWeight > 0f) {
                ((visibleRight - (viewportWidth - edgeZone)) / denom).coerceIn(0f, 1f) * rightWeight
            } else {
                0f
            }

            val edgeProgress = maxOf(leftProgress, rightProgress).coerceIn(0f, 1f)
            val scale = 1f - (1f - minEdgeScale) * edgeProgress
            scaleX = scale
            scaleY = scale
            alpha = 1f - (1f - minEdgeAlpha) * edgeProgress
            transformOrigin = when {
                leftProgress > rightProgress -> TransformOrigin(1f, 0.5f)
                rightProgress > leftProgress -> TransformOrigin(0f, 0.5f)
                else -> TransformOrigin.Center
            }
        }
}

/**
 * Vertical Material 3 Carousel edge transition for `LazyColumn` grouped lists (e.g., History,
 * Converter "All Units"). Runs 100% in the GPU `graphicsLayer` phase with zero recomposition.
 */
fun Modifier.verticalCarouselEdgeItem(
    listState: LazyListState,
    index: Int,
    minEdgeScale: Float = 0.93f,
    minEdgeAlpha: Float = 0.62f,
): Modifier = this.graphicsLayer {
    val layoutInfo = listState.layoutInfo
    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        ?: return@graphicsLayer
    val viewportStart = layoutInfo.viewportStartOffset.toFloat()
    val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
    val viewportHeight = viewportEnd - viewportStart
    if (viewportHeight <= 0f || itemInfo.size <= 0) {
        scaleX = 1f
        scaleY = 1f
        alpha = 1f
        return@graphicsLayer
    }

    val edgeZone = (viewportHeight * 0.14f).coerceIn(28f, 76f)
    val denom = edgeZone + itemInfo.size * 0.55f

    val topWeight = if (listState.firstVisibleItemIndex == 0) {
        (listState.firstVisibleItemScrollOffset.toFloat() / edgeZone).coerceIn(0f, 1f)
    } else {
        1f
    }

    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()
    val bottomWeight = when {
        lastVisible != null && lastVisible.index == layoutInfo.totalItemsCount - 1 -> {
            val overflow = (lastVisible.offset + lastVisible.size - viewportEnd).coerceAtLeast(0f)
            (overflow / edgeZone).coerceIn(0f, 1f)
        }
        listState.canScrollForward -> 1f
        else -> 0f
    }

    val itemTop = itemInfo.offset.toFloat()
    val itemBottom = itemTop + itemInfo.size.toFloat()

    val topProgress = if (itemTop < viewportStart + edgeZone && topWeight > 0f) {
        (((viewportStart + edgeZone) - itemTop) / denom).coerceIn(0f, 1f) * topWeight
    } else {
        0f
    }

    val bottomProgress = if (itemBottom > viewportEnd - edgeZone && bottomWeight > 0f) {
        ((itemBottom - (viewportEnd - edgeZone)) / denom).coerceIn(0f, 1f) * bottomWeight
    } else {
        0f
    }

    val edgeProgress = maxOf(topProgress, bottomProgress).coerceIn(0f, 1f)
    val scale = 1f - (1f - minEdgeScale) * edgeProgress
    scaleX = scale
    scaleY = scale
    alpha = 1f - (1f - minEdgeAlpha) * edgeProgress
    transformOrigin = when {
        topProgress > bottomProgress -> TransformOrigin(0.5f, 1f)
        bottomProgress > topProgress -> TransformOrigin(0.5f, 0f)
        else -> TransformOrigin.Center
    }
}

/**
 * Vertical Material 3 Carousel edge transition for `verticalScroll(ScrollState)` grouped lists
 * (e.g., `HistoryTopSheet`). Runs 100% in the GPU `graphicsLayer` phase with zero recomposition.
 */
@Composable
fun Modifier.verticalCarouselEdgeItem(
    scrollState: ScrollState,
    viewportState: CarouselViewportState,
    minEdgeScale: Float = 0.93f,
    minEdgeAlpha: Float = 0.62f,
): Modifier {
    val metrics = remember { CarouselItemMetrics() }
    return this
        .onGloballyPositioned { coords ->
            metrics.contentOffsetPx =
                coords.positionInRoot().y - viewportState.topInRoot + scrollState.value.toFloat()
            metrics.sizePx = coords.size.height.toFloat()
            metrics.measured = true
        }
        .graphicsLayer {
            val scroll = scrollState.value.toFloat()
            val maxScroll = scrollState.maxValue.toFloat()
            val viewportHeight = viewportState.heightPx
            if (!metrics.measured || viewportHeight <= 0f || maxScroll <= 0f || metrics.sizePx <= 0f) {
                scaleX = 1f
                scaleY = 1f
                alpha = 1f
                return@graphicsLayer
            }

            val visibleTop = metrics.contentOffsetPx - scroll
            val visibleBottom = visibleTop + metrics.sizePx
            val edgeZone = (viewportHeight * 0.14f).coerceIn(28f, 76f)
            val denom = edgeZone + metrics.sizePx * 0.55f

            val topWeight = (scroll / edgeZone).coerceIn(0f, 1f)
            val topProgress = if (visibleTop < edgeZone && topWeight > 0f) {
                ((edgeZone - visibleTop) / denom).coerceIn(0f, 1f) * topWeight
            } else {
                0f
            }

            val bottomWeight = ((maxScroll - scroll) / edgeZone).coerceIn(0f, 1f)
            val bottomProgress = if (visibleBottom > viewportHeight - edgeZone && bottomWeight > 0f) {
                ((visibleBottom - (viewportHeight - edgeZone)) / denom).coerceIn(0f, 1f) * bottomWeight
            } else {
                0f
            }

            val edgeProgress = maxOf(topProgress, bottomProgress).coerceIn(0f, 1f)
            val scale = 1f - (1f - minEdgeScale) * edgeProgress
            scaleX = scale
            scaleY = scale
            alpha = 1f - (1f - minEdgeAlpha) * edgeProgress
            transformOrigin = when {
                topProgress > bottomProgress -> TransformOrigin(0.5f, 1f)
                bottomProgress > topProgress -> TransformOrigin(0.5f, 0f)
                else -> TransformOrigin.Center
            }
        }
}
