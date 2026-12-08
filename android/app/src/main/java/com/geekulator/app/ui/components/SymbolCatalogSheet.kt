package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorizedSymbolExplorer(
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUnitPrefix by remember { mutableStateOf<SiUnitPrefix?>(null) }

    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val sheetTitle = stringResource(R.string.more_sheet_title)
    val searchHint = stringResource(R.string.more_sheet_search_hint)

    val query = searchQuery.trim().lowercase()

    val itemPlacementSpec = remember {
        spring<IntOffset>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )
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

        val categoryScrollState = rememberScrollState()
        val categoryCarouselViewport = rememberCarouselViewportState()
        val scope = rememberCoroutineScope()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .carouselViewport(categoryCarouselViewport)
                .clip(PillShape)
                .horizontalScroll(categoryScrollState),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SymbolCategory.entries.forEach { category ->
                val isSelected = selectedCategory == category
                val categoryTitle = stringResource(category.titleRes)
                CatalogCategoryFilterPill(
                    label = categoryTitle,
                    selected = isSelected,
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        scope.launch {
                            categoryCarouselViewport.centerItem(categoryScrollState, category)
                        }
                        selectedCategory = if (isSelected) null else category
                    },
                    modifier = Modifier.carouselEdgeItem(
                        categoryScrollState,
                        categoryCarouselViewport,
                        itemKey = category,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Stable vertical bounds prevent abrupt bottom-sheet height jumps when switching
        // between categories with different item counts or filtering via search.
        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 24 }) togetherWith
                    fadeOut(tween(110))
            },
            label = "catalog_category_transition",
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 560.dp)
                .clip(RoundedCornerShape(20.dp)),
        ) { targetCategory ->
            val sectionedItems = remember(targetCategory, query) {
                val filtered = MathSymbolCatalog.allCatalogSymbols.filter { item ->
                    val categoryMatch = targetCategory == null || item.category == targetCategory
                    val queryMatch = query.isEmpty() ||
                        item.label.lowercase().contains(query) ||
                        item.insertToken.lowercase().contains(query) ||
                        item.keywords.lowercase().contains(query) ||
                        (item.signature?.lowercase()?.contains(query) == true) ||
                        (item.exampleExpression?.lowercase()?.contains(query) == true)
                    categoryMatch && queryMatch
                }
                SymbolCategory.entries.mapNotNull { category ->
                    val items = filtered.filter { it.category == category }
                    if (items.isEmpty()) null else category to items
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sectionedItems.forEachIndexed { sectionIdx, (category, items) ->
                    val multiArgCards = items.filter { it.isMultiArgCard }
                    val elementaryPills = items.filter { !it.isMultiArgCard }

                    item(key = "header_${category.name}") {
                        val sectionHeader = stringResource(category.titleRes)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(180),
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = tween(120),
                                )
                                .padding(
                                    top = if (sectionIdx == 0) 2.dp else 10.dp,
                                    bottom = 2.dp,
                                    start = 2.dp,
                                    end = 2.dp,
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sectionHeader,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (category == SymbolCategory.UNITS) {
                                UnitPrefixSelectorDropdown(
                                    selectedPrefix = selectedUnitPrefix,
                                    onSelectPrefix = { selectedUnitPrefix = it },
                                )
                            }
                        }
                    }

                    if (multiArgCards.isNotEmpty()) {
                        itemsIndexed(
                            items = multiArgCards,
                            key = { _, item -> "card_${item.category.name}_${item.label}" },
                        ) { idx, item ->
                            CatalogMultiArgCard(
                                item = item,
                                index = idx,
                                totalCount = multiArgCards.size,
                                onInsertTemplate = { onInsertSymbol(item.insertToken) },
                                onInsertExample = { example -> onInsertSymbol(example) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(180),
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = tween(120),
                                ),
                            )
                        }
                    }

                    if (elementaryPills.isNotEmpty()) {
                        item(key = "pills_${category.name}") {
                            FlowRow(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = tween(180),
                                        placementSpec = itemPlacementSpec,
                                        fadeOutSpec = tween(120),
                                    )
                                    .fillMaxWidth()
                                    .padding(top = if (multiArgCards.isNotEmpty()) 4.dp else 0.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                elementaryPills.forEach { item ->
                                    val activePrefix = if (category == SymbolCategory.UNITS) {
                                        selectedUnitPrefix
                                    } else {
                                        null
                                    }
                                    val (displayLabel, effectiveToken) = item.withSiPrefix(activePrefix)
                                    val isPrefixed = activePrefix != null && item.acceptsSiPrefix
                                    CatalogElementaryPill(
                                        label = displayLabel,
                                        emphasized = isPrefixed,
                                        onClick = { onInsertSymbol(effectiveToken) },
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
private fun CatalogCategoryFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = tween(170),
        label = "catalog_cat_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = tween(170),
        label = "catalog_cat_fg",
    )

    Box(
        modifier = modifier
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bg)
            .semantics {
                role = Role.Tab
                contentDescription = label
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun UnitPrefixSelectorDropdown(
    selectedPrefix: SiUnitPrefix?,
    onSelectPrefix: (SiUnitPrefix?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val noneLabel = stringResource(R.string.catalog_unit_prefix_none)
    val valueText = if (selectedPrefix != null) {
        "${selectedPrefix.symbol} (${selectedPrefix.exponentLabel})"
    } else {
        noneLabel
    }
    val buttonLabel = stringResource(R.string.catalog_unit_prefix_button, valueText)
    val buttonDesc = stringResource(R.string.cd_catalog_unit_prefix_selector)
    val hasActivePrefix = selectedPrefix != null

    val bgColor by animateColorAsState(
        targetValue = if (hasActivePrefix) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(160),
        label = "unit_prefix_pill_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (hasActivePrefix) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(160),
        label = "unit_prefix_pill_fg",
    )
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "unit_prefix_chevron",
    )

    Box {
        Row(
            modifier = Modifier
                .expressivePressScale(
                    isPressed = pressed,
                    pressedScale = bounce.pressedScale,
                    dampingRatio = bounce.dampingRatio,
                    stiffness = bounce.stiffness,
                )
                .clip(PillShape)
                .background(bgColor)
                .semantics {
                    role = Role.DropdownList
                    contentDescription = buttonDesc
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                ) {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = buttonLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (hasActivePrefix) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = GeekulatorIcons.ChevronDown,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = chevronRot },
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            DropdownMenuItem(
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = noneLabel,
                            fontWeight = if (selectedPrefix == null) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selectedPrefix == null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "10⁰",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    expanded = false
                    onSelectPrefix(null)
                },
            )

            MathSymbolCatalog.siUnitPrefixes.forEach { prefix ->
                val isSelected = selectedPrefix == prefix
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${prefix.symbol}  ·  ${prefix.name}",
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = prefix.exponentLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    },
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        expanded = false
                        onSelectPrefix(prefix)
                    },
                )
            }
        }
    }
}

@Composable
private fun CatalogElementaryPill(
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val colors = MaterialTheme.colorScheme
    val pillBg by animateColorAsState(
        targetValue = if (emphasized) {
            androidx.compose.ui.graphics.lerp(
                colors.surfaceContainerHighest,
                colors.secondaryContainer,
                0.42f,
            )
        } else {
            colors.surfaceContainer
        },
        animationSpec = tween(160),
        label = "catalog_pill_bg",
    )
    val pillFg by animateColorAsState(
        targetValue = if (emphasized) {
            colors.onSecondaryContainer
        } else {
            colors.onSurface
        },
        animationSpec = tween(160),
        label = "catalog_pill_fg",
    )

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = PillShape,
                containerColor = pillBg,
                drawBorder = prefs.showKeyBorders || emphasized,
                borderAlpha = if (emphasized) 0.30f else 0.20f,
            )
            .semantics {
                role = Role.Button
                contentDescription = label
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = pillFg,
        )
    }
}

@Composable
private fun CatalogMultiArgCard(
    item: CatalogSymbolItem,
    index: Int,
    totalCount: Int,
    onInsertTemplate: () -> Unit,
    onInsertExample: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val cardInteraction = remember { MutableInteractionSource() }
    val cardPressed by cardInteraction.collectIsPressedAsState()
    val cardShape = ExpressiveShapeDefaults.byIndex(index = index, size = totalCount)

    val titleText = item.titleRes?.let { stringResource(it) } ?: item.label
    val descText = item.descRes?.let { stringResource(it) }
    val signatureText = item.signature ?: item.label

    Column(
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(
                isPressed = cardPressed,
                pressedScale = 0.985f,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = cardShape,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.18f,
            )
            .semantics {
                role = Role.Button
                contentDescription = titleText
            }
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
            ) {
                if (prefs.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onInsertTemplate()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = signatureText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }

        if (descText != null) {
            Text(
                text = descText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val example = item.exampleExpression
        if (example != null) {
            val exampleDesc = stringResource(R.string.cd_insert_example, example)
            val exampleInteraction = remember { MutableInteractionSource() }
            val examplePressed by exampleInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .sizeIn(minHeight = 36.dp)
                    .expressivePressScale(
                        isPressed = examplePressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .expressiveContainer(
                        shape = PillShape,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        drawBorder = false,
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = exampleDesc
                    }
                    .clickable(
                        interactionSource = exampleInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onInsertExample(example)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = example,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
