package com.bijoy.digime.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.bijoy.digime.data.update.AppUpdateChecker
import com.bijoy.digime.data.update.UpdateRepository
import com.bijoy.digime.logging.AppLogger
import com.bijoy.digime.services.ChatAccessibilityService
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.launch

/**
 * Direct / GitHub distribution capabilities including offline direct SMS,
 * Accessibility+Overlay keyboard chips, GitHub APK updater, and UPI support card.
 */
object DistributionSupport {
    private const val DEVELOPER_UPI_ID = "bijoymistri367@okaxis"
    private const val UPI_DONATE_URI =
        "upi://pay?pa=bijoymistri367@okaxis&pn=Bijoy%20Kumar%20Mistri&tn=Support%20DigiMe%20Development&cu=INR"

    const val isPlayBuild: Boolean = false
    const val supportsDirectSms: Boolean = true
    const val supportsAccessibilityOverlay: Boolean = true
    const val supportsSelfUpdater: Boolean = true
    const val supportsUpiDonation: Boolean = true
    const val supportsBatteryExemption: Boolean = true

    val smsPermissions: Array<String> = arrayOf(
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS
    )

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val component = ComponentName(context, ChatAccessibilityService::class.java).flattenToString()
        return enabled.contains(component)
    }

    fun isOverlayGranted(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun areSmsPermissionsGranted(context: Context): Boolean = smsPermissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    @SuppressLint("BatteryLife")
    fun openBatteryOptimizationSettings(context: Context) {
        val directIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            "package:${context.packageName}".toUri()
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching {
            context.startActivity(directIntent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun createUpdateChecker(context: Context, logger: AppLogger): AppUpdateChecker =
        UpdateRepository(context = context, logger = logger)

    fun buildOptionalPermissionSummary(context: Context): List<String> = listOf(
        "Accessibility Service: ${if (isAccessibilityEnabled(context)) "GRANTED" else "MISSING"}",
        "Overlay Permission: ${if (isOverlayGranted(context)) "GRANTED" else "MISSING"}",
        "SMS Permissions: ${if (areSmsPermissionsGranted(context)) "GRANTED" else "MISSING"}",
        "Ignore Battery Optimizations: ${if (isBatteryOptimizationIgnored(context)) "GRANTED" else "MISSING"}"
    )

    @Composable
    fun ExtraAboutSections(snackbarHostState: SnackbarHostState) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val spacing = DigiMeTheme.spacing

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(spacing.cardCornerRadius),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.medium)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.small)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolunteerActivism,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Support Development (Donate via UPI)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "DigiMe is built independently with privacy first and no ads. If it saves you time, you can support ongoing development via UPI:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f)
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.medium, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "UPI ID",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DEVELOPER_UPI_ID,
                                style = MaterialTheme.typography.bodyLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.small)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("DigiMe UPI ID", DEVELOPER_UPI_ID)
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied UPI ID: $DEVELOPER_UPI_ID")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy UPI ID")
                    }

                    Button(
                        onClick = {
                            val upiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(UPI_DONATE_URI))
                            val chooser = Intent.createChooser(upiIntent, "Donate with UPI App")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                context.startActivity(chooser)
                            } catch (_: Exception) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        "No UPI app found. Tap \"Copy UPI ID\" and pay via any UPI app."
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1.15f)
                    ) {
                        Text("Donate with UPI App")
                    }
                }
            }
        }
    }
}
