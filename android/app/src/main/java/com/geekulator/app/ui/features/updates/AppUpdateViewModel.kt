package com.geekulator.app.ui.features.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geekulator.app.data.repository.AppUpdateException
import com.geekulator.app.data.repository.AppUpdateRepository
import com.geekulator.app.domain.model.AppUpdateErrorKind
import com.geekulator.app.domain.model.AppUpdateUiState
import com.geekulator.app.domain.model.AppVersion
import com.geekulator.app.domain.model.GitHubReleaseInfo
import com.geekulator.app.domain.model.SemVerComparator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface AppUpdateEffect {
    data class LaunchApkInstaller(val apkPath: String) : AppUpdateEffect
    data object RequestInstallPermission : AppUpdateEffect
}

class AppUpdateViewModel(
    private val repository: AppUpdateRepository,
    private val currentVersionProvider: () -> String = { AppVersion.current.versionName },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val _showStartupPrompt = MutableStateFlow(false)
    val showStartupPrompt: StateFlow<Boolean> = _showStartupPrompt.asStateFlow()

    private val _effects = MutableSharedFlow<AppUpdateEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<AppUpdateEffect> = _effects.asSharedFlow()

    private var activeJob: Job? = null
    private var hasCheckedOnStartup: Boolean = false
    private var dismissedForSession: Boolean = false

    fun cleanupInstalledApksOnStartup() {
        viewModelScope.launch(ioDispatcher) {
            repository.cleanupInstalledOrStaleApks(currentVersionProvider())
        }
    }

    /**
     * Silent startup check: runs once per app process launch.
     * - If offline or GitHub is unreachable, fails silently without altering UI state.
     * - If a newer release exists and is neither skipped nor dismissed in this session,
     *   opens the update dialog automatically.
     */
    fun checkForUpdatesSilentlyOnStartup() {
        if (hasCheckedOnStartup) return
        hasCheckedOnStartup = true
        viewModelScope.launch(ioDispatcher) {
            val currentVersion = currentVersionProvider()
            val result = repository.fetchLatestRelease()
            result.onSuccess { release ->
                if (SemVerComparator.isNewer(release.versionName, currentVersion)) {
                    val cached = repository.findCachedApk(release)
                    val nextState = if (cached != null) {
                        AppUpdateUiState.ReadyToInstall(
                            release = release,
                            apkPath = cached.absolutePath,
                        )
                    } else {
                        AppUpdateUiState.UpdateAvailable(
                            release = release,
                            alreadyDownloaded = false,
                        )
                    }
                    // Don't clobber an active user-initiated download
                    if (_uiState.value !is AppUpdateUiState.Downloading) {
                        _uiState.value = nextState
                    }
                    val skipped = repository.getSkippedVersion()
                    if (skipped != null && SemVerComparator.isNewer(release.versionName, skipped)) {
                        repository.setSkippedVersion(null)
                    }
                    val isSkipped = skipped != null &&
                        !SemVerComparator.isNewer(release.versionName, skipped)
                    if (!isSkipped && !dismissedForSession) {
                        _showStartupPrompt.value = true
                    }
                } else {
                    repository.cleanupInstalledOrStaleApks(currentVersion)
                }
            }
        }
    }

    fun dismissStartupPromptForSession() {
        dismissedForSession = true
        _showStartupPrompt.value = false
    }

    fun skipVersionAndDismissPrompt(versionName: String) {
        dismissedForSession = true
        _showStartupPrompt.value = false
        viewModelScope.launch(ioDispatcher) {
            repository.setSkippedVersion(versionName)
        }
    }

    fun clearSkippedVersionAndApkCache() {
        dismissedForSession = false
        viewModelScope.launch(ioDispatcher) {
            repository.setSkippedVersion("")
            repository.cleanupInstalledOrStaleApks("999.999.999")
        }
    }

    fun checkForUpdates() {
        if (_uiState.value is AppUpdateUiState.Checking ||
            _uiState.value is AppUpdateUiState.Downloading
        ) {
            return
        }
        activeJob?.cancel()
        _uiState.value = AppUpdateUiState.Checking
        activeJob = viewModelScope.launch(ioDispatcher) {
            val currentVersion = currentVersionProvider()
            val result = repository.fetchLatestRelease()
            result.fold(
                onSuccess = { release ->
                    if (SemVerComparator.isNewer(release.versionName, currentVersion)) {
                        val cached = repository.findCachedApk(release)
                        _uiState.value = if (cached != null) {
                            AppUpdateUiState.ReadyToInstall(
                                release = release,
                                apkPath = cached.absolutePath,
                            )
                        } else {
                            AppUpdateUiState.UpdateAvailable(
                                release = release,
                                alreadyDownloaded = false,
                            )
                        }
                    } else {
                        repository.cleanupInstalledOrStaleApks(currentVersion)
                        _uiState.value = AppUpdateUiState.UpToDate(currentVersion)
                    }
                },
                onFailure = { error ->
                    val kind = (error as? AppUpdateException)?.kind ?: AppUpdateErrorKind.NETWORK
                    _uiState.value = AppUpdateUiState.Error(kind)
                },
            )
        }
    }

    fun startDownloadOrInstall(canInstallPackages: Boolean) {
        when (val state = _uiState.value) {
            is AppUpdateUiState.ReadyToInstall -> {
                if (File(state.apkPath).exists()) {
                    proceedToInstall(state.release, state.apkPath, canInstallPackages)
                } else {
                    beginDownload(state.release, canInstallPackages)
                }
            }
            is AppUpdateUiState.AwaitingInstallPermission -> {
                if (File(state.apkPath).exists()) {
                    proceedToInstall(state.release, state.apkPath, canInstallPackages)
                } else {
                    beginDownload(state.release, canInstallPackages)
                }
            }
            is AppUpdateUiState.UpdateAvailable -> {
                val cached = repository.findCachedApk(state.release)
                if (cached != null) {
                    proceedToInstall(state.release, cached.absolutePath, canInstallPackages)
                } else {
                    beginDownload(state.release, canInstallPackages)
                }
            }
            else -> Unit
        }
    }

    /**
     * Called when returning from Android's "Install unknown apps" permission settings screen
     * (or on Activity resume). Immediately installs the already-downloaded APK with ZERO re-download.
     */
    fun onInstallPermissionReturned(canInstallPackages: Boolean) {
        val state = _uiState.value as? AppUpdateUiState.AwaitingInstallPermission ?: return
        if (!File(state.apkPath).exists()) {
            _uiState.value = AppUpdateUiState.UpdateAvailable(
                release = state.release,
                alreadyDownloaded = false,
            )
            return
        }
        if (canInstallPackages) {
            _uiState.value = AppUpdateUiState.ReadyToInstall(
                release = state.release,
                apkPath = state.apkPath,
            )
            _effects.tryEmit(AppUpdateEffect.LaunchApkInstaller(state.apkPath))
        } else {
            // Permission still denied — keep the cached APK ready so the user never has to re-download!
            _uiState.value = AppUpdateUiState.ReadyToInstall(
                release = state.release,
                apkPath = state.apkPath,
            )
        }
    }

    fun onInstallLaunchFailed() {
        _uiState.value = AppUpdateUiState.Error(AppUpdateErrorKind.INSTALL_FAILED)
    }

    fun cancelDownload() {
        val state = _uiState.value as? AppUpdateUiState.Downloading ?: return
        activeJob?.cancel()
        activeJob = null
        _uiState.value = AppUpdateUiState.UpdateAvailable(
            release = state.release,
            alreadyDownloaded = false,
        )
    }

    private fun beginDownload(release: GitHubReleaseInfo, canInstallPackagesAtStart: Boolean) {
        activeJob?.cancel()
        _uiState.value = AppUpdateUiState.Downloading(
            release = release,
            progressFraction = if (release.apkSizeBytes > 0L) 0f else null,
            bytesDownloaded = 0L,
            totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
        )
        activeJob = viewModelScope.launch(ioDispatcher) {
            val result = repository.downloadApk(release) { downloaded, total ->
                val fraction = if (total > 0L) {
                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else {
                    null
                }
                _uiState.value = AppUpdateUiState.Downloading(
                    release = release,
                    progressFraction = fraction,
                    bytesDownloaded = downloaded,
                    totalBytes = total.coerceAtLeast(0L),
                )
            }
            result.fold(
                onSuccess = { apkFile ->
                    proceedToInstall(release, apkFile.absolutePath, canInstallPackagesAtStart)
                },
                onFailure = { error ->
                    val kind = (error as? AppUpdateException)?.kind ?: AppUpdateErrorKind.DOWNLOAD_FAILED
                    _uiState.value = AppUpdateUiState.Error(kind)
                },
            )
        }
    }

    private fun proceedToInstall(
        release: GitHubReleaseInfo,
        apkPath: String,
        canInstallPackages: Boolean,
    ) {
        if (canInstallPackages) {
            _uiState.value = AppUpdateUiState.ReadyToInstall(release = release, apkPath = apkPath)
            _effects.tryEmit(AppUpdateEffect.LaunchApkInstaller(apkPath))
        } else {
            _uiState.value = AppUpdateUiState.AwaitingInstallPermission(
                release = release,
                apkPath = apkPath,
            )
            _effects.tryEmit(AppUpdateEffect.RequestInstallPermission)
        }
    }
}
