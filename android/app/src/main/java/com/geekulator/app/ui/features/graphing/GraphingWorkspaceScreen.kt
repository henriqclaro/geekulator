package com.geekulator.app.ui.features.graphing

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.FeaturePointKind
import com.geekulator.app.domain.model.PlotCurveKind
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.PlotPoint
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ui.components.CursorEditableMathText
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.IntegralCompactKeypad
import com.geekulator.app.ui.components.MoreSymbolsBottomSheet
import com.geekulator.app.ui.components.WorkspaceSettingsButton
import com.geekulator.app.ui.components.computeMissingClosingParens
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
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private class CachedCurveStroke(
    val curveIndex: Int,
    val path: Path,
    val totalLength: Float,
    val color: Color,
    val isRevealExtension: Boolean,
    val entryContours: List<Pair<Path, Float>> = emptyList(),
    val isDerivative: Boolean = false,
    val inequalityFillPath: Path? = null,
    val isStrictInequality: Boolean = false,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GraphingWorkspaceScreen(
    state: GraphingUiState,
    onViewportChanged: (Viewport2D, Long) -> Unit,
    onFunctionsChanged: (List<String>) -> Unit,
    onResetViewport: () -> Unit,
    onSelectFeature: (PlotFeaturePoint?) -> Unit,
    onToggleDerivativeOverlay: (Int) -> Unit = {},
    onPlotParameterChanged: (String, Double, Boolean) -> Unit = { _, _, _ -> },
    onTogglePlotArea: (Int) -> Unit = {},
    onUpdatePlotAreaBounds: (Double, Double) -> Unit = { _, _ -> },
    onTogglePlotDomainEditor: (Int) -> Unit = {},
    onUpdatePlotDomain: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onSetPlotCurveColor: (Int, Int) -> Unit = { _, _ -> },
    onSetPlotCurveLineStyle: (Int, Int) -> Unit = { _, _ -> },
    onShiftPlotRowMetadataAfterRemoval: (Int) -> Unit = {},
    onSelectAngleUnit: (AngleUnit) -> Unit = {},
    onEvaluateFunctionTable: (String, Double, Double, Int, (com.geekulator.app.domain.model.FunctionTableResult) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onSendGraphValueToInput: (String) -> Unit = {},
    angleUnit: AngleUnit = AngleUnit.RAD,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swatchPalette = rememberGraphSwatchPalette()

    var functionsExpanded by rememberSaveable { mutableStateOf(true) }
    var editingFunctionIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingCursor by rememberSaveable { mutableStateOf(0) }
    var showCatalogSheet by rememberSaveable { mutableStateOf(false) }
    var showViewportSheet by rememberSaveable { mutableStateOf(false) }
    var stylingCurveIndex by remember { mutableStateOf<Int?>(null) }
    var tableFunctionIndex by remember { mutableStateOf<Int?>(null) }
    var gridMode by rememberSaveable { mutableStateOf(GraphGridMode.CARTESIAN) }
    var hiddenCurves by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var deletingCurveIndex by remember { mutableStateOf<Int?>(null) }
    var pendingRemovedCurveIndex by remember { mutableStateOf<Int?>(null) }
    var pendingRemovedFromRevision by remember { mutableStateOf<Long?>(null) }
    val curveColorOverrides = state.curveColorOverrides
    val curveLineStyles = remember(state.curveLineStyleOrdinals) {
        state.curveLineStyleOrdinals.mapValues { (_, ord) ->
            CurveLineStyle.entries.getOrElse(ord) { CurveLineStyle.SOLID }
        }
    }
    var playingParam by remember { mutableStateOf<String?>(null) }

    // Smooth Play/Pause oscillation for interactive parameter sliders
    val latestParamValues by rememberUpdatedState(state.parameterValues)
    LaunchedEffect(playingParam, state.detectedParameters) {
        val activeName = playingParam
        if (activeName == null || activeName !in state.detectedParameters) {
            if (activeName != null) playingParam = null
            return@LaunchedEffect
        }
        var current = (latestParamValues[activeName] ?: 1.0).coerceIn(-5.0, 5.0)
        var dir = 1.0
        while (true) {
            kotlinx.coroutines.delay(45L)
            current += dir * 0.12
            if (current >= 5.0) {
                current = 5.0
                dir = -1.0
            } else if (current <= -5.0) {
                current = -5.0
                dir = 1.0
            }
            onPlotParameterChanged(activeName, current, true)
        }
    }

    // Clear post-delete suppression ONLY after the new Rust plot batch without the removed curve arrives
    LaunchedEffect(state.batchRevision) {
        val fromRev = pendingRemovedFromRevision
        if (fromRev != null && state.batchRevision != fromRev) {
            pendingRemovedCurveIndex = null
            pendingRemovedFromRevision = null
        }
    }
    var traceSample by remember { mutableStateOf<GraphTraceSample?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    fun resolveColorIndex(idx: Int): Int =
        (curveColorOverrides[idx] ?: idx).coerceIn(0, swatchPalette.lastIndex)

    fun resolveCurveColor(idx: Int): Color = swatchPalette[resolveColorIndex(idx)]

    fun resolveLineStyle(idx: Int): CurveLineStyle =
        curveLineStyles[idx] ?: CurveLineStyle.SOLID

    // Smooth per-curve opacity transitions when toggling visibility or deleting a function (max 4 curves)
    val curveAlpha0 by animateFloatAsState(
        targetValue = if (0 in hiddenCurves || deletingCurveIndex == 0) 0f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "curve_alpha_0",
    )
    val curveAlpha1 by animateFloatAsState(
        targetValue = if (1 in hiddenCurves || deletingCurveIndex == 1) 0f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "curve_alpha_1",
    )
    val curveAlpha2 by animateFloatAsState(
        targetValue = if (2 in hiddenCurves || deletingCurveIndex == 2) 0f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "curve_alpha_2",
    )
    val curveAlpha3 by animateFloatAsState(
        targetValue = if (3 in hiddenCurves || deletingCurveIndex == 3) 0f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "curve_alpha_3",
    )
    val curveAlpha4 by animateFloatAsState(
        targetValue = if (4 in hiddenCurves || deletingCurveIndex == 4) 0f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "curve_alpha_4",
    )
    val curveAlphas = listOf(
        if (pendingRemovedCurveIndex == 0) 0f else curveAlpha0,
        if (pendingRemovedCurveIndex == 1) 0f else curveAlpha1,
        if (pendingRemovedCurveIndex == 2) 0f else curveAlpha2,
        if (pendingRemovedCurveIndex == 3) 0f else curveAlpha3,
        if (pendingRemovedCurveIndex == 4) 0f else curveAlpha4,
    )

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
    val latestBatch by rememberUpdatedState(state.batch)
    val latestHiddenCurves by rememberUpdatedState(hiddenCurves)
    val latestTraceSample by rememberUpdatedState(traceSample)
    val latestHapticsEnabled by rememberUpdatedState(prefs.hapticsEnabled)

    // Unified smooth viewport animation (used by Reset, Double-Tap Zoom, and Viewport Presets)
    // Cancelled immediately on user pan/pinch/trace; snaps to exact targetVp on completion to prevent drift
    val resetScope = rememberCoroutineScope()
    var resetAnimJob by remember { mutableStateOf<Job?>(null) }

    val animateViewportTo: (Viewport2D, (() -> Unit)?) -> Unit = { targetVp, onFinished ->
        resetAnimJob?.cancel()
        val startVp = latestViewport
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
                latestOnViewportChanged(curVp, 55L)
            }
            if (isActive) {
                if (onFinished != null) {
                    onFinished()
                } else {
                    latestOnViewportChanged(targetVp, 0L)
                }
            }
        }
    }

    val triggerAnimatedReset: () -> Unit = {
        gridMode = GraphGridMode.CARTESIAN
        traceSample = null
        animateViewportTo(Viewport2D(), onResetViewport)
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
            val functionsSectionHeight = 244.dp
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
                                if (latestTraceSample != null) return@detectTransformGestures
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
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    resetAnimJob?.cancel()
                                    latestOnSelectFeature(null)
                                    val sample = sampleTraceOnBatch(
                                        batch = latestBatch,
                                        hiddenCurves = latestHiddenCurves,
                                        features = latestAllFeatures,
                                        viewport = latestViewport,
                                        canvasSize = latestCanvasSize,
                                        touchOffset = startOffset,
                                    )
                                    traceSample = sample
                                    if (sample != null && latestHapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val prevSnapped = latestTraceSample?.snappedFeature
                                    val next = sampleTraceOnBatch(
                                        batch = latestBatch,
                                        hiddenCurves = latestHiddenCurves,
                                        features = latestAllFeatures,
                                        viewport = latestViewport,
                                        canvasSize = latestCanvasSize,
                                        touchOffset = change.position,
                                    )
                                    traceSample = next
                                    if (next?.snappedFeature != null &&
                                        next.snappedFeature != prevSnapped &&
                                        latestHapticsEnabled
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = { traceSample = null },
                                onDragCancel = { traceSample = null },
                            )
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { tapOffset ->
                                    val size = latestCanvasSize
                                    if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                                    val vp = latestViewport
                                    val xSpan = vp.xMax - vp.xMin
                                    val ySpan = vp.yMax - vp.yMin
                                    if (xSpan <= 0.0 || ySpan <= 0.0) return@detectTapGestures

                                    val nx = (tapOffset.x.toDouble() / size.width.toDouble()).coerceIn(0.0, 1.0)
                                    val ny = (tapOffset.y.toDouble() / size.height.toDouble()).coerceIn(0.0, 1.0)
                                    val worldX = vp.xMin + nx * xSpan
                                    val worldY = vp.yMax - ny * ySpan

                                    val newXSpan = (xSpan * 0.5).coerceIn(1e-4, 1e6)
                                    val newYSpan = (ySpan * 0.5).coerceIn(1e-4, 1e6)
                                    val nextXMin = worldX - nx * newXSpan
                                    val nextYMax = worldY + ny * newYSpan

                                    if (latestHapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    traceSample = null
                                    animateViewportTo(
                                        vp.copy(
                                            xMin = nextXMin,
                                            xMax = nextXMin + newXSpan,
                                            yMin = nextYMax - newYSpan,
                                            yMax = nextYMax,
                                        ),
                                        null,
                                    )
                                },
                                onTap = { tapOffset ->
                                    traceSample = null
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
                                        if (fp.curveIndex in latestHiddenCurves) continue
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
                                },
                            )
                        },
                ) {
                    val gridColor = colors.outlineVariant.copy(alpha = 0.35f)
                    val axisColor = colors.onSurfaceVariant.copy(alpha = 0.65f)
                    val tickTextColorArgb = colors.onSurfaceVariant.copy(alpha = 0.72f).toArgb()
                    val tickPaint = remember(tickTextColorArgb, density) {
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tickTextColorArgb
                            textSize = with(density) { 10.sp.toPx() }
                            fontFeatureSettings = "tnum"
                        }
                    }
                    val markerFill = colors.surfaceContainerLowest
                    val batch = state.batch
                    val sampledVp = state.sampledViewport
                    val prevCoveredXRange = state.previousCoveredXRange
                    val viewportState = rememberUpdatedState(state.viewport)
                    val featuresState = rememberUpdatedState(allFeatures)
                    val selectedFeatureState = rememberUpdatedState(state.selectedFeature)
                    val gridModeState = rememberUpdatedState(gridMode)
                    val curveAlphasState = rememberUpdatedState(curveAlphas)
                    val curveLineStylesState = rememberUpdatedState(curveLineStyles)
                    val curveColorOverridesState = rememberUpdatedState(curveColorOverrides)
                    val traceSampleState = rememberUpdatedState(traceSample)
                    val plottedPointsState = rememberUpdatedState(state.plottedPoints)
                    val numberFormatStyleState = rememberUpdatedState(prefs.numberFormatStyle)
                    val areaRowIndexState = rememberUpdatedState(state.areaRowIndex)
                    val areaLowerState = rememberUpdatedState(state.areaLower)
                    val areaUpperState = rememberUpdatedState(state.areaUpper)
                    val curveRowMappingState = rememberUpdatedState(state.curveRowMapping)
                    val liveBatchState = rememberUpdatedState(batch)
                    val showDebugOverlayState = rememberUpdatedState(prefs.showGraphDebugOverlay)

                    val canvasA11ySummary = stringResource(
                        R.string.a11y_graph_canvas_summary,
                        state.functions.indices.count { it !in hiddenCurves && it !in state.plottedPoints },
                        state.plottedPoints.keys.count { it !in hiddenCurves },
                    )
                    // Cache Paths + PathMeasure ONLY when batch / sampledViewport / size changes (never on pan/zoom frames)
                    val needEntryPaths = !entryAnimationCompleted
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics {
                                contentDescription = canvasA11ySummary
                            }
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
                                        curveIndex: Int,
                                        pts: List<PlotPoint>,
                                        color: Color,
                                        reverseOrder: Boolean,
                                        isRevealExtension: Boolean,
                                        isDerivative: Boolean = false,
                                        inequality: com.geekulator.app.domain.model.PlotInequalityKind =
                                            com.geekulator.app.domain.model.PlotInequalityKind.NONE,
                                    ): CachedCurveStroke? {
                                        if (pts.size < 2) return null
                                        val path = Path()
                                        val count = pts.size
                                        var firstX = 0f
                                        var lastX = 0f
                                        for (i in 0 until count) {
                                            val pt = if (reverseOrder) pts[count - 1 - i] else pts[i]
                                            val sx = refScreenX(pt.x)
                                            val sy = refScreenY(pt.y).coerceIn(yClipLo, yClipHi)
                                            if (i == 0) {
                                                firstX = sx
                                                path.moveTo(sx, sy)
                                            } else {
                                                path.lineTo(sx, sy)
                                            }
                                            lastX = sx
                                        }
                                        val fillPath = if (!isDerivative &&
                                            inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
                                        ) {
                                            val boundY = when (inequality) {
                                                com.geekulator.app.domain.model.PlotInequalityKind.LESS,
                                                com.geekulator.app.domain.model.PlotInequalityKind.LESS_EQUAL,
                                                -> h * 4f
                                                com.geekulator.app.domain.model.PlotInequalityKind.GREATER,
                                                com.geekulator.app.domain.model.PlotInequalityKind.GREATER_EQUAL,
                                                -> -h * 4f
                                                else -> null
                                            }
                                            if (boundY != null) {
                                                Path().apply {
                                                    addPath(path)
                                                    lineTo(lastX, boundY)
                                                    lineTo(firstX, boundY)
                                                    close()
                                                }
                                            } else {
                                                null
                                            }
                                        } else {
                                            null
                                        }
                                        val isStrictIneq =
                                            inequality == com.geekulator.app.domain.model.PlotInequalityKind.LESS ||
                                                inequality == com.geekulator.app.domain.model.PlotInequalityKind.GREATER
                                        val length = if (isRevealExtension) {
                                            measure.setPath(path, false)
                                            measure.length
                                        } else {
                                            0f
                                        }
                                        val entryContours = if (needEntryPaths && !isRevealExtension && !isDerivative) {
                                            buildVisibleClippedContours(pts)
                                        } else {
                                            emptyList()
                                        }
                                        return CachedCurveStroke(
                                            curveIndex = curveIndex,
                                            path = path,
                                            totalLength = length,
                                            color = color,
                                            isRevealExtension = isRevealExtension,
                                            entryContours = entryContours,
                                            isDerivative = isDerivative,
                                            inequalityFillPath = fillPath,
                                            isStrictInequality = isStrictIneq,
                                        )
                                    }

                                    buildList {
                                        // Derivative overlays drawn underneath primary curves
                                        val derivBatch = state.derivativeBatch
                                        if (derivBatch != null) {
                                            derivBatch.curves.forEachIndexed { dIdx, dCurve ->
                                                val parentIdx = state.derivativeCurveMapping.getOrNull(dIdx)
                                                    ?: return@forEachIndexed
                                                val parentColor = resolveCurveColor(parentIdx)
                                                for (seg in dCurve.segments) {
                                                    if (seg.points.size < 2) continue
                                                    buildStroke(
                                                        curveIndex = parentIdx,
                                                        pts = seg.points,
                                                        color = parentColor,
                                                        reverseOrder = false,
                                                        isRevealExtension = false,
                                                        isDerivative = true,
                                                    )?.let(::add)
                                                }
                                            }
                                        }

                                        batch.curves.forEachIndexed { cIdx, curve ->
                                            val idx = state.curveRowMapping.getOrElse(cIdx) { cIdx }
                                            val curveColor = resolveCurveColor(idx)
                                            for (seg in curve.segments) {
                                                if (seg.points.size < 2) continue
                                                if (prevCoveredXRange == null) {
                                                    buildStroke(
                                                        curveIndex = idx,
                                                        pts = seg.points,
                                                        color = curveColor,
                                                        reverseOrder = false,
                                                        isRevealExtension = false,
                                                        inequality = curve.inequality,
                                                    )?.let(::add)
                                                } else {
                                                    val splitRuns = splitSegmentByCoverage(
                                                        points = seg.points,
                                                        coveredRange = prevCoveredXRange,
                                                    )
                                                    for ((runPts, zone) in splitRuns) {
                                                        if (zone == RevealZone.STATIC) {
                                                            buildStroke(
                                                                curveIndex = idx,
                                                                pts = runPts,
                                                                color = curveColor,
                                                                reverseOrder = false,
                                                                isRevealExtension = false,
                                                                inequality = curve.inequality,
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
                                                                    curveIndex = idx,
                                                                    pts = subPts,
                                                                    color = curveColor,
                                                                    reverseOrder = isVisibleReveal && zone == RevealZone.LEFT,
                                                                    isRevealExtension = isVisibleReveal,
                                                                    inequality = curve.inequality,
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

                                    val activeGridMode = gridModeState.value
                                    val usePiGrid = activeGridMode == GraphGridMode.TRIG_PI
                                    val xStep = if (usePiGrid) nicePiGridStep(xSpan / 6.0) else niceGridStep(xSpan / 6.0)
                                    val yStep = niceGridStep(ySpan / 6.0)
                                    val gridStrokePx = 1.dp.toPx()
                                    val axisStrokePx = 1.6.dp.toPx()
                                    val zeroX = toScreenX(0.0)
                                    val zeroY = toScreenY(0.0)
                                    val tickOffsetPx = 4.dp.toPx()
                                    val labelPadX = 14.dp.toPx()
                                    val topPillAvoidX = 244.dp.toPx()
                                    val topPillAvoidY = 44.dp.toPx()
                                    val xLabelY = (zeroY + tickPaint.textSize + tickOffsetPx)
                                        .coerceIn(topPillAvoidY + tickPaint.textSize, h - 8.dp.toPx())
                                    val yLabelAnchorX = (zeroX + tickOffsetPx)
                                        .coerceIn(8.dp.toPx(), w - 38.dp.toPx())

                                    if (activeGridMode == GraphGridMode.POLAR) {
                                        val rStep = niceGridStep(minOf(xSpan, ySpan) / 6.0)
                                        val maxR = kotlin.math.hypot(
                                            maxOf(abs(vp.xMin), abs(vp.xMax)),
                                            maxOf(abs(vp.yMin), abs(vp.yMax)),
                                        )
                                        val pxPerUnitX = (w / xSpan).toFloat()
                                        val pxPerUnitY = (h / ySpan).toFloat()
                                        var r = rStep
                                        var ringGuard = 0
                                        while (r <= maxR + rStep && ringGuard < 28) {
                                            val rx = (r * pxPerUnitX).toFloat()
                                            val ry = (r * pxPerUnitY).toFloat()
                                            drawOval(
                                                color = gridColor,
                                                topLeft = Offset(zeroX - rx, zeroY - ry),
                                                size = androidx.compose.ui.geometry.Size(rx * 2f, ry * 2f),
                                                style = Stroke(width = gridStrokePx),
                                            )
                                            val sx = zeroX + rx
                                            if (sx in labelPadX..(w - labelPadX) && zeroY in (topPillAvoidY + 8.dp.toPx())..(h - 10.dp.toPx())) {
                                                val label = formatAxisTick(r, rStep)
                                                val tw = tickPaint.measureText(label)
                                                val drawX = (sx - tw * 0.5f).coerceIn(4.dp.toPx(), w - tw - 4.dp.toPx())
                                                val overlapsTopPill = drawX < topPillAvoidX && xLabelY - tickPaint.textSize < topPillAvoidY
                                                if (!overlapsTopPill) {
                                                    drawContext.canvas.nativeCanvas.drawText(
                                                        label,
                                                        drawX,
                                                        xLabelY,
                                                        tickPaint,
                                                    )
                                                }
                                            }
                                            r += rStep
                                            ringGuard++
                                        }
                                        val rayR = maxR * 1.15
                                        for (k in 0 until 12) {
                                            if (k % 3 == 0) continue
                                            val ang = k * kotlin.math.PI / 6.0
                                            val ex = toScreenX(rayR * kotlin.math.cos(ang))
                                            val ey = toScreenY(rayR * kotlin.math.sin(ang))
                                            drawLine(
                                                color = gridColor.copy(alpha = 0.72f),
                                                start = Offset(zeroX, zeroY),
                                                end = Offset(ex, ey),
                                                strokeWidth = gridStrokePx,
                                            )
                                        }
                                    } else {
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
                                                if (abs(gx) > xStep * 1e-3 && sx in labelPadX..(w - labelPadX)) {
                                                    val label = if (usePiGrid) formatPiTick(gx) else formatAxisTick(gx, xStep)
                                                    val tw = tickPaint.measureText(label)
                                                    val drawX = (sx - tw * 0.5f).coerceIn(4.dp.toPx(), w - tw - 4.dp.toPx())
                                                    val overlapsTopPill = drawX < topPillAvoidX && xLabelY - tickPaint.textSize < topPillAvoidY
                                                    if (!overlapsTopPill) {
                                                        drawContext.canvas.nativeCanvas.drawText(
                                                            label,
                                                            drawX,
                                                            xLabelY,
                                                            tickPaint,
                                                        )
                                                    }
                                                }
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
                                                if (abs(gy) > yStep * 1e-3 && sy in (topPillAvoidY + 4.dp.toPx())..(h - 14.dp.toPx())) {
                                                    val label = formatAxisTick(gy, yStep)
                                                    val drawY = sy + tickPaint.textSize * 0.35f
                                                    val overlapsTopPill = yLabelAnchorX < topPillAvoidX && drawY - tickPaint.textSize < topPillAvoidY
                                                    if (!overlapsTopPill) {
                                                        drawContext.canvas.nativeCanvas.drawText(
                                                            label,
                                                            yLabelAnchorX,
                                                            drawY,
                                                            tickPaint,
                                                        )
                                                    }
                                                }
                                            }
                                            gy += yStep
                                            guard++
                                        }
                                    }

                                    if (zeroX in 0f..w) {
                                        drawLine(
                                            color = axisColor,
                                            start = Offset(zeroX, 0f),
                                            end = Offset(zeroX, h),
                                            strokeWidth = axisStrokePx,
                                        )
                                    }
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
                                    val liveAlphas = curveAlphasState.value
                                    val liveLineStyles = curveLineStylesState.value
                                    val liveColorOverrides = curveColorOverridesState.value
                                    if (cachedStrokes.isNotEmpty() && refVp != null && baseXSpan > 0.0 && refYSpan > 0.0) {
                                        val scaleX = (baseXSpan / xSpan).toFloat()
                                        val scaleY = (refYSpan / ySpan).toFloat()
                                        val translateX = (((baseXMin - vp.xMin) / xSpan) * w).toFloat()
                                        val translateY = (((vp.yMax - refVp.yMax) / ySpan) * h).toFloat()
                                        val avgScale = sqrt((scaleX * scaleY).coerceAtLeast(1e-4f))
                                        val compensatedStrokePx =
                                            (strokeWidthPx / avgScale).coerceIn(0.4f, strokeWidthPx * 4f)
                                        val dashOnPx = (9.dp.toPx() / avgScale).coerceAtLeast(1f)
                                        val dashOffPx = (6.dp.toPx() / avgScale).coerceAtLeast(1f)
                                        val dotOnPx = (1.6.dp.toPx() / avgScale).coerceAtLeast(0.6f)
                                        val dotOffPx = (6.5.dp.toPx() / avgScale).coerceAtLeast(1f)
                                        val solidStroke = Stroke(
                                            width = compensatedStrokePx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        )
                                        val dashedStroke = Stroke(
                                            width = compensatedStrokePx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                            pathEffect = PathEffect.dashPathEffect(
                                                floatArrayOf(dashOnPx, dashOffPx),
                                                0f,
                                            ),
                                        )
                                        val dottedStroke = Stroke(
                                            width = compensatedStrokePx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                            pathEffect = PathEffect.dashPathEffect(
                                                floatArrayOf(dotOnPx, dotOffPx),
                                                0f,
                                            ),
                                        )
                                        val derivativeStroke = Stroke(
                                            width = (compensatedStrokePx * 0.72f).coerceAtLeast(0.4f),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                            pathEffect = PathEffect.dashPathEffect(
                                                floatArrayOf(dashOnPx * 0.85f, dashOffPx * 0.85f),
                                                0f,
                                            ),
                                        )

                                        withTransform({
                                            translate(left = translateX, top = translateY)
                                            scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
                                        }) {
                                            for (cached in cachedStrokes) {
                                                val cAlpha = liveAlphas.getOrElse(cached.curveIndex) { 1f }
                                                if (cAlpha <= 0.01f) continue
                                                val liveColorIdx = (liveColorOverrides[cached.curveIndex]
                                                    ?: cached.curveIndex).coerceIn(0, swatchPalette.lastIndex)
                                                if (cached.isDerivative) {
                                                    drawPath(
                                                        path = cached.path,
                                                        color = swatchPalette[liveColorIdx].copy(alpha = cAlpha * 0.58f),
                                                        style = derivativeStroke,
                                                    )
                                                    continue
                                                }
                                                val liveColor = swatchPalette[liveColorIdx].copy(alpha = cAlpha)
                                                cached.inequalityFillPath?.let { fillPath ->
                                                    drawPath(
                                                        path = fillPath,
                                                        color = swatchPalette[liveColorIdx].copy(alpha = cAlpha * 0.16f),
                                                    )
                                                }
                                                val styledStroke = when {
                                                    cached.isStrictInequality -> dashedStroke
                                                    else -> when (liveLineStyles[cached.curveIndex] ?: CurveLineStyle.SOLID) {
                                                        CurveLineStyle.SOLID -> solidStroke
                                                        CurveLineStyle.DASHED -> dashedStroke
                                                        CurveLineStyle.DOTTED -> dottedStroke
                                                    }
                                                }
                                                if (entryProgress < 0.999f) {
                                                    for ((ePath, eLen) in cached.entryContours) {
                                                        if (eLen <= 0f) continue
                                                        drawPath(
                                                            path = ePath,
                                                            color = liveColor,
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
                                                        color = liveColor,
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
                                                        color = liveColor,
                                                        style = styledStroke,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Vertical x-inequality regions (e.g. x < 2, x >= -1) rendered in live viewport space
                                    val liveBatchForVertical = liveBatchState.value
                                    if (liveBatchForVertical != null) {
                                        val vDash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                                        liveBatchForVertical.curves.forEachIndexed { cIdx, curve ->
                                            val boundX = curve.verticalX ?: return@forEachIndexed
                                            if (!boundX.isFinite() || curve.error != null) return@forEachIndexed
                                            val rowIdx = curveRowMappingState.value.getOrElse(cIdx) { cIdx }
                                            val cAlpha = liveAlphas.getOrElse(rowIdx) { 1f }
                                            if (cAlpha <= 0.01f) return@forEachIndexed
                                            val colorIdx = (liveColorOverrides[rowIdx] ?: rowIdx)
                                                .coerceIn(0, swatchPalette.lastIndex)
                                            val vColor = swatchPalette[colorIdx]
                                            val sx = toScreenX(boundX)
                                            val fillLeft = when (curve.inequality) {
                                                com.geekulator.app.domain.model.PlotInequalityKind.X_LESS,
                                                com.geekulator.app.domain.model.PlotInequalityKind.X_LESS_EQUAL,
                                                -> true
                                                else -> false
                                            }
                                            val isStrictX =
                                                curve.inequality == com.geekulator.app.domain.model.PlotInequalityKind.X_LESS ||
                                                    curve.inequality == com.geekulator.app.domain.model.PlotInequalityKind.X_GREATER
                                            if (fillLeft) {
                                                val rightEdge = sx.coerceIn(0f, w)
                                                if (rightEdge > 0f) {
                                                    drawRect(
                                                        color = vColor.copy(alpha = cAlpha * 0.16f),
                                                        topLeft = Offset(0f, 0f),
                                                        size = androidx.compose.ui.geometry.Size(rightEdge, h),
                                                    )
                                                }
                                            } else {
                                                val leftEdge = sx.coerceIn(0f, w)
                                                if (leftEdge < w) {
                                                    drawRect(
                                                        color = vColor.copy(alpha = cAlpha * 0.16f),
                                                        topLeft = Offset(leftEdge, 0f),
                                                        size = androidx.compose.ui.geometry.Size(w - leftEdge, h),
                                                    )
                                                }
                                            }
                                            if (sx in -strokeWidthPx..(w + strokeWidthPx)) {
                                                drawLine(
                                                    color = vColor.copy(alpha = cAlpha),
                                                    start = Offset(sx, 0f),
                                                    end = Offset(sx, h),
                                                    strokeWidth = strokeWidthPx,
                                                    pathEffect = if (isStrictX) vDash else null,
                                                )
                                            }
                                        }
                                    }

                                    // Shaded definite integral area under curve on [a, b]
                                    val activeAreaRow = areaRowIndexState.value
                                    val liveBatch = liveBatchState.value
                                    if (activeAreaRow != null && liveBatch != null) {
                                        val cIdx = curveRowMappingState.value.indexOf(activeAreaRow)
                                        val targetCurve = liveBatch.curves.getOrNull(cIdx)
                                        val aLo = minOf(areaLowerState.value, areaUpperState.value)
                                        val aHi = maxOf(areaLowerState.value, areaUpperState.value)
                                        if (targetCurve != null && aHi > aLo) {
                                            val areaColorIdx = (liveColorOverrides[activeAreaRow]
                                                ?: activeAreaRow).coerceIn(0, swatchPalette.lastIndex)
                                            val areaColor = swatchPalette[areaColorIdx]
                                            val axisZeroY = toScreenY(0.0).coerceIn(0f, h)
                                            for (seg in targetCurve.segments) {
                                                val inRange = seg.points.filter { it.x in aLo..aHi }
                                                if (inRange.size >= 2) {
                                                    val areaPath = Path().apply {
                                                        val firstX = toScreenX(inRange.first().x)
                                                        moveTo(firstX, axisZeroY)
                                                        for (pt in inRange) {
                                                            lineTo(toScreenX(pt.x), toScreenY(pt.y).coerceIn(-h, h * 2f))
                                                        }
                                                        lineTo(toScreenX(inRange.last().x), axisZeroY)
                                                        close()
                                                    }
                                                    drawPath(
                                                        path = areaPath,
                                                        color = areaColor.copy(alpha = 0.24f),
                                                    )
                                                }
                                            }
                                            val boundDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                            val sxLo = toScreenX(aLo)
                                            val sxHi = toScreenX(aHi)
                                            if (sxLo in 0f..w) {
                                                drawLine(
                                                    color = areaColor.copy(alpha = 0.72f),
                                                    start = Offset(sxLo, 0f),
                                                    end = Offset(sxLo, h),
                                                    strokeWidth = 1.5.dp.toPx(),
                                                    pathEffect = boundDash,
                                                )
                                            }
                                            if (sxHi in 0f..w) {
                                                drawLine(
                                                    color = areaColor.copy(alpha = 0.72f),
                                                    start = Offset(sxHi, 0f),
                                                    end = Offset(sxHi, h),
                                                    strokeWidth = 1.5.dp.toPx(),
                                                    pathEffect = boundDash,
                                                )
                                            }
                                        }
                                    }

                                    // Optional Developer Debug Overlay: draw real sampled vertices + telemetry summary
                                    if (showDebugOverlayState.value && liveBatch != null) {
                                        val dotR = 2.dp.toPx()
                                        var totalVerts = 0
                                        var totalSegs = 0
                                        liveBatch.curves.forEachIndexed { cIdx, curve ->
                                            val rowIdx = curveRowMappingState.value.getOrElse(cIdx) { cIdx }
                                            val cAlpha = liveAlphas.getOrElse(rowIdx) { 1f }
                                            if (cAlpha <= 0.01f) return@forEachIndexed
                                            val colIdx = (liveColorOverrides[rowIdx] ?: rowIdx)
                                                .coerceIn(0, swatchPalette.lastIndex)
                                            val vCol = swatchPalette[colIdx].copy(alpha = 0.78f * cAlpha)
                                            totalVerts += curve.totalPoints
                                            totalSegs += curve.segments.size
                                            for (seg in curve.segments) {
                                                val step = (seg.points.size / 120).coerceAtLeast(1)
                                                var pIdx = 0
                                                while (pIdx < seg.points.size) {
                                                    val pt = seg.points[pIdx]
                                                    val sx = toScreenX(pt.x)
                                                    val sy = toScreenY(pt.y)
                                                    if (sx in 0f..w && sy in 0f..h) {
                                                        drawCircle(color = vCol, radius = dotR, center = Offset(sx, sy))
                                                    }
                                                    pIdx += step
                                                }
                                            }
                                        }
                                        val hud = String.format(
                                            java.util.Locale.US,
                                            "DBG pts:%d seg:%d x:[%.2f,%.2f]",
                                            totalVerts,
                                            totalSegs,
                                            vp.xMin,
                                            vp.xMax,
                                        )
                                        drawContext.canvas.nativeCanvas.drawText(
                                            hud,
                                            10.dp.toPx(),
                                            h - 10.dp.toPx(),
                                            tickPaint,
                                        )
                                    }

                                    // User-plotted points P_i = (x, y)
                                    val plottedPts = plottedPointsState.value
                                    val numStyle = numberFormatStyleState.value
                                    for ((rowIdx, pt) in plottedPts) {
                                        if (pt.error != null || !pt.x.isFinite() || !pt.y.isFinite()) continue
                                        val ptAlpha = liveAlphas.getOrElse(rowIdx) { 1f }
                                        if (ptAlpha <= 0.02f) continue
                                        val sx = toScreenX(pt.x)
                                        val sy = toScreenY(pt.y)
                                        if (sx !in -24f..(w + 24f) || sy !in -24f..(h + 24f)) continue
                                        val ptColorIdx = (liveColorOverrides[rowIdx]
                                            ?: rowIdx).coerceIn(0, swatchPalette.lastIndex)
                                        val ptColor = swatchPalette[ptColorIdx]
                                        val haloR = 7.5.dp.toPx()
                                        val dotR = 5.dp.toPx()
                                        drawCircle(
                                            color = markerFill.copy(alpha = 0.92f * ptAlpha),
                                            radius = haloR,
                                            center = Offset(sx, sy),
                                        )
                                        drawCircle(
                                            color = ptColor.copy(alpha = ptAlpha),
                                            radius = dotR,
                                            center = Offset(sx, sy),
                                        )
                                        val xLbl = com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
                                            .formatForDisplay(formatAxisTick(pt.x, xStep * 0.1), numStyle)
                                        val yLbl = com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
                                            .formatForDisplay(formatAxisTick(pt.y, yStep * 0.1), numStyle)
                                        val coordSep = if (numStyle == NumberFormatStyle.COMMA_DECIMAL) "; " else ", "
                                        val coordText = "($xLbl$coordSep$yLbl)"
                                        val tw = tickPaint.measureText(coordText)
                                        val lx = (sx + 10.dp.toPx()).coerceIn(6.dp.toPx(), w - tw - 6.dp.toPx())
                                        val ly = (sy - 8.dp.toPx()).coerceIn(tickPaint.textSize + 6.dp.toPx(), h - 8.dp.toPx())
                                        drawContext.canvas.nativeCanvas.drawText(
                                            coordText,
                                            lx,
                                            ly,
                                            tickPaint,
                                        )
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
                                            val curveAlpha = liveAlphas.getOrElse(fp.curveIndex) { 1f }
                                            val combinedAlpha = markerAlpha * curveAlpha
                                            if (combinedAlpha <= 0.02f) continue
                                            val sx = toScreenX(fp.x)
                                            val sy = toScreenY(fp.y)
                                            if (sx !in -16f..(w + 16f) || sy !in -16f..(h + 16f)) {
                                                continue
                                            }
                                            val isSelected = selectedFeature == fp
                                            val fpColorIdx = (liveColorOverrides[fp.curveIndex]
                                                ?: fp.curveIndex).coerceIn(0, swatchPalette.lastIndex)
                                            val ringColor = when (fp.kind) {
                                                FeaturePointKind.INTERSECTION -> colors.error
                                                FeaturePointKind.ROOT -> swatchPalette[fpColorIdx]
                                                FeaturePointKind.LOCAL_MIN,
                                                FeaturePointKind.LOCAL_MAX -> colors.tertiary
                                            }
                                            val outerR = (if (isSelected) 8.dp.toPx() else 5.dp.toPx()) * radiusScale
                                            val innerR = (if (isSelected) 4.dp.toPx() else 2.4.dp.toPx()) * radiusScale
                                            drawCircle(
                                                color = ringColor.copy(alpha = ringColor.alpha * combinedAlpha),
                                                radius = outerR,
                                                center = Offset(sx, sy),
                                            )
                                            drawCircle(
                                                color = markerFill.copy(alpha = combinedAlpha),
                                                radius = innerR,
                                                center = Offset(sx, sy),
                                            )
                                        }
                                    }

                                    // Interactive Trace crosshair & magnetized point (long-press + drag)
                                    val activeTrace = traceSampleState.value
                                    if (activeTrace != null) {
                                        val tx = toScreenX(activeTrace.x)
                                        val ty = toScreenY(activeTrace.y)
                                        val traceColorIdx = (liveColorOverrides[activeTrace.curveIndex]
                                            ?: activeTrace.curveIndex).coerceIn(0, swatchPalette.lastIndex)
                                        val traceColor = swatchPalette[traceColorIdx]
                                        if (tx in 0f..w) {
                                            drawLine(
                                                color = traceColor.copy(alpha = 0.45f),
                                                start = Offset(tx, 0f),
                                                end = Offset(tx, h),
                                                strokeWidth = 1.25.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(
                                                    floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                                                    0f,
                                                ),
                                            )
                                        }
                                        if (tx in -16f..(w + 16f) && ty in -16f..(h + 16f)) {
                                            drawCircle(
                                                color = traceColor.copy(alpha = 0.24f),
                                                radius = 13.dp.toPx(),
                                                center = Offset(tx, ty),
                                            )
                                            drawCircle(
                                                color = traceColor,
                                                radius = 6.dp.toPx(),
                                                center = Offset(tx, ty),
                                            )
                                            drawCircle(
                                                color = markerFill,
                                                radius = 2.6.dp.toPx(),
                                                center = Offset(tx, ty),
                                            )
                                        }
                                    }
                                }
                            },
                    )

                    // Clickable viewport bounds pill (top-left) -> opens Viewport & Presets bottom sheet
                    val vpPillInteraction = remember { MutableInteractionSource() }
                    val vpPillPressed by vpPillInteraction.collectIsPressedAsState()
                    val vpPillDesc = stringResource(R.string.cd_graph_open_viewport)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .expressivePressScale(vpPillPressed)
                            .semantics {
                                role = Role.Button
                                contentDescription = vpPillDesc
                            }
                            .clip(PillShape)
                            .clickable(
                                interactionSource = vpPillInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                showViewportSheet = true
                            },
                        shape = PillShape,
                        color = colors.surfaceContainerHigh.copy(alpha = 0.88f),
                    ) {
                        val rangeText = String.format(
                            Locale.US,
                            "x:[%.1f, %.1f]  y:[%.1f, %.1f]",
                            state.viewport.xMin,
                            state.viewport.xMax,
                            state.viewport.yMin,
                            state.viewport.yMax,
                        )
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = GeekulatorIcons.Gear,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = rangeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = colors.onSurfaceVariant,
                            )
                            if (gridMode != GraphGridMode.CARTESIAN) {
                                Text(
                                    text = if (gridMode == GraphGridMode.POLAR) "θ" else "π",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.primary,
                                )
                            }
                        }
                    }

                    // Live Trace coordinate readout pill (bottom-center of canvas, mutually exclusive with selectedFeature)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = traceSample != null,
                        enter = fadeIn(tween(130)) + scaleIn(
                            initialScale = 0.88f,
                            animationSpec = M3MotionTokens.fastSpatial(),
                        ),
                        exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.88f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp),
                    ) {
                        val sample = traceSample
                        if (sample != null) {
                            val traceColor = resolveCurveColor(sample.curveIndex)
                            val label = sample.snappedFeature?.let { fp ->
                                when (fp.kind) {
                                    FeaturePointKind.ROOT -> stringResource(R.string.graph_point_root)
                                    FeaturePointKind.LOCAL_MIN -> stringResource(R.string.graph_point_min)
                                    FeaturePointKind.LOCAL_MAX -> stringResource(R.string.graph_point_max)
                                    FeaturePointKind.INTERSECTION -> stringResource(R.string.graph_point_intersection)
                                }
                            } ?: stringResource(R.string.graph_fn_prefix, sample.curveIndex + 1)
                            val coords = String.format(Locale.US, "(%.3f, %.3f)", sample.x, sample.y)
                            Surface(
                                shape = PillShape,
                                color = colors.secondaryContainer,
                                tonalElevation = 2.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(traceColor),
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = colors.onSecondaryContainer,
                                    )
                                    Text(
                                        text = coords,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = colors.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }

                    // Selected snap-to-point coordinate readout pill (bottom-center of canvas)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.selectedFeature != null && traceSample == null,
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
                        val swatch = resolveCurveColor(activeEditIdx)
                        val useCommaDec = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
                        val isPointRow = parseGraphPointSyntax(expr, useCommaDec) != null
                        val mappedCurveIdx = state.curveRowMapping.indexOf(activeEditIdx)
                        val plottedCurve = if (!isPointRow && mappedCurveIdx >= 0) {
                            state.batch?.curves?.getOrNull(mappedCurveIdx)
                        } else {
                            null
                        }
                        val plottedPoint = if (isPointRow) state.plottedPoints[activeEditIdx] else null
                        val curveError = if (isPointRow) plottedPoint?.error else plottedCurve?.error
                        val isEditInequality = plottedCurve != null &&
                            plottedCurve.inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
                        val rowTag = when {
                            expr.isBlank() || curveError != null -> ""
                            isPointRow && plottedPoint != null -> {
                                val ptOrdinal = state.functions.take(activeEditIdx + 1)
                                    .count { parseGraphPointSyntax(it, useCommaDec) != null }
                                    .coerceAtLeast(1)
                                stringResource(R.string.graph_point_prefix, ptOrdinal)
                            }
                            isEditInequality -> {
                                val regionOrdinal = (0..activeEditIdx).count { rIdx ->
                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                    c != null && c.error == null &&
                                        c.inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
                                }.coerceAtLeast(1)
                                stringResource(R.string.graph_region_prefix, regionOrdinal)
                            }
                            plottedCurve != null && plottedCurve.kind == PlotCurveKind.POLAR -> {
                                val polarOrdinal = (0..activeEditIdx).count { rIdx ->
                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                    c != null && c.error == null && c.kind == PlotCurveKind.POLAR
                                }.coerceAtLeast(1)
                                stringResource(R.string.graph_polar_prefix, polarOrdinal)
                            }
                            plottedCurve != null && plottedCurve.kind == PlotCurveKind.PARAMETRIC -> {
                                val paramOrdinal = (0..activeEditIdx).count { rIdx ->
                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                    c != null && c.error == null && c.kind == PlotCurveKind.PARAMETRIC
                                }.coerceAtLeast(1)
                                stringResource(R.string.graph_parametric_prefix, paramOrdinal)
                            }
                            plottedCurve != null -> {
                                val fnOrdinal = (0..activeEditIdx).count { rIdx ->
                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                    c != null && c.error == null &&
                                        c.inequality == com.geekulator.app.domain.model.PlotInequalityKind.NONE &&
                                        c.kind == PlotCurveKind.CARTESIAN
                                }.coerceAtLeast(1)
                                stringResource(R.string.graph_fn_prefix, fnOrdinal)
                            }
                            else -> ""
                        }
                        val ghostClosingParens = remember(expr) {
                            val missing = computeMissingClosingParens(expr)
                            if (missing > 0) ")".repeat(missing.coerceAtMost(6)) else ""
                        }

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
                            // Highlighted active expression card in focus directly beneath the graph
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
                                val editIsValidPoint = isPointRow && plottedPoint != null && curveError == null
                                val editIsValidIneq = !isPointRow && isEditInequality && curveError == null
                                val editIsValidFunc = !isPointRow && plottedCurve != null && curveError == null && !isEditInequality
                                val editIsValidPolar = editIsValidFunc && plottedCurve?.kind == PlotCurveKind.POLAR
                                val editIsValidParametric = editIsValidFunc && plottedCurve?.kind == PlotCurveKind.PARAMETRIC
                                val editKindKey = when {
                                    editIsValidPoint -> "point"
                                    editIsValidIneq -> "ineq"
                                    editIsValidPolar -> "polar"
                                    editIsValidParametric -> "param"
                                    editIsValidFunc -> "cart"
                                    else -> "unknown"
                                }
                                AnimatedContent(
                                    targetState = editKindKey,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium))) togetherWith
                                            (fadeOut(tween(120)) + scaleOut(targetScale = 0.72f, animationSpec = tween(120)))
                                    },
                                    label = "graph_active_marker_kind",
                                ) { kind ->
                                    val shape = when (kind) {
                                        "point" -> RoundedCornerShape(3.dp)
                                        "ineq" -> RoundedCornerShape(4.dp)
                                        "param" -> PillShape
                                        else -> CircleShape
                                    }
                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (kind == "param") {
                                                    Modifier.size(width = 16.dp, height = 9.dp)
                                                } else {
                                                    Modifier.size(13.dp)
                                                },
                                            )
                                            .graphicsLayer { rotationZ = if (kind == "point") 45f else 0f }
                                            .clip(shape)
                                            .then(
                                                when (kind) {
                                                    "unknown" -> Modifier.border(
                                                        width = 1.5.dp,
                                                        color = colors.outlineVariant.copy(alpha = 0.55f),
                                                        shape = shape,
                                                    )
                                                    "polar" -> Modifier.border(
                                                        width = 2.dp,
                                                        color = swatch,
                                                        shape = CircleShape,
                                                    )
                                                    "ineq" -> Modifier
                                                        .background(swatch.copy(alpha = 0.30f))
                                                        .border(
                                                            width = 1.8.dp,
                                                            color = swatch,
                                                            shape = shape,
                                                        )
                                                    else -> Modifier.background(swatch)
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (kind == "polar") {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(swatch),
                                            )
                                        }
                                    }
                                }
                                val formattedEditTag = when {
                                    rowTag.isEmpty() -> ""
                                    editIsValidIneq -> rowTag
                                    else -> "$rowTag ="
                                }
                                AnimatedContent(
                                    targetState = formattedEditTag,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))) togetherWith
                                            (fadeOut(tween(120)) + scaleOut(targetScale = 0.85f, animationSpec = tween(120)))
                                    },
                                    label = "graph_active_row_tag",
                                ) { tag ->
                                    if (tag.isNotEmpty()) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = swatch,
                                        )
                                    }
                                }
                                CursorEditableMathText(
                                    text = expr,
                                    ghostSuffix = ghostClosingParens,
                                    ghostSuffixColor = colors.onSurfaceVariant.copy(alpha = 0.34f),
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
                                    onClick = {
                                        val cur = state.functions.getOrNull(activeEditIdx).orEmpty()
                                        val missing = computeMissingClosingParens(cur)
                                        if (cur.isNotBlank() && missing > 0) {
                                            val next = state.functions.toMutableList()
                                            next[activeEditIdx] = cur + ")".repeat(missing)
                                            onFunctionsChanged(next)
                                        }
                                        editingFunctionIndex = null
                                    },
                                )
                            }

                            // Same compact math keypad used in calculus composers, with ';' for points (x; y) in both decimal modes
                            IntegralCompactKeypad(
                                variable = "x",
                                useCommaDecimal = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL,
                                replaceSqrtWithSemicolon = true,
                                emitCommaDecimalToken = true,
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
                                    val totalRows = if (state.functions.size < 5) {
                                        state.functions.size + 1
                                    } else {
                                        state.functions.size
                                    }
                                    state.functions.forEachIndexed { idx, expr ->
                                        val swatch = resolveCurveColor(idx)
                                        val isHidden = idx in hiddenCurves
                                        val rowAlpha by animateFloatAsState(
                                            targetValue = if (isHidden) 0.48f else 1f,
                                            animationSpec = tween(180),
                                            label = "graph_fn_row_alpha_$idx",
                                        )
                                        val dotScale by animateFloatAsState(
                                            targetValue = if (isHidden) 0.88f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = 0.65f,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                            label = "graph_fn_dot_scale_$idx",
                                        )
                                        val cardShape = ExpressiveShapeDefaults.byIndex(
                                            index = idx,
                                            size = totalRows,
                                            outerCorner = 18.dp,
                                            innerCorner = 6.dp,
                                        )
                                        val useCommaDec = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
                                        val isPointRow = parseGraphPointSyntax(expr, useCommaDec) != null
                                        val mappedCurveIdx = state.curveRowMapping.indexOf(idx)
                                        val plottedCurve = if (!isPointRow && mappedCurveIdx >= 0) {
                                            state.batch?.curves?.getOrNull(mappedCurveIdx)
                                        } else {
                                            null
                                        }
                                        val plottedPoint = if (isPointRow) state.plottedPoints[idx] else null
                                        val curveError = if (isPointRow) plottedPoint?.error else plottedCurve?.error
                                        val isRowInequality = plottedCurve != null &&
                                            plottedCurve.inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
                                        val isValidPoint = isPointRow && plottedPoint != null && curveError == null
                                        val isValidInequality = !isPointRow && isRowInequality && curveError == null
                                        val isValidFunction = !isPointRow && plottedCurve != null && curveError == null && !isRowInequality
                                        val curveKind = plottedCurve?.kind ?: PlotCurveKind.CARTESIAN
                                        val isValidPolar = isValidFunction && curveKind == PlotCurveKind.POLAR
                                        val isValidParametric = isValidFunction && curveKind == PlotCurveKind.PARAMETRIC
                                        val isValidCartesian = isValidFunction && curveKind == PlotCurveKind.CARTESIAN
                                        val isIdentified = isValidPoint || isValidInequality || isValidFunction
                                        val fnTag = when {
                                            expr.isBlank() || !isIdentified -> ""
                                            isValidPoint -> {
                                                val ptOrdinal = state.functions.take(idx + 1)
                                                    .count { parseGraphPointSyntax(it, useCommaDec) != null }
                                                    .coerceAtLeast(1)
                                                stringResource(R.string.graph_point_prefix, ptOrdinal)
                                            }
                                            isValidInequality -> {
                                                val regionOrdinal = (0..idx).count { rIdx ->
                                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                                    c != null && c.error == null &&
                                                        c.inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
                                                }.coerceAtLeast(1)
                                                stringResource(R.string.graph_region_prefix, regionOrdinal)
                                            }
                                            isValidPolar -> {
                                                val polarOrdinal = (0..idx).count { rIdx ->
                                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                                    c != null && c.error == null && c.kind == PlotCurveKind.POLAR
                                                }.coerceAtLeast(1)
                                                stringResource(R.string.graph_polar_prefix, polarOrdinal)
                                            }
                                            isValidParametric -> {
                                                val paramOrdinal = (0..idx).count { rIdx ->
                                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                                    c != null && c.error == null && c.kind == PlotCurveKind.PARAMETRIC
                                                }.coerceAtLeast(1)
                                                stringResource(R.string.graph_parametric_prefix, paramOrdinal)
                                            }
                                            else -> {
                                                val fnOrdinal = (0..idx).count { rIdx ->
                                                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                                                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                                                    c != null && c.error == null &&
                                                        c.inequality == com.geekulator.app.domain.model.PlotInequalityKind.NONE &&
                                                        c.kind == PlotCurveKind.CARTESIAN
                                                }.coerceAtLeast(1)
                                                stringResource(R.string.graph_fn_prefix, fnOrdinal)
                                            }
                                        }
                                        val toggleVisDesc = stringResource(
                                            R.string.cd_graph_toggle_visibility,
                                            fnTag.ifBlank { expr.ifBlank { "#${idx + 1}" } },
                                        )
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = deletingCurveIndex != idx,
                                            exit = fadeOut(tween(170)) + shrinkVertically(
                                                shrinkTowards = Alignment.Top,
                                                animationSpec = tween(185, easing = FastOutSlowInEasing),
                                            ),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .graphicsLayer { alpha = rowAlpha }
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
                                                    .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                // Interactive color dot: tap = hide/show curve, long-press = color & line style
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .semantics {
                                                            role = Role.Button
                                                            contentDescription = toggleVisDesc
                                                        }
                                                        .combinedClickable(
                                                            onClick = {
                                                                if (prefs.hapticsEnabled) {
                                                                    haptic.performHapticFeedback(
                                                                        HapticFeedbackType.TextHandleMove,
                                                                    )
                                                                }
                                                                hiddenCurves = if (isHidden) {
                                                                    hiddenCurves - idx
                                                                } else {
                                                                    if (state.selectedFeature?.curveIndex == idx) {
                                                                        onSelectFeature(null)
                                                                    }
                                                                    hiddenCurves + idx
                                                                }
                                                            },
                                                            onLongClick = {
                                                                if (prefs.hapticsEnabled) {
                                                                    haptic.performHapticFeedback(
                                                                        HapticFeedbackType.LongPress,
                                                                    )
                                                                }
                                                                stylingCurveIndex = idx
                                                            },
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    val markerShape = when {
                                                        isValidPoint -> RoundedCornerShape(3.dp)
                                                        isValidInequality -> RoundedCornerShape(4.dp)
                                                        isValidParametric -> PillShape
                                                        else -> CircleShape
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .then(
                                                                if (isValidParametric) {
                                                                    Modifier.size(width = 16.dp, height = 9.dp)
                                                                } else {
                                                                    Modifier.size(13.dp)
                                                                },
                                                            )
                                                            .graphicsLayer {
                                                                scaleX = dotScale
                                                                scaleY = dotScale
                                                                rotationZ = if (isValidPoint) 45f else 0f
                                                            }
                                                            .clip(markerShape)
                                                            .then(
                                                                when {
                                                                    !isIdentified -> Modifier.border(
                                                                        width = 1.5.dp,
                                                                        color = colors.outlineVariant.copy(alpha = 0.55f),
                                                                        shape = markerShape,
                                                                    )
                                                                    isHidden -> Modifier.border(
                                                                        width = 2.dp,
                                                                        color = swatch,
                                                                        shape = markerShape,
                                                                    )
                                                                    isValidPolar -> Modifier.border(
                                                                        width = 2.dp,
                                                                        color = swatch,
                                                                        shape = CircleShape,
                                                                    )
                                                                    isValidInequality -> Modifier
                                                                        .background(swatch.copy(alpha = 0.30f))
                                                                        .border(
                                                                            width = 1.8.dp,
                                                                            color = swatch,
                                                                            shape = markerShape,
                                                                        )
                                                                    else -> Modifier.background(swatch)
                                                                },
                                                            ),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (isValidPolar && !isHidden) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(swatch),
                                                            )
                                                        }
                                                    }
                                                }
                                                if (fnTag.isNotEmpty()) {
                                                    Text(
                                                        text = fnTag,
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = swatch,
                                                    )
                                                }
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
                                                if (isValidFunction && expr.isNotBlank()) {
                                                    val tableDesc = stringResource(R.string.cd_graph_table_values, fnTag)
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(PillShape)
                                                            .background(colors.surfaceContainerHigh)
                                                            .semantics {
                                                                role = Role.Button
                                                                contentDescription = tableDesc
                                                            }
                                                            .clickable {
                                                                if (prefs.hapticsEnabled) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                }
                                                                tableFunctionIndex = idx
                                                            }
                                                            .padding(horizontal = 7.dp, vertical = 4.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = "x|y",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = FontWeight.SemiBold,
                                                            ),
                                                            color = colors.onSurfaceVariant,
                                                        )
                                                    }
                                                    if (isValidCartesian) {
                                                        val isAreaActive = state.areaRowIndex == idx
                                                        val areaBg by animateColorAsState(
                                                            targetValue = if (isAreaActive) {
                                                                swatch.copy(alpha = 0.22f)
                                                            } else {
                                                                colors.surfaceContainerHigh
                                                            },
                                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                            label = "area_chip_bg_$idx",
                                                        )
                                                        val areaFg by animateColorAsState(
                                                            targetValue = if (isAreaActive) swatch else colors.onSurfaceVariant,
                                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                            label = "area_chip_fg_$idx",
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(PillShape)
                                                                .background(areaBg)
                                                                .clickable {
                                                                    if (prefs.hapticsEnabled) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    onTogglePlotArea(idx)
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = "∫",
                                                                style = MaterialTheme.typography.labelMedium.copy(
                                                                    fontWeight = FontWeight.SemiBold,
                                                                ),
                                                                color = areaFg,
                                                            )
                                                        }
                                                    } else if (isValidPolar || isValidParametric) {
                                                        val isDomainActive = state.editingDomainRowIndex == idx
                                                        val domainBg by animateColorAsState(
                                                            targetValue = if (isDomainActive) {
                                                                swatch.copy(alpha = 0.22f)
                                                            } else {
                                                                colors.surfaceContainerHigh
                                                            },
                                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                            label = "domain_chip_bg_$idx",
                                                        )
                                                        val domainFg by animateColorAsState(
                                                            targetValue = if (isDomainActive) swatch else colors.onSurfaceVariant,
                                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                            label = "domain_chip_fg_$idx",
                                                        )
                                                        val domainChipSymbol = if (isValidPolar) "θ" else "t"
                                                        val domainDesc = stringResource(R.string.cd_graph_domain_range, fnTag)
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(PillShape)
                                                                .background(domainBg)
                                                                .semantics {
                                                                    role = Role.Button
                                                                    contentDescription = domainDesc
                                                                }
                                                                .clickable {
                                                                    if (prefs.hapticsEnabled) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    onTogglePlotDomainEditor(idx)
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = domainChipSymbol,
                                                                style = MaterialTheme.typography.labelMedium.copy(
                                                                    fontWeight = FontWeight.SemiBold,
                                                                ),
                                                                color = domainFg,
                                                            )
                                                        }
                                                    }
                                                }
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
                                                            .clickable(enabled = deletingCurveIndex == null) {
                                                                if (prefs.hapticsEnabled) {
                                                                    haptic.performHapticFeedback(
                                                                        HapticFeedbackType.TextHandleMove,
                                                                    )
                                                                }
                                                                if (state.selectedFeature?.curveIndex == idx) {
                                                                    onSelectFeature(null)
                                                                }
                                                                if (traceSample?.curveIndex == idx) {
                                                                    traceSample = null
                                                                }
                                                                deletingCurveIndex = idx
                                                                listAnimScope.launch {
                                                                    delay(195L)
                                                                    val next = state.functions.toMutableList()
                                                                    if (idx in next.indices) {
                                                                        // Hold curve at alpha=0 until the new batch arrives (zero 1-frame flash)
                                                                        pendingRemovedCurveIndex = idx
                                                                        pendingRemovedFromRevision = latestBatchRevision.value
                                                                        next.removeAt(idx)
                                                                        hiddenCurves = hiddenCurves
                                                                            .filter { it != idx }
                                                                            .map { if (it > idx) it - 1 else it }
                                                                            .toSet()
                                                                        onShiftPlotRowMetadataAfterRemoval(idx)
                                                                        onFunctionsChanged(next)
                                                                    }
                                                                    deletingCurveIndex = null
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

                                    // Generic Add expression button row (auto-classifies as f(x), r(θ), C(t), R, or P)
                                    if (state.functions.size < 5) {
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
                                                    if (prefs.hapticsEnabled) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    val newIdx = state.functions.size
                                                    val nextExpr = if (prefs.prefillGraphExamples) {
                                                        pickNextDefaultFunction(state.functions)
                                                    } else {
                                                        ""
                                                    }
                                                    onFunctionsChanged(state.functions + nextExpr)
                                                    editingCursor = nextExpr.length
                                                    editingFunctionIndex = newIdx
                                                }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.graph_add_expression),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                color = colors.primary,
                                            )
                                        }
                                    }

                                    // Animated Polar/Parametric Domain [tMin, tMax] Mini-Card (no jump/overshoot)
                                    AnimatedVisibility(
                                        visible = state.editingDomainRowIndex != null &&
                                            state.editingDomainRowIndex in state.functions.indices,
                                        enter = fadeIn(tween(180)) + expandVertically(clip = true),
                                        exit = fadeOut(tween(130)) + shrinkVertically(clip = true),
                                    ) {
                                        val domRowIdx = state.editingDomainRowIndex
                                        if (domRowIdx != null && domRowIdx in state.functions.indices) {
                                            val domCurveIdx = state.curveRowMapping.indexOf(domRowIdx)
                                            val domCurve = if (domCurveIdx >= 0) {
                                                state.batch?.curves?.getOrNull(domCurveIdx)
                                            } else {
                                                null
                                            }
                                            val isPolarDomain = domCurve?.kind == PlotCurveKind.POLAR
                                            val defaultDomain = if (isPolarDomain && angleUnit == AngleUnit.DEG) {
                                                com.geekulator.app.domain.model.PlotDomainRange(0.0, 360.0)
                                            } else if (isPolarDomain && angleUnit == AngleUnit.GRAD) {
                                                com.geekulator.app.domain.model.PlotDomainRange(0.0, 400.0)
                                            } else {
                                                com.geekulator.app.domain.model.PlotDomainRange(0.0, 2.0 * kotlin.math.PI)
                                            }
                                            val activeDomain = state.curveDomains[domRowIdx] ?: defaultDomain
                                            val varSym = if (isPolarDomain) "θ" else "t"
                                            val domAccent = resolveCurveColor(domRowIdx)
                                            val presets = if (isPolarDomain && angleUnit == AngleUnit.DEG) {
                                                listOf(
                                                    "[0, 360°]" to (0.0 to 360.0),
                                                    "[0, 720°]" to (0.0 to 720.0),
                                                    "[-180°, 180°]" to (-180.0 to 180.0),
                                                )
                                            } else {
                                                listOf(
                                                    "[0, 2π]" to (0.0 to 2.0 * kotlin.math.PI),
                                                    "[0, 4π]" to (0.0 to 4.0 * kotlin.math.PI),
                                                    "[-π, π]" to (-kotlin.math.PI to kotlin.math.PI),
                                                    "[-5, 5]" to (-5.0 to 5.0),
                                                    "[0, 10]" to (0.0 to 10.0),
                                                )
                                            }
                                            val loStr = DisplayNumberFormatter.formatForDisplay(
                                                String.format(java.util.Locale.US, "%.2f", activeDomain.tMin).trimEnd('0').trimEnd('.'),
                                                prefs.numberFormatStyle,
                                            )
                                            val hiStr = DisplayNumberFormatter.formatForDisplay(
                                                String.format(java.util.Locale.US, "%.2f", activeDomain.tMax).trimEnd('0').trimEnd('.'),
                                                prefs.numberFormatStyle,
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = colors.surfaceContainerHigh,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp),
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Text(
                                                            text = "$varSym ∈ [$loStr, $hiStr]",
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontWeight = FontWeight.SemiBold,
                                                            ),
                                                            color = domAccent,
                                                        )
                                                        Text(
                                                            text = "×",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = colors.onSurfaceVariant,
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    if (prefs.hapticsEnabled) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    onTogglePlotDomainEditor(domRowIdx)
                                                                }
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        presets.forEach { (pLabel, rangePair) ->
                                                            val isSelected = abs(activeDomain.tMin - rangePair.first) < 1e-4 &&
                                                                abs(activeDomain.tMax - rangePair.second) < 1e-4
                                                            val pBg by animateColorAsState(
                                                                targetValue = if (isSelected) {
                                                                    domAccent.copy(alpha = 0.22f)
                                                                } else {
                                                                    colors.surfaceContainer
                                                                },
                                                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                                label = "dom_preset_bg_$pLabel",
                                                            )
                                                            val pFg by animateColorAsState(
                                                                targetValue = if (isSelected) domAccent else colors.onSurfaceVariant,
                                                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                                                label = "dom_preset_fg_$pLabel",
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .clip(PillShape)
                                                                    .background(pBg)
                                                                    .clickable {
                                                                        if (prefs.hapticsEnabled) {
                                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        }
                                                                        onUpdatePlotDomain(domRowIdx, rangePair.first, rangePair.second)
                                                                    }
                                                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                                                contentAlignment = Alignment.Center,
                                                            ) {
                                                                Text(
                                                                    text = pLabel,
                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                                    ),
                                                                    color = pFg,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Animated Area Under Curve [a, b] Panel (no jump/overshoot)
                                    AnimatedVisibility(
                                        visible = state.areaRowIndex != null,
                                        enter = fadeIn(tween(180)) + expandVertically(clip = true),
                                        exit = fadeOut(tween(130)) + shrinkVertically(clip = true),
                                    ) {
                                        val vpMin = state.viewport.xMin.toFloat()
                                        val vpMax = state.viewport.xMax.toFloat().coerceAtLeast(vpMin + 0.5f)
                                        val loF = state.areaLower.toFloat().coerceIn(vpMin, vpMax)
                                        val hiF = state.areaUpper.toFloat().coerceIn(loF, vpMax)
                                        val formattedArea = state.areaValue?.let { v ->
                                            DisplayNumberFormatter.formatForDisplay(
                                                String.format(java.util.Locale.US, "%.4f", v),
                                                prefs.numberFormatStyle,
                                            )
                                        } ?: "…"
                                        val loLabel = DisplayNumberFormatter.formatForDisplay(
                                            String.format(java.util.Locale.US, "%.2f", state.areaLower),
                                            prefs.numberFormatStyle,
                                        )
                                        val hiLabel = DisplayNumberFormatter.formatForDisplay(
                                            String.format(java.util.Locale.US, "%.2f", state.areaUpper),
                                            prefs.numberFormatStyle,
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = colors.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = "${stringResource(R.string.graph_area_interval_title)} [$loLabel, $hiLabel]",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.graph_area_value_template, formattedArea),
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = colors.primary,
                                                    )
                                                }
                                                androidx.compose.material3.RangeSlider(
                                                    value = loF..hiF,
                                                    onValueChange = { range ->
                                                        onUpdatePlotAreaBounds(
                                                            range.start.toDouble(),
                                                            range.endInclusive.toDouble(),
                                                        )
                                                    },
                                                    valueRange = vpMin..vpMax,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }
                                    }

                                    // Animated Interactive Parameter Sliders (Desmos-style a, b, k)
                                    AnimatedVisibility(
                                        visible = state.detectedParameters.isNotEmpty(),
                                        enter = fadeIn(tween(180)) + expandVertically(clip = true),
                                        exit = fadeOut(tween(130)) + shrinkVertically(clip = true),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = colors.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.graph_parameters_title),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.primary,
                                                )
                                                state.detectedParameters.forEach { paramName ->
                                                    val value = (state.parameterValues[paramName] ?: 1.0)
                                                        .coerceIn(-10.0, 10.0)
                                                    val isPlaying = playingParam == paramName
                                                    val valStr = DisplayNumberFormatter.formatForDisplay(
                                                        String.format(java.util.Locale.US, "%.2f", value),
                                                        prefs.numberFormatStyle,
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    if (isPlaying) colors.primary else colors.surfaceContainerHighest,
                                                                )
                                                                .clickable {
                                                                    if (prefs.hapticsEnabled) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    playingParam = if (isPlaying) null else paramName
                                                                },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = if (isPlaying) "❚❚" else "▶",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (isPlaying) colors.onPrimary else colors.onSurface,
                                                            )
                                                        }
                                                        Text(
                                                            text = "$paramName = $valStr",
                                                            style = MaterialTheme.typography.labelMedium.copy(
                                                                fontWeight = FontWeight.SemiBold,
                                                            ),
                                                            color = colors.onSurface,
                                                            modifier = Modifier.width(74.dp),
                                                        )
                                                        com.geekulator.app.ui.components.ExpressiveHapticSlider(
                                                            value = value.toFloat(),
                                                            onValueChange = { v ->
                                                                if (isPlaying) playingParam = null
                                                                onPlotParameterChanged(paramName, v.toDouble(), true)
                                                            },
                                                            onValueChangeFinished = {
                                                                onPlotParameterChanged(paramName, value, false)
                                                            },
                                                            valueRange = -10f..10f,
                                                            hapticsEnabled = prefs.hapticsEnabled && !isPlaying,
                                                            hapticStyle = prefs.hapticStyle,
                                                            modifier = Modifier.weight(1f),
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

    if (showViewportSheet) {
        ViewportSettingsBottomSheet(
            viewport = state.viewport,
            gridMode = gridMode,
            angleUnit = angleUnit,
            canvasSize = canvasSize,
            batch = state.batch,
            hiddenCurves = hiddenCurves,
            onSelectGridMode = { gridMode = it },
            onSelectAngleUnit = onSelectAngleUnit,
            onApplyViewport = { targetVp, targetGridMode ->
                gridMode = targetGridMode
                traceSample = null
                animateViewportTo(targetVp, null)
            },
            onExportPng = {
                exportGraphToPngAndShare(
                    context = context,
                    functions = state.functions,
                    viewport = state.viewport,
                    batch = state.batch,
                    curveRowMapping = state.curveRowMapping,
                    plottedPoints = state.plottedPoints,
                    derivativeBatch = state.derivativeBatch,
                    derivativeCurveMapping = state.derivativeCurveMapping,
                    hiddenCurves = hiddenCurves,
                    curveColorResolver = ::resolveCurveColor,
                    curveLineStyleResolver = ::resolveLineStyle,
                    trigPiGrid = gridMode == GraphGridMode.TRIG_PI,
                    backgroundColor = colors.surfaceContainerLowest,
                    gridColor = colors.outlineVariant.copy(alpha = 0.42f),
                    axisColor = colors.onSurfaceVariant.copy(alpha = 0.72f),
                    tickTextColor = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    legendBgColor = colors.surfaceContainerHigh,
                    legendTextColor = colors.onSurface,
                )
            },
            onDismiss = { showViewportSheet = false },
        )
    }

    val styleIdx = stylingCurveIndex
    if (styleIdx != null && styleIdx < state.functions.size) {
        val styleExpr = state.functions[styleIdx]
        val useCommaDec = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL
        val isStylingPoint = parseGraphPointSyntax(styleExpr, useCommaDec) != null
        val mappedStyleCurveIdx = state.curveRowMapping.indexOf(styleIdx)
        val styledCurve = if (!isStylingPoint && mappedStyleCurveIdx >= 0) {
            state.batch?.curves?.getOrNull(mappedStyleCurveIdx)
        } else {
            null
        }
        val isStylingInequality = styledCurve != null &&
            styledCurve.inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
        val styledKind = styledCurve?.kind ?: PlotCurveKind.CARTESIAN
        val styleTag = when {
            isStylingPoint -> {
                val ptOrd = state.functions.take(styleIdx + 1)
                    .count { parseGraphPointSyntax(it, useCommaDec) != null }
                    .coerceAtLeast(1)
                stringResource(R.string.graph_point_prefix, ptOrd)
            }
            isStylingInequality -> {
                val regOrd = (0..styleIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null &&
                        c.inequality != com.geekulator.app.domain.model.PlotInequalityKind.NONE
                }.coerceAtLeast(1)
                stringResource(R.string.graph_region_prefix, regOrd)
            }
            styledKind == PlotCurveKind.POLAR -> {
                val pOrd = (0..styleIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null && c.kind == PlotCurveKind.POLAR
                }.coerceAtLeast(1)
                stringResource(R.string.graph_polar_prefix, pOrd)
            }
            styledKind == PlotCurveKind.PARAMETRIC -> {
                val cOrd = (0..styleIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null && c.kind == PlotCurveKind.PARAMETRIC
                }.coerceAtLeast(1)
                stringResource(R.string.graph_parametric_prefix, cOrd)
            }
            else -> {
                val fnOrd = (0..styleIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null &&
                        c.inequality == com.geekulator.app.domain.model.PlotInequalityKind.NONE &&
                        c.kind == PlotCurveKind.CARTESIAN
                }.coerceAtLeast(1)
                stringResource(R.string.graph_fn_prefix, fnOrd)
            }
        }
        CurveStyleDialog(
            fnLabel = styleTag,
            swatches = swatchPalette,
            selectedColorIndex = resolveColorIndex(styleIdx),
            selectedLineStyle = resolveLineStyle(styleIdx),
            isPoint = isStylingPoint || isStylingInequality,
            showDerivativeOption = !isStylingPoint && !isStylingInequality && styledKind == PlotCurveKind.CARTESIAN,
            showDerivative = styleIdx in state.derivativeOverlayIndices,
            onSelectColorIndex = { colorIdx ->
                onSetPlotCurveColor(styleIdx, colorIdx)
            },
            onSelectLineStyle = { lineStyle ->
                onSetPlotCurveLineStyle(styleIdx, lineStyle.ordinal)
            },
            onToggleDerivative = {
                onToggleDerivativeOverlay(styleIdx)
            },
            onDismiss = { stylingCurveIndex = null },
        )
    }

    val tableIdx = tableFunctionIndex
    if (tableIdx != null && tableIdx < state.functions.size) {
        val tableExpr = state.functions[tableIdx]
        val tableColor = resolveCurveColor(tableIdx)
        val tableCurveIdx = state.curveRowMapping.indexOf(tableIdx)
        val tableCurve = if (tableCurveIdx >= 0) state.batch?.curves?.getOrNull(tableCurveIdx) else null
        val tableKind = tableCurve?.kind ?: PlotCurveKind.CARTESIAN
        val tableLabel = when (tableKind) {
            PlotCurveKind.POLAR -> {
                val pOrd = (0..tableIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null && c.kind == PlotCurveKind.POLAR
                }.coerceAtLeast(1)
                stringResource(R.string.graph_polar_prefix, pOrd)
            }
            PlotCurveKind.PARAMETRIC -> {
                val cOrd = (0..tableIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null && c.kind == PlotCurveKind.PARAMETRIC
                }.coerceAtLeast(1)
                stringResource(R.string.graph_parametric_prefix, cOrd)
            }
            PlotCurveKind.CARTESIAN -> {
                val fnOrd = (0..tableIdx).count { rIdx ->
                    val cIdx = state.curveRowMapping.indexOf(rIdx)
                    val c = if (cIdx >= 0) state.batch?.curves?.getOrNull(cIdx) else null
                    c != null && c.error == null &&
                        c.inequality == com.geekulator.app.domain.model.PlotInequalityKind.NONE &&
                        c.kind == PlotCurveKind.CARTESIAN
                }.coerceAtLeast(1)
                stringResource(R.string.graph_fn_prefix, fnOrd)
            }
        }
        FunctionTableBottomSheet(
            fnLabel = tableLabel,
            expression = tableExpr,
            accentColor = tableColor,
            initialStart = ((state.viewport.xMin + state.viewport.xMax) * 0.5) - 5.0,
            curveKind = tableKind,
            onEvaluateTable = onEvaluateFunctionTable,
            onSendValueToInput = onSendGraphValueToInput,
            onDismiss = { tableFunctionIndex = null },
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
