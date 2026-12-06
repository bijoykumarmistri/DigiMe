package com.bijoy.digime.platform

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import com.bijoy.digime.BuildConfig
import com.bijoy.digime.data.update.AppUpdateChecker
import com.bijoy.digime.data.update.UpdateCheckResult
import com.bijoy.digime.logging.AppLogger

/**
 * Google Play Store distribution capabilities.
 * Keeps restricted permissions (Accessibility, direct SMS, overlay, battery exemption),
 * external APK self-updaters, and external UPI payment intents completely out of the Play build.
 */
object DistributionSupport {
    const val isPlayBuild: Boolean = true
    const val supportsDirectSms: Boolean = false
    const val supportsAccessibilityOverlay: Boolean = false
    const val supportsSelfUpdater: Boolean = false
    const val supportsUpiDonation: Boolean = false
    const val supportsBatteryExemption: Boolean = false

    val smsPermissions: Array<String> = emptyArray()

    fun isAccessibilityEnabled(context: Context): Boolean = false

    fun isOverlayGranted(context: Context): Boolean = false

    fun areSmsPermissionsGranted(context: Context): Boolean = false

    fun isBatteryOptimizationIgnored(context: Context): Boolean = false

    fun openBatteryOptimizationSettings(context: Context) = Unit

    fun createUpdateChecker(context: Context, logger: AppLogger): AppUpdateChecker =
        object : AppUpdateChecker {
            override suspend fun checkForUpdates(): UpdateCheckResult =
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
        }

    fun buildOptionalPermissionSummary(context: Context): List<String> = emptyList()

    @Composable
    fun ExtraAboutSections(snackbarHostState: SnackbarHostState) = Unit
}
