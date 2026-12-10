package com.geekulator.app.ui.features.statistics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.DescriptiveStats
import com.geekulator.app.domain.model.DistributionKind
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.RegressionKind
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.components.WorkspaceSettingsButton
import com.geekulator.app.ui.features.calculator.StatisticsUiState
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.carouselEdgeItem
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun StatisticsWorkspaceScreen(
    state: StatisticsUiState,
    onUpdateRows: (List<Pair<String, String>>) -> Unit,
    onSelectRegressionKind: (RegressionKind) -> Unit,
    onSetRegressionDegree: (Int) -> Unit,
    onUpdateDistribution: (DistributionKind, String, String, String) -> Unit,
    modifier: Modifier = Modifier,
    onImportDataset: (String) -> Boolean = { false },
    onPlotRegression: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    var showImportDialog by remember { mutableStateOf(false) }
    var importInput by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf(false) }
    var summaryCopied by remember { mutableStateOf(false) }
    val exportCsvTitle = stringResource(R.string.stats_export_csv)

    val bottomRoundedShape = remember { RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp) }
    val copiedLabel = stringResource(R.string.history_copied_feedback)
    val summaryMeanLabel = stringResource(R.string.stats_metric_mean)
    val summaryMedianLabel = stringResource(R.string.stats_metric_median)
    val summaryStdDevLabel = stringResource(R.string.stats_metric_stdev)
    val summaryMinMaxLabel = stringResource(R.string.stats_metric_min_max)
    val summaryHeading = stringResource(R.string.stats_workspace_title)

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clip(bottomRoundedShape)
            .verticalScroll(scroll)
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.stats_workspace_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )
            WorkspaceSettingsButton(onOpenSettings = onOpenSettings)
        }

        // 1. Tabular X / Y Dataset Editor
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = expressiveSpringSpec(dampingRatio = 0.82f))
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceContainerLow)
                .border(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(22.dp),
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stats_dataset_heading),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
                // Add Row Pill (sole action in header for clean spacing)
                val addRowInteraction = remember { MutableInteractionSource() }
                val addRowPressed by addRowInteraction.collectIsPressedAsState()
                var addRowPulse by remember { mutableStateOf(false) }
                LaunchedEffect(addRowPulse) {
                    if (addRowPulse) {
                        delay(85L)
                        addRowPulse = false
                    }
                }
                Box(
                    modifier = Modifier
                        .expressivePressScale(
                            isPressed = addRowPressed || addRowPulse,
                            pressedScale = prefs.motionBounceMode.pressedScale,
                            dampingRatio = prefs.motionBounceMode.dampingRatio,
                            stiffness = prefs.motionBounceMode.stiffness,
                        )
                        .clip(PillShape)
                        .background(colors.primaryContainer)
                        .clickable(
                            interactionSource = addRowInteraction,
                            indication = null,
                        ) {
                            addRowPulse = true
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val nextIdx = state.rows.size + 1
                            onUpdateRows(state.rows + ("$nextIdx" to "0"))
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.stats_add_row),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onPrimaryContainer,
                        maxLines = 1,
                    )
                }
            }

            // Column headers (exact same horizontal alignment as data rows below, with subtle breathing room)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stats_col_x),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.stats_col_y),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.tertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(28.dp))
            }

            state.rows.forEachIndexed { idx, (xVal, yVal) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatsCellField(
                        value = xVal,
                        onValueChange = { updated ->
                            val next = state.rows.toMutableList()
                            next[idx] = updated to yVal
                            onUpdateRows(next)
                        },
                        contentDesc = stringResource(R.string.cd_stats_cell_x, idx + 1),
                        modifier = Modifier.weight(1f),
                    )
                    StatsCellField(
                        value = yVal,
                        onValueChange = { updated ->
                            val next = state.rows.toMutableList()
                            next[idx] = xVal to updated
                            onUpdateRows(next)
                        },
                        contentDesc = stringResource(R.string.cd_stats_cell_y, idx + 1),
                        modifier = Modifier.weight(1f),
                    )
                    val deleteDesc = stringResource(R.string.cd_delete_item, "${idx + 1}")
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .semantics {
                                role = Role.Button
                                contentDescription = deleteDesc
                            }
                            .clickable(enabled = state.rows.size > 2) {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                val next = state.rows.toMutableList()
                                next.removeAt(idx)
                                onUpdateRows(next)
                            },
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

            // Dataset footer action bar: Import, Export CSV, Copy Summary (expressive bounce + haptics)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val importInteraction = remember { MutableInteractionSource() }
                val importPressed by importInteraction.collectIsPressedAsState()
                var importPulse by remember { mutableStateOf(false) }
                LaunchedEffect(importPulse) {
                    if (importPulse) {
                        delay(85L)
                        importPulse = false
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .expressivePressScale(
                            isPressed = importPressed || importPulse,
                            pressedScale = prefs.motionBounceMode.pressedScale,
                            dampingRatio = prefs.motionBounceMode.dampingRatio,
                            stiffness = prefs.motionBounceMode.stiffness,
                        )
                        .clip(PillShape)
                        .background(colors.secondaryContainer)
                        .clickable(
                            interactionSource = importInteraction,
                            indication = null,
                        ) {
                            importPulse = true
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            importError = false
                            showImportDialog = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = GeekulatorIcons.ImportBackup,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.stats_import_button),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onSecondaryContainer,
                        maxLines = 1,
                    )
                }

                val exportInteraction = remember { MutableInteractionSource() }
                val exportPressed by exportInteraction.collectIsPressedAsState()
                var exportPulse by remember { mutableStateOf(false) }
                LaunchedEffect(exportPulse) {
                    if (exportPulse) {
                        delay(85L)
                        exportPulse = false
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .expressivePressScale(
                            isPressed = exportPressed || exportPulse,
                            pressedScale = prefs.motionBounceMode.pressedScale,
                            dampingRatio = prefs.motionBounceMode.dampingRatio,
                            stiffness = prefs.motionBounceMode.stiffness,
                        )
                        .clip(PillShape)
                        .background(colors.surfaceContainerHigh)
                        .clickable(
                            interactionSource = exportInteraction,
                            indication = null,
                        ) {
                            exportPulse = true
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val csv = buildStatsCsv(
                                rows = state.rows,
                                statsX = state.statsX,
                                statsY = state.statsY,
                                regressionKind = state.regressionKind,
                                regressionResult = state.regressionResult,
                            )
                            exportStatsToCsvAndShare(context, csv, exportCsvTitle)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = GeekulatorIcons.ExportBackup,
                        contentDescription = exportCsvTitle,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.stats_export_csv_short),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                val hasSummary = state.statsX != null || state.statsY != null
                val copyInteraction = remember { MutableInteractionSource() }
                val copyPressed by copyInteraction.collectIsPressedAsState()
                var copyPulse by remember { mutableStateOf(false) }
                LaunchedEffect(copyPulse) {
                    if (copyPulse) {
                        delay(85L)
                        copyPulse = false
                    }
                }
                val copyBg by animateColorAsState(
                    targetValue = if (summaryCopied) colors.primaryContainer else colors.surfaceContainerHigh,
                    animationSpec = tween(180),
                    label = "stats_copy_bg",
                )
                Row(
                    modifier = Modifier
                        .expressivePressScale(
                            isPressed = (copyPressed || copyPulse) && hasSummary,
                            pressedScale = prefs.motionBounceMode.pressedScale,
                            dampingRatio = prefs.motionBounceMode.dampingRatio,
                            stiffness = prefs.motionBounceMode.stiffness,
                        )
                        .clip(PillShape)
                        .background(copyBg)
                        .clickable(
                            enabled = hasSummary,
                            interactionSource = copyInteraction,
                            indication = null,
                        ) {
                            copyPulse = true
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val formattedSummary = buildFormattedStatsSummary(
                                heading = summaryHeading,
                                statsX = state.statsX,
                                statsY = state.statsY,
                                regressionEquation = state.regressionResult?.takeIf { it.ok }?.equation,
                                regressionR2 = state.regressionResult?.takeIf { it.ok }?.rSquared,
                                meanLabel = summaryMeanLabel,
                                medianLabel = summaryMedianLabel,
                                stdDevLabel = summaryStdDevLabel,
                                minMaxLabel = summaryMinMaxLabel,
                                numberFormatStyle = prefs.numberFormatStyle,
                            )
                            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            manager?.setPrimaryClip(ClipData.newPlainText(copiedLabel, formattedSummary))
                            summaryCopied = true
                            scope.launch {
                                delay(1400L)
                                summaryCopied = false
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedContent(
                        targetState = summaryCopied,
                        transitionSpec = {
                            (fadeIn(tween(140)) + scaleIn(initialScale = 0.75f)) togetherWith
                                (fadeOut(tween(110)) + scaleOut(targetScale = 0.75f))
                        },
                        label = "stats_copy_icon_swap",
                    ) { copied ->
                        Icon(
                            imageVector = if (copied) GeekulatorIcons.Check else GeekulatorIcons.ContentCopy,
                            contentDescription = stringResource(R.string.stats_copy_summary),
                            tint = if (copied) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // 2. Descriptive Summary Cards (for Y column when available, else X column)
        val summaryStats = state.statsY ?: state.statsX
        if (summaryStats != null) {
            DescriptiveSummarySection(stats = summaryStats)
            StatsDistributionChartCard(
                rows = state.rows,
                statsX = state.statsX,
                statsY = state.statsY,
            )
        }

        // 3. Regression Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceContainerLow)
                .border(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(22.dp),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val regLabelFor: @Composable (RegressionKind) -> String = { kind ->
                when (kind) {
                    RegressionKind.LINEAR -> stringResource(R.string.stats_reg_linear)
                    RegressionKind.POLYNOMIAL -> stringResource(R.string.stats_reg_poly)
                    RegressionKind.EXPONENTIAL -> stringResource(R.string.stats_reg_exp)
                    RegressionKind.LOGARITHMIC -> stringResource(R.string.stats_reg_log)
                    RegressionKind.POWER -> stringResource(R.string.stats_reg_power)
                }
            }
            val regScrollState = rememberScrollState()
            val regCarouselViewport = rememberCarouselViewportState()
            val regScope = rememberCoroutineScope()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stats_regression_heading),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurfaceVariant,
                )
                val bestKind = state.bestFitKind
                val bestDegree = state.bestFitDegree
                AnimatedVisibility(
                    visible = bestKind != null,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
                    exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.85f),
                ) {
                    if (bestKind != null) {
                        val isAlreadyBest = bestKind == state.regressionKind &&
                            (bestKind != RegressionKind.POLYNOMIAL || bestDegree == null || state.regressionDegree == bestDegree)
                        val bestModelName = if (bestKind == RegressionKind.POLYNOMIAL && bestDegree != null) {
                            "${regLabelFor(bestKind)} ($bestDegree)"
                        } else {
                            regLabelFor(bestKind)
                        }
                        val bestLabel = if (isAlreadyBest) {
                            stringResource(R.string.stats_best_fit_badge)
                        } else {
                            stringResource(R.string.stats_best_fit_suggest, bestModelName)
                        }
                        val bestBg by animateColorAsState(
                            targetValue = if (isAlreadyBest) {
                                colors.primaryContainer
                            } else {
                                colors.tertiaryContainer
                            },
                            animationSpec = tween(180),
                            label = "stats_best_fit_bg",
                        )
                        val bestFg by animateColorAsState(
                            targetValue = if (isAlreadyBest) {
                                colors.onPrimaryContainer
                            } else {
                                colors.onTertiaryContainer
                            },
                            animationSpec = tween(180),
                            label = "stats_best_fit_fg",
                        )
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(bestBg)
                                .clickable(enabled = !isAlreadyBest) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    regScope.launch { regCarouselViewport.centerItem(regScrollState, bestKind) }
                                    onSelectRegressionKind(bestKind)
                                    if (bestKind == RegressionKind.POLYNOMIAL && bestDegree != null) {
                                        onSetRegressionDegree(bestDegree)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "★ $bestLabel",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = bestFg,
                            )
                        }
                    }
                }
            }

            // Tight wrapper around Regression Mode pills + Polynomial Degree strip so AnimatedVisibility
            // owns its own top padding and shrinks smoothly to 0px without end-of-animation gap snap.
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .carouselViewport(regCarouselViewport)
                        .clip(PillShape)
                        .horizontalScroll(regScrollState),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val regModes = listOf(
                        RegressionKind.LINEAR,
                        RegressionKind.POLYNOMIAL,
                        RegressionKind.EXPONENTIAL,
                        RegressionKind.LOGARITHMIC,
                        RegressionKind.POWER,
                    )
                    regModes.forEach { kind ->
                        val baseLabel = regLabelFor(kind)
                        val pillLabel = if (state.bestFitKind == kind) "★ $baseLabel" else baseLabel
                        StatsFilterPill(
                            label = pillLabel,
                            selected = state.regressionKind == kind,
                            onClick = {
                                regScope.launch { regCarouselViewport.centerItem(regScrollState, kind) }
                                onSelectRegressionKind(kind)
                            },
                            modifier = Modifier.carouselEdgeItem(
                                regScrollState,
                                regCarouselViewport,
                                itemKey = kind,
                            ),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = state.regressionKind == RegressionKind.POLYNOMIAL,
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(tween(160)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(tween(130)),
                ) {
                    Row(
                        modifier = Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.stats_poly_degree),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        for (deg in 2..4) {
                            val isBestDeg = state.bestFitKind == RegressionKind.POLYNOMIAL &&
                                state.bestFitDegree == deg
                            StatsFilterPill(
                                label = if (isBestDeg) "★ $deg" else "$deg",
                                selected = state.regressionDegree == deg,
                                onClick = { onSetRegressionDegree(deg) },
                            )
                        }
                    }
                }
            }

            val reg = state.regressionResult
            if (reg != null && !reg.ok) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceContainerLowest)
                        .padding(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stats_reg_domain_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
            } else if (reg != null && reg.ok) {
                val formattedEq = DisplayNumberFormatter.formatForDisplay(
                    reg.equation,
                    prefs.numberFormatStyle,
                )
                val plottableEq = remember(reg.equation) {
                    extractPlottableRegressionExpr(reg.equation)
                }
                AnimatedContent(
                    targetState = formattedEq to fmtStat6(reg.rSquared, prefs.numberFormatStyle),
                    transitionSpec = { expressiveContentTransform() },
                    label = "stats_regression_readout_anim",
                ) { (eqText, r2Formatted) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceContainerLowest)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = eqText,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.primary,
                                )
                                Text(
                                    text = stringResource(R.string.stats_r_squared, r2Formatted),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        if (plottableEq.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onPlotRegression(plottableEq)
                                },
                                shape = PillShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.Graphing,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = stringResource(R.string.stats_plot_regression))
                            }
                        }
                    }
                }
            }
        }

        // 4. Probability Distributions Calculator
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceContainerLow)
                .border(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(22.dp),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.stats_distributions_heading),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurfaceVariant,
            )

            val distScrollState = rememberScrollState()
            val distCarouselViewport = rememberCarouselViewportState()
            val distScope = rememberCoroutineScope()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .carouselViewport(distCarouselViewport)
                    .clip(PillShape)
                    .horizontalScroll(distScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatsFilterPill(
                    label = stringResource(R.string.stats_dist_normal_pdf),
                    selected = state.distributionKind == DistributionKind.NORMAL_PDF,
                    onClick = {
                        distScope.launch { distCarouselViewport.centerItem(distScrollState, DistributionKind.NORMAL_PDF) }
                        onUpdateDistribution(
                            DistributionKind.NORMAL_PDF,
                            state.distX,
                            state.distParam1,
                            state.distParam2,
                        )
                    },
                    modifier = Modifier.carouselEdgeItem(
                        distScrollState,
                        distCarouselViewport,
                        itemKey = DistributionKind.NORMAL_PDF,
                    ),
                )
                StatsFilterPill(
                    label = stringResource(R.string.stats_dist_normal_cdf),
                    selected = state.distributionKind == DistributionKind.NORMAL_CDF,
                    onClick = {
                        distScope.launch { distCarouselViewport.centerItem(distScrollState, DistributionKind.NORMAL_CDF) }
                        onUpdateDistribution(
                            DistributionKind.NORMAL_CDF,
                            state.distX,
                            state.distParam1,
                            state.distParam2,
                        )
                    },
                    modifier = Modifier.carouselEdgeItem(
                        distScrollState,
                        distCarouselViewport,
                        itemKey = DistributionKind.NORMAL_CDF,
                    ),
                )
                StatsFilterPill(
                    label = stringResource(R.string.stats_dist_binomial),
                    selected = state.distributionKind == DistributionKind.BINOMIAL_PMF,
                    onClick = {
                        distScope.launch { distCarouselViewport.centerItem(distScrollState, DistributionKind.BINOMIAL_PMF) }
                        onUpdateDistribution(
                            DistributionKind.BINOMIAL_PMF,
                            "3",
                            "5",
                            "0.5",
                        )
                    },
                    modifier = Modifier.carouselEdgeItem(
                        distScrollState,
                        distCarouselViewport,
                        itemKey = DistributionKind.BINOMIAL_PMF,
                    ),
                )
                StatsFilterPill(
                    label = stringResource(R.string.stats_dist_poisson),
                    selected = state.distributionKind == DistributionKind.POISSON_PMF,
                    onClick = {
                        distScope.launch { distCarouselViewport.centerItem(distScrollState, DistributionKind.POISSON_PMF) }
                        onUpdateDistribution(
                            DistributionKind.POISSON_PMF,
                            "2",
                            "3",
                            "1",
                        )
                    },
                    modifier = Modifier.carouselEdgeItem(
                        distScrollState,
                        distCarouselViewport,
                        itemKey = DistributionKind.POISSON_PMF,
                    ),
                )
            }

            val (lblX, lblP1, lblP2) = when (state.distributionKind) {
                DistributionKind.NORMAL_PDF, DistributionKind.NORMAL_CDF -> Triple(
                    stringResource(R.string.stats_param_x),
                    stringResource(R.string.stats_param_mu),
                    stringResource(R.string.stats_param_sigma),
                )

                DistributionKind.BINOMIAL_PMF -> Triple(
                    stringResource(R.string.stats_param_k),
                    stringResource(R.string.stats_param_n),
                    stringResource(R.string.stats_param_p),
                )

                DistributionKind.POISSON_PMF -> Triple(
                    stringResource(R.string.stats_param_k),
                    stringResource(R.string.stats_param_lambda),
                    null,
                )
            }

            var lastLblP2 by remember { mutableStateOf(lblP2 ?: "") }
            if (lblP2 != null) {
                lastLblP2 = lblP2
            }
            val p2Weight by animateFloatAsState(
                targetValue = if (lblP2 != null) 1f else 0.0001f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "stats_dist_p2_weight",
            )
            val p2Alpha by animateFloatAsState(
                targetValue = if (lblP2 != null) 1f else 0f,
                animationSpec = tween(durationMillis = if (lblP2 != null) 200 else 130),
                label = "stats_dist_p2_alpha",
            )
            val p2Gap by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (lblP2 != null) 8.dp else 0.dp,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "stats_dist_p2_gap",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LabeledDistInput(
                    label = lblX,
                    value = state.distX,
                    onValueChange = {
                        onUpdateDistribution(
                            state.distributionKind,
                            it,
                            state.distParam1,
                            state.distParam2,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                LabeledDistInput(
                    label = lblP1,
                    value = state.distParam1,
                    onValueChange = {
                        onUpdateDistribution(
                            state.distributionKind,
                            state.distX,
                            it,
                            state.distParam2,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                if (p2Weight > 0.01f) {
                    Spacer(modifier = Modifier.width(p2Gap))
                    Box(
                        modifier = Modifier
                            .weight(p2Weight)
                            .graphicsLayer {
                                alpha = p2Alpha
                                scaleX = 0.92f + 0.08f * p2Alpha
                                scaleY = 0.92f + 0.08f * p2Alpha
                            },
                    ) {
                        LabeledDistInput(
                            label = lastLblP2,
                            value = state.distParam2,
                            onValueChange = {
                                onUpdateDistribution(
                                    state.distributionKind,
                                    state.distX,
                                    state.distParam1,
                                    it,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            val distVal = state.distributionValue
            val distDisplay = if (distVal != null && !state.distributionHasError) {
                fmtStat8(distVal, prefs.numberFormatStyle)
            } else {
                stringResource(R.string.error_domain)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceContainerLowest)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                AnimatedContent(
                    targetState = distDisplay to state.distributionHasError,
                    transitionSpec = { expressiveContentTransform() },
                    label = "stats_dist_value_anim",
                ) { (display, hasErr) ->
                    SelectionContainer {
                        Text(
                            text = display,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (hasErr) colors.error else colors.primary,
                        )
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(text = stringResource(R.string.stats_import_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.stats_import_dialog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = importInput,
                        onValueChange = {
                            importInput = it
                            importError = false
                        },
                        placeholder = {
                            Text(text = stringResource(R.string.stats_import_placeholder))
                        },
                        isError = importError,
                        supportingText = if (importError) {
                            { Text(text = stringResource(R.string.stats_import_error)) }
                        } else {
                            null
                        },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                val mgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = mgr?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                                if (!pasted.isNullOrBlank()) {
                                    importInput = pasted
                                    importError = false
                                }
                            },
                        ) {
                            Text(text = stringResource(R.string.stats_import_paste_clipboard))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onImportDataset(importInput)) {
                            showImportDialog = false
                            importInput = ""
                            importError = false
                        } else {
                            importError = true
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.stats_import_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(text = stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun DescriptiveSummarySection(stats: DescriptiveStats) {
    val colors = MaterialTheme.colorScheme
    val style = LocalUserThemePreferences.current.numberFormatStyle
    val metrics = listOf(
        stringResource(R.string.stats_metric_mean) to fmtStat(stats.mean, style),
        stringResource(R.string.stats_metric_median) to fmtStat(stats.median, style),
        stringResource(R.string.stats_metric_stdev) to (stats.stdev?.let { fmtStat(it, style) } ?: "—"),
        stringResource(R.string.stats_metric_pop_stdev) to fmtStat(stats.popStdev, style),
        stringResource(R.string.stats_metric_variance) to (stats.variance?.let { fmtStat(it, style) } ?: "—"),
        stringResource(R.string.stats_metric_iqr) to fmtStat(stats.iqr, style),
        stringResource(R.string.stats_metric_quartiles) to
            "${fmtStat(stats.q1, style)} / ${fmtStat(stats.q2, style)} / ${fmtStat(stats.q3, style)}",
        stringResource(R.string.stats_metric_min_max) to
            "${fmtStat(stats.min, style)} / ${fmtStat(stats.max, style)}",
    )

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = stringResource(R.string.stats_summary_heading, stats.count),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        metrics.chunked(2).forEachIndexed { rowIdx, pair ->
            val shape = ExpressiveShapeDefaults.byIndex(
                index = rowIdx,
                size = (metrics.size + 1) / 2,
                outerCorner = 20.dp,
                innerCorner = 6.dp,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { (label, value) ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        SelectionContainer {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsCellField(
    value: String,
    onValueChange: (String) -> Unit,
    contentDesc: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLowest)
            .border(
                width = 1.dp,
                color = colors.outlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
            )
            .semantics { contentDescription = contentDesc }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium,
            ),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LabeledDistInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                fadeIn(tween(150)) togetherWith fadeOut(tween(100))
            },
            label = "stats_dist_param_label",
        ) { targetLabel ->
            Text(
                text = targetLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        StatsCellField(
            value = value,
            onValueChange = onValueChange,
            contentDesc = label,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StatsFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapPulse by remember { mutableStateOf(false) }
    LaunchedEffect(tapPulse) {
        if (tapPulse) {
            delay(85L)
            tapPulse = false
        }
    }
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = tween(durationMillis = 170),
        label = "stats_pill_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = tween(durationMillis = 170),
        label = "stats_pill_fg",
    )
    Box(
        modifier = modifier
            .expressivePressScale(
                isPressed = isPressed || tapPulse,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    tapPulse = true
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
        )
    }
}

/**
 * Extracts a Rust-plottable RHS expression from a formatted regression equation
 * such as `"y = 1.98*x + 0.04"` or `"y = 2.1 * exp(0.45 * x)"`.
 */
internal fun extractPlottableRegressionExpr(equation: String): String {
    val trimmed = equation.trim()
    val rhs = if (trimmed.contains("=")) {
        trimmed.substringAfter("=").trim()
    } else {
        trimmed
    }
    return rhs
        .replace('−', '-')
        .replace('·', '*')
        .replace('×', '*')
        .trim()
}

private fun fmtStat(v: Double, style: NumberFormatStyle): String =
    DisplayNumberFormatter.formatForDisplay(String.format(Locale.US, "%.4f", v), style)

private fun fmtStat6(v: Double, style: NumberFormatStyle): String =
    DisplayNumberFormatter.formatForDisplay(String.format(Locale.US, "%.6f", v), style)

private fun fmtStat8(v: Double, style: NumberFormatStyle): String =
    DisplayNumberFormatter.formatForDisplay(String.format(Locale.US, "%.8f", v), style)

private fun buildFormattedStatsSummary(
    heading: String,
    statsX: DescriptiveStats?,
    statsY: DescriptiveStats?,
    regressionEquation: String?,
    regressionR2: Double?,
    meanLabel: String,
    medianLabel: String,
    stdDevLabel: String,
    minMaxLabel: String,
    numberFormatStyle: NumberFormatStyle,
): String = buildString {
    appendLine(heading)
    fun appendBlock(axis: String, s: DescriptiveStats) {
        appendLine("[$axis] n=${s.count}")
        appendLine("  $meanLabel: ${fmtStat(s.mean, numberFormatStyle)}")
        appendLine("  $medianLabel: ${fmtStat(s.median, numberFormatStyle)}")
        s.stdev?.let { appendLine("  $stdDevLabel: ${fmtStat(it, numberFormatStyle)}") }
        appendLine("  $minMaxLabel: ${fmtStat(s.min, numberFormatStyle)} / ${fmtStat(s.max, numberFormatStyle)}")
    }
    statsX?.let { appendBlock("X", it) }
    statsY?.let { appendBlock("Y", it) }
    if (!regressionEquation.isNullOrBlank() && regressionR2 != null) {
        val formattedEq = DisplayNumberFormatter.formatForDisplay(regressionEquation, numberFormatStyle)
        appendLine("$formattedEq (R² = ${fmtStat6(regressionR2, numberFormatStyle)})")
    }
}.trimEnd()
