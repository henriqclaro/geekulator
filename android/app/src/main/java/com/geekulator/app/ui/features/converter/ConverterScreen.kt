package com.geekulator.app.ui.features.converter

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.geekulator.app.R
import com.geekulator.app.domain.model.ConvertedUnitItem
import com.geekulator.app.domain.model.FavoriteConversionPair
import com.geekulator.app.domain.model.UnitCategory
import com.geekulator.app.ui.components.CursorEditableMathText
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.KeyActionType
import com.geekulator.app.ui.components.KeyToneRole
import com.geekulator.app.ui.components.KeypadKeySpec
import com.geekulator.app.ui.components.MorphingExpressiveKey
import com.geekulator.app.ui.components.WorkspaceSettingsButton
import com.geekulator.app.ui.features.calculator.ConverterUiState
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.SheetModalShape
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import com.geekulator.app.ui.theme.verticalCarouselEdgeItem
import kotlinx.coroutines.launch

private enum class UnitPickerTarget {
    NONE,
    FROM,
    TO,
    CATEGORY,
}

@Composable
fun ConverterScreen(
    state: ConverterUiState,
    onSelectCategory: (UnitCategory) -> Unit,
    onSelectFromUnit: (String) -> Unit,
    onSelectToUnit: (String) -> Unit,
    onSwapUnits: () -> Unit,
    onInputToken: (String) -> Unit,
    onCursorChanged: (Int) -> Unit = {},
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onToggleSign: () -> Unit,
    onSendToExpression: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    onToggleFavorite: () -> Unit = {},
    onApplyFavorite: (FavoriteConversionPair) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboard.current
    val bounce = prefs.motionBounceMode

    var pickerTarget by remember { mutableStateOf(UnitPickerTarget.NONE) }
    var isKeypadExpanded by rememberSaveable { mutableStateOf(true) }
    var swapRotationTarget by remember { mutableFloatStateOf(0f) }
    val swapRotation by animateFloatAsState(
        targetValue = swapRotationTarget,
        animationSpec = expressiveSpringSpec(),
        label = "converter_swap_rotation",
    )
    val keypadChevronRotation by animateFloatAsState(
        targetValue = if (isKeypadExpanded) 0f else 180f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "converter_keypad_chevron_rot",
    )
    val density = LocalDensity.current
    val dragThresholdPx = remember(density) { with(density) { 18.dp.toPx() } }
    var handleDragSum by remember { mutableFloatStateOf(0f) }

    val fromItem = remember(state.items, state.fromUnitId) {
        state.items.firstOrNull { it.unitId == state.fromUnitId } ?: state.items.firstOrNull()
    }
    val toItem = remember(state.items, state.toUnitId) {
        state.items.firstOrNull { it.unitId == state.toUnitId }
            ?: state.items.getOrNull(1)
            ?: state.items.firstOrNull()
    }

    val fromFormatted = DisplayNumberFormatter.formatForDisplay(
        state.inputText.ifEmpty { "0" },
        prefs.numberFormatStyle,
    )
    val toFormatted = DisplayNumberFormatter.formatForDisplay(
        toItem?.formattedValue ?: "0",
        prefs.numberFormatStyle,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row matching 2D Graphing & Formulas (Title + Settings button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.nav_converter),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )
            WorkspaceSettingsButton(onOpenSettings = onOpenSettings)
        }

        // 1. Top Category Pill Strip + Searchable Picker + Favorites Strip (tight wrapper prevents 8dp snap on exit)
        val categoryScrollState = rememberScrollState()
        val categoryCarouselViewport = rememberCarouselViewportState()
        val scope = rememberCoroutineScope()
        var renderedFavorites by remember { mutableStateOf(state.favoritePairs) }
        if (state.favoritePairs.isNotEmpty()) {
            renderedFavorites = state.favoritePairs
        }

        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .carouselViewport(categoryCarouselViewport)
                    .clip(PillShape)
                    .horizontalScroll(categoryScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnitCategory.entries.forEach { cat ->
                    val isSelected = cat == state.category
                    val catTitle = stringResource(cat.titleRes)
                    ConverterCategoryPill(
                        label = catTitle,
                        selected = isSelected,
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            scope.launch {
                                categoryCarouselViewport.centerItem(categoryScrollState, cat)
                            }
                            onSelectCategory(cat)
                        },
                        modifier = Modifier.carouselEdgeItem(
                            categoryScrollState,
                            categoryCarouselViewport,
                            itemKey = cat,
                        ),
                    )
                }
            }

            val searchDesc = stringResource(R.string.cd_converter_search)
            val searchInteraction = remember { MutableInteractionSource() }
            val searchPressed by searchInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .expressivePressScale(
                        isPressed = searchPressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .expressiveContainer(
                        shape = CircleShape,
                        containerColor = colors.secondaryContainer,
                        drawBorder = prefs.showKeyBorders,
                        borderAlpha = 0.22f,
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = searchDesc
                    }
                    .clickable(
                        interactionSource = searchInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        pickerTarget = UnitPickerTarget.CATEGORY
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = GeekulatorIcons.Search,
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }

            // Animated Favorite Star toggle for the active unit pair
            val currentPair = remember(state.category, state.fromUnitId, state.toUnitId) {
                FavoriteConversionPair(state.category, state.fromUnitId, state.toUnitId)
            }
            val isFavorite = currentPair in state.favoritePairs
            val favDesc = stringResource(
                if (isFavorite) R.string.cd_converter_unfavorite else R.string.cd_converter_favorite,
            )
            val favBg by animateColorAsState(
                targetValue = if (isFavorite) colors.tertiaryContainer else colors.surfaceContainerHigh,
                animationSpec = tween(180),
                label = "converter_fav_bg",
            )
            val favTint by animateColorAsState(
                targetValue = if (isFavorite) colors.onTertiaryContainer else colors.onSurfaceVariant,
                animationSpec = tween(180),
                label = "converter_fav_tint",
            )
            val favScale by animateFloatAsState(
                targetValue = if (isFavorite) 1.08f else 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                label = "converter_fav_scale",
            )
            val favInteraction = remember { MutableInteractionSource() }
            val favPressed by favInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .expressivePressScale(
                        isPressed = favPressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .expressiveContainer(
                        shape = CircleShape,
                        containerColor = favBg,
                        drawBorder = prefs.showKeyBorders,
                        borderAlpha = 0.22f,
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = favDesc
                    }
                    .clickable(
                        interactionSource = favInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleFavorite()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isFavorite) GeekulatorIcons.StarFilled else GeekulatorIcons.StarOutline,
                    contentDescription = null,
                    tint = favTint,
                    modifier = Modifier
                        .size(19.dp)
                        .graphicsLayer {
                            scaleX = favScale
                            scaleY = favScale
                        },
                )
            }
        }

        // 1B. Favorite Conversion Pairs quick-access strip (owns its top padding so exit shrinks smoothly to 0px)
        AnimatedVisibility(
            visible = state.favoritePairs.isNotEmpty(),
            enter = expandVertically(
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(180)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(tween(140)),
        ) {
            val favScrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(PillShape)
                    .horizontalScroll(favScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                renderedFavorites.forEach { pair ->
                    val isActive = pair.category == state.category &&
                        pair.fromUnitId == state.fromUnitId &&
                        pair.toUnitId == state.toUnitId
                    val pillBg by animateColorAsState(
                        targetValue = if (isActive) {
                            colors.tertiaryContainer
                        } else {
                            colors.surfaceContainerHigh
                        },
                        animationSpec = tween(170),
                        label = "fav_chip_bg",
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (isActive) {
                            colors.onTertiaryContainer
                        } else {
                            colors.onSurfaceVariant
                        },
                        animationSpec = tween(170),
                        label = "fav_chip_fg",
                    )
                    val chipInteraction = remember { MutableInteractionSource() }
                    val chipPressed by chipInteraction.collectIsPressedAsState()
                    Row(
                        modifier = Modifier
                            .expressivePressScale(
                                isPressed = chipPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(PillShape)
                            .background(pillBg)
                            .clickable(
                                interactionSource = chipInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onApplyFavorite(pair)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = GeekulatorIcons.StarFilled,
                            contentDescription = null,
                            tint = pillFg,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "${pair.fromUnitId} → ${pair.toUnitId}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = pillFg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        }

        // 2. Dual Conversion Cards (From & To) with Overlapping 180° Rotating Swap Button
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val editableFromText = if (prefs.numberFormatStyle ==
                    com.geekulator.app.domain.model.NumberFormatStyle.COMMA_DECIMAL
                ) {
                    state.inputText.replace('.', ',')
                } else {
                    state.inputText
                }
                ConverterValueCard(
                    roleLabel = stringResource(R.string.converter_from_label),
                    unitSymbol = fromItem?.symbol ?: state.fromUnitId,
                    displayValue = if (isKeypadExpanded) editableFromText else fromFormatted,
                    emphasized = false,
                    editable = true,
                    cursorPosition = state.inputCursor,
                    focused = isKeypadExpanded,
                    onCursorChange = { pos ->
                        if (!isKeypadExpanded) isKeypadExpanded = true
                        onCursorChanged(pos)
                    },
                    onPickUnit = { pickerTarget = UnitPickerTarget.FROM },
                    onTapCard = {
                        if (!isKeypadExpanded) isKeypadExpanded = true
                    },
                )

                ConverterValueCard(
                    roleLabel = stringResource(R.string.converter_to_label),
                    unitSymbol = toItem?.symbol ?: state.toUnitId,
                    displayValue = toFormatted,
                    emphasized = true,
                    onPickUnit = { pickerTarget = UnitPickerTarget.TO },
                    onTapCard = {},
                )
            }

            // Overlapping circular secondaryContainer Swap button rotating 180° via expressiveSpringSpec()
            val swapDesc = stringResource(R.string.cd_converter_swap)
            val swapInteraction = remember { MutableInteractionSource() }
            val swapPressed by swapInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .zIndex(2f)
                    .size(44.dp)
                    .expressivePressScale(
                        isPressed = swapPressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .expressiveContainer(
                        shape = CircleShape,
                        containerColor = colors.secondaryContainer,
                        drawBorder = true,
                        borderAlpha = 0.35f,
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = swapDesc
                    }
                    .clickable(
                        interactionSource = swapInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        swapRotationTarget += 180f
                        onSwapUnits()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = GeekulatorIcons.SwapVertical,
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = swapRotation },
                )
            }
        }

        // 3. Live "All Units" Comparison List with Positional Grouped Shapes (expands smoothly when keypad retracts)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.converter_all_units_heading),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            val allUnitsListState = rememberLazyListState()

            LazyColumn(
                state = allUnitsListState,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp)),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(
                    items = state.items,
                    key = { _, item -> item.unitId },
                ) { index, item ->
                    val isTarget = item.unitId == state.toUnitId
                    val rowShape = ExpressiveShapeDefaults.byIndex(
                        index = index,
                        size = state.items.size,
                        outerCorner = 20.dp,
                        innerCorner = 6.dp,
                    )
                    val formattedVal = DisplayNumberFormatter.formatForDisplay(
                        item.formattedValue,
                        prefs.numberFormatStyle,
                    )
                    val rowBg by animateColorAsState(
                        targetValue = if (isTarget) {
                            colors.primaryContainer.copy(alpha = 0.72f)
                        } else {
                            colors.surfaceContainerLow
                        },
                        animationSpec = tween(170),
                        label = "conv_row_bg",
                    )
                    val symbolColor by animateColorAsState(
                        targetValue = if (isTarget) colors.onPrimaryContainer else colors.primary,
                        animationSpec = tween(170),
                        label = "conv_row_sym_fg",
                    )
                    val valueColor by animateColorAsState(
                        targetValue = if (isTarget) colors.onPrimaryContainer else colors.onSurface,
                        animationSpec = tween(170),
                        label = "conv_row_val_fg",
                    )
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .verticalCarouselEdgeItem(allUnitsListState, index)
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(rowBg)
                            .clickable {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch {
                                    clipboard.setClipEntry(
                                        ClipEntry(
                                            ClipData.newPlainText("converted_value", item.formattedValue),
                                        ),
                                    )
                                }
                                onSelectToUnit(item.unitId)
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.symbol,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = symbolColor,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formattedVal,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isTarget) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = valueColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // 4. Minimalist Retract / Expand Keypad Handle + Collapsible 4x4 Numeric Keypad
        val toggleKeypadDesc = if (isKeypadExpanded) {
            stringResource(R.string.cd_converter_collapse_keypad)
        } else {
            stringResource(R.string.cd_converter_expand_keypad)
        }
        val handleInteraction = remember { MutableInteractionSource() }
        val handlePressed by handleInteraction.collectIsPressedAsState()

        // Zero spacedBy on this Column: spacing lives INSIDE AnimatedVisibility so the handle pill
        // never jumps downward on the final frame of shrinkVertically.
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .expressivePressScale(
                        isPressed = handlePressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    )
                    .clip(PillShape)
                    .background(colors.surfaceContainerHigh)
                    .semantics {
                        role = Role.Button
                        contentDescription = toggleKeypadDesc
                    }
                    .clickable(
                        interactionSource = handleInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        isKeypadExpanded = !isKeypadExpanded
                    }
                    .pointerInput(isKeypadExpanded, prefs.hapticsEnabled) {
                        detectVerticalDragGestures(
                            onDragStart = { handleDragSum = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                handleDragSum += dragAmount
                                if (handleDragSum >= dragThresholdPx && isKeypadExpanded) {
                                    change.consume()
                                    isKeypadExpanded = false
                                    handleDragSum = 0f
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                } else if (handleDragSum <= -dragThresholdPx && !isKeypadExpanded) {
                                    change.consume()
                                    isKeypadExpanded = true
                                    handleDragSum = 0f
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                }
                            },
                        )
                    }
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 22.dp, height = 3.dp)
                            .clip(CircleShape)
                            .background(colors.onSurfaceVariant.copy(alpha = 0.45f)),
                    )
                    Icon(
                        imageVector = GeekulatorIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(15.dp)
                            .graphicsLayer { rotationZ = keypadChevronRotation },
                    )
                }
            }

            AnimatedVisibility(
                visible = isKeypadExpanded,
                enter = fadeIn(tween(150)) + expandVertically(
                    expandFrom = Alignment.Bottom,
                    clip = false,
                    animationSpec = spring<IntSize>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ),
                exit = fadeOut(tween(110)) + shrinkVertically(
                    shrinkTowards = Alignment.Bottom,
                    clip = false,
                    animationSpec = spring<IntSize>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ConverterNumericKeypad(
                        onInputToken = onInputToken,
                        onBackspace = onBackspace,
                        onClear = onClear,
                        onToggleSign = onToggleSign,
                        onSendToExpression = {
                            val targetToken = toItem?.exprToken ?: fromItem?.exprToken ?: ""
                            val targetVal = toItem?.formattedValue ?: state.inputText
                            if (targetToken.isNotEmpty()) {
                                onSendToExpression(targetVal, targetToken)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(256.dp)
                            .clip(RoundedCornerShape(24.dp)),
                    )
                }
            }
        }
    }

    if (pickerTarget != UnitPickerTarget.NONE) {
        ConverterSearchSheet(
            target = pickerTarget,
            activeCategory = state.category,
            items = state.items,
            onSelectCategory = { cat ->
                onSelectCategory(cat)
                pickerTarget = UnitPickerTarget.NONE
            },
            onSelectUnit = { unitId ->
                when (pickerTarget) {
                    UnitPickerTarget.FROM -> onSelectFromUnit(unitId)
                    UnitPickerTarget.TO -> onSelectToUnit(unitId)
                    else -> Unit
                }
                pickerTarget = UnitPickerTarget.NONE
            },
            onDismiss = { pickerTarget = UnitPickerTarget.NONE },
        )
    }
}

@Composable
private fun ConverterValueCard(
    roleLabel: String,
    unitSymbol: String,
    displayValue: String,
    emphasized: Boolean,
    onPickUnit: () -> Unit,
    onTapCard: () -> Unit,
    editable: Boolean = false,
    cursorPosition: Int = displayValue.length,
    focused: Boolean = false,
    onCursorChange: (Int) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val cardShape = RoundedCornerShape(24.dp)
    val unitInteraction = remember { MutableInteractionSource() }
    val unitPressed by unitInteraction.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .expressiveContainer(
                shape = cardShape,
                containerColor = if (emphasized) {
                    colors.surfaceContainer
                } else {
                    colors.surfaceContainerLow
                },
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.24f,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTapCard,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = roleLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .expressivePressScale(
                        isPressed = unitPressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .clip(PillShape)
                    .background(
                        if (emphasized) colors.primaryContainer else colors.surfaceContainerHigh,
                    )
                    .clickable(
                        interactionSource = unitInteraction,
                        indication = null,
                        onClick = onPickUnit,
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(
                    targetState = unitSymbol,
                    transitionSpec = { expressiveContentTransform() },
                    label = "converter_unit_pill_anim",
                ) { sym ->
                    Text(
                        text = sym,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (emphasized) colors.onPrimaryContainer else colors.onSurface,
                    )
                }
                Icon(
                    imageVector = GeekulatorIcons.ChevronDown,
                    contentDescription = null,
                    tint = if (emphasized) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        if (editable) {
            CursorEditableMathText(
                text = displayValue,
                cursorPosition = cursorPosition,
                onCursorChange = onCursorChange,
                focused = focused,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTapContainer = onTapCard,
                modifier = Modifier.weight(1f),
            )
        } else {
            AnimatedContent(
                targetState = displayValue,
                transitionSpec = { expressiveContentTransform() },
                label = "converter_card_value",
                modifier = Modifier.weight(1f),
            ) { targetVal ->
                SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = targetVal,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (emphasized) colors.primary else colors.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConverterCategoryPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = tween(170),
        label = "conv_cat_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = tween(170),
        label = "conv_cat_fg",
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
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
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
private fun ConverterNumericKeypad(
    onInputToken: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onToggleSign: () -> Unit,
    onSendToExpression: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val sendDesc = stringResource(R.string.cd_converter_send_expression)

    val decimalGlyph = if (
        prefs.numberFormatStyle == com.geekulator.app.domain.model.NumberFormatStyle.COMMA_DECIMAL
    ) {
        ","
    } else {
        "."
    }
    val rows = remember(decimalGlyph) {
        listOf(
            listOf(
                KeypadKeySpec("c7", "7", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c8", "8", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c9", "9", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec(
                    id = "c_bs",
                    primaryGlyph = "⌫",
                    toneRole = KeyToneRole.UTILITY,
                    actionType = KeyActionType.BACKSPACE,
                    contentDescRes = R.string.cd_key_backspace,
                ),
            ),
            listOf(
                KeypadKeySpec("c4", "4", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c5", "5", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c6", "6", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec(
                    id = "c_clr",
                    primaryGlyph = "C",
                    toneRole = KeyToneRole.UTILITY,
                    actionType = KeyActionType.CLEAR,
                    contentDescRes = R.string.cd_key_clear,
                ),
            ),
            listOf(
                KeypadKeySpec("c1", "1", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c2", "2", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c3", "3", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec(
                    id = "c_sign",
                    primaryGlyph = "±",
                    toneRole = KeyToneRole.OPERATOR,
                    contentDescRes = R.string.cd_converter_toggle_sign,
                ),
            ),
            listOf(
                KeypadKeySpec("c0", "0", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c_dot", decimalGlyph, primaryInsert = ".", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c_00", "00", toneRole = KeyToneRole.NUMERIC),
                KeypadKeySpec("c_send", "", toneRole = KeyToneRole.COMMIT),
            ),
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            rows.forEach { rowSpecs ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    rowSpecs.forEach { spec ->
                        if (spec.id == "c_send") {
                            val sendInteraction = remember { MutableInteractionSource() }
                            val sendPressed by sendInteraction.collectIsPressedAsState()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .expressivePressScale(
                                        isPressed = sendPressed,
                                        pressedScale = bounce.pressedScale,
                                        dampingRatio = bounce.dampingRatio,
                                        stiffness = bounce.stiffness,
                                    )
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colors.primary)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = sendDesc
                                    }
                                    .clickable(
                                        interactionSource = sendInteraction,
                                        indication = null,
                                    ) {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                        }
                                        onSendToExpression()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.SendToExpression,
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        } else {
                            MorphingExpressiveKey(
                                spec = spec,
                                onPrimaryClick = {
                                    when (spec.id) {
                                        "c_bs" -> onBackspace()
                                        "c_clr" -> onClear()
                                        "c_sign" -> onToggleSign()
                                        else -> onInputToken(spec.primaryInsert)
                                    }
                                },
                                onSecondarySwipe = {},
                                onSelectVariant = {},
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val CONVERTER_CATEGORY_UNIT_TOKENS: Map<UnitCategory, List<String>> = mapOf(
    UnitCategory.DIGITAL_STORAGE to listOf(
        "bit", "b", "B", "byte", "KB", "KiB", "MB", "MiB", "GB", "GiB", "TB", "TiB", "PB", "PiB",
    ),
    UnitCategory.DATA_TRANSFER_RATE to listOf(
        "bps", "Kbps", "Mbps", "Gbps", "Tbps", "B/s", "KB/s", "MB/s", "GB/s", "MiB/s", "GiB/s",
    ),
    UnitCategory.LENGTH to listOf(
        "nm", "µm", "mm", "cm", "m", "km", "in", "inch", "ft", "yd", "mi", "nmi", "ly", "au",
    ),
    UnitCategory.MASS to listOf(
        "µg", "mg", "g", "kg", "t", "ton", "oz", "lb", "st",
    ),
    UnitCategory.TIME to listOf(
        "ns", "µs", "ms", "s", "min", "h", "d", "day", "wk", "mo", "yr",
    ),
    UnitCategory.FREQUENCY to listOf(
        "Hz", "kHz", "MHz", "GHz", "THz", "rpm", "rad/s",
    ),
    UnitCategory.AREA to listOf(
        "mm²", "mm2", "cm²", "cm2", "m²", "m2", "km²", "km2", "ha", "in²", "ft²", "yd²", "ac", "mi²",
    ),
    UnitCategory.VOLUME to listOf(
        "mm³", "cm³", "m³", "mL", "cL", "dL", "L", "tsp", "tbsp", "fl oz", "cup", "pt", "qt", "gal",
    ),
    UnitCategory.SPEED to listOf(
        "m/s", "km/h", "mph", "ft/s", "kn", "knot", "mach", "c",
    ),
    UnitCategory.TEMPERATURE to listOf(
        "°C", "C", "celsius", "°F", "F", "fahrenheit", "K", "kelvin", "°R", "rankine",
    ),
    UnitCategory.PRESSURE to listOf(
        "Pa", "hPa", "kPa", "MPa", "bar", "mbar", "atm", "psi", "torr", "mmHg",
    ),
    UnitCategory.ENERGY to listOf(
        "J", "kJ", "MJ", "GJ", "cal", "kcal", "Wh", "kWh", "MWh", "eV", "keV", "MeV", "BTU", "erg",
    ),
    UnitCategory.POWER to listOf(
        "mW", "W", "kW", "MW", "GW", "hp", "cv", "BTU/h",
    ),
    UnitCategory.FORCE to listOf(
        "N", "kN", "MN", "dyn", "lbf", "kgf",
    ),
    UnitCategory.ANGLE to listOf(
        "deg", "°", "rad", "grad", "arcmin", "arcsec", "turn", "rev",
    ),
    UnitCategory.FUEL_ECONOMY to listOf(
        "km/L", "L/100km", "mpg", "mpg US", "mpg UK",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConverterSearchSheet(
    target: UnitPickerTarget,
    activeCategory: UnitCategory,
    items: List<ConvertedUnitItem>,
    onSelectCategory: (UnitCategory) -> Unit,
    onSelectUnit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val sheetTitle = if (target == UnitPickerTarget.CATEGORY) {
        stringResource(R.string.converter_pick_category_title)
    } else {
        stringResource(R.string.converter_pick_unit_title)
    }
    val searchHint = stringResource(R.string.converter_search_hint)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = colors.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = sheetTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(text = searchHint) },
                singleLine = true,
                shape = PillShape,
                modifier = Modifier.fillMaxWidth(),
            )

            val q = query.trim().lowercase()
            if (target == UnitPickerTarget.CATEGORY) {
                val categoryEntries = UnitCategory.entries.map { cat ->
                    val label = stringResource(cat.titleRes)
                    val unitTokens = CONVERTER_CATEGORY_UNIT_TOKENS[cat].orEmpty()
                    val matchedUnits = if (q.isNotEmpty()) {
                        unitTokens.filter { it.lowercase().contains(q) }.take(3)
                    } else {
                        emptyList()
                    }
                    Triple(cat, label, matchedUnits)
                }
                val filteredCategories = categoryEntries.filter { (_, label, matchedUnits) ->
                    q.isEmpty() || label.lowercase().contains(q) || matchedUnits.isNotEmpty()
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(
                        items = filteredCategories,
                        key = { _, (cat, _, _) -> cat.name },
                    ) { idx, (cat, catLabel, matchedUnits) ->
                        val isSelected = cat == activeCategory
                        val shape = ExpressiveShapeDefaults.byIndex(
                            index = idx,
                            size = filteredCategories.size,
                            outerCorner = 18.dp,
                            innerCorner = 6.dp,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(
                                    if (isSelected) {
                                        colors.primaryContainer
                                    } else {
                                        colors.surfaceContainerLow
                                    },
                                )
                                .clickable { onSelectCategory(cat) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = catLabel,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                ),
                                color = if (isSelected) {
                                    colors.onPrimaryContainer
                                } else {
                                    colors.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (matchedUnits.isNotEmpty()) {
                                Text(
                                    text = matchedUnits.joinToString(" · "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) {
                                        colors.onPrimaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        colors.primary
                                    },
                                )
                            }
                        }
                    }
                }
            } else {
                val filtered = remember(items, q) {
                    items.filter {
                        q.isEmpty() ||
                            it.symbol.lowercase().contains(q) ||
                            it.unitId.lowercase().contains(q)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(filtered, key = { _, u -> u.unitId }) { idx, item ->
                        val shape = ExpressiveShapeDefaults.byIndex(
                            index = idx,
                            size = filtered.size,
                            outerCorner = 18.dp,
                            innerCorner = 6.dp,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(colors.surfaceContainerLow)
                                .clickable { onSelectUnit(item.unitId) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = item.symbol,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.primary,
                            )
                            Text(
                                text = item.formattedValue,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
