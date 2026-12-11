package com.geekulator.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Crisp geometric Material 3 Expressive vector icons (eliminating bitmap emojis and thin text glyphs).
 */
object GeekulatorIcons {

    val History: ImageVector by lazy {
        ImageVector.Builder(
            name = "History",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f)
                curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f)
                curveTo(9.1f, 20.5f, 6.5f, 19.0f, 5.0f, 16.7f)
                moveTo(3.5f, 7.5f)
                lineTo(3.5f, 12f)
                lineTo(8.0f, 12f)
                moveTo(12f, 7.5f)
                lineTo(12f, 12.2f)
                lineTo(15.4f, 14.2f)
            }
        }.build()
    }

    val Variables: ImageVector by lazy {
        ImageVector.Builder(
            name = "Variables",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Italic mathematical f(x) hook + cross + x
                moveTo(10.5f, 5.5f)
                curveTo(8.8f, 5.5f, 8.2f, 6.6f, 7.8f, 9.0f)
                lineTo(6.5f, 17.0f)
                curveTo(6.1f, 18.4f, 5.3f, 19.0f, 4.2f, 19.0f)
                moveTo(5.2f, 11.0f)
                lineTo(10.0f, 11.0f)
                moveTo(13.5f, 10.5f)
                lineTo(19.2f, 17.5f)
                moveTo(19.2f, 10.5f)
                lineTo(13.5f, 17.5f)
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder(
            name = "Settings",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Expressive tuning sliders
                moveTo(4f, 7f)
                lineTo(10f, 7f)
                moveTo(14f, 7f)
                lineTo(20f, 7f)
                moveTo(12f, 4.8f)
                curveTo(13.2f, 4.8f, 14.2f, 5.8f, 14.2f, 7f)
                curveTo(14.2f, 8.2f, 13.2f, 9.2f, 12f, 9.2f)
                curveTo(10.8f, 9.2f, 9.8f, 8.2f, 9.8f, 7f)
                curveTo(9.8f, 5.8f, 10.8f, 4.8f, 12f, 4.8f)

                moveTo(4f, 17f)
                lineTo(8f, 17f)
                moveTo(12f, 17f)
                lineTo(20f, 17f)
                moveTo(10f, 14.8f)
                curveTo(11.2f, 14.8f, 12.2f, 15.8f, 12.2f, 17f)
                curveTo(12.2f, 18.2f, 11.2f, 19.2f, 10f, 19.2f)
                curveTo(8.8f, 19.2f, 7.8f, 18.2f, 7.8f, 17f)
                curveTo(7.8f, 15.8f, 8.8f, 14.8f, 10f, 14.8f)
            }
        }.build()
    }

    val Backspace: ImageVector by lazy {
        ImageVector.Builder(
            name = "Backspace",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20f, 6f)
                lineTo(9.2f, 6f)
                lineTo(3.8f, 12f)
                lineTo(9.2f, 18f)
                lineTo(20f, 18f)
                close()
                moveTo(11.8f, 9.5f)
                lineTo(16.8f, 14.5f)
                moveTo(16.8f, 9.5f)
                lineTo(11.8f, 14.5f)
            }
        }.build()
    }

    val Expression: ImageVector by lazy {
        ImageVector.Builder(
            name = "Expression",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18f, 5f)
                lineTo(6.5f, 5f)
                lineTo(13.2f, 12f)
                lineTo(6.5f, 19f)
                lineTo(18f, 19f)
            }
        }.build()
    }

    val Graphing: ImageVector by lazy {
        ImageVector.Builder(
            name = "Graphing",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 4.5f)
                lineTo(4f, 19.5f)
                lineTo(20f, 19.5f)
                moveTo(6.5f, 15.5f)
                curveTo(9.0f, 8.0f, 11.5f, 8.0f, 13.5f, 12.5f)
                curveTo(15.5f, 17.0f, 17.5f, 11.0f, 19.5f, 6.5f)
            }
        }.build()
    }

    val Matrix: ImageVector by lazy {
        ImageVector.Builder(
            name = "Matrix",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.5f, 4.5f)
                lineTo(4.5f, 4.5f)
                lineTo(4.5f, 19.5f)
                lineTo(7.5f, 19.5f)
                moveTo(16.5f, 4.5f)
                lineTo(19.5f, 4.5f)
                lineTo(19.5f, 19.5f)
                lineTo(16.5f, 19.5f)
                moveTo(9.5f, 9f)
                lineTo(9.6f, 9f)
                moveTo(14.5f, 9f)
                lineTo(14.6f, 9f)
                moveTo(9.5f, 15f)
                lineTo(9.6f, 15f)
                moveTo(14.5f, 15f)
                lineTo(14.6f, 15f)
            }
        }.build()
    }

    val Statistics: ImageVector by lazy {
        ImageVector.Builder(
            name = "Statistics",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 19f)
                lineTo(6f, 13f)
                moveTo(12f, 19f)
                lineTo(12f, 6f)
                moveTo(18f, 19f)
                lineTo(18f, 10f)
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector.Builder(
            name = "Check",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 12.5f)
                lineTo(10f, 17.5f)
                lineTo(19.5f, 7f)
            }
        }.build()
    }

    val ChevronUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronUp",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                // Mathematically centered around Y = 12f (spans 9.25f .. 14.75f)
                moveTo(6.5f, 14.75f)
                lineTo(12f, 9.25f)
                lineTo(17.5f, 14.75f)
            }
        }.build()
    }

    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronDown",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                // Mathematically centered around Y = 12f (spans 9.25f .. 14.75f)
                moveTo(6.5f, 9.25f)
                lineTo(12f, 14.75f)
                lineTo(17.5f, 9.25f)
            }
        }.build()
    }

    val Converter: ImageVector by lazy {
        ImageVector.Builder(
            name = "Converter",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 8.5f)
                lineTo(19f, 8.5f)
                moveTo(15.5f, 5f)
                lineTo(19f, 8.5f)
                lineTo(15.5f, 12f)
                moveTo(19f, 15.5f)
                lineTo(5f, 15.5f)
                moveTo(8.5f, 12f)
                lineTo(5f, 15.5f)
                lineTo(8.5f, 19f)
            }
        }.build()
    }

    val SwapVertical: ImageVector by lazy {
        ImageVector.Builder(
            name = "SwapVertical",
            defaultWidth = 22.dp,
            defaultHeight = 22.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.5f, 4.5f)
                lineTo(8.5f, 19.5f)
                moveTo(5f, 8f)
                lineTo(8.5f, 4.5f)
                lineTo(12f, 8f)
                moveTo(15.5f, 19.5f)
                lineTo(15.5f, 4.5f)
                moveTo(12f, 16f)
                lineTo(15.5f, 19.5f)
                lineTo(19f, 16f)
            }
        }.build()
    }

    val SendToExpression: ImageVector by lazy {
        ImageVector.Builder(
            name = "SendToExpression",
            defaultWidth = 22.dp,
            defaultHeight = 22.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 19f)
                lineTo(19f, 5f)
                moveTo(10.5f, 5f)
                lineTo(19f, 5f)
                lineTo(19f, 13.5f)
            }
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder(
            name = "Search",
            defaultWidth = 22.dp,
            defaultHeight = 22.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11f, 4.5f)
                curveTo(14.6f, 4.5f, 17.5f, 7.4f, 17.5f, 11f)
                curveTo(17.5f, 14.6f, 14.6f, 17.5f, 11f, 17.5f)
                curveTo(7.4f, 17.5f, 4.5f, 14.6f, 4.5f, 11f)
                curveTo(4.5f, 7.4f, 7.4f, 4.5f, 11f, 4.5f)
                moveTo(15.8f, 15.8f)
                lineTo(20f, 20f)
            }
        }.build()
    }

    val Formulas: ImageVector by lazy {
        ImageVector.Builder(
            name = "Formulas",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Clean open formula reference book with sigma/equation lines
                moveTo(4f, 5.5f)
                curveTo(6.5f, 4.5f, 9.5f, 4.5f, 12f, 6f)
                curveTo(14.5f, 4.5f, 17.5f, 4.5f, 20f, 5.5f)
                lineTo(20f, 18.5f)
                curveTo(17.5f, 17.5f, 14.5f, 17.5f, 12f, 19f)
                curveTo(9.5f, 17.5f, 6.5f, 17.5f, 4f, 18.5f)
                close()
                moveTo(12f, 6f)
                lineTo(12f, 19f)
                moveTo(6.8f, 9.5f)
                lineTo(9.4f, 9.5f)
                moveTo(6.8f, 13f)
                lineTo(9.4f, 13f)
                moveTo(14.6f, 10.2f)
                lineTo(17.2f, 10.2f)
                moveTo(14.6f, 13f)
                lineTo(17.2f, 13f)
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowBack",
            defaultWidth = 22.dp,
            defaultHeight = 22.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19f, 12f)
                lineTo(5f, 12f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
        }.build()
    }

    val DragHandle: ImageVector by lazy {
        ImageVector.Builder(
            name = "DragHandle",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 9f)
                lineTo(19f, 9f)
                moveTo(5f, 15f)
                lineTo(19f, 15f)
            }
        }.build()
    }

    val Undo: ImageVector by lazy {
        ImageVector.Builder(
            name = "Undo",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 7f)
                lineTo(4.5f, 11.5f)
                lineTo(9f, 16f)
                moveTo(5f, 11.5f)
                lineTo(14.5f, 11.5f)
                curveTo(17.5f, 11.5f, 19.5f, 13.5f, 19.5f, 16f)
                curveTo(19.5f, 17.7f, 18.4f, 19f, 16.5f, 19.5f)
            }
        }.build()
    }

    val Redo: ImageVector by lazy {
        ImageVector.Builder(
            name = "Redo",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15f, 7f)
                lineTo(19.5f, 11.5f)
                lineTo(15f, 16f)
                moveTo(19f, 11.5f)
                lineTo(9.5f, 11.5f)
                curveTo(6.5f, 11.5f, 4.5f, 13.5f, 4.5f, 16f)
                curveTo(4.5f, 17.7f, 5.6f, 19f, 7.5f, 19.5f)
            }
        }.build()
    }

    val ContentCopy: ImageVector by lazy {
        ImageVector.Builder(
            name = "ContentCopy",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 9f)
                lineTo(19f, 9f)
                lineTo(19f, 20f)
                lineTo(9f, 20f)
                close()
                moveTo(15f, 9f)
                lineTo(15f, 5f)
                lineTo(5f, 5f)
                lineTo(5f, 16f)
                lineTo(9f, 16f)
            }
        }.build()
    }

    val ContentPaste: ImageVector by lazy {
        ImageVector.Builder(
            name = "ContentPaste",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 4.5f)
                lineTo(15f, 4.5f)
                lineTo(15f, 7.5f)
                lineTo(9f, 7.5f)
                close()
                moveTo(9f, 6f)
                lineTo(6f, 6f)
                lineTo(6f, 20f)
                lineTo(18f, 20f)
                lineTo(18f, 6f)
                lineTo(15f, 6f)
            }
        }.build()
    }

    val Pin: ImageVector by lazy {
        ImageVector.Builder(
            name = "Pin",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.5f, 4.5f)
                lineTo(19.5f, 9.5f)
                moveTo(15.5f, 5.5f)
                lineTo(11f, 10f)
                lineTo(7.5f, 10.5f)
                lineTo(13.5f, 16.5f)
                lineTo(14f, 13f)
                lineTo(18.5f, 8.5f)
                moveTo(10.5f, 13.5f)
                lineTo(5f, 19f)
            }
        }.build()
    }

    val Delete: ImageVector by lazy {
        ImageVector.Builder(
            name = "Delete",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 7f)
                lineTo(19f, 7f)
                moveTo(9.5f, 7f)
                lineTo(9.5f, 4.8f)
                lineTo(14.5f, 4.8f)
                lineTo(14.5f, 7f)
                moveTo(7f, 7f)
                lineTo(8f, 19.5f)
                lineTo(16f, 19.5f)
                lineTo(17f, 7f)
                moveTo(10.5f, 11f)
                lineTo(10.5f, 16f)
                moveTo(13.5f, 11f)
                lineTo(13.5f, 16f)
            }
        }.build()
    }

    val StarOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "StarOutline",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.6f)
                lineTo(14.6f, 8.9f)
                lineTo(20.4f, 9.7f)
                lineTo(16.2f, 13.8f)
                lineTo(17.2f, 19.6f)
                lineTo(12f, 16.9f)
                lineTo(6.8f, 19.6f)
                lineTo(7.8f, 13.8f)
                lineTo(3.6f, 9.7f)
                lineTo(9.4f, 8.9f)
                close()
            }
        }.build()
    }

    val StarFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "StarFilled",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.White),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.6f)
                lineTo(14.6f, 8.9f)
                lineTo(20.4f, 9.7f)
                lineTo(16.2f, 13.8f)
                lineTo(17.2f, 19.6f)
                lineTo(12f, 16.9f)
                lineTo(6.8f, 19.6f)
                lineTo(7.8f, 13.8f)
                lineTo(3.6f, 9.7f)
                lineTo(9.4f, 8.9f)
                close()
            }
        }.build()
    }

    val ExportBackup: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExportBackup",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 15.5f)
                lineTo(12f, 4.5f)
                moveTo(8f, 8.5f)
                lineTo(12f, 4.5f)
                lineTo(16f, 8.5f)
                moveTo(5f, 15f)
                lineTo(5f, 19f)
                lineTo(19f, 19f)
                lineTo(19f, 15f)
            }
        }.build()
    }

    val ImportBackup: ImageVector by lazy {
        ImageVector.Builder(
            name = "ImportBackup",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4.5f)
                lineTo(12f, 15.5f)
                moveTo(8f, 11.5f)
                lineTo(12f, 15.5f)
                lineTo(16f, 11.5f)
                moveTo(5f, 15f)
                lineTo(5f, 19f)
                lineTo(19f, 19f)
                lineTo(19f, 15f)
            }
        }.build()
    }
    val GitHub: ImageVector by lazy {
        ImageVector.Builder(
            name = "GitHub",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(12f, 2.2f)
                curveTo(6.48f, 2.2f, 2f, 6.68f, 2f, 12.2f)
                curveTo(2f, 16.62f, 4.87f, 20.37f, 8.84f, 21.7f)
                curveTo(9.34f, 21.79f, 9.52f, 21.48f, 9.52f, 21.22f)
                curveTo(9.52f, 20.98f, 9.51f, 20.19f, 9.51f, 19.35f)
                curveTo(7f, 19.81f, 6.35f, 18.74f, 6.15f, 18.18f)
                curveTo(6.04f, 17.89f, 5.55f, 17f, 5.13f, 16.76f)
                curveTo(4.78f, 16.57f, 4.28f, 16.11f, 5.12f, 16.1f)
                curveTo(5.91f, 16.09f, 6.47f, 16.82f, 6.66f, 17.13f)
                curveTo(7.56f, 18.64f, 9f, 18.21f, 9.57f, 17.95f)
                curveTo(9.66f, 17.3f, 9.92f, 16.86f, 10.21f, 16.61f)
                curveTo(7.99f, 16.36f, 5.66f, 15.5f, 5.66f, 11.67f)
                curveTo(5.66f, 10.58f, 6.05f, 9.68f, 6.69f, 8.98f)
                curveTo(6.59f, 8.73f, 6.24f, 7.7f, 6.79f, 6.32f)
                curveTo(6.79f, 6.32f, 7.63f, 6.05f, 9.54f, 7.34f)
                curveTo(10.34f, 7.12f, 11.19f, 7.01f, 12.04f, 7.01f)
                curveTo(12.89f, 7.01f, 13.74f, 7.12f, 14.54f, 7.34f)
                curveTo(16.45f, 6.04f, 17.29f, 6.32f, 17.29f, 6.32f)
                curveTo(17.84f, 7.7f, 17.49f, 8.73f, 17.39f, 8.98f)
                curveTo(18.03f, 9.68f, 18.42f, 10.57f, 18.42f, 11.67f)
                curveTo(18.42f, 15.51f, 16.08f, 16.36f, 13.85f, 16.61f)
                curveTo(14.21f, 16.92f, 14.53f, 17.52f, 14.53f, 18.46f)
                curveTo(14.53f, 19.8f, 14.52f, 20.88f, 14.52f, 21.22f)
                curveTo(14.52f, 21.48f, 14.7f, 21.8f, 15.2f, 21.7f)
                curveTo(19.15f, 20.37f, 22f, 16.61f, 22f, 12.2f)
                curveTo(22f, 6.68f, 17.52f, 2.2f, 12f, 2.2f)
                close()
            }
        }.build()
    }

    val OpenInNew: ImageVector by lazy {
        ImageVector.Builder(
            name = "OpenInNew",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14f, 4f)
                lineTo(20f, 4f)
                lineTo(20f, 10f)
                moveTo(20f, 4f)
                lineTo(10f, 14f)
                moveTo(18f, 13f)
                lineTo(18f, 18.5f)
                curveTo(18f, 19.3f, 17.3f, 20f, 16.5f, 20f)
                lineTo(5.5f, 20f)
                curveTo(4.7f, 20f, 4f, 19.3f, 4f, 18.5f)
                lineTo(4f, 7.5f)
                curveTo(4f, 6.7f, 4.7f, 6f, 5.5f, 6f)
                lineTo(11f, 6f)
            }
        }.build()
    }

    val SystemUpdate: ImageVector by lazy {
        ImageVector.Builder(
            name = "SystemUpdate",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4f)
                lineTo(12f, 15f)
                moveTo(8f, 11.5f)
                lineTo(12f, 15.5f)
                lineTo(16f, 11.5f)
                moveTo(4.5f, 16.5f)
                lineTo(4.5f, 18.5f)
                curveTo(4.5f, 19.3f, 5.2f, 20f, 6f, 20f)
                lineTo(18f, 20f)
                curveTo(18.8f, 20f, 19.5f, 19.3f, 19.5f, 18.5f)
                lineTo(19.5f, 16.5f)
            }
        }.build()
    }
    val SendToInput: ImageVector by lazy {
        ImageVector.Builder(
            name = "SendToInput",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Upward-left curved/straight send arrow into input line
                moveTo(12f, 19f)
                lineTo(12f, 6f)
                moveTo(6.5f, 11.5f)
                lineTo(12f, 6f)
                lineTo(17.5f, 11.5f)
                moveTo(5.5f, 4f)
                lineTo(18.5f, 4f)
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder(
            name = "Close",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }

    val Add: ImageVector by lazy {
        ImageVector.Builder(
            name = "Add",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }.build()
    }

    val Edit: ImageVector by lazy {
        ImageVector.Builder(
            name = "Edit",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.5f, 3.5f)
                lineTo(20.5f, 7.5f)
                lineTo(8f, 20f)
                lineTo(4f, 20f)
                lineTo(4f, 16f)
                close()
                moveTo(13.5f, 6.5f)
                lineTo(17.5f, 10.5f)
            }
        }.build()
    }

    val Gear: ImageVector by lazy {
        ImageVector.Builder(
            name = "Gear",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Exact symmetric center circle at (12, 12), r = 3.0
                val cx = 12f
                val cy = 12f
                val rHole = 3.0f
                val k = 0.5522848f * rHole
                moveTo(cx, cy - rHole)
                curveTo(cx + k, cy - rHole, cx + rHole, cy - k, cx + rHole, cy)
                curveTo(cx + rHole, cy + k, cx + k, cy + rHole, cx, cy + rHole)
                curveTo(cx - k, cy + rHole, cx - rHole, cy + k, cx - rHole, cy)
                curveTo(cx - rHole, cy - k, cx - k, cy - rHole, cx, cy - rHole)
                close()

                // Exact 6-tooth symmetric gear centered at (12, 12)
                val rIn = 6.4f
                val rOut = 9.0f
                fun px(r: Float, deg: Double): Float = cx + r * kotlin.math.cos(Math.toRadians(deg)).toFloat()
                fun py(r: Float, deg: Double): Float = cy + r * kotlin.math.sin(Math.toRadians(deg)).toFloat()

                for (i in 0 until 6) {
                    val base = i * 60.0 - 90.0
                    val x0 = px(rIn, base - 17.0)
                    val y0 = py(rIn, base - 17.0)
                    if (i == 0) moveTo(x0, y0) else lineTo(x0, y0)
                    lineTo(px(rOut, base - 11.0), py(rOut, base - 11.0))
                    lineTo(px(rOut, base + 11.0), py(rOut, base + 11.0))
                    lineTo(px(rIn, base + 17.0), py(rIn, base + 17.0))
                }
                close()
            }
        }.build()
    }

    val CustomFormulas: ImageVector by lazy {
        ImageVector.Builder(
            name = "CustomFormulas",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Clean user silhouette (head + shoulders) for user-created formulas filter
                moveTo(12f, 4.5f)
                curveTo(14.07f, 4.5f, 15.75f, 6.18f, 15.75f, 8.25f)
                curveTo(15.75f, 10.32f, 14.07f, 12f, 12f, 12f)
                curveTo(9.93f, 12f, 8.25f, 10.32f, 8.25f, 8.25f)
                curveTo(8.25f, 6.18f, 9.93f, 4.5f, 12f, 4.5f)
                close()
                moveTo(5.25f, 19.5f)
                curveTo(5.25f, 16.05f, 8.27f, 14.25f, 12f, 14.25f)
                curveTo(15.73f, 14.25f, 18.75f, 16.05f, 18.75f, 19.5f)
            }
        }.build()
    }
}

/**
 * Tonal squircle icon container inspired by T8RIN/ImageToolbox (`IconShapeContainer.kt`).
 */
@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    size: Dp = 38.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(13.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
