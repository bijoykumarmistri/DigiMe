package com.bijoy.digime.ui.screens.dashboard

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bijoy.digime.data.local.entity.ReplyLogEntity
import com.bijoy.digime.domain.model.ModelStatus
import com.bijoy.digime.domain.model.PermissionReadiness
import com.bijoy.digime.domain.model.ReplyStatus
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.platform.DistributionSupport
import com.bijoy.digime.ui.components.DigiMeLogo
import com.bijoy.digime.ui.components.NotificationAccessDisclosureDialog
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onOpenModelSandbox: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showNotificationDisclosure by remember { mutableStateOf(false) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions(context)
    }

    val postNotificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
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

    if (showNotificationDisclosure) {
        NotificationAccessDisclosureDialog(
            onConfirm = {
                showNotificationDisclosure = false
                openNotificationListenerSettings(context)
            },
            onDismiss = { showNotificationDisclosure = false }
        )
    }

    DashboardContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onToggleMaster = viewModel::setMasterEnabled,
        onOpenModelSandbox = onOpenModelSandbox,
        onOpenNotificationAccess = { showNotificationDisclosure = true },
        onRequestPostNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onRequestSmsPermissions = {
            if (DistributionSupport.smsPermissions.isNotEmpty()) {
                smsPermissionLauncher.launch(DistributionSupport.smsPermissions)
            }
        },
        onOpenOverlaySettings = { openOverlaySettings(context) },
        onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
        onDeleteReply = { log ->
            viewModel.deleteReplyLog(log.id)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Removed reply to ${log.senderName}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.restoreReplyLog(log)
                }
            }
        },
        onClearAllReplies = {
            viewModel.clearAllReplyLogs()
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = "Cleared recent auto-replies",
                    duration = SnackbarDuration.Short
                )
            }
        },
        onCopyReply = { replyText ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("DigiMe Auto-Reply", replyText))
            Toast.makeText(context, "Reply copied", Toast.LENGTH_SHORT).show()
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardContent(
    uiState: DashboardUiState,
    snackbarHostState: SnackbarHostState,
    onToggleMaster: (Boolean) -> Unit,
    onOpenModelSandbox: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestSmsPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDeleteReply: (ReplyLogEntity) -> Unit,
    onClearAllReplies: () -> Unit,
    onCopyReply: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = DigiMeTheme.spacing
    var showClearAllDialog by remember { mutableStateOf(false) }
    var permissionsExpanded by rememberSaveable(uiState.permissions.isCoreReady) {
        mutableStateOf(!uiState.permissions.isCoreReady)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.medium)
                    ) {
                        DigiMeLogo(size = 38.dp)
                        Column {
                            Text(
                                text = "DigiMe",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Private on-device assistant",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    StatusChipPill(isActive = uiState.masterEnabled)
                    Spacer(modifier = Modifier.width(spacing.screenHorizontal))
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = spacing.screenHorizontal,
                    vertical = spacing.small
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.medium)
            ) {
                item(key = "hero_control") {
                    AssistantHeroCard(
                        enabled = uiState.masterEnabled,
                        hasConfiguredModel = uiState.activeModelName.isNotBlank() ||
                            uiState.modelStatus !is ModelStatus.NotConfigured,
                        isCoreReady = uiState.permissions.isCoreReady,
                        onToggle = onToggleMaster
                    )
                }

                item(key = "bento_status_row") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(spacing.medium)
                        ) {
                            AiEngineBentoCard(
                                status = uiState.modelStatus,
                                configuredModelName = uiState.activeModelName,
                                useNpuBackend = uiState.useNpuBackend,
                                useGpuBackend = uiState.useGpuBackend,
                                onClick = onOpenModelSandbox,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            PermissionsBentoCard(
                                readiness = uiState.permissions,
                                expanded = permissionsExpanded,
                                onClick = { permissionsExpanded = !permissionsExpanded },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }

                        AnimatedVisibility(
                            visible = permissionsExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(spacing.medium))
                                PermissionChecklistCard(
                                    readiness = uiState.permissions,
                                    onOpenNotificationAccess = onOpenNotificationAccess,
                                    onRequestPostNotifications = onRequestPostNotifications,
                                    onRequestSmsPermissions = onRequestSmsPermissions,
                                    onOpenOverlaySettings = onOpenOverlaySettings,
                                    onOpenAccessibilitySettings = onOpenAccessibilitySettings
                                )
                            }
                        }
                    }
                }

                item(key = "recent_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = spacing.xSmall),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.small)
                        ) {
                            Text(
                                text = "Recent Auto-Replies",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (uiState.recentReplies.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = uiState.recentReplies.size.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (uiState.recentReplies.isNotEmpty()) {
                            TextButton(
                                onClick = { showClearAllDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Clear all",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                if (uiState.recentReplies.isEmpty()) {
                    item(key = "empty_replies") {
                        EmptyRepliesCard(onOpenModelSandbox = onOpenModelSandbox)
                    }
                } else {
                    items(
                        items = uiState.recentReplies,
                        key = { it.id }
                    ) { log ->
                        ReplyLogItemCard(
                            log = log,
                            onDelete = { onDeleteReply(log) },
                            onCopyReply = { onCopyReply(log.generatedReply) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(spacing.screenHorizontal)
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear recent auto-replies?") },
            text = {
                Text(
                    "This removes all ${uiState.recentReplies.size} recent auto-reply logs from your dashboard history."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllReplies()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clear all")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StatusChipPill(isActive: Boolean) {
    val isDark = isSystemInDarkTheme()
    val containerColor = when {
        isActive && isDark -> Color(0xFF143D23)
        isActive -> Color(0xFFD7F5DD)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val dotColor = when {
        isActive && isDark -> Color(0xFF7CE89E)
        isActive -> Color(0xFF157F3D)
        else -> MaterialTheme.colorScheme.outline
    }
    val textColor = when {
        isActive && isDark -> Color(0xFFB7F5CA)
        isActive -> Color(0xFF0E5A2A)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = if (isActive) "Active" else "Paused",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }
    }
}

@Composable
private fun AssistantHeroCard(
    enabled: Boolean,
    hasConfiguredModel: Boolean,
    isCoreReady: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val containerColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "heroContainerColor"
    )
    val contentColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "heroContentColor"
    )
    val badgeColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "heroBadgeColor"
    )

    val subtitle = when {
        enabled && !hasConfiguredModel -> "Active — pick a model below to start replying"
        enabled && !isCoreReady -> "Active — grant notification access to detect chats"
        enabled -> "Monitoring allowed apps & drafting replies offline"
        else -> "Paused — turn on to enable automated replies"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.cardPadding, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            Surface(
                shape = CircleShape,
                color = badgeColor,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (enabled) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (enabled) "Auto-Reply On" else "Auto-Reply Paused",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                thumbContent = if (enabled) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                } else {
                    null
                }
            )
        }
    }
}

@Composable
private fun AiEngineBentoCard(
    status: ModelStatus,
    configuredModelName: String,
    useNpuBackend: Boolean,
    useGpuBackend: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = DigiMeTheme.spacing
    val isDark = isSystemInDarkTheme()
    val preferredBackend = when {
        useNpuBackend -> "NPU"
        useGpuBackend -> "GPU"
        else -> "CPU"
    }

    val modelTitle = when (status) {
        is ModelStatus.Ready -> status.modelName.removeSuffix(".litertlm")
        is ModelStatus.Loading -> status.modelName.removeSuffix(".litertlm")
        is ModelStatus.Generating -> status.modelName.removeSuffix(".litertlm")
        else -> configuredModelName.removeSuffix(".litertlm").ifBlank { "No model set" }
    }

    val greenDot = if (isDark) Color(0xFF7CE89E) else Color(0xFF157F3D)
    val isLoading = status is ModelStatus.Loading
    val isGenerating = status is ModelStatus.Generating
    val (dotColor, statusText) = when (status) {
        is ModelStatus.Ready -> greenDot to "Ready  •  ${status.backend}"
        is ModelStatus.Loading -> MaterialTheme.colorScheme.tertiary to "Loading model..."
        is ModelStatus.Generating -> MaterialTheme.colorScheme.tertiary to "Replying (${status.backend})"
        is ModelStatus.Error -> MaterialTheme.colorScheme.error to "Needs attention"
        is ModelStatus.NotConfigured -> if (configuredModelName.isNotBlank()) {
            MaterialTheme.colorScheme.primary to "Standby  •  $preferredBackend"
        } else {
            MaterialTheme.colorScheme.outline to "Tap to choose model"
        }
    }

    ElevatedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when {
                        isLoading -> Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        isGenerating -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "AI Model",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open Models & Sandbox",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = modelTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status is ModelStatus.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionsBentoCard(
    readiness: PermissionReadiness,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = DigiMeTheme.spacing
    val isDark = isSystemInDarkTheme()
    val allGranted = readiness.grantedCount == readiness.totalCount

    val greenDot = if (isDark) Color(0xFF7CE89E) else Color(0xFF157F3D)
    val amberDot = if (isDark) Color(0xFFFFCF6E) else Color(0xFFB26A00)

    val (dotColor, headline, summary) = when {
        allGranted -> Triple(greenDot, "All ${readiness.totalCount} Ready", "Full access enabled")
        readiness.isCoreReady -> Triple(
            greenDot,
            "${readiness.grantedCount} of ${readiness.totalCount} Ready",
            "Core access active"
        )
        else -> Triple(
            amberDot,
            "${readiness.grantedCount} of ${readiness.totalCount} Ready",
            "Setup needed"
        )
    }

    ElevatedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (readiness.isCoreReady) {
                            Icons.Rounded.VerifiedUser
                        } else {
                            Icons.Rounded.Security
                        },
                        contentDescription = null,
                        tint = if (readiness.isCoreReady) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            amberDot
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Permissions",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Hide checklist" else "Show checklist",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionChecklistCard(
    readiness: PermissionReadiness,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestSmsPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val items = buildList {
        add(
            PermissionItemSpec(
                title = "Notification Access",
                subtitle = "Required to read incoming chats & send replies",
                icon = Icons.Rounded.NotificationsActive,
                granted = readiness.notificationListenerEnabled,
                required = true,
                onAction = onOpenNotificationAccess
            )
        )
        add(
            PermissionItemSpec(
                title = "Post Notifications",
                subtitle = "Shows AI generation status & safety alerts",
                icon = Icons.Rounded.NotificationsNone,
                granted = readiness.postNotificationsGranted,
                required = true,
                onAction = onRequestPostNotifications
            )
        )
        if (readiness.supportsDirectSms) {
            add(
                PermissionItemSpec(
                    title = "SMS Access",
                    subtitle = "Optional — offline SMS auto-replies",
                    icon = Icons.Rounded.Sms,
                    granted = readiness.smsPermissionsGranted,
                    required = false,
                    onAction = onRequestSmsPermissions
                )
            )
        }
        if (readiness.supportsAccessibilityOverlay) {
            add(
                PermissionItemSpec(
                    title = "Display Overlay",
                    subtitle = "Optional — floating reply chips inside chat apps",
                    icon = Icons.Rounded.Layers,
                    granted = readiness.overlayGranted,
                    required = false,
                    onAction = onOpenOverlaySettings
                )
            )
            add(
                PermissionItemSpec(
                    title = "Accessibility Service",
                    subtitle = "Optional — smart context for overlay chips",
                    icon = Icons.Rounded.AccessibilityNew,
                    granted = readiness.accessibilityEnabled,
                    required = false,
                    onAction = onOpenAccessibilitySettings
                )
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                PermissionChecklistRow(item = item)
                if (index < items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = spacing.cardPadding),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
}

private data class PermissionItemSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val granted: Boolean,
    val required: Boolean,
    val onAction: () -> Unit
)

@Composable
private fun PermissionChecklistRow(item: PermissionItemSpec) {
    val isDark = isSystemInDarkTheme()
    val greenTint = if (isDark) Color(0xFF7CE89E) else Color(0xFF157F3D)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !item.granted, onClick = item.onAction)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = if (item.granted) greenTint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (item.granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Granted",
                tint = greenTint,
                modifier = Modifier.size(20.dp)
            )
        } else {
            FilledTonalButton(
                onClick = item.onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(
                    text = if (item.required) "Fix" else "Enable",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun EmptyRepliesCard(onOpenModelSandbox: () -> Unit) {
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
                .padding(horizontal = spacing.large, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.small)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "No auto-replies yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Incoming chats and SMS replies handled by DigiMe will appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(onClick = onOpenModelSandbox) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test AI in Sandbox")
            }
        }
    }
}

@Composable
private fun ReplyLogItemCard(
    log: ReplyLogEntity,
    onDelete: () -> Unit,
    onCopyReply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = DigiMeTheme.spacing
    var expanded by rememberSaveable(log.id) { mutableStateOf(false) }

    val formattedTime = remember(log.timestampMillis) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(log.timestampMillis))
    }
    val metadataLine = buildString {
        append(log.channel.ifBlank { log.sourceApp })
        append("  •  ")
        append(formattedTime)
        if (log.latencyMillis > 0L) {
            append("  •  ")
            append(formatLatency(log.latencyMillis))
        }
    }

    val isFailed = log.status.equals(ReplyStatus.FAILED.name, ignoreCase = true)
    val initial = log.senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    ElevatedCard(
        onClick = { expanded = !expanded },
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = log.senderName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = metadataLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ReplyStatusBadge(status = log.status)

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete reply log",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Incoming message bubble
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = log.incomingMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 12 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // DigiMe generated reply bubble
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isFailed) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = null,
                        tint = if (isFailed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = log.generatedReply,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isFailed) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        maxLines = if (expanded) 16 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onCopyReply,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy reply")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyStatusBadge(status: String) {
    val isDark = isSystemInDarkTheme()
    val normalized = status.uppercase(Locale.US)
    val (bg, fg, label) = when (normalized) {
        ReplyStatus.SENT.name -> Triple(
            if (isDark) Color(0xFF143D23) else Color(0xFFD7F5DD),
            if (isDark) Color(0xFFB7F5CA) else Color(0xFF0E5A2A),
            "Sent"
        )
        ReplyStatus.DRAFTED.name -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            "Drafted"
        )
        ReplyStatus.FAILED.name -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            "Failed"
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            status.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun formatLatency(latencyMillis: Long): String {
    return if (latencyMillis >= 1_000L) {
        String.format(Locale.US, "%.1fs", latencyMillis / 1_000f)
    } else {
        "${latencyMillis}ms"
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

private fun openOverlaySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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

@Preview(showBackground = true, name = "Dashboard Active Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Dashboard Active Dark")
@Composable
private fun DashboardActivePreview() {
    DigiMeTheme(themeMode = ThemeMode.SYSTEM, dynamicColor = false) {
        val now = System.currentTimeMillis()
        DashboardContent(
            uiState = DashboardUiState(
                masterEnabled = true,
                modelStatus = ModelStatus.Ready(
                    modelName = "gemma-4-E2B-it.litertlm",
                    backend = "GPU"
                ),
                activeModelName = "gemma-4-E2B-it.litertlm",
                useGpuBackend = true,
                permissions = PermissionReadiness(
                    notificationListenerEnabled = true,
                    postNotificationsGranted = true,
                    smsPermissionsGranted = true,
                    overlayGranted = true,
                    accessibilityEnabled = false
                ),
                recentReplies = listOf(
                    ReplyLogEntity(
                        id = 1L,
                        senderName = "Aarav",
                        sourceApp = "WhatsApp",
                        channel = "WhatsApp",
                        incomingMessage = "Hey, are we still meeting for coffee around 5?",
                        generatedReply = "Yes! See you near the cafe around 5 PM.",
                        status = "SENT",
                        latencyMillis = 1840L,
                        timestampMillis = now - 120_000L
                    ),
                    ReplyLogEntity(
                        id = 2L,
                        senderName = "+91 98765 43210",
                        sourceApp = "SMS",
                        channel = "SMS",
                        incomingMessage = "Reached the station, let me know when you leave home.",
                        generatedReply = "Leaving in 10 minutes, will call once I'm close.",
                        status = "SENT",
                        latencyMillis = 920L,
                        timestampMillis = now - 600_000L
                    )
                )
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onToggleMaster = {},
            onOpenModelSandbox = {},
            onOpenNotificationAccess = {},
            onRequestPostNotifications = {},
            onRequestSmsPermissions = {},
            onOpenOverlaySettings = {},
            onOpenAccessibilitySettings = {},
            onDeleteReply = {},
            onClearAllReplies = {},
            onCopyReply = {}
        )
    }
}

@Preview(showBackground = true, name = "Dashboard Onboarding")
@Composable
private fun DashboardOnboardingPreview() {
    DigiMeTheme(themeMode = ThemeMode.SYSTEM, dynamicColor = false) {
        DashboardContent(
            uiState = DashboardUiState(
                masterEnabled = false,
                modelStatus = ModelStatus.NotConfigured,
                activeModelName = "",
                permissions = PermissionReadiness(
                    notificationListenerEnabled = false,
                    postNotificationsGranted = true,
                    smsPermissionsGranted = false,
                    overlayGranted = false,
                    accessibilityEnabled = false
                ),
                recentReplies = emptyList()
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onToggleMaster = {},
            onOpenModelSandbox = {},
            onOpenNotificationAccess = {},
            onRequestPostNotifications = {},
            onRequestSmsPermissions = {},
            onOpenOverlaySettings = {},
            onOpenAccessibilitySettings = {},
            onDeleteReply = {},
            onClearAllReplies = {},
            onCopyReply = {}
        )
    }
}
