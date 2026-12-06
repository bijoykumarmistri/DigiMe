package com.bijoy.digime.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.launch
import java.util.Locale

private data class PermissionEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val granted: Boolean,
    val onClick: () -> Unit,
)

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToModelSandbox: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showNotificationDisclosure by remember { mutableStateOf(false) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionHealth(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionHealth(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionHealth(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.refreshPermissionHealth(context)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showNotificationDisclosure) {
        com.bijoy.digime.ui.components.NotificationAccessDisclosureDialog(
            onConfirm = {
                showNotificationDisclosure = false
                openNotificationListenerSettings(context)
            },
            onDismiss = { showNotificationDisclosure = false }
        )
    }

    SettingsContent(
        uiState = uiState,
        onOpenNotificationSettings = { showNotificationDisclosure = true },
        onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
        onOpenOverlaySettings = { openOverlaySettings(context) },
        onFixSmsPermissions = { granted ->
            if (granted) {
                openAppDetailsSettings(context)
            } else if (com.bijoy.digime.platform.DistributionSupport.smsPermissions.isNotEmpty()) {
                smsPermissionLauncher.launch(com.bijoy.digime.platform.DistributionSupport.smsPermissions)
            }
        },
        onFixPostNotifications = { granted ->
            if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        },
        onOpenBatteryOptimizationSettings = {
            com.bijoy.digime.platform.DistributionSupport.openBatteryOptimizationSettings(context)
        },
        onNavigateToModelSandbox = onNavigateToModelSandbox,
        onUseGpuChange = viewModel::setUseGpuBackend,
        onIdleTimeoutChange = viewModel::setIdleTimeoutMinutes,
        onTemperatureChange = viewModel::setTemperature,
        onMaxTokensChange = viewModel::setMaxTokens,
        onDiscloseAiReplyChange = viewModel::setDiscloseAiReply,
        onThemeModeChange = viewModel::setThemeMode,
        onDynamicColorChange = viewModel::setDynamicColorEnabled,
        onNavigateToLogs = onNavigateToLogs,
        onNavigateToAbout = onNavigateToAbout,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    uiState: SettingsUiState,
    onOpenNotificationSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onFixSmsPermissions: (Boolean) -> Unit,
    onFixPostNotifications: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onNavigateToModelSandbox: () -> Unit,
    onUseGpuChange: (Boolean) -> Unit,
    onIdleTimeoutChange: (Int) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onDiscloseAiReplyChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onNavigateToLogs: () -> Unit,
    onNavigateToAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DigiMeTheme.spacing
    val settings = uiState.settings
    val health = uiState.permissionHealth
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showAllPermissions by rememberSaveable { mutableStateOf(false) }

    val permissions = remember(health) {
        buildList {
            add(
                PermissionEntry(
                    key = "notif_access",
                    title = "Notification Access",
                    subtitle = "Read incoming messages for auto-replies",
                    icon = Icons.Rounded.NotificationsActive,
                    granted = health.notificationAccess,
                    onClick = onOpenNotificationSettings
                )
            )
            add(
                PermissionEntry(
                    key = "post_notif",
                    title = "Post Notifications",
                    subtitle = "Show subtle status while generating replies",
                    icon = Icons.Rounded.NotificationsNone,
                    granted = health.postNotifications,
                    onClick = { onFixPostNotifications(health.postNotifications) }
                )
            )
            if (com.bijoy.digime.platform.DistributionSupport.supportsAccessibilityOverlay) {
                add(
                    PermissionEntry(
                        key = "accessibility",
                        title = "Accessibility Service",
                        subtitle = "Power in-chat keyboard reply suggestions",
                        icon = Icons.Rounded.AccessibilityNew,
                        granted = health.accessibilityService,
                        onClick = onOpenAccessibilitySettings
                    )
                )
                add(
                    PermissionEntry(
                        key = "overlay",
                        title = "Display Over Apps",
                        subtitle = "Show floating reply bar above your keyboard",
                        icon = Icons.Rounded.Layers,
                        granted = health.overlayPermission,
                        onClick = onOpenOverlaySettings
                    )
                )
            }
            if (com.bijoy.digime.platform.DistributionSupport.supportsDirectSms) {
                add(
                    PermissionEntry(
                        key = "sms",
                        title = "SMS Permissions",
                        subtitle = "Receive & send 100% offline SMS replies",
                        icon = Icons.Rounded.Sms,
                        granted = health.smsPermissions,
                        onClick = { onFixSmsPermissions(health.smsPermissions) }
                    )
                )
            }
            if (com.bijoy.digime.platform.DistributionSupport.supportsBatteryExemption) {
                add(
                    PermissionEntry(
                        key = "battery",
                        title = "Unrestricted Battery",
                        subtitle = "Keep background listeners reliable when screen is off",
                        icon = Icons.Rounded.BatteryChargingFull,
                        granted = health.ignoreBatteryOptimizations,
                        onClick = onOpenBatteryOptimizationSettings
                    )
                )
            }
        }
    }

    val grantedCount = remember(permissions) { permissions.count { it.granted } }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Permissions, AI engine, appearance & logs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.xSmall,
                bottom = spacing.large
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            item(key = "overview_strip") {
                SettingsOverviewBanner(
                    grantedPermissions = grantedCount,
                    totalPermissions = permissions.size,
                    settings = settings,
                    onPermissionsClick = {
                        coroutineScope.launch { listState.animateScrollToItem(1) }
                    },
                    onEngineClick = {
                        coroutineScope.launch { listState.animateScrollToItem(2) }
                    },
                    onThemeClick = {
                        coroutineScope.launch { listState.animateScrollToItem(3) }
                    }
                )
            }

            item(key = "permission_health_center") {
                PermissionHealthCard(
                    permissions = permissions,
                    grantedCount = grantedCount,
                    expanded = showAllPermissions,
                    onToggleExpanded = { showAllPermissions = !showAllPermissions }
                )
            }

            item(key = "ai_engine_settings") {
                AiEngineSettingsCard(
                    settings = settings,
                    onNavigateToModelSandbox = onNavigateToModelSandbox,
                    onUseGpuChange = onUseGpuChange,
                    onIdleTimeoutChange = onIdleTimeoutChange,
                    onTemperatureChange = onTemperatureChange,
                    onMaxTokensChange = onMaxTokensChange,
                    onDiscloseAiReplyChange = onDiscloseAiReplyChange
                )
            }

            item(key = "appearance") {
                AppearanceCard(
                    themeMode = settings.themeMode,
                    dynamicColorEnabled = settings.dynamicColorEnabled,
                    onThemeModeChange = onThemeModeChange,
                    onDynamicColorChange = onDynamicColorChange
                )
            }

            item(key = "diagnostics_and_about") {
                DiagnosticsAndAboutCard(
                    onNavigateToLogs = onNavigateToLogs,
                    onNavigateToAbout = onNavigateToAbout
                )
            }
        }
    }
}

@Composable
private fun SettingsOverviewBanner(
    grantedPermissions: Int,
    totalPermissions: Int,
    settings: AppSettings,
    onPermissionsClick: () -> Unit,
    onEngineClick: () -> Unit,
    onThemeClick: () -> Unit,
) {
    val spacing = DigiMeTheme.spacing
    val allPermissionsReady = grantedPermissions == totalPermissions
    val backendLabel = buildString {
        append(if (settings.useGpuBackend) "GPU" else "CPU")
        append(" • ")
        append("${settings.idleTimeoutMinutes}m")
    }
    val themeLabel = when (settings.themeMode) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
    }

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
            SettingsMetricPill(
                label = "Permissions",
                value = if (allPermissionsReady) {
                    "$grantedPermissions / $totalPermissions OK"
                } else {
                    "$grantedPermissions / $totalPermissions ready"
                },
                highlighted = allPermissionsReady,
                isAlert = !allPermissionsReady,
                onClick = onPermissionsClick,
                modifier = Modifier.weight(1f)
            )
            SettingsMetricPill(
                label = "AI Engine",
                value = backendLabel,
                highlighted = settings.activeModelName.isNotBlank(),
                isAlert = false,
                onClick = onEngineClick,
                modifier = Modifier.weight(1f)
            )
            SettingsMetricPill(
                label = "Theme",
                value = themeLabel,
                highlighted = true,
                isAlert = false,
                onClick = onThemeClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SettingsMetricPill(
    label: String,
    value: String,
    highlighted: Boolean,
    isAlert: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = when {
            isAlert -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            highlighted -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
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
                color = when {
                    isAlert -> MaterialTheme.colorScheme.error
                    highlighted -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionHealthCard(
    permissions: List<PermissionEntry>,
    grantedCount: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val spacing = DigiMeTheme.spacing
    val totalCount = permissions.size
    val allReady = grantedCount == totalCount
    val missingPermissions = remember(permissions) { permissions.filterNot { it.granted } }
    val grantedPermissions = remember(permissions) { permissions.filter { it.granted } }

    val badgeContainer by animateColorAsState(
        targetValue = if (allReady) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        label = "permBadgeContainer"
    )
    val badgeContent by animateColorAsState(
        targetValue = if (allReady) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onErrorContainer
        },
        label = "permBadgeContent"
    )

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
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.HealthAndSafety,
                            contentDescription = null,
                            tint = badgeContent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Permission Health",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (allReady) {
                            "All $totalCount permissions are active"
                        } else {
                            "${missingPermissions.size} permission(s) need attention"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (allReady) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = badgeContainer
                ) {
                    Text(
                        text = "$grantedCount/$totalCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse permissions" else "Expand permissions"
                    )
                }
            }

            LinearProgressIndicator(
                progress = { grantedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                strokeCap = StrokeCap.Round,
                color = if (allReady) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            // Always show missing permissions immediately so the user can fix them in 1 tap.
            if (missingPermissions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    missingPermissions.forEach { entry ->
                        PermissionHealthRow(entry = entry)
                    }
                }
            }

            // Granted permissions appear when expanded (or user taps "Show granted").
            AnimatedVisibility(visible = expanded && grantedPermissions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (missingPermissions.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    }
                    grantedPermissions.forEach { entry ->
                        PermissionHealthRow(entry = entry)
                    }
                }
            }

            if (grantedPermissions.isNotEmpty()) {
                TextButton(
                    onClick = onToggleExpanded,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = if (expanded) {
                            "Hide granted permissions"
                        } else if (allReady) {
                            "Review all $totalCount permissions"
                        } else {
                            "Show ${grantedPermissions.size} granted"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionHealthRow(
    entry: PermissionEntry,
) {
    Surface(
        onClick = entry.onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (entry.granted) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (entry.granted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = if (entry.granted) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = CircleShape,
                color = if (entry.granted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.error
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (entry.granted) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.ErrorOutline
                        },
                        contentDescription = null,
                        tint = if (entry.granted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onError
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (entry.granted) "OK" else "Fix",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (entry.granted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onError
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AiEngineSettingsCard(
    settings: AppSettings,
    onNavigateToModelSandbox: () -> Unit,
    onUseGpuChange: (Boolean) -> Unit,
    onIdleTimeoutChange: (Int) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onDiscloseAiReplyChange: (Boolean) -> Unit,
) {
    val spacing = DigiMeTheme.spacing
    val timeoutOptions = listOf(1, 3, 5, 10, 15)
    val creativityLabel = when {
        settings.temperature <= 0.25f -> "Focused"
        settings.temperature <= 0.70f -> "Balanced"
        else -> "Creative"
    }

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
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "AI Engine",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "On-device model, memory & reply behavior",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                onClick = onNavigateToModelSandbox,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Active Model & AI Sandbox",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = settings.activeModelName.ifBlank {
                                "Tap to import or download a .litertlm model"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.activeModelName.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GPU Acceleration (OpenCL)",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Automatically falls back to CPU if GPU init fails",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.useGpuBackend,
                    onCheckedChange = onUseGpuChange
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
                        text = "Idle Auto-Unload",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${settings.idleTimeoutMinutes} min",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Frees device RAM after inactivity so your phone stays snappy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    timeoutOptions.forEach { minutes ->
                        val selected = settings.idleTimeoutMinutes == minutes
                        FilterChip(
                            selected = selected,
                            onClick = { onIdleTimeoutChange(minutes) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            label = { Text("${minutes}m") }
                        )
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reply Creativity",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${String.format(Locale.US, "%.2f", settings.temperature)} • $creativityLabel",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Lower values stay predictable; higher values sound more varied",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = settings.temperature,
                    onValueChange = onTemperatureChange,
                    valueRange = 0.0f..1.2f,
                    steps = 11
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Max Reply Length",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${settings.maxTokens} tokens",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Limits how long each AI-generated reply can be",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = settings.maxTokens.toFloat(),
                    onValueChange = { onMaxTokensChange(((it / 32f).toInt() * 32).coerceIn(32, 512)) },
                    valueRange = 32f..512f,
                    steps = 14
                )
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
                        text = "Disclose AI in replies",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Keep off to reply naturally as you without AI disclaimers",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.discloseAiReply,
                    onCheckedChange = onDiscloseAiReplyChange
                )
            }
        }
    }
}

@Composable
private fun AppearanceCard(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    val spacing = DigiMeTheme.spacing
    val themeOptions = ThemeMode.entries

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
            verticalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Theme mode & Material You colors",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                themeOptions.forEachIndexed { index, mode ->
                    val icon = when (mode) {
                        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                    }
                    val label = when (mode) {
                        ThemeMode.SYSTEM -> "System"
                        ThemeMode.LIGHT -> "Light"
                        ThemeMode.DARK -> "Dark"
                    }
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = themeOptions.size
                        ),
                        icon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
                            text = "Dynamic Color (Material You)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Adapt DigiMe's palette to your Android wallpaper",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dynamicColorEnabled,
                        onCheckedChange = onDynamicColorChange
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsAndAboutCard(
    onNavigateToLogs: () -> Unit,
    onNavigateToAbout: () -> Unit,
) {
    val spacing = DigiMeTheme.spacing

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
            Text(
                text = "Diagnostics & Info",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 2.dp)
            )

            NavigationActionRow(
                icon = Icons.Rounded.BugReport,
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                title = "Debug Logs & Logcat",
                subtitle = "Live logs, crash traces & share .txt report",
                onClick = onNavigateToLogs
            )

            if (com.bijoy.digime.platform.DistributionSupport.supportsSelfUpdater) {
                NavigationActionRow(
                    icon = Icons.Rounded.SystemUpdate,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "Check for Updates",
                    subtitle = "Check GitHub for latest release & APK downloads",
                    onClick = onNavigateToAbout
                )
            }

            NavigationActionRow(
                icon = Icons.Rounded.Info,
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                title = "About DigiMe",
                subtitle = if (com.bijoy.digime.platform.DistributionSupport.supportsUpiDonation) {
                    "Developer info, version & support via UPI"
                } else {
                    "Developer info, privacy & app version"
                },
                onClick = onNavigateToAbout
            )
        }
    }
}

@Composable
private fun NavigationActionRow(
    icon: ImageVector,
    iconContainerColor: Color,
    iconContentColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconContainerColor,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconContentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun openNotificationListenerSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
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

private fun openAppDetailsSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri()
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun openAppNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Preview(showBackground = true, name = "Settings Light")
@Composable
private fun SettingsLightPreview() {
    DigiMeTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface {
            SettingsContent(
                uiState = SettingsUiState(
                    settings = AppSettings(
                        activeModelName = "gemma-4-E4B-it.litertlm",
                        useGpuBackend = true,
                        idleTimeoutMinutes = 3,
                        temperature = 0.6f,
                        maxTokens = 128
                    ),
                    permissionHealth = PermissionHealthState(
                        notificationAccess = true,
                        accessibilityService = false,
                        overlayPermission = true,
                        smsPermissions = true,
                        postNotifications = true,
                        ignoreBatteryOptimizations = true
                    )
                ),
                onOpenNotificationSettings = {},
                onOpenAccessibilitySettings = {},
                onOpenOverlaySettings = {},
                onFixSmsPermissions = {},
                onFixPostNotifications = {},
                onOpenBatteryOptimizationSettings = {},
                onNavigateToModelSandbox = {},
                onUseGpuChange = {},
                onIdleTimeoutChange = {},
                onTemperatureChange = {},
                onMaxTokensChange = {},
                onDiscloseAiReplyChange = {},
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onNavigateToLogs = {},
                onNavigateToAbout = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Settings Dark")
@Composable
private fun SettingsDarkPreview() {
    DigiMeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface {
            SettingsContent(
                uiState = SettingsUiState(
                    settings = AppSettings(
                        activeModelName = "gemma-4-E2B-it.litertlm",
                        useGpuBackend = false,
                        idleTimeoutMinutes = 5,
                        temperature = 0.85f,
                        maxTokens = 160,
                        themeMode = ThemeMode.DARK
                    ),
                    permissionHealth = PermissionHealthState(
                        notificationAccess = true,
                        accessibilityService = true,
                        overlayPermission = true,
                        smsPermissions = true,
                        postNotifications = true,
                        ignoreBatteryOptimizations = true
                    )
                ),
                onOpenNotificationSettings = {},
                onOpenAccessibilitySettings = {},
                onOpenOverlaySettings = {},
                onFixSmsPermissions = {},
                onFixPostNotifications = {},
                onOpenBatteryOptimizationSettings = {},
                onNavigateToModelSandbox = {},
                onUseGpuChange = {},
                onIdleTimeoutChange = {},
                onTemperatureChange = {},
                onMaxTokensChange = {},
                onDiscloseAiReplyChange = {},
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onNavigateToLogs = {},
                onNavigateToAbout = {}
            )
        }
    }
}
