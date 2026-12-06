package com.bijoy.digime.ui.screens.persona

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bijoy.digime.data.local.entity.ContactOverrideEntity
import com.bijoy.digime.data.local.entity.PersonaFactEntity
import com.bijoy.digime.domain.model.OwnerProfile
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.domain.model.WritingTone
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.launch

private enum class PersonaTab(
    val label: String,
    val icon: ImageVector
) {
    MEMORY("Memory", Icons.Rounded.Psychology),
    STYLE("Style", Icons.Rounded.RecordVoiceOver),
    CONTACTS("Contacts", Icons.Rounded.Contacts)
}

private const val AI_MEMORY_EXPORT_PROMPT =
    "Summarize everything you know about me (my name, work or studies, interests, " +
        "daily routine, communication style, and key facts) into 5-7 concise bullet points " +
        "I can paste into my offline AI reply assistant."

@Composable
fun PersonaScreen(
    viewModel: PersonaViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    PersonaContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSaveProfile = { name, nick, bio ->
            viewModel.saveBasicProfile(name, nick, bio)
            Toast.makeText(context, "Profile saved", Toast.LENGTH_SHORT).show()
        },
        onStatusSelected = viewModel::setCurrentStatus,
        onSaveMemorySummary = { summary ->
            viewModel.setMemorySummary(summary)
            Toast.makeText(context, "Memory summary saved", Toast.LENGTH_SHORT).show()
        },
        onClearMemorySummary = { previousSummary ->
            viewModel.clearMemorySummary()
            if (previousSummary.isNotBlank()) {
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = "Memory summary cleared",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.setMemorySummary(previousSummary)
                    }
                }
            }
        },
        onCopyAiPrompt = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("DigiMe Memory Prompt", AI_MEMORY_EXPORT_PROMPT))
            Toast.makeText(
                context,
                "Prompt copied — ask Gemini or ChatGPT, then paste here",
                Toast.LENGTH_LONG
            ).show()
        },
        onReadClipboard = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val text = clipboard?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(context)
                ?.toString()
                ?.trim()
            if (text.isNullOrBlank()) {
                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                null
            } else {
                text
            }
        },
        onCopySystemPrompt = { promptText ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("DigiMe System Prompt", promptText))
            Toast.makeText(context, "System prompt copied", Toast.LENGTH_SHORT).show()
        },
        onToggleLanguage = viewModel::togglePreferredLanguage,
        onMatchSenderLanguageChange = viewModel::setMatchSenderLanguage,
        onToneSelected = viewModel::setWritingTone,
        onUseEmojisChange = viewModel::setUseEmojis,
        onMaxSentencesChange = viewModel::setMaxReplySentences,
        onUpsertFact = viewModel::upsertFact,
        onToggleFact = viewModel::toggleFact,
        onDeleteFact = { fact ->
            viewModel.deleteFact(fact)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Removed \"${fact.factKey}\"",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.upsertFact(
                        id = 0L,
                        factKey = fact.factKey,
                        factValue = fact.factValue,
                        isEnabled = fact.isEnabled
                    )
                }
            }
        },
        onUpsertContactOverride = viewModel::upsertContactOverride,
        onDeleteContactOverride = { item ->
            viewModel.deleteContactOverride(item)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Removed rule for ${item.displayName}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.upsertContactOverride(
                        id = 0L,
                        contactIdentifier = item.contactIdentifier,
                        displayName = item.displayName,
                        relationship = item.relationship,
                        toneOverride = item.toneOverride,
                        customInstruction = item.customInstruction
                    )
                }
            }
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonaContent(
    uiState: PersonaUiState,
    snackbarHostState: SnackbarHostState,
    onSaveProfile: (String, String, String) -> Unit,
    onStatusSelected: (String) -> Unit,
    onSaveMemorySummary: (String) -> Unit,
    onClearMemorySummary: (String) -> Unit,
    onCopyAiPrompt: () -> Unit,
    onReadClipboard: () -> String?,
    onCopySystemPrompt: (String) -> Unit,
    onToggleLanguage: (String) -> Unit,
    onMatchSenderLanguageChange: (Boolean) -> Unit,
    onToneSelected: (WritingTone) -> Unit,
    onUseEmojisChange: (Boolean) -> Unit,
    onMaxSentencesChange: (Int) -> Unit,
    onUpsertFact: (Long, String, String, Boolean) -> Unit,
    onToggleFact: (PersonaFactEntity, Boolean) -> Unit,
    onDeleteFact: (PersonaFactEntity) -> Unit,
    onUpsertContactOverride: (Long, String, String, String, String, String) -> Unit,
    onDeleteContactOverride: (ContactOverrideEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = DigiMeTheme.spacing
    var selectedTab by rememberSaveable { mutableStateOf(PersonaTab.MEMORY) }

    var showProfileDialog by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    var showPromptInspector by remember { mutableStateOf(false) }

    var showFactDialog by remember { mutableStateOf(false) }
    var editingFact by remember { mutableStateOf<PersonaFactEntity?>(null) }
    var prefillFactKey by remember { mutableStateOf("") }

    var showOverrideDialog by remember { mutableStateOf(false) }
    var editingOverride by remember { mutableStateOf<ContactOverrideEntity?>(null) }
    var prefillOverrideTemplate by remember { mutableStateOf<ContactOverrideTemplate?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Persona",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Your identity, memory & voice",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    PromptBudgetPill(
                        estimatedTokens = uiState.estimatedPromptTokens,
                        onClick = { showPromptInspector = true }
                    )
                    Spacer(modifier = Modifier.width(spacing.screenHorizontal))
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(spacing.medium)
            ) {
                IdentityHeroCard(
                    profile = uiState.ownerProfile,
                    onEditClick = { showProfileDialog = true }
                )

                QuickAvailabilityStrip(
                    currentStatus = uiState.ownerProfile.currentStatus,
                    onSelectPreset = onStatusSelected,
                    onOpenCustomStatus = { showStatusDialog = true }
                )

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PersonaTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = PersonaTab.entries.size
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
                PersonaTab.MEMORY -> MemoryTabContent(
                    savedSummary = uiState.ownerProfile.memorySummary,
                    facts = uiState.facts,
                    onSaveSummary = onSaveMemorySummary,
                    onClearSummary = onClearMemorySummary,
                    onCopyAiPrompt = onCopyAiPrompt,
                    onReadClipboard = onReadClipboard,
                    onAddFact = { keyPrefill ->
                        editingFact = null
                        prefillFactKey = keyPrefill
                        showFactDialog = true
                    },
                    onEditFact = { fact ->
                        editingFact = fact
                        prefillFactKey = ""
                        showFactDialog = true
                    },
                    onToggleFact = onToggleFact,
                    onDeleteFact = onDeleteFact
                )

                PersonaTab.STYLE -> StyleTabContent(
                    profile = uiState.ownerProfile,
                    onToneSelected = onToneSelected,
                    onMaxSentencesChange = onMaxSentencesChange,
                    onUseEmojisChange = onUseEmojisChange,
                    onToggleLanguage = onToggleLanguage,
                    onMatchSenderLanguageChange = onMatchSenderLanguageChange
                )

                PersonaTab.CONTACTS -> ContactsTabContent(
                    overrides = uiState.contactOverrides,
                    onAddOverride = { template ->
                        editingOverride = null
                        prefillOverrideTemplate = template
                        showOverrideDialog = true
                    },
                    onEditOverride = { item ->
                        editingOverride = item
                        prefillOverrideTemplate = null
                        showOverrideDialog = true
                    },
                    onDeleteOverride = onDeleteContactOverride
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

    if (showProfileDialog) {
        ProfileEditorDialog(
            profile = uiState.ownerProfile,
            onDismiss = { showProfileDialog = false },
            onSave = { name, nick, bio ->
                onSaveProfile(name, nick, bio)
                showProfileDialog = false
            }
        )
    }

    if (showStatusDialog) {
        CustomStatusDialog(
            currentStatus = uiState.ownerProfile.currentStatus,
            onDismiss = { showStatusDialog = false },
            onSave = { status ->
                onStatusSelected(status)
                showStatusDialog = false
            }
        )
    }

    if (showPromptInspector) {
        PromptInspectorDialog(
            previewText = uiState.promptPreview,
            estimatedTokens = uiState.estimatedPromptTokens,
            hasMemorySummary = uiState.ownerProfile.memorySummary.isNotBlank(),
            onCopy = { onCopySystemPrompt(uiState.promptPreview) },
            onDismiss = { showPromptInspector = false }
        )
    }

    if (showFactDialog) {
        FactEditorDialog(
            initialFact = editingFact,
            initialKeyPrefill = prefillFactKey,
            onDismiss = { showFactDialog = false },
            onSave = { key, value ->
                onUpsertFact(
                    editingFact?.id ?: 0L,
                    key,
                    value,
                    editingFact?.isEnabled ?: true
                )
                showFactDialog = false
            }
        )
    }

    if (showOverrideDialog) {
        ContactOverrideEditorDialog(
            initialOverride = editingOverride,
            template = prefillOverrideTemplate,
            onDismiss = { showOverrideDialog = false },
            onSave = { identifier, displayName, relationship, toneOverride, instruction ->
                onUpsertContactOverride(
                    editingOverride?.id ?: 0L,
                    identifier,
                    displayName,
                    relationship,
                    toneOverride,
                    instruction
                )
                showOverrideDialog = false
            }
        )
    }
}

@Composable
private fun PromptBudgetPill(
    estimatedTokens: Int,
    onClick: () -> Unit
) {
    val isHigh = estimatedTokens > 390
    val containerColor = if (isHigh) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (isHigh) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Inspect prompt budget",
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "~$estimatedTokens/450",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun IdentityHeroCard(
    profile: OwnerProfile,
    onEditClick: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val hasName = profile.displayName.isNotBlank()
    val displayTitle = when {
        hasName && profile.nickname.isNotBlank() -> "${profile.displayName} (${profile.nickname})"
        hasName -> profile.displayName
        else -> "Set up your identity"
    }
    val bioText = profile.shortBio.trim().ifBlank {
        "Add your name & short bio so replies sound genuinely like you"
    }
    val initial = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString()

    ElevatedCard(
        onClick = onEditClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.cardPadding, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.medium)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (initial != null) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = bioText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalIconButton(
                onClick = onEditClick,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit profile",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickAvailabilityStrip(
    currentStatus: String,
    onSelectPreset: (String) -> Unit,
    onOpenCustomStatus: () -> Unit
) {
    val presetLabels = remember {
        listOf(
            "Available" to "Available",
            "Busy studying/working" to "Busy",
            "Driving" to "Driving",
            "Sleeping — will call back later" to "Sleeping"
        )
    }
    val isPresetMatched = presetLabels.any { (fullValue, _) ->
        fullValue.equals(currentStatus.trim(), ignoreCase = true)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = "Availability",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )

        presetLabels.forEach { (fullValue, shortLabel) ->
            val selected = currentStatus.trim().equals(fullValue, ignoreCase = true)
            FilterChip(
                selected = selected,
                onClick = { onSelectPreset(fullValue) },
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
                label = { Text(shortLabel) }
            )
        }

        FilterChip(
            selected = !isPresetMatched && currentStatus.isNotBlank(),
            onClick = onOpenCustomStatus,
            label = {
                Text(
                    text = if (!isPresetMatched && currentStatus.isNotBlank()) {
                        currentStatus.take(18) + if (currentStatus.length > 18) "…" else ""
                    } else {
                        "Custom..."
                    },
                    maxLines = 1
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryTabContent(
    savedSummary: String,
    facts: List<PersonaFactEntity>,
    onSaveSummary: (String) -> Unit,
    onClearSummary: (String) -> Unit,
    onCopyAiPrompt: () -> Unit,
    onReadClipboard: () -> String?,
    onAddFact: (String) -> Unit,
    onEditFact: (PersonaFactEntity) -> Unit,
    onToggleFact: (PersonaFactEntity, Boolean) -> Unit,
    onDeleteFact: (PersonaFactEntity) -> Unit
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
        item(key = "ai_memory_summary") {
            AiMemorySummaryCard(
                savedSummary = savedSummary,
                onSaveSummary = onSaveSummary,
                onClearSummary = onClearSummary,
                onCopyAiPrompt = onCopyAiPrompt,
                onReadClipboard = onReadClipboard
            )
        }

        item(key = "facts_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xSmall),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Key Facts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (facts.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${facts.count { it.isEnabled }}/${facts.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                FilledTonalButton(
                    onClick = { onAddFact("") },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Fact")
                }
            }
        }

        if (facts.isEmpty()) {
            item(key = "facts_empty") {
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
                            text = "Add structured facts for instant answers (like your city, work hours, or callback window).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Location", "Work hours", "Callback time").forEach { key ->
                                AssistChip(
                                    onClick = { onAddFact(key) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(key) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            items(facts, key = { it.id }) { fact ->
                FactItemCard(
                    fact = fact,
                    onEdit = { onEditFact(fact) },
                    onToggle = { enabled -> onToggleFact(fact, enabled) },
                    onDelete = { onDeleteFact(fact) }
                )
            }
        }
    }
}

@Composable
private fun AiMemorySummaryCard(
    savedSummary: String,
    onSaveSummary: (String) -> Unit,
    onClearSummary: (String) -> Unit,
    onCopyAiPrompt: () -> Unit,
    onReadClipboard: () -> String?
) {
    val spacing = DigiMeTheme.spacing
    var draft by rememberSaveable { mutableStateOf(savedSummary) }

    LaunchedEffect(savedSummary) {
        draft = savedSummary
    }

    val trimmedDraft = draft.trim()
    val hasChanges = trimmedDraft != savedSummary.trim()
    val charCount = draft.length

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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "AI Memory Summary",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Paste from Gemini, ChatGPT, or any AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (savedSummary.isNotBlank() && !hasChanges) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onReadClipboard()?.let { clip ->
                            draft = clip.take(OwnerProfile.MAX_MEMORY_SUMMARY_CHARS)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Paste", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onCopyAiPrompt,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy AI Prompt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { updated ->
                    if (updated.length <= OwnerProfile.MAX_MEMORY_SUMMARY_CHARS) {
                        draft = updated
                    }
                },
                label = { Text("About you & context") },
                placeholder = {
                    Text(
                        "Paste your Gemini or ChatGPT memory here…\n" +
                            "e.g. Android developer in Kolkata, enjoys cricket & sci-fi, prefers quick casual replies with friends."
                    )
                },
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val hint = if (charCount > 380) {
                    "$charCount/${OwnerProfile.MAX_MEMORY_SUMMARY_CHARS} • Smart-matched per chat"
                } else {
                    "$charCount/${OwnerProfile.MAX_MEMORY_SUMMARY_CHARS} chars"
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (draft.isNotBlank() || savedSummary.isNotBlank()) {
                    TextButton(
                        onClick = {
                            val previous = savedSummary
                            draft = ""
                            if (previous.isNotBlank()) {
                                onClearSummary(previous)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Clear",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            AnimatedVisibility(visible = hasChanges || (savedSummary.isNotBlank() && trimmedDraft.isNotEmpty())) {
                Button(
                    onClick = { onSaveSummary(trimmedDraft) },
                    enabled = hasChanges,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (hasChanges) Icons.Rounded.Check else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasChanges) "Save Memory Summary" else "Memory Summary Saved")
                }
            }
        }
    }
}

@Composable
private fun FactItemCard(
    fact: PersonaFactEntity,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    Card(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(spacing.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (fact.isEnabled) {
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
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (fact.isEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                ) {
                    Text(
                        text = fact.factKey,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (fact.isEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = fact.factValue,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (fact.isEnabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = fact.isEnabled,
                onCheckedChange = onToggle
            )

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete fact",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleTabContent(
    profile: OwnerProfile,
    onToneSelected: (WritingTone) -> Unit,
    onMaxSentencesChange: (Int) -> Unit,
    onUseEmojisChange: (Boolean) -> Unit,
    onToggleLanguage: (String) -> Unit,
    onMatchSenderLanguageChange: (Boolean) -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val sentenceOptions = listOf(1, 2)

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
        item(key = "writing_tone_grid") {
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
                        text = "Default Writing Tone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Choose how DigiMe naturally phrases replies when no contact override applies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    val toneRows = WritingTone.entries.chunked(2)
                    toneRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.small)
                        ) {
                            rowItems.forEach { tone ->
                                ToneOptionTile(
                                    tone = tone,
                                    selected = profile.writingTone == tone,
                                    onClick = { onToneSelected(tone) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "reply_length_emojis") {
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
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xSmall)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ShortText,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Reply Length",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            sentenceOptions.forEachIndexed { index, count ->
                                SegmentedButton(
                                    selected = profile.maxReplySentences == count,
                                    onClick = { onMaxSentencesChange(count) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = sentenceOptions.size
                                    )
                                ) {
                                    Text(if (count == 1) "1 sentence (Crisp)" else "2 sentences (Natural)")
                                }
                            }
                        }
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
                                    imageVector = Icons.Rounded.EmojiEmotions,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow Light Emojis",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Include subtle emojis in casual chats",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = profile.useEmojis,
                            onCheckedChange = onUseEmojisChange
                        )
                    }
                }
            }
        }

        item(key = "languages_card") {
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Languages",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.small),
                        verticalArrangement = Arrangement.spacedBy(spacing.xSmall)
                    ) {
                        OwnerProfile.LANGUAGE_OPTIONS.forEach { lang ->
                            val selected = profile.preferredLanguages.contains(lang)
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleLanguage(lang) },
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
                                label = { Text(lang) }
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
                                text = "Match sender's language",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Automatically reply in Bengali, Hinglish, Hindi, or English matching the incoming message",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = profile.matchSenderLanguage,
                            onCheckedChange = onMatchSenderLanguageChange
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToneOptionTile(
    tone: WritingTone,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "toneTileColor"
    )
    val subtitle = when (tone) {
        WritingTone.CASUAL -> "Warm & natural"
        WritingTone.POLITE -> "Friendly & respectful"
        WritingTone.SHORT_DIRECT -> "Brief & crisp"
        WritingTone.PROFESSIONAL -> "Clear & courteous"
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = if (selected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tone.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class ContactOverrideTemplate(
    val identifier: String,
    val relationship: String,
    val tone: String,
    val instruction: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactsTabContent(
    overrides: List<ContactOverrideEntity>,
    onAddOverride: (ContactOverrideTemplate?) -> Unit,
    onEditOverride: (ContactOverrideEntity) -> Unit,
    onDeleteOverride: (ContactOverrideEntity) -> Unit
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
        item(key = "contacts_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Contact Rules",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Custom tone & rules for specific people",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { onAddOverride(null) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Rule")
                }
            }
        }

        if (overrides.isEmpty()) {
            item(key = "contacts_empty") {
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
                            text = "No per-contact overrides yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Start from a quick preset or add any contact name or phone number.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val templates = listOf(
                                ContactOverrideTemplate(
                                    identifier = "Mom",
                                    relationship = "Family",
                                    tone = "respectful & warm",
                                    instruction = "Reply warmly and let her know I will call back soon"
                                ),
                                ContactOverrideTemplate(
                                    identifier = "Boss",
                                    relationship = "Work",
                                    tone = "formal & concise",
                                    instruction = "Keep responses crisp and professional"
                                ),
                                ContactOverrideTemplate(
                                    identifier = "Best Friend",
                                    relationship = "Friend",
                                    tone = "casual & playful",
                                    instruction = "Keep it super relaxed and friendly"
                                )
                            )
                            templates.forEach { tmpl ->
                                AssistChip(
                                    onClick = { onAddOverride(tmpl) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("${tmpl.identifier} • ${tmpl.relationship}") }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            items(overrides, key = { it.id }) { item ->
                ContactOverrideCard(
                    item = item,
                    onEdit = { onEditOverride(item) },
                    onDelete = { onDeleteOverride(item) }
                )
            }
        }
    }
}

@Composable
private fun ContactOverrideCard(
    item: ContactOverrideEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val spacing = DigiMeTheme.spacing
    val initial = item.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    ElevatedCard(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.relationship.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = item.relationship,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (!item.contactIdentifier.equals(item.displayName, ignoreCase = true)) {
                        Text(
                            text = item.contactIdentifier,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit override",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete override",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (item.toneOverride.isNotBlank() || item.customInstruction.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (item.toneOverride.isNotBlank()) {
                            Text(
                                text = "Tone: ${item.toneOverride}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (item.customInstruction.isNotBlank()) {
                            Text(
                                text = item.customInstruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorDialog(
    profile: OwnerProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(profile.displayName) }
    var nickname by remember { mutableStateOf(profile.nickname) }
    var bio by remember { mutableStateOf(profile.shortBio) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Identity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your Name") },
                    placeholder = { Text("e.g., Bijoy") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nickname (optional)") },
                    placeholder = { Text("e.g., Biju") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Profession / Short Bio") },
                    placeholder = { Text("e.g., Android developer & physics student") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, nickname, bio) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomStatusDialog(
    currentStatus: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var statusText by remember { mutableStateOf(currentStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Availability Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OwnerProfile.STATUS_PRESETS.forEach { preset ->
                        AssistChip(
                            onClick = { statusText = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = statusText,
                    onValueChange = { statusText = it },
                    label = { Text("Custom status") },
                    placeholder = { Text("e.g., In a meeting until 5 PM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(statusText) },
                enabled = statusText.isNotBlank()
            ) {
                Text("Set Status")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun PromptInspectorDialog(
    previewText: String,
    estimatedTokens: Int,
    hasMemorySummary: Boolean,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val progress = (estimatedTokens / 450f).coerceIn(0f, 1f)
    val budgetLabel = when {
        estimatedTokens <= 280 -> "Optimal budget"
        estimatedTokens <= 390 -> "Balanced budget"
        else -> "Near 450-token cap"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Live System Prompt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$estimatedTokens / 450 tokens",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = budgetLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (estimatedTokens > 390) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = if (hasMemorySummary) {
                        "Includes your AI Memory Summary, active Key Facts, tone, and sample incoming message."
                    } else {
                        "Add an AI Memory Summary or Key Facts so DigiMe replies with richer personal context."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FactEditorDialog(
    initialFact: PersonaFactEntity?,
    initialKeyPrefill: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var key by remember { mutableStateOf(initialFact?.factKey ?: initialKeyPrefill) }
    var value by remember { mutableStateOf(initialFact?.factValue.orEmpty()) }
    val quickKeys = listOf("Location", "Work hours", "Availability", "Callback time")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialFact == null) "Add Knowledge Fact" else "Edit Knowledge Fact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickKeys.forEach { suggestion ->
                        AssistChip(
                            onClick = { key = suggestion },
                            label = { Text(suggestion) }
                        )
                    }
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Fact Key") },
                    placeholder = { Text("e.g., Location") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Fact Value") },
                    placeholder = { Text("e.g., Kolkata, IST (free after 7 PM)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(key, value) },
                enabled = key.isNotBlank() && value.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactOverrideEditorDialog(
    initialOverride: ContactOverrideEntity?,
    template: ContactOverrideTemplate?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var identifier by remember {
        mutableStateOf(initialOverride?.contactIdentifier ?: template?.identifier.orEmpty())
    }
    var displayName by remember {
        mutableStateOf(initialOverride?.displayName ?: template?.identifier.orEmpty())
    }
    var relationship by remember {
        mutableStateOf(initialOverride?.relationship ?: template?.relationship.orEmpty())
    }
    var toneOverride by remember {
        mutableStateOf(initialOverride?.toneOverride ?: template?.tone.orEmpty())
    }
    var instruction by remember {
        mutableStateOf(initialOverride?.customInstruction ?: template?.instruction.orEmpty())
    }

    val tonePresets = listOf("respectful & warm", "formal & concise", "casual & playful")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialOverride == null) "Add Contact Rule" else "Edit Contact Rule") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = { Text("Contact Name or Phone") },
                    placeholder = { Text("e.g., Mom or +919876543210") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Label (optional)") },
                    placeholder = { Text("e.g., Mom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    label = { Text("Relationship") },
                    placeholder = { Text("e.g., Family, Boss, Friend") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tonePresets.forEach { preset ->
                        AssistChip(
                            onClick = { toneOverride = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = toneOverride,
                    onValueChange = { toneOverride = it },
                    label = { Text("Tone Override") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("Custom Instruction") },
                    placeholder = { Text("e.g., Always reply in Bengali and promise to call back") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(identifier, displayName, relationship, toneOverride, instruction) },
                enabled = identifier.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Preview(showBackground = true, name = "Persona Light")
@Composable
private fun PersonaLightPreview() {
    DigiMeTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface {
            PersonaContent(
                uiState = PersonaUiState(
                    ownerProfile = OwnerProfile(
                        displayName = "Bijoy",
                        nickname = "Biju",
                        shortBio = "Android developer & physics student in Kolkata",
                        memorySummary = "• Building DigiMe, an offline AI messaging assistant\n• Usually free after 7 PM IST\n• Loves cricket, coffee, and sci-fi movies",
                        currentStatus = "Available",
                        preferredLanguages = listOf("English", "Bengali", "Hinglish"),
                        writingTone = WritingTone.CASUAL
                    ),
                    facts = listOf(
                        PersonaFactEntity(1L, "Location", "Kolkata, IST", isEnabled = true),
                        PersonaFactEntity(2L, "Work hours", "10 AM – 6 PM", isEnabled = true)
                    ),
                    contactOverrides = listOf(
                        ContactOverrideEntity(
                            id = 1L,
                            contactIdentifier = "Mom",
                            displayName = "Mom",
                            relationship = "Family",
                            toneOverride = "respectful & warm",
                            customInstruction = "Reply warmly in Bengali if possible"
                        )
                    ),
                    promptPreview = "Reply as Bijoy (Biju). Bio: Android developer & physics student in Kolkata.",
                    estimatedPromptTokens = 164
                ),
                snackbarHostState = remember { SnackbarHostState() },
                onSaveProfile = { _, _, _ -> },
                onStatusSelected = {},
                onSaveMemorySummary = {},
                onClearMemorySummary = {},
                onCopyAiPrompt = {},
                onReadClipboard = { null },
                onCopySystemPrompt = {},
                onToggleLanguage = {},
                onMatchSenderLanguageChange = {},
                onToneSelected = {},
                onUseEmojisChange = {},
                onMaxSentencesChange = {},
                onUpsertFact = { _, _, _, _ -> },
                onToggleFact = { _, _ -> },
                onDeleteFact = {},
                onUpsertContactOverride = { _, _, _, _, _, _ -> },
                onDeleteContactOverride = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Persona Dark")
@Composable
private fun PersonaDarkPreview() {
    DigiMeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface {
            PersonaContent(
                uiState = PersonaUiState(
                    ownerProfile = OwnerProfile(
                        displayName = "Bijoy",
                        shortBio = "Android developer",
                        currentStatus = "Busy studying/working"
                    ),
                    estimatedPromptTokens = 92
                ),
                snackbarHostState = remember { SnackbarHostState() },
                onSaveProfile = { _, _, _ -> },
                onStatusSelected = {},
                onSaveMemorySummary = {},
                onClearMemorySummary = {},
                onCopyAiPrompt = {},
                onReadClipboard = { null },
                onCopySystemPrompt = {},
                onToggleLanguage = {},
                onMatchSenderLanguageChange = {},
                onToneSelected = {},
                onUseEmojisChange = {},
                onMaxSentencesChange = {},
                onUpsertFact = { _, _, _, _ -> },
                onToggleFact = { _, _ -> },
                onDeleteFact = {},
                onUpsertContactOverride = { _, _, _, _, _, _ -> },
                onDeleteContactOverride = {}
            )
        }
    }
}
