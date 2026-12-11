package com.geekulator.app.ui.features.formulas

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CustomFormulaDiscipline
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.domain.model.FormulaDomainFilter
import com.geekulator.app.domain.model.FormulaSummary
import com.geekulator.app.domain.model.FormulaVarSpec
import com.geekulator.app.domain.model.MathVisualTree
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.ui.components.CursorEditableMathText
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.WorkspaceSettingsButton
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.features.calculator.FormulasUiState
import com.geekulator.app.ui.theme.CarouselViewportState
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.M3MotionTokens
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.destructiveKeyContainer
import com.geekulator.app.ui.theme.destructiveKeyContent
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import com.geekulator.app.ui.theme.sharedAxisXTransform
import com.geekulator.app.ui.theme.verticalCarouselEdgeItem
import java.text.Normalizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class FormulasCallbacks(
    val onSelectCategory: (FormulaCategory?) -> Unit = {},
    val onSearchQueryChanged: (String) -> Unit = {},
    val onOpenFormula: (String) -> Unit = {},
    val onCloseFormula: () -> Unit = {},
    val onSelectTargetVar: (String) -> Unit = {},
    val onSelectStandardForm: () -> Unit = {},
    val onFocusVar: (String?) -> Unit = {},
    val onCursorChanged: (Int) -> Unit = {},
    val onKeypadToken: (String) -> Unit = {},
    val onKeypadBackspace: () -> Unit = {},
    val onKeypadClear: () -> Unit = {},
    val onToggleSign: () -> Unit = {},
    val onUnitSelected: (String, String) -> Unit = { _, _ -> },
    val onSendToExpression: (String) -> Unit = {},
    val onToggleFavoriteFormula: (String) -> Unit = {},
    val onExplainFormula: () -> Unit = {},
    val onOpenCreateCustomFormula: (CustomFormulaDiscipline, FormulaCategory?) -> Unit = { _, _ -> },
    val onOpenEditCustomFormula: (String) -> Unit = {},
    val onCloseCustomFormulaEditor: () -> Unit = {},
    val onCustomFormulaNameChanged: (String) -> Unit = {},
    val onCustomFormulaExpressionChanged: (String) -> Unit = {},
    val onCustomFormulaDisciplineSelected: (CustomFormulaDiscipline) -> Unit = {},
    val onCustomFormulaCategorySelected: (FormulaCategory?) -> Unit = {},
    val onCustomFormulaVarLabelChanged: (String, String) -> Unit = { _, _ -> },
    val onCustomFormulaVarUnitChanged: (String, String?) -> Unit = { _, _ -> },
    val onSaveCustomFormula: () -> Unit = {},
    val onDeleteCustomFormula: (String) -> Unit = {},
)

private enum class FormulasRouteMode {
    CATALOG,
    SOLVER,
    EDITOR,
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FormulasScreen(
    state: FormulasUiState,
    onSelectCategory: (FormulaCategory?) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onOpenFormula: (String) -> Unit,
    onCloseFormula: () -> Unit,
    onSelectTargetVar: (String) -> Unit,
    onFocusVar: (String?) -> Unit,
    onCursorChanged: (Int) -> Unit,
    onKeypadToken: (String) -> Unit,
    onKeypadBackspace: () -> Unit,
    onKeypadClear: () -> Unit,
    onToggleSign: () -> Unit,
    onUnitSelected: (String, String) -> Unit,
    onSendToExpression: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSelectStandardForm: () -> Unit = {},
    onToggleFavoriteFormula: (String) -> Unit = {},
    onExplainFormula: () -> Unit = {},
    onOpenCreateCustomFormula: (CustomFormulaDiscipline, FormulaCategory?) -> Unit = { _, _ -> },
    onOpenEditCustomFormula: (String) -> Unit = {},
    onCloseCustomFormulaEditor: () -> Unit = {},
    onCustomFormulaNameChanged: (String) -> Unit = {},
    onCustomFormulaExpressionChanged: (String) -> Unit = {},
    onCustomFormulaDisciplineSelected: (CustomFormulaDiscipline) -> Unit = {},
    onCustomFormulaCategorySelected: (FormulaCategory?) -> Unit = {},
    onCustomFormulaVarLabelChanged: (String, String) -> Unit = { _, _ -> },
    onCustomFormulaVarUnitChanged: (String, String?) -> Unit = { _, _ -> },
    onSaveCustomFormula: () -> Unit = {},
    onDeleteCustomFormula: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val activeFormula = remember(state.allFormulas, state.activeFormulaId) {
        state.allFormulas.find { it.id == state.activeFormulaId }
    }

    // Hoisted catalog state so returning from a formula preserves domain, favorites, custom filter, and list position
    var selectedDomain by rememberSaveable { mutableStateOf(FormulaDomainFilter.ALL) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var customOnly by rememberSaveable { mutableStateOf(false) }
    val hasCustomFormulas = remember(state.allFormulas) {
        state.allFormulas.any { it.isCustom }
    }
    LaunchedEffect(hasCustomFormulas) {
        if (!hasCustomFormulas && customOnly) {
            customOnly = false
        }
    }

    val catalogListState = rememberLazyListState()
    val categoryScrollState = rememberScrollState()
    val categoryCarousel = rememberCarouselViewportState()

    val routeMode = when {
        state.editorState != null -> FormulasRouteMode.EDITOR
        activeFormula != null -> FormulasRouteMode.SOLVER
        else -> FormulasRouteMode.CATALOG
    }

    // Intercept system Back while inside editor or formula solver
    BackHandler(enabled = routeMode != FormulasRouteMode.CATALOG) {
        if (routeMode == FormulasRouteMode.EDITOR) {
            onCloseCustomFormulaEditor()
        } else {
            onCloseFormula()
        }
    }

    SharedTransitionLayout(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clipToBounds(),
    ) {
        AnimatedContent(
            targetState = routeMode,
            transitionSpec = {
                fadeIn(tween(210, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(150, easing = FastOutSlowInEasing))
            },
            label = "formulas_route_transition",
            modifier = Modifier.fillMaxSize(),
        ) { mode ->
            when (mode) {
                FormulasRouteMode.EDITOR -> {
                    val ed = state.editorState
                    if (ed != null) {
                        CustomFormulaEditorView(
                            editorState = ed,
                            onBack = onCloseCustomFormulaEditor,
                            onNameChanged = onCustomFormulaNameChanged,
                            onExpressionChanged = onCustomFormulaExpressionChanged,
                            onSelectDiscipline = onCustomFormulaDisciplineSelected,
                            onSelectCategory = onCustomFormulaCategorySelected,
                            onVarLabelChanged = onCustomFormulaVarLabelChanged,
                            onVarUnitChanged = onCustomFormulaVarUnitChanged,
                            onSave = onSaveCustomFormula,
                            onDelete = onDeleteCustomFormula,
                        )
                    }
                }

                FormulasRouteMode.SOLVER -> {
                    val formula = activeFormula
                    if (formula != null) {
                        FormulaSolverView(
                            formula = formula,
                            state = state,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            onBack = onCloseFormula,
                            onSelectTargetVar = onSelectTargetVar,
                            onSelectStandardForm = onSelectStandardForm,
                            onFocusVar = onFocusVar,
                            onCursorChanged = onCursorChanged,
                            onKeypadToken = onKeypadToken,
                            onKeypadBackspace = onKeypadBackspace,
                            onKeypadClear = onKeypadClear,
                            onToggleSign = onToggleSign,
                            onUnitSelected = onUnitSelected,
                            onSendToExpression = onSendToExpression,
                            onExplainFormula = onExplainFormula,
                            onEditCustomFormula = { onOpenEditCustomFormula(formula.id) },
                        )
                    }
                }

                FormulasRouteMode.CATALOG -> {
                    FormulasCatalogView(
                        state = state,
                        selectedDomain = selectedDomain,
                        onSelectDomain = { selectedDomain = it },
                        favoritesOnly = favoritesOnly,
                        onSetFavoritesOnly = { favoritesOnly = it },
                        customOnly = customOnly,
                        onSetCustomOnly = { customOnly = it },
                        hasCustomFormulas = hasCustomFormulas,
                        catalogListState = catalogListState,
                        categoryScrollState = categoryScrollState,
                        categoryCarousel = categoryCarousel,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@AnimatedContent,
                        onSelectCategory = onSelectCategory,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onOpenFormula = onOpenFormula,
                        onToggleFavoriteFormula = onToggleFavoriteFormula,
                        onOpenCreateCustomFormula = onOpenCreateCustomFormula,
                        onOpenSettings = onOpenSettings,
                    )
                }
            }
        }
    }
}

// Everyday high-frequency formulas surfaced at the top when browsing "All" without a category filter
private val EVERYDAY_FORMULA_PRIORITY: Map<String, Int> = listOf(
    "math_geo_pythagoras",
    "math_geo_circle_area",
    "math_geo_triangle_area",
    "math_alg_compound_interest",
    "math_alg_simple_interest",
    "math_alg_discriminant",
    "math_alg_law_cosines",
    "math_alg_law_sines",
    "phys_kin_avg_speed",
    "phys_dyn_newton2",
    "phys_em_ohm1",
    "phys_em_power",
    "phys_en_kinetic",
    "phys_en_work",
    "phys_hyd_density",
    "phys_hyd_pressure",
    "phys_therm_celsius_fahrenheit",
    "phys_therm_sensible_heat",
    "phys_gas_clapeyron",
    "math_stat_z_score",
).withIndex().associate { (index, id) -> id to index }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun FormulasCatalogView(
    state: FormulasUiState,
    selectedDomain: FormulaDomainFilter,
    onSelectDomain: (FormulaDomainFilter) -> Unit,
    favoritesOnly: Boolean,
    onSetFavoritesOnly: (Boolean) -> Unit,
    customOnly: Boolean,
    onSetCustomOnly: (Boolean) -> Unit,
    hasCustomFormulas: Boolean,
    catalogListState: LazyListState,
    categoryScrollState: ScrollState,
    categoryCarousel: CarouselViewportState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onSelectCategory: (FormulaCategory?) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onOpenFormula: (String) -> Unit,
    onToggleFavoriteFormula: (String) -> Unit,
    onOpenCreateCustomFormula: (CustomFormulaDiscipline, FormulaCategory?) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val prefillDiscipline = remember(selectedDomain, state.selectedCategory) {
        val cat = state.selectedCategory
        when {
            cat != null && cat.isPhysics -> CustomFormulaDiscipline.PHYSICS
            cat != null -> CustomFormulaDiscipline.MATHEMATICS
            selectedDomain == FormulaDomainFilter.PHYSICS -> CustomFormulaDiscipline.PHYSICS
            selectedDomain == FormulaDomainFilter.MATHEMATICS -> CustomFormulaDiscipline.MATHEMATICS
            else -> CustomFormulaDiscipline.NONE
        }
    }

    val availableCategories = remember(selectedDomain) {
        when (selectedDomain) {
            FormulaDomainFilter.ALL -> FormulaCategory.entries
            FormulaDomainFilter.PHYSICS -> FormulaCategory.entries.filter { it.isPhysics }
            FormulaDomainFilter.MATHEMATICS -> FormulaCategory.entries.filter { !it.isPhysics }
        }
    }

    val localizedTitles = state.allFormulas.associate { f ->
        f.id to (f.customTitle ?: stringResource(FormulaLocalization.titleResFor(f.id)))
    }
    val localizedTags = state.allFormulas.associate { f ->
        if (f.isCustom) {
            f.id to ""
        } else {
            val tagRes = FormulaLocalization.tagsResFor(f.id)
            f.id to if (tagRes != null) stringResource(tagRes) else ""
        }
    }

    val recentFormulas = remember(state.allFormulas, prefs.recentFormulaIds) {
        val byId = state.allFormulas.associateBy { it.id }
        prefs.recentFormulaIds.mapNotNull { byId[it] }.take(5)
    }

    val filtered = remember(
        state.allFormulas,
        selectedDomain,
        favoritesOnly,
        customOnly,
        prefs.favoriteFormulaIds,
        state.selectedCategory,
        state.searchQuery,
        localizedTitles,
        localizedTags,
    ) {
        val q = normalizeSearchText(state.searchQuery)
        val matched = state.allFormulas.filter { f ->
            if (favoritesOnly && f.id !in prefs.favoriteFormulaIds) return@filter false
            if (customOnly && !f.isCustom) return@filter false
            val domainOk = when (selectedDomain) {
                FormulaDomainFilter.ALL -> true
                FormulaDomainFilter.PHYSICS -> f.isPhysics
                FormulaDomainFilter.MATHEMATICS -> f.isMathematics
            }
            if (!domainOk) return@filter false
            val catOk = state.selectedCategory == null || f.category == state.selectedCategory
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            val title = normalizeSearchText(localizedTitles[f.id].orEmpty())
            val tags = normalizeSearchText(localizedTags[f.id].orEmpty())
            title.contains(q) ||
                tags.contains(q) ||
                normalizeSearchText(f.canonicalPretty).contains(q) ||
                f.variables.any {
                    normalizeSearchText(it.symbol).contains(q) ||
                        normalizeSearchText(it.displaySymbol).contains(q)
                }
        }
        // When browsing "All" categories, surface everyday essential formulas first and then group
        // cleanly by natural category order + localized title instead of raw catalog append order.
        if (state.selectedCategory == null && q.isEmpty() && !customOnly) {
            matched.sortedWith(
                compareBy<FormulaSummary>(
                    { if (it.isCustom) -1 else EVERYDAY_FORMULA_PRIORITY[it.id] ?: Int.MAX_VALUE },
                    { it.category?.ordinal ?: Int.MAX_VALUE },
                    { localizedTitles[it.id].orEmpty().lowercase() },
                ),
            )
        } else {
            matched
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Workspace title + Add Custom Formula button + Settings button (catalog root only)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.formulas_workspace_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val addInteraction = remember { MutableInteractionSource() }
                val addPressed by addInteraction.collectIsPressedAsState()
                val bounce = prefs.motionBounceMode
                val addDesc = stringResource(R.string.custom_formula_add_action)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .expressivePressScale(
                            isPressed = addPressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .expressiveContainer(
                            shape = PillShape,
                            containerColor = colors.primaryContainer,
                            drawBorder = prefs.showKeyBorders,
                            borderAlpha = 0.22f,
                        )
                        .semantics {
                            role = Role.Button
                            contentDescription = addDesc
                        }
                        .clickable(
                            interactionSource = addInteraction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onOpenCreateCustomFormula(prefillDiscipline, state.selectedCategory)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = GeekulatorIcons.Plus,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                WorkspaceSettingsButton(onOpenSettings = onOpenSettings)
            }
        }

        // Instant Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .expressiveContainer(
                    shape = PillShape,
                    containerColor = colors.surfaceContainerHigh,
                    borderAlpha = 0.25f,
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = GeekulatorIcons.Search,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (state.searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.formulas_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AnimatedVisibility(
                visible = state.searchQuery.isNotEmpty(),
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.78f, animationSpec = M3MotionTokens.fastSpatial()),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.78f),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHighest)
                        .clickable { onSearchQueryChanged("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "×",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Domain Filter Row (Both / Physics / Math)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PillShape)
                .background(colors.surfaceContainerHigh)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val domainOptions = listOf(
                FormulaDomainFilter.ALL to stringResource(R.string.formulas_domain_all),
                FormulaDomainFilter.PHYSICS to stringResource(R.string.formulas_domain_physics),
                FormulaDomainFilter.MATHEMATICS to stringResource(R.string.formulas_domain_math),
            )
            domainOptions.forEach { (domain, label) ->
                val isSelected = selectedDomain == domain
                CategoryPillChip(
                    label = label,
                    selected = isSelected,
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelectDomain(domain)
                        val currentCat = state.selectedCategory
                        val stillValid = currentCat == null || when (domain) {
                            FormulaDomainFilter.ALL -> true
                            FormulaDomainFilter.PHYSICS -> currentCat.isPhysics
                            FormulaDomainFilter.MATHEMATICS -> !currentCat.isPhysics
                        }
                        if (!stillValid) {
                            onSelectCategory(null)
                        }
                        scope.launch { categoryScrollState.animateScrollTo(0) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Horizontal Carousel Category Strip (filtered by selected domain, rounded PillShape clip)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PillShape)
                .carouselViewport(categoryCarousel)
                .horizontalScroll(categoryScrollState),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryPillChip(
                label = stringResource(R.string.formulas_cat_all),
                selected = state.selectedCategory == null && !favoritesOnly && !customOnly,
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSetFavoritesOnly(false)
                    onSetCustomOnly(false)
                    onSelectCategory(null)
                    scope.launch { categoryCarousel.centerItem(categoryScrollState, "cat_all") }
                },
                modifier = Modifier.carouselEdgeItem(categoryScrollState, categoryCarousel, "cat_all"),
            )
            FavoritesStarPillChip(
                selected = favoritesOnly,
                contentDescription = stringResource(R.string.formulas_cat_favorites),
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    val next = !favoritesOnly
                    onSetFavoritesOnly(next)
                    if (next) {
                        onSetCustomOnly(false)
                        onSelectCategory(null)
                    }
                    scope.launch { categoryCarousel.centerItem(categoryScrollState, "cat_favorites") }
                },
                modifier = Modifier.carouselEdgeItem(categoryScrollState, categoryCarousel, "cat_favorites"),
            )
            AnimatedVisibility(
                visible = hasCustomFormulas,
                enter = fadeIn(tween(180)) + expandHorizontally(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(130)) + shrinkHorizontally(tween(180, easing = FastOutSlowInEasing)),
            ) {
                CustomFormulasPillChip(
                    selected = customOnly,
                    contentDescription = stringResource(R.string.formulas_cat_custom),
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val next = !customOnly
                        onSetCustomOnly(next)
                        if (next) {
                            onSetFavoritesOnly(false)
                            onSelectCategory(null)
                        }
                        scope.launch { categoryCarousel.centerItem(categoryScrollState, "cat_custom") }
                    },
                    modifier = Modifier.carouselEdgeItem(categoryScrollState, categoryCarousel, "cat_custom"),
                )
            }
            availableCategories.forEach { cat ->
                val itemKey = "cat_${cat.name}"
                CategoryPillChip(
                    label = stringResource(cat.titleRes),
                    selected = !favoritesOnly && !customOnly && state.selectedCategory == cat,
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSetFavoritesOnly(false)
                        onSetCustomOnly(false)
                        onSelectCategory(cat)
                        scope.launch { categoryCarousel.centerItem(categoryScrollState, itemKey) }
                    },
                    modifier = Modifier.carouselEdgeItem(categoryScrollState, categoryCarousel, itemKey),
                )
            }
        }

        // Wrap Recents + Formula List in a non-spaced Column so collapsing Recents absorbs its own
        // bottom gap smoothly without causing a final-frame jump.
        val isSpecificList = state.selectedCategory != null || selectedDomain != FormulaDomainFilter.ALL
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // Recently Used Formulas Strip (top 5, shown in default browse view)
            AnimatedVisibility(
                visible = recentFormulas.isNotEmpty() &&
                    !favoritesOnly &&
                    !customOnly &&
                    state.selectedCategory == null &&
                    state.searchQuery.isBlank(),
                enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(130)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.formulas_recents_heading),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recentFormulas.forEach { recent ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.secondaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onOpenFormula(recent.id)
                                    },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = localizedTitles[recent.id].orEmpty(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = colors.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = recent.canonicalPretty,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSecondaryContainer.copy(alpha = 0.80f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Positional Grouped Formula Cards with vertical carousel edge transition, rounded clip, and item animation
            AnimatedContent(
                targetState = filtered.isEmpty(),
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(120))
                },
                label = "formulas_catalog_list_state",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { isEmpty ->
                if (isEmpty) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 76.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(
                                if (favoritesOnly) {
                                    R.string.formulas_favorites_empty
                                } else {
                                    R.string.formulas_no_results
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                        AddFormulaFooterButton(
                            isSpecificList = isSpecificList,
                            onClick = {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onOpenCreateCustomFormula(prefillDiscipline, state.selectedCategory)
                            },
                        )
                    }
                } else {
                    LazyColumn(
                        state = catalogListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp)),
                        contentPadding = PaddingValues(bottom = 76.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { index, formula ->
                            val shape = ExpressiveShapeDefaults.byIndex(
                                index = index,
                                size = filtered.size,
                                outerCorner = 20.dp,
                                innerCorner = 6.dp,
                            )
                            val itemLayout = catalogListState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == formula.id }
                            val listBottomSafePx = catalogListState.layoutInfo.viewportEndOffset -
                                catalogListState.layoutInfo.afterContentPadding
                            val isFullyVisibleInList = itemLayout != null &&
                                itemLayout.offset >= 0 &&
                                itemLayout.offset + itemLayout.size <= listBottomSafePx
                            val cardSharedModifier = with(sharedTransitionScope) {
                                Modifier.sharedBounds(
                                    sharedContentState = rememberSharedContentState(key = "formula_card_${formula.id}"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    renderInOverlayDuringTransition = isFullyVisibleInList,
                                    boundsTransform = { _, _ ->
                                        spring(
                                            dampingRatio = 0.84f,
                                            stiffness = 380f,
                                        )
                                    },
                                    clipInOverlayDuringTransition = OverlayClip(shape),
                                )
                            }
                            FormulaCatalogCard(
                                formula = formula,
                                title = localizedTitles[formula.id].orEmpty(),
                                isFavorite = formula.id in prefs.favoriteFormulaIds,
                                shape = shape,
                                onToggleFavorite = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onToggleFavoriteFormula(formula.id)
                                },
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onOpenFormula(formula.id)
                                },
                                modifier = cardSharedModifier
                                    .animateItem(
                                        fadeInSpec = tween(200, easing = FastOutSlowInEasing),
                                        fadeOutSpec = tween(140),
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 420f,
                                        ),
                                    )
                                    .verticalCarouselEdgeItem(catalogListState, index),
                            )
                        }
                        item(key = "add_formula_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = tween(200, easing = FastOutSlowInEasing),
                                        fadeOutSpec = tween(140),
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 420f,
                                        ),
                                    )
                                    .padding(top = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AddFormulaFooterButton(
                                    isSpecificList = isSpecificList,
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onOpenCreateCustomFormula(prefillDiscipline, state.selectedCategory)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormulaCatalogCard(
    formula: FormulaSummary,
    title: String,
    isFavorite: Boolean,
    shape: RoundedCornerShape,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val starScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.12f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "formula_star_scale",
    )
    val starDesc = stringResource(
        if (isFavorite) R.string.cd_unfavorite_formula else R.string.cd_favorite_formula,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = shape,
                containerColor = colors.surfaceContainerLow,
                borderAlpha = 0.22f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = formulaCategoryBadgeLabel(formula),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(6.dp))
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            val favBadgeShape = if (isFavorite) MaterialShapes.Sunny.toShape() else CircleShape
            val favBadgeBg by animateColorAsState(
                targetValue = if (isFavorite) {
                    colors.primaryContainer.copy(alpha = 0.85f)
                } else {
                    colors.surfaceContainerHigh.copy(alpha = 0f)
                },
                animationSpec = tween(180),
                label = "fav_badge_bg",
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(favBadgeShape)
                    .background(favBadgeBg)
                    .semantics {
                        role = Role.Button
                        contentDescription = starDesc
                    }
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isFavorite) {
                        GeekulatorIcons.StarFilled
                    } else {
                        GeekulatorIcons.StarOutline
                    },
                    contentDescription = null,
                    tint = if (isFavorite) {
                        colors.primary
                    } else {
                        colors.onSurfaceVariant.copy(alpha = 0.50f)
                    },
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            scaleX = starScale
                            scaleY = starScale
                        },
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MathFormulaView(
                tree = formula.canonicalVisual,
                fallbackText = formula.canonicalPretty,
                baseFontSize = 15.sp,
                textColor = colors.onSurfaceVariant,
                lhsAccentColor = colors.onSurface,
                highlightLhs = true,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun FormulaSolverView(
    formula: FormulaSummary,
    state: FormulasUiState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onSelectTargetVar: (String) -> Unit,
    onSelectStandardForm: () -> Unit,
    onFocusVar: (String?) -> Unit,
    onCursorChanged: (Int) -> Unit,
    onKeypadToken: (String) -> Unit,
    onKeypadBackspace: () -> Unit,
    onKeypadClear: () -> Unit,
    onToggleSign: () -> Unit,
    onUnitSelected: (String, String) -> Unit,
    onSendToExpression: (String) -> Unit,
    onExplainFormula: () -> Unit = {},
    onEditCustomFormula: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val targetVarScroll = rememberScrollState()
    val targetVarCarousel = rememberCarouselViewportState()

    val formulaTitle = formula.customTitle ?: stringResource(FormulaLocalization.titleResFor(formula.id))
    val activeTarget = state.targetVar ?: formula.variables.first().symbol
    val knownSpecs = remember(formula, activeTarget) {
        formula.variables.filter { it.symbol != activeTarget }
    }
    var expandedUnitVar by remember(formula.id, activeTarget) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Top navigation bar (Back pill with press scale + Category badge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val backDesc = stringResource(R.string.formulas_back_catalog)
            val backInteraction = remember { MutableInteractionSource() }
            val backPressed by backInteraction.collectIsPressedAsState()
            val bounce = prefs.motionBounceMode
            Row(
                modifier = Modifier
                    .expressivePressScale(
                        isPressed = backPressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .clip(PillShape)
                    .background(colors.surfaceContainerHigh)
                    .semantics {
                        role = Role.Button
                        contentDescription = backDesc
                    }
                    .clickable(
                        interactionSource = backInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onBack()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = GeekulatorIcons.ArrowBack,
                    contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.formulas_workspace_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (formula.isCustom) {
                    val editInteraction = remember { MutableInteractionSource() }
                    val editPressed by editInteraction.collectIsPressedAsState()
                    val editDesc = stringResource(R.string.custom_formula_edit_title)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .expressivePressScale(
                                isPressed = editPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(CircleShape)
                            .background(colors.primaryContainer)
                            .semantics {
                                role = Role.Button
                                contentDescription = editDesc
                            }
                            .clickable(
                                interactionSource = editInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onEditCustomFormula()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = GeekulatorIcons.Edit,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Surface(
                    shape = PillShape,
                    color = colors.secondaryContainer,
                ) {
                    Text(
                        text = formulaCategoryBadgeLabel(formula),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Scrollable solver body (rounded clip prevents sharp edges at top/bottom scroll boundaries)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Highlighted Hero Formula Card (native 2D math rendering + Copy ASCII / Copy LaTeX)
            val heroSnapshot = remember(
                formula.id,
                state.isStandardFormSelected,
                activeTarget,
                state.isolatedFormula,
            ) {
                val iso = state.isolatedFormula
                if (state.isStandardFormSelected || iso == null || !iso.ok || iso.targetVar != activeTarget) {
                    HeroEquationSnapshot(
                        key = if (state.isStandardFormSelected) "__standard__" else activeTarget,
                        visualTree = formula.canonicalVisual,
                        fallbackText = formula.canonicalPretty,
                        asciiText = formula.canonicalAscii.ifBlank { formula.canonicalPretty },
                        latexText = formula.canonicalLatex.ifBlank { formula.canonicalPretty },
                        highlightLhs = !state.isStandardFormSelected,
                    )
                } else {
                    HeroEquationSnapshot(
                        key = iso.targetVar,
                        visualTree = iso.isolatedVisual,
                        fallbackText = iso.isolatedPretty,
                        asciiText = iso.isolatedAscii.ifBlank { iso.isolatedPlain },
                        latexText = iso.isolatedLatex.ifBlank { iso.isolatedPretty },
                        highlightLhs = true,
                    )
                }
            }
            val heroSharedModifier = with(sharedTransitionScope) {
                Modifier.sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "formula_card_${formula.id}"),
                    animatedVisibilityScope = animatedVisibilityScope,
                    boundsTransform = { _, _ ->
                        spring(
                            dampingRatio = 0.84f,
                            stiffness = 380f,
                        )
                    },
                    clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
                )
            }
            FormulaHeroCard(
                title = formulaTitle,
                snapshot = heroSnapshot,
                forward = state.isolationTransitionForward,
                showLatexCopyButton = prefs.showFormulaLatexCopyButton,
                modifier = heroSharedModifier,
            )

            // Target Variable Isolation Strip (+ optional "Standard" mode chip for everyday equations)
            val solvableVars = remember(formula.variables) {
                formula.variables.filter { it.solvable }
            }
            if (solvableVars.size > 1 || formula.hasStandardForm) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.formulas_solve_for),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PillShape)
                            .carouselViewport(targetVarCarousel)
                            .horizontalScroll(targetVarScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (formula.hasStandardForm) {
                            val stdKey = "var_standard"
                            CategoryPillChip(
                                label = stringResource(R.string.formulas_standard_mode),
                                selected = state.isStandardFormSelected,
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectStandardForm()
                                    scope.launch { targetVarCarousel.centerItem(targetVarScroll, stdKey) }
                                },
                                modifier = Modifier.carouselEdgeItem(targetVarScroll, targetVarCarousel, stdKey),
                            )
                        }
                        solvableVars.forEach { v ->
                            val itemKey = "var_${v.symbol}"
                            val isTarget = !state.isStandardFormSelected && v.symbol == activeTarget
                            CategoryPillChip(
                                label = v.displaySymbol,
                                selected = isTarget,
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectTargetVar(v.symbol)
                                    scope.launch { targetVarCarousel.centerItem(targetVarScroll, itemKey) }
                                },
                                modifier = Modifier.carouselEdgeItem(targetVarScroll, targetVarCarousel, itemKey),
                            )
                        }
                    }
                }
            }

            // Solved Target Output Card + Known Parameters header grouped without spacedBy
            // so retracting SolvedOutputCard in Standard mode shrinks cleanly to 0px with zero final-frame jump
            Column(modifier = Modifier.fillMaxWidth()) {
                val targetSpec = formula.variables.find { it.symbol == activeTarget }
                AnimatedVisibility(
                    visible = !state.isStandardFormSelected,
                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) + expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 420f,
                        ),
                    ),
                    exit = fadeOut(tween(130, easing = FastOutSlowInEasing)) + shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 420f,
                        ),
                    ),
                ) {
                    Column {
                        SolvedOutputCard(
                            targetSpec = targetSpec,
                            state = state,
                            onSendToExpression = onSendToExpression,
                    onExplainFormula = onExplainFormula,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                // Known Parameter Cards & Unit Pickers (animated in sync with isolated variable changes)
                Text(
                    text = stringResource(R.string.formulas_known_params),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            AnimatedContent(
                targetState = activeTarget,
                transitionSpec = { sharedAxisXTransform(forward = state.isolationTransitionForward) },
                label = "formula_known_params_transition",
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = M3MotionTokens.defaultSpatial()),
            ) { isolatedSymbol ->
                val animatedKnownSpecs = remember(formula.variables, isolatedSymbol) {
                    formula.variables.filter { it.symbol != isolatedSymbol }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    animatedKnownSpecs.forEachIndexed { idx, spec ->
                        val shape = ExpressiveShapeDefaults.byIndex(
                            index = idx,
                            size = animatedKnownSpecs.size,
                            outerCorner = 18.dp,
                            innerCorner = 6.dp,
                        )
                        val isFocused = state.focusedVar == spec.symbol
                        val currentValue = state.knownValues[spec.symbol].orEmpty()
                        val currentUnit = state.knownUnits[spec.symbol] ?: spec.defaultUnit
                        val isUnitExpanded = expandedUnitVar == spec.symbol

                        FormulaParameterCard(
                            spec = spec,
                            isCustom = formula.isCustom,
                            customLabel = formula.customVarLabels[spec.symbol],
                            value = currentValue,
                            cursor = if (isFocused) state.focusedCursor else currentValue.length,
                            selectedUnit = currentUnit,
                            focused = isFocused,
                            unitPickerExpanded = isUnitExpanded,
                            shape = shape,
                            onFocus = { onFocusVar(spec.symbol) },
                            onCursorChanged = onCursorChanged,
                            onToggleUnitPicker = {
                                expandedUnitVar = if (isUnitExpanded) null else spec.symbol
                            },
                            onSelectUnit = { unit ->
                                onUnitSelected(spec.symbol, unit)
                                expandedUnitVar = null
                            },
                        )
                    }
                }
            }

            if (state.focusedVar == null) {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        // Docked Compact Math & Physics Constants Keypad when a parameter is focused
        AnimatedVisibility(
            visible = state.focusedVar != null,
            enter = fadeIn(tween(160)) + expandVertically(animationSpec = M3MotionTokens.defaultSpatial()),
            exit = fadeOut(tween(110)) + shrinkVertically(animationSpec = M3MotionTokens.fastSpatial()),
        ) {
            FormulaCompactKeypad(
                useCommaDecimal = prefs.numberFormatStyle == NumberFormatStyle.COMMA_DECIMAL,
                onToken = onKeypadToken,
                onBackspace = onKeypadBackspace,
                onClear = onKeypadClear,
                onToggleSign = onToggleSign,
                onDone = { onFocusVar(null) },
            )
        }
    }
}

private data class HeroEquationSnapshot(
    val key: String,
    val visualTree: MathVisualTree,
    val fallbackText: String,
    val asciiText: String,
    val latexText: String,
    val highlightLhs: Boolean,
)

private fun normalizeSearchText(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
}

@Composable
private fun FormulaHeroCard(
    title: String,
    snapshot: HeroEquationSnapshot,
    forward: Boolean,
    showLatexCopyButton: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var asciiCopied by remember { mutableStateOf(false) }
    var latexCopied by remember { mutableStateOf(false) }
    val copiedFeedbackLabel = stringResource(R.string.history_copied_feedback)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            .expressiveContainer(
                shape = RoundedCornerShape(24.dp),
                containerColor = colors.surfaceContainerHigh,
                drawBorder = false,
            )
            .border(
                width = 1.dp,
                color = colors.primary.copy(alpha = 0.25f),
                shape = RoundedCornerShape(24.dp),
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        AnimatedContent(
            targetState = snapshot,
            transitionSpec = {
                val slide = sharedAxisXTransform(forward = forward)
                slide
            },
            contentKey = { "${it.key}_${it.fallbackText}" },
            label = "formula_hero_equation_anim",
            modifier = Modifier.fillMaxWidth(),
        ) { target ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MathFormulaView(
                    tree = target.visualTree,
                    fallbackText = target.fallbackText,
                    baseFontSize = 23.sp,
                    textColor = colors.onSurface,
                    lhsAccentColor = colors.primary,
                    highlightLhs = target.highlightLhs,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Compact Copy ASCII & optional Copy LaTeX pills inside the formula container
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FormulaCopyFormatChip(
                label = stringResource(R.string.formula_copy_ascii),
                copied = asciiCopied,
                contentDesc = stringResource(R.string.cd_formula_copy_ascii),
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    val mgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    mgr?.setPrimaryClip(ClipData.newPlainText(copiedFeedbackLabel, snapshot.asciiText))
                    asciiCopied = true
                    scope.launch {
                        delay(1400L)
                        asciiCopied = false
                    }
                },
            )

            AnimatedVisibility(
                visible = showLatexCopyButton,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.86f) + expandHorizontally(),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.86f) + shrinkHorizontally(),
            ) {
                FormulaCopyFormatChip(
                    label = stringResource(R.string.formula_copy_latex),
                    copied = latexCopied,
                    contentDesc = stringResource(R.string.cd_formula_copy_latex),
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val mgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        mgr?.setPrimaryClip(ClipData.newPlainText(copiedFeedbackLabel, snapshot.latexText))
                        latexCopied = true
                        scope.launch {
                            delay(1400L)
                            latexCopied = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FormulaCopyFormatChip(
    label: String,
    copied: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val bg by animateColorAsState(
        targetValue = if (copied) colors.primaryContainer else colors.surfaceContainerHighest,
        animationSpec = tween(160),
        label = "formula_copy_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (copied) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = tween(160),
        label = "formula_copy_fg",
    )

    Row(
        modifier = Modifier
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bg)
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f)) togetherWith
                    (fadeOut(tween(110)) + scaleOut(targetScale = 0.72f))
            },
            label = "formula_copy_icon_anim",
        ) { isCopied ->
            Icon(
                imageVector = if (isCopied) GeekulatorIcons.Check else GeekulatorIcons.ContentCopy,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun SolvedOutputCard(
    targetSpec: FormulaVarSpec?,
    state: FormulasUiState,
    onSendToExpression: (String) -> Unit,
    onExplainFormula: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val evalRes = state.evalResult
    val primaryDisplay = when (val v = evalRes?.value) {
        is CalcValue.Scalar -> DisplayNumberFormatter.formatForDisplay(v.formatted, prefs.numberFormatStyle)
        is CalcValue.Complex -> DisplayNumberFormatter.formatForDisplay(v.formattedRect, prefs.numberFormatStyle)
        is CalcValue.Quantity -> DisplayNumberFormatter.formatForDisplay(v.formatted, prefs.numberFormatStyle)
        else -> null
    }
    val secondaryDisplay = when (val v = evalRes?.secondaryValue) {
        is CalcValue.Scalar -> DisplayNumberFormatter.formatForDisplay(v.formatted, prefs.numberFormatStyle)
        else -> null
    }
    val unitSuffix = evalRes?.targetUnit ?: targetSpec?.defaultUnit
    val isolatedPlain = state.isolatedFormula?.isolatedPlain.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = M3MotionTokens.defaultSpatial())
            .expressiveContainer(
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.primaryContainer,
                drawBorder = false,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AnimatedContent(
                targetState = targetSpec,
                transitionSpec = { sharedAxisXTransform(forward = state.isolationTransitionForward) },
                label = "formula_solved_header_anim",
                modifier = Modifier.weight(1f),
            ) { spec ->
                val activeFormula = state.allFormulas.find { it.id == state.activeFormulaId }
                val labelText = if (spec != null) {
                    if (activeFormula?.isCustom == true) {
                        val custom = activeFormula.customVarLabels[spec.symbol]?.takeIf { it.isNotBlank() }
                        if (custom != null) "${spec.displaySymbol} · $custom" else spec.displaySymbol
                    } else {
                        "${spec.displaySymbol} · ${stringResource(FormulaLocalization.varLabelResFor(spec.labelKey))}"
                    }
                } else {
                    stringResource(R.string.formulas_result_label)
                }
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Copy + Send to Expression action pills (with press scale & checkmark morph animations)
            val sendTarget = primaryDisplay ?: isolatedPlain
            if (sendTarget.isNotBlank()) {
                val copyPayload = if (primaryDisplay != null && !unitSuffix.isNullOrBlank()) {
                    "$primaryDisplay $unitSuffix"
                } else {
                    sendTarget
                }
                val context = LocalContext.current
                val copyScope = rememberCoroutineScope()
                var copied by remember(copyPayload) { mutableStateOf(false) }
                val copyDesc = stringResource(R.string.formulas_copy_result)
                val copyInteraction = remember { MutableInteractionSource() }
                val copyPressed by copyInteraction.collectIsPressedAsState()
                val sendDesc = stringResource(R.string.formulas_send_expression)
                val sendInteraction = remember { MutableInteractionSource() }
                val sendPressed by sendInteraction.collectIsPressedAsState()
                val bounce = prefs.motionBounceMode
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val copyBg by animateColorAsState(
                        targetValue = if (copied) {
                            colors.tertiaryContainer
                        } else {
                            colors.onPrimaryContainer.copy(alpha = 0.14f)
                        },
                        animationSpec = tween(180),
                        label = "formula_copy_bg",
                    )
                    val copyFg by animateColorAsState(
                        targetValue = if (copied) {
                            colors.onTertiaryContainer
                        } else {
                            colors.onPrimaryContainer
                        },
                        animationSpec = tween(180),
                        label = "formula_copy_fg",
                    )
                    Box(
                        modifier = Modifier
                            .expressivePressScale(
                                isPressed = copyPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(PillShape)
                            .background(copyBg)
                            .semantics {
                                role = Role.Button
                                contentDescription = copyDesc
                            }
                            .clickable(
                                interactionSource = copyInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                val mgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                mgr?.setPrimaryClip(ClipData.newPlainText(copyDesc, copyPayload))
                                copied = true
                                copyScope.launch {
                                    kotlinx.coroutines.delay(1400L)
                                    copied = false
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = copied,
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(initialScale = 0.78f)) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.78f))
                            },
                            label = "formula_copy_icon_anim",
                        ) { isCopied ->
                            Icon(
                                imageVector = if (isCopied) GeekulatorIcons.Check else GeekulatorIcons.ContentCopy,
                                contentDescription = null,
                                tint = copyFg,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    if (primaryDisplay != null) {
                        val stepsInteraction = remember { MutableInteractionSource() }
                        val stepsPressed by stepsInteraction.collectIsPressedAsState()
                        Row(
                            modifier = Modifier
                                .expressivePressScale(
                                    isPressed = stepsPressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(PillShape)
                                .background(colors.secondaryContainer)
                                .clickable(
                                    interactionSource = stepsInteraction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onExplainFormula()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.action_show_steps),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSecondaryContainer,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .expressivePressScale(
                                isPressed = sendPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(PillShape)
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
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSendToExpression(sendTarget)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = GeekulatorIcons.SendToExpression,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (primaryDisplay != null) {
                                stringResource(R.string.formulas_send_result)
                            } else {
                                stringResource(R.string.formulas_send_equation)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onPrimary,
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = listOf(
                targetSpec?.symbol,
                primaryDisplay,
                secondaryDisplay,
                unitSuffix,
                evalRes?.ok == false && evalRes.error != null,
            ),
            transitionSpec = { sharedAxisXTransform(forward = state.isolationTransitionForward) },
            label = "formula_solved_output_anim",
        ) { stateList ->
            val prim = stateList[1] as? String
            val sec = stateList[2] as? String
            val unit = stateList[3] as? String
            val hasError = stateList[4] as Boolean
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (prim != null) {
                    SelectionContainer {
                        Text(
                            text = if (unit != null) "$prim $unit" else prim,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.onPrimaryContainer,
                        )
                    }
                    if (sec != null && sec != prim) {
                        SelectionContainer {
                            Text(
                                text = "${stringResource(R.string.formulas_secondary_root)}: $sec" +
                                    if (unit != null) " $unit" else "",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.onPrimaryContainer.copy(alpha = 0.78f),
                            )
                        }
                    }
                } else if (hasError) {
                    Text(
                        text = stringResource(R.string.error_domain),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.formulas_enter_known),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onPrimaryContainer.copy(alpha = 0.68f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FormulaParameterCard(
    spec: FormulaVarSpec,
    value: String,
    cursor: Int,
    selectedUnit: String?,
    focused: Boolean,
    unitPickerExpanded: Boolean,
    shape: RoundedCornerShape,
    onFocus: () -> Unit,
    onCursorChanged: (Int) -> Unit,
    onToggleUnitPicker: () -> Unit,
    onSelectUnit: (String) -> Unit,
    isCustom: Boolean = false,
    customLabel: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val scope = rememberCoroutineScope()
    val varLabel = if (isCustom) {
        customLabel?.takeIf { it.isNotBlank() } ?: spec.displaySymbol
    } else {
        stringResource(FormulaLocalization.varLabelResFor(spec.labelKey))
    }
    val unitChevronRotation by animateFloatAsState(
        targetValue = if (unitPickerExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 420f,
        ),
        label = "formula_unit_chevron_rot",
    )

    val cardInteraction = remember { MutableInteractionSource() }
    val cardPressed by cardInteraction.collectIsPressedAsState()
    val containerColor by animateColorAsState(
        targetValue = if (focused) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        animationSpec = tween(180),
        label = "formula_param_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.primary else colors.outlineVariant.copy(alpha = 0.22f),
        animationSpec = tween(180),
        label = "formula_param_border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused) 1.75.dp else 1.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "formula_param_border_w",
    )
    val badgeBgColor by animateColorAsState(
        targetValue = if (focused) colors.primaryContainer else colors.surfaceContainerHighest,
        animationSpec = tween(180),
        label = "formula_param_badge_bg",
    )
    val badgeContentColor by animateColorAsState(
        targetValue = if (focused) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = tween(180),
        label = "formula_param_badge_fg",
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "formula_param_badge_scale",
    )

    // No Arrangement.spacedBy on outer Column — spacing lives INSIDE AnimatedVisibility
    // so retracting the unit picker shrinks smoothly with zero final-frame 6dp snap
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(
                isPressed = cardPressed,
                pressedScale = (1f - (1f - bounce.pressedScale) * 0.45f).coerceIn(0.95f, 0.99f),
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .expressiveContainer(
                shape = shape,
                containerColor = containerColor,
                drawBorder = false,
            )
            .border(
                width = borderWidth,
                color = borderColor,
                shape = shape,
            )
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
            ) {
                if (prefs.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onFocus()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Symbol badge
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = badgeScale
                        scaleY = badgeScale
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBgColor)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = spec.displaySymbol,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeContentColor,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = varLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CursorEditableMathText(
                    text = value,
                    cursorPosition = cursor,
                    onCursorChange = { newPos ->
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onFocus()
                        onCursorChanged(newPos)
                    },
                    focused = focused,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.onSurface,
                    placeholder = "0",
                    placeholderColor = colors.onSurfaceVariant.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Unit selector pill (animated press scale + rotating chevron when multiple units exist)
            if (selectedUnit != null) {
                val hasChoices = spec.unitChoices.size > 1
                val unitInteraction = remember { MutableInteractionSource() }
                val unitPressed by unitInteraction.collectIsPressedAsState()
                Row(
                    modifier = Modifier
                        .then(
                            if (hasChoices) {
                                Modifier.expressivePressScale(
                                    isPressed = unitPressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(PillShape)
                        .background(
                            if (hasChoices) colors.secondaryContainer else colors.surfaceContainerHighest,
                        )
                        .then(
                            if (hasChoices) {
                                Modifier.clickable(
                                    interactionSource = unitInteraction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onToggleUnitPicker()
                                }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnimatedContent(
                        targetState = selectedUnit,
                        transitionSpec = {
                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.86f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.90f))
                        },
                        label = "formula_selected_unit_anim",
                    ) { unitLabel ->
                        Text(
                            text = unitLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (hasChoices) colors.onSecondaryContainer else colors.onSurfaceVariant,
                        )
                    }
                    if (hasChoices) {
                        Icon(
                            imageVector = GeekulatorIcons.ChevronDown,
                            contentDescription = null,
                            tint = colors.onSecondaryContainer,
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer { rotationZ = unitChevronRotation },
                        )
                    }
                }
            }
        }

        // Inline unit picker row with synchronized smooth expand/retract + carousel edge animation
        AnimatedVisibility(
            visible = unitPickerExpanded && spec.unitChoices.size > 1,
            enter = fadeIn(tween(160, easing = FastOutSlowInEasing)) + expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 420f,
                ),
            ),
            exit = fadeOut(tween(120, easing = FastOutSlowInEasing)) + shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 420f,
                ),
            ),
        ) {
            val unitScrollState = rememberScrollState()
            val unitCarousel = rememberCarouselViewportState()
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .carouselViewport(unitCarousel)
                        .horizontalScroll(unitScrollState),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    spec.unitChoices.forEach { u ->
                        val unitKey = "unit_${spec.symbol}_$u"
                        CategoryPillChip(
                            label = u,
                            selected = u == selectedUnit,
                            onClick = {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch { unitCarousel.centerItem(unitScrollState, unitKey) }
                                onSelectUnit(u)
                            },
                            modifier = Modifier.carouselEdgeItem(unitScrollState, unitCarousel, unitKey),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormulaCompactKeypad(
    useCommaDecimal: Boolean,
    onToken: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onToggleSign: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val decLabel = if (useCommaDecimal) "," else "."

    // Physical constants quick strip: π, g, c, G, k₀, R
    val constants = remember {
        listOf(
            "π" to "pi",
            "g" to "9.80665",
            "c" to "299792458",
            "G" to "6.6743e-11",
            "k₀" to "8.9875517923e9",
            "R" to "8.314462618",
        )
    }

    val rows = remember(decLabel) {
        listOf(
            listOf("7" to "7", "8" to "8", "9" to "9", "EE" to "e", "BS" to "BS"),
            listOf("4" to "4", "5" to "5", "6" to "6", "±" to "SIGN", "C" to "CLR"),
            listOf("1" to "1", "2" to "2", "3" to "3", "0" to "0", decLabel to decLabel),
        )
    }

    val constScrollState = rememberScrollState()
    val constCarousel = rememberCarouselViewportState()
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .expressiveContainer(
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surfaceContainerLow,
                drawBorder = prefs.showKeyBorders,
                borderAlpha = 0.22f,
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val keyCorner = (prefs.cornerRoundness * 20f).coerceIn(0.5f, 20f).dp
        val keyShape = RoundedCornerShape(keyCorner)
        // Constants + Done bar (slightly larger tactile pills with carousel edge & press animation)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(PillShape)
                    .carouselViewport(constCarousel)
                    .horizontalScroll(constScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                constants.forEach { (label, value) ->
                    val constKey = "const_$label"
                    val constInteraction = remember { MutableInteractionSource() }
                    val constPressed by constInteraction.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .carouselEdgeItem(constScrollState, constCarousel, constKey)
                            .expressivePressScale(
                                isPressed = constPressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(PillShape)
                            .background(colors.secondaryContainer)
                            .then(
                                if (prefs.showKeyBorders) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = colors.outlineVariant.copy(alpha = 0.26f),
                                        shape = PillShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                interactionSource = constInteraction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch { constCarousel.centerItem(constScrollState, constKey) }
                                onToken(value)
                            }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSecondaryContainer,
                        )
                    }
                }
            }
            val doneInteraction = remember { MutableInteractionSource() }
            val donePressed by doneInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .expressivePressScale(
                        isPressed = donePressed,
                        pressedScale = bounce.pressedScale,
                        dampingRatio = bounce.dampingRatio,
                        stiffness = bounce.stiffness,
                    )
                    .clip(PillShape)
                    .background(colors.primary)
                    .clickable(
                        interactionSource = doneInteraction,
                        indication = null,
                    ) {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onDone()
                    }
                    .padding(horizontal = 15.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.formulas_hide_keypad),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimary,
                )
            }
        }

        // 3×5 numeric & scientific key grid matching ExpressiveKeypad & IntegralCompactKeypad styling
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { (label, action) ->
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val isUtility = action == "BS" || action == "CLR"
                    val isOp = action == "e" || action == "SIGN"
                    val bg = when {
                        isUtility -> colors.destructiveKeyContainer(prefs.classicDestructiveColors)
                        isOp -> colors.secondaryContainer
                        else -> colors.surfaceContainerHigh
                    }
                    val fg = when {
                        isUtility -> colors.destructiveKeyContent(prefs.classicDestructiveColors)
                        isOp -> colors.onSecondaryContainer
                        else -> colors.onSurface
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .expressivePressScale(
                                isPressed = pressed,
                                pressedScale = bounce.pressedScale,
                                dampingRatio = bounce.dampingRatio,
                                stiffness = bounce.stiffness,
                            )
                            .clip(keyShape)
                            .background(bg)
                            .then(
                                if (prefs.showKeyBorders) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = if (pressed) {
                                            colors.primary.copy(alpha = 0.50f)
                                        } else {
                                            colors.outlineVariant.copy(alpha = 0.28f)
                                        },
                                        shape = keyShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                when (action) {
                                    "BS" -> onBackspace()
                                    "CLR" -> onClear()
                                    "SIGN" -> onToggleSign()
                                    else -> onToken(action)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (action == "BS") {
                            Icon(
                                imageVector = GeekulatorIcons.Backspace,
                                contentDescription = stringResource(R.string.cd_key_backspace),
                                tint = fg,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = fg,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier = modifier
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun FavoritesStarPillChip(
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = tween(160),
        label = "fav_chip_bg",
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(160),
        label = "fav_chip_icon",
    )
    val starScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "fav_chip_scale",
    )

    Box(
        modifier = modifier
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bgColor)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (selected) GeekulatorIcons.StarFilled else GeekulatorIcons.StarOutline,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = starScale
                    scaleY = starScale
                },
        )
    }
}

@Composable
private fun CustomFormulasPillChip(
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = tween(160),
        label = "custom_chip_bg",
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(160),
        label = "custom_chip_icon",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "custom_chip_scale",
    )

    Box(
        modifier = modifier
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bgColor)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = GeekulatorIcons.Edit,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
    }
}

@Composable
private fun AddFormulaFooterButton(
    isSpecificList: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Row(
        modifier = modifier
            .expressivePressScale(
                isPressed = pressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(colors.secondaryContainer)
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = GeekulatorIcons.Plus,
            contentDescription = null,
            tint = colors.onSecondaryContainer,
            modifier = Modifier.size(18.dp),
        )
        AnimatedContent(
            targetState = isSpecificList,
            transitionSpec = {
                fadeIn(tween(160, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(110))
            },
            label = "add_formula_footer_label",
        ) { specific ->
            Text(
                text = stringResource(
                    if (specific) {
                        R.string.custom_formula_add_to_list
                    } else {
                        R.string.custom_formula_add_action
                    },
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun formulaCategoryBadgeLabel(formula: FormulaSummary): String = when {
    formula.category != null -> stringResource(formula.category.titleRes)
    formula.customDiscipline == CustomFormulaDiscipline.PHYSICS ->
        stringResource(R.string.formulas_domain_physics)
    formula.customDiscipline == CustomFormulaDiscipline.MATHEMATICS ->
        stringResource(R.string.formulas_domain_math)
    else -> stringResource(R.string.formulas_custom_badge)
}
