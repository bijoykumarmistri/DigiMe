package com.bijoy.digime.data.update

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val latestVersion: String,
        val currentVersion: String,
        val releaseName: String,
        val releaseNotes: String,
        val htmlUrl: String,
        val downloadUrl: String?,
        val publishedAt: String,
        val apkSizeFormatted: String?
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

interface AppUpdateChecker {
    suspend fun checkForUpdates(): UpdateCheckResult
}
