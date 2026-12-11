package com.geekulator.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekulator.app.di.CalculatorViewModelFactory
import com.geekulator.app.di.DefaultAppContainer
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.GITHUB_REPO_URL
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.components.AppTransitionOverlayReason
import com.geekulator.app.ui.components.FullscreenExpressiveLoadingOverlay
import com.geekulator.app.ui.features.calculator.CalculatorScreen
import com.geekulator.app.ui.features.calculator.CalculatorUiState
import com.geekulator.app.ui.features.calculator.CalculatorViewModel
import com.geekulator.app.ui.features.formulas.FormulasCallbacks
import com.geekulator.app.ui.features.updates.AppUpdateEffect
import com.geekulator.app.ui.features.updates.AppUpdateViewModel
import com.geekulator.app.ui.features.updates.UpdateAvailableDialog
import com.geekulator.app.ui.theme.CustomFontImportError
import com.geekulator.app.ui.theme.CustomFontImportResult
import com.geekulator.app.ui.theme.CustomFontManager
import com.geekulator.app.ui.theme.GeekulatorTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_OPEN_FEATURE = "com.geekulator.app.extra.OPEN_FEATURE"
    }

    private val appContainer by lazy { DefaultAppContainer(applicationContext) }
    private var pendingShortcutFeature by mutableStateOf<com.geekulator.app.domain.model.CalculatorFeature?>(null)

    private fun extractShortcutFeature(intent: Intent?): com.geekulator.app.domain.model.CalculatorFeature? {
        val raw = intent?.getStringExtra(EXTRA_OPEN_FEATURE) ?: return null
        return runCatching {
            com.geekulator.app.domain.model.CalculatorFeature.valueOf(raw)
        }.getOrNull()
    }

    private fun publishDynamicLauncherShortcuts() {
        data class ShortcutSpec(
            val id: String,
            val shortRes: Int,
            val longRes: Int,
            val iconRes: Int,
            val feature: com.geekulator.app.domain.model.CalculatorFeature,
        )
        val specs = listOf(
            ShortcutSpec(
                id = "shortcut_graph",
                shortRes = R.string.shortcut_graph_short,
                longRes = R.string.shortcut_graph_long,
                iconRes = R.drawable.ic_shortcut_graph,
                feature = com.geekulator.app.domain.model.CalculatorFeature.GRAPHING,
            ),
            ShortcutSpec(
                id = "shortcut_converter",
                shortRes = R.string.shortcut_converter_short,
                longRes = R.string.shortcut_converter_long,
                iconRes = R.drawable.ic_shortcut_converter,
                feature = com.geekulator.app.domain.model.CalculatorFeature.CONVERTER,
            ),
            ShortcutSpec(
                id = "shortcut_matrix",
                shortRes = R.string.shortcut_matrix_short,
                longRes = R.string.shortcut_matrix_long,
                iconRes = R.drawable.ic_shortcut_matrix,
                feature = com.geekulator.app.domain.model.CalculatorFeature.MATRIX,
            ),
            ShortcutSpec(
                id = "shortcut_formulas",
                shortRes = R.string.shortcut_formulas_short,
                longRes = R.string.shortcut_formulas_long,
                iconRes = R.drawable.ic_shortcut_formulas,
                feature = com.geekulator.app.domain.model.CalculatorFeature.FORMULAS,
            ),
        )
        val shortcuts = specs.map { spec ->
            val intent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra(EXTRA_OPEN_FEATURE, spec.feature.name)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            androidx.core.content.pm.ShortcutInfoCompat.Builder(this, spec.id)
                .setShortLabel(getString(spec.shortRes))
                .setLongLabel(getString(spec.longRes))
                .setIcon(
                    androidx.core.graphics.drawable.IconCompat.createWithResource(
                        this,
                        spec.iconRes,
                    ),
                )
                .setIntent(intent)
                .build()
        }
        runCatching {
            androidx.core.content.pm.ShortcutManagerCompat.setDynamicShortcuts(this, shortcuts)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractShortcutFeature(intent)?.let { pendingShortcutFeature = it }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingShortcutFeature = extractShortcutFeature(intent)
        publishDynamicLauncherShortcuts()
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val viewModelFactory = remember(appContainer) {
                CalculatorViewModelFactory(appContainer)
            }
            val calculatorViewModel: CalculatorViewModel = viewModel(
                factory = viewModelFactory,
            )
            val appUpdateViewModel: AppUpdateViewModel = viewModel(
                factory = viewModelFactory,
            )
            LaunchedEffect(Unit) {
                calculatorViewModel.syncSessionFromStorage()
                appUpdateViewModel.cleanupInstalledApksOnStartup()
                appUpdateViewModel.checkForUpdatesSilentlyOnStartup()
            }
            LaunchedEffect(pendingShortcutFeature) {
                val target = pendingShortcutFeature ?: return@LaunchedEffect
                calculatorViewModel.onSelectFeature(target)
                pendingShortcutFeature = null
            }
            val uiState by calculatorViewModel.uiState.collectAsState()
            val updateUiState by appUpdateViewModel.uiState.collectAsState()
            val showStartupUpdatePrompt by appUpdateViewModel.showStartupPrompt.collectAsState()
            val defaultTheme by calculatorViewModel.themePreferences.collectAsState()
            val themePreferences by calculatorViewModel.themePreferencesFlow.collectAsState(
                initial = defaultTheme,
            )
            val ioScope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current
            var transitionOverlayReason by remember {
                mutableStateOf<AppTransitionOverlayReason?>(null)
            }
            var transitionTargetLocaleTag by remember { mutableStateOf<String?>(null) }
            var showDeveloperOptions by remember { mutableStateOf(false) }

            val installPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) {
                appUpdateViewModel.onInstallPermissionReturned(
                    canInstallPackages = packageManager.canRequestPackageInstalls(),
                )
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        appUpdateViewModel.onInstallPermissionReturned(
                            canInstallPackages = packageManager.canRequestPackageInstalls(),
                        )
                    } else if (event == Lifecycle.Event.ON_STOP) {
                        com.geekulator.app.ui.theme.AppIconManager.applyIfNeeded(
                            context = applicationContext,
                            prefs = calculatorViewModel.themePreferences.value,
                        )
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(appUpdateViewModel) {
                appUpdateViewModel.effects.collect { effect ->
                    when (effect) {
                        AppUpdateEffect.RequestInstallPermission -> {
                            val settingsIntent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:$packageName"),
                            )
                            try {
                                installPermissionLauncher.launch(settingsIntent)
                            } catch (_: ActivityNotFoundException) {
                                appUpdateViewModel.onInstallLaunchFailed()
                            }
                        }
                        is AppUpdateEffect.LaunchApkInstaller -> {
                            if (!packageManager.canRequestPackageInstalls()) {
                                val settingsIntent = Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:$packageName"),
                                )
                                try {
                                    installPermissionLauncher.launch(settingsIntent)
                                } catch (_: ActivityNotFoundException) {
                                    appUpdateViewModel.onInstallLaunchFailed()
                                }
                            } else if (!launchApkInstaller(effect.apkPath)) {
                                appUpdateViewModel.onInstallLaunchFailed()
                            }
                        }
                    }
                }
            }

            LaunchedEffect(themePreferences.keepScreenOn) {
                if (themePreferences.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            var pendingBackupIncludeTheme by remember { mutableStateOf(true) }
            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json"),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                val includeTheme = pendingBackupIncludeTheme
                ioScope.launch {
                    val ok = try {
                        val json = calculatorViewModel.exportSessionBackupJson(includeTheme = includeTheme)
                        withContext(Dispatchers.IO) {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(json.toByteArray(Charsets.UTF_8))
                            } != null
                        }
                    } catch (_: Exception) {
                        false
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(
                            if (ok) R.string.settings_backup_export_success else R.string.settings_backup_error,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                ioScope.launch {
                    val ok = try {
                        val raw = withContext(Dispatchers.IO) {
                            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                                ?.use { it.readText() }
                        }
                        if (raw != null) {
                            calculatorViewModel.importSessionBackupJson(raw)
                        } else {
                            false
                        }
                    } catch (_: Exception) {
                        false
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(
                            if (ok) R.string.settings_backup_import_success else R.string.settings_backup_error,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            val importCustomFontLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                ioScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        CustomFontManager.importFromUri(this@MainActivity, uri)
                    }
                    when (result) {
                        is CustomFontImportResult.Success -> {
                            transitionOverlayReason = AppTransitionOverlayReason.FONT
                            delay(200L)
                            calculatorViewModel.onSetCustomFont(
                                path = result.storedPath,
                                displayName = result.displayName,
                            )
                            delay(550L)
                            transitionOverlayReason = null
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.settings_font_custom_loaded, result.displayName),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        is CustomFontImportResult.Failure -> {
                            val errRes = when (result.error) {
                                CustomFontImportError.UNSUPPORTED_FORMAT ->
                                    R.string.settings_font_error_unsupported
                                CustomFontImportError.FILE_TOO_LARGE ->
                                    R.string.settings_font_error_too_large
                                CustomFontImportError.CORRUPT_OR_INVALID_FONT ->
                                    R.string.settings_font_error_corrupt
                                CustomFontImportError.READ_FAILED ->
                                    R.string.settings_font_error_read
                            }
                            Toast.makeText(
                                this@MainActivity,
                                getString(errRes),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }
            }

            GeekulatorTheme(themePreferences = themePreferences) {
                CalculatorScreen(
                    uiState = uiState,
                    themePreferences = themePreferences,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    onInsertToken = calculatorViewModel::onInsertToken,
                    onBackspace = calculatorViewModel::onBackspace,
                    onClear = calculatorViewModel::onClear,
                    onCommit = calculatorViewModel::onCommit,
                    onCursorChange = calculatorViewModel::onCursorChanged,
                    onSelectArgumentSlot = calculatorViewModel::onSelectArgumentSlot,
                    onNextArgumentSlot = calculatorViewModel::onNextArgumentSlot,
                    onApplyAutocomplete = calculatorViewModel::onApplyAutocomplete,
                    onCycleKeypadContext = calculatorViewModel::onCycleKeypadContext,
                    onSelectKeypadContext = calculatorViewModel::onSelectKeypadContext,
                    onCycleAngleUnit = calculatorViewModel::onCycleAngleUnit,
                    onSelectFeature = calculatorViewModel::onSelectFeature,
                    onSelectPaletteMode = calculatorViewModel::onSetPaletteMode,
                    onSelectAppearanceMode = calculatorViewModel::onSetAppearanceMode,
                    onReplaceExpression = calculatorViewModel::onExpressionChanged,
                    onToggleAmoledBlack = calculatorViewModel::onSetAmoledBlack,
                    onSelectContrastLevel = calculatorViewModel::onSetContrastLevel,
                    onChangeSurfaceTintStrength = calculatorViewModel::onSetSurfaceTintStrength,
                    onToggleClassicDestructiveColors = calculatorViewModel::onSetClassicDestructiveColors,
                    onChangeCornerRoundness = calculatorViewModel::onSetCornerRoundness,
                    onSelectMotionBounceMode = calculatorViewModel::onSetMotionBounceMode,
                    onToggleShowKeyBorders = calculatorViewModel::onSetShowKeyBorders,
                    onToggleHapticsEnabled = calculatorViewModel::onSetHapticsEnabled,
                    onToggleShowUndoRedoButtons = calculatorViewModel::onSetShowUndoRedoButtons,
                    onToggleShowCopyPasteButtons = calculatorViewModel::onSetShowCopyPasteButtons,
                    onToggleShowFormulaLatexCopyButton = calculatorViewModel::onSetShowFormulaLatexCopyButton,
                    onTogglePrefillGraphExamples = calculatorViewModel::onSetPrefillGraphExamples,
                    onToggleAdaptAppIconToTheme = calculatorViewModel::onSetAdaptAppIconToTheme,
                    onToggleUseLatexFontForFormulas = calculatorViewModel::onSetUseLatexFontForFormulas,
                    onSelectPaletteStyle = calculatorViewModel::onSetPaletteStyle,
                    onChangeCustomSeedColor = calculatorViewModel::onSetCustomSeedColor,
                    onSelectKeyColorLayout = calculatorViewModel::onSetKeyColorLayout,
                    onSelectHapticStyle = calculatorViewModel::onSetHapticStyle,
                    onToggleNeighborRippleEnabled = calculatorViewModel::onSetNeighborRippleEnabled,
                    onSelectDisplayPrecision = calculatorViewModel::onSetDisplayPrecision,
                    onToggleKeepScreenOn = calculatorViewModel::onSetKeepScreenOn,
                    onSelectFontFamily = { font ->
                        ioScope.launch {
                            transitionOverlayReason = AppTransitionOverlayReason.FONT
                            delay(200L)
                            calculatorViewModel.onSetFontFamily(font)
                            delay(550L)
                            transitionOverlayReason = null
                        }
                    },
                    onImportCustomFont = {
                        importCustomFontLauncher.launch(
                            arrayOf(
                                "font/*",
                                "application/x-font-ttf",
                                "application/x-font-otf",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    },
                    onExportSessionBackup = { includeTheme ->
                        pendingBackupIncludeTheme = includeTheme
                        exportBackupLauncher.launch("geekulator-session.json")
                    },
                    onImportSessionBackup = {
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onSelectLanguageMode = { mode ->
                        ioScope.launch {
                            transitionTargetLocaleTag = mode.localeTag
                            transitionOverlayReason = AppTransitionOverlayReason.LANGUAGE
                            delay(240L)
                            calculatorViewModel.onSetLanguageMode(mode)
                            applyAppLanguage(mode)
                            delay(520L)
                            transitionOverlayReason = null
                        }
                    },
                    onSelectNumberFormatStyle = calculatorViewModel::onSetNumberFormatStyle,
                    onSelectMultiplicationSignStyle = calculatorViewModel::onSetMultiplicationSignStyle,
                    onSelectPercentageMode = calculatorViewModel::onSetPercentageMode,
                    onReorderTabs = calculatorViewModel::onReorderTabs,
                    onToggleTabEnabled = calculatorViewModel::onToggleTabEnabled,
                    onReorderKeypadModes = calculatorViewModel::onReorderKeypadModes,
                    onToggleKeypadModeEnabled = calculatorViewModel::onToggleKeypadModeEnabled,
                    onResetThemeDefaults = {
                        calculatorViewModel.onResetThemeDefaults()
                        applyAppLanguage(AppLanguageMode.SYSTEM)
                        com.geekulator.app.ui.theme.AppIconManager.applyIfNeeded(
                            context = applicationContext,
                            prefs = UserThemePreferences(),
                        )
                    },
                    updateUiState = updateUiState,
                    onOpenGitHub = { openExternalUrl(GITHUB_REPO_URL) },
                    onCheckForUpdates = appUpdateViewModel::checkForUpdates,
                    onDownloadOrInstallUpdate = {
                        appUpdateViewModel.startDownloadOrInstall(
                            canInstallPackages = packageManager.canRequestPackageInstalls(),
                        )
                    },
                    onCancelUpdateDownload = appUpdateViewModel::cancelDownload,
                    onUnlockDeveloperMenu = {
                        calculatorViewModel.onSetDeveloperMenuUnlocked(true)
                    },
                    onOpenDeveloperOptions = {
                        showDeveloperOptions = true
                    },
                    onSelectDisclosureMode = calculatorViewModel::onSelectDisclosureMode,
                    onConvertUnit = calculatorViewModel::onConvertCommittedUnit,
                    onSymbolicAction = calculatorViewModel::onSymbolicAction,
                    onSendCommittedResultToInput = calculatorViewModel::onSendCommittedResultToInput,
                    onExplainCommittedExpression = calculatorViewModel::onExplainCommittedExpression,
                    onExplainActiveFormula = calculatorViewModel::onExplainActiveFormula,
                    onCopyCommittedResultAsLatex = {
                        calculatorViewModel.formatCommittedResultAsLatex { latex ->
                            val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as? android.content.ClipboardManager
                            clipboard?.setPrimaryClip(
                                android.content.ClipData.newPlainText("LaTeX", latex),
                            )
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.latex_copied_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onExecuteDirectExpression = calculatorViewModel::onExecuteDirectExpression,
                    onPlotViewportChanged = calculatorViewModel::onPlotViewportChanged,
                    onPlotFunctionsChanged = calculatorViewModel::onPlotFunctionsChanged,
                    onResetPlotViewport = calculatorViewModel::onResetPlotViewport,
                    onSelectPlotFeature = calculatorViewModel::onSelectPlotFeature,
                    onToggleDerivativeOverlay = calculatorViewModel::onToggleDerivativeOverlay,
                    onPlotParameterChanged = calculatorViewModel::onPlotParameterChanged,
                    onTogglePlotArea = calculatorViewModel::onTogglePlotArea,
                    onUpdatePlotAreaBounds = calculatorViewModel::onUpdatePlotAreaBounds,
                    onTogglePlotDomainEditor = calculatorViewModel::onTogglePlotDomainEditor,
                    onUpdatePlotDomain = calculatorViewModel::onUpdatePlotDomain,
                    onSetPlotCurveColor = calculatorViewModel::onSetPlotCurveColor,
                    onSetPlotCurveLineStyle = calculatorViewModel::onSetPlotCurveLineStyle,
                    onShiftPlotRowMetadataAfterRemoval = calculatorViewModel::onShiftPlotRowMetadataAfterRemoval,
                    onSelectAngleUnit = calculatorViewModel::onSelectAngleUnit,
                    onEvaluateFunctionTable = calculatorViewModel::onEvaluateFunctionTable,
                    onSendGraphValueToInput = calculatorViewModel::onSendGraphValueToInput,
                    onDecomposeMatrixLu = calculatorViewModel::onDecomposeMatrixLu,
                    onDecomposeMatrixQr = calculatorViewModel::onDecomposeMatrixQr,
                    onDecomposeMatrixSvd = calculatorViewModel::onDecomposeMatrixSvd,
                    onPlotExpressionInGraphing = calculatorViewModel::onPlotExpressionInGraphing,
                    onUpdateStatsRows = calculatorViewModel::onUpdateStatsRows,
                    onImportStatsDataset = calculatorViewModel::onImportStatsDataset,
                    onSelectRegressionKind = calculatorViewModel::onSelectRegressionKind,
                    onSetRegressionDegree = calculatorViewModel::onSetRegressionDegree,
                    onUpdateDistribution = calculatorViewModel::onUpdateDistribution,
                    onConverterSelectCategory = calculatorViewModel::onConverterSelectCategory,
                    onConverterSelectFromUnit = calculatorViewModel::onConverterSelectFromUnit,
                    onConverterSelectToUnit = calculatorViewModel::onConverterSelectToUnit,
                    onConverterSwapUnits = calculatorViewModel::onConverterSwapUnits,
                    onConverterInputToken = calculatorViewModel::onConverterInputToken,
                    onConverterCursorChanged = calculatorViewModel::onConverterCursorChanged,
                    onConverterBackspace = calculatorViewModel::onConverterBackspace,
                    onConverterClear = calculatorViewModel::onConverterClear,
                    onConverterToggleSign = calculatorViewModel::onConverterToggleSign,
                    onSendConvertedToExpression = calculatorViewModel::onSendConvertedToExpression,
                    onConverterToggleFavorite = calculatorViewModel::onConverterToggleFavorite,
                    onConverterApplyFavorite = calculatorViewModel::onConverterApplyFavorite,
                    formulasCallbacks = FormulasCallbacks(
                        onSelectCategory = calculatorViewModel::onFormulasSelectCategory,
                        onSearchQueryChanged = calculatorViewModel::onFormulasSearchQueryChanged,
                        onOpenFormula = calculatorViewModel::onOpenFormula,
                        onCloseFormula = calculatorViewModel::onCloseFormula,
                        onSelectTargetVar = calculatorViewModel::onFormulaSelectTargetVar,
                        onSelectStandardForm = calculatorViewModel::onFormulaSelectStandardForm,
                        onFocusVar = calculatorViewModel::onFormulaFocusVar,
                        onCursorChanged = calculatorViewModel::onFormulaCursorChanged,
                        onKeypadToken = calculatorViewModel::onFormulaKeypadToken,
                        onKeypadBackspace = calculatorViewModel::onFormulaKeypadBackspace,
                        onKeypadClear = calculatorViewModel::onFormulaKeypadClear,
                        onToggleSign = calculatorViewModel::onFormulaToggleSign,
                        onUnitSelected = calculatorViewModel::onFormulaVarUnitSelected,
                        onSendToExpression = calculatorViewModel::onSendFormulaToExpression,
                        onToggleFavoriteFormula = calculatorViewModel::onToggleFavoriteFormula,
                        onOpenCreateCustomFormula = calculatorViewModel::onOpenCreateCustomFormula,
                        onOpenEditCustomFormula = calculatorViewModel::onOpenEditCustomFormula,
                        onCloseCustomFormulaEditor = calculatorViewModel::onCloseCustomFormulaEditor,
                        onCustomFormulaNameChanged = calculatorViewModel::onCustomFormulaNameChanged,
                        onCustomFormulaExpressionChanged = calculatorViewModel::onCustomFormulaExpressionChanged,
                        onCustomFormulaDisciplineSelected = calculatorViewModel::onCustomFormulaDisciplineSelected,
                        onCustomFormulaCategorySelected = calculatorViewModel::onCustomFormulaCategorySelected,
                        onCustomFormulaVarLabelChanged = calculatorViewModel::onCustomFormulaVarLabelChanged,
                        onCustomFormulaVarUnitChanged = calculatorViewModel::onCustomFormulaVarUnitChanged,
                        onSaveCustomFormula = calculatorViewModel::onSaveCustomFormula,
                        onDeleteCustomFormula = calculatorViewModel::onDeleteCustomFormula,
                    ),
                    registeredFeatures = appContainer.registeredFeatures,
                    onUndo = calculatorViewModel::onUndo,
                    onRedo = calculatorViewModel::onRedo,
                    onPasteText = calculatorViewModel::onPasteText,
                    onInsertHistoryResult = calculatorViewModel::onInsertHistoryResult,
                    onDeleteHistoryItem = calculatorViewModel::onDeleteHistoryItem,
                    onTogglePinHistoryItem = calculatorViewModel::onTogglePinHistoryItem,
                    onClearHistory = calculatorViewModel::onClearHistory,
                    onDeleteVariable = calculatorViewModel::onDeleteVariable,
                    onDeleteFunction = calculatorViewModel::onDeleteFunction,
                    onDefineSymbol = calculatorViewModel::onDefineSymbol,
                )

                if (showStartupUpdatePrompt) {
                    UpdateAvailableDialog(
                        updateUiState = updateUiState,
                        onDownloadOrInstall = {
                            appUpdateViewModel.startDownloadOrInstall(
                                canInstallPackages = packageManager.canRequestPackageInstalls(),
                            )
                        },
                        onCancelDownload = appUpdateViewModel::cancelDownload,
                        onRetryCheck = appUpdateViewModel::checkForUpdates,
                        onDismissForSession = appUpdateViewModel::dismissStartupPromptForSession,
                        onSkipVersion = appUpdateViewModel::skipVersionAndDismissPrompt,
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showDeveloperOptions,
                    enter = androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(240)) { it / 4 } +
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
                    exit = androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(200)) { it / 4 } +
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)),
                ) {
                    com.geekulator.app.ui.components.DeveloperOptionsScreen(
                        themePreferences = themePreferences,
                        currentExpression = uiState.expression,
                        onBack = { showDeveloperOptions = false },
                        onSelectManualAppIcon = calculatorViewModel::onSetManualAppIconAlias,
                        onToggleGraphDebugOverlay = calculatorViewModel::onSetShowGraphDebugOverlay,
                        onRunStressTest = calculatorViewModel::runDeveloperStressTest,
                        onFormatExpressionLatex = calculatorViewModel::formatExpressionAsLatex,
                        onClearSkippedUpdateAndCache = appUpdateViewModel::clearSkippedVersionAndApkCache,
                        onClearHistoryOnly = calculatorViewModel::onClearHistory,
                        onClearSessionOnly = calculatorViewModel::onClearSessionVariablesAndFunctions,
                        onHideDeveloperMenu = {
                            calculatorViewModel.onSetDeveloperMenuUnlocked(false)
                        },
                    )
                }

                FullscreenExpressiveLoadingOverlay(
                    reason = transitionOverlayReason,
                    targetLocaleTag = transitionTargetLocaleTag,
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val contentRoot = window.decorView.findViewById<ViewGroup>(android.R.id.content)
        val composeView = contentRoot?.getChildAt(0) as? ComposeView
        composeView?.dispatchConfigurationChanged(newConfig)
    }

    private fun applyAppLanguage(mode: AppLanguageMode) {
        val locales = if (mode.localeTag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(mode.localeTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    private fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, url, Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchApkInstaller(apkPath: String): Boolean {
        val apkFile = File(apkPath)
        if (!apkFile.exists() || !apkFile.isFile) return false
        return try {
            val contentUri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GeekulatorScreenPreview() {
    GeekulatorTheme {
        CalculatorScreen(
            uiState = CalculatorUiState(
                expression = "2(3+4)",
                cursorPosition = 6,
                previewDisplay = "14",
            ),
            themePreferences = UserThemePreferences(),
            widthSizeClass = WindowWidthSizeClass.Compact,
            onInsertToken = { _, _ -> },
            onBackspace = {},
            onClear = {},
            onCommit = {},
            onCursorChange = {},
            onSelectArgumentSlot = {},
            onNextArgumentSlot = {},
            onApplyAutocomplete = {},
            onCycleKeypadContext = {},
            onSelectKeypadContext = {},
            onCycleAngleUnit = {},
            onSelectFeature = {},
            onSelectPaletteMode = {},
            onSelectAppearanceMode = {},
            onReplaceExpression = {},
            modifier = Modifier,
        )
    }
}
