package com.geekulator.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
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

// Calibrated Spring Physics from DESIGN.md §4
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
