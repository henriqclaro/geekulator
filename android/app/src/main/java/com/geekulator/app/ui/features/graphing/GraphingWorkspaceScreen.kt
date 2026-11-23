package com.geekulator.app.ui.features.graphing

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import com.geekulator.app.domain.model.PlotFeaturePoint
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.features.calculator.GraphingUiState
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import java.util.Locale

@Composable
fun GraphingWorkspaceScreen(
    state: GraphingUiState,
    onViewportChanged: (Viewport2D, Long) -> Unit,
    onFunctionsChanged: (List<String>) -> Unit,
    onResetViewport: () -> Unit,
    onSelectFeature: (PlotFeaturePoint?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val curvePalette = listOf(
        colors.primary,
        colors.tertiary,
        colors.secondary,
        colors.error,
    )

    var functionsExpanded by rememberSaveable { mutableStateOf(true) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Hardware-accelerated 120 Hz gesture transform applied via graphicsLayer during active drag/pinch
    var gestureScale by remember { mutableFloatStateOf(1f) }
    var gestureOffsetX by remember { mutableFloatStateOf(0f) }
    var gestureOffsetY by remember { mutableFloatStateOf(0f) }

    // Reset live gesture transform once a new resampled batch arrives from Rust
    LaunchedEffect(state.batch, state.viewport) {
        gestureScale = 1f
        gestureOffsetX = 0f
        gestureOffsetY = 0f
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row with title, zoom/reset controls, and collapsible function sheet toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GraphControlChip(
                    label = stringResource(R.string.graph_reset_view),
                    onClick = onResetViewport,
                )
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
            }
        }

        // Graph on top (fixed generous height leaving space below for up to 2 functions + Add button),
        // with the scrollable functions list anchored underneath.
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val functionsSectionHeight = 160.dp
            val targetGraphHeight = if (functionsExpanded) {
                (maxHeight - functionsSectionHeight - 8.dp).coerceAtLeast(220.dp)
            } else {
                maxHeight
            }
            val animatedGraphHeight by animateDpAsState(
                targetValue = targetGraphHeight,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "graph_canvas_height",
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Hardware-accelerated 120 Hz Canvas container (TOP, fixed generous height)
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
                        .pointerInput(state.viewport, canvasSize) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTransformGestures
                        val clampedZoom = zoom.coerceIn(0.6f, 1.8f)
                        gestureScale = (gestureScale * clampedZoom).coerceIn(0.25f, 4.0f)
                        gestureOffsetX += pan.x
                        gestureOffsetY += pan.y

                        // Convert gesture pan/zoom into updated Viewport2D and trigger debounced Rust resample
                        val vp = state.viewport
                        val xSpan = vp.xMax - vp.xMin
                        val ySpan = vp.yMax - vp.yMin
                        val w = canvasSize.width.toDouble()
                        val h = canvasSize.height.toDouble()

                        val cxNorm = (centroid.x.toDouble() / w).coerceIn(0.0, 1.0)
                        val cyNorm = (centroid.y.toDouble() / h).coerceIn(0.0, 1.0)
                        val worldCx = vp.xMin + cxNorm * xSpan
                        val worldCy = vp.yMax - cyNorm * ySpan

                        val invZoom = 1.0 / clampedZoom.toDouble()
                        val newXSpan = (xSpan * invZoom).coerceIn(1e-4, 1e6)
                        val newYSpan = (ySpan * invZoom).coerceIn(1e-4, 1e6)

                        val dxWorld = (pan.x.toDouble() / w) * newXSpan
                        val dyWorld = (pan.y.toDouble() / h) * newYSpan

                        val nextXMin = worldCx - cxNorm * newXSpan - dxWorld
                        val nextYMax = worldCy + cyNorm * newYSpan + dyWorld
                        onViewportChanged(
                            vp.copy(
                                xMin = nextXMin,
                                xMax = nextXMin + newXSpan,
                                yMin = nextYMax - newYSpan,
                                yMax = nextYMax,
                            ),
                            45L,
                        )
                    }
                }
                .pointerInput(allFeatures, state.viewport, canvasSize) {
                    detectTapGestures { tapOffset ->
                        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                        val vp = state.viewport
                        val xSpan = vp.xMax - vp.xMin
                        val ySpan = vp.yMax - vp.yMin
                        val w = canvasSize.width.toFloat()
                        val h = canvasSize.height.toFloat()
                        val snapRadiusSq = 48f * 48f

                        var best: PlotFeaturePoint? = null
                        var bestDistSq = snapRadiusSq
                        for (fp in allFeatures) {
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
                        onSelectFeature(best)
                    }
                },
        ) {
            val gridColor = colors.outlineVariant.copy(alpha = 0.35f)
            val axisColor = colors.onSurfaceVariant.copy(alpha = 0.65f)
            val markerFill = colors.surfaceContainerLowest

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = gestureScale
                        scaleY = gestureScale
                        translationX = gestureOffsetX
                        translationY = gestureOffsetY
                    },
            ) {
                val vp = state.viewport
                val xSpan = vp.xMax - vp.xMin
                val ySpan = vp.yMax - vp.yMin
                if (xSpan <= 0.0 || ySpan <= 0.0) return@Canvas

                val w = size.width
                val h = size.height

                fun toScreenX(wx: Double): Float = (((wx - vp.xMin) / xSpan) * w).toFloat()
                fun toScreenY(wy: Double): Float = (((vp.yMax - wy) / ySpan) * h).toFloat()

                // Compute clean grid spacing without kotlin.math imports
                val xStep = niceGridStep(xSpan / 6.0)
                val yStep = niceGridStep(ySpan / 6.0)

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
                            strokeWidth = 1.dp.toPx(),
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
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    gy += yStep
                    guard++
                }

                // Draw primary X and Y axes
                val zeroX = toScreenX(0.0)
                if (zeroX in 0f..w) {
                    drawLine(
                        color = axisColor,
                        start = Offset(zeroX, 0f),
                        end = Offset(zeroX, h),
                        strokeWidth = 1.6.dp.toPx(),
                    )
                }
                val zeroY = toScreenY(0.0)
                if (zeroY in 0f..h) {
                    drawLine(
                        color = axisColor,
                        start = Offset(0f, zeroY),
                        end = Offset(w, zeroY),
                        strokeWidth = 1.6.dp.toPx(),
                    )
                }

                // Render sampled polylines with 2.5.dp StrokeCap.Round
                val strokeStyle = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )

                val batch = state.batch
                if (batch != null) {
                    batch.curves.forEachIndexed { idx, curve ->
                        val curveColor = curvePalette[idx % curvePalette.size]
                        for (seg in curve.segments) {
                            if (seg.points.size < 2) continue
                            val path = Path()
                            var started = false
                            for (pt in seg.points) {
                                val sx = toScreenX(pt.x)
                                val sy = toScreenY(pt.y).coerceIn(-h * 4f, h * 5f)
                                if (!started) {
                                    path.moveTo(sx, sy)
                                    started = true
                                } else {
                                    path.lineTo(sx, sy)
                                }
                            }
                            drawPath(
                                path = path,
                                color = curveColor,
                                style = strokeStyle,
                            )
                        }
                    }

                    // Render snap-to-point markers (roots, extrema, intersections)
                    for (fp in allFeatures) {
                        val sx = toScreenX(fp.x)
                        val sy = toScreenY(fp.y)
                        if (sx !in -16f..(w + 16f) || sy !in -16f..(h + 16f)) continue
                        val isSelected = state.selectedFeature == fp
                        val ringColor = when (fp.kind) {
                            FeaturePointKind.INTERSECTION -> colors.error
                            FeaturePointKind.ROOT -> curvePalette[fp.curveIndex % curvePalette.size]
                            FeaturePointKind.LOCAL_MIN, FeaturePointKind.LOCAL_MAX -> colors.tertiary
                        }
                        val outerR = if (isSelected) 8.dp.toPx() else 5.dp.toPx()
                        drawCircle(
                            color = ringColor,
                            radius = outerR,
                            center = Offset(sx, sy),
                        )
                        drawCircle(
                            color = markerFill,
                            radius = if (isSelected) 4.dp.toPx() else 2.4.dp.toPx(),
                            center = Offset(sx, sy),
                        )
                    }
                }
            }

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
                                FeaturePointKind.ROOT -> stringResource(R.string.graph_point_root)
                                FeaturePointKind.LOCAL_MIN -> stringResource(R.string.graph_point_min)
                                FeaturePointKind.LOCAL_MAX -> stringResource(R.string.graph_point_max)
                                FeaturePointKind.INTERSECTION -> stringResource(
                                    R.string.graph_point_intersection,
                                )
                            }
                            val coords = String.format(Locale.US, "(%.4f, %.4f)", pt.x, pt.y)
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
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

                // Collapsible & scrollable function list sheet (BOTTOM: shows up to 2 functions + Add)
                AnimatedVisibility(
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .verticalScroll(rememberScrollState()),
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
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(swatch),
                                    )
                                    val fnTag = stringResource(R.string.graph_fn_prefix, idx + 1)
                                    Text(
                                        text = fnTag,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = swatch,
                                    )
                                    BasicTextField(
                                        value = expr,
                                        onValueChange = { updated ->
                                            val next = state.functions.toMutableList()
                                            next[idx] = updated
                                            onFunctionsChanged(next)
                                        },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = colors.onSurface,
                                        ),
                                        cursorBrush = SolidColor(colors.primary),
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (state.functions.size > 1) {
                                        val removeDesc = stringResource(R.string.cd_delete_item, fnTag)
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(colors.surfaceContainerHigh)
                                                .semantics {
                                                    role = Role.Button
                                                    contentDescription = removeDesc
                                                }
                                                .clickable {
                                                    val next = state.functions.toMutableList()
                                                    next.removeAt(idx)
                                                    onFunctionsChanged(next)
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

                            // Add function button row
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
                                            onFunctionsChanged(state.functions + "cos(x)")
                                        }
                                        .padding(vertical = 8.dp),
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
