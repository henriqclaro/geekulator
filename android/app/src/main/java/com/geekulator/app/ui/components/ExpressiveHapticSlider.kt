package com.geekulator.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.geekulator.app.domain.model.HapticStyle
import com.geekulator.app.ui.theme.ExpressiveHaptics
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import kotlin.math.abs

/**
 * Standard Material 3 Expressive slider for Geekulator.
 *
 * Features a spring-animated vertical pill thumb that expands on press/drag and emits
 * range-normalized tactile ticks ONLY during user interaction (never on programmatic updates).
 * All continuous sliders across the app should reuse this component per `DESIGN.md`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveHapticSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    hapticsEnabled: Boolean = LocalUserThemePreferences.current.hapticsEnabled,
    hapticStyle: HapticStyle = LocalUserThemePreferences.current.hapticStyle,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val hostView = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val thumbActive = enabled && (pressed || dragged)
    val thumbWidth by animateDpAsState(
        targetValue = if (thumbActive) 8.dp else 4.dp,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 460f,
        ),
        label = "expressive_slider_thumb_w",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (thumbActive) 34.dp else 26.dp,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 460f,
        ),
        label = "expressive_slider_thumb_h",
    )
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 1e-6f } ?: 1f
    fun toNormalizedPercent(v: Float): Int =
        (((v - valueRange.start) / span).coerceIn(0f, 1f) * 100f + 0.5f).toInt()

    var lastHapticPercent by remember(valueRange) {
        mutableIntStateOf(toNormalizedPercent(value))
    }

    Slider(
        value = value,
        enabled = enabled,
        onValueChange = { newVal ->
            onValueChange(newVal)
            val pct = toNormalizedPercent(newVal)
            if (abs(pct - lastHapticPercent) >= 2) {
                lastHapticPercent = pct
                ExpressiveHaptics.perform(
                    hostView,
                    hapticsEnabled,
                    hapticStyle,
                    ExpressiveHaptics.Event.SELECTION,
                )
            }
        },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        interactionSource = interactionSource,
        thumb = {
            Box(
                modifier = Modifier
                    .size(width = thumbWidth, height = thumbHeight)
                    .clip(CircleShape)
                    .background(
                        if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                    ),
            )
        },
        modifier = modifier,
    )
}
