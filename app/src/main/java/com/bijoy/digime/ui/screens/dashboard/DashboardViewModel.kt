package com.bijoy.digime.ui.screens.dashboard

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bijoy.digime.AppContainer
import com.bijoy.digime.data.local.entity.ReplyLogEntity
import com.bijoy.digime.domain.model.ModelStatus
import com.bijoy.digime.domain.model.PermissionReadiness
import com.bijoy.digime.services.ChatAccessibilityService
import com.bijoy.digime.services.DigiMeNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val masterEnabled: Boolean = false,
    val modelStatus: ModelStatus = ModelStatus.NotConfigured,
    val activeModelName: String = "",
    val useNpuBackend: Boolean = false,
    val useGpuBackend: Boolean = true,
    val permissions: PermissionReadiness = PermissionReadiness(),
    val recentReplies: List<ReplyLogEntity> = emptyList()
)

class DashboardViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val _permissions = MutableStateFlow(PermissionReadiness())

    val uiState: StateFlow<DashboardUiState> = combine(
        appContainer.preferencesRepository.appSettings,
        appContainer.llmEngine.status,
        _permissions,
        appContainer.database.replyLogDao().observeRecentLogs(limit = 20)
    ) { settings, modelStatus, permissions, recentReplies ->
        DashboardUiState(
            masterEnabled = settings.masterEnabled,
            modelStatus = modelStatus,
            activeModelName = settings.activeModelName,
            useNpuBackend = settings.useNpuBackend,
            useGpuBackend = settings.useGpuBackend,
            permissions = permissions,
            recentReplies = recentReplies
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState()
    )

    fun setMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setMasterEnabled(enabled)
            appContainer.logger.info(
                "Dashboard",
                "Master auto-reply switch set to ${if (enabled) "ON" else "OFF"}."
            )
        }
    }

    fun deleteReplyLog(id: Long) {
        viewModelScope.launch {
            appContainer.database.replyLogDao().deleteById(id)
            appContainer.logger.info("Dashboard", "Deleted auto-reply log #$id.")
        }
    }

    fun restoreReplyLog(log: ReplyLogEntity) {
        viewModelScope.launch {
            appContainer.database.replyLogDao().insert(log)
            appContainer.logger.info("Dashboard", "Restored auto-reply log #${log.id}.")
        }
    }

    fun clearAllReplyLogs() {
        viewModelScope.launch {
            appContainer.database.replyLogDao().clearAll()
            appContainer.logger.info("Dashboard", "Cleared all recent auto-reply logs.")
        }
    }

    fun refreshPermissions(context: Context) {
        val postNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val smsGranted = listOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS
        ).all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }

        val overlayGranted = Settings.canDrawOverlays(context)

        val enabledNotifListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val notifComponent = ComponentName(
            context,
            DigiMeNotificationListenerService::class.java
        ).flattenToString()
        val notificationListenerEnabled = enabledNotifListeners.contains(notifComponent)

        val enabledAccessibility = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val accessibilityComponent = ComponentName(
            context,
            ChatAccessibilityService::class.java
        ).flattenToString()
        val accessibilityEnabled = enabledAccessibility.contains(accessibilityComponent)

        _permissions.value = PermissionReadiness(
            notificationListenerEnabled = notificationListenerEnabled,
            postNotificationsGranted = postNotificationsGranted,
            smsPermissionsGranted = smsGranted,
            overlayGranted = overlayGranted,
            accessibilityEnabled = accessibilityEnabled
        )
    }

    class Factory(private val appContainer: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(appContainer) as T
        }
    }
}
