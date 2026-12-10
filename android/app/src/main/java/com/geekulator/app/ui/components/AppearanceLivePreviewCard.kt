package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.MathVisualNode
import com.geekulator.app.domain.model.MathVisualTree
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.formulas.MathFormulaView
import com.geekulator.app.ui.theme.ExpressiveHaptics
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import kotlin.math.abs
import kotlinx.coroutines.delay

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
 * Reacts in real time with expressive morphing, neighbor ripple, animated LaTeX/font
 * transitions, border fade, key color layout, bounce physics, and haptics.
 */
@Composable
fun AppearanceLivePreviewCard(
    themePreferences: UserThemePreferences,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val hostView = LocalView.current
    val bounce = themePreferences.motionBounceMode
    val animatedRoundness by animateFloatAsState(
        targetValue = themePreferences.cornerRoundness,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "preview_roundness",
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (themePreferences.showKeyBorders) 1f else 0f,
        animationSpec = tween(180),
        label = "preview_border_alpha",
    )

    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    var previewReadout by remember { mutableStateOf("42.0") }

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

            // Mini 2D equation display (animates smoothly on LaTeX toggle, font change, and key taps)
            val formulaFontKey = (themePreferences.useLatexFontForFormulas ||
                themePreferences.fontFamily == AppFontFamily.COMPUTER_MODERN) to themePreferences.fontFamily
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(
                    targetState = formulaFontKey,
                    transitionSpec = {
                        (fadeIn(tween(200)) + scaleIn(
                            initialScale = 0.92f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                        )) togetherWith (fadeOut(tween(110)) + scaleOut(targetScale = 0.96f))
                    },
                    label = "preview_formula_font_transition",
                ) { (useLatex, font) ->
                    CompositionLocalProvider(
                        LocalUserThemePreferences provides themePreferences.copy(
                            useLatexFontForFormulas = useLatex,
                            fontFamily = font,
                        ),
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
                    }
                }

                AnimatedContent(
                    targetState = previewReadout,
                    transitionSpec = {
                        (fadeIn(tween(150)) + scaleIn(
                            initialScale = 0.88f,
                            transformOrigin = TransformOrigin(1f, 0.5f),
                            animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
                        )) togetherWith fadeOut(tween(90))
                    },
                    label = "preview_readout_anim",
                ) { readout ->
                    Text(
                        text = readout,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = scheme.primary,
                    )
                }
            }

            // 4 interactive morphing sample keys with real neighbor ripple & KeyColorLayout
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
                KeyColorLayout.MINIMAL -> scheme.primary
                KeyColorLayout.BALANCED -> scheme.primary
                KeyColorLayout.VIBRANT -> scheme.onTertiaryContainer
            }

            val keys = listOf(
                Triple("7", numericBg to scheme.onSurface, ExpressiveHaptics.Event.KEY_NUMERIC to "7"),
                Triple("×", operatorBg to operatorFg, ExpressiveHaptics.Event.KEY_OPERATOR to "7 ×"),
                Triple("π", contextualBg to contextualFg, ExpressiveHaptics.Event.KEY_OPERATOR to "7 × π"),
                Triple("=", scheme.primary to scheme.onPrimary, ExpressiveHaptics.Event.KEY_COMMIT to "21.99"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                keys.forEachIndexed { idx, (label, colorsPair, eventAndReadout) ->
                    val isNeighbor = themePreferences.neighborRippleEnabled &&
                        pressedIndex != null &&
                        pressedIndex != idx &&
                        abs(pressedIndex!! - idx) == 1
                    PreviewMorphingMiniKey(
                        label = label,
                        containerColor = colorsPair.first,
                        contentColor = colorsPair.second,
                        roundness = animatedRoundness,
                        borderAlpha = if (idx == 3) 0f else borderAlpha,
                        isCommit = idx == 3,
                        isNeighborPressed = isNeighbor,
                        bounce = bounce,
                        onPressedChange = { isDown ->
                            pressedIndex = when {
                                isDown -> idx
                                pressedIndex == idx -> null
                                else -> pressedIndex
                            }
                        },
                        onTap = {
                            ExpressiveHaptics.perform(
                                hostView,
                                themePreferences.hapticsEnabled,
                                themePreferences.hapticStyle,
                                eventAndReadout.first,
                            )
                            previewReadout = if (previewReadout == eventAndReadout.second) {
                                "42.0"
                            } else {
                                eventAndReadout.second
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewMorphingMiniKey(
    label: String,
    containerColor: Color,
    contentColor: Color,
    roundness: Float,
    borderAlpha: Float,
    isCommit: Boolean,
    isNeighborPressed: Boolean,
    bounce: MotionBounceMode,
    onPressedChange: (Boolean) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var tapPulse by remember { mutableStateOf(false) }
    val isActive = pressed || tapPulse

    LaunchedEffect(tapPulse) {
        if (tapPulse) {
            delay(90L)
            tapPulse = false
        }
    }

    LaunchedEffect(isActive) {
        onPressedChange(isActive)
    }

    val pressProgressState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = bounce.dampingRatio,
            stiffness = bounce.stiffness,
        ),
        label = "preview_key_press",
    )
    val neighborProgressState = animateFloatAsState(
        targetValue = if (isNeighborPressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 460f,
        ),
        label = "preview_key_neighbor",
    )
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

    val restRadiusFraction = (roundness * 0.46f).coerceIn(0.0046f, 0.46f)
    val targetPressedRadius = if (isCommit) 0.50f else (restRadiusFraction + 0.14f).coerceIn(0.08f, 0.50f)
    val outlineColor = scheme.outlineVariant.copy(alpha = 0.28f)
    val activeOutlineColor = scheme.primary.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .height(44.dp)
            .graphicsLayer {
                val p = pressProgressState.value.coerceIn(0f, 1f)
                val n = neighborProgressState.value.coerceIn(0f, 1f)
                val s = (1f - (1f - bounce.pressedScale) * p) * (1f - 0.022f * n)
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val minDim = minOf(size.width, size.height).coerceAtLeast(1f)
                val p = pressProgressState.value.coerceIn(0f, 1f)
                val n = neighborProgressState.value.coerceIn(0f, 1f)
                val radFrac = restRadiusFraction + (targetPressedRadius - restRadiusFraction) * p
                val radiusPx = (minDim * radFrac).coerceIn(0f, minDim / 2f)
                val corner = CornerRadius(radiusPx, radiusPx)
                val fill = lerp(animatedBg, scheme.primary, 0.24f * p + 0.08f * n)
                drawRoundRect(color = fill, cornerRadius = corner)

                val effectiveBorder = (borderAlpha + n * 0.35f).coerceIn(0f, 1f)
                if (effectiveBorder > 0.01f) {
                    val strokeColor = lerp(outlineColor, activeOutlineColor, (p + 0.4f * n).coerceIn(0f, 1f))
                        .copy(alpha = outlineColor.alpha * borderAlpha + 0.32f * n)
                    drawRoundRect(
                        color = strokeColor,
                        cornerRadius = corner,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapPulse = true
                    onTap()
                },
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
