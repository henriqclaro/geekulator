package com.geekulator.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppUpdateUiState
import com.geekulator.app.domain.model.AppVersion
import com.geekulator.app.domain.model.GitHubReleaseInfo
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.updates.UpdateAvailableDialog
import com.geekulator.app.ui.theme.AppIconAlias
import com.geekulator.app.ui.theme.AppIconManager
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressivePressScale

/**
 * Renders the actual adaptive launcher icon drawable for a given [AppIconAlias],
 * matching exactly what Android displays on the home screen (when Themed Icons are off).
 */
@Composable
fun AdaptiveLauncherIconPreview(
    alias: AppIconAlias,
    size: Dp = 44.dp,
    cornerRadius: Dp = 13.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val px = with(density) { size.roundToPx().coerceAtLeast(48) }
    val darkFlag = androidx.compose.ui.platform.LocalConfiguration.current.uiMode
    val bitmap = remember(alias.mipmapRes, px, darkFlag) {
        runCatching {
            AppCompatResources.getDrawable(context, alias.mipmapRes)
                ?.toBitmap(width = px, height = px)
                ?.asImageBitmap()
        }.getOrNull()
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = alias.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private enum class DeveloperSubPage {
    MAIN,
    ICON_CATALOG,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperOptionsScreen(
    themePreferences: UserThemePreferences,
    currentExpression: String,
    onBack: () -> Unit,
    onSelectManualAppIcon: (String?) -> Unit,
    onToggleGraphDebugOverlay: (Boolean) -> Unit,
    onRunStressTest: (String, (Long, String) -> Unit) -> Unit,
    onFormatExpressionLatex: (String, (String) -> Unit) -> Unit,
    onClearSkippedUpdateAndCache: () -> Unit,
    onClearHistoryOnly: () -> Unit,
    onClearSessionOnly: () -> Unit,
    onHideDeveloperMenu: () -> Unit,
) {
    var subPage by remember { mutableStateOf(DeveloperSubPage.MAIN) }
    var showMockUpdateDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (subPage == DeveloperSubPage.ICON_CATALOG) {
            subPage = DeveloperSubPage.MAIN
        } else {
            onBack()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        AnimatedContent(
            targetState = subPage,
            transitionSpec = {
                if (targetState == DeveloperSubPage.ICON_CATALOG) {
                    (slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(180)) { -it / 6 } + fadeOut(tween(140)))
                } else {
                    (slideInHorizontally(tween(220)) { -it / 4 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(180)) { it / 6 } + fadeOut(tween(140)))
                }
            },
            label = "developer_subpage_nav",
        ) { page ->
            when (page) {
                DeveloperSubPage.MAIN -> DeveloperOptionsMainPage(
                    themePreferences = themePreferences,
                    currentExpression = currentExpression,
                    onBack = onBack,
                    onOpenIconCatalog = { subPage = DeveloperSubPage.ICON_CATALOG },
                    onToggleGraphDebugOverlay = onToggleGraphDebugOverlay,
                    onRunStressTest = onRunStressTest,
                    onFormatExpressionLatex = onFormatExpressionLatex,
                    onShowMockUpdate = { showMockUpdateDialog = true },
                    onClearSkippedUpdateAndCache = onClearSkippedUpdateAndCache,
                    onClearHistoryOnly = onClearHistoryOnly,
                    onClearSessionOnly = onClearSessionOnly,
                    onHideDeveloperMenu = {
                        onHideDeveloperMenu()
                        onBack()
                    },
                )
                DeveloperSubPage.ICON_CATALOG -> AppIconCatalogPage(
                    themePreferences = themePreferences,
                    onBack = { subPage = DeveloperSubPage.MAIN },
                    onSelectManualAppIcon = onSelectManualAppIcon,
                )
            }
        }
    }

    if (showMockUpdateDialog) {
        val mockState = AppUpdateUiState.UpdateAvailable(
            release = GitHubReleaseInfo(
                tagName = "v9.9.9-preview",
                versionName = "9.9.9",
                releaseNotes = "## Highlights\n- Mock update preview from Developer Options\n- Verify dialog layout, changelog formatting, and action buttons",
                htmlUrl = "https://github.com/henriqclaro/geekulator/releases",
                apkName = "geekulator-v9.9.9.apk",
                apkDownloadUrl = "",
                apkSizeBytes = 14_500_000L,
            ),
        )
        UpdateAvailableDialog(
            updateUiState = mockState,
            onDownloadOrInstall = { showMockUpdateDialog = false },
            onCancelDownload = { showMockUpdateDialog = false },
            onRetryCheck = { showMockUpdateDialog = false },
            onDismissForSession = { showMockUpdateDialog = false },
            onSkipVersion = { showMockUpdateDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeveloperOptionsMainPage(
    themePreferences: UserThemePreferences,
    currentExpression: String,
    onBack: () -> Unit,
    onOpenIconCatalog: () -> Unit,
    onToggleGraphDebugOverlay: (Boolean) -> Unit,
    onRunStressTest: (String, (Long, String) -> Unit) -> Unit,
    onFormatExpressionLatex: (String, (String) -> Unit) -> Unit,
    onShowMockUpdate: () -> Unit,
    onClearSkippedUpdateAndCache: () -> Unit,
    onClearHistoryOnly: () -> Unit,
    onClearSessionOnly: () -> Unit,
    onHideDeveloperMenu: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val targetAlias = remember(themePreferences) { AppIconManager.resolveTargetAlias(themePreferences) }
    var activePmAlias by remember { mutableStateOf(AppIconManager.getCurrentlyEnabledAlias(context)) }
    var stressResult by remember { mutableStateOf<String?>(null) }
    var latexPreview by remember { mutableStateOf("") }

    LaunchedEffect(currentExpression) {
        if (currentExpression.isBlank()) {
            latexPreview = ""
        } else {
            onFormatExpressionLatex(currentExpression) { latexPreview = it }
        }
    }

    val copiedToastTemplate = stringResource(R.string.dev_copied_toast, "%s")
    val cacheClearedToast = stringResource(R.string.dev_cache_cleared_toast)
    val iconSyncedToast = stringResource(R.string.dev_icon_synced_toast)

    fun copyText(label: String, value: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText(label, value))
        if (prefs.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        Toast.makeText(context, String.format(copiedToastTemplate, label), Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Dedicated top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBack()
                },
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(text = stringResource(R.string.action_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dev_menu_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                Text(
                    text = "${AppVersion.current.displayTag} · build ${AppVersion.current.buildNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // SECTION 1: Appealing to curious users first — Icon Override, Palette Inspector, Graph Telemetry
            DevSectionHeader(title = stringResource(R.string.dev_section_customization))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0: App Icon Catalog Override
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(0, 3),
                    color = colors.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapeDefaults.byIndex(0, 3))
                        .clickable {
                            if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenIconCatalog()
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AdaptiveLauncherIconPreview(alias = targetAlias, size = 44.dp, cornerRadius = 13.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_icon_override_title),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.onSurface,
                            )
                            Text(
                                text = if (themePreferences.manualAppIconAlias != null) {
                                    stringResource(R.string.dev_icon_override_manual, targetAlias.label)
                                } else {
                                    stringResource(R.string.dev_icon_override_auto, targetAlias.label)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = GeekulatorIcons.ChevronDown,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = -90f },
                        )
                    }
                }

                // Card 1: Material You / Palette Token Inspector
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(1, 3),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dev_palette_inspector_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        val tokens = listOf(
                            "primary" to colors.primary,
                            "secondary" to colors.secondary,
                            "tertiary" to colors.tertiary,
                            "surface" to colors.surface,
                            "container" to colors.surfaceContainer,
                            "outline" to colors.outlineVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tokens.forEach { (name, col) ->
                                val hex = String.format("#%06X", col.toArgb() and 0xFFFFFF)
                                Row(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(colors.surfaceContainerHigh)
                                        .clickable { copyText(name, hex) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(col)
                                            .border(1.dp, colors.outlineVariant, CircleShape),
                                    )
                                    Text(
                                        text = "$name $hex",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                // Card 2: 2D Graph Telemetry & Vertex Overlay
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(2, 3),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_graph_overlay_title),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.dev_graph_overlay_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = themePreferences.showGraphDebugOverlay,
                            onCheckedChange = {
                                if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleGraphDebugOverlay(it)
                            },
                        )
                    }
                }
            }

            // SECTION 2: Rust Math Kernel Lab
            DevSectionHeader(title = stringResource(R.string.dev_section_kernel_lab))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0: Guardrail & Stress Tester
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(0, 2),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dev_stress_test_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        val stressCases = listOf(
                            "9^(9^9)" to "9^(9^9)",
                            "Deep Parens" to "(".repeat(90) + "1" + ")".repeat(90),
                            "Oscillatory ∫" to "∫(0, 100) sin(50*x) dx",
                            "Taylor sin(x)" to "taylor(sin(x), x, 9)",
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            stressCases.forEach { (label, expr) ->
                                FilledTonalButton(
                                    onClick = {
                                        if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRunStressTest(expr) { ms, summary ->
                                            stressResult = "$label → $summary (${ms} ms)"
                                        }
                                    },
                                    shape = PillShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(text = label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = stressResult != null,
                            enter = fadeIn(tween(150)) + expandVertically(clip = true),
                            exit = fadeOut(tween(120)) + shrinkVertically(clip = true),
                        ) {
                            stressResult?.let { res ->
                                Text(
                                    text = res,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.primary,
                                )
                            }
                        }
                    }
                }

                // Card 1: Expression & LaTeX Inspector
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(1, 2),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dev_expr_inspector_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Raw: ${currentExpression.ifBlank { "∅" }}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = "LaTeX: ${latexPreview.ifBlank { "∅" }}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = colors.onSurface,
                        )
                    }
                }
            }

            // SECTION 3: Updates, Diagnostics & Debug (last)
            DevSectionHeader(title = stringResource(R.string.dev_section_diagnostics))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0: Mock Update & Cache Tools
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(0, 3),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dev_updater_tools_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShowMockUpdate()
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.dev_mock_update_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearSkippedUpdateAndCache()
                                    Toast.makeText(context, cacheClearedToast, Toast.LENGTH_SHORT).show()
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.dev_clear_update_cache_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Card 1: Binary, Device & Icon Diagnostics + Copy Report
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(1, 3),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val runtime = Runtime.getRuntime()
                    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
                    val maxMb = runtime.maxMemory() / (1024 * 1024)
                    val abis = Build.SUPPORTED_ABIS.joinToString(", ")
                    val reportText = remember(themePreferences, activePmAlias, targetAlias, usedMb) {
                        buildString {
                            appendLine("Geekulator ${AppVersion.current.displayTag} (build ${AppVersion.current.buildNumber}, code ${AppVersion.current.versionCode})")
                            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
                            appendLine("ABIs: $abis · Heap: ${usedMb}MB / ${maxMb}MB")
                            appendLine("Palette: ${themePreferences.paletteMode} / ${themePreferences.paletteStyle} · Font: ${themePreferences.fontFamily}")
                            appendLine("Icon PM: ${activePmAlias?.name ?: "UNKNOWN"} · Target: ${targetAlias.name} · Override: ${themePreferences.manualAppIconAlias ?: "AUTO"}")
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dev_system_info_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        Text(
                            text = reportText.trim(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = colors.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { copyText("Diagnostics", reportText) },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.dev_copy_diagnostics_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    AppIconManager.applyIfNeeded(context.applicationContext, themePreferences)
                                    activePmAlias = AppIconManager.getCurrentlyEnabledAlias(context)
                                    Toast.makeText(context, iconSyncedToast, Toast.LENGTH_SHORT).show()
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.dev_sync_icon_now_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Card 2: Selective Reset & Hide Developer Options
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(2, 3),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dev_selective_reset_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearHistoryOnly()
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.dev_clear_history_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearSessionOnly()
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.dev_clear_session_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHideDeveloperMenu()
                            },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(
                                text = stringResource(R.string.dev_hide_menu_btn),
                                color = colors.error,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AppIconCatalogPage(
    themePreferences: UserThemePreferences,
    onBack: () -> Unit,
    onSelectManualAppIcon: (String?) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    val bounce = prefs.motionBounceMode
    val iconSyncedToast = stringResource(R.string.dev_icon_synced_toast)
    val isAutomatic = themePreferences.manualAppIconAlias == null
    val resolvedTarget = remember(themePreferences) { AppIconManager.resolveTargetAlias(themePreferences) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBack()
                },
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(text = stringResource(R.string.action_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dev_icon_catalog_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.dev_icon_catalog_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Automatic (Follow AppIconManager) card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isAutomatic) colors.primaryContainer else colors.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(
                    width = if (isAutomatic) 2.dp else 1.dp,
                    color = if (isAutomatic) colors.primary else colors.outlineVariant.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(20.dp),
                )
                .clickable {
                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectManualAppIcon(null)
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AdaptiveLauncherIconPreview(
                    alias = AppIconManager.resolveTargetAlias(themePreferences.copy(manualAppIconAlias = null)),
                    size = 42.dp,
                    cornerRadius = 12.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dev_icon_auto_title),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isAutomatic) colors.onPrimaryContainer else colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.dev_icon_auto_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isAutomatic) {
                            colors.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            colors.onSurfaceVariant
                        },
                    )
                }
            }
        }

        // Dedicated 3-column grid of all 25 launcher icon aliases
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(AppIconAlias.entries, key = { it.name }) { alias ->
                val isSelected = themePreferences.manualAppIconAlias == alias.name
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val cardBg by animateColorAsState(
                    targetValue = if (isSelected) colors.primaryContainer else colors.surfaceContainer,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "icon_cat_bg_${alias.name}",
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .expressivePressScale(
                            isPressed = pressed,
                            pressedScale = bounce.pressedScale,
                            dampingRatio = bounce.dampingRatio,
                            stiffness = bounce.stiffness,
                        )
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.primary else colors.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(18.dp),
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) {
                            if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectManualAppIcon(alias.name)
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AdaptiveLauncherIconPreview(
                            alias = alias,
                            size = 52.dp,
                            cornerRadius = 15.dp,
                        )
                        Text(
                            text = alias.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Apply Immediately bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dev_icon_selected_footer, resolvedTarget.label),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = {
                    if (prefs.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    AppIconManager.applyIfNeeded(context.applicationContext, themePreferences)
                    Toast.makeText(context, iconSyncedToast, Toast.LENGTH_SHORT).show()
                },
                shape = PillShape,
            ) {
                Text(text = stringResource(R.string.dev_sync_icon_now_btn))
            }
        }
    }
}

@Composable
private fun DevSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp),
    )
}
