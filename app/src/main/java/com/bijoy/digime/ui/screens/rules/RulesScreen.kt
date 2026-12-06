package com.bijoy.digime.ui.screens.rules

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bijoy.digime.data.local.entity.AppRuleEntity
import com.bijoy.digime.data.local.entity.ContactRuleEntity
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.ContactFilterMode
import com.bijoy.digime.domain.model.ContactListType
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.platform.DistributionSupport
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.launch

private enum class RulesTab(
    val label: String,
    val icon: ImageVector,
) {
    APPS("Apps", Icons.Rounded.Apps),
    CHANNELS("Channels", Icons.Rounded.Tune),
    SAFETY("Safety", Icons.Rounded.Shield)
}

@Composable
fun RulesScreen(
    viewModel: RulesViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.refreshPermissions(context)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    RulesContent(
        uiState = uiState,
        installedApps = installedApps,
        snackbarHostState = snackbarHostState,
        onToggleApp = viewModel::toggleApp,
        onAddCustomApp = viewModel::addCustomApp,
        onRemoveCustomApp = { rule ->
            viewModel.removeCustomApp(rule)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Removed ${rule.appName}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.addCustomApp(InstalledAppOption(rule.packageName, rule.appName))
                    if (!rule.isEnabled) {
                        viewModel.toggleApp(rule.packageName, enabled = false)
                    }
                }
            }
        },
        onLoadInstalledApps = { viewModel.loadLaunchableInstalledApps(context) },
        onInChatSuggestionsChange = viewModel::setInChatSuggestionsEnabled,
        onAutoSuggestOnOpenChange = viewModel::setAutoSuggestOnOpen,
        onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
        onOpenOverlaySettings = { openOverlaySettings(context) },
        onRequestSmsPermissions = {
            if (DistributionSupport.smsPermissions.isNotEmpty()) {
                smsPermissionLauncher.launch(DistributionSupport.smsPermissions)
            }
        },
        onSmsAutoReplyChange = { enabled ->
            if (enabled && !uiState.permissions.smsPermissionsGranted &&
                DistributionSupport.smsPermissions.isNotEmpty()
            ) {
                smsPermissionLauncher.launch(DistributionSupport.smsPermissions)
            }
            viewModel.setSmsAutoReplyEnabled(enabled)
        },
        onOtpSpamFilterChange = viewModel::setSmsOtpSpamFilterEnabled,
        onDailySmsCapChange = viewModel::setDailySmsCap,
        onIgnoreGroupChatsChange = viewModel::setIgnoreGroupChats,
        onScreenLockedOnlyChange = viewModel::setReplyOnlyWhenScreenLockedOrOff,
        onCooldownChange = viewModel::setCooldownSeconds,
        onContactFilterModeChange = viewModel::setContactFilterMode,
        onAddContactRule = viewModel::addContactRule,
        onDeleteContactRule = { rule, listType ->
            viewModel.deleteContactRule(rule)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Removed ${rule.displayName}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.addContactRule(rule.contactKey, rule.displayName, listType)
                }
            }
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesContent(
    uiState: RulesUiState,
    installedApps: List<InstalledAppOption>,
    snackbarHostState: SnackbarHostState,
    onToggleApp: (String, Boolean) -> Unit,
    onAddCustomApp: (InstalledAppOption) -> Unit,
    onRemoveCustomApp: (AppRuleEntity) -> Unit,
    onLoadInstalledApps: () -> Unit,
    onInChatSuggestionsChange: (Boolean) -> Unit,
    onAutoSuggestOnOpenChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestSmsPermissions: () -> Unit,
    onSmsAutoReplyChange: (Boolean) -> Unit,
    onOtpSpamFilterChange: (Boolean) -> Unit,
    onDailySmsCapChange: (Int) -> Unit,
    onIgnoreGroupChatsChange: (Boolean) -> Unit,
    onScreenLockedOnlyChange: (Boolean) -> Unit,
    onCooldownChange: (Int) -> Unit,
    onContactFilterModeChange: (ContactFilterMode) -> Unit,
    onAddContactRule: (String, String, ContactListType) -> Unit,
    onDeleteContactRule: (ContactRuleEntity, ContactListType) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = DigiMeTheme.spacing
    var selectedTab by rememberSaveable { mutableStateOf(RulesTab.APPS) }
    var showAppPickerDialog by remember { mutableStateOf(false) }
    var showAddContactDialog by remember { mutableStateOf(false) }

    val activeListType = when (uiState.settings.contactFilterMode) {
        ContactFilterMode.ALL_EXCEPT_BLACKLIST -> ContactListType.BLACKLIST
        ContactFilterMode.ONLY_WHITELIST -> ContactListType.WHITELIST
    }
    val filteredContacts = remember(uiState.contactRules, activeListType) {
        uiState.contactRules.filter { it.listType == activeListType.name }
    }
    val enabledAppCount = remember(uiState.appRules) {
        uiState.appRules.count { it.isEnabled }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Rules",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Where, how & who DigiMe replies to",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(spacing.medium)
            ) {
                RulesOverviewBanner(
                    enabledApps = enabledAppCount,
                    totalApps = uiState.appRules.size,
                    smsEnabled = uiState.settings.smsAutoReplyEnabled,
                    suggestionsEnabled = uiState.settings.inChatSuggestionsEnabled,
                    cooldownSeconds = uiState.settings.cooldownSeconds,
                    onSelectTab = { selectedTab = it }
                )

                val visibleTabs = remember {
                    RulesTab.entries.filter {
                        it != RulesTab.CHANNELS ||
                            DistributionSupport.supportsDirectSms ||
                            DistributionSupport.supportsAccessibilityOverlay
                    }
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    visibleTabs.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = visibleTabs.size
                            ),
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        ) {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.small))

            when (selectedTab) {
                RulesTab.APPS -> AppsTabContent(
                    appRules = uiState.appRules,
                    enabledCount = enabledAppCount,
                    onToggleApp = onToggleApp,
                    onRemoveCustomApp = onRemoveCustomApp,
                    onOpenAddAppPicker = {
                        onLoadInstalledApps()
                        showAppPickerDialog = true
                    }
                )

                RulesTab.CHANNELS -> ChannelsTabContent(
                    uiState = uiState,
                    onInChatSuggestionsChange = onInChatSuggestionsChange,
                    onAutoSuggestOnOpenChange = onAutoSuggestOnOpenChange,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenOverlaySettings = onOpenOverlaySettings,
                    onRequestSmsPermissions = onRequestSmsPermissions,
                    onSmsAutoReplyChange = onSmsAutoReplyChange,
                    onOtpSpamFilterChange = onOtpSpamFilterChange,
                    onDailySmsCapChange = onDailySmsCapChange
                )

                RulesTab.SAFETY -> SafetyTabContent(
                    uiState = uiState,
                    activeListType = activeListType,
                    filteredContacts = filteredContacts,
                    onIgnoreGroupChatsChange = onIgnoreGroupChatsChange,
                    onScreenLockedOnlyChange = onScreenLockedOnlyChange,
                    onCooldownChange = onCooldownChange,
                    onContactFilterModeChange = onContactFilterModeChange,
                    onOpenAddContact = { showAddContactDialog = true },
                    onDeleteContact = { rule -> onDeleteContactRule(rule, activeListType) }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = spacing.small)
        )
    }

    if (showAppPickerDialog) {
        val existingPackages = uiState.appRules.asSequence().map { it.packageName }.toSet()
        AddInstalledAppDialog(
            installedApps = installedApps.filterNot { it.packageName in existingPackages },
            onDismiss = { showAppPickerDialog = false },
            onSelectApp = { app ->
                onAddCustomApp(app)
                showAppPickerDialog = false
            }
        )
    }

    if (showAddContactDialog) {
        AddContactRuleDialog(
            listType = activeListType,
            onDismiss = { showAddContactDialog = false },
            onAdd = { key, label ->
                onAddContactRule(key, label, activeListType)
                showAddContactDialog = false
            }
        )
    }
}

@Composable
private fun RulesOverviewBanner(
    enabledApps: Int,
    totalApps: Int,
    smsEnabled: Boolean,
    suggestionsEnabled: Boolean,
    cooldownSeconds: Int,
    onSelectTab: (RulesTab) -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val supportsExtraChannels = DistributionSupport.supportsDirectSms ||
        DistributionSupport.supportsAccessibilityOverlay
    val activeChannels = listOfNotNull(
        if (DistributionSupport.supportsAccessibilityOverlay && suggestionsEnabled) "Chips" else null,
        if (DistributionSupport.supportsDirectSms && smsEnabled) "SMS" else null
    ).joinToString(" + ").ifBlank { "Notifications" }

    Surface(
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverviewMetricPill(
                label = "Apps",
                value = "$enabledApps / $totalApps on",
                highlighted = enabledApps > 0,
                onClick = { onSelectTab(RulesTab.APPS) },
                modifier = Modifier.weight(1f)
            )
            OverviewMetricPill(
                label = if (supportsExtraChannels) "Channels" else "Mode",
                value = activeChannels,
                highlighted = !supportsExtraChannels || smsEnabled || suggestionsEnabled,
                onClick = { onSelectTab(if (supportsExtraChannels) RulesTab.CHANNELS else RulesTab.APPS) },
                modifier = Modifier.weight(1f)
            )
            OverviewMetricPill(
                label = "Cooldown",
                value = "${cooldownSeconds}s",
                highlighted = true,
                onClick = { onSelectTab(RulesTab.SAFETY) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun OverviewMetricPill(
    label: String,
    value: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppsTabContent(
    appRules: List<AppRuleEntity>,
    enabledCount: Int,
    onToggleApp: (String, Boolean) -> Unit,
    onRemoveCustomApp: (AppRuleEntity) -> Unit,
    onOpenAddAppPicker: () -> Unit
) {
    val spacing = DigiMeTheme.spacing

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.xSmall,
            bottom = spacing.large
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.small)
    ) {
        item(key = "apps_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monitored Apps",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$enabledCount of ${appRules.size} enabled for replies & suggestions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = onOpenAddAppPicker,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add App")
                }
            }
        }

        items(appRules, key = { it.packageName }) { rule ->
            AppRuleCard(
                rule = rule,
                onToggle = { enabled -> onToggleApp(rule.packageName, enabled) },
                onRemoveCustomApp = { onRemoveCustomApp(rule) }
            )
        }
    }
}

@Composable
private fun AppRuleCard(
    rule: AppRuleEntity,
    onToggle: (Boolean) -> Unit,
    onRemoveCustomApp: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val avatarColor by animateColorAsState(
        targetValue = if (rule.isEnabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "appAvatarColor"
    )
    val initial = rule.appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"

    Card(
        onClick = { onToggle(!rule.isEnabled) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (rule.isEnabled) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = avatarColor,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (rule.isEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = rule.appName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = when {
                    !rule.isDefault -> "${rule.packageName} • Custom"
                    rule.isEnabled -> "Auto-reply & chips active"
                    else -> "Paused"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (rule.isEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!rule.isDefault) {
                IconButton(
                    onClick = onRemoveCustomApp,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove app",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Switch(
                checked = rule.isEnabled,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
private fun ChannelsTabContent(
    uiState: RulesUiState,
    onInChatSuggestionsChange: (Boolean) -> Unit,
    onAutoSuggestOnOpenChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestSmsPermissions: () -> Unit,
    onSmsAutoReplyChange: (Boolean) -> Unit,
    onOtpSpamFilterChange: (Boolean) -> Unit,
    onDailySmsCapChange: (Int) -> Unit
) {
    val spacing = DigiMeTheme.spacing

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.xSmall,
            bottom = spacing.large
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.medium)
    ) {
        if (DistributionSupport.supportsAccessibilityOverlay) {
            item(key = "in_chat_suggestions_card") {
                InChatSuggestionsCard(
                    enabled = uiState.settings.inChatSuggestionsEnabled,
                    autoSuggestOnOpen = uiState.settings.autoSuggestOnOpen,
                    accessibilityEnabled = uiState.permissions.accessibilityEnabled,
                    overlayGranted = uiState.permissions.overlayGranted,
                    onEnabledChange = onInChatSuggestionsChange,
                    onAutoSuggestChange = onAutoSuggestOnOpenChange,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenOverlaySettings = onOpenOverlaySettings
                )
            }
        }

        if (DistributionSupport.supportsDirectSms) {
            item(key = "offline_sms_card") {
                OfflineSmsCard(
                    smsEnabled = uiState.settings.smsAutoReplyEnabled,
                    otpSpamFilterEnabled = uiState.settings.smsOtpSpamFilterEnabled,
                    dailyCap = uiState.settings.dailySmsCap,
                    sentToday = uiState.settings.smsSentTodayCount,
                    permissionsGranted = uiState.permissions.smsPermissionsGranted,
                    onRequestPermissions = onRequestSmsPermissions,
                    onSmsEnabledChange = onSmsAutoReplyChange,
                    onOtpSpamFilterChange = onOtpSpamFilterChange,
                    onDailyCapChange = onDailySmsCapChange
                )
            }
        }
    }
}

@Composable
private fun InChatSuggestionsCard(
    enabled: Boolean,
    autoSuggestOnOpen: Boolean,
    accessibilityEnabled: Boolean,
    overlayGranted: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onAutoSuggestChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    val spacing = DigiMeTheme.spacing

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (enabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Keyboard Suggestions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Floating bar above your keyboard with 3 quick AI reply chips",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange
                )
            }

            if (!accessibilityEnabled || !overlayGranted) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "2 permissions needed for floating suggestions (passwords & banking apps are always excluded):",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!accessibilityEnabled) {
                                FilledTonalButton(
                                    onClick = onOpenAccessibilitySettings,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Accessibility",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!overlayGranted) {
                                FilledTonalButton(
                                    onClick = onOpenOverlaySettings,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Display Over Apps",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Accessibility & Display Over Apps ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Auto-suggest on open",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Draft 3 chips automatically when tapping a chat input",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoSuggestOnOpen,
                    onCheckedChange = onAutoSuggestChange
                )
            }
        }
    }
}

@Composable
private fun OfflineSmsCard(
    smsEnabled: Boolean,
    otpSpamFilterEnabled: Boolean,
    dailyCap: Int,
    sentToday: Int,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    onSmsEnabledChange: (Boolean) -> Unit,
    onOtpSpamFilterChange: (Boolean) -> Unit,
    onDailyCapChange: (Int) -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val quotaProgress = (sentToday.toFloat() / dailyCap.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (smsEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Sms,
                            contentDescription = null,
                            tint = if (smsEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline SMS Replies",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "100% offline • Dual-SIM compatible",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = smsEnabled,
                    onCheckedChange = onSmsEnabledChange
                )
            }

            if (!permissionsGranted) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Grant SMS permissions to read & reply to texts offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(onClick = onRequestPermissions) {
                            Text("Grant")
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Skip OTPs, banks & shortcodes",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Ignores sender IDs like AD-HDFCBK, <7-digit shortcodes, and transactional alerts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = otpSpamFilterEnabled,
                    onCheckedChange = onOtpSpamFilterChange
                )
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily SMS Safety Cap",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "$sentToday / $dailyCap today",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { quotaProgress },
                    modifier = Modifier.fillMaxWidth()
                )
                Slider(
                    value = dailyCap.toFloat(),
                    onValueChange = { onDailyCapChange(((it / 5f).toInt() * 5).coerceIn(5, 100)) },
                    valueRange = 5f..100f,
                    steps = 18
                )
            }
        }
    }
}

@Composable
private fun SafetyTabContent(
    uiState: RulesUiState,
    activeListType: ContactListType,
    filteredContacts: List<ContactRuleEntity>,
    onIgnoreGroupChatsChange: (Boolean) -> Unit,
    onScreenLockedOnlyChange: (Boolean) -> Unit,
    onCooldownChange: (Int) -> Unit,
    onContactFilterModeChange: (ContactFilterMode) -> Unit,
    onOpenAddContact: () -> Unit,
    onDeleteContact: (ContactRuleEntity) -> Unit
) {
    val spacing = DigiMeTheme.spacing

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.xSmall,
            bottom = spacing.large
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.medium)
    ) {
        item(key = "safety_guards") {
            SafetyGuardsCard(
                ignoreGroupChats = uiState.settings.ignoreGroupChats,
                replyOnlyWhenScreenLockedOrOff = uiState.settings.replyOnlyWhenScreenLockedOrOff,
                cooldownSeconds = uiState.settings.cooldownSeconds,
                onIgnoreGroupChatsChange = onIgnoreGroupChatsChange,
                onScreenLockedOnlyChange = onScreenLockedOnlyChange,
                onCooldownChange = onCooldownChange
            )
        }

        item(key = "contact_filter_header") {
            ContactFilterHeaderCard(
                mode = uiState.settings.contactFilterMode,
                activeListType = activeListType,
                contactCount = filteredContacts.size,
                onModeChange = onContactFilterModeChange,
                onAddContactClick = onOpenAddContact
            )
        }

        if (filteredContacts.isEmpty()) {
            item(key = "contact_filter_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(spacing.cardCornerRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (activeListType == ContactListType.BLACKLIST) {
                                "No blocked contacts yet. DigiMe will reply to everyone on your enabled apps."
                            } else {
                                "Whitelist is empty. Add trusted contacts so DigiMe only replies to them."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredContacts, key = { it.id }) { rule ->
                ContactFilterItemCard(
                    rule = rule,
                    listType = activeListType,
                    onDelete = { onDeleteContact(rule) }
                )
            }
        }
    }
}

@Composable
private fun SafetyGuardsCard(
    ignoreGroupChats: Boolean,
    replyOnlyWhenScreenLockedOrOff: Boolean,
    cooldownSeconds: Int,
    onIgnoreGroupChatsChange: (Boolean) -> Unit,
    onScreenLockedOnlyChange: (Boolean) -> Unit,
    onCooldownChange: (Int) -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val cooldownPresets = listOf(10, 15, 30, 60)

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Privacy & Anti-Loop Guards",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ignore group chats",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Never auto-reply inside multi-person groups",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = ignoreGroupChats,
                    onCheckedChange = onIgnoreGroupChatsChange
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Only when locked or screen off",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Stay quiet while you're actively using your phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = replyOnlyWhenScreenLockedOrOff,
                    onCheckedChange = onScreenLockedOnlyChange
                )
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Per-sender cooldown",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${cooldownSeconds}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = "Minimum wait before replying to the same person again",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    cooldownPresets.forEach { preset ->
                        FilterChip(
                            selected = cooldownSeconds == preset,
                            onClick = { onCooldownChange(preset) },
                            label = { Text("${preset}s") }
                        )
                    }
                }

                Slider(
                    value = cooldownSeconds.toFloat(),
                    onValueChange = { onCooldownChange(((it / 5f).toInt() * 5).coerceIn(5, 120)) },
                    valueRange = 5f..120f,
                    steps = 22
                )
            }
        }
    }
}

@Composable
private fun ContactFilterHeaderCard(
    mode: ContactFilterMode,
    activeListType: ContactListType,
    contactCount: Int,
    onModeChange: (ContactFilterMode) -> Unit,
    onAddContactClick: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val modes = ContactFilterMode.entries

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.small)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Who Can Receive Replies",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (contactCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = contactCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                FilledTonalButton(
                    onClick = onAddContactClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = mode == item,
                        onClick = { onModeChange(item) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = modes.size
                        )
                    ) {
                        Text(
                            text = if (item == ContactFilterMode.ALL_EXCEPT_BLACKLIST) {
                                "Blacklist (Block)"
                            } else {
                                "Whitelist (Allow)"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = if (activeListType == ContactListType.BLACKLIST) {
                    "Auto-reply to everyone except contacts listed below."
                } else {
                    "Auto-reply ONLY to contacts listed below."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactFilterItemCard(
    rule: ContactRuleEntity,
    listType: ContactListType,
    onDelete: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val initial = rule.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val badgeBg = if (listType == ContactListType.WHITELIST) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = if (listType == ContactListType.WHITELIST) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = badgeBg,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = rule.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = CircleShape,
                        color = badgeBg
                    ) {
                        Text(
                            text = if (listType == ContactListType.WHITELIST) "Allowed" else "Blocked",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!rule.contactKey.equals(rule.displayName, ignoreCase = true)) {
                    Text(
                        text = rule.contactKey,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove contact",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AddInstalledAppDialog(
    installedApps: List<InstalledAppOption>,
    onDismiss: () -> Unit,
    onSelectApp: (InstalledAppOption) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(installedApps, searchQuery) {
        if (searchQuery.isBlank()) {
            installedApps
        } else {
            val q = searchQuery.trim().lowercase()
            installedApps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Installed App") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search apps") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching launchable apps found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(items = filtered, key = { it.packageName }) { app ->
                            ListItem(
                                modifier = Modifier.clickable { onSelectApp(app) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = {
                                    Text(
                                        text = app.appName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = app.packageName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun AddContactRuleDialog(
    listType: ContactListType,
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    var contactKey by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (listType == ContactListType.BLACKLIST) {
                    "Block Contact"
                } else {
                    "Allow Contact"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = contactKey,
                    onValueChange = { contactKey = it },
                    label = { Text("Contact Name or Phone") },
                    placeholder = { Text("e.g., Boss or +919876543210") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(contactKey, displayName) },
                enabled = contactKey.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun openAccessibilitySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun openOverlaySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:${context.packageName}".toUri()
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Preview(showBackground = true, name = "Rules Light")
@Composable
private fun RulesLightPreview() {
    DigiMeTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface {
            RulesContent(
                uiState = RulesUiState(
                    settings = AppSettings(
                        inChatSuggestionsEnabled = true,
                        smsAutoReplyEnabled = true,
                        cooldownSeconds = 15
                    ),
                    appRules = AppRuleEntity.DEFAULT_APPS,
                    permissions = RulesPermissionState(
                        smsPermissionsGranted = true,
                        accessibilityEnabled = true,
                        overlayGranted = true
                    )
                ),
                installedApps = emptyList(),
                snackbarHostState = remember { SnackbarHostState() },
                onToggleApp = { _, _ -> },
                onAddCustomApp = {},
                onRemoveCustomApp = {},
                onLoadInstalledApps = {},
                onInChatSuggestionsChange = {},
                onAutoSuggestOnOpenChange = {},
                onOpenAccessibilitySettings = {},
                onOpenOverlaySettings = {},
                onRequestSmsPermissions = {},
                onSmsAutoReplyChange = {},
                onOtpSpamFilterChange = {},
                onDailySmsCapChange = {},
                onIgnoreGroupChatsChange = {},
                onScreenLockedOnlyChange = {},
                onCooldownChange = {},
                onContactFilterModeChange = {},
                onAddContactRule = { _, _, _ -> },
                onDeleteContactRule = { _, _ -> }
            )
        }
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Rules Dark")
@Composable
private fun RulesDarkPreview() {
    DigiMeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface {
            RulesContent(
                uiState = RulesUiState(
                    settings = AppSettings(
                        inChatSuggestionsEnabled = false,
                        smsAutoReplyEnabled = false,
                        cooldownSeconds = 30
                    ),
                    appRules = AppRuleEntity.DEFAULT_APPS
                ),
                installedApps = emptyList(),
                snackbarHostState = remember { SnackbarHostState() },
                onToggleApp = { _, _ -> },
                onAddCustomApp = {},
                onRemoveCustomApp = {},
                onLoadInstalledApps = {},
                onInChatSuggestionsChange = {},
                onAutoSuggestOnOpenChange = {},
                onOpenAccessibilitySettings = {},
                onOpenOverlaySettings = {},
                onRequestSmsPermissions = {},
                onSmsAutoReplyChange = {},
                onOtpSpamFilterChange = {},
                onDailySmsCapChange = {},
                onIgnoreGroupChatsChange = {},
                onScreenLockedOnlyChange = {},
                onCooldownChange = {},
                onContactFilterModeChange = {},
                onAddContactRule = { _, _, _ -> },
                onDeleteContactRule = { _, _ -> }
            )
        }
    }
}
