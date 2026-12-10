package com.geekulator.app.ui.features.statistics

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.geekulator.app.R
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.domain.model.RegressionResult
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max

internal enum class StatsChartMode {
    BOXPLOT,
    HISTOGRAM,
}

internal enum class StatsChartAxis {
    X,
    Y,
}

internal data class HistogramBin(
    val start: Double,
    val end: Double,
    val count: Int,
)

/**
 * Computes evenly spaced histogram bins using Sturges' rule (clamped to 4..8 bins).
 */
internal fun computeHistogramBins(values: List<Double>): List<HistogramBin> {
    if (values.isEmpty()) return emptyList()
    val minVal = values.min()
    val maxVal = values.max()
    if (!minVal.isFinite() || !maxVal.isFinite()) return emptyList()
    if (maxVal - minVal < 1e-12) {
        return listOf(HistogramBin(start = minVal - 0.5, end = maxVal + 0.5, count = values.size))
    }
    val binCount = ceil(ln(values.size.toDouble()) / ln(2.0) + 1.0).toInt().coerceIn(4, 8)
    val width = (maxVal - minVal) / binCount.toDouble()
    val counts = IntArray(binCount)
    for (v in values) {
        val rawIdx = floor((v - minVal) / width).toInt()
        val idx = rawIdx.coerceIn(0, binCount - 1)
        counts[idx]++
    }
    return (0 until binCount).map { i ->
        HistogramBin(
            start = minVal + i * width,
            end = if (i == binCount - 1) maxVal else minVal + (i + 1) * width,
            count = counts[i],
        )
    }
}

/**
 * Builds an RFC-4180 CSV containing the raw X/Y dataset followed by descriptive statistics
 * and the active regression summary.
 */
internal fun buildStatsCsv(
    rows: List<Pair<String, String>>,
    statsX: DescriptiveStats?,
    statsY: DescriptiveStats?,
    regressionKind: RegressionKind,
    regressionResult: RegressionResult?,
): String = buildString {
    fun csvEscape(s: String): String {
        val clean = s.trim()
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
    fun fmt(v: Double): String = String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')

    appendLine("x,y")
    for ((x, y) in rows) {
        appendLine("${csvEscape(x.replace(',', '.'))},${csvEscape(y.replace(',', '.'))}")
    }

    if (statsX != null || statsY != null) {
        appendLine()
        appendLine("# Summary")
        appendLine("axis,count,mean,median,stdev,pop_stdev,variance,min,q1,q2,q3,max,iqr")
        fun appendStatsRow(axis: String, s: DescriptiveStats) {
            val sd = s.stdev?.let(::fmt).orEmpty()
            val vr = s.variance?.let(::fmt).orEmpty()
            appendLine(
                "$axis,${s.count},${fmt(s.mean)},${fmt(s.median)},$sd,${fmt(s.popStdev)},$vr," +
                    "${fmt(s.min)},${fmt(s.q1)},${fmt(s.q2)},${fmt(s.q3)},${fmt(s.max)},${fmt(s.iqr)}",
            )
        }
        statsX?.let { appendStatsRow("X", it) }
        statsY?.let { appendStatsRow("Y", it) }
    }

    if (regressionResult != null && regressionResult.ok) {
        appendLine()
        appendLine("# Regression")
        appendLine("model,equation,r_squared")
        appendLine(
            "${regressionKind.name},${csvEscape(regressionResult.equation)},${fmt(regressionResult.rSquared)}",
        )
    }
}

internal fun exportStatsToCsvAndShare(
    context: Context,
    csvContent: String,
    chooserTitle: String,
): Boolean {
    return try {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        exportDir.listFiles()?.forEach { old ->
            if (old.name.endsWith(".csv")) old.delete()
        }
        val outFile = File(exportDir, "geekulator_stats_${System.currentTimeMillis()}.csv")
        outFile.writeText(csvContent, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, csvContent)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Exception) {
        false
    }
}

@Composable
internal fun StatsDistributionChartCard(
    rows: List<Pair<String, String>>,
    statsX: DescriptiveStats?,
    statsY: DescriptiveStats?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode

    var chartMode by remember { mutableStateOf(StatsChartMode.BOXPLOT) }
    var selectedAxis by remember { mutableStateOf(StatsChartAxis.Y) }
    val activeAxis = when {
        selectedAxis == StatsChartAxis.Y && statsY != null -> StatsChartAxis.Y
        selectedAxis == StatsChartAxis.X && statsX != null -> StatsChartAxis.X
        statsY != null -> StatsChartAxis.Y
        else -> StatsChartAxis.X
    }
    val activeStats = if (activeAxis == StatsChartAxis.Y) statsY else statsX
    val activeValues = remember(rows, activeAxis) {
        rows.mapNotNull { (xStr, yStr) ->
            val raw = if (activeAxis == StatsChartAxis.Y) yStr else xStr
            raw.trim().replace(',', '.').toDoubleOrNull()
        }
    }

    if (activeStats == null) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = colors.outlineVariant.copy(alpha = 0.3f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.stats_chart_heading),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurfaceVariant,
            )

            // X / Y axis toggle when both columns have numeric values
            if (statsX != null && statsY != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    val axes = listOf(StatsChartAxis.X to "X", StatsChartAxis.Y to "Y")
                    axes.forEachIndexed { idx, (axis, label) ->
                        val selected = activeAxis == axis
                        val shape = if (idx == 0) {
                            RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 4.dp, bottomEnd = 4.dp)
                        } else {
                            RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp)
                        }
                        val bg by animateColorAsState(
                            targetValue = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
                            animationSpec = tween(160),
                            label = "stats_axis_bg_$label",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                            animationSpec = tween(160),
                            label = "stats_axis_fg_$label",
                        )
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        var tapPulse by remember { mutableStateOf(false) }
                        LaunchedEffect(tapPulse) {
                            if (tapPulse) {
                                delay(85L)
                                tapPulse = false
                            }
                        }
                        Box(
                            modifier = Modifier
                                .expressivePressScale(
                                    isPressed = pressed || tapPulse,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(shape)
                                .background(bg)
                                .clickable(interactionSource = interaction, indication = null) {
                                    tapPulse = true
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    selectedAxis = axis
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = fg,
                            )
                        }
                    }
                }
            }
        }

        // Horizontal segmented mode switcher: Boxplot / Histogram
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val modes = listOf(
                StatsChartMode.BOXPLOT to stringResource(R.string.stats_chart_boxplot),
                StatsChartMode.HISTOGRAM to stringResource(R.string.stats_chart_histogram),
            )
            modes.forEachIndexed { idx, (mode, label) ->
                val selected = chartMode == mode
                val shape = if (idx == 0) {
                    RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp, topEnd = 5.dp, bottomEnd = 5.dp)
                } else {
                    RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 14.dp, bottomEnd = 14.dp)
                }
                val bg by animateColorAsState(
                    targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "stats_chart_mode_bg_$idx",
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "stats_chart_mode_fg_$idx",
                )
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                var tapPulse by remember { mutableStateOf(false) }
                LaunchedEffect(tapPulse) {
                    if (tapPulse) {
                        delay(85L)
                        tapPulse = false
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .expressivePressScale(
                            isPressed = pressed || tapPulse,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(shape)
                        .background(bg)
                        .clickable(interactionSource = interaction, indication = null) {
                            tapPulse = true
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            chartMode = mode
                        }
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Animated Canvas Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceContainerLowest)
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            AnimatedContent(
                targetState = chartMode,
                transitionSpec = {
                    val forward = targetState == StatsChartMode.HISTOGRAM
                    val dir = if (forward) 1 else -1
                    (
                        slideInHorizontally(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            initialOffsetX = { (it * 0.16f * dir).toInt() },
                        ) + fadeIn(tween(180))
                        ) togetherWith (
                        slideOutHorizontally(
                            animationSpec = tween(160, easing = FastOutSlowInEasing),
                            targetOffsetX = { (-it * 0.16f * dir).toInt() },
                        ) + fadeOut(tween(120))
                        )
                },
                label = "stats_chart_mode_content",
            ) { mode ->
                when (mode) {
                    StatsChartMode.BOXPLOT -> BoxplotCanvas(
                        stats = activeStats,
                        numberFormatStyle = prefs.numberFormatStyle,
                    )
                    StatsChartMode.HISTOGRAM -> HistogramCanvas(
                        values = activeValues,
                        numberFormatStyle = prefs.numberFormatStyle,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxplotCanvas(
    stats: DescriptiveStats,
    numberFormatStyle: NumberFormatStyle,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val span = (stats.max - stats.min).takeIf { it > 1e-12 } ?: 1.0
    fun norm(v: Double): Float = if (stats.max - stats.min <= 1e-12) {
        0.5f
    } else {
        ((v - stats.min) / span).toFloat().coerceIn(0f, 1f)
    }

    val animQ1 by animateFloatAsState(
        targetValue = norm(stats.q1),
        animationSpec = expressiveSpringSpec(dampingRatio = 0.78f),
        label = "boxplot_q1",
    )
    val animQ2 by animateFloatAsState(
        targetValue = norm(stats.q2),
        animationSpec = expressiveSpringSpec(dampingRatio = 0.78f),
        label = "boxplot_q2",
    )
    val animQ3 by animateFloatAsState(
        targetValue = norm(stats.q3),
        animationSpec = expressiveSpringSpec(dampingRatio = 0.78f),
        label = "boxplot_q3",
    )
    val animMean by animateFloatAsState(
        targetValue = norm(stats.mean),
        animationSpec = expressiveSpringSpec(dampingRatio = 0.78f),
        label = "boxplot_mean",
    )

    val labelColorArgb = colors.onSurfaceVariant.toArgb()
    val primaryColorArgb = colors.primary.toArgb()
    val textSizePx = with(density) { 10.5.dp.toPx() }
    val labelPaint = remember(labelColorArgb, textSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = labelColorArgb
            textSize = textSizePx
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val medianPaint = remember(primaryColorArgb, textSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = primaryColorArgb
            textSize = textSizePx
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    fun shortVal(v: Double): String {
        val raw = if (kotlin.math.abs(v - kotlin.math.round(v)) < 1e-6 && kotlin.math.abs(v) < 1e9) {
            kotlin.math.round(v).toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
        }
        return DisplayNumberFormatter.formatForDisplay(raw, numberFormatStyle)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
        ) {
            val padX = 22.dp.toPx()
            val trackW = (size.width - padX * 2f).coerceAtLeast(1f)
            val cy = size.height * 0.44f
            val boxH = 30.dp.toPx()
            val capH = 16.dp.toPx()

            fun xOf(f: Float): Float = padX + f * trackW

            val xMin = xOf(0f)
            val xMax = xOf(1f)
            val xQ1 = xOf(animQ1)
            val xQ2 = xOf(animQ2)
            val xQ3 = xOf(animQ3)
            val xMean = xOf(animMean)

            // Subtle axis rail
            drawLine(
                color = colors.outlineVariant.copy(alpha = 0.45f),
                start = Offset(xMin, cy),
                end = Offset(xMax, cy),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Whiskers (Min..Q1 and Q3..Max)
            drawLine(
                color = colors.primary.copy(alpha = 0.78f),
                start = Offset(xMin, cy),
                end = Offset(xQ1, cy),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = colors.primary.copy(alpha = 0.78f),
                start = Offset(xQ3, cy),
                end = Offset(xMax, cy),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // End caps (Min and Max)
            drawLine(
                color = colors.primary,
                start = Offset(xMin, cy - capH * 0.5f),
                end = Offset(xMin, cy + capH * 0.5f),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = colors.primary,
                start = Offset(xMax, cy - capH * 0.5f),
                end = Offset(xMax, cy + capH * 0.5f),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // IQR Box (Q1..Q3)
            val boxLeft = minOf(xQ1, xQ3)
            val boxW = max(4.dp.toPx(), kotlin.math.abs(xQ3 - xQ1))
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            drawRoundRect(
                color = colors.primaryContainer.copy(alpha = 0.85f),
                topLeft = Offset(boxLeft, cy - boxH * 0.5f),
                size = Size(boxW, boxH),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = colors.primary,
                topLeft = Offset(boxLeft, cy - boxH * 0.5f),
                size = Size(boxW, boxH),
                cornerRadius = radius,
                style = Stroke(width = 2.dp.toPx()),
            )

            // Median line (Q2)
            drawLine(
                color = colors.primary,
                start = Offset(xQ2, cy - boxH * 0.5f + 1.dp.toPx()),
                end = Offset(xQ2, cy + boxH * 0.5f - 1.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Mean indicator dot
            drawCircle(
                color = colors.tertiary,
                radius = 4.dp.toPx(),
                center = Offset(xMean, cy),
            )

            // Bottom tick labels (Min, Q2, Max) + Q1/Q3 top tags when spaced cleanly
            val bottomY = size.height - 4.dp.toPx()
            val topY = 12.dp.toPx()
            drawContext.canvas.nativeCanvas.drawText(shortVal(stats.min), xMin, bottomY, labelPaint)
            drawContext.canvas.nativeCanvas.drawText("Q2 ${shortVal(stats.q2)}", xQ2, bottomY, medianPaint)
            if (xMax - xMin > 40.dp.toPx()) {
                drawContext.canvas.nativeCanvas.drawText(shortVal(stats.max), xMax, bottomY, labelPaint)
            }
            if (xQ3 - xQ1 > 38.dp.toPx()) {
                drawContext.canvas.nativeCanvas.drawText("Q1 ${shortVal(stats.q1)}", xQ1, topY, labelPaint)
                drawContext.canvas.nativeCanvas.drawText("Q3 ${shortVal(stats.q3)}", xQ3, topY, labelPaint)
            }
        }
    }
}

@Composable
private fun HistogramCanvas(
    values: List<Double>,
    numberFormatStyle: NumberFormatStyle,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val bins = remember(values) { computeHistogramBins(values) }
    val maxCount = remember(bins) { (bins.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1) }

    var revealed by remember(values) { mutableStateOf(false) }
    LaunchedEffect(values) {
        revealed = false
        delay(20L)
        revealed = true
    }
    val barProgress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "histogram_bar_progress",
    )

    val labelColorArgb = colors.onSurfaceVariant.toArgb()
    val countColorArgb = colors.primary.toArgb()
    val textSizePx = with(density) { 10.dp.toPx() }
    val axisPaint = remember(labelColorArgb, textSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = labelColorArgb
            textSize = textSizePx
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val countPaint = remember(countColorArgb, textSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = countColorArgb
            textSize = textSizePx
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    fun shortVal(v: Double): String {
        val raw = if (kotlin.math.abs(v - kotlin.math.round(v)) < 1e-6 && kotlin.math.abs(v) < 1e9) {
            kotlin.math.round(v).toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", v).trimEnd('0').trimEnd('.')
        }
        return DisplayNumberFormatter.formatForDisplay(raw, numberFormatStyle)
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp),
    ) {
        if (bins.isEmpty()) return@Canvas
        val padX = 14.dp.toPx()
        val topPad = 16.dp.toPx()
        val bottomPad = 18.dp.toPx()
        val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val baseY = topPad + chartH
        val gap = 4.dp.toPx()
        val barW = ((chartW - gap * (bins.size - 1)) / bins.size.toFloat()).coerceAtLeast(6.dp.toPx())

        // Baseline
        drawLine(
            color = colors.outlineVariant.copy(alpha = 0.55f),
            start = Offset(padX, baseY),
            end = Offset(padX + chartW, baseY),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        bins.forEachIndexed { i, bin ->
            val left = padX + i * (barW + gap)
            val ratio = (bin.count.toFloat() / maxCount.toFloat()) * barProgress
            val h = (ratio * chartH).coerceAtLeast(if (bin.count > 0) 3.dp.toPx() else 0f)
            val isPeak = bin.count == maxCount
            if (h > 0f) {
                val top = baseY - h
                drawRoundRect(
                    color = if (isPeak) colors.primary else colors.primaryContainer,
                    topLeft = Offset(left, top),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                if (!isPeak) {
                    drawRoundRect(
                        color = colors.primary.copy(alpha = 0.55f),
                        topLeft = Offset(left, top),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                drawContext.canvas.nativeCanvas.drawText(
                    bin.count.toString(),
                    left + barW * 0.5f,
                    (top - 4.dp.toPx()).coerceAtLeast(10.dp.toPx()),
                    if (isPeak) countPaint else axisPaint,
                )
            }
        }

        // Min / Mid / Max labels along bottom axis
        val firstStart = bins.first().start
        val lastEnd = bins.last().end
        val midVal = 0.5 * (firstStart + lastEnd)
        val labelY = size.height - 3.dp.toPx()
        drawContext.canvas.nativeCanvas.drawText(shortVal(firstStart), padX + 8.dp.toPx(), labelY, axisPaint)
        drawContext.canvas.nativeCanvas.drawText(shortVal(midVal), padX + chartW * 0.5f, labelY, axisPaint)
        drawContext.canvas.nativeCanvas.drawText(shortVal(lastEnd), padX + chartW - 8.dp.toPx(), labelY, axisPaint)
    }
}
