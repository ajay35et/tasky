package com.example.data.update

import com.squareup.moshi.JsonClass

object AppUpdateConfig {
    // Configure your GitHub repository details here:
    const val GITHUB_USER = "<GITHUB_USER>"
    const val REPO_NAME = "<REPO_NAME>"

    val isConfigured: Boolean
        get() = GITHUB_USER.isNotBlank() &&
            REPO_NAME.isNotBlank() &&
            !GITHUB_USER.startsWith("<") &&
            !REPO_NAME.startsWith("<")

    val stableVersionUrl: String
        get() = "https://raw.githubusercontent.com/$GITHUB_USER/$REPO_NAME/main/version.json"

    val betaVersionUrl: String
        get() = "https://raw.githubusercontent.com/$GITHUB_USER/$REPO_NAME/main/version_beta.json"

    val releasesFallbackUrl: String
        get() = "https://github.com/$GITHUB_USER/$REPO_NAME/releases"
}

@JsonClass(generateAdapter = true)
data class GitHubReleaseVersion(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val apkUrl: String = "",
    val changelog: String = "",
    val forceUpdate: Boolean = false,
    val isPrerelease: Boolean = false
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val release: GitHubReleaseVersion,
        val fromBetaChannel: Boolean
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentVersionCode: Int,
        val currentVersionName: String,
        val checkedBetaChannel: Boolean
    ) : UpdateCheckResult()

    data object NotConfigured : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()
}
