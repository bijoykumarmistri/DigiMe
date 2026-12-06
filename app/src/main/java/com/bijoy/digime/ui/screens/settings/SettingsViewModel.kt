package com.bijoy.digime.ui.screens.settings

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bijoy.digime.AppContainer
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.services.ChatAccessibilityService
import com.bijoy.digime.services.DigiMeNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionHealthState(
    val notificationAccess: Boolean = false,
    val accessibilityService: Boolean = false,
    val overlayPermission: Boolean = false,
    val smsPermissions: Boolean = false,
    val postNotifications: Boolean = false,
    val ignoreBatteryOptimizations: Boolean = false
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val permissionHealth: PermissionHealthState = PermissionHealthState()
)

class SettingsViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val _permissionHealth = MutableStateFlow(PermissionHealthState())

    val uiState: StateFlow<SettingsUiState> = combine(
        appContainer.preferencesRepository.appSettings,
        _permissionHealth
    ) { settings, health ->
        SettingsUiState(
            settings = settings,
            permissionHealth = health
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun refreshPermissionHealth(context: Context) {
        val notifAccess = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty().contains(
            ComponentName(context, DigiMeNotificationListenerService::class.java).flattenToString()
        )

        val accessibility = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().contains(
            ComponentName(context, ChatAccessibilityService::class.java).flattenToString()
        )

        val overlay = Settings.canDrawOverlays(context)

        val sms = listOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS
        ).all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }

        val postNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        _permissionHealth.value = PermissionHealthState(
            notificationAccess = notifAccess,
            accessibilityService = accessibility,
            overlayPermission = overlay,
            smsPermissions = sms,
            postNotifications = postNotifications,
            ignoreBatteryOptimizations = batteryExempt
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setThemeMode(mode)
            appContainer.logger.info("Settings", "Theme mode changed to ${mode.name}.")
        }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setDynamicColorEnabled(enabled)
            appContainer.logger.info("Settings", "Dynamic color set to $enabled.")
        }
    }

    fun setUseGpuBackend(useGpu: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setUseGpuBackend(useGpu)
            appContainer.logger.info("Settings", "Preferred backend set to ${if (useGpu) "GPU" else "CPU"}.")
        }
    }

    fun setIdleTimeoutMinutes(minutes: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setIdleTimeoutMinutes(minutes)
            appContainer.logger.info("Settings", "Idle unload timeout set to ${minutes}m.")
        }
    }

    fun setTemperature(temperature: Float) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setTemperature(temperature)
        }
    }

    fun setMaxTokens(maxTokens: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setMaxTokens(maxTokens)
        }
    }

    fun setDiscloseAiReply(disclose: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setDiscloseAiReply(disclose)
            appContainer.logger.info("Settings", "Disclose AI in replies set to $disclose.")
        }
    }

    class Factory(private val appContainer: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(appContainer) as T
        }
    }
}
