package com.bijoy.digime.ui.screens.sandbox

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bijoy.digime.ai.LlmGenerationResult
import com.bijoy.digime.ai.ModelManager
import com.bijoy.digime.ai.ModelTransferState
import com.bijoy.digime.ai.OfflineModelCatalog
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.CatalogModel
import com.bijoy.digime.domain.model.EngineState
import com.bijoy.digime.domain.model.InstalledModel
import com.bijoy.digime.domain.model.ModelFamily
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.domain.prompt.SuggestionsResult
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.delay
import java.util.Locale

private enum class SandboxTab(
    val label: String,
    val icon: ImageVector,
) {
    MODELS("Models", Icons.Rounded.SmartToy),
    TEST("Test AI", Icons.Rounded.AutoAwesome),
    TUNING("Tuning", Icons.Rounded.Tune)
}

@Composable
fun ModelSandboxScreen(
    viewModel: ModelSandboxViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importModel(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshModels()
        while (true) {
            viewModel.refreshRamUsage(context)
            delay(2_000L)
        }
    }

    ModelSandboxContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onLoadModel = viewModel::loadActiveModel,
        onUnloadModel = viewModel::unloadModel,
        onImportClick = { documentPickerLauncher.launch(arrayOf("*/*")) },
        onDownloadUrl = viewModel::downloadModel,
        onSelectModel = viewModel::selectModel,
        onDeleteModel = viewModel::deleteModel,
        onDownloadCatalogModel = viewModel::downloadCatalogModel,
        onUseCatalogModel = viewModel::useCatalogModel,
        onCancelTransfer = viewModel::cancelTransfer,
        onDismissTransferBanner = viewModel::dismissTransferBanner,
        onUseNpuChange = viewModel::setUseNpuBackend,
        onUseGpuChange = viewModel::setUseGpuBackend,
        onMaxTokensChange = viewModel::setMaxTokens,
        onTemperatureChange = viewModel::setTemperature,
        onTopKChange = viewModel::setTopK,
        onSampleInputChange = viewModel::updateSampleInput,
        onRunTestReply = viewModel::runTestReply,
        onRunTestSuggestions = viewModel::runTestSuggestions,
        onCopyText = { text ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("DigiMe Reply", text))
            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSandboxContent(
    uiState: ModelSandboxUiState,
    onNavigateBack: () -> Unit,
    onLoadModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onImportClick: () -> Unit,
    onDownloadUrl: (String) -> Unit,
    onSelectModel: (InstalledModel) -> Unit,
    onDeleteModel: (InstalledModel) -> Unit,
    onDownloadCatalogModel: (CatalogModel) -> Unit,
    onUseCatalogModel: (CatalogModel) -> Unit,
    onCancelTransfer: () -> Unit,
    onDismissTransferBanner: () -> Unit,
    onUseNpuChange: (Boolean) -> Unit,
    onUseGpuChange: (Boolean) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onTopKChange: (Int) -> Unit,
    onSampleInputChange: (String) -> Unit,
    onRunTestReply: () -> Unit,
    onRunTestSuggestions: () -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialTab: SandboxTab = SandboxTab.MODELS
) {
    val spacing = DigiMeTheme.spacing
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var selectedFamilyFilter by rememberSaveable { mutableStateOf<ModelFamily?>(null) }
    var showUrlDialog by rememberSaveable { mutableStateOf(false) }
    var downloadUrlInput by rememberSaveable { mutableStateOf("") }
    var modelPendingDelete by remember { mutableStateOf<InstalledModel?>(null) }

    val isTransferBusy = uiState.transferState is ModelTransferState.Downloading ||
        uiState.transferState is ModelTransferState.Importing

    val filteredCatalogModels = uiState.catalogModels.filter { model ->
        selectedFamilyFilter == null || model.family == selectedFamilyFilter
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Models & Sandbox",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "100% offline on-device AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back"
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
            ActiveEngineHeroCard(
                uiState = uiState,
                onLoad = onLoadModel,
                onUnload = onUnloadModel
            )

            AnimatedVisibility(visible = uiState.transferState !is ModelTransferState.Idle) {
                TransferStatusBanner(
                    transferState = uiState.transferState,
                    onCancel = onCancelTransfer,
                    onDismiss = onDismissTransferBanner
                )
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                SandboxTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = SandboxTab.entries.size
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
            SandboxTab.MODELS -> ModelsTabContent(
                uiState = uiState,
                filteredCatalogModels = filteredCatalogModels,
                selectedFamilyFilter = selectedFamilyFilter,
                isTransferBusy = isTransferBusy,
                onSelectFamilyFilter = { selectedFamilyFilter = it },
                onImportClick = onImportClick,
                onOpenUrlDialog = { showUrlDialog = true },
                onSelectModel = onSelectModel,
                onRequestDeleteModel = { modelPendingDelete = it },
                onDownloadCatalogModel = onDownloadCatalogModel,
                onUseCatalogModel = onUseCatalogModel,
                onCancelTransfer = onCancelTransfer
            )

            SandboxTab.TEST -> TestAiTabContent(
                uiState = uiState,
                onSampleInputChange = onSampleInputChange,
                onRunTestReply = onRunTestReply,
                onRunTestSuggestions = onRunTestSuggestions,
                onCopyText = onCopyText,
                onGoToModels = { selectedTab = SandboxTab.MODELS }
            )

            SandboxTab.TUNING -> TuningTabContent(
                uiState = uiState,
                onUseNpuChange = onUseNpuChange,
                onUseGpuChange = onUseGpuChange,
                onMaxTokensChange = onMaxTokensChange,
                onTemperatureChange = onTemperatureChange,
                onTopKChange = onTopKChange
            )
        }
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("Download from URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                    Text(
                        text = "Paste a direct link to a .litertlm model file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = downloadUrlInput,
                        onValueChange = { downloadUrlInput = it },
                        label = { Text("Direct .litertlm URL") },
                        placeholder = { Text("https://.../model.litertlm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = downloadUrlInput.trim()
                        if (url.isNotEmpty()) {
                            onDownloadUrl(url)
                            showUrlDialog = false
                            downloadUrlInput = ""
                        }
                    },
                    enabled = downloadUrlInput.isNotBlank() && !isTransferBusy
                ) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    modelPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { modelPendingDelete = null },
            title = { Text("Delete model?") },
            text = {
                Text(
                    "Remove ${pending.fileName} (${ModelManager.formatFileSize(pending.sizeBytes)}) from your phone? You can always download or import it again later."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteModel(pending)
                        modelPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { modelPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ActiveEngineHeroCard(
    uiState: ModelSandboxUiState,
    onLoad: () -> Unit,
    onUnload: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val activeName = uiState.loadedModelName
        ?: uiState.settings.activeModelName.ifBlank { null }
    val displayTitle = activeName?.removeSuffix(".litertlm") ?: "No model selected"
    val isBusy = uiState.engineState == EngineState.LOADING ||
        uiState.engineState == EngineState.GENERATING
    val hasActiveModel = uiState.settings.activeModelPath.isNotBlank()

    val (badgeBg, badgeFg, iconTint) = when (uiState.engineState) {
        EngineState.READY -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primary
        )
        EngineState.LOADING, EngineState.GENERATING -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiary
        )
        EngineState.ERROR -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.error
        )
        EngineState.UNLOADED -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.small)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.medium)
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when (uiState.engineState) {
                            EngineState.LOADING -> Icon(
                                imageVector = Icons.Rounded.HourglassTop,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(22.dp)
                            )
                            EngineState.GENERATING -> CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = badgeFg
                            )
                            EngineState.ERROR -> Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusSubtitle = when (uiState.engineState) {
                        EngineState.READY -> "Ready  •  ${uiState.activeBackend}"
                        EngineState.LOADING -> "Loading into memory..."
                        EngineState.GENERATING -> "Generating  •  ${uiState.activeBackend}"
                        EngineState.ERROR -> "Load failed  •  Check details"
                        EngineState.UNLOADED -> if (hasActiveModel) {
                            val target = when {
                                uiState.settings.useNpuBackend -> "NPU -> GPU"
                                uiState.settings.useGpuBackend -> "GPU"
                                else -> "CPU"
                            }
                            "Standby  •  Will load on $target"
                        } else {
                            "Choose or download a model below"
                        }
                    }
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.engineState == EngineState.ERROR) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (uiState.engineState == EngineState.READY || uiState.engineState == EngineState.GENERATING) {
                    OutlinedButton(
                        onClick = onUnload,
                        enabled = !isBusy,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Unload")
                    }
                } else {
                    FilledTonalButton(
                        onClick = onLoad,
                        enabled = !isBusy && hasActiveModel,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (uiState.engineState == EngineState.LOADING) "Loading" else "Load")
                    }
                }
            }

            if (uiState.ramUsage.deviceTotalMb > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "App RAM: ${uiState.ramUsage.appTotalPssMb} MB",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${uiState.ramUsage.deviceAvailableMb} MB free of ${uiState.ramUsage.deviceTotalMb} MB",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.ramUsage.lowMemory) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            uiState.lastEngineError?.takeIf { it.isNotBlank() }?.let { rawError ->
                var showFullError by remember(rawError) { mutableStateOf(false) }
                val cleanError = formatConciseEngineError(rawError)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showFullError = !showFullError }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (showFullError) rawError else cleanError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = if (showFullError) 10 else 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (rawError != cleanError) {
                            Text(
                                text = if (showFullError) "Tap to collapse" else "Tap for technical details",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferStatusBanner(
    transferState: ModelTransferState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val containerColor = when (transferState) {
        is ModelTransferState.Failed -> MaterialTheme.colorScheme.errorContainer
        is ModelTransferState.Completed -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (transferState) {
        is ModelTransferState.Failed -> MaterialTheme.colorScheme.onErrorContainer
        is ModelTransferState.Completed -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.cardPadding, vertical = spacing.medium),
            verticalArrangement = Arrangement.spacedBy(spacing.small)
        ) {
            when (transferState) {
                is ModelTransferState.Idle -> Unit
                is ModelTransferState.Importing -> {
                    TransferProgressRow(
                        title = "Importing ${transferState.fileName}",
                        bytesDone = transferState.bytesCopied,
                        totalBytes = transferState.totalBytes,
                        progress = transferState.progress,
                        onCancel = onCancel
                    )
                }
                is ModelTransferState.Downloading -> {
                    TransferProgressRow(
                        title = "Downloading ${transferState.fileName}",
                        bytesDone = transferState.bytesDownloaded,
                        totalBytes = transferState.totalBytes,
                        progress = transferState.progress,
                        onCancel = onCancel
                    )
                }
                is ModelTransferState.Completed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = transferState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                is ModelTransferState.Failed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = transferState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferProgressRow(
    title: String,
    bytesDone: Long,
    totalBytes: Long,
    progress: Float?,
    onCancel: () -> Unit
) {
    val percentText = progress?.let { "${(it * 100).toInt()}%" } ?: "..."
    val sizeText = if (totalBytes > 0L) {
        "${ModelManager.formatFileSize(bytesDone)} / ${ModelManager.formatFileSize(totalBytes)}"
    } else {
        ModelManager.formatFileSize(bytesDone)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = percentText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.labelMedium
            )
            TextButton(
                onClick = onCancel,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun ModelsTabContent(
    uiState: ModelSandboxUiState,
    filteredCatalogModels: List<CatalogModel>,
    selectedFamilyFilter: ModelFamily?,
    isTransferBusy: Boolean,
    onSelectFamilyFilter: (ModelFamily?) -> Unit,
    onImportClick: () -> Unit,
    onOpenUrlDialog: () -> Unit,
    onSelectModel: (InstalledModel) -> Unit,
    onRequestDeleteModel: (InstalledModel) -> Unit,
    onDownloadCatalogModel: (CatalogModel) -> Unit,
    onUseCatalogModel: (CatalogModel) -> Unit,
    onCancelTransfer: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val filterOptions: List<Pair<String, ModelFamily?>> = listOf(
        "All" to null,
        ModelFamily.QWEN.tag to ModelFamily.QWEN,
        ModelFamily.GEMMA.tag to ModelFamily.GEMMA,
        ModelFamily.SMOLLM.tag to ModelFamily.SMOLLM
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = spacing.screenHorizontal,
            vertical = spacing.small
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.medium)
    ) {
        item(key = "add_model_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.small)
            ) {
                FilledTonalButton(
                    onClick = onImportClick,
                    enabled = !isTransferBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import File")
                }
                OutlinedButton(
                    onClick = onOpenUrlDialog,
                    enabled = !isTransferBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("From URL")
                }
            }
        }

        item(key = "installed_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xSmall),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "On This Device",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${uiState.installedModels.size} installed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (uiState.installedModels.isEmpty()) {
            item(key = "installed_empty") {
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
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No offline models yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Download a recommended model below or import a .litertlm file from storage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item(key = "installed_group_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(spacing.cardCornerRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        uiState.installedModels.forEachIndexed { index, model ->
                            val isSelected = uiState.settings.activeModelPath == model.absolutePath
                            InstalledModelListItem(
                                model = model,
                                isSelected = isSelected,
                                onSelect = { onSelectModel(model) },
                                onDelete = { onRequestDeleteModel(model) }
                            )
                            if (index < uiState.installedModels.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = spacing.cardPadding),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "catalog_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.small),
                verticalArrangement = Arrangement.spacedBy(spacing.small)
            ) {
                Text(
                    text = "Download Models",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.small)
                ) {
                    filterOptions.forEach { (label, family) ->
                        FilterChip(
                            selected = selectedFamilyFilter == family,
                            onClick = { onSelectFamilyFilter(family) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        items(
            items = filteredCatalogModels,
            key = { "catalog_${it.id}" }
        ) { catalogModel ->
            val installedMatch = uiState.installedModels.firstOrNull {
                it.fileName.equals(catalogModel.fileName, ignoreCase = true)
            }
            val isSelected = installedMatch != null &&
                uiState.settings.activeModelPath == installedMatch.absolutePath
            val activeDownload = (uiState.transferState as? ModelTransferState.Downloading)?.takeIf {
                it.url == catalogModel.downloadUrl ||
                    it.fileName.equals(catalogModel.fileName, ignoreCase = true)
            }

            CatalogModelCleanCard(
                model = catalogModel,
                isInstalled = installedMatch != null,
                isSelected = isSelected,
                activeDownload = activeDownload,
                isTransferBusy = isTransferBusy,
                onDownload = { onDownloadCatalogModel(catalogModel) },
                onUseModel = { onUseCatalogModel(catalogModel) },
                onCancelDownload = onCancelTransfer
            )
        }

        item(key = "models_bottom_spacer") {
            Spacer(modifier = Modifier.height(spacing.large))
        }
    }
}

@Composable
private fun InstalledModelListItem(
    model: InstalledModel,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onSelect),
        colors = ListItemDefaults.colors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                Color.Transparent
            }
        ),
        leadingContent = {
            Icon(
                imageVector = if (isSelected) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = if (isSelected) "Active model" else "Select model",
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        headlineContent = {
            Text(
                text = model.fileName.removeSuffix(".litertlm"),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        supportingContent = {
            val activeSuffix = if (isSelected) "  •  Active" else ""
            Text(
                text = "${model.family.tag}  •  ${ModelManager.formatFileSize(model.sizeBytes)}$activeSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        trailingContent = {
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete model",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun CatalogModelCleanCard(
    model: CatalogModel,
    isInstalled: Boolean,
    isSelected: Boolean,
    activeDownload: ModelTransferState.Downloading?,
    isTransferBusy: Boolean,
    onDownload: () -> Unit,
    onUseModel: () -> Unit,
    onCancelDownload: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                val badgeText = when {
                    isSelected -> "Active"
                    isInstalled -> "Installed"
                    model.isRecommended -> "Recommended"
                    else -> null
                }
                if (badgeText != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isSelected || model.isRecommended) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected || model.isRecommended) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = "${model.sizeLabel}  •  ${model.minRamLabel}  •  ${model.backendNote}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            when {
                activeDownload != null -> {
                    TransferProgressRow(
                        title = "Downloading...",
                        bytesDone = activeDownload.bytesDownloaded,
                        totalBytes = activeDownload.totalBytes,
                        progress = activeDownload.progress,
                        onCancel = onCancelDownload
                    )
                }

                isInstalled && isSelected -> Unit

                isInstalled -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(onClick = onUseModel) {
                            Text("Use Model")
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(
                            onClick = onDownload,
                            enabled = !isTransferBusy
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download • ${model.sizeLabel}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TestAiTabContent(
    uiState: ModelSandboxUiState,
    onSampleInputChange: (String) -> Unit,
    onRunTestReply: () -> Unit,
    onRunTestSuggestions: () -> Unit,
    onCopyText: (String) -> Unit,
    onGoToModels: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val hasActiveModel = uiState.settings.activeModelPath.isNotBlank()
    val isRunning = uiState.testState.isRunning || uiState.engineState == EngineState.GENERATING
    val quickSamples = listOf(
        "Coffee later?" to "Hey, are you free for coffee later?",
        "At the station" to "Reached the station, where are you?",
        "Send notes?" to "Can you send the notes tonight?"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = spacing.screenHorizontal,
            vertical = spacing.small
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.medium)
    ) {
        if (!hasActiveModel) {
            item(key = "no_model_prompt") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(spacing.cardCornerRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Select a model first",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Download or select an offline model before testing.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onGoToModels) {
                            Text("Models")
                        }
                    }
                }
            }
        }

        item(key = "composer_card") {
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
                    Text(
                        text = "Try an Incoming Message",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.small)
                    ) {
                        quickSamples.forEach { (chipLabel, fullPrompt) ->
                            AssistChip(
                                onClick = { onSampleInputChange(fullPrompt) },
                                label = { Text(chipLabel) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.testState.sampleInput,
                        onValueChange = onSampleInputChange,
                        label = { Text("Sample incoming message") },
                        placeholder = { Text("Type what a friend texted you...") },
                        minLines = 2,
                        maxLines = 4,
                        trailingIcon = {
                            if (uiState.testState.sampleInput.isNotEmpty()) {
                                IconButton(onClick = { onSampleInputChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.small)
                    ) {
                        Button(
                            onClick = onRunTestReply,
                            enabled = hasActiveModel && !isRunning &&
                                uiState.engineState != EngineState.LOADING,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Thinking...")
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Generate Reply")
                            }
                        }

                        FilledTonalButton(
                            onClick = onRunTestSuggestions,
                            enabled = hasActiveModel && !isRunning &&
                                uiState.engineState != EngineState.LOADING
                        ) {
                            Text("3 Chips")
                        }
                    }

                    uiState.testState.errorMessage?.let { error ->
                        Text(
                            text = formatConciseEngineError(error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        uiState.testState.lastResult?.let { result ->
            item(key = "reply_preview_card") {
                ReplyPreviewCard(
                    incomingText = uiState.testState.sampleInput,
                    result = result,
                    onCopy = { onCopyText(result.replyText) }
                )
            }
        }

        uiState.testState.lastSuggestions?.let { suggestionsResult ->
            item(key = "suggestions_preview_card") {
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
                            text = "Suggested Reply Chips",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.small),
                            verticalArrangement = Arrangement.spacedBy(spacing.small)
                        ) {
                            suggestionsResult.suggestions.forEach { suggestion ->
                                AssistChip(
                                    onClick = { onCopyText(suggestion) },
                                    label = { Text(suggestion) }
                                )
                            }
                        }
                        Text(
                            text = "${suggestionsResult.durationMillis} ms  •  ${suggestionsResult.backendUsed}  •  Tap a chip to copy",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "test_bottom_spacer") {
            Spacer(modifier = Modifier.height(spacing.large))
        }
    }
}

@Composable
private fun ReplyPreviewCard(
    incomingText: String,
    result: LlmGenerationResult,
    onCopy: () -> Unit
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
            if (incomingText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = incomingText.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = result.replyText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy reply",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = "${result.durationMillis} ms  •  ${result.backendUsed}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TuningTabContent(
    uiState: ModelSandboxUiState,
    onUseNpuChange: (Boolean) -> Unit,
    onUseGpuChange: (Boolean) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onTopKChange: (Int) -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val settings = uiState.settings
    val tokenPresets = listOf(64, 128, 256, 512)
    val tempLabel = when {
        settings.temperature < 0.35f -> "Focused"
        settings.temperature <= 0.75f -> "Balanced"
        else -> "Creative"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = spacing.screenHorizontal,
            vertical = spacing.small
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
    ) {
        item(key = "hardware_card") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(spacing.cardCornerRadius)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Hardware Acceleration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(
                            start = spacing.cardPadding,
                            end = spacing.cardPadding,
                            top = spacing.cardPadding,
                            bottom = spacing.xSmall
                        )
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("GPU Acceleration") },
                        supportingContent = {
                            Text("Recommended for faster replies (auto-falls back to CPU)")
                        },
                        trailingContent = {
                            Switch(
                                checked = settings.useGpuBackend,
                                onCheckedChange = onUseGpuChange
                            )
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = spacing.cardPadding),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("Hexagon NPU (Experimental)") },
                        supportingContent = {
                            Text("For NPU-compiled models only; requires device FastRPC support")
                        },
                        trailingContent = {
                            Switch(
                                checked = settings.useNpuBackend,
                                onCheckedChange = onUseNpuChange
                            )
                        }
                    )
                }
            }
        }

        item(key = "generation_card") {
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
                    Text(
                        text = "Generation Tuning",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Max Reply Length",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${settings.maxTokens} tokens",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            tokenPresets.forEachIndexed { index, preset ->
                                SegmentedButton(
                                    selected = settings.maxTokens == preset,
                                    onClick = { onMaxTokensChange(preset) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = tokenPresets.size
                                    )
                                ) {
                                    Text(preset.toString())
                                }
                            }
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Creativity",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.2f", settings.temperature)}  •  $tempLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.temperature,
                            onValueChange = onTemperatureChange,
                            valueRange = 0.0f..1.2f,
                            steps = 11
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Word Variety (Top-K)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = settings.topK.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.topK.toFloat(),
                            onValueChange = { onTopKChange(it.toInt()) },
                            valueRange = 10f..80f,
                            steps = 6
                        )
                    }

                    Text(
                        text = "Model automatically unloads after ${settings.idleTimeoutMinutes} min idle to save RAM and battery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "memory_card") {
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
                        text = "Memory Usage",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    val totalMb = uiState.ramUsage.deviceTotalMb.coerceAtLeast(1L)
                    val usedMb = (totalMb - uiState.ramUsage.deviceAvailableMb).coerceIn(0L, totalMb)
                    val usedRatio = (usedMb.toFloat() / totalMb.toFloat()).coerceIn(0f, 1f)

                    if (uiState.ramUsage.deviceTotalMb > 0L) {
                        LinearProgressIndicator(
                            progress = { usedRatio },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (uiState.ramUsage.lowMemory) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Device Free: ${uiState.ramUsage.deviceAvailableMb} MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Total: ${uiState.ramUsage.deviceTotalMb} MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "DigiMe Process: ${uiState.ramUsage.appTotalPssMb} MB (Native heap: ${uiState.ramUsage.nativeHeapMb} MB)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "tuning_bottom_spacer") {
            Spacer(modifier = Modifier.height(spacing.large))
        }
    }
}

private fun formatConciseEngineError(raw: String): String {
    val trimmed = raw.trim()
    return when {
        trimmed.contains("Input positions not found", ignoreCase = true) ->
            "This model lacks compatible GPU/CPU graphs for this device. Switch to a standard CPU & GPU model."
        trimmed.contains("FastRPC", ignoreCase = true) || trimmed.contains("Hexagon NPU", ignoreCase = true) ->
            trimmed
        trimmed.contains("third_party/odml", ignoreCase = true) ->
            trimmed.substringBefore("[").trim().ifBlank { "Failed to initialize local AI engine." }
        else -> trimmed
    }
}

@Preview(showBackground = true, name = "Models & Sandbox Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Models & Sandbox Dark")
@Composable
private fun ModelSandboxPreview() {
    PreviewSandboxWrapper(initialTab = SandboxTab.MODELS)
}

@Preview(showBackground = true, name = "Test AI Tab")
@Composable
private fun ModelSandboxTestPreview() {
    PreviewSandboxWrapper(initialTab = SandboxTab.TEST)
}

@Preview(showBackground = true, name = "Tuning Tab")
@Composable
private fun ModelSandboxTuningPreview() {
    PreviewSandboxWrapper(initialTab = SandboxTab.TUNING)
}

@Composable
private fun PreviewSandboxWrapper(initialTab: SandboxTab) {
    DigiMeTheme(themeMode = ThemeMode.SYSTEM, dynamicColor = false) {
        val installed = listOf(
            InstalledModel(
                fileName = "gemma-4-E2B-it.litertlm",
                absolutePath = "/models/gemma-4-E2B-it.litertlm",
                sizeBytes = 2_590_000_000L,
                family = ModelFamily.GEMMA,
                lastModifiedMillis = 0L
            ),
            InstalledModel(
                fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
                absolutePath = "/models/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
                sizeBytes = 343_000_000L,
                family = ModelFamily.QWEN,
                lastModifiedMillis = 0L
            )
        )
        ModelSandboxContent(
            uiState = ModelSandboxUiState(
                engineState = EngineState.READY,
                activeBackend = "GPU",
                loadedModelName = "gemma-4-E2B-it.litertlm",
                settings = AppSettings(
                    activeModelName = "gemma-4-E2B-it.litertlm",
                    activeModelPath = installed.first().absolutePath,
                    useGpuBackend = true
                ),
                installedModels = installed,
                catalogModels = OfflineModelCatalog.MODELS,
                ramUsage = RamUsageInfo(
                    appTotalPssMb = 1420,
                    nativeHeapMb = 980,
                    deviceAvailableMb = 3120L,
                    deviceTotalMb = 7385L
                ),
                testState = SandboxTestState(
                    sampleInput = "Hey, are you free for coffee later?",
                    lastResult = LlmGenerationResult(
                        replyText = "Sure! Free after 4 PM today.",
                        durationMillis = 3792L,
                        backendUsed = "GPU",
                        modelName = "gemma-4-E2B-it.litertlm"
                    ),
                    lastSuggestions = SuggestionsResult(
                        suggestions = listOf(
                            "Free after 4 PM!",
                            "Let's catch up tomorrow",
                            "Busy right now, text later"
                        ),
                        rawOutput = "",
                        durationMillis = 1850L,
                        backendUsed = "GPU",
                        modelName = "gemma-4-E2B-it.litertlm"
                    )
                )
            ),
            onNavigateBack = {},
            onLoadModel = {},
            onUnloadModel = {},
            onImportClick = {},
            onDownloadUrl = {},
            onSelectModel = {},
            onDeleteModel = {},
            onDownloadCatalogModel = {},
            onUseCatalogModel = {},
            onCancelTransfer = {},
            onDismissTransferBanner = {},
            onUseNpuChange = {},
            onUseGpuChange = {},
            onMaxTokensChange = {},
            onTemperatureChange = {},
            onTopKChange = {},
            onSampleInputChange = {},
            onRunTestReply = {},
            onRunTestSuggestions = {},
            onCopyText = {},
            initialTab = initialTab
        )
    }
}
