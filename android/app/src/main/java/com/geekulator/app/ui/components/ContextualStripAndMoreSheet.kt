package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressivePressScale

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
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                visible = hasArgumentSlots,
                enter = fadeIn() + scaleIn(initialScale = 0.88f),
                exit = fadeOut() + scaleOut(targetScale = 0.88f),
            ) {
                ExpressiveStripChip(
                    label = nextSlotLabel,
                    contentDesc = nextSlotDesc,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onNextSlot,
                )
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
                        ExpressiveStripChip(
                            label = itemLabel,
                            contentDesc = itemLabel,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = { onInsertSymbol(item.insertToken) },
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
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = Modifier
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorizedSymbolExplorer(
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val sheetTitle = stringResource(R.string.more_sheet_title)
    val searchHint = stringResource(R.string.more_sheet_search_hint)

    val filteredItems = remember(selectedCategory, searchQuery) {
        val query = searchQuery.trim().lowercase()
        MathSymbolCatalog.allCatalogSymbols.filter { item ->
            val categoryMatch = selectedCategory == null || item.category == selectedCategory
            val queryMatch = query.isEmpty() ||
                item.label.lowercase().contains(query) ||
                item.insertToken.lowercase().contains(query) ||
                item.keywords.lowercase().contains(query)
            categoryMatch && queryMatch
        }
    }

    Column(modifier = modifier) {
        Text(
            text = sheetTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = searchHint,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            singleLine = true,
            shape = PillShape,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SymbolCategory.entries.forEach { category ->
                val isSelected = selectedCategory == category
                val categoryTitle = stringResource(category.titleRes)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedCategory = if (isSelected) null else category
                    },
                    label = {
                        Text(
                            text = categoryTitle,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filteredItems.forEach { item ->
                val symbolLabel = item.label
                ExpressiveStripChip(
                    label = symbolLabel,
                    contentDesc = symbolLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = { onInsertSymbol(item.insertToken) },
                )
            }
        }
    }
}
