package com.geekulator.app.data.repository

import com.geekulator.app.domain.model.AppUpdateErrorKind
import com.geekulator.app.domain.model.GITHUB_LATEST_RELEASE_API_URL
import com.geekulator.app.domain.model.GitHubReleaseInfo
import com.geekulator.app.domain.model.SemVerComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class AppUpdateException(val kind: AppUpdateErrorKind) : IOException(kind.name)

interface AppUpdateRepository {
    suspend fun fetchLatestRelease(): Result<GitHubReleaseInfo>

    fun findCachedApk(release: GitHubReleaseInfo): File?

    suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ): Result<File>

    fun cleanupInstalledOrStaleApks(currentVersion: String)

    fun getSkippedVersion(): String? = null

    fun setSkippedVersion(versionName: String?) = Unit
}

class NoOpAppUpdateRepository : AppUpdateRepository {
    override suspend fun fetchLatestRelease(): Result<GitHubReleaseInfo> =
        Result.failure(AppUpdateException(AppUpdateErrorKind.NO_RELEASE_FOUND))

    override fun findCachedApk(release: GitHubReleaseInfo): File? = null

    override suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ): Result<File> = Result.failure(AppUpdateException(AppUpdateErrorKind.DOWNLOAD_FAILED))

    override fun cleanupInstalledOrStaleApks(currentVersion: String) = Unit
}

class GitHubAppUpdateRepository(
    private val cacheRootDir: File,
    private val latestReleaseUrl: String = GITHUB_LATEST_RELEASE_API_URL,
    private val readSkippedVersion: () -> String? = { null },
    private val writeSkippedVersion: (String?) -> Unit = {},
) : AppUpdateRepository {

    private val updatesDir: File
        get() = File(cacheRootDir, UPDATES_SUBDIR).apply { if (!exists()) mkdirs() }

    override suspend fun fetchLatestRelease(): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = openConnection(
                urlString = latestReleaseUrl,
                acceptHeader = "application/vnd.github+json",
                readTimeoutMs = 15_000,
            )
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext Result.failure(AppUpdateException(AppUpdateErrorKind.NO_RELEASE_FOUND))
            }
            if (status !in 200..299) {
                return@withContext Result.failure(AppUpdateException(AppUpdateErrorKind.NETWORK))
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = parseReleaseJson(body)
                ?: return@withContext Result.failure(AppUpdateException(AppUpdateErrorKind.NO_APK_ASSET))
            // Keep at most the target version APK in cache; remove older cached APKs.
            cleanupOtherVersions(keepVersion = parsed.versionName)
            Result.success(parsed)
        } catch (e: AppUpdateException) {
            Result.failure(e)
        } catch (_: Exception) {
            Result.failure(AppUpdateException(AppUpdateErrorKind.NETWORK))
        } finally {
            connection?.disconnect()
        }
    }

    override fun findCachedApk(release: GitHubReleaseInfo): File? {
        val target = targetApkFile(release.versionName)
        if (!target.exists() || !target.isFile) return null
        val len = target.length()
        if (len <= 0L) return null
        if (release.apkSizeBytes > 0L && len != release.apkSizeBytes) return null
        return target
    }

    override suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        // Never re-download if the exact verified APK is already cached!
        findCachedApk(release)?.let { existing ->
            val size = existing.length()
            onProgress(size, size)
            return@withContext Result.success(existing)
        }

        val finalFile = targetApkFile(release.versionName)
        val partFile = File(updatesDir, "${finalFile.name}.part")
        if (partFile.exists()) partFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(
                urlString = release.apkDownloadUrl,
                acceptHeader = "application/octet-stream",
                readTimeoutMs = 30_000,
            )
            val status = connection.responseCode
            if (status !in 200..299) {
                partFile.delete()
                return@withContext Result.failure(AppUpdateException(AppUpdateErrorKind.DOWNLOAD_FAILED))
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastReported = 0L

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 64 * 1024 || downloaded == totalBytes) {
                            lastReported = downloaded
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L || (release.apkSizeBytes > 0L && downloaded != release.apkSizeBytes)) {
                partFile.delete()
                return@withContext Result.failure(AppUpdateException(AppUpdateErrorKind.DOWNLOAD_FAILED))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            onProgress(downloaded, totalBytes.coerceAtLeast(downloaded))
            Result.success(finalFile)
        } catch (e: kotlinx.coroutines.CancellationException) {
            partFile.delete()
            throw e
        } catch (_: Exception) {
            partFile.delete()
            Result.failure(AppUpdateException(AppUpdateErrorKind.DOWNLOAD_FAILED))
        } finally {
            connection?.disconnect()
        }
    }

    override fun cleanupInstalledOrStaleApks(currentVersion: String) {
        val dir = File(cacheRootDir, UPDATES_SUBDIR)
        if (!dir.exists() || !dir.isDirectory) return
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { file ->
            when {
                file.name.endsWith(".part") -> file.delete()
                file.name.endsWith(".apk") -> {
                    val fileVersion = extractVersionFromApkFileName(file.name)
                    val isInstalledOrOlder = fileVersion != null &&
                        !SemVerComparator.isNewer(fileVersion, currentVersion)
                    val isStale = now - file.lastModified() > STALE_APK_MAX_AGE_MS
                    if (isInstalledOrOlder || isStale) {
                        file.delete()
                    }
                }
            }
        }
    }

    override fun getSkippedVersion(): String? = readSkippedVersion()

    override fun setSkippedVersion(versionName: String?) = writeSkippedVersion(versionName)

    private fun cleanupOtherVersions(keepVersion: String) {
        val dir = File(cacheRootDir, UPDATES_SUBDIR)
        if (!dir.exists() || !dir.isDirectory) return
        val keepName = apkFileNameForVersion(keepVersion)
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk") && file.name != keepName) {
                file.delete()
            }
        }
    }

    private fun targetApkFile(versionName: String): File =
        File(updatesDir, apkFileNameForVersion(versionName))

    private fun openFollowingRedirects(
        urlString: String,
        acceptHeader: String,
        readTimeoutMs: Int,
        maxRedirects: Int = 5,
    ): HttpURLConnection {
        var currentUrl = urlString
        repeat(maxRedirects) {
            val conn = openConnection(currentUrl, acceptHeader, readTimeoutMs)
            val code = conn.responseCode
            if (code in 301..303 || code == 307 || code == 308) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw AppUpdateException(AppUpdateErrorKind.DOWNLOAD_FAILED)
                }
                currentUrl = location
            } else {
                return conn
            }
        }
        throw AppUpdateException(AppUpdateErrorKind.DOWNLOAD_FAILED)
    }

    private fun openConnection(
        urlString: String,
        acceptHeader: String,
        readTimeoutMs: Int,
    ): HttpURLConnection {
        val conn = (URL(urlString).openConnection() as HttpURLConnection)
        conn.requestMethod = "GET"
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 10_000
        conn.readTimeout = readTimeoutMs
        conn.setRequestProperty("Accept", acceptHeader)
        conn.setRequestProperty("User-Agent", "Geekulator-Android")
        return conn
    }

    companion object {
        private const val UPDATES_SUBDIR = "updates"
        private const val APK_PREFIX = "geekulator-"
        private const val APK_SUFFIX = ".apk"
        private const val STALE_APK_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L

        internal fun apkFileNameForVersion(versionName: String): String {
            val safe = SemVerComparator.normalize(versionName)
                .replace(Regex("[^0-9A-Za-z._-]"), "_")
            return "$APK_PREFIX$safe$APK_SUFFIX"
        }

        internal fun extractVersionFromApkFileName(fileName: String): String? {
            if (!fileName.startsWith(APK_PREFIX) || !fileName.endsWith(APK_SUFFIX)) return null
            return fileName.removePrefix(APK_PREFIX).removeSuffix(APK_SUFFIX)
                .takeIf { it.isNotBlank() }
        }

        internal fun parseReleaseJson(rawJson: String): GitHubReleaseInfo? {
            val root = JSONObject(rawJson)
            if (root.optBoolean("draft", false)) return null
            val tagName = root.optString("tag_name", "").trim()
            if (tagName.isEmpty()) return null
            val versionName = SemVerComparator.normalize(tagName)
            val body = root.optString("body", "").trim()
            val htmlUrl = root.optString("html_url", "").trim()
            val assets = root.optJSONArray("assets") ?: return null

            var preferredAsset: JSONObject? = null
            var fallbackAsset: JSONObject? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (!name.endsWith(".apk", ignoreCase = true) || downloadUrl.isBlank()) continue
                if (name.contains("geekulator", ignoreCase = true)) {
                    preferredAsset = asset
                    break
                }
                if (fallbackAsset == null) {
                    fallbackAsset = asset
                }
            }
            val chosen = preferredAsset ?: fallbackAsset ?: return null
            return GitHubReleaseInfo(
                tagName = tagName,
                versionName = versionName,
                releaseNotes = body,
                htmlUrl = htmlUrl,
                apkName = chosen.optString("name", ""),
                apkDownloadUrl = chosen.optString("browser_download_url", ""),
                apkSizeBytes = chosen.optLong("size", -1L),
            )
        }
    }
}
