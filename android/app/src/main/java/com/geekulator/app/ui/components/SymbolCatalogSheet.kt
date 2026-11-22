package com.geekulator.app.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressivePressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorizedSymbolExplorer(
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val sheetTitle = stringResource(R.string.more_sheet_title)
    val searchHint = stringResource(R.string.more_sheet_search_hint)

    val sectionedItems = remember(selectedCategory, searchQuery) {
        val query = searchQuery.trim().lowercase()
        val filtered = MathSymbolCatalog.allCatalogSymbols.filter { item ->
            val categoryMatch = selectedCategory == null || item.category == selectedCategory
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

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            sectionedItems.forEach { (category, items) ->
                item(key = "section_${category.name}") {
                    CatalogCategorySection(
                        category = category,
                        items = items,
                        onInsertSymbol = onInsertSymbol,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogCategorySection(
    category: SymbolCategory,
    items: List<CatalogSymbolItem>,
    onInsertSymbol: (String) -> Unit,
) {
    val sectionHeader = stringResource(category.titleRes)
    val multiArgCards = remember(items) { items.filter { it.isMultiArgCard } }
    val elementaryPills = remember(items) { items.filter { !it.isMultiArgCard } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = sectionHeader,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )

        if (multiArgCards.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                multiArgCards.forEachIndexed { index, item ->
                    CatalogMultiArgCard(
                        item = item,
                        index = index,
                        totalCount = multiArgCards.size,
                        onInsertTemplate = { onInsertSymbol(item.insertToken) },
                        onInsertExample = { example -> onInsertSymbol(example) },
                    )
                }
            }
        }

        if (elementaryPills.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                elementaryPills.forEach { item ->
                    CatalogElementaryPill(
                        item = item,
                        onClick = { onInsertSymbol(item.insertToken) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogElementaryPill(
    item: CatalogSymbolItem,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val symbolLabel = item.label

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
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.20f,
            )
            .semantics {
                role = Role.Button
                contentDescription = symbolLabel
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
            text = symbolLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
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
        modifier = Modifier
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
