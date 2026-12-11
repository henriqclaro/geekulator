package com.geekulator.app.ui.features.formulas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
    val canSave = editorState.name.trim().isNotEmpty() &&
        editorState.expression.trim().isNotEmpty() &&
        analysis != null &&
        analysis.ok &&
        analysis.variables.isNotEmpty()

    val availableTopics = remember(editorState.discipline) {
        when (editorState.discipline) {
            CustomFormulaDiscipline.NONE -> emptyList()
            CustomFormulaDiscipline.PHYSICS -> FormulaCategory.entries.filter { it.isPhysics }
            CustomFormulaDiscipline.MATHEMATICS -> FormulaCategory.entries.filter { !it.isPhysics }
        }
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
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
                        .size(38.dp)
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
                        .size(38.dp)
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

        // Scrollable Editor Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Section 1: Name
            EditorSectionCard(title = stringResource(R.string.custom_formula_name_label)) {
                EditorTextFieldBox(
                    value = editorState.name,
                    placeholder = stringResource(R.string.custom_formula_name_placeholder),
                    onValueChange = onNameChanged,
                )
            }

            // Section 2: Expression + Quick Math Tokens + Live 2D Preview
            EditorSectionCard(title = stringResource(R.string.custom_formula_expr_label)) {
                EditorTextFieldBox(
                    value = editorState.expression,
                    placeholder = stringResource(R.string.custom_formula_expr_placeholder),
                    onValueChange = onExpressionChanged,
                )

                // Quick math token pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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

                // Live Preview / Validation feedback
                AnimatedVisibility(
                    visible = editorState.expression.isNotBlank(),
                    enter = fadeIn(tween(180)) + expandVertically(tween(200, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(160, easing = FastOutSlowInEasing)),
                ) {
                    AnimatedContent(
                        targetState = analysis?.ok == true && analysis.variables.isNotEmpty(),
                        transitionSpec = {
                            fadeIn(tween(160)) togetherWith fadeOut(tween(110))
                        },
                        label = "custom_formula_preview_state",
                    ) { isValid ->
                        if (isValid && analysis != null) {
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
                        } else if (!editorState.isAnalyzing) {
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

            // Section 3: Detected Variables (auto-extracted by Rust + optional custom names)
            AnimatedVisibility(
                visible = analysis != null && analysis.ok && analysis.variables.isNotEmpty(),
                enter = fadeIn(tween(200)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing)),
            ) {
                val detectedVars = analysis?.variables.orEmpty()
                EditorSectionCard(title = stringResource(R.string.custom_formula_vars_label)) {
                    Text(
                        text = stringResource(R.string.custom_formula_vars_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        detectedVars.forEach { varInfo ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                        }
                    }
                }
            }

            // Section 4: Discipline & Optional Single Topic
            EditorSectionCard(title = stringResource(R.string.custom_formula_category_section)) {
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

                // Optional Single Topic Picker (only visible when Physics or Mathematics is selected)
                AnimatedVisibility(
                    visible = editorState.discipline != CustomFormulaDiscipline.NONE,
                    enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(130)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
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
                            availableTopics.forEach { topic ->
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

            Spacer(modifier = Modifier.height(12.dp))
        }

        // Primary Save CTA Footer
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
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .expressiveContainer(
                shape = RoundedCornerShape(20.dp),
                containerColor = colors.surfaceContainerLow,
                borderAlpha = 0.22f,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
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
        animationSpec = tween(160),
        label = "editor_choice_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = tween(160),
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
