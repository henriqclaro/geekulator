package com.geekulator.app.ui.features.graphing

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.geekulator.app.R
import com.geekulator.app.domain.model.PlotBatchResult
import com.geekulator.app.domain.model.Viewport2D
import com.geekulator.app.ui.features.calculator.PlottedPointItem
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Renders the current 2D graph state onto a high-resolution (1600×1200) PNG
 * respecting the active Material 3 color scheme, line styles, and derivative overlays,
 * then opens the Android share sheet via FileProvider.
 */
internal fun exportGraphToPngAndShare(
    context: Context,
    functions: List<String>,
    viewport: Viewport2D,
    batch: PlotBatchResult?,
    curveRowMapping: List<Int> = emptyList(),
    plottedPoints: Map<Int, PlottedPointItem> = emptyMap(),
    derivativeBatch: PlotBatchResult?,
    derivativeCurveMapping: List<Int>,
    hiddenCurves: Set<Int>,
    curveColorResolver: (Int) -> Color,
    curveLineStyleResolver: (Int) -> CurveLineStyle,
    trigPiGrid: Boolean,
    backgroundColor: Color,
    gridColor: Color,
    axisColor: Color,
    tickTextColor: Color,
    legendBgColor: Color,
    legendTextColor: Color,
): Boolean {
    val width = 1600
    val height = 1200
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // 1. Background fill
    canvas.drawColor(backgroundColor.toArgb())

    val xSpan = viewport.xMax - viewport.xMin
    val ySpan = viewport.yMax - viewport.yMin
    if (xSpan <= 0.0 || ySpan <= 0.0) {
        bitmap.recycle()
        return false
    }

    fun toX(wx: Double): Float = (((wx - viewport.xMin) / xSpan) * width).toFloat()
    fun toY(wy: Double): Float = (((viewport.yMax - wy) / ySpan) * height).toFloat()

    // 2. Grid & Ticks
    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gridColor.toArgb()
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = axisColor.toArgb()
        strokeWidth = 3.2f
        style = Paint.Style.STROKE
    }
    val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tickTextColor.toArgb()
        textSize = 26f
        typeface = Typeface.MONOSPACE
    }

    val xStep = if (trigPiGrid) nicePiGridStep(xSpan / 6.0) else niceExportGridStep(xSpan / 6.0)
    val yStep = niceExportGridStep(ySpan / 6.0)
    val zeroX = toX(0.0)
    val zeroY = toY(0.0)
    val xLabelY = (zeroY + tickPaint.textSize + 10f).coerceIn(48f, height - 18f)
    val yLabelX = (zeroX + 12f).coerceIn(18f, width - 96f)

    var gx = ((viewport.xMin / xStep).toInt() - 1) * xStep
    var guard = 0
    while (gx <= viewport.xMax + xStep && guard < 40) {
        val sx = toX(gx)
        if (sx in 0f..width.toFloat()) {
            canvas.drawLine(sx, 0f, sx, height.toFloat(), gridPaint)
            if (abs(gx) > xStep * 1e-3 && sx in 32f..(width - 32f)) {
                val label = if (trigPiGrid) formatPiTick(gx) else formatAxisTick(gx, xStep)
                val tw = tickPaint.measureText(label)
                canvas.drawText(
                    label,
                    (sx - tw * 0.5f).coerceIn(10f, width - tw - 10f),
                    xLabelY,
                    tickPaint,
                )
            }
        }
        gx += xStep
        guard++
    }

    var gy = ((viewport.yMin / yStep).toInt() - 1) * yStep
    guard = 0
    while (gy <= viewport.yMax + yStep && guard < 40) {
        val sy = toY(gy)
        if (sy in 0f..height.toFloat()) {
            canvas.drawLine(0f, sy, width.toFloat(), sy, gridPaint)
            if (abs(gy) > yStep * 1e-3 && sy in 32f..(height - 32f)) {
                val label = formatAxisTick(gy, yStep)
                canvas.drawText(label, yLabelX, sy + tickPaint.textSize * 0.35f, tickPaint)
            }
        }
        gy += yStep
        guard++
    }

    if (zeroX in 0f..width.toFloat()) {
        canvas.drawLine(zeroX, 0f, zeroX, height.toFloat(), axisPaint)
    }
    if (zeroY in 0f..height.toFloat()) {
        canvas.drawLine(0f, zeroY, width.toFloat(), zeroY, axisPaint)
    }

    // 3. Derivative overlay curves (drawn underneath primary curves)
    if (derivativeBatch != null) {
        derivativeBatch.curves.forEachIndexed { dIdx, dCurve ->
            val parentIdx = derivativeCurveMapping.getOrNull(dIdx) ?: return@forEachIndexed
            if (parentIdx in hiddenCurves) return@forEachIndexed
            val baseColor = curveColorResolver(parentIdx)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = baseColor.copy(alpha = 0.58f).toArgb()
                strokeWidth = 4.2f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
            }
            for (seg in dCurve.segments) {
                if (seg.points.size < 2) continue
                val path = Path()
                seg.points.forEachIndexed { i, pt ->
                    val sx = toX(pt.x)
                    val sy = toY(pt.y).coerceIn(-height * 2f, height * 3f)
                    if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                }
                canvas.drawPath(path, paint)
            }
        }
    }

    // 4. Primary curves
    if (batch != null) {
        batch.curves.forEachIndexed { cIdx, curve ->
            val idx = curveRowMapping.getOrElse(cIdx) { cIdx }
            if (idx in hiddenCurves) return@forEachIndexed
            val curveColor = curveColorResolver(idx)
            val lineStyle = curveLineStyleResolver(idx)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = curveColor.toArgb()
                strokeWidth = 6f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                pathEffect = when (lineStyle) {
                    CurveLineStyle.SOLID -> null
                    CurveLineStyle.DASHED -> DashPathEffect(floatArrayOf(22f, 14f), 0f)
                    CurveLineStyle.DOTTED -> DashPathEffect(floatArrayOf(4f, 16f), 0f)
                }
            }
            for (seg in curve.segments) {
                if (seg.points.size < 2) continue
                val path = Path()
                seg.points.forEachIndexed { i, pt ->
                    val sx = toX(pt.x)
                    val sy = toY(pt.y).coerceIn(-height * 2f, height * 3f)
                    if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                }
                canvas.drawPath(path, paint)
            }
        }
    }

    // 4B. Plotted Points
    if (plottedPoints.isNotEmpty()) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = backgroundColor.toArgb()
            style = Paint.Style.FILL
        }
        val ptPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for ((rowIdx, pt) in plottedPoints) {
            if (rowIdx in hiddenCurves || pt.error != null || !pt.x.isFinite() || !pt.y.isFinite()) continue
            val sx = toX(pt.x)
            val sy = toY(pt.y)
            if (sx !in -32f..(width + 32f) || sy !in -32f..(height + 32f)) continue
            ptPaint.color = curveColorResolver(rowIdx).toArgb()
            canvas.drawCircle(sx, sy, 15f, haloPaint)
            canvas.drawCircle(sx, sy, 10f, ptPaint)
            val label = "(${formatAxisTick(pt.x, xStep * 0.1)}, ${formatAxisTick(pt.y, yStep * 0.1)})"
            canvas.drawText(label, sx + 18f, sy - 12f, tickPaint)
        }
    }

    // 5. Compact legend card (top-left) for visible curves & points
    val legendItems = functions.mapIndexedNotNull { idx, fn ->
        if (idx in hiddenCurves || fn.isBlank()) null else idx to fn.trim()
    }
    if (legendItems.isNotEmpty()) {
        val legendTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = legendTextColor.toArgb()
            textSize = 28f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val rowHeight = 42f
        val padH = 24f
        val padV = 18f
        var fnOrd = 0
        var ptOrd = 0
        val labels = legendItems.map { (idx, fn) ->
            if (parseGraphPointSyntax(fn) != null) {
                ptOrd++
                idx to "P$ptOrd = $fn"
            } else {
                fnOrd++
                val hasDeriv = idx in derivativeCurveMapping
                val suffix = if (hasDeriv) "  (f')" else ""
                idx to "f$fnOrd(x) = $fn$suffix"
            }
        }
        val maxTextWidth = labels.maxOf { legendTextPaint.measureText(it.second) }
        val boxWidth = (maxTextWidth + padH * 2f + 34f).coerceAtMost(width * 0.6f)
        val boxHeight = labels.size * rowHeight + padV * 2f
        val boxRect = RectF(28f, 28f, 28f + boxWidth, 28f + boxHeight)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = legendBgColor.copy(alpha = 0.88f).toArgb()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(boxRect, 24f, 24f, bgPaint)
        labels.forEachIndexed { row, (idx, text) ->
            val cy = 28f + padV + row * rowHeight + rowHeight * 0.5f
            dotPaint.color = curveColorResolver(idx).toArgb()
            canvas.drawCircle(28f + padH + 8f, cy, 8f, dotPaint)
            canvas.drawText(
                text,
                28f + padH + 28f,
                cy + legendTextPaint.textSize * 0.35f,
                legendTextPaint,
            )
        }
    }

    // 6. Save PNG to cacheDir/exports/ and launch share sheet
    return try {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Keep cache clean by removing older temporary PNGs
        exportDir.listFiles()?.forEach { old ->
            if (old.name.endsWith(".png")) old.delete()
        }
        val outFile = File(exportDir, "geekulator_graph_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            shareIntent,
            context.getString(R.string.graph_export_png),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Exception) {
        if (!bitmap.isRecycled) bitmap.recycle()
        false
    }
}

private fun niceExportGridStep(roughStep: Double): Double {
    if (!roughStep.isFinite() || roughStep <= 0.0) return 1.0
    val exp = floor(log10(roughStep))
    val base = 10.0.pow(exp)
    val fraction = roughStep / base
    val nice = when {
        fraction <= 1.2 -> 1.0
        fraction <= 2.5 -> 2.0
        fraction <= 6.0 -> 5.0
        else -> 10.0
    }
    return nice * base
}
