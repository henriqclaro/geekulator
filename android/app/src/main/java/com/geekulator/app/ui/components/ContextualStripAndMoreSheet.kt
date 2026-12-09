package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.ui.features.calculator.KeypadContext
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.SheetModalShape
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import kotlinx.coroutines.launch

@Composable
fun ContextualFunctionStrip(
    keypadContext: KeypadContext = KeypadContext.SCIENTIFIC,
    hasArgumentSlots: Boolean,
    onNextSlot: () -> Unit,
    onInsertSymbol: (String) -> Unit,
    onOpenMoreSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nextSlotLabel = stringResource(R.string.action_next_slot)
    val nextSlotDesc = stringResource(R.string.cd_next_slot)
    val moreLabel = stringResource(R.string.action_more_symbols)
    val moreDesc = stringResource(R.string.cd_more_symbols)
    val stripItems = remember(keypadContext) { MathSymbolCatalog.contextualItemsFor(keypadContext) }

    val stripScrollState = rememberScrollState()
    val carouselViewport = rememberCarouselViewportState()
    val scope = rememberCoroutineScope()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .carouselViewport(carouselViewport)
                .clip(PillShape)
                .horizontalScroll(stripScrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = hasArgumentSlots,
                transitionSpec = { expressiveContentTransform() },
                label = "next_slot_chip",
            ) { showNextSlot ->
                if (showNextSlot) {
                    ExpressiveStripChip(
                        label = nextSlotLabel,
                        contentDesc = nextSlotDesc,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = {
                            scope.launch { carouselViewport.centerItem(stripScrollState, "next_slot") }
                            onNextSlot()
                        },
                        modifier = Modifier.carouselEdgeItem(
                            stripScrollState,
                            carouselViewport,
                            itemKey = "next_slot",
                        ),
                    )
                }
            }

            AnimatedContent(
                targetState = stripItems,
                transitionSpec = {
                    (fadeIn(tween(160)) + slideInHorizontally(tween(180)) { it / 12 }) togetherWith
                        (fadeOut(tween(110)) + slideOutHorizontally(tween(120)) { -it / 12 })
                },
                label = "contextual_strip_items",
            ) { activeItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    activeItems.forEach { item ->
                        val itemLabel = item.label
                        val itemKey = "${keypadContext.name}_${item.label}"
                        ExpressiveStripChip(
                            label = itemLabel,
                            contentDesc = MathAccessibility.speakableSymbol(itemLabel),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                scope.launch { carouselViewport.centerItem(stripScrollState, itemKey) }
                                onInsertSymbol(item.insertToken)
                            },
                            modifier = Modifier.carouselEdgeItem(
                                stripScrollState,
                                carouselViewport,
                                itemKey = itemKey,
                            ),
                        )
                    }
                }
            }
        }

        // Gboard-style `...` (More) button with expressive press bounce and accent container
        ExpressiveStripChip(
            label = moreLabel,
            contentDesc = moreDesc,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onOpenMoreSheet,
        )
    }
}

@Composable
private fun ExpressiveStripChip(
    label: String,
    contentDesc: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 38.dp)
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = PillShape,
                containerColor = containerColor,
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.22f,
            )
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                if (prefs.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .padding(horizontal = 15.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoreSymbolsBottomSheet(
    onInsertSymbol: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        CategorizedSymbolExplorer(
            onInsertSymbol = { token ->
                onInsertSymbol(token)
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun PersistentScientificSidePanel(
    onInsertSymbol: (String) -> Unit,
    hasArgumentSlots: Boolean,
    onNextSlot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalUserThemePreferences.current
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .expressiveContainer(
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                drawBorder = prefs.showKeyBorders,
            ),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            if (hasArgumentSlots) {
                val nextSlotText = stringResource(R.string.action_next_slot)
                FilledTonalButton(
                    onClick = onNextSlot,
                    shape = PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Text(
                        text = nextSlotText,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            CategorizedSymbolExplorer(
                onInsertSymbol = onInsertSymbol,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
