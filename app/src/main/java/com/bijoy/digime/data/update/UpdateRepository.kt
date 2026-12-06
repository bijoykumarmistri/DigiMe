package com.bijoy.digime.data.update

import android.content.Context
import com.bijoy.digime.BuildConfig
import com.bijoy.digime.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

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

class UpdateRepository(
    private val context: Context,
    private val logger: AppLogger,
    private val repoOwnerRepo: String = "bijoykumarmistri/DigiMe"
) {

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        try {
            logger.info("UpdateRepository", "Checking for updates from repo: $repoOwnerRepo")
            val apiUrl = "https://api.github.com/repos/$repoOwnerRepo/releases/latest"
            val url = URL(apiUrl)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "DigiMe-AndroidApp/${BuildConfig.VERSION_NAME}")
            }

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                    logger.warn("UpdateRepository", "No GitHub releases found for $repoOwnerRepo")
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }
                val errMessage = "GitHub API returned HTTP $responseCode"
                logger.warn("UpdateRepository", errMessage)
                return@withContext UpdateCheckResult.Error(errMessage)
            }

            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)

            val tagName = json.optString("tag_name", "").trim()
            val releaseName = json.optString("name", tagName).ifBlank { tagName }
            val releaseNotes = json.optString("body", "No release notes provided.")
            val htmlUrl = json.optString("html_url", "https://github.com/$repoOwnerRepo/releases")
            val publishedAt = json.optString("published_at", "")

            var downloadUrl: String? = null
            var apkSizeFormatted: String? = null

            val assets = json.optJSONArray("assets")
            if (assets != null && assets.length() > 0) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        downloadUrl = if (asset.has("browser_download_url")) asset.getString("browser_download_url") else null
                        val sizeBytes = asset.optLong("size", 0L)
                        if (sizeBytes > 0) {
                            apkSizeFormatted = formatFileSize(sizeBytes)
                        }
                        break
                    }
                }
            }

            if (downloadUrl == null) {
                downloadUrl = htmlUrl
            }

            val isNewer = isVersionNewer(latestTag = tagName, currentVersion = currentVersion)

            if (isNewer) {
                logger.info("UpdateRepository", "Update available! Latest: $tagName, Current: $currentVersion")
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = tagName.removePrefix("v").removePrefix("V"),
                    currentVersion = currentVersion,
                    releaseName = releaseName,
                    releaseNotes = releaseNotes,
                    htmlUrl = htmlUrl,
                    downloadUrl = downloadUrl,
                    publishedAt = publishedAt,
                    apkSizeFormatted = apkSizeFormatted
                )
            } else {
                logger.info("UpdateRepository", "App is up to date (Version $currentVersion)")
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: Exception) {
            val errorMsg = e.localizedMessage ?: "Failed to check for updates. Check internet connection."
            logger.error("UpdateRepository", "Error checking for updates", e)
            UpdateCheckResult.Error(errorMsg)
        }
    }

    /**
     * Compares latest tag version (e.g. "v0.1.1" or "0.2.0") with current version (e.g. "0.1.0-alpha").
     * Returns true if tag version > current version.
     */
    private fun isVersionNewer(latestTag: String, currentVersion: String): Boolean {
        if (latestTag.isBlank()) return false

        val cleanTag = latestTag.lowercase(Locale.US).removePrefix("v").split("-")[0]
        val cleanCurrent = currentVersion.lowercase(Locale.US).removePrefix("v").split("-")[0]

        val tagParts = cleanTag.split(".").mapNotNull { it.toIntOrNull() }
        val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

        if (tagParts.isEmpty() || currentParts.isEmpty()) {
            return latestTag.trim() != currentVersion.trim()
        }

        val maxLen = maxOf(tagParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val tagPart = tagParts.getOrElse(i) { 0 }
            val currentPart = currentParts.getOrElse(i) { 0 }
            if (tagPart > currentPart) return true
            if (tagPart < currentPart) return false
        }
        return false
    }

    private fun formatFileSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
