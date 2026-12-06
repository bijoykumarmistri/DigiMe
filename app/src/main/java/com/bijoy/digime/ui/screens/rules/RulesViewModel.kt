package com.bijoy.digime.ui.screens.rules

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bijoy.digime.AppContainer
import com.bijoy.digime.data.local.entity.AppRuleEntity
import com.bijoy.digime.data.local.entity.ContactRuleEntity
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.ContactFilterMode
import com.bijoy.digime.domain.model.ContactListType
import com.bijoy.digime.platform.DistributionSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppOption(
    val packageName: String,
    val appName: String
)

data class RulesPermissionState(
    val smsPermissionsGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val overlayGranted: Boolean = false
)

data class RulesUiState(
    val settings: AppSettings = AppSettings(),
    val appRules: List<AppRuleEntity> = emptyList(),
    val contactRules: List<ContactRuleEntity> = emptyList(),
    val permissions: RulesPermissionState = RulesPermissionState()
)

class RulesViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val _installedApps = MutableStateFlow<List<InstalledAppOption>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppOption>> = _installedApps.asStateFlow()

    private val _permissions = MutableStateFlow(RulesPermissionState())

    val uiState: StateFlow<RulesUiState> = combine(
        appContainer.preferencesRepository.appSettings,
        appContainer.database.appRuleDao().observeAll(),
        appContainer.database.contactRuleDao().observeAllRules(),
        _permissions
    ) { settings, apps, contacts, perms ->
        RulesUiState(
            settings = settings,
            appRules = apps,
            contactRules = contacts,
            permissions = perms
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RulesUiState()
    )

    init {
        viewModelScope.launch {
            appContainer.database.appRuleDao().insertIfAbsent(AppRuleEntity.DEFAULT_APPS)
        }
    }

    fun refreshPermissions(context: Context) {
        _permissions.value = RulesPermissionState(
            smsPermissionsGranted = DistributionSupport.areSmsPermissionsGranted(context),
            accessibilityEnabled = DistributionSupport.isAccessibilityEnabled(context),
            overlayGranted = DistributionSupport.isOverlayGranted(context)
        )
    }

    fun toggleApp(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            appContainer.database.appRuleDao().setEnabled(packageName, enabled)
            appContainer.logger.info("Rules", "App rule $packageName set to $enabled.")
        }
    }

    fun addCustomApp(app: InstalledAppOption) {
        viewModelScope.launch {
            appContainer.database.appRuleDao().upsert(
                AppRuleEntity(
                    packageName = app.packageName,
                    appName = app.appName,
                    isEnabled = true,
                    isDefault = false
                )
            )
            appContainer.logger.info("Rules", "Added custom app: ${app.appName} (${app.packageName}).")
        }
    }

    fun removeCustomApp(rule: AppRuleEntity) {
        if (rule.isDefault) return
        viewModelScope.launch {
            appContainer.database.appRuleDao().delete(rule)
            appContainer.logger.info("Rules", "Removed custom app: ${rule.appName}.")
        }
    }

    fun loadLaunchableInstalledApps(context: Context) {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                pm.queryIntentActivities(launcherIntent, 0)
                    .mapNotNull { resolveInfo ->
                        val pkg = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == context.packageName) return@mapNotNull null
                        val label = resolveInfo.loadLabel(pm).toString().trim()
                            .takeIf { it.isNotBlank() } ?: pkg
                        InstalledAppOption(packageName = pkg, appName = label)
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.appName.lowercase() }
            }
            _installedApps.value = apps
        }
    }

    fun setIgnoreGroupChats(ignore: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setIgnoreGroupChats(ignore)
        }
    }

    fun setReplyOnlyWhenScreenLockedOrOff(onlyWhenLockedOrOff: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setReplyOnlyWhenScreenLockedOrOff(onlyWhenLockedOrOff)
        }
    }

    fun setCooldownSeconds(seconds: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setCooldownSeconds(seconds)
        }
    }

    fun setSmsAutoReplyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setSmsAutoReplyEnabled(enabled)
            appContainer.logger.info("Rules", "Offline SMS auto-reply set to $enabled.")
        }
    }

    fun setSmsOtpSpamFilterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setSmsOtpSpamFilterEnabled(enabled)
        }
    }

    fun setDailySmsCap(cap: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setDailySmsCap(cap)
        }
    }

    fun setInChatSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setInChatSuggestionsEnabled(enabled)
            appContainer.logger.info("Rules", "In-chat keyboard suggestions set to $enabled.")
        }
    }

    fun setAutoSuggestOnOpen(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setAutoSuggestOnOpen(enabled)
        }
    }

    fun setContactFilterMode(mode: ContactFilterMode) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setContactFilterMode(mode)
        }
    }

    fun addContactRule(contactKey: String, displayName: String, listType: ContactListType) {
        val cleanKey = contactKey.trim()
        if (cleanKey.isBlank()) return
        viewModelScope.launch {
            appContainer.database.contactRuleDao().upsert(
                ContactRuleEntity(
                    contactKey = cleanKey,
                    displayName = displayName.trim().ifBlank { cleanKey },
                    listType = listType.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            appContainer.logger.info("Rules", "Added $cleanKey to ${listType.label}.")
        }
    }

    fun deleteContactRule(rule: ContactRuleEntity) {
        viewModelScope.launch {
            appContainer.database.contactRuleDao().delete(rule)
            appContainer.logger.info("Rules", "Removed ${rule.displayName} from ${rule.listType}.")
        }
    }

    class Factory(private val appContainer: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RulesViewModel(appContainer) as T
        }
    }
}
