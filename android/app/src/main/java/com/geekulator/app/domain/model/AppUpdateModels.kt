package com.geekulator.app.domain.model

const val GITHUB_REPO_OWNER = "henriqclaro"
const val GITHUB_REPO_NAME = "geekulator"
const val GITHUB_REPO_URL = "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME"
const val GITHUB_LATEST_RELEASE_API_URL =
    "https://api.github.com/repos/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/latest"

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
)

enum class AppUpdateErrorKind {
    NETWORK,
    NO_RELEASE_FOUND,
    NO_APK_ASSET,
    DOWNLOAD_FAILED,
    INSTALL_FAILED,
}

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState

    data object Checking : AppUpdateUiState

    data class UpToDate(val currentVersion: String) : AppUpdateUiState

    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val alreadyDownloaded: Boolean = false,
    ) : AppUpdateUiState

    data class Downloading(
        val release: GitHubReleaseInfo,
        val progressFraction: Float?,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkPath: String,
    ) : AppUpdateUiState

    data class AwaitingInstallPermission(
        val release: GitHubReleaseInfo,
        val apkPath: String,
    ) : AppUpdateUiState

    data class Error(val kind: AppUpdateErrorKind) : AppUpdateUiState
}

/**
 * Deterministic SemVer 2.0.0 comparator for GitHub release tags (e.g. "v1.7.0", "1.6.9-beta.1").
 */
object SemVerComparator {
    private data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: String?,
    )

    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isNewer(candidateRaw: String, currentRaw: String): Boolean {
        val candidate = parse(candidateRaw) ?: return false
        val current = parse(currentRaw) ?: return false
        if (candidate.major != current.major) return candidate.major > current.major
        if (candidate.minor != current.minor) return candidate.minor > current.minor
        if (candidate.patch != current.patch) return candidate.patch > current.patch
        // Same major.minor.patch: stable release (preRelease == null) is newer than a pre-release
        return when {
            candidate.preRelease == null && current.preRelease != null -> true
            candidate.preRelease != null && current.preRelease == null -> false
            candidate.preRelease != null && current.preRelease != null ->
                candidate.preRelease > current.preRelease
            else -> false
        }
    }

    private fun parse(raw: String): ParsedVersion? {
        val cleaned = normalize(raw).substringBefore("+")
        if (cleaned.isEmpty()) return null
        val corePart = cleaned.substringBefore("-")
        val prePart = cleaned.substringAfter("-", missingDelimiterValue = "").takeIf { it.isNotEmpty() }
        val segments = corePart.split(".")
        if (segments.isEmpty()) return null
        val major = segments.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = segments.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = segments.getOrNull(2)?.toIntOrNull() ?: 0
        return ParsedVersion(major = major, minor = minor, patch = patch, preRelease = prePart)
    }
}
