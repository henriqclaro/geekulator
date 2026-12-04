package com.geekulator.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.MathVisualNode
import com.geekulator.app.domain.model.MathVisualTree
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.formulas.MathFormulaView
import com.geekulator.app.ui.theme.ExpressiveHaptics
import com.geekulator.app.ui.theme.expressivePressScale

private val PreviewEquationTree = MathVisualTree(
    nodes = listOf(
        MathVisualNode.Identifier("E", null),
        MathVisualNode.Text(" = "),
        MathVisualNode.Identifier("m", null),
        MathVisualNode.Text("·"),
        MathVisualNode.Identifier("c", null),
        MathVisualNode.Text("2"),
        MathVisualNode.Power(base = 4, exponent = 5),
        MathVisualNode.Row(children = listOf(2, 3, 6)),
        MathVisualNode.Row(children = listOf(0, 1, 7)),
    ),
    root = 8,
)

/**
 * Interactive live preview card inside Settings -> Appearance & Typography.
 * Lets users see and feel palette, palette style, custom seed color, key color layout,
 * roundness, borders, bounce physics, haptics, app font, and LaTeX formula font in real time.
 */
@Composable
fun AppearanceLivePreviewCard(
    themePreferences: UserThemePreferences,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val hostView = LocalView.current
    val keyCornerPercent = (themePreferences.cornerRoundness * 46f).toInt().coerceIn(14, 50)
    val keyShape = RoundedCornerShape(percent = keyCornerPercent)
    val bounce = themePreferences.motionBounceMode

    Surface(
        shape = shape,
        color = scheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_live_preview_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.primary,
                )
                Text(
                    text = stringResource(R.string.settings_live_preview_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            // Mini 2D equation display (reacts live to app font, LaTeX toggle, and palette)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MathFormulaView(
                    tree = PreviewEquationTree,
                    fallbackText = "E = m·c²",
                    baseFontSize = 19.sp,
                    textColor = scheme.onSurface,
                    lhsAccentColor = scheme.primary,
                    highlightLhs = true,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "42.0",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = scheme.primary,
                )
            }

            // 4 interactive sample keys demonstrating KeyColorLayout, roundness, borders, bounce & haptics
            val layout = themePreferences.keyColorLayout
            val numericBg = when (layout) {
                KeyColorLayout.MINIMAL -> scheme.surfaceContainerHigh
                KeyColorLayout.BALANCED -> scheme.surfaceContainerHigh
                KeyColorLayout.VIBRANT -> lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.22f)
            }
            val operatorBg = when (layout) {
                KeyColorLayout.MINIMAL -> scheme.surfaceContainerHighest
                KeyColorLayout.BALANCED -> scheme.secondaryContainer
                KeyColorLayout.VIBRANT -> scheme.secondaryContainer
            }
            val operatorFg = when (layout) {
                KeyColorLayout.MINIMAL -> scheme.onSurface
                KeyColorLayout.BALANCED -> scheme.onSecondaryContainer
                KeyColorLayout.VIBRANT -> scheme.onSecondaryContainer
            }
            val contextualBg = when (layout) {
                KeyColorLayout.MINIMAL -> scheme.surfaceContainerHighest
                KeyColorLayout.BALANCED -> lerp(scheme.surfaceContainerHigh, scheme.tertiaryContainer, 0.46f)
                KeyColorLayout.VIBRANT -> scheme.tertiaryContainer
            }
            val contextualFg = when (layout) {
                KeyColorLayout.MINIMAL -> scheme.onSurfaceVariant
                KeyColorLayout.BALANCED -> scheme.primary
                KeyColorLayout.VIBRANT -> scheme.onTertiaryContainer
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewMiniKey(
                    label = "7",
                    containerColor = numericBg,
                    contentColor = scheme.onSurface,
                    shape = keyShape,
                    showBorder = themePreferences.showKeyBorders,
                    bounce = bounce,
                    onTap = {
                        ExpressiveHaptics.perform(
                            hostView,
                            themePreferences.hapticsEnabled,
                            themePreferences.hapticStyle,
                            ExpressiveHaptics.Event.KEY_NUMERIC,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                PreviewMiniKey(
                    label = "×",
                    containerColor = operatorBg,
                    contentColor = operatorFg,
                    shape = keyShape,
                    showBorder = themePreferences.showKeyBorders,
                    bounce = bounce,
                    onTap = {
                        ExpressiveHaptics.perform(
                            hostView,
                            themePreferences.hapticsEnabled,
                            themePreferences.hapticStyle,
                            ExpressiveHaptics.Event.KEY_OPERATOR,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                PreviewMiniKey(
                    label = "π",
                    containerColor = contextualBg,
                    contentColor = contextualFg,
                    shape = keyShape,
                    showBorder = themePreferences.showKeyBorders,
                    bounce = bounce,
                    onTap = {
                        ExpressiveHaptics.perform(
                            hostView,
                            themePreferences.hapticsEnabled,
                            themePreferences.hapticStyle,
                            ExpressiveHaptics.Event.KEY_OPERATOR,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                PreviewMiniKey(
                    label = "=",
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    shape = keyShape,
                    showBorder = false,
                    bounce = bounce,
                    onTap = {
                        ExpressiveHaptics.perform(
                            hostView,
                            themePreferences.hapticsEnabled,
                            themePreferences.hapticStyle,
                            ExpressiveHaptics.Event.KEY_COMMIT,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PreviewMiniKey(
    label: String,
    containerColor: Color,
    contentColor: Color,
    shape: RoundedCornerShape,
    showBorder: Boolean,
    bounce: com.geekulator.app.domain.model.MotionBounceMode,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animatedBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(180),
        label = "preview_key_bg",
    )
    val animatedFg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(180),
        label = "preview_key_fg",
    )

    Box(
        modifier = modifier
            .height(42.dp)
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(shape)
            .background(animatedBg)
            .then(
                if (showBorder) {
                    Modifier.border(
                        width = 1.dp,
                        color = scheme.outlineVariant.copy(alpha = 0.28f),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onTap,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = animatedFg,
        )
    }
}
