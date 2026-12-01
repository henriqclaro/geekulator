package com.geekulator.app.ui.features.graphing

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import com.geekulator.app.domain.model.FeaturePointKind
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.PlotPoint
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ui.components.CursorEditableMathText
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.IntegralCompactKeypad
import com.geekulator.app.ui.components.MoreSymbolsBottomSheet
import com.geekulator.app.ui.components.WorkspaceSettingsButton
import com.geekulator.app.ui.components.deleteAtCursor
import com.geekulator.app.ui.components.insertAtCursor
import com.geekulator.app.ui.components.unpackCursorTemplate
import com.geekulator.app.ui.features.calculator.GraphingUiState
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.M3MotionTokens
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import java.util.Locale
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class CachedCurveStroke(
    val path: Path,
    val totalLength: Float,
    val color: Color,
    val isRevealExtension: Boolean,
    val entryContours: List<Pair<Path, Float>> = emptyList(),
)

private enum class RevealZone { LEFT, STATIC, RIGHT }

private fun splitSegmentByCoverage(
    points: List<PlotPoint>,
    coveredRange: ClosedFloatingPointRange<Double>,
): List<Pair<List<PlotPoint>, RevealZone>> {
    if (points.size < 2) return emptyList()
    val lo = coveredRange.start
    val hi = coveredRange.endInclusive

    fun zoneOf(x: Double): RevealZone = when {
        x < lo -> RevealZone.LEFT
        x > hi -> RevealZone.RIGHT
        else -> RevealZone.STATIC
    }

    fun interp(a: PlotPoint, b: PlotPoint, targetX: Double): PlotPoint {
        val dx = b.x - a.x
        val t = if (dx != 0.0) ((targetX - a.x) / dx).coerceIn(0.0, 1.0) else 0.0
        return PlotPoint(targetX, a.y + (b.y - a.y) * t)
    }

    val runs = mutableListOf<Pair<List<PlotPoint>, RevealZone>>()
    var currentZone = zoneOf(points[0].x)
    var currentRun = mutableListOf(points[0])

    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val nextZone = zoneOf(curr.x)

        if (nextZone == currentZone) {
            currentRun.add(curr)
            continue
        }

        // Crosses one or both boundaries (lo, hi) between prev and curr
        if (currentZone == RevealZone.LEFT && nextZone == RevealZone.STATIC) {
            val bLo = interp(prev, curr, lo)
            currentRun.add(bLo)
            if (currentRun.size >= 2) runs.add(currentRun to RevealZone.LEFT)
            currentRun = mutableListOf(bLo, curr)
        } else if (currentZone == RevealZone.STATIC && nextZone == RevealZone.LEFT) {
            val bLo = interp(prev, curr, lo)
            currentRun.add(bLo)
            if (currentRun.size >= 2) runs.add(currentRun to RevealZone.STATIC)
            currentRun = mutableListOf(bLo, curr)
        } else if (currentZone == RevealZone.STATIC && nextZone == RevealZone.RIGHT) {
            val bHi = interp(prev, curr, hi)
            currentRun.add(bHi)
            if (currentRun.size >= 2) runs.add(currentRun to RevealZone.STATIC)
            currentRun = mutableListOf(bHi, curr)
        } else if (currentZone == RevealZone.RIGHT && nextZone == RevealZone.STATIC) {
            val bHi = interp(prev, curr, hi)
            currentRun.add(bHi)
            if (currentRun.size >= 2) runs.add(currentRun to RevealZone.RIGHT)
            currentRun = mutableListOf(bHi, curr)
        } else if (currentZone == RevealZone.LEFT && nextZone == RevealZone.RIGHT) {
            val bLo = interp(prev, curr, lo)
            val bHi = interp(prev, curr, hi)
            currentRun.add(bLo)
            if (currentRun.size >= 2) runs.add(currentRun to RevealZone.LEFT)
            runs.add(listOf(bLo, bHi) to RevealZone.STATIC)
            currentRun = mutableListOf(bHi, curr)
        } else {
            // RIGHT -> LEFT
            val bHi = interp(prev, curr, hi)
            val bLo = interp(prev, curr, lo)
            currentRun.add(bHi)
            if (currentRun.size >= 2) runs.add(currentRun to RevealZone.RIGHT)
            runs.add(listOf(bHi, bLo) to RevealZone.STATIC)
            currentRun = mutableListOf(bLo, curr)
        }
        currentZone = nextZone
    }

    if (currentRun.size >= 2) {
        runs.add(currentRun to currentZone)
    }
    return runs
}

@Composable
fun GraphingWorkspaceScreen(
    state: GraphingUiState,
    onViewportChanged: (Viewport2D, Long) -> Unit,
    onFunctionsChanged: (List<String>) -> Unit,
    onResetViewport: () -> Unit,
    onSelectFeature: (PlotFeaturePoint?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val curvePalette = remember(colors) {
        listOf(
            colors.primary,
            colors.tertiary,
            colors.secondary,
            colors.error,
        )
    }

    var functionsExpanded by rememberSaveable { mutableStateOf(true) }
    var editingFunctionIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingCursor by rememberSaveable { mutableStateOf(0) }
    var showCatalogSheet by rememberSaveable { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Keep editing index & cursor valid if function list changes
    LaunchedEffect(editingFunctionIndex) {
        val idx = editingFunctionIndex
        if (idx != null && idx < state.functions.size) {
            editingCursor = state.functions[idx].length
        }
    }
    LaunchedEffect(state.functions.size) {
        val idx = editingFunctionIndex
        if (idx != null && idx >= state.functions.size) {
            editingFunctionIndex = null
        }
    }

    // One-shot entry stroke draw animation when switching into the Graphing tab (never replayed inside tab)
    val entryStrokeProgress = remember { Animatable(0f) }
    var hasPlayedEntryAnimation by remember { mutableStateOf(false) }
    var entryAnimationCompleted by remember { mutableStateOf(false) }
    LaunchedEffect(state.batch != null) {
        if (!hasPlayedEntryAnimation && state.batch != null) {
            hasPlayedEntryAnimation = true
            entryStrokeProgress.snapTo(0f)
            try {
                entryStrokeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 680,
                        easing = FastOutSlowInEasing,
                    ),
                )
            } finally {
                entryAnimationCompleted = true
            }
        }
    }

    // Fallback short stroke draw animation ONLY for newly uncovered regions after abrupt jumps
    val revealStrokeProgress = remember { Animatable(1f) }
    LaunchedEffect(state.batchRevision) {
        if (hasPlayedEntryAnimation && state.previousCoveredXRange != null) {
            revealStrokeProgress.snapTo(0f)
            revealStrokeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 150,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            revealStrokeProgress.snapTo(1f)
        }
    }

    val allFeatures = remember(state.batch) {
        val batch = state.batch ?: return@remember emptyList()
        buildList {
            batch.curves.forEachIndexed { idx, curve ->
                curve.roots.forEach { r ->
                    add(
                        PlotFeaturePoint(
                            kind = FeaturePointKind.ROOT,
                            x = r.x,
                            y = r.y,
                            curveIndex = idx,
                        ),
                    )
                }
                addAll(curve.extrema)
            }
            addAll(batch.intersections)
        }
    }

    // Smooth pop-in animation for peaks/roots/intersections after pan or zoom refinement (zero 1-frame flash)
    val featurePointsPopProgress = remember { Animatable(1f) }
    var lastPoppedBatchRevision by remember { mutableStateOf(-1L) }
    val latestBatchRevision = rememberUpdatedState(state.batchRevision)
    val latestEntryCompleted = rememberUpdatedState(entryAnimationCompleted)
    LaunchedEffect(state.batchRevision) {
        if (entryAnimationCompleted) {
            if (allFeatures.isNotEmpty()) {
                featurePointsPopProgress.snapTo(0f)
                lastPoppedBatchRevision = state.batchRevision
                featurePointsPopProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = 380f,
                    ),
                )
            } else {
                // Fast interactive pass has no features yet: hold pop at 0 so the upcoming high-res pass
                // never flashes at 100% before animating in.
                featurePointsPopProgress.snapTo(0f)
                lastPoppedBatchRevision = state.batchRevision
            }
        } else {
            lastPoppedBatchRevision = state.batchRevision
        }
    }

    // Always read latest viewport/callbacks inside Unit-keyed pointerInput so pan & pinch never restart mid-gesture
    val latestViewport by rememberUpdatedState(state.viewport)
    val latestCanvasSize by rememberUpdatedState(canvasSize)
    val latestOnViewportChanged by rememberUpdatedState(onViewportChanged)
    val latestAllFeatures by rememberUpdatedState(allFeatures)
    val latestOnSelectFeature by rememberUpdatedState(onSelectFeature)

    // Smooth Desmos-style animated viewport reset (cancelled immediately if user pans/zooms)
    val resetScope = rememberCoroutineScope()
    var resetAnimJob by remember { mutableStateOf<Job?>(null) }

    val triggerAnimatedReset: () -> Unit = {
        resetAnimJob?.cancel()
        val startVp = latestViewport
        val targetVp = Viewport2D()
        resetAnimJob = resetScope.launch {
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 260f,
                ),
            ) {
                val t = value.toDouble()
                val curVp = startVp.copy(
                    xMin = startVp.xMin + (targetVp.xMin - startVp.xMin) * t,
                    xMax = startVp.xMax + (targetVp.xMax - startVp.xMax) * t,
                    yMin = startVp.yMin + (targetVp.yMin - startVp.yMin) * t,
                    yMax = startVp.yMax + (targetVp.yMax - startVp.yMax) * t,
                )
                latestOnViewportChanged(curVp, 60L)
            }
            onResetViewport()
        }
    }

    val isEditing = editingFunctionIndex != null

    // Dismiss selected feature callout on Back when not editing a function
    BackHandler(enabled = !isEditing && state.selectedFeature != null) {
        onSelectFeature(null)
    }

    // Back closes function editor & returns to function list
    BackHandler(enabled = isEditing) {
        editingFunctionIndex = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row with title, reset control, collapsible function sheet toggle, and Settings button
        // Locked to min 40.dp so exiting the 40.dp action buttons never causes a vertical snap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.graph_workspace_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GraphControlChip(
                    label = stringResource(R.string.graph_reset_view),
                    onClick = triggerAnimatedReset,
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isEditing,
                    enter = fadeIn(tween(180)) +
                        scaleIn(
                            initialScale = 0.78f,
                            animationSpec = M3MotionTokens.fastSpatial(),
                        ) +
                        expandHorizontally(
                            expandFrom = Alignment.End,
                            animationSpec = M3MotionTokens.defaultSpatial(),
                        ),
                    exit = fadeOut(tween(130)) +
                        scaleOut(targetScale = 0.78f) +
                        shrinkHorizontally(
                            shrinkTowards = Alignment.End,
                            animationSpec = M3MotionTokens.defaultSpatial(),
                        ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val toggleDesc = if (functionsExpanded) {
                            stringResource(R.string.cd_graph_collapse_functions)
                        } else {
                            stringResource(R.string.cd_graph_expand_functions)
                        }
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (functionsExpanded) 180f else 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "graph_functions_chevron_rot",
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerHigh)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = toggleDesc
                                }
                                .clickable { functionsExpanded = !functionsExpanded },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = GeekulatorIcons.ChevronDown,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        WorkspaceSettingsButton(onOpenSettings = onOpenSettings)
                    }
                }
            }
        }

        // Responsive split:
        // - Browse mode: generous top graph + bottom scrollable list (up to 2 functions + Add)
        // - Edit mode: ~48% top graph + ~52% highlighted function card + docked compact math keypad
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val functionsSectionHeight = 212.dp
            val editGraphHeight = (maxHeight * 0.46f).coerceIn(160.dp, 360.dp)
            val editPanelHeight = (maxHeight - editGraphHeight).coerceAtLeast(240.dp)
            val targetGraphHeight = when {
                isEditing -> editGraphHeight
                functionsExpanded -> (maxHeight - functionsSectionHeight - 8.dp).coerceAtLeast(200.dp)
                else -> maxHeight
            }
            val animatedGraphHeight by animateDpAsState(
                targetValue = targetGraphHeight,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = if (isEditing) 360f else Spring.StiffnessMedium,
                ),
                label = "graph_canvas_height",
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Hardware-accelerated 2D Graph Canvas with continuous pan/pinch & entry stroke animation
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedGraphHeight)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.surfaceContainerLowest)
                        .border(
                            width = 1.dp,
                            color = colors.outlineVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(24.dp),
                        )
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                resetAnimJob?.cancel()
                                if (!entryAnimationCompleted) {
                                    entryAnimationCompleted = true
                                    resetScope.launch { entryStrokeProgress.snapTo(1f) }
                                }
                                val size = latestCanvasSize
                                if (size.width <= 0 || size.height <= 0) return@detectTransformGestures
                                val vp = latestViewport
                                val xSpan = vp.xMax - vp.xMin
                                val ySpan = vp.yMax - vp.yMin
                                if (xSpan <= 0.0 || ySpan <= 0.0) return@detectTransformGestures

                                val w = size.width.toDouble()
                                val h = size.height.toDouble()
                                val clampedZoom = zoom.coerceIn(0.6f, 1.8f).toDouble()

                                val cxNorm = (centroid.x.toDouble() / w).coerceIn(0.0, 1.0)
                                val cyNorm = (centroid.y.toDouble() / h).coerceIn(0.0, 1.0)
                                val worldCx = vp.xMin + cxNorm * xSpan
                                val worldCy = vp.yMax - cyNorm * ySpan

                                val invZoom = 1.0 / clampedZoom
                                val newXSpan = (xSpan * invZoom).coerceIn(1e-4, 1e6)
                                val newYSpan = (ySpan * invZoom).coerceIn(1e-4, 1e6)

                                val dxWorld = (pan.x.toDouble() / w) * newXSpan
                                val dyWorld = (pan.y.toDouble() / h) * newYSpan

                                val nextXMin = worldCx - cxNorm * newXSpan - dxWorld
                                val nextYMax = worldCy + cyNorm * newYSpan + dyWorld

                                latestOnViewportChanged(
                                    vp.copy(
                                        xMin = nextXMin,
                                        xMax = nextXMin + newXSpan,
                                        yMin = nextYMax - newYSpan,
                                        yMax = nextYMax,
                                    ),
                                    35L,
                                )
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { tapOffset ->
                                val size = latestCanvasSize
                                if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                                val vp = latestViewport
                                val xSpan = vp.xMax - vp.xMin
                                val ySpan = vp.yMax - vp.yMin
                                if (xSpan <= 0.0 || ySpan <= 0.0) return@detectTapGestures

                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val snapRadiusSq = 48f * 48f

                                var best: PlotFeaturePoint? = null
                                var bestDistSq = snapRadiusSq
                                for (fp in latestAllFeatures) {
                                    val sx = (((fp.x - vp.xMin) / xSpan) * w).toFloat()
                                    val sy = (((vp.yMax - fp.y) / ySpan) * h).toFloat()
                                    val dx = sx - tapOffset.x
                                    val dy = sy - tapOffset.y
                                    val dSq = dx * dx + dy * dy
                                    if (dSq < bestDistSq) {
                                        bestDistSq = dSq
                                        best = fp
                                    }
                                }
                                latestOnSelectFeature(best)
                            }
                        },
                ) {
                    val gridColor = colors.outlineVariant.copy(alpha = 0.35f)
                    val axisColor = colors.onSurfaceVariant.copy(alpha = 0.65f)
                    val markerFill = colors.surfaceContainerLowest
                    val batch = state.batch
                    val sampledVp = state.sampledViewport
                    val prevCoveredXRange = state.previousCoveredXRange
                    val viewportState = rememberUpdatedState(state.viewport)
                    val featuresState = rememberUpdatedState(allFeatures)
                    val selectedFeatureState = rememberUpdatedState(state.selectedFeature)

                    // Cache Paths + PathMeasure ONLY when batch / sampledViewport / size changes (never on pan/zoom frames)
                    val needEntryPaths = !entryAnimationCompleted
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val w = size.width
                                val h = size.height
                                val strokeWidthPx = 2.5.dp.toPx()

                                val refVp = sampledVp
                                val refXSpan = if (refVp != null) refVp.xMax - refVp.xMin else 0.0
                                val refYSpan = if (refVp != null) refVp.yMax - refVp.yMin else 0.0
                                // refVp was sampled with 2x horizontal overscan (50% each side); project at 1:1 visible
                                // pixel scale so scaleX == scaleY == 1.0 at rest and during pan (zero stroke distortion)
                                val baseXSpan = refXSpan / 2.0
                                val baseXMin = if (refVp != null) refVp.xMin + baseXSpan * 0.5 else 0.0
                                val baseXMax = baseXMin + baseXSpan

                                val cachedStrokes = if (
                                    batch != null &&
                                    refVp != null &&
                                    baseXSpan > 0.0 &&
                                    refYSpan > 0.0 &&
                                    w > 0f &&
                                    h > 0f
                                ) {
                                    fun refScreenX(wx: Double): Float =
                                        (((wx - baseXMin) / baseXSpan) * w).toFloat()

                                    fun refScreenY(wy: Double): Float =
                                        (((refVp.yMax - wy) / refYSpan) * h).toFloat()

                                    val measure = PathMeasure()
                                    val yClipLo = -h * 8f
                                    val yClipHi = h * 9f
                                    val visibleYLo = -h * 0.25f
                                    val visibleYHi = h * 1.25f

                                    // Emit ONE Path per continuous visible contour so PathMeasure.length is exact
                                    // (multi-contour Paths only report contour 0's length, which causes dashed artifacts)
                                    fun buildVisibleClippedContours(pts: List<PlotPoint>): List<Pair<Path, Float>> {
                                        if (pts.size < 2) return emptyList()
                                        val result = mutableListOf<Pair<Path, Float>>()
                                        var activePath: Path? = null
                                        for (i in 0 until pts.size - 1) {
                                            val a = pts[i]
                                            val b = pts[i + 1]
                                            if ((a.x < baseXMin && b.x < baseXMin) ||
                                                (a.x > baseXMax && b.x > baseXMax)
                                            ) {
                                                if (activePath != null) {
                                                    measure.setPath(activePath, false)
                                                    if (measure.length > 0f) {
                                                        result.add(activePath to measure.length)
                                                    }
                                                    activePath = null
                                                }
                                                continue
                                            }
                                            val sx0 = refScreenX(a.x)
                                            val sy0 = refScreenY(a.y).coerceIn(yClipLo, yClipHi)
                                            val sx1 = refScreenX(b.x)
                                            val sy1 = refScreenY(b.y).coerceIn(yClipLo, yClipHi)
                                            if ((sy0 < visibleYLo && sy1 < visibleYLo) ||
                                                (sy0 > visibleYHi && sy1 > visibleYHi)
                                            ) {
                                                if (activePath != null) {
                                                    measure.setPath(activePath, false)
                                                    if (measure.length > 0f) {
                                                        result.add(activePath to measure.length)
                                                    }
                                                    activePath = null
                                                }
                                                continue
                                            }
                                            if (activePath == null) {
                                                activePath = Path().apply { moveTo(sx0, sy0) }
                                            }
                                            activePath.lineTo(sx1, sy1)
                                        }
                                        if (activePath != null) {
                                            measure.setPath(activePath, false)
                                            if (measure.length > 0f) {
                                                result.add(activePath to measure.length)
                                            }
                                        }
                                        return result
                                    }

                                    fun buildStroke(
                                        pts: List<PlotPoint>,
                                        color: Color,
                                        reverseOrder: Boolean,
                                        isRevealExtension: Boolean,
                                    ): CachedCurveStroke? {
                                        if (pts.size < 2) return null
                                        val path = Path()
                                        val count = pts.size
                                        for (i in 0 until count) {
                                            val pt = if (reverseOrder) pts[count - 1 - i] else pts[i]
                                            val sx = refScreenX(pt.x)
                                            val sy = refScreenY(pt.y).coerceIn(yClipLo, yClipHi)
                                            if (i == 0) {
                                                path.moveTo(sx, sy)
                                            } else {
                                                path.lineTo(sx, sy)
                                            }
                                        }
                                        val length = if (isRevealExtension) {
                                            measure.setPath(path, false)
                                            measure.length
                                        } else {
                                            0f
                                        }
                                        val entryContours = if (needEntryPaths && !isRevealExtension) {
                                            buildVisibleClippedContours(pts)
                                        } else {
                                            emptyList()
                                        }
                                        return CachedCurveStroke(
                                            path = path,
                                            totalLength = length,
                                            color = color,
                                            isRevealExtension = isRevealExtension,
                                            entryContours = entryContours,
                                        )
                                    }

                                    buildList {
                                        batch.curves.forEachIndexed { idx, curve ->
                                            val curveColor = curvePalette[idx % curvePalette.size]
                                            for (seg in curve.segments) {
                                                if (seg.points.size < 2) continue
                                                if (prevCoveredXRange == null) {
                                                    buildStroke(
                                                        pts = seg.points,
                                                        color = curveColor,
                                                        reverseOrder = false,
                                                        isRevealExtension = false,
                                                    )?.let(::add)
                                                } else {
                                                    val splitRuns = splitSegmentByCoverage(
                                                        points = seg.points,
                                                        coveredRange = prevCoveredXRange,
                                                    )
                                                    for ((runPts, zone) in splitRuns) {
                                                        if (zone == RevealZone.STATIC) {
                                                            buildStroke(
                                                                pts = runPts,
                                                                color = curveColor,
                                                                reverseOrder = false,
                                                                isRevealExtension = false,
                                                            )?.let(::add)
                                                        } else {
                                                            // Animate ONLY the newly revealed portion inside the visible window;
                                                            // keep off-screen overscan tails static so the 150ms dash plays at full speed on screen
                                                            val visibleSplit = splitSegmentByCoverage(
                                                                points = runPts,
                                                                coveredRange = baseXMin..baseXMax,
                                                            )
                                                            for ((subPts, subZone) in visibleSplit) {
                                                                val isVisibleReveal = subZone == RevealZone.STATIC
                                                                buildStroke(
                                                                    pts = subPts,
                                                                    color = curveColor,
                                                                    reverseOrder = isVisibleReveal && zone == RevealZone.LEFT,
                                                                    isRevealExtension = isVisibleReveal,
                                                                )?.let(::add)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    emptyList()
                                }

                                onDrawBehind {
                                    val vp = viewportState.value
                                    val xSpan = vp.xMax - vp.xMin
                                    val ySpan = vp.yMax - vp.yMin
                                    if (xSpan <= 0.0 || ySpan <= 0.0) return@onDrawBehind

                                    fun toScreenX(wx: Double): Float =
                                        (((wx - vp.xMin) / xSpan) * w).toFloat()

                                    fun toScreenY(wy: Double): Float =
                                        (((vp.yMax - wy) / ySpan) * h).toFloat()

                                    val xStep = niceGridStep(xSpan / 6.0)
                                    val yStep = niceGridStep(ySpan / 6.0)
                                    val gridStrokePx = 1.dp.toPx()
                                    val axisStrokePx = 1.6.dp.toPx()

                                    val firstGridX = (vp.xMin / xStep).toInt() * xStep
                                    var gx = firstGridX - xStep
                                    var guard = 0
                                    while (gx <= vp.xMax + xStep && guard < 40) {
                                        val sx = toScreenX(gx)
                                        if (sx in 0f..w) {
                                            drawLine(
                                                color = gridColor,
                                                start = Offset(sx, 0f),
                                                end = Offset(sx, h),
                                                strokeWidth = gridStrokePx,
                                            )
                                        }
                                        gx += xStep
                                        guard++
                                    }

                                    val firstGridY = (vp.yMin / yStep).toInt() * yStep
                                    var gy = firstGridY - yStep
                                    guard = 0
                                    while (gy <= vp.yMax + yStep && guard < 40) {
                                        val sy = toScreenY(gy)
                                        if (sy in 0f..h) {
                                            drawLine(
                                                color = gridColor,
                                                start = Offset(0f, sy),
                                                end = Offset(w, sy),
                                                strokeWidth = gridStrokePx,
                                            )
                                        }
                                        gy += yStep
                                        guard++
                                    }

                                    val zeroX = toScreenX(0.0)
                                    if (zeroX in 0f..w) {
                                        drawLine(
                                            color = axisColor,
                                            start = Offset(zeroX, 0f),
                                            end = Offset(zeroX, h),
                                            strokeWidth = axisStrokePx,
                                        )
                                    }
                                    val zeroY = toScreenY(0.0)
                                    if (zeroY in 0f..h) {
                                        drawLine(
                                            color = axisColor,
                                            start = Offset(0f, zeroY),
                                            end = Offset(w, zeroY),
                                            strokeWidth = axisStrokePx,
                                        )
                                    }

                                    // Isotropic GPU affine transform from 1:1 visible ref space to live viewport (zero Path rebuilds)
                                    val entryProgress = entryStrokeProgress.value.coerceIn(0f, 1f)
                                    val revealProgress = revealStrokeProgress.value.coerceIn(0f, 1f)
                                    if (cachedStrokes.isNotEmpty() && refVp != null && baseXSpan > 0.0 && refYSpan > 0.0) {
                                        val scaleX = (baseXSpan / xSpan).toFloat()
                                        val scaleY = (refYSpan / ySpan).toFloat()
                                        val translateX = (((baseXMin - vp.xMin) / xSpan) * w).toFloat()
                                        val translateY = (((vp.yMax - refVp.yMax) / ySpan) * h).toFloat()
                                        val avgScale = sqrt((scaleX * scaleY).coerceAtLeast(1e-4f))
                                        val compensatedStrokePx =
                                            (strokeWidthPx / avgScale).coerceIn(0.4f, strokeWidthPx * 4f)
                                        val solidStroke = Stroke(
                                            width = compensatedStrokePx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        )

                                        withTransform({
                                            translate(left = translateX, top = translateY)
                                            scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
                                        }) {
                                            for (cached in cachedStrokes) {
                                                if (entryProgress < 0.999f) {
                                                    for ((ePath, eLen) in cached.entryContours) {
                                                        if (eLen <= 0f) continue
                                                        drawPath(
                                                            path = ePath,
                                                            color = cached.color,
                                                            style = Stroke(
                                                                width = compensatedStrokePx,
                                                                cap = StrokeCap.Round,
                                                                join = StrokeJoin.Round,
                                                                pathEffect = PathEffect.dashPathEffect(
                                                                    intervals = floatArrayOf(eLen, eLen),
                                                                    phase = eLen * (1f - entryProgress),
                                                                ),
                                                            ),
                                                        )
                                                    }
                                                } else if (cached.isRevealExtension &&
                                                    revealProgress < 0.999f &&
                                                    cached.totalLength > 0f
                                                ) {
                                                    drawPath(
                                                        path = cached.path,
                                                        color = cached.color,
                                                        style = Stroke(
                                                            width = compensatedStrokePx,
                                                            cap = StrokeCap.Round,
                                                            join = StrokeJoin.Round,
                                                            pathEffect = PathEffect.dashPathEffect(
                                                                intervals = floatArrayOf(
                                                                    cached.totalLength,
                                                                    cached.totalLength,
                                                                ),
                                                                phase = cached.totalLength * (1f - revealProgress),
                                                            ),
                                                        ),
                                                    )
                                                } else {
                                                    drawPath(
                                                        path = cached.path,
                                                        color = cached.color,
                                                        style = solidStroke,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Feature markers fade & spring-pop smoothly on tab entry AND after pan/zoom refinement
                                    val entryMarkerAlpha = ((entryProgress - 0.65f) / 0.35f).coerceIn(0f, 1f)
                                    val popProgress = if (!latestEntryCompleted.value) {
                                        1f
                                    } else if (lastPoppedBatchRevision != latestBatchRevision.value) {
                                        0f
                                    } else {
                                        featurePointsPopProgress.value.coerceIn(0f, 1.15f)
                                    }
                                    val markerAlpha = (entryMarkerAlpha * popProgress.coerceIn(0f, 1f)).coerceIn(0f, 1f)
                                    val radiusScale = 0.35f + 0.65f * popProgress
                                    val features = featuresState.value
                                    val selectedFeature = selectedFeatureState.value
                                    if (markerAlpha > 0f) {
                                        for (fp in features) {
                                            val sx = toScreenX(fp.x)
                                            val sy = toScreenY(fp.y)
                                            if (sx !in -16f..(w + 16f) || sy !in -16f..(h + 16f)) {
                                                continue
                                            }
                                            val isSelected = selectedFeature == fp
                                            val ringColor = when (fp.kind) {
                                                FeaturePointKind.INTERSECTION -> colors.error
                                                FeaturePointKind.ROOT ->
                                                    curvePalette[fp.curveIndex % curvePalette.size]
                                                FeaturePointKind.LOCAL_MIN,
                                                FeaturePointKind.LOCAL_MAX -> colors.tertiary
                                            }
                                            val outerR = (if (isSelected) 8.dp.toPx() else 5.dp.toPx()) * radiusScale
                                            val innerR = (if (isSelected) 4.dp.toPx() else 2.4.dp.toPx()) * radiusScale
                                            drawCircle(
                                                color = ringColor.copy(alpha = ringColor.alpha * markerAlpha),
                                                radius = outerR,
                                                center = Offset(sx, sy),
                                            )
                                            drawCircle(
                                                color = markerFill.copy(alpha = markerAlpha),
                                                radius = innerR,
                                                center = Offset(sx, sy),
                                            )
                                        }
                                    }
                                }
                            },
                    )

                    // Viewport bounds subtle badge (top-left)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = PillShape,
                        color = colors.surfaceContainerHigh.copy(alpha = 0.85f),
                    ) {
                        val rangeText = String.format(
                            Locale.US,
                            "x:[%.1f, %.1f]  y:[%.1f, %.1f]",
                            state.viewport.xMin,
                            state.viewport.xMax,
                            state.viewport.yMin,
                            state.viewport.yMax,
                        )
                        Text(
                            text = rangeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    // Selected snap-to-point coordinate readout pill (bottom-center of canvas)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.selectedFeature != null,
                        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.90f),
                        exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.90f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp),
                    ) {
                        val selected = state.selectedFeature
                        if (selected != null) {
                            Surface(
                                shape = PillShape,
                                color = colors.primaryContainer,
                                tonalElevation = 2.dp,
                            ) {
                                AnimatedContent(
                                    targetState = selected,
                                    transitionSpec = { expressiveContentTransform() },
                                    label = "graph_selected_point_anim",
                                ) { pt ->
                                    val kindLabel = when (pt.kind) {
                                        FeaturePointKind.ROOT ->
                                            stringResource(R.string.graph_point_root)
                                        FeaturePointKind.LOCAL_MIN ->
                                            stringResource(R.string.graph_point_min)
                                        FeaturePointKind.LOCAL_MAX ->
                                            stringResource(R.string.graph_point_max)
                                        FeaturePointKind.INTERSECTION -> stringResource(
                                            R.string.graph_point_intersection,
                                        )
                                    }
                                    val coords = String.format(Locale.US, "(%.4f, %.4f)", pt.x, pt.y)
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = 14.dp,
                                            vertical = 6.dp,
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = kindLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = colors.onPrimaryContainer,
                                        )
                                        SelectionContainer {
                                            Text(
                                                text = coords,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.onPrimaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Half: Either focused Function Editor + Compact Math Keypad OR scrollable Function List
                AnimatedContent(
                    targetState = editingFunctionIndex,
                    transitionSpec = {
                        if (initialState == null && targetState != null) {
                            // Synchronized upward glide with the graph height spring (no scale pivot jump at settle)
                            val expandSpring = spring<androidx.compose.ui.unit.IntOffset>(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 360f,
                            )
                            (slideInVertically(
                                animationSpec = expandSpring,
                                initialOffsetY = { fullHeight -> (fullHeight * 0.14f).toInt() },
                            ) + fadeIn(
                                animationSpec = tween(
                                    durationMillis = 180,
                                    easing = FastOutSlowInEasing,
                                ),
                            )).togetherWith(
                                fadeOut(animationSpec = tween(durationMillis = 100)),
                            ).using(
                                SizeTransform(clip = true) { _, _ -> snap() },
                            )
                        } else {
                            // Keep the smooth retraction animation unchanged
                            expressiveContentTransform()
                        }
                    },
                    label = "graph_bottom_panel_mode",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) { activeEditIdx ->
                    if (activeEditIdx != null && activeEditIdx < state.functions.size) {
                        val expr = state.functions[activeEditIdx]
                        val swatch = curvePalette[activeEditIdx % curvePalette.size]
                        val fnTag = stringResource(R.string.graph_fn_prefix, activeEditIdx + 1)
                        val curveError = state.batch?.curves?.getOrNull(activeEditIdx)?.error

                        // Anchor editor at exact final target height from frame 1 so keys never reflow or snap
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .requiredHeight(editPanelHeight)
                                    .padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                            // Highlighted active function card in focus directly beneath the graph
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colors.surfaceContainerLow)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (curveError != null) {
                                            colors.error
                                        } else {
                                            colors.primary
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                                Text(
                                    text = "$fnTag =",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = swatch,
                                )
                                CursorEditableMathText(
                                    text = expr,
                                    cursorPosition = editingCursor,
                                    onCursorChange = { editingCursor = it },
                                    focused = true,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = colors.onSurface,
                                    placeholder = "…",
                                    placeholderColor = colors.onSurfaceVariant.copy(alpha = 0.5f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                GraphDonePill(
                                    label = stringResource(R.string.graph_done_editing),
                                    onClick = { editingFunctionIndex = null },
                                )
                            }

                            // Same compact math keypad used in calculus composers, with full f(x) catalog support
                            IntegralCompactKeypad(
                                variable = "x",
                                useCommaDecimal = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL,
                                onToken = { token ->
                                    val (clean, _) = unpackCursorTemplate(token)
                                    val cur = state.functions[activeEditIdx]
                                    val (updated, newCursor) = insertAtCursor(cur, editingCursor, clean)
                                    val next = state.functions.toMutableList()
                                    next[activeEditIdx] = updated
                                    editingCursor = newCursor
                                    onFunctionsChanged(next)
                                },
                                onBackspace = {
                                    val cur = state.functions[activeEditIdx]
                                    if (cur.isNotEmpty() && editingCursor > 0) {
                                        val (updated, newCursor) = deleteAtCursor(cur, editingCursor)
                                        val next = state.functions.toMutableList()
                                        next[activeEditIdx] = updated
                                        editingCursor = newCursor
                                        onFunctionsChanged(next)
                                    }
                                },
                                onClear = {
                                    val next = state.functions.toMutableList()
                                    next[activeEditIdx] = ""
                                    editingCursor = 0
                                    onFunctionsChanged(next)
                                },
                                onOpenCatalog = { showCatalogSheet = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )
                            }
                        }
                    } else {
                        // Collapsible & scrollable function list sheet (BOTTOM: shows up to 2 functions + Add)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = functionsExpanded,
                            enter = fadeIn(tween(150)) + expandVertically(
                                expandFrom = Alignment.Bottom,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ),
                            exit = fadeOut(tween(110)) + shrinkVertically(
                                shrinkTowards = Alignment.Bottom,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                var deletingIndex by remember { mutableStateOf<Int?>(null) }
                                val listAnimScope = rememberCoroutineScope()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .verticalScroll(rememberScrollState())
                                        .animateContentSize(
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 420f,
                                            ),
                                        )
                                        .padding(bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    val totalRows = if (state.functions.size < 4) {
                                        state.functions.size + 1
                                    } else {
                                        state.functions.size
                                    }
                                    state.functions.forEachIndexed { idx, expr ->
                                        val swatch = curvePalette[idx % curvePalette.size]
                                        val cardShape = ExpressiveShapeDefaults.byIndex(
                                            index = idx,
                                            size = totalRows,
                                            outerCorner = 18.dp,
                                            innerCorner = 6.dp,
                                        )
                                        val curveError = state.batch?.curves?.getOrNull(idx)?.error
                                        val fnTag = stringResource(R.string.graph_fn_prefix, idx + 1)
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = deletingIndex != idx,
                                            exit = fadeOut(tween(120)) + shrinkVertically(
                                                shrinkTowards = Alignment.Top,
                                                animationSpec = tween(140, easing = FastOutSlowInEasing),
                                            ),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(cardShape)
                                                    .background(colors.surfaceContainerLow)
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (curveError != null) {
                                                            colors.error.copy(alpha = 0.55f)
                                                        } else {
                                                            colors.outlineVariant.copy(alpha = 0.25f)
                                                        },
                                                        shape = cardShape,
                                                    )
                                                    .clickable {
                                                        if (prefs.hapticsEnabled) {
                                                            haptic.performHapticFeedback(
                                                                HapticFeedbackType.TextHandleMove,
                                                            )
                                                        }
                                                        editingFunctionIndex = idx
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(swatch),
                                                )
                                                Text(
                                                    text = fnTag,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    color = swatch,
                                                )
                                                Text(
                                                    text = expr.ifEmpty { "…" },
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = if (expr.isEmpty()) {
                                                        colors.onSurfaceVariant.copy(alpha = 0.5f)
                                                    } else {
                                                        colors.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (state.functions.size > 1) {
                                                    val removeDesc = stringResource(
                                                        R.string.cd_delete_item,
                                                        fnTag,
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.surfaceContainerHigh)
                                                            .semantics {
                                                                role = Role.Button
                                                                contentDescription = removeDesc
                                                            }
                                                            .clickable(enabled = deletingIndex == null) {
                                                                if (prefs.hapticsEnabled) {
                                                                    haptic.performHapticFeedback(
                                                                        HapticFeedbackType.TextHandleMove,
                                                                    )
                                                                }
                                                                deletingIndex = idx
                                                                listAnimScope.launch {
                                                                    delay(145L)
                                                                    val next = state.functions.toMutableList()
                                                                    if (idx in next.indices) {
                                                                        next.removeAt(idx)
                                                                        onFunctionsChanged(next)
                                                                    }
                                                                    deletingIndex = null
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = "×",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = colors.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Add function button row (appends and opens inline math keypad editor)
                                    if (state.functions.size < 4) {
                                        val addShape = ExpressiveShapeDefaults.byIndex(
                                            index = state.functions.size,
                                            size = totalRows,
                                            outerCorner = 18.dp,
                                            innerCorner = 6.dp,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(addShape)
                                                .background(colors.surfaceContainer)
                                                .clickable {
                                                    val newIdx = state.functions.size
                                                    onFunctionsChanged(state.functions + "cos(x)")
                                                    editingFunctionIndex = newIdx
                                                }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.graph_add_function),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                color = colors.primary,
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
    }

    if (showCatalogSheet) {
        val activeEditIdx = editingFunctionIndex
        MoreSymbolsBottomSheet(
            onInsertSymbol = { token ->
                if (activeEditIdx != null && activeEditIdx < state.functions.size) {
                    val (clean, _) = unpackCursorTemplate(token)
                    val cur = state.functions[activeEditIdx]
                    val (updated, newCursor) = insertAtCursor(cur, editingCursor, clean)
                    val next = state.functions.toMutableList()
                    next[activeEditIdx] = updated
                    editingCursor = newCursor
                    onFunctionsChanged(next)
                }
                showCatalogSheet = false
            },
            onDismiss = { showCatalogSheet = false },
        )
    }
}

@Composable
private fun GraphDonePill(
    label: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = Modifier
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(colors.primary)
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                if (prefs.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onPrimary,
        )
    }
}

@Composable
private fun GraphControlChip(
    label: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.onSurface,
        )
    }
}

/** Computes a clean 1-2-5 grid step without relying on kotlin.math / java.lang.Math. */
private fun niceGridStep(roughStep: Double): Double {
    if (roughStep <= 0.0 || !roughStep.isFinite()) return 1.0
    var mag = 1.0
    if (roughStep >= 1.0) {
        while (mag * 10.0 <= roughStep) {
            mag *= 10.0
        }
    } else {
        while (mag > roughStep && mag > 1e-9) {
            mag /= 10.0
        }
    }
    val norm = roughStep / mag
    return when {
        norm < 1.5 -> mag
        norm < 3.5 -> 2.0 * mag
        norm < 7.5 -> 5.0 * mag
        else -> 10.0 * mag
    }
}
