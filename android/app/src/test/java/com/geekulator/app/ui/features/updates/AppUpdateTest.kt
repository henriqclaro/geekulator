package com.geekulator.app.ui.features.updates

import com.geekulator.app.data.repository.AppUpdateRepository
import com.geekulator.app.data.repository.GitHubAppUpdateRepository
import com.geekulator.app.domain.model.AppUpdateUiState
import com.geekulator.app.domain.model.GitHubReleaseInfo
import com.geekulator.app.domain.model.ReleaseNotesFormatter
import com.geekulator.app.domain.model.SemVerComparator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun semVerComparator_handlesPrefixesAndOrdering() {
        assertTrue(SemVerComparator.isNewer("v1.7.0", "1.6.9"))
        assertTrue(SemVerComparator.isNewer("2.0.0", "1.99.99"))
        assertTrue(SemVerComparator.isNewer("1.7.0", "1.7.0-rc.1"))
        assertFalse(SemVerComparator.isNewer("v1.6.9", "1.6.9"))
        assertFalse(SemVerComparator.isNewer("1.6.8", "1.6.9"))
        assertFalse(SemVerComparator.isNewer("1.7.0-beta.1", "1.7.0"))
    }

    @Test
    fun repository_cleansUpInstalledAndPartFiles_butKeepsNewerPendingApk() {
        val cacheRoot = tempFolder.newFolder("cache")
        val repo = GitHubAppUpdateRepository(cacheRootDir = cacheRoot)
        val updatesDir = File(cacheRoot, "updates").apply { mkdirs() }

        val installedApk = File(updatesDir, "geekulator-1.7.0.apk").apply { writeBytes(ByteArray(128)) }
        val olderApk = File(updatesDir, "geekulator-1.6.9.apk").apply { writeBytes(ByteArray(128)) }
        val pendingNewerApk = File(updatesDir, "geekulator-1.8.0.apk").apply { writeBytes(ByteArray(256)) }
        val partFile = File(updatesDir, "geekulator-1.8.0.apk.part").apply { writeBytes(ByteArray(64)) }

        repo.cleanupInstalledOrStaleApks(currentVersion = "1.7.0")

        assertFalse("Installed APK should be deleted", installedApk.exists())
        assertFalse("Older APK should be deleted", olderApk.exists())
        assertFalse("Partial download file should be deleted", partFile.exists())
        assertTrue("Newer pending APK should be preserved", pendingNewerApk.exists())
    }

    @Test
    fun repository_findCachedApk_validatesExactSize() {
        val cacheRoot = tempFolder.newFolder("cache_size")
        val repo = GitHubAppUpdateRepository(cacheRootDir = cacheRoot)
        val updatesDir = File(cacheRoot, "updates").apply { mkdirs() }
        val apk = File(updatesDir, "geekulator-1.8.0.apk").apply { writeBytes(ByteArray(512)) }

        val matching = sampleRelease(version = "1.8.0", sizeBytes = 512L)
        val mismatched = sampleRelease(version = "1.8.0", sizeBytes = 1024L)

        assertNotNull(repo.findCachedApk(matching))
        assertEquals(apk.absolutePath, repo.findCachedApk(matching)?.absolutePath)
        assertNull(repo.findCachedApk(mismatched))
    }

    @Test
    fun viewModel_permissionInterruption_doesNotRedownloadApk() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val apkFile = tempFolder.newFile("geekulator-1.8.0.apk").apply { writeBytes(ByteArray(256)) }
        val release = sampleRelease(version = "1.8.0", sizeBytes = 256L)
        val fakeRepo = FakeAppUpdateRepository(release = release, downloadedFile = apkFile)
        val vm = AppUpdateViewModel(
            repository = fakeRepo,
            currentVersionProvider = { "1.7.0" },
            ioDispatcher = dispatcher,
        )

        val emittedEffects = mutableListOf<AppUpdateEffect>()
        val collectJob = launch(dispatcher) {
            vm.effects.collect { emittedEffects += it }
        }

        // 1. Check for updates -> finds 1.8.0
        vm.checkForUpdates()
        advanceUntilIdle()
        assertTrue(vm.uiState.value is AppUpdateUiState.UpdateAvailable)

        // 2. User taps Download & Install without install permission granted yet
        vm.startDownloadOrInstall(canInstallPackages = false)
        advanceUntilIdle()
        assertEquals(1, fakeRepo.downloadCount)
        assertTrue(vm.uiState.value is AppUpdateUiState.AwaitingInstallPermission)
        assertEquals(AppUpdateEffect.RequestInstallPermission, emittedEffects.last())

        // 3. User grants permission in Android Settings and returns -> installs cached APK, ZERO re-download!
        vm.onInstallPermissionReturned(canInstallPackages = true)
        advanceUntilIdle()
        assertEquals("Must not re-download APK after permission grant", 1, fakeRepo.downloadCount)
        assertTrue(vm.uiState.value is AppUpdateUiState.ReadyToInstall)
        assertEquals(AppUpdateEffect.LaunchApkInstaller(apkFile.absolutePath), emittedEffects.last())

        collectJob.cancel()
    }

    @Test
    fun viewModel_upToDate_cleansUpInstalledApks() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val apkFile = tempFolder.newFile("geekulator-1.7.0.apk")
        val release = sampleRelease(version = "1.7.0", sizeBytes = 100L)
        val fakeRepo = FakeAppUpdateRepository(release = release, downloadedFile = apkFile)
        val vm = AppUpdateViewModel(
            repository = fakeRepo,
            currentVersionProvider = { "1.7.0" },
            ioDispatcher = dispatcher,
        )

        vm.checkForUpdates()
        advanceUntilIdle()

        assertEquals(AppUpdateUiState.UpToDate("1.7.0"), vm.uiState.first())
        assertEquals(1, fakeRepo.cleanupCount)
    }

    @Test
    fun releaseNotesFormatter_extractsCleanBulletsAndStripsBoilerplate() {
        val raw = """
            ## Highlights
            - **2D Graphing:** Added axis tick labels and π grid
            * Fixed curve delete flash by @henriqclaro in https://github.com/henriqclaro/geekulator/pull/42
            **Full Changelog**: https://github.com/henriqclaro/geekulator/compare/v1.7.0...v1.8.0
        """.trimIndent()
        val items = ReleaseNotesFormatter.extractHighlights(raw)
        assertEquals(
            listOf(
                "2D Graphing: Added axis tick labels and π grid",
                "Fixed curve delete flash",
            ),
            items,
        )
    }

    @Test
    fun viewModel_startupCheck_respectsSessionDismissAndPersistentSkip() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val apkFile = tempFolder.newFile("geekulator-1.9.0.apk")
        val release19 = sampleRelease(version = "1.9.0", sizeBytes = 100L)
        val fakeRepo = FakeAppUpdateRepository(release = release19, downloadedFile = apkFile)
        val vm = AppUpdateViewModel(
            repository = fakeRepo,
            currentVersionProvider = { "1.8.2" },
            ioDispatcher = dispatcher,
        )

        // 1. First launch finds 1.9.0 -> shows startup popup
        vm.checkForUpdatesSilentlyOnStartup()
        advanceUntilIdle()
        assertTrue(vm.showStartupPrompt.value)

        // 2. Session dismiss closes popup and does not reopen in same session
        vm.dismissStartupPromptForSession()
        assertFalse(vm.showStartupPrompt.value)
        vm.checkForUpdatesSilentlyOnStartup()
        advanceUntilIdle()
        assertFalse(vm.showStartupPrompt.value)

        // 3. Skipping version persists skippedVersion so a fresh ViewModel (app restart) stays quiet for 1.9.0
        vm.skipVersionAndDismissPrompt("1.9.0")
        advanceUntilIdle()
        assertEquals("1.9.0", fakeRepo.getSkippedVersion())

        val vmAfterRestart = AppUpdateViewModel(
            repository = fakeRepo,
            currentVersionProvider = { "1.8.2" },
            ioDispatcher = dispatcher,
        )
        vmAfterRestart.checkForUpdatesSilentlyOnStartup()
        advanceUntilIdle()
        assertFalse("Skipped version must not prompt after restart", vmAfterRestart.showStartupPrompt.value)

        // 4. When 1.10.0 is released, popup DOES appear again and clears old skip!
        fakeRepo.currentRelease = sampleRelease(version = "1.10.0", sizeBytes = 100L)
        val vmNextRelease = AppUpdateViewModel(
            repository = fakeRepo,
            currentVersionProvider = { "1.8.2" },
            ioDispatcher = dispatcher,
        )
        vmNextRelease.checkForUpdatesSilentlyOnStartup()
        advanceUntilIdle()
        assertTrue("Newer release after skipped version must prompt", vmNextRelease.showStartupPrompt.value)
    }

    private fun sampleRelease(version: String, sizeBytes: Long) = GitHubReleaseInfo(
        tagName = "v$version",
        versionName = version,
        releaseNotes = "Release notes",
        htmlUrl = "https://github.com/henriqclaro/geekulator/releases/tag/v$version",
        apkName = "geekulator-v$version.apk",
        apkDownloadUrl = "https://github.com/henriqclaro/geekulator/releases/download/v$version/geekulator-v$version.apk",
        apkSizeBytes = sizeBytes,
    )

    private class FakeAppUpdateRepository(
        release: GitHubReleaseInfo,
        private val downloadedFile: File,
    ) : AppUpdateRepository {
        var currentRelease: GitHubReleaseInfo = release
        var downloadCount = 0
        var cleanupCount = 0
        private var cached = false
        private var skipped: String? = null

        override suspend fun fetchLatestRelease(): Result<GitHubReleaseInfo> = Result.success(currentRelease)

        override fun findCachedApk(release: GitHubReleaseInfo): File? =
            if (cached && downloadedFile.exists()) downloadedFile else null

        override suspend fun downloadApk(
            release: GitHubReleaseInfo,
            onProgress: (Long, Long) -> Unit,
        ): Result<File> {
            downloadCount++
            cached = true
            onProgress(release.apkSizeBytes, release.apkSizeBytes)
            return Result.success(downloadedFile)
        }

        override fun cleanupInstalledOrStaleApks(currentVersion: String) {
            cleanupCount++
        }

        override fun getSkippedVersion(): String? = skipped

        override fun setSkippedVersion(versionName: String?) {
            skipped = versionName
        }
    }
}
