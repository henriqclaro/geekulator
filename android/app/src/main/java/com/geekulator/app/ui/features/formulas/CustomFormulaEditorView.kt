package com.geekulator.app.ui.features.formulas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.unit.sp
import com.geekulator.app.R
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CustomFormulaDiscipline
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.features.calculator.CustomFormulaEditorState
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.destructiveKeyContainer
import com.geekulator.app.ui.theme.destructiveKeyContent
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressivePressScale

private val QUICK_FORMULA_TOKENS = listOf(" = ", "^", "sqrt(", "pi", "(", ")")

private val COMMON_CUSTOM_UNITS = listOf(
    "m", "km", "cm", "mm", "ft", "mi",
    "s", "min", "h",
    "kg", "g", "lb",
    "m/s", "km/h", "m/s^2",
    "N", "kN",
    "J", "kJ", "cal", "kWh",
    "W", "kW",
    "Pa", "kPa", "bar", "atm",
    "m^2", "m^3", "L", "mL",
    "Hz", "kHz", "MHz",
    "rad", "deg",
    "K",
    "A", "V", "Ω", "C", "F", "T",
    "kg/m^3", "g/cm^3",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomFormulaEditorView(
    editorState: CustomFormulaEditorState,
    onBack: () -> Unit,
    onNameChanged: (String) -> Unit,
    onExpressionChanged: (String) -> Unit,
    onSelectDiscipline: (CustomFormulaDiscipline) -> Unit,
    onSelectCategory: (FormulaCategory?) -> Unit,
    onVarLabelChanged: (String, String) -> Unit,
    onVarUnitChanged: (String, String?) -> Unit,
    onSave: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val isEditing = editorState.editingId != null
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val analysis = editorState.analysis
    val unitConflict = analysis?.error as? CalcError.DimensionMismatch
    val displayedVars = when {
        analysis != null && analysis.ok && analysis.variables.isNotEmpty() -> analysis.variables
        unitConflict != null -> editorState.lastValidVariables
        else -> emptyList()
    }
    val canSave = editorState.name.trim().isNotEmpty() &&
        editorState.expression.trim().isNotEmpty() &&
        analysis != null &&
        analysis.ok &&
        analysis.variables.isNotEmpty()

    if (showDeleteConfirm && editorState.editingId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.custom_formula_delete_title)) },
            text = { Text(stringResource(R.string.custom_formula_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (prefs.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        showDeleteConfirm = false
                        onDelete(editorState.editingId)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.custom_formula_delete_confirm),
                        color = colors.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Outer Column intentionally omits .imePadding() so the bottom Save CTA stays anchored in place
    // even when the soft keyboard opens; only the inner scrollable area adds bottom IME clearance.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Top Bar: Back pill + Screen Title + optional Delete button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val backInteraction = remember { MutableInteractionSource() }
            val backPressed by backInteraction.collectIsPressedAsState()
            val backDesc = stringResource(R.string.formulas_back_catalog)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .expressivePressScale(
                            isPressed = backPressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(CircleShape)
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
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = GeekulatorIcons.ArrowBack,
                        contentDescription = null,
                        tint = colors.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Text(
                    text = stringResource(
                        if (isEditing) {
                            R.string.custom_formula_edit_title
                        } else {
                            R.string.custom_formula_new_title
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isEditing) {
                val delInteraction = remember { MutableInteractionSource() }
                val delPressed by delInteraction.collectIsPressedAsState()
                val delDesc = stringResource(R.string.custom_formula_delete_confirm)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .expressivePressScale(
                            isPressed = delPressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(CircleShape)
                        .background(colors.destructiveKeyContainer(prefs.classicDestructiveColors))
                        .semantics {
                            role = Role.Button
                            contentDescription = delDesc
                        }
                        .clickable(
                            interactionSource = delInteraction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            showDeleteConfirm = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = GeekulatorIcons.Delete,
                        contentDescription = null,
                        tint = colors.destructiveKeyContent(prefs.classicDestructiveColors),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Scrollable Editor Body (uses inner padding inside AnimatedVisibility blocks to prevent jump bugs)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState()),
        ) {
            // Section 1: Name
            EditorSectionCard(
                title = stringResource(R.string.custom_formula_name_label),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                EditorTextFieldBox(
                    value = editorState.name,
                    placeholder = stringResource(R.string.custom_formula_name_placeholder),
                    onValueChange = onNameChanged,
                )
            }

            // Section 2: Expression + Quick Math Tokens + Live 2D Preview
            EditorSectionCard(
                title = stringResource(R.string.custom_formula_expr_label),
                useSpacedContent = false,
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                EditorTextFieldBox(
                    value = editorState.expression,
                    placeholder = stringResource(R.string.custom_formula_expr_placeholder),
                    onValueChange = onExpressionChanged,
                )

                // Quick math token pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QUICK_FORMULA_TOKENS.forEach { token ->
                        val tokInteraction = remember { MutableInteractionSource() }
                        val tokPressed by tokInteraction.collectIsPressedAsState()
                        Surface(
                            shape = PillShape,
                            color = colors.surfaceContainerHighest,
                            modifier = Modifier
                                .expressivePressScale(
                                    isPressed = tokPressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(PillShape)
                                .clickable(
                                    interactionSource = tokInteraction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onExpressionChanged(editorState.expression + token)
                                },
                        ) {
                            Text(
                                text = token.trim(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                // Live Preview / Validation feedback (top spacing inside AnimatedVisibility to prevent jump)
                AnimatedVisibility(
                    visible = editorState.expression.isNotBlank(),
                    enter = fadeIn(tween(180)) + expandVertically(tween(200, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(160, easing = FastOutSlowInEasing)),
                ) {
                    Box(modifier = Modifier.padding(top = 10.dp)) {
                        AnimatedContent(
                            targetState = when {
                                analysis?.ok == true && analysis.variables.isNotEmpty() -> 1
                                unitConflict != null -> 2
                                !editorState.isAnalyzing -> 3
                                else -> 0
                            },
                            transitionSpec = {
                                fadeIn(tween(160)) togetherWith fadeOut(tween(110))
                            },
                            label = "custom_formula_preview_state",
                        ) { previewState ->
                            when (previewState) {
                                1 -> if (analysis != null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(colors.primaryContainer.copy(alpha = 0.45f))
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.custom_formula_preview_label),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.primary,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            MathFormulaView(
                                                tree = analysis.canonicalVisual,
                                                fallbackText = analysis.canonicalPretty,
                                                baseFontSize = 18.sp,
                                                textColor = colors.onSurface,
                                                lhsAccentColor = colors.primary,
                                                highlightLhs = true,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }

                                2 -> if (unitConflict != null) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.errorContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.custom_formula_unit_conflict,
                                                unitConflict.expected,
                                                unitConflict.found,
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = colors.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        )
                                    }
                                }

                                3 -> {
                                    Text(
                                        text = stringResource(R.string.custom_formula_expr_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.error,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Detected Variables (auto-extracted by Rust + optional custom names + units with inference)
            AnimatedVisibility(
                visible = displayedVars.isNotEmpty(),
                enter = fadeIn(tween(200)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing)),
            ) {
                EditorSectionCard(
                    title = stringResource(R.string.custom_formula_vars_label),
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_formula_vars_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        displayedVars.forEach { varInfo ->
                            val assignedUnit = editorState.varUnits[varInfo.symbol]
                            val resolvedUnit = if (unitConflict != null) assignedUnit else varInfo.resolvedUnit
                            val isAutoInferred = unitConflict == null && varInfo.unitInferred && assignedUnit == null
                            var unitMenuExpanded by remember(varInfo.symbol) { mutableStateOf(false) }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (varInfo.solvable) {
                                            colors.primaryContainer
                                        } else {
                                            colors.surfaceContainerHighest
                                        },
                                    ) {
                                        Text(
                                            text = varInfo.symbol,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (varInfo.solvable) {
                                                colors.onPrimaryContainer
                                            } else {
                                                colors.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }

                                    Box(modifier = Modifier.weight(1f)) {
                                        val curLabel = editorState.varLabels[varInfo.symbol].orEmpty()
                                        if (curLabel.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.custom_formula_var_name_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurfaceVariant.copy(alpha = 0.55f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        BasicTextField(
                                            value = curLabel,
                                            onValueChange = { onVarLabelChanged(varInfo.symbol, it) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = colors.onSurface,
                                            ),
                                            cursorBrush = SolidColor(colors.primary),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    Surface(
                                        shape = PillShape,
                                        color = if (varInfo.solvable) {
                                            colors.secondaryContainer
                                        } else {
                                            colors.surfaceContainerHighest
                                        },
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (varInfo.solvable) {
                                                    R.string.custom_formula_var_solvable
                                                } else {
                                                    R.string.custom_formula_var_readonly
                                                },
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (varInfo.solvable) {
                                                colors.onSecondaryContainer
                                            } else {
                                                colors.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }

                                // Unit Picker Row (supports manual assignment + live dimensional auto-inference)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.custom_formula_var_unit_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )

                                    Box {
                                        val unitPillInteraction = remember { MutableInteractionSource() }
                                        val unitPillPressed by unitPillInteraction.collectIsPressedAsState()
                                        val pillBg by animateColorAsState(
                                            targetValue = when {
                                                assignedUnit != null -> colors.primaryContainer
                                                isAutoInferred -> colors.tertiaryContainer
                                                else -> colors.surfaceContainerHighest
                                            },
                                            animationSpec = tween(180),
                                            label = "var_unit_pill_bg",
                                        )
                                        val pillFg by animateColorAsState(
                                            targetValue = when {
                                                assignedUnit != null -> colors.onPrimaryContainer
                                                isAutoInferred -> colors.onTertiaryContainer
                                                else -> colors.onSurfaceVariant
                                            },
                                            animationSpec = tween(180),
                                            label = "var_unit_pill_fg",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .expressivePressScale(
                                                    isPressed = unitPillPressed,
                                                    pressedScale = bounce.pressedScale,
                                                    dampingRatio = bounce.dampingRatio,
                                                    stiffness = bounce.stiffness,
                                                )
                                                .clip(PillShape)
                                                .background(pillBg)
                                                .clickable(
                                                    interactionSource = unitPillInteraction,
                                                    indication = null,
                                                ) {
                                                    if (prefs.hapticsEnabled) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    unitMenuExpanded = true
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            AnimatedContent(
                                                targetState = when {
                                                    assignedUnit != null -> assignedUnit
                                                    isAutoInferred && resolvedUnit != null ->
                                                        stringResource(R.string.custom_formula_unit_auto, resolvedUnit)
                                                    else -> stringResource(R.string.custom_formula_unit_none)
                                                },
                                                transitionSpec = {
                                                    fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                                                },
                                                label = "var_unit_label_anim",
                                            ) { label ->
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    color = pillFg,
                                                )
                                            }
                                            Icon(
                                                imageVector = GeekulatorIcons.ChevronDown,
                                                contentDescription = null,
                                                tint = pillFg,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = unitMenuExpanded,
                                            onDismissRequest = { unitMenuExpanded = false },
                                            modifier = Modifier.heightIn(max = 280.dp),
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.custom_formula_unit_none),
                                                        fontWeight = if (assignedUnit == null) FontWeight.SemiBold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    if (prefs.hapticsEnabled) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    unitMenuExpanded = false
                                                    onVarUnitChanged(varInfo.symbol, null)
                                                },
                                            )
                                            val menuUnits = if (isAutoInferred && varInfo.unitChoices.isNotEmpty()) {
                                                (varInfo.unitChoices + COMMON_CUSTOM_UNITS).distinct()
                                            } else {
                                                COMMON_CUSTOM_UNITS
                                            }
                                            menuUnits.forEach { u ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = u,
                                                            fontWeight = if (assignedUnit == u) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (assignedUnit == u) colors.primary else colors.onSurface,
                                                        )
                                                    },
                                                    onClick = {
                                                        if (prefs.hapticsEnabled) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        unitMenuExpanded = false
                                                        onVarUnitChanged(varInfo.symbol, u)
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
            }

            // Section 4: Discipline & Optional Single Topic (zero-jump collapse + animated Physics <-> Math transition)
            EditorSectionCard(
                title = stringResource(R.string.custom_formula_category_section),
                useSpacedContent = false,
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .animateContentSize(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ),
            ) {
                // 3-way Discipline Segmented Row (None / Physics / Mathematics)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(colors.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val disciplineOptions = listOf(
                        CustomFormulaDiscipline.NONE to stringResource(R.string.custom_formula_discipline_none),
                        CustomFormulaDiscipline.PHYSICS to stringResource(R.string.formulas_domain_physics),
                        CustomFormulaDiscipline.MATHEMATICS to stringResource(R.string.formulas_domain_math),
                    )
                    disciplineOptions.forEach { (disc, label) ->
                        val selected = editorState.discipline == disc
                        EditorChoicePill(
                            label = label,
                            selected = selected,
                            onClick = {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectDiscipline(disc)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Optional Single Topic Picker: top padding is INSIDE AnimatedVisibility so collapsing
                // to "None" shrinks smoothly to 0dp without a final-frame jump.
                AnimatedVisibility(
                    visible = editorState.discipline != CustomFormulaDiscipline.NONE,
                    enter = fadeIn(tween(200)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
                ) {
                    AnimatedContent(
                        targetState = editorState.discipline,
                        transitionSpec = {
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.96f)) togetherWith
                                (fadeOut(tween(130)) + scaleOut(targetScale = 0.96f))
                        },
                        label = "custom_formula_discipline_topics_anim",
                    ) { activeDisc ->
                        val topicsForDisc = remember(activeDisc) {
                            when (activeDisc) {
                                CustomFormulaDiscipline.NONE -> emptyList()
                                CustomFormulaDiscipline.PHYSICS -> FormulaCategory.entries.filter { it.isPhysics }
                                CustomFormulaDiscipline.MATHEMATICS -> FormulaCategory.entries.filter { !it.isPhysics }
                            }
                        }
                        if (topicsForDisc.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.custom_formula_topic_optional),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    EditorChoicePill(
                                        label = stringResource(R.string.custom_formula_topic_none),
                                        selected = editorState.category == null,
                                        onClick = {
                                            if (prefs.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onSelectCategory(null)
                                        },
                                    )
                                    topicsForDisc.forEach { topic ->
                                        EditorChoicePill(
                                            label = stringResource(topic.titleRes),
                                            selected = editorState.category == topic,
                                            onClick = {
                                                if (prefs.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onSelectCategory(topic)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Inner IME clearance so the user can scroll fields above the keyboard while the
            // Save button below stays anchored in place.
            Spacer(modifier = Modifier.height(12.dp).imePadding())
        }

        // Primary Save CTA Footer (stays anchored at the bottom, never pushed up by the keyboard)
        val saveInteraction = remember { MutableInteractionSource() }
        val savePressed by saveInteraction.collectIsPressedAsState()
        val saveBg by animateColorAsState(
            targetValue = if (canSave) colors.primary else colors.surfaceContainerHighest,
            animationSpec = tween(180),
            label = "custom_formula_save_bg",
        )
        val saveFg by animateColorAsState(
            targetValue = if (canSave) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.5f),
            animationSpec = tween(180),
            label = "custom_formula_save_fg",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 72.dp)
                .expressivePressScale(
                    isPressed = savePressed && canSave,
                    pressedScale = bounce.pressedScale,
                    dampingRatio = bounce.dampingRatio,
                    stiffness = bounce.stiffness,
                )
                .clip(PillShape)
                .background(saveBg)
                .semantics { role = Role.Button }
                .clickable(
                    enabled = canSave,
                    interactionSource = saveInteraction,
                    indication = null,
                ) {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onSave()
                }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.custom_formula_save),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = saveFg,
            )
        }
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    useSpacedContent: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .expressiveContainer(
                shape = RoundedCornerShape(20.dp),
                containerColor = colors.surfaceContainerLow,
                borderAlpha = 0.22f,
            )
            .padding(14.dp),
        verticalArrangement = if (useSpacedContent) Arrangement.spacedBy(10.dp) else Arrangement.Top,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
            modifier = if (!useSpacedContent) Modifier.padding(bottom = 10.dp) else Modifier,
        )
        content()
    }
}

@Composable
private fun EditorTextFieldBox(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EditorChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
        animationSpec = tween(180),
        label = "editor_choice_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "editor_choice_fg",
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
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
