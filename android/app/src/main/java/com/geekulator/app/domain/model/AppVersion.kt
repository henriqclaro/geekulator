package com.geekulator.app.domain.model

import com.geekulator.app.BuildConfig

/**
 * Immutable representation of the application's centralized version metadata,
 * sourced at build time from the repository-root `version.properties`.
 */
data class AppVersionInfo(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val versionCode: Int,
    val versionName: String,
    val channel: String,
) {
    /** Formatted SemVer string prefixed with `v` (e.g. `v1.0.0`). */
    val displayTag: String
        get() = "v$versionName"
}

/**
 * Single in-app entry point for querying Geekulator's version metadata
 * (for future About screens, update checks, and diagnostics).
 */
object AppVersion {
    val current: AppVersionInfo = AppVersionInfo(
        major = BuildConfig.APP_VERSION_MAJOR,
        minor = BuildConfig.APP_VERSION_MINOR,
        patch = BuildConfig.APP_VERSION_PATCH,
        versionCode = BuildConfig.APP_VERSION_CODE,
        versionName = BuildConfig.APP_VERSION_NAME,
        channel = BuildConfig.APP_VERSION_CHANNEL,
    )
}
