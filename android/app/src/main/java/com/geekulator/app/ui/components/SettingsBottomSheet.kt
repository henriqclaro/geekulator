package com.geekulator.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.AppUpdateErrorKind
import com.geekulator.app.domain.model.AppUpdateUiState
import com.geekulator.app.domain.model.AppVersion
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.CalculatorFeaturePlugin
import com.geekulator.app.domain.model.DefaultFeatureRegistry
import com.geekulator.app.domain.model.DisplayPrecisionConfig
import com.geekulator.app.domain.model.HapticStyle
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemeContrastLevel
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.features.calculator.KeypadContext
import com.geekulator.app.ui.features.updates.ReleaseNotesHighlightsList
import com.geekulator.app.ui.theme.DynamicSweepGradientColors
import com.geekulator.app.ui.theme.ExpressiveHaptics
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.ExpressionDisplayShape
import com.geekulator.app.ui.theme.ExpressiveShapeDefaults
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.SheetModalShape
import com.geekulator.app.ui.theme.carouselViewport
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.rememberCarouselViewportState
import com.geekulator.app.ui.theme.resolveAppFontFamily
import com.geekulator.app.ui.theme.swatchColorsForPalette
import com.geekulator.app.ui.theme.verticalCarouselEdgeItem
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val EQUALS_JOINER = " = "

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
    themePreferences: UserThemePreferences,
    onSelectPaletteMode: (ThemePaletteMode) -> Unit,
    onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onDismiss: () -> Unit,
    onToggleAmoledBlack: (Boolean) -> Unit = {},
    onSelectContrastLevel: (ThemeContrastLevel) -> Unit = {},
    onChangeSurfaceTintStrength: (Float) -> Unit = {},
    onToggleClassicDestructiveColors: (Boolean) -> Unit = {},
    onChangeCornerRoundness: (Float) -> Unit = {},
    onSelectMotionBounceMode: (MotionBounceMode) -> Unit = {},
    onToggleShowKeyBorders: (Boolean) -> Unit = {},
    onToggleHapticsEnabled: (Boolean) -> Unit = {},
    onToggleShowUndoRedoButtons: (Boolean) -> Unit = {},
    onToggleShowCopyPasteButtons: (Boolean) -> Unit = {},
    onToggleShowFormulaLatexCopyButton: (Boolean) -> Unit = {},
    onTogglePrefillGraphExamples: (Boolean) -> Unit = {},
    onToggleAdaptAppIconToTheme: (Boolean) -> Unit = {},
    onToggleUseLatexFontForFormulas: (Boolean) -> Unit = {},
    onSelectPaletteStyle: (PaletteStyle) -> Unit = {},
    onChangeCustomSeedColor: (Float, Float) -> Unit = { _, _ -> },
    onSelectKeyColorLayout: (KeyColorLayout) -> Unit = {},
    onSelectHapticStyle: (HapticStyle) -> Unit = {},
    onToggleNeighborRippleEnabled: (Boolean) -> Unit = {},
    onSelectDisplayPrecision: (DisplayPrecisionConfig) -> Unit = {},
    onToggleKeepScreenOn: (Boolean) -> Unit = {},
    onSelectFontFamily: (AppFontFamily) -> Unit = {},
    onImportCustomFont: () -> Unit = {},
    onExportSessionBackup: (Boolean) -> Unit = {},
    onImportSessionBackup: () -> Unit = {},
    onSelectLanguageMode: (AppLanguageMode) -> Unit = {},
    onSelectNumberFormatStyle: (NumberFormatStyle) -> Unit = {},
    onSelectMultiplicationSignStyle: (MultiplicationSignStyle) -> Unit = {},
    onSelectPercentageMode: (PercentageMode) -> Unit = {},
    registeredFeatures: List<CalculatorFeaturePlugin> = DefaultFeatureRegistry.builtInFeatures(),
    onReorderTabs: (List<CalculatorFeature>) -> Unit = {},
    onToggleTabEnabled: (CalculatorFeature, Boolean) -> Unit = { _, _ -> },
    onReorderKeypadModes: (List<KeypadContext>) -> Unit = {},
    onToggleKeypadModeEnabled: (KeypadContext, Boolean) -> Unit = { _, _ -> },
    onResetDefaults: () -> Unit = {},
    updateUiState: AppUpdateUiState = AppUpdateUiState.Idle,
    onOpenGitHub: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onDownloadOrInstallUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onUnlockDeveloperMenu: () -> Unit = {},
    onOpenDeveloperOptions: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val hostView = LocalView.current
    val performBoundaryRejectHaptic: () -> Unit = {
        if (themePreferences.hapticsEnabled) {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            hostView.performHapticFeedback(code)
        }
    }
    val dismissWithAnimation: () -> Unit = {
        sheetScope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onDismiss()
            }
        }
    }

    var localCornerRoundness by remember {
        mutableFloatStateOf(themePreferences.cornerRoundness)
    }
    LaunchedEffect(themePreferences.cornerRoundness) {
        localCornerRoundness = themePreferences.cornerRoundness
    }
    var localSurfaceTint by remember {
        mutableFloatStateOf(themePreferences.surfaceTintStrength)
    }
    LaunchedEffect(themePreferences.surfaceTintStrength) {
        localSurfaceTint = themePreferences.surfaceTintStrength
    }
    var localCustomHue by remember {
        mutableFloatStateOf(themePreferences.customSeedHue)
    }
    LaunchedEffect(themePreferences.customSeedHue) {
        localCustomHue = themePreferences.customSeedHue
    }
    var localCustomChroma by remember {
        mutableFloatStateOf(themePreferences.customSeedChroma)
    }
    LaunchedEffect(themePreferences.customSeedChroma) {
        localCustomChroma = themePreferences.customSeedChroma
    }
    var isThemeStudioExpanded by remember { mutableStateOf(false) }
    val themeChevronRotation by animateFloatAsState(
        targetValue = if (isThemeStudioExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "theme_studio_chevron",
    )
    var isLanguageExpanded by remember { mutableStateOf(false) }
    val languageChevronRotation by animateFloatAsState(
        targetValue = if (isLanguageExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "language_dropdown_chevron",
    )
    var isFontExpanded by remember { mutableStateOf(false) }
    val fontChevronRotation by animateFloatAsState(
        targetValue = if (isFontExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "font_dropdown_chevron",
    )
    var isKeypadModesExpanded by remember { mutableStateOf(false) }
    val keypadModesChevronRotation by animateFloatAsState(
        targetValue = if (isKeypadModesExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "keypad_modes_chevron",
    )
    var isTabsExpanded by remember { mutableStateOf(false) }
    val tabsChevronRotation by animateFloatAsState(
        targetValue = if (isTabsExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tabs_dropdown_chevron",
    )

    val titleText = stringResource(R.string.settings_title)
    val subtitleText = stringResource(R.string.settings_subtitle)
    val paletteHeading = stringResource(R.string.settings_palette_heading)
    val themeHeading = stringResource(R.string.settings_theme_heading)
    val systemText = stringResource(R.string.settings_theme_system)
    val lightText = stringResource(R.string.settings_theme_light)
    val darkText = stringResource(R.string.settings_theme_dark)
    val amoledTitle = stringResource(R.string.settings_amoled_title)
    val amoledSubtitle = stringResource(R.string.settings_amoled_subtitle)
    val geometryHeading = stringResource(R.string.settings_geometry_heading)
    val roundnessPercent = (localCornerRoundness * 100f + 0.5f).toInt()
    val cornerTitle = stringResource(R.string.settings_corner_roundness_title, roundnessPercent)
    val cornerSubtitle = stringResource(R.string.settings_corner_roundness_subtitle)
    val bounceTitle = stringResource(R.string.settings_bounce_title)
    val bounceSubtle = stringResource(R.string.settings_bounce_subtle)
    val bounceExpressive = stringResource(R.string.settings_bounce_expressive)
    val bounceBouncy = stringResource(R.string.settings_bounce_bouncy)
    val bordersTitle = stringResource(R.string.settings_borders_title)
    val bordersSubtitle = stringResource(R.string.settings_borders_subtitle)
    val hapticsTitle = stringResource(R.string.settings_haptics_title)
    val hapticsSubtitle = stringResource(R.string.settings_haptics_subtitle)
    val languageHeading = stringResource(R.string.settings_language_heading)
    val languageTitle = stringResource(R.string.settings_language_title)
    val langSystem = stringResource(R.string.settings_language_system)
    val langEn = stringResource(R.string.settings_language_en)
    val langPtBr = stringResource(R.string.settings_language_pt_br)
    val langEs = stringResource(R.string.settings_language_es)
    val langFr = stringResource(R.string.settings_language_fr)
    val langDe = stringResource(R.string.settings_language_de)
    val numFormatTitle = stringResource(R.string.settings_number_format_title)
    val numFormatSubtitle = stringResource(R.string.settings_number_format_subtitle)
    val numFormatDot = stringResource(R.string.settings_number_format_dot)
    val numFormatComma = stringResource(R.string.settings_number_format_comma)
    val mulSignTitle = stringResource(R.string.settings_mul_sign_title)
    val mulSignSubtitle = stringResource(R.string.settings_mul_sign_subtitle)
    val mulSignCross = stringResource(R.string.settings_mul_sign_cross)
    val mulSignAsterisk = stringResource(R.string.settings_mul_sign_asterisk)
    val pctModeTitle = stringResource(R.string.settings_percentage_mode_title)
    val pctModeSubtitle = stringResource(R.string.settings_percentage_mode_subtitle)
    val pctModeRelative = stringResource(R.string.settings_percentage_mode_relative)
    val pctModeLiteral = stringResource(R.string.settings_percentage_mode_literal)
    val resetText = stringResource(R.string.settings_reset_defaults)
    val closeText = stringResource(R.string.action_close)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = dismissWithAnimation) {
                    Text(text = closeText)
                }
            }

            // Section 1: Retractable Theme Studio (Palettes, Appearance, AMOLED, Contrast, Surface Tint)
            val activePaletteLabel = paletteDisplayName(themePreferences.paletteMode)
            val activeAppearanceLabel = when (themePreferences.appearanceMode) {
                ThemeAppearanceMode.SYSTEM -> systemText
                ThemeAppearanceMode.LIGHT -> lightText
                ThemeAppearanceMode.DARK -> darkText
            }
            val (activeP, activeS, activeT) = swatchColorsForPalette(
                mode = themePreferences.paletteMode,
                customHue = localCustomHue,
                customChroma = localCustomChroma,
            )
            val themeStudioSummary = if (themePreferences.amoledBlack) {
                "$activePaletteLabel · $activeAppearanceLabel · AMOLED"
            } else {
                "$activePaletteLabel · $activeAppearanceLabel"
            }
            val contrastTitle = stringResource(R.string.settings_contrast_title)
            val contrastStandard = stringResource(R.string.settings_contrast_standard)
            val contrastMedium = stringResource(R.string.settings_contrast_medium)
            val contrastHigh = stringResource(R.string.settings_contrast_high)
            val tintPercent = (localSurfaceTint * 100f + 0.5f).toInt()
            val surfaceTintTitle = stringResource(R.string.settings_surface_tint_title, tintPercent)
            val surfaceTintSubtitle = stringResource(R.string.settings_surface_tint_subtitle)

            SectionHeading(title = stringResource(R.string.settings_section_appearance_typography))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // Card 0 of 8 in Appearance & Typography: Live Interactive Preview
            AppearanceLivePreviewCard(
                themePreferences = themePreferences.copy(
                    cornerRoundness = localCornerRoundness,
                    surfaceTintStrength = localSurfaceTint,
                    customSeedHue = localCustomHue,
                    customSeedChroma = localCustomChroma,
                ),
                shape = ExpressiveShapeDefaults.byIndex(index = 0, size = 8),
            )

            // Card 1 of 8 in Appearance & Typography: Retractable Theme Studio
            Surface(
                shape = ExpressiveShapeDefaults.byIndex(index = 1, size = 8),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ExpressiveShapeDefaults.byIndex(index = 1, size = 8)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Always-visible collapsible header showing active palette swatch & summary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (themePreferences.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                isThemeStudioExpanded = !isThemeStudioExpanded
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExpressiveThemeSwatch(
                            primaryColor = activeP,
                            secondaryColor = activeS,
                            tertiaryColor = activeT,
                            isDynamicSweep = themePreferences.paletteMode == ThemePaletteMode.DYNAMIC,
                            dynamicSweepColors = DynamicSweepGradientColors,
                            outlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                            modifier = Modifier.size(38.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_theme_studio_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = themeStudioSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = GeekulatorIcons.ChevronDown,
                                contentDescription = stringResource(
                                    if (isThemeStudioExpanded) R.string.cd_collapse_theme_studio
                                    else R.string.cd_expand_theme_studio,
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = themeChevronRotation },
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isThemeStudioExpanded,
                        enter = fadeIn(tween(170)) + expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                        exit = fadeOut(tween(120)) + shrinkVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Palette Swatch Grid
                            Text(
                                text = paletteHeading,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ThemePaletteMode.entries.forEach { palette ->
                                        val selected = themePreferences.paletteMode == palette
                                        val label = paletteDisplayName(palette)
                                        val (pColor, sColor, tColor) = swatchColorsForPalette(
                                            mode = palette,
                                            customHue = localCustomHue,
                                            customChroma = localCustomChroma,
                                        )
                                        val interactionSource = remember { MutableInteractionSource() }
                                        val isPressed by interactionSource.collectIsPressedAsState()

                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(84.dp)
                                                .expressivePressScale(
                                                    isPressed = isPressed,
                                                    pressedScale = themePreferences.motionBounceMode.pressedScale,
                                                    dampingRatio = themePreferences.motionBounceMode.dampingRatio,
                                                    stiffness = themePreferences.motionBounceMode.stiffness,
                                                )
                                                .clip(RoundedCornerShape(14.dp))
                                                .selectable(
                                                    selected = selected,
                                                    interactionSource = interactionSource,
                                                    indication = null,
                                                    role = Role.RadioButton,
                                                    onClick = {
                                                        if (themePreferences.hapticsEnabled) {
                                                            haptic.performHapticFeedback(
                                                                HapticFeedbackType.TextHandleMove,
                                                            )
                                                        }
                                                        onSelectPaletteMode(palette)
                                                    },
                                                )
                                                .padding(horizontal = 4.dp, vertical = 5.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .then(
                                                        if (selected) {
                                                            Modifier.border(
                                                                width = 2.5.dp,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                shape = CircleShape,
                                                            )
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .padding(4.dp),
                                            ) {
                                                ExpressiveThemeSwatch(
                                                    primaryColor = pColor,
                                                    secondaryColor = sColor,
                                                    tertiaryColor = tColor,
                                                    isDynamicSweep = palette == ThemePaletteMode.DYNAMIC,
                                                    dynamicSweepColors = DynamicSweepGradientColors,
                                                    outlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                if (selected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(20.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            imageVector = GeekulatorIcons.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                modifier = Modifier.padding(top = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // Custom Seed Color Sliders (visible when Custom palette is selected)
                            AnimatedVisibility(
                                visible = themePreferences.paletteMode == ThemePaletteMode.CUSTOM,
                                enter = expandVertically(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                ) + fadeIn(tween(180)),
                                exit = shrinkVertically(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                ) + fadeOut(tween(120)),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_custom_seed_hue_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Color.hsl(
                                                            localCustomHue.coerceIn(0f, 360f),
                                                            localCustomChroma.coerceIn(0.25f, 1f),
                                                            0.52f,
                                                        ),
                                                    ),
                                            )
                                        }
                                        // Rainbow hue reference bar
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.horizontalGradient(
                                                        colors = listOf(
                                                            Color.hsl(0f, 0.85f, 0.55f),
                                                            Color.hsl(60f, 0.85f, 0.55f),
                                                            Color.hsl(120f, 0.85f, 0.50f),
                                                            Color.hsl(180f, 0.85f, 0.50f),
                                                            Color.hsl(240f, 0.85f, 0.58f),
                                                            Color.hsl(300f, 0.85f, 0.55f),
                                                            Color.hsl(360f, 0.85f, 0.55f),
                                                        ),
                                                    ),
                                                ),
                                        )
                                        Slider(
                                            value = localCustomHue,
                                            onValueChange = { localCustomHue = it },
                                            onValueChangeFinished = {
                                                onChangeCustomSeedColor(localCustomHue, localCustomChroma)
                                            },
                                            valueRange = 0f..360f,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.settings_custom_seed_chroma_title,
                                                (localCustomChroma * 100f + 0.5f).toInt(),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Slider(
                                            value = localCustomChroma,
                                            onValueChange = { localCustomChroma = it },
                                            onValueChangeFinished = {
                                                onChangeCustomSeedColor(localCustomHue, localCustomChroma)
                                            },
                                            valueRange = 0.25f..1.0f,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            // Appearance Mode (System / Light / Dark)
                            Text(
                                text = themeHeading,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Surface(
                                    shape = ExpressiveShapeDefaults.byIndex(index = 0, size = 7),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val appearanceOptions = listOf(
                                            ThemeAppearanceMode.SYSTEM to systemText,
                                            ThemeAppearanceMode.LIGHT to lightText,
                                            ThemeAppearanceMode.DARK to darkText,
                                        )
                                        appearanceOptions.forEach { (mode, label) ->
                                            val isSelected = themePreferences.appearanceMode == mode
                                            ExpressiveSegmentPill(
                                                label = label,
                                                selected = isSelected,
                                                onClick = {
                                                    if (themePreferences.hapticsEnabled) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    onSelectAppearanceMode(mode)
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }

                                // Enhanced Pure Black (AMOLED) toggle
                                ExpressivePreferenceSwitchCard(
                                    title = amoledTitle,
                                    subtitle = amoledSubtitle,
                                    checked = themePreferences.amoledBlack,
                                    shape = ExpressiveShapeDefaults.byIndex(index = 1, size = 7),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    onCheckedChange = { enabled ->
                                        if (themePreferences.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onToggleAmoledBlack(enabled)
                                    },
                                )

                                // Contrast Level (Standard / Medium / High)
                                Surface(
                                    shape = ExpressiveShapeDefaults.byIndex(index = 2, size = 7),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = contrastTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            val contrastOptions = listOf(
                                                ThemeContrastLevel.STANDARD to contrastStandard,
                                                ThemeContrastLevel.MEDIUM to contrastMedium,
                                                ThemeContrastLevel.HIGH to contrastHigh,
                                            )
                                            contrastOptions.forEach { (level, label) ->
                                                ExpressiveSegmentPill(
                                                    label = label,
                                                    selected = themePreferences.contrastLevel == level,
                                                    onClick = {
                                                        if (themePreferences.hapticsEnabled) {
                                                            haptic.performHapticFeedback(
                                                                HapticFeedbackType.TextHandleMove,
                                                            )
                                                        }
                                                        onSelectContrastLevel(level)
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Palette Personality (Tonal Spot / Vibrant / Expressive / Monochrome)
                                val isDynamicActive =
                                    themePreferences.paletteMode == ThemePaletteMode.DYNAMIC &&
                                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                                Surface(
                                    shape = ExpressiveShapeDefaults.byIndex(index = 3, size = 7),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = if (isDynamicActive) 0.50f else 1f
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_palette_style_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(
                                                if (isDynamicActive) {
                                                    R.string.settings_surface_tint_dynamic_disabled
                                                } else {
                                                    R.string.settings_palette_style_subtitle
                                                },
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        val styleRows = listOf(
                                            listOf(
                                                PaletteStyle.TONAL_SPOT to stringResource(R.string.settings_palette_style_tonal),
                                                PaletteStyle.VIBRANT to stringResource(R.string.settings_palette_style_vibrant),
                                            ),
                                            listOf(
                                                PaletteStyle.EXPRESSIVE to stringResource(R.string.settings_palette_style_expressive),
                                                PaletteStyle.MONOCHROME to stringResource(R.string.settings_palette_style_mono),
                                            ),
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            styleRows.forEach { rowItems ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    rowItems.forEach { (style, label) ->
                                                        ExpressiveSegmentPill(
                                                            label = label,
                                                            selected = themePreferences.paletteStyle == style,
                                                            onClick = {
                                                                if (!isDynamicActive) {
                                                                    if (themePreferences.hapticsEnabled) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    onSelectPaletteStyle(style)
                                                                }
                                                            },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Surface Accent Tint Intensity Slider (locked when Material You Dynamic Color is active)
                                val tintCardSubtitle = if (isDynamicActive) {
                                    stringResource(R.string.settings_surface_tint_dynamic_disabled)
                                } else {
                                    surfaceTintSubtitle
                                }
                                Surface(
                                    shape = ExpressiveShapeDefaults.byIndex(index = 4, size = 7),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = if (isDynamicActive) 0.50f else 1f
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = surfaceTintTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = tintCardSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        ExpressiveHapticSlider(
                                            value = localSurfaceTint,
                                            enabled = !isDynamicActive,
                                            onValueChange = { localSurfaceTint = it },
                                            onValueChangeFinished = {
                                                onChangeSurfaceTintStrength(localSurfaceTint)
                                            },
                                            valueRange = 0f..1f,
                                            hapticsEnabled = themePreferences.hapticsEnabled,
                                            hapticStyle = themePreferences.hapticStyle,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }

                                // Classic red Clear/Delete key colors toggle
                                ExpressivePreferenceSwitchCard(
                                    title = stringResource(R.string.settings_classic_destructive_title),
                                    subtitle = stringResource(R.string.settings_classic_destructive_subtitle),
                                    checked = themePreferences.classicDestructiveColors,
                                    shape = ExpressiveShapeDefaults.byIndex(index = 5, size = 7),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    onCheckedChange = { enabled ->
                                        if (themePreferences.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onToggleClassicDestructiveColors(enabled)
                                    },
                                )

                                // Adapt launcher icon to selected theme toggle (last item inside Theme Studio)
                                ExpressivePreferenceSwitchCard(
                                    title = stringResource(R.string.settings_adapt_app_icon_title),
                                    subtitle = stringResource(R.string.settings_adapt_app_icon_subtitle),
                                    checked = themePreferences.adaptAppIconToTheme,
                                    shape = ExpressiveShapeDefaults.byIndex(index = 6, size = 7),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    onCheckedChange = { enabled ->
                                        if (themePreferences.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onToggleAdaptAppIconToTheme(enabled)
                                    },
                                )
                            }
                        }
                    }
                }
            }

                // Card 2 of 8 in Appearance & Typography: Key Color Layout
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 2, size = 8),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_key_color_layout_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.settings_key_color_layout_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val layoutOptions = listOf(
                                KeyColorLayout.MINIMAL to stringResource(R.string.settings_key_color_minimal),
                                KeyColorLayout.BALANCED to stringResource(R.string.settings_key_color_balanced),
                                KeyColorLayout.VIBRANT to stringResource(R.string.settings_key_color_vibrant),
                            )
                            layoutOptions.forEach { (layout, label) ->
                                ExpressiveSegmentPill(
                                    label = label,
                                    selected = themePreferences.keyColorLayout == layout,
                                    onClick = {
                                        if (themePreferences.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelectKeyColorLayout(layout)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Card 3 of 8 in Appearance & Typography: Key Corner Roundness Slider
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 3, size = 8),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = cornerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = cornerSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ExpressiveHapticSlider(
                            value = localCornerRoundness,
                            onValueChange = { localCornerRoundness = it },
                            onValueChangeFinished = {
                                onChangeCornerRoundness(localCornerRoundness)
                            },
                            valueRange = 0.01f..1.00f,
                            hapticsEnabled = themePreferences.hapticsEnabled,
                            hapticStyle = themePreferences.hapticStyle,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Card 4 of 8 in Appearance & Typography: Tonal Key Outlines toggle
                ExpressivePreferenceSwitchCard(
                    title = bordersTitle,
                    subtitle = bordersSubtitle,
                    checked = themePreferences.showKeyBorders,
                    shape = ExpressiveShapeDefaults.byIndex(index = 4, size = 8),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleShowKeyBorders(enabled)
                    },
                )

                // Card 5 of 8 in Appearance & Typography: Neighbor Key Ripple toggle
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_neighbor_ripple_title),
                    subtitle = stringResource(R.string.settings_neighbor_ripple_subtitle),
                    checked = themePreferences.neighborRippleEnabled,
                    shape = ExpressiveShapeDefaults.byIndex(index = 5, size = 8),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleNeighborRippleEnabled(enabled)
                    },
                )

                // Card 3 of 5 in Appearance & Typography: App Font Picker Dropdown
                val customFontLoaded = !themePreferences.customFontPath.isNullOrBlank()
                val customFontLabel = if (customFontLoaded) {
                    stringResource(
                        R.string.settings_font_custom_named,
                        themePreferences.customFontName ?: "Custom",
                    )
                } else {
                    stringResource(R.string.settings_font_custom)
                }
                val fontOptions = listOf(
                    AppFontFamily.INTER to stringResource(R.string.settings_font_inter),
                    AppFontFamily.RUBIK to stringResource(R.string.settings_font_rubik),
                    AppFontFamily.GOOGLE_SANS to stringResource(R.string.settings_font_google_sans),
                    AppFontFamily.GOOGLE_SANS_TEXT to stringResource(R.string.settings_font_google_sans_text),
                    AppFontFamily.GOOGLE_SANS_FLEX to stringResource(R.string.settings_font_google_sans_flex),
                    AppFontFamily.COMPUTER_MODERN to stringResource(R.string.settings_font_computer_modern),
                    AppFontFamily.DEVICE_DEFAULT to stringResource(R.string.settings_font_device_default),
                    AppFontFamily.CUSTOM to customFontLabel,
                )
                val activeFontLabel = fontOptions
                    .firstOrNull { it.first == themePreferences.fontFamily }
                    ?.second
                    ?: stringResource(R.string.settings_font_inter)

                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 6, size = 8),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapeDefaults.byIndex(index = 6, size = 8)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    isFontExpanded = !isFontExpanded
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_font_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = activeFontLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = resolveAppFontFamily(
                                            themePreferences.fontFamily,
                                            themePreferences.customFontPath,
                                        ),
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = fontChevronRotation },
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isFontExpanded,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + fadeOut(tween(130)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                fontOptions.forEachIndexed { idx, (font, label) ->
                                    val isSelected = themePreferences.fontFamily == font
                                    val optionShape = ExpressiveShapeDefaults.byIndex(
                                        index = idx,
                                        size = fontOptions.size,
                                        outerCorner = 16.dp,
                                        innerCorner = 6.dp,
                                    )
                                    val previewFamily = remember(font, themePreferences.customFontPath) {
                                        resolveAppFontFamily(font, themePreferences.customFontPath)
                                    }
                                    val isCustomRow = font == AppFontFamily.CUSTOM
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(optionShape)
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                            )
                                            .clickable {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                                if (isCustomRow && !customFontLoaded) {
                                                    onImportCustomFont()
                                                } else {
                                                    isFontExpanded = false
                                                    if (!isSelected) {
                                                        onSelectFontFamily(font)
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = previewFamily,
                                                    fontWeight = if (isSelected) {
                                                        FontWeight.SemiBold
                                                    } else {
                                                        FontWeight.Medium
                                                    },
                                                ),
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = if (isCustomRow && !customFontLoaded) {
                                                    stringResource(R.string.settings_font_custom_hint)
                                                } else {
                                                    "123 + 45 = 168 · sin(π/2)"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = previewFamily,
                                                ),
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (isCustomRow && customFontLoaded) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(PillShape)
                                                        .background(
                                                            if (isSelected) {
                                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                                            },
                                                        )
                                                        .clickable {
                                                            if (themePreferences.hapticsEnabled) {
                                                                haptic.performHapticFeedback(
                                                                    HapticFeedbackType.TextHandleMove,
                                                                )
                                                            }
                                                            onImportCustomFont()
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.settings_font_custom_change),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = if (isSelected) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.primary
                                                        },
                                                    )
                                                }
                                            }
                                            if (isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Card 4 of 5 in Appearance & Typography: Use Computer Modern (LaTeX) font for formulas
                val isGlobalLatexFont = themePreferences.fontFamily == AppFontFamily.COMPUTER_MODERN
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_latex_font_formulas_title),
                    subtitle = stringResource(
                        if (isGlobalLatexFont) {
                            R.string.settings_latex_font_formulas_disabled_subtitle
                        } else {
                            R.string.settings_latex_font_formulas_subtitle
                        },
                    ),
                    checked = isGlobalLatexFont || themePreferences.useLatexFontForFormulas,
                    enabled = !isGlobalLatexFont,
                    shape = ExpressiveShapeDefaults.byIndex(index = 7, size = 8),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleUseLatexFontForFormulas(enabled)
                    },
                )
            }

            // Section 2: Interaction & Display
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeading(title = stringResource(R.string.settings_section_interaction_display))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0 of 5: Tactile Haptic Feedback toggle
                ExpressivePreferenceSwitchCard(
                    title = hapticsTitle,
                    subtitle = hapticsSubtitle,
                    checked = themePreferences.hapticsEnabled,
                    shape = ExpressiveShapeDefaults.byIndex(index = 0, size = 6),
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            ExpressiveHaptics.perform(
                                hostView,
                                true,
                                themePreferences.hapticStyle,
                                ExpressiveHaptics.Event.SELECTION,
                            )
                        }
                        onToggleHapticsEnabled(enabled)
                    },
                )

                // Card 1 of 5: Haptic Style (Soft / Crisp / Tactile)
                val hapticStyleAlpha by animateFloatAsState(
                    targetValue = if (themePreferences.hapticsEnabled) 1f else 0.48f,
                    animationSpec = tween(180),
                    label = "haptic_style_alpha",
                )
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 1, size = 6),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = hapticStyleAlpha },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_haptic_style_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.settings_haptic_style_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val hapticOptions = listOf(
                                HapticStyle.SOFT to stringResource(R.string.settings_haptic_soft),
                                HapticStyle.CRISP to stringResource(R.string.settings_haptic_crisp),
                                HapticStyle.TACTILE to stringResource(R.string.settings_haptic_tactile),
                            )
                            hapticOptions.forEach { (style, label) ->
                                ExpressiveSegmentPill(
                                    label = label,
                                    selected = themePreferences.hapticStyle == style,
                                    onClick = {
                                        if (themePreferences.hapticsEnabled) {
                                            ExpressiveHaptics.perform(
                                                hostView,
                                                true,
                                                style,
                                                ExpressiveHaptics.Event.KEY_COMMIT,
                                            )
                                            onSelectHapticStyle(style)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Card 2 of 6: Display Undo / Redo symbolic buttons toggle
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_undo_redo_title),
                    subtitle = stringResource(R.string.settings_undo_redo_subtitle),
                    checked = themePreferences.showUndoRedoButtons,
                    shape = ExpressiveShapeDefaults.byIndex(index = 2, size = 6),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleShowUndoRedoButtons(enabled)
                    },
                )

                // Card 3 of 6: Display Copy / Paste symbolic buttons toggle
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_copy_paste_title),
                    subtitle = stringResource(R.string.settings_copy_paste_subtitle),
                    checked = themePreferences.showCopyPasteButtons,
                    shape = ExpressiveShapeDefaults.byIndex(index = 3, size = 6),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleShowCopyPasteButtons(enabled)
                    },
                )

                // Card 4 of 6: Formula Copy LaTeX button toggle (disabled by default)
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_formula_latex_copy_title),
                    subtitle = stringResource(R.string.settings_formula_latex_copy_subtitle),
                    checked = themePreferences.showFormulaLatexCopyButton,
                    shape = ExpressiveShapeDefaults.byIndex(index = 4, size = 6),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleShowFormulaLatexCopyButton(enabled)
                    },
                )

                // Card 5 of 6: Pre-fill example expressions when adding to 2D Graphing
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_prefill_graph_examples_title),
                    subtitle = stringResource(R.string.settings_prefill_graph_examples_subtitle),
                    checked = themePreferences.prefillGraphExamples,
                    shape = ExpressiveShapeDefaults.byIndex(index = 5, size = 6),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onTogglePrefillGraphExamples(enabled)
                    },
                )
            }

            // Section 3: Calculation & Formatting
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeading(title = stringResource(R.string.settings_section_calculation))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0 of 4: Display Precision Stepper (1..12 digits) + Auto toggle
                val precisionCfg = themePreferences.displayPrecision
                val isAutoPrecision = precisionCfg.isAuto
                val manualDigits = precisionCfg.digits.coerceIn(
                    DisplayPrecisionConfig.MIN_DIGITS,
                    DisplayPrecisionConfig.MAX_DIGITS,
                )
                val canDecrement = !isAutoPrecision && manualDigits > DisplayPrecisionConfig.MIN_DIGITS
                val canIncrement = !isAutoPrecision && manualDigits < DisplayPrecisionConfig.MAX_DIGITS
                val stepperAlpha by animateFloatAsState(
                    targetValue = if (isAutoPrecision) 0.45f else 1f,
                    animationSpec = tween(180),
                    label = "precision_stepper_alpha",
                )
                val minusAlpha by animateFloatAsState(
                    targetValue = if (canDecrement) 1f else 0.36f,
                    animationSpec = tween(160),
                    label = "precision_minus_alpha",
                )
                val plusAlpha by animateFloatAsState(
                    targetValue = if (canIncrement) 1f else 0.36f,
                    animationSpec = tween(160),
                    label = "precision_plus_alpha",
                )
                val decDesc = stringResource(R.string.cd_precision_decrease)
                val incDesc = stringResource(R.string.cd_precision_increase)

                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 0, size = 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_precision_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_precision_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Auto mode toggle row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .clickable {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectDisplayPrecision(
                                        precisionCfg.copy(isAuto = !isAutoPrecision),
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_precision_auto_mode),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Switch(
                                checked = isAutoPrecision,
                                onCheckedChange = { checked ->
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectDisplayPrecision(precisionCfg.copy(isAuto = checked))
                                },
                            )
                        }

                        // Manual stepper (- [digits] +), visually disabled when Auto is active
                        val minusIconColor = if (canDecrement) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val plusIconColor = if (canIncrement) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = stepperAlpha }
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val latestManualDigits by rememberUpdatedState(manualDigits)
                            val latestPrecisionCfg by rememberUpdatedState(precisionCfg)
                            val minusInteraction = remember { MutableInteractionSource() }
                            val minusPressed by minusInteraction.collectIsPressedAsState()
                            LaunchedEffect(minusPressed, isAutoPrecision) {
                                if (!minusPressed || isAutoPrecision) return@LaunchedEffect
                                delay(340L)
                                var step = 0
                                while (true) {
                                    val cur = latestManualDigits
                                    if (cur <= DisplayPrecisionConfig.MIN_DIGITS) {
                                        performBoundaryRejectHaptic()
                                        break
                                    }
                                    val next = cur - 1
                                    ExpressiveHaptics.perform(
                                        hostView,
                                        themePreferences.hapticsEnabled,
                                        themePreferences.hapticStyle,
                                        ExpressiveHaptics.Event.SELECTION,
                                    )
                                    onSelectDisplayPrecision(
                                        latestPrecisionCfg.copy(isAuto = false, digits = next),
                                    )
                                    step++
                                    val delayMs = (220L - step * 26L).coerceAtLeast(85L)
                                    delay(delayMs)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .then(
                                        if (canDecrement) {
                                            Modifier.expressivePressScale(
                                                isPressed = minusPressed,
                                                pressedScale = themePreferences.motionBounceMode.pressedScale,
                                                dampingRatio = themePreferences.motionBounceMode.dampingRatio,
                                                stiffness = themePreferences.motionBounceMode.stiffness,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .graphicsLayer { alpha = minusAlpha }
                                    .clip(CircleShape)
                                    .background(
                                        if (canDecrement) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    )
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = decDesc
                                    }
                                    .clickable(
                                        enabled = !isAutoPrecision,
                                        interactionSource = minusInteraction,
                                        indication = null,
                                    ) {
                                        if (canDecrement) {
                                            val next = manualDigits - 1
                                            if (themePreferences.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onSelectDisplayPrecision(
                                                precisionCfg.copy(isAuto = false, digits = next),
                                            )
                                        } else {
                                            performBoundaryRejectHaptic()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.size(14.dp)) {
                                    val strokePx = 2.2.dp.toPx()
                                    val cy = size.height / 2f
                                    drawLine(
                                        color = minusIconColor,
                                        start = Offset(1.dp.toPx(), cy),
                                        end = Offset(size.width - 1.dp.toPx(), cy),
                                        strokeWidth = strokePx,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                AnimatedContent(
                                    targetState = manualDigits,
                                    transitionSpec = {
                                        val dir = if (targetState >= initialState) 1 else -1
                                        (slideInVertically(tween(150)) { it * dir / 2 } + fadeIn(tween(150)))
                                            .togetherWith(
                                                slideOutVertically(tween(110)) { -it * dir / 2 } + fadeOut(tween(110)),
                                            )
                                    },
                                    label = "precision_digit_value",
                                ) { count ->
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.settings_precision_digits_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            val plusInteraction = remember { MutableInteractionSource() }
                            val plusPressed by plusInteraction.collectIsPressedAsState()
                            LaunchedEffect(plusPressed, isAutoPrecision) {
                                if (!plusPressed || isAutoPrecision) return@LaunchedEffect
                                delay(340L)
                                var step = 0
                                while (true) {
                                    val cur = latestManualDigits
                                    if (cur >= DisplayPrecisionConfig.MAX_DIGITS) {
                                        performBoundaryRejectHaptic()
                                        break
                                    }
                                    val next = cur + 1
                                    ExpressiveHaptics.perform(
                                        hostView,
                                        themePreferences.hapticsEnabled,
                                        themePreferences.hapticStyle,
                                        ExpressiveHaptics.Event.SELECTION,
                                    )
                                    onSelectDisplayPrecision(
                                        latestPrecisionCfg.copy(isAuto = false, digits = next),
                                    )
                                    step++
                                    val delayMs = (220L - step * 26L).coerceAtLeast(85L)
                                    delay(delayMs)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .then(
                                        if (canIncrement) {
                                            Modifier.expressivePressScale(
                                                isPressed = plusPressed,
                                                pressedScale = themePreferences.motionBounceMode.pressedScale,
                                                dampingRatio = themePreferences.motionBounceMode.dampingRatio,
                                                stiffness = themePreferences.motionBounceMode.stiffness,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .graphicsLayer { alpha = plusAlpha }
                                    .clip(CircleShape)
                                    .background(
                                        if (canIncrement) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    )
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = incDesc
                                    }
                                    .clickable(
                                        enabled = !isAutoPrecision,
                                        interactionSource = plusInteraction,
                                        indication = null,
                                    ) {
                                        if (canIncrement) {
                                            val next = manualDigits + 1
                                            if (themePreferences.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onSelectDisplayPrecision(
                                                precisionCfg.copy(isAuto = false, digits = next),
                                            )
                                        } else {
                                            performBoundaryRejectHaptic()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.size(14.dp)) {
                                    val strokePx = 2.2.dp.toPx()
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    drawLine(
                                        color = plusIconColor,
                                        start = Offset(1.dp.toPx(), cy),
                                        end = Offset(size.width - 1.dp.toPx(), cy),
                                        strokeWidth = strokePx,
                                        cap = StrokeCap.Round,
                                    )
                                    drawLine(
                                        color = plusIconColor,
                                        start = Offset(cx, 1.dp.toPx()),
                                        end = Offset(cx, size.height - 1.dp.toPx()),
                                        strokeWidth = strokePx,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }
                    }
                }

                // Card 1 of 4: Output Number Format Selector (1,234.56 vs 1.234,56)
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 1, size = 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = numFormatTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = numFormatSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ExpressiveSegmentPill(
                                label = numFormatDot,
                                selected = themePreferences.numberFormatStyle ==
                                    NumberFormatStyle.DOT_DECIMAL,
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectNumberFormatStyle(NumberFormatStyle.DOT_DECIMAL)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ExpressiveSegmentPill(
                                label = numFormatComma,
                                selected = themePreferences.numberFormatStyle ==
                                    NumberFormatStyle.COMMA_DECIMAL,
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectNumberFormatStyle(NumberFormatStyle.COMMA_DECIMAL)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Card 2 of 4: Multiplication Sign Selector (× vs *)
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 2, size = 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = mulSignTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = mulSignSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ExpressiveSegmentPill(
                                label = mulSignCross,
                                selected = themePreferences.multiplicationSignStyle ==
                                    MultiplicationSignStyle.CROSS,
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectMultiplicationSignStyle(MultiplicationSignStyle.CROSS)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ExpressiveSegmentPill(
                                label = mulSignAsterisk,
                                selected = themePreferences.multiplicationSignStyle ==
                                    MultiplicationSignStyle.ASTERISK,
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectMultiplicationSignStyle(
                                        MultiplicationSignStyle.ASTERISK,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Card 3 of 4: Percentage Behavior Selector (Relative vs Literal)
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 3, size = 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = pctModeTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = pctModeSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ExpressiveSegmentPill(
                                label = pctModeRelative,
                                selected = themePreferences.percentageMode ==
                                    PercentageMode.RELATIVE,
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectPercentageMode(PercentageMode.RELATIVE)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ExpressiveSegmentPill(
                                label = pctModeLiteral,
                                selected = themePreferences.percentageMode ==
                                    PercentageMode.LITERAL,
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectPercentageMode(PercentageMode.LITERAL)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Section 4: Navigation & Modes (Collapsible grouped cards)
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeading(title = stringResource(R.string.settings_section_navigation))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0 of 2: Keypad Modes Dropdown
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 0, size = 2),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapeDefaults.byIndex(index = 0, size = 2)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    isKeypadModesExpanded = !isKeypadModesExpanded
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_section_keypad_modes),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.settings_keypad_modes_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = keypadModesChevronRotation },
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = isKeypadModesExpanded,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + fadeOut(tween(130)),
                        ) {
                            Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                                KeypadModesReorderSection(
                                    themePreferences = themePreferences,
                                    onReorderModes = onReorderKeypadModes,
                                    onToggleModeEnabled = onToggleKeypadModeEnabled,
                                )
                            }
                        }
                    }
                }

                // Card 1 of 2: Bottom Navigation Tabs Dropdown
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 1, size = 2),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapeDefaults.byIndex(index = 1, size = 2)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    isTabsExpanded = !isTabsExpanded
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_section_tabs),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.settings_tabs_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = tabsChevronRotation },
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = isTabsExpanded,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + fadeOut(tween(130)),
                        ) {
                            Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                                NavigationTabsReorderSection(
                                    themePreferences = themePreferences,
                                    allPlugins = registeredFeatures,
                                    onReorderTabs = onReorderTabs,
                                    onToggleTabEnabled = onToggleTabEnabled,
                                )
                            }
                        }
                    }
                }
            }

            // Section 5: System & Data (Language, Keep Screen On, Session Backup)
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeading(title = stringResource(R.string.settings_section_system_data))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Card 0 of 3: App Language Dropdown
                Surface(
                    shape = ExpressiveShapeDefaults.byIndex(index = 0, size = 3),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapeDefaults.byIndex(index = 0, size = 3)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val languageOptions = listOf(
                            AppLanguageMode.SYSTEM to langSystem,
                            AppLanguageMode.ENGLISH to langEn,
                            AppLanguageMode.PORTUGUESE_BR to langPtBr,
                            AppLanguageMode.SPANISH to langEs,
                            AppLanguageMode.FRENCH to langFr,
                            AppLanguageMode.GERMAN to langDe,
                        )
                        val activeLanguageLabel = languageOptions
                            .firstOrNull { it.first == themePreferences.languageMode }
                            ?.second
                            ?: langSystem
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    isLanguageExpanded = !isLanguageExpanded
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = languageTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = activeLanguageLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = languageChevronRotation },
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = isLanguageExpanded,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + fadeOut(tween(130)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                languageOptions.forEachIndexed { idx, (mode, label) ->
                                    val isSelected = themePreferences.languageMode == mode
                                    val optionShape = ExpressiveShapeDefaults.byIndex(
                                        index = idx,
                                        size = languageOptions.size,
                                        outerCorner = 16.dp,
                                        innerCorner = 6.dp,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(optionShape)
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                            )
                                            .clickable {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                                isLanguageExpanded = false
                                                if (!isSelected) {
                                                    onSelectLanguageMode(mode)
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isSelected) {
                                                    FontWeight.SemiBold
                                                } else {
                                                    FontWeight.Normal
                                                },
                                            ),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Card 1 of 3: Keep Screen On toggle
                ExpressivePreferenceSwitchCard(
                    title = stringResource(R.string.settings_keep_screen_on_title),
                    subtitle = stringResource(R.string.settings_keep_screen_on_subtitle),
                    checked = themePreferences.keepScreenOn,
                    shape = ExpressiveShapeDefaults.byIndex(index = 1, size = 3),
                    onCheckedChange = { enabled ->
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleKeepScreenOn(enabled)
                    },
                )

                // Card 2 of 3/4: Session Backup (Export / Import JSON) — bottom corners morph smoothly when Developer Options appears
                val backupBottomCorner by animateDpAsState(
                    targetValue = if (themePreferences.developerMenuUnlocked) 6.dp else 24.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "backup_card_bottom_corner",
                )
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 6.dp,
                        bottomStart = backupBottomCorner,
                        bottomEnd = backupBottomCorner,
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_section_backup),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_backup_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        var includeThemeInBackup by remember { mutableStateOf(true) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_backup_include_theme),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = includeThemeInBackup,
                                onCheckedChange = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    includeThemeInBackup = it
                                },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onExportSessionBackup(includeThemeInBackup)
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.ExportBackup,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.settings_backup_export))
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (themePreferences.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onImportSessionBackup()
                                },
                                shape = PillShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = GeekulatorIcons.ImportBackup,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.settings_backup_import))
                            }
                        }
                    }
                }

                // Card 3 of 4 (Animated unlock): Developer Options entry
                AnimatedVisibility(
                    visible = themePreferences.developerMenuUnlocked,
                    enter = fadeIn(tween(200)) + expandVertically(clip = true),
                    exit = fadeOut(tween(150)) + shrinkVertically(clip = true),
                ) {
                    val devCardShape = ExpressiveShapeDefaults.byIndex(index = 3, size = 4)
                    Surface(
                        shape = devCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(devCardShape)
                            .clickable {
                                if (themePreferences.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                dismissWithAnimation()
                                onOpenDeveloperOptions()
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.dev_menu_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.dev_menu_settings_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = GeekulatorIcons.ChevronDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer { rotationZ = -90f },
                            )
                        }
                    }
                }
            }

            // Section 6: About & Updates (GitHub + Self-Updater)
            SectionHeading(title = stringResource(R.string.settings_section_about_updates))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Card 1 of 2: GitHub Repository Link
                val githubCardShape = ExpressiveShapeDefaults.byIndex(index = 0, size = 2)
                Surface(
                    shape = githubCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(githubCardShape)
                        .clickable {
                            if (themePreferences.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onOpenGitHub()
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExpressiveIconBadge(
                            icon = GeekulatorIcons.GitHub,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_github_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_github_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = GeekulatorIcons.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Card 2 of 2: GitHub Releases Self-Updater
                val updatesCardShape = ExpressiveShapeDefaults.byIndex(index = 1, size = 2)
                Surface(
                    shape = updatesCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val logoContext = androidx.compose.ui.platform.LocalContext.current
                            val devSteps3 = stringResource(R.string.dev_unlock_steps_remaining, 3)
                            val devSteps2 = stringResource(R.string.dev_unlock_steps_remaining, 2)
                            val devSteps1 = stringResource(R.string.dev_unlock_steps_remaining, 1)
                            val devActivatedMsg = stringResource(R.string.dev_unlock_activated)
                            val logoInteraction = remember { MutableInteractionSource() }
                            val logoPressed by logoInteraction.collectIsPressedAsState()
                            val logoBounce = themePreferences.motionBounceMode
                            val logoScope = rememberCoroutineScope()
                            val logoTilt = remember { Animatable(0f) }
                            val logoPulse = remember { Animatable(1f) }
                            var logoTapCount by remember { mutableIntStateOf(0) }
                            var activeToast by remember { mutableStateOf<android.widget.Toast?>(null) }
                            val resolvedAppIconAlias = remember(themePreferences) {
                                com.geekulator.app.ui.theme.AppIconManager.resolveTargetAlias(themePreferences)
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .expressivePressScale(
                                        isPressed = logoPressed,
                                        pressedScale = logoBounce.pressedScale,
                                        dampingRatio = logoBounce.dampingRatio,
                                        stiffness = logoBounce.stiffness,
                                    )
                                    .graphicsLayer {
                                        rotationZ = logoTilt.value
                                        scaleX = logoPulse.value
                                        scaleY = logoPulse.value
                                    }
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable(
                                        interactionSource = logoInteraction,
                                        indication = null,
                                    ) {
                                        if (themePreferences.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        logoScope.launch {
                                            logoPulse.snapTo(1.10f)
                                            logoPulse.animateTo(
                                                1f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.45f,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            )
                                        }
                                        logoScope.launch {
                                            logoTilt.animateTo(
                                                -10f,
                                                animationSpec = tween(70, easing = FastOutSlowInEasing),
                                            )
                                            logoTilt.animateTo(
                                                8f,
                                                animationSpec = tween(90, easing = FastOutSlowInEasing),
                                            )
                                            logoTilt.animateTo(
                                                0f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.50f,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            )
                                        }
                                        if (!themePreferences.developerMenuUnlocked) {
                                            logoTapCount += 1
                                            val remaining = 5 - logoTapCount
                                            if (logoTapCount in 2..4) {
                                                val msg = when (remaining) {
                                                    3 -> devSteps3
                                                    2 -> devSteps2
                                                    else -> devSteps1
                                                }
                                                activeToast?.cancel()
                                                activeToast = android.widget.Toast.makeText(
                                                    logoContext,
                                                    msg,
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).also { it.show() }
                                            } else if (logoTapCount >= 5) {
                                                activeToast?.cancel()
                                                activeToast = android.widget.Toast.makeText(
                                                    logoContext,
                                                    devActivatedMsg,
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).also { it.show() }
                                                onUnlockDeveloperMenu()
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                AdaptiveLauncherIconPreview(
                                    alias = resolvedAppIconAlias,
                                    size = 42.dp,
                                    cornerRadius = 13.dp,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_updates_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = AppVersion.current.displayTag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_updates_build_label,
                                            AppVersion.current.buildNumber,
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.65f,
                                        ),
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = updateUiState,
                            contentKey = { it::class },
                            transitionSpec = {
                                (fadeIn(tween(180)) togetherWith fadeOut(tween(140)))
                                    .using(SizeTransform(clip = false))
                            },
                            label = "settings_update_state",
                        ) { state ->
                            when (state) {
                                AppUpdateUiState.Idle -> {
                                    FilledTonalButton(
                                        onClick = {
                                            if (themePreferences.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onCheckForUpdates()
                                        },
                                        shape = PillShape,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(text = stringResource(R.string.settings_updates_check_button))
                                    }
                                }

                                AppUpdateUiState.Checking -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_updates_checking),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(PillShape),
                                        )
                                    }
                                }

                                is AppUpdateUiState.UpToDate -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.settings_updates_up_to_date,
                                                state.currentVersion,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onCheckForUpdates()
                                            },
                                            shape = PillShape,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = stringResource(R.string.settings_updates_check_button))
                                        }
                                    }
                                }

                                is AppUpdateUiState.UpdateAvailable -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.settings_updates_available_title,
                                                state.release.versionName,
                                            ),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (state.release.releaseNotes.isNotBlank()) {
                                            ReleaseNotesHighlightsList(
                                                rawReleaseNotes = state.release.releaseNotes,
                                                maxItems = 5,
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onDownloadOrInstallUpdate()
                                            },
                                            shape = PillShape,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (state.alreadyDownloaded) {
                                                        R.string.settings_updates_install_ready
                                                    } else {
                                                        R.string.settings_updates_download_install
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                }

                                is AppUpdateUiState.Downloading -> {
                                    val progressFraction = state.progressFraction
                                    val animatedProgress by animateFloatAsState(
                                        targetValue = progressFraction ?: 0f,
                                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                                        label = "settings_download_progress",
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = if (progressFraction != null) {
                                                stringResource(
                                                    R.string.settings_updates_downloading,
                                                    (progressFraction * 100f).roundToInt(),
                                                )
                                            } else {
                                                stringResource(R.string.settings_updates_downloading_indeterminate)
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (progressFraction != null) {
                                            LinearProgressIndicator(
                                                progress = { animatedProgress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(PillShape),
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(PillShape),
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onCancelUpdateDownload()
                                            },
                                            shape = PillShape,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = stringResource(R.string.settings_updates_cancel))
                                        }
                                    }
                                }

                                is AppUpdateUiState.ReadyToInstall -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.settings_updates_available_title,
                                                state.release.versionName,
                                            ),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Button(
                                            onClick = {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onDownloadOrInstallUpdate()
                                            },
                                            shape = PillShape,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = stringResource(R.string.settings_updates_install_ready))
                                        }
                                    }
                                }

                                is AppUpdateUiState.AwaitingInstallPermission -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_updates_permission_required),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Button(
                                            onClick = {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onDownloadOrInstallUpdate()
                                            },
                                            shape = PillShape,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = stringResource(R.string.settings_updates_install_ready))
                                        }
                                    }
                                }

                                is AppUpdateUiState.Error -> {
                                    val errorMessage = when (state.kind) {
                                        AppUpdateErrorKind.NETWORK ->
                                            stringResource(R.string.settings_updates_error_network)
                                        AppUpdateErrorKind.NO_RELEASE_FOUND ->
                                            stringResource(R.string.settings_updates_error_no_release)
                                        AppUpdateErrorKind.NO_APK_ASSET ->
                                            stringResource(R.string.settings_updates_error_no_apk)
                                        AppUpdateErrorKind.DOWNLOAD_FAILED ->
                                            stringResource(R.string.settings_updates_error_download)
                                        AppUpdateErrorKind.INSTALL_FAILED ->
                                            stringResource(R.string.settings_updates_error_install)
                                    }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = errorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                if (themePreferences.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onCheckForUpdates()
                                            },
                                            shape = PillShape,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = stringResource(R.string.settings_updates_retry))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Footer: App Version + Reset to Defaults button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 18.dp, start = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = AppVersion.current.displayTag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
                FilledTonalButton(
                    onClick = {
                        if (themePreferences.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onResetDefaults()
                    },
                    shape = PillShape,
                ) {
                    Text(text = resetText)
                }
            }
        }
    }
}

@Composable
private fun KeypadModesReorderSection(
    themePreferences: UserThemePreferences,
    onReorderModes: (List<KeypadContext>) -> Unit,
    onToggleModeEnabled: (KeypadContext, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val orderedModes = remember(themePreferences.keypadModeOrder) {
        themePreferences.orderedAllKeypadContexts()
    }
    val enabledCount = remember(themePreferences.disabledKeypadModes) {
        KeypadContext.entries.count { it !in themePreferences.disabledKeypadModes }
    }
    var localOrder by remember { mutableStateOf(orderedModes) }
    var draggedMode by remember { mutableStateOf<KeypadContext?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(with(density) { 62.dp.toPx() }) }

    LaunchedEffect(orderedModes, draggedMode) {
        if (draggedMode == null) {
            localOrder = orderedModes
        }
    }

    val latestOnReorder by rememberUpdatedState(onReorderModes)
    val latestHaptics by rememberUpdatedState(themePreferences.hapticsEnabled)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        localOrder.forEachIndexed { index, mode ->
            key(mode) {
                val isEnabled = mode !in themePreferences.disabledKeypadModes
                val isLastEnabled = isEnabled && enabledCount <= 1
                val isDragging = draggedMode == mode
                val dragScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.025f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "keypad_mode_drag_scale",
                )
                val rowBg by animateColorAsState(
                    targetValue = if (isDragging) {
                        colors.surfaceContainerHighest
                    } else {
                        colors.surfaceContainer
                    },
                    animationSpec = tween(140),
                    label = "keypad_mode_row_bg",
                )
                val shape = ExpressiveShapeDefaults.byIndex(index = index, size = localOrder.size)
                val modeTitle = stringResource(mode.titleRes)
                val modeSubtitle = stringResource(mode.subtitleRes)
                val dragDesc = stringResource(R.string.cd_drag_reorder_keypad_mode, modeTitle)

                Surface(
                    shape = shape,
                    color = rowBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 2f else 0f)
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                rowHeightPx = size.height.toFloat() + with(density) { 3.dp.toPx() }
                            }
                        }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = dragScale
                            scaleY = dragScale
                            alpha = if (isEnabled || isDragging) 1f else 0.58f
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .semantics { contentDescription = dragDesc }
                                .pointerInput(mode) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggedMode = mode
                                            dragOffsetY = 0f
                                            if (latestHaptics) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = {
                                            val committed = localOrder
                                            draggedMode = null
                                            dragOffsetY = 0f
                                            latestOnReorder(committed)
                                        },
                                        onDragCancel = {
                                            val committed = localOrder
                                            draggedMode = null
                                            dragOffsetY = 0f
                                            latestOnReorder(committed)
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount
                                            val step = rowHeightPx.coerceAtLeast(48f)
                                            val mutable = localOrder.toMutableList()
                                            var curIdx = mutable.indexOf(mode)
                                            if (curIdx < 0) return@detectVerticalDragGestures

                                            var moved = false
                                            while (dragOffsetY > step * 0.5f && curIdx < mutable.lastIndex) {
                                                val next = mutable[curIdx + 1]
                                                mutable[curIdx + 1] = mode
                                                mutable[curIdx] = next
                                                curIdx += 1
                                                dragOffsetY -= step
                                                moved = true
                                            }
                                            while (dragOffsetY < -step * 0.5f && curIdx > 0) {
                                                val prev = mutable[curIdx - 1]
                                                mutable[curIdx - 1] = mode
                                                mutable[curIdx] = prev
                                                curIdx -= 1
                                                dragOffsetY += step
                                                moved = true
                                            }
                                            if (moved) {
                                                localOrder = mutable.toList()
                                                if (latestHaptics) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = GeekulatorIcons.DragHandle,
                                contentDescription = null,
                                tint = if (isDragging) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        // Compact mode badge (`Sci`, `Im ∠`, `∫ dx`, `SI`, `Log`)
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 42.dp, minHeight = 32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isEnabled) colors.primaryContainer else colors.surfaceContainerHigh,
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.compactLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (isEnabled) {
                                    colors.onPrimaryContainer
                                } else {
                                    colors.onSurfaceVariant
                                },
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = modeTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = modeSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }

                        Switch(
                            checked = isEnabled,
                            enabled = !isLastEnabled,
                            onCheckedChange = { checked ->
                                if (themePreferences.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleModeEnabled(mode, checked)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationTabsReorderSection(
    themePreferences: UserThemePreferences,
    allPlugins: List<CalculatorFeaturePlugin>,
    onReorderTabs: (List<CalculatorFeature>) -> Unit,
    onToggleTabEnabled: (CalculatorFeature, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val orderedPlugins = remember(allPlugins, themePreferences.tabOrder) {
        themePreferences.orderedAllFeatures(allPlugins)
    }
    val pluginByFeature = remember(allPlugins) {
        allPlugins.associateBy { it.feature }
    }
    var localOrder by remember { mutableStateOf(orderedPlugins.map { it.feature }) }
    var draggedFeature by remember { mutableStateOf<CalculatorFeature?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(with(density) { 58.dp.toPx() }) }

    // Sync external DataStore order into localOrder only when not actively dragging
    LaunchedEffect(orderedPlugins, draggedFeature) {
        if (draggedFeature == null) {
            localOrder = orderedPlugins.map { it.feature }
        }
    }

    val latestOnReorder by rememberUpdatedState(onReorderTabs)
    val latestHaptics by rememberUpdatedState(themePreferences.hapticsEnabled)

    val displayedPlugins = remember(localOrder, pluginByFeature) {
        localOrder.mapNotNull { pluginByFeature[it] }
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        displayedPlugins.forEachIndexed { index, plugin ->
            val feature = plugin.feature
            key(feature) {
                val isExpression = feature == CalculatorFeature.EXPRESSION
                val isEnabled = isExpression || feature !in themePreferences.disabledTabs
                val isDragging = draggedFeature == feature
                val dragScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.025f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "tab_drag_scale",
                )
                val rowBg by animateColorAsState(
                    targetValue = if (isDragging) {
                        colors.surfaceContainerHighest
                    } else {
                        colors.surfaceContainer
                    },
                    animationSpec = tween(140),
                    label = "tab_row_bg",
                )
                val shape = ExpressiveShapeDefaults.byIndex(index = index, size = displayedPlugins.size)
                val tabLabel = stringResource(plugin.labelResId)
                val dragDesc = stringResource(R.string.cd_drag_reorder_tab, tabLabel)

                Surface(
                    shape = shape,
                    color = rowBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 2f else 0f)
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                rowHeightPx = size.height.toFloat() + with(density) { 3.dp.toPx() }
                            }
                        }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = dragScale
                            scaleY = dragScale
                            alpha = if (isEnabled || isDragging) 1f else 0.58f
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Dedicated vertical drag handle inside key(feature) so swaps never cancel the active gesture
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .semantics { contentDescription = dragDesc }
                                .pointerInput(feature) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggedFeature = feature
                                            dragOffsetY = 0f
                                            if (latestHaptics) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = {
                                            val committed = localOrder
                                            draggedFeature = null
                                            dragOffsetY = 0f
                                            latestOnReorder(committed)
                                        },
                                        onDragCancel = {
                                            val committed = localOrder
                                            draggedFeature = null
                                            dragOffsetY = 0f
                                            latestOnReorder(committed)
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount
                                            val step = rowHeightPx.coerceAtLeast(48f)
                                            val mutable = localOrder.toMutableList()
                                            var curIdx = mutable.indexOf(feature)
                                            if (curIdx < 0) return@detectVerticalDragGestures

                                            var moved = false
                                            while (dragOffsetY > step * 0.5f && curIdx < mutable.lastIndex) {
                                                val next = mutable[curIdx + 1]
                                                mutable[curIdx + 1] = feature
                                                mutable[curIdx] = next
                                                curIdx += 1
                                                dragOffsetY -= step
                                                moved = true
                                            }
                                            while (dragOffsetY < -step * 0.5f && curIdx > 0) {
                                                val prev = mutable[curIdx - 1]
                                                mutable[curIdx - 1] = feature
                                                mutable[curIdx] = prev
                                                curIdx -= 1
                                                dragOffsetY += step
                                                moved = true
                                            }
                                            if (moved) {
                                                localOrder = mutable.toList()
                                                if (latestHaptics) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove,
                                                    )
                                                }
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = GeekulatorIcons.DragHandle,
                                contentDescription = null,
                                tint = if (isDragging) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        // Tab workspace icon badge
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isEnabled) colors.primaryContainer else colors.surfaceContainerHigh,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = plugin.icon,
                                contentDescription = null,
                                tint = if (isEnabled) {
                                    colors.onPrimaryContainer
                                } else {
                                    colors.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurface,
                            )
                            if (isExpression) {
                                Text(
                                    text = stringResource(R.string.settings_tab_always_enabled),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }

                        Switch(
                            checked = isEnabled,
                            enabled = !isExpression,
                            onCheckedChange = { checked ->
                                if (themePreferences.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleTabEnabled(feature, checked)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpressiveHapticSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    hapticsEnabled: Boolean,
    hapticStyle: HapticStyle,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val hostView = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val thumbActive = enabled && (pressed || dragged)
    val thumbWidth by animateDpAsState(
        targetValue = if (thumbActive) 8.dp else 4.dp,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 460f,
        ),
        label = "expressive_slider_thumb_w",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (thumbActive) 34.dp else 26.dp,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 460f,
        ),
        label = "expressive_slider_thumb_h",
    )
    var lastHapticPercent by remember {
        mutableIntStateOf((value * 100f + 0.5f).toInt())
    }
    Slider(
        value = value,
        enabled = enabled,
        onValueChange = { newVal ->
            onValueChange(newVal)
            val pct = (newVal * 100f + 0.5f).toInt()
            if (kotlin.math.abs(pct - lastHapticPercent) >= 2) {
                lastHapticPercent = pct
                ExpressiveHaptics.perform(
                    hostView,
                    hapticsEnabled,
                    hapticStyle,
                    ExpressiveHaptics.Event.SELECTION,
                )
            }
        },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        interactionSource = interactionSource,
        thumb = {
            Box(
                modifier = Modifier
                    .size(width = thumbWidth, height = thumbHeight)
                    .clip(CircleShape)
                    .background(
                        if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                    ),
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun ExpressiveSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapPulse by remember { mutableStateOf(false) }
    LaunchedEffect(tapPulse) {
        if (tapPulse) {
            delay(85L)
            tapPulse = false
        }
    }
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "segment_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "segment_fg",
    )

    Box(
        modifier = modifier
            .height(40.dp)
            .expressivePressScale(
                isPressed = isPressed || tapPulse,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    tapPulse = true
                    onClick()
                },
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExpressivePreferenceSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    shape: RoundedCornerShape,
    onCheckedChange: (Boolean) -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    enabled: Boolean = true,
) {
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.48f,
        animationSpec = tween(180),
        label = "switch_card_alpha",
    )
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = contentAlpha }
            .clip(shape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveToggle(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

/**
 * Expressive Material 3 toggle delegating to the native Material 3 [Switch] so every
 * settings toggle shares the same elastic thumb stretch and spring motion.
 */
@Composable
fun ExpressiveToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
    )
}

/**
 * Tri-color circular palette swatch inspired by XDanfr/Aperture (`ApertureThemeSwatch.kt`).
 */
@Composable
fun ExpressiveThemeSwatch(
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    isDynamicSweep: Boolean,
    dynamicSweepColors: List<Color>,
    outlineColor: Color,
    modifier: Modifier = Modifier,
    outlineWidth: Dp = 1.5.dp,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = outlineWidth.toPx()
        if (isDynamicSweep && dynamicSweepColors.size >= 2) {
            drawCircle(brush = Brush.sweepGradient(dynamicSweepColors))
        } else {
            drawArc(color = primaryColor, startAngle = 180f, sweepAngle = 180f, useCenter = true)
            drawArc(color = secondaryColor, startAngle = 90f, sweepAngle = 90f, useCenter = true)
            drawArc(color = tertiaryColor, startAngle = 0f, sweepAngle = 90f, useCenter = true)
        }
        drawCircle(
            color = outlineColor,
            radius = size.minDimension / 2f - strokeWidth / 2f,
            style = Stroke(width = strokeWidth),
        )
    }
}

@Composable
private fun paletteDisplayName(mode: ThemePaletteMode): String = when (mode) {
    ThemePaletteMode.DYNAMIC -> stringResource(R.string.settings_palette_dynamic)
    ThemePaletteMode.CLASSIC_BLUE -> stringResource(R.string.settings_palette_classic_blue)
    ThemePaletteMode.CARBON_ORANGE -> stringResource(R.string.settings_palette_carbon_orange)
    ThemePaletteMode.APERTURE_PURPLE -> stringResource(R.string.settings_palette_aperture_purple)
    ThemePaletteMode.EMERALD -> stringResource(R.string.settings_palette_emerald)
    ThemePaletteMode.CINEMA_RED -> stringResource(R.string.settings_palette_cinema_red)
    ThemePaletteMode.SUNSET_ORANGE -> stringResource(R.string.settings_palette_sunset_orange)
    ThemePaletteMode.OCEAN_TEAL -> stringResource(R.string.settings_palette_ocean_teal)
    ThemePaletteMode.NEON_PINK -> stringResource(R.string.settings_palette_neon_pink)
    ThemePaletteMode.ROYAL_INDIGO -> stringResource(R.string.settings_palette_royal_indigo)
    ThemePaletteMode.AMBER_GOLD -> stringResource(R.string.settings_palette_amber_gold)
    ThemePaletteMode.FOREST_SAGE -> stringResource(R.string.settings_palette_forest_sage)
    ThemePaletteMode.MIDNIGHT_CYAN -> stringResource(R.string.settings_palette_midnight_cyan)
    ThemePaletteMode.GRAPHITE_MONO -> stringResource(R.string.settings_palette_graphite_mono)
    ThemePaletteMode.CUSTOM -> stringResource(R.string.settings_palette_custom)
}

/**
 * Top-anchored History Drawer (slides down from the top like traditional scientific calculators
 * and responds to drag-up-to-dismiss with real-time vertical tracking).
 */
@Composable
fun HistoryTopSheet(
    visible: Boolean,
    historyEntries: List<Pair<String, String>>,
    onSelectEntry: (String) -> Unit,
    onClearHistory: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleText = stringResource(R.string.history_sheet_title)
    val prefs = LocalUserThemePreferences.current
    val emptyText = stringResource(R.string.history_empty)
    val clearText = stringResource(R.string.history_clear_all)
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 64.dp.toPx() } }

    var dragOffsetPx by remember(visible) { mutableFloatStateOf(0f) }
    var searchQuery by remember(visible) { mutableStateOf("") }
    val filteredEntries = remember(historyEntries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            historyEntries
        } else {
            historyEntries.filter { (expr, result) ->
                expr.contains(q, ignoreCase = true) || result.contains(q, ignoreCase = true)
            }
        }
    }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "history_top_sheet_drag",
    )

    BackHandler(enabled = visible) {
        onDismiss()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Dimmed scrim backdrop
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        // Top-anchored sliding sheet
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) + fadeIn(tween(140)),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ) + fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.72f)
                    .graphicsLayer {
                        translationY = animatedDragOffset.coerceAtMost(0f)
                    },
                shape = ExpressionDisplayShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (historyEntries.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Text(text = clearText)
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = historyEntries.isNotEmpty(),
                        enter = expandVertically() + fadeIn(tween(180)),
                        exit = shrinkVertically() + fadeOut(tween(140)),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.history_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = GeekulatorIcons.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = {
                                AnimatedVisibility(
                                    visible = searchQuery.isNotEmpty(),
                                    enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.8f),
                                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f),
                                ) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = GeekulatorIcons.Close,
                                            contentDescription = stringResource(R.string.action_close),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = PillShape,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        )
                    }

                    val historyScrollState = rememberScrollState()
                    val historyCarouselViewport = rememberCarouselViewportState()

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .carouselViewport(historyCarouselViewport)
                            .clip(RoundedCornerShape(20.dp))
                            .verticalScroll(historyScrollState)
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (filteredEntries.isEmpty()) {
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    stringResource(R.string.history_search_empty)
                                } else {
                                    emptyText
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        } else {
                            filteredEntries.forEachIndexed { idx, (expr, result) ->
                                val formattedResult = DisplayNumberFormatter.formatForDisplay(
                                    result,
                                    prefs.numberFormatStyle,
                                )
                                val entryText = expr + EQUALS_JOINER + formattedResult
                                val cardShape = ExpressiveShapeDefaults.byIndex(
                                    index = idx,
                                    size = filteredEntries.size,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = cardShape,
                                    modifier = Modifier
                                        .verticalCarouselEdgeItem(
                                            historyScrollState,
                                            historyCarouselViewport,
                                        )
                                        .fillMaxWidth()
                                        .clip(cardShape)
                                        .clickable {
                                            onSelectEntry(expr)
                                            onDismiss()
                                        },
                                ) {
                                    Text(
                                        text = entryText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Bottom drag-up handle to dismiss the top drawer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 28.dp)
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (dragOffsetPx <= -dismissThresholdPx) {
                                            onDismiss()
                                        }
                                        dragOffsetPx = 0f
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtMost(0f)
                                    },
                                )
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.40f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedVariablesBottomSheet(
    savedVariables: List<SessionVariable> = emptyList(),
    savedFunctions: List<SessionFunction> = emptyList(),
    onInsertVariable: (String) -> Unit,
    onDeleteVariable: (String) -> Unit = {},
    onDeleteFunction: (String) -> Unit = {},
    onDefineSymbol: (String, (com.geekulator.app.ui.features.calculator.LocalizedError?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val titleText = stringResource(R.string.variables_sheet_title)
    val varsHeading = stringResource(R.string.variables_section_heading)
    val funcsHeading = stringResource(R.string.functions_section_heading)
    val quickHeading = stringResource(R.string.variables_quick_insert)
    val hintText = stringResource(R.string.variables_empty)
    val quickVars = listOf("x", "y", "t", "θ", "ans")

    var showComposer by remember { mutableStateOf(false) }
    var composerIsFunction by remember { mutableStateOf(false) }
    var composerName by remember { mutableStateOf("") }
    var composerBody by remember { mutableStateOf("") }
    var composerError by remember { mutableStateOf<com.geekulator.app.ui.features.calculator.LocalizedError?>(null) }
    val addButtonRotation by animateFloatAsState(
        targetValue = if (showComposer) 45f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "variables_add_rotation",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Tightly group Header + Composer so AnimatedVisibility owns its own top padding
            // and collapses smoothly to 0px without end-of-animation gap snapping or partial sheet jumps.
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FilledTonalIconButton(
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (showComposer) {
                                showComposer = false
                                composerError = null
                            } else {
                                composerIsFunction = false
                                composerName = ""
                                composerBody = ""
                                composerError = null
                                showComposer = true
                            }
                        },
                    ) {
                        Icon(
                            imageVector = GeekulatorIcons.Add,
                            contentDescription = stringResource(R.string.variables_create_action),
                            modifier = Modifier.graphicsLayer { rotationZ = addButtonRotation },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showComposer,
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(tween(180)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(tween(140)),
                ) {
                    val bounce = prefs.motionBounceMode
                    val varInteraction = remember { MutableInteractionSource() }
                    val varPressed by varInteraction.collectIsPressedAsState()
                    val fnInteraction = remember { MutableInteractionSource() }
                    val fnPressed by fnInteraction.collectIsPressedAsState()
                    val saveInteraction = remember { MutableInteractionSource() }
                    val savePressed by saveInteraction.collectIsPressedAsState()

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !composerIsFunction,
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        composerIsFunction = false
                                        composerError = null
                                    },
                                    interactionSource = varInteraction,
                                    label = { Text(stringResource(R.string.variables_type_variable)) },
                                    shape = PillShape,
                                    modifier = Modifier.expressivePressScale(
                                        isPressed = varPressed,
                                        pressedScale = bounce.pressedScale,
                                        dampingRatio = bounce.dampingRatio,
                                        stiffness = bounce.stiffness,
                                    ),
                                )
                                FilterChip(
                                    selected = composerIsFunction,
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        composerIsFunction = true
                                        composerError = null
                                    },
                                    interactionSource = fnInteraction,
                                    label = { Text(stringResource(R.string.variables_type_function)) },
                                    shape = PillShape,
                                    modifier = Modifier.expressivePressScale(
                                        isPressed = fnPressed,
                                        pressedScale = bounce.pressedScale,
                                        dampingRatio = bounce.dampingRatio,
                                        stiffness = bounce.stiffness,
                                    ),
                                )
                            }
                            OutlinedTextField(
                                value = composerName,
                                onValueChange = {
                                    composerName = it
                                    composerError = null
                                },
                                placeholder = {
                                    AnimatedContent(
                                        targetState = composerIsFunction,
                                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                                        label = "fx_composer_name_hint",
                                    ) { isFn ->
                                        Text(
                                            text = if (isFn) {
                                                stringResource(R.string.variables_function_name_hint)
                                            } else {
                                                stringResource(R.string.variables_name_hint)
                                            },
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = composerBody,
                                onValueChange = {
                                    composerBody = it
                                    composerError = null
                                },
                                placeholder = {
                                    AnimatedContent(
                                        targetState = composerIsFunction,
                                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                                        label = "fx_composer_body_hint",
                                    ) { isFn ->
                                        Text(
                                            text = if (isFn) {
                                                stringResource(R.string.variables_function_body_hint)
                                            } else {
                                                stringResource(R.string.variables_value_hint)
                                            },
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AnimatedVisibility(
                                visible = composerError != null,
                                enter = expandVertically(tween(180, easing = FastOutSlowInEasing)) + fadeIn(tween(150)),
                                exit = shrinkVertically(tween(160, easing = FastOutSlowInEasing)) + fadeOut(tween(120)),
                            ) {
                                val err = composerError
                                if (err != null) {
                                    Text(
                                        text = if (err.formatArgs.isEmpty()) {
                                            stringResource(err.messageRes)
                                        } else {
                                            stringResource(err.messageRes, *err.formatArgs.toTypedArray())
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                FilledTonalButton(
                                    enabled = composerName.isNotBlank() && composerBody.isNotBlank(),
                                    interactionSource = saveInteraction,
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        val lhs = composerName.trim()
                                        val rhs = composerBody.trim()
                                        val formattedLhs = if (composerIsFunction && !lhs.contains("(")) {
                                            "$lhs(x)"
                                        } else {
                                            lhs
                                        }
                                        val definition = "$formattedLhs := $rhs"
                                        onDefineSymbol(definition) { err ->
                                            if (err == null) {
                                                if (prefs.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                showComposer = false
                                                composerName = ""
                                                composerBody = ""
                                                composerError = null
                                            } else {
                                                composerError = err
                                            }
                                        }
                                    },
                                    shape = PillShape,
                                    modifier = Modifier.expressivePressScale(
                                        isPressed = savePressed,
                                        pressedScale = bounce.pressedScale,
                                        dampingRatio = bounce.dampingRatio,
                                        stiffness = bounce.stiffness,
                                    ),
                                ) {
                                    Text(text = stringResource(R.string.variables_save_action))
                                }
                            }
                        }
                    }
                }
            }

            if (savedVariables.isEmpty() && savedFunctions.isEmpty()) {
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (savedVariables.isNotEmpty()) {
                Text(
                    text = varsHeading,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    savedVariables.forEachIndexed { idx, variable ->
                        val cardShape = ExpressiveShapeDefaults.byIndex(
                            index = idx,
                            size = savedVariables.size,
                        )
                        val formattedValue = DisplayNumberFormatter.formatForDisplay(
                            variable.displayValue,
                            prefs.numberFormatStyle,
                        )
                        val rowText = variable.name + EQUALS_JOINER + formattedValue
                        val deleteDesc = stringResource(R.string.cd_delete_item, variable.name)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = cardShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .clickable {
                                    onInsertVariable(variable.name)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = rowText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (prefs.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            composerIsFunction = false
                                            composerName = variable.name
                                            composerBody = variable.displayValue
                                            composerError = null
                                            showComposer = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = GeekulatorIcons.Edit,
                                        contentDescription = stringResource(R.string.variables_edit_action, variable.name),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .semantics { contentDescription = deleteDesc }
                                        .clickable { onDeleteVariable(variable.name) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = GeekulatorIcons.Backspace,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (savedFunctions.isNotEmpty()) {
                Text(
                    text = funcsHeading,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    savedFunctions.forEachIndexed { idx, func ->
                        val cardShape = ExpressiveShapeDefaults.byIndex(
                            index = idx,
                            size = savedFunctions.size,
                        )
                        val sigText = func.signature
                        val deleteDesc = stringResource(R.string.cd_delete_item, func.name)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = cardShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .clickable {
                                    onInsertVariable(func.callTemplate)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = sigText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (prefs.hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            composerIsFunction = true
                                            composerName = "${func.name}(${func.params.joinToString("; ")})"
                                            composerBody = func.body
                                            composerError = null
                                            showComposer = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = GeekulatorIcons.Edit,
                                        contentDescription = stringResource(R.string.variables_edit_action, func.name),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .semantics { contentDescription = deleteDesc }
                                        .clickable { onDeleteFunction(func.name) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = GeekulatorIcons.Backspace,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = quickHeading,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickVars.forEach { varName ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onInsertVariable(varName)
                            onDismiss()
                        },
                        label = { Text(text = varName) },
                        shape = PillShape,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
