package com.bijoy.digime.logging

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.bijoy.digime.AppContainer
import com.bijoy.digime.BuildConfig
import com.bijoy.digime.services.ChatAccessibilityService
import com.bijoy.digime.services.DigiMeNotificationListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exports a combined diagnostic report (device/app metadata + last_crash.log +
 * digime_app.log + process-scoped logcat dump) with optional privacy redaction
 * and FileProvider URI generation for sharing on non-rooted devices.
 */
class LogcatExporter(
    private val context: Context,
    private val appContainer: AppContainer
) {
    private val appContext = context.applicationContext

    suspend fun buildReportText(redactPrivacy: Boolean = true): String = withContext(Dispatchers.IO) {
        val settings = appContainer.preferencesRepository.appSettings.first()
        val engineState = appContainer.llmEngine.engineState.value
        val activeBackend = appContainer.llmEngine.activeBackend.value

        val rawReport = buildString {
            appendLine("==================================================")
            appendLine("DigiMe Diagnostic & Logcat Report")
            appendLine("==================================================")
            appendLine("Generated At: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())}")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Package: ${BuildConfig.APPLICATION_ID}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Active Model: ${settings.activeModelName.ifBlank { "None" }}")
            appendLine("Engine State: ${engineState.label} (Backend: $activeBackend)")
            appendLine("Privacy Redaction: ${if (redactPrivacy) "ENABLED" else "DISABLED"}")
            appendLine()
            appendLine("--- Permissions Health ---")
            appendLine(buildPermissionSummary())
            appendLine()

            val lastCrash = appContainer.logger.readLastCrashText()
            appendLine("--- Last Crash Log (last_crash.log) ---")
            if (lastCrash.isBlank()) {
                appendLine("(No crash recorded)")
            } else {
                appendLine(lastCrash.trim())
            }
            appendLine()

            val appLog = appContainer.logger.readAppLogText()
            appendLine("--- In-App Log (digime_app.log) ---")
            if (appLog.isBlank()) {
                appendLine("(No app log entries)")
            } else {
                appendLine(appLog.trim())
            }
            appendLine()

            appendLine("--- Process Logcat (PID ${Process.myPid()}) ---")
            appendLine(captureProcessLogcat())
        }

        if (redactPrivacy) redactSensitiveData(rawReport) else rawReport
    }

    suspend fun exportToShareableUri(redactPrivacy: Boolean = true): Uri = withContext(Dispatchers.IO) {
        val reportText = buildReportText(redactPrivacy = redactPrivacy)
        val logsDir = appContainer.logger.logsDir
        if (!logsDir.exists()) logsDir.mkdirs()

        // Clean up older exported report files so cache stays tidy
        logsDir.listFiles { f -> f.name.startsWith("digime_report_") && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(3)
            ?.forEach { it.delete() }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val exportFile = File(logsDir, "digime_report_$stamp.txt")
        exportFile.writeText(reportText)

        FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            exportFile
        )
    }

    private fun captureProcessLogcat(): String {
        return runCatching {
            val process = Runtime.getRuntime().exec(
                arrayOf("logcat", "-d", "--pid=${Process.myPid()}", "-v", "time")
            )
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            output.trim().ifBlank { "(Process logcat output empty)" }
        }.getOrElse { error ->
            "(Unable to capture logcat: ${error.message})"
        }
    }

    private fun buildPermissionSummary(): String {
        val notifListener = Settings.Secure.getString(
            appContext.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty().contains(
            ComponentName(appContext, DigiMeNotificationListenerService::class.java).flattenToString()
        )

        val accessibility = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().contains(
            ComponentName(appContext, ChatAccessibilityService::class.java).flattenToString()
        )

        val overlay = Settings.canDrawOverlays(appContext)

        val smsGranted = listOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS
        ).all {
            ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
        }

        val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBatteryOpt = powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) == true

        return buildString {
            appendLine("Notification Access: ${if (notifListener) "GRANTED" else "MISSING"}")
            appendLine("Accessibility Service: ${if (accessibility) "GRANTED" else "MISSING"}")
            appendLine("Overlay Permission: ${if (overlay) "GRANTED" else "MISSING"}")
            appendLine("SMS Permissions: ${if (smsGranted) "GRANTED" else "MISSING"}")
            appendLine("Post Notifications: ${if (postNotif) "GRANTED" else "MISSING"}")
            append("Ignore Battery Optimizations: ${if (ignoringBatteryOpt) "GRANTED" else "MISSING"}")
        }
    }

    fun redactSensitiveData(input: String): String {
        var result = input
        // Mask phone numbers (international or local 8-15 digits, allowing spaces/dashes)
        result = PHONE_REGEX.replace(result, "[REDACTED_PHONE]")
        // Mask chat message bodies if any appear after common message/body prefixes
        result = MESSAGE_BODY_REGEX.replace(result) { match ->
            "${match.groupValues[1]}[REDACTED_MESSAGE]"
        }
        return result
    }

    private companion object {
        val PHONE_REGEX = Regex("""(?<!\d)(?:\+?\d[\d\s\-]{7,14}\d)(?!\d)""")
        val MESSAGE_BODY_REGEX = Regex(
            """((?:incomingMessage|generatedReply|messageBody|messageText|In:|Reply:)\s*[:=]\s*)([^\r\n]+)""",
            RegexOption.IGNORE_CASE
        )
    }
}
