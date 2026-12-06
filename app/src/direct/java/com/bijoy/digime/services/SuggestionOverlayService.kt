package com.bijoy.digime.services

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedSuggestionChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bijoy.digime.DigiMeApplication
import com.bijoy.digime.ai.LlmInferenceConfig
import com.bijoy.digime.data.local.entity.ConversationMemoryEntity
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.ui.theme.DigiMeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Material You 3 floating reply suggestion bar anchored above the keyboard using
 * TYPE_APPLICATION_OVERLAY + FLAG_NOT_FOCUSABLE so it never steals keyboard focus.
 */
class SuggestionOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var generationJob: Job? = null

    private val suggestionsFlow = MutableStateFlow<List<String>>(emptyList())
    private val isGeneratingFlow = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)
    private var lastAutoSuggestedThread: String? = null

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        attachOverlayView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (overlayView == null) {
            attachOverlayView()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        generationJob?.cancel()
        detachOverlayView()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
    }

    private fun attachOverlayView() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val density = resources.displayMetrics.density
        val defaultYOffset = (290 * density).roundToInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = defaultYOffset
        }
        layoutParams = params

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@SuggestionOverlayService)
            setViewTreeViewModelStoreOwner(this@SuggestionOverlayService)
            setViewTreeSavedStateRegistryOwner(this@SuggestionOverlayService)
            setContent {
                val container = (application as? DigiMeApplication)?.container
                val settings by (container?.preferencesRepository?.appSettings
                    ?: MutableStateFlow(AppSettings()))
                    .collectAsStateWithLifecycle(initialValue = AppSettings())
                val chatContext by InChatSuggestionBridge.activeContext.collectAsStateWithLifecycle()
                val suggestions by suggestionsFlow.collectAsStateWithLifecycle()
                val isGenerating by isGeneratingFlow.collectAsStateWithLifecycle()
                val errorMessage by errorFlow.collectAsStateWithLifecycle()

                LaunchedEffect(chatContext?.threadFingerprint, settings.autoSuggestOnOpen) {
                    val ctx = chatContext
                    if (ctx != null && settings.autoSuggestOnOpen &&
                        lastAutoSuggestedThread != ctx.threadFingerprint &&
                        !isGenerating
                    ) {
                        lastAutoSuggestedThread = ctx.threadFingerprint
                        triggerSuggestions()
                    }
                }

                DigiMeTheme(
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColorEnabled
                ) {
                    SuggestionOverlayBar(
                        suggestions = suggestions,
                        isGenerating = isGenerating,
                        errorMessage = errorMessage,
                        onSuggestClick = { triggerSuggestions() },
                        onChipClick = { text -> applySuggestion(text) },
                        onDismissClick = { stopSelf() },
                        onDragVertical = { deltaY -> moveOverlayVertically(deltaY) }
                    )
                }
            }
        }

        overlayView = composeView
        runCatching {
            wm.addView(composeView, params)
            InChatSuggestionBridge.setOverlayVisible(true)
        }.onFailure {
            overlayView = null
            windowManager = null
            layoutParams = null
            InChatSuggestionBridge.setOverlayVisible(false)
            stopSelf()
        }
    }

    private fun detachOverlayView() {
        val view = overlayView
        val wm = windowManager
        overlayView = null
        windowManager = null
        layoutParams = null
        InChatSuggestionBridge.setOverlayVisible(false)
        if (view != null) {
            runCatching {
                wm?.removeView(view)
            }
        }
    }

    private fun moveOverlayVertically(deltaY: Float) {
        val params = layoutParams ?: return
        val view = overlayView ?: return
        val maxY = (resources.displayMetrics.heightPixels * 0.78f).roundToInt()
        // Gravity.BOTTOM means increasing y moves upward
        params.y = (params.y - deltaY.roundToInt()).coerceIn(48, maxY)
        runCatching {
            windowManager?.updateViewLayout(view, params)
        }
    }

    private fun triggerSuggestions() {
        val container = (application as? DigiMeApplication)?.container ?: return
        generationJob?.cancel()
        generationJob = serviceScope.launch(Dispatchers.IO) {
            isGeneratingFlow.value = true
            errorFlow.value = null

            val settings = container.preferencesRepository.appSettings.first()
            if (settings.activeModelPath.isBlank()) {
                isGeneratingFlow.value = false
                errorFlow.value = "Select a .litertlm model in DigiMe first."
                return@launch
            }

            val ctx = InChatSuggestionBridge.requestFreshContext()
            if (ctx == null) {
                isGeneratingFlow.value = false
                errorFlow.value = "No active chat detected."
                return@launch
            }

            val latestIncoming = ctx.recentMessages.lastOrNull()
                ?: "Continue the conversation naturally."
            val historyTurns = ctx.recentMessages.dropLast(1).mapIndexed { index, msg ->
                ConversationMemoryEntity(
                    appPackage = ctx.appPackage,
                    senderKey = ctx.senderTitle.lowercase(),
                    isFromOwner = false,
                    messageText = msg,
                    timestampMillis = ctx.timestampMillis - ((ctx.recentMessages.size - index) * 1000L)
                )
            }

            val ownerProfile = container.preferencesRepository.ownerProfile.first()
            val facts = container.database.personaFactDao().getEnabledFacts()
            val overrides = container.database.contactOverrideDao().getAll()
            val matchedOverride = container.promptBuilder.findMatchingOverride(
                overrides = overrides,
                senderName = ctx.senderTitle,
                senderKey = ctx.senderTitle
            )

            val result = container.promptBuilder.generateSuggestions(
                llmEngine = container.llmEngine,
                modelPath = settings.activeModelPath,
                ownerProfile = ownerProfile,
                incomingMessage = latestIncoming,
                senderName = ctx.senderTitle,
                contactOverride = matchedOverride,
                facts = facts,
                recentTurns = historyTurns,
                discloseAiReply = settings.discloseAiReply,
                config = LlmInferenceConfig(
                    preferNpu = settings.useNpuBackend,
                    preferGpu = settings.useGpuBackend,
                    maxTokens = maxOf(settings.maxTokens, 96),
                    temperature = settings.temperature,
                    topK = settings.topK,
                    idleTimeoutMillis = settings.idleTimeoutMinutes * 60L * 1000L
                )
            )

            result.fold(
                onSuccess = { generated ->
                    suggestionsFlow.value = generated.suggestions
                    isGeneratingFlow.value = false
                    container.logger.info(
                        TAG,
                        "Generated ${generated.suggestions.size} keyboard suggestions in ${generated.durationMillis}ms."
                    )
                },
                onFailure = { error ->
                    isGeneratingFlow.value = false
                    errorFlow.value = error.message ?: "Failed to generate suggestions."
                    container.logger.error(TAG, "Keyboard suggestion generation failed", error)
                }
            )
        }
    }

    private fun applySuggestion(text: String) {
        val inserted = InChatSuggestionBridge.insertTextIntoFocusedInput(text)
        if (!inserted) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("DigiMe Reply", text))
            Toast.makeText(
                this,
                "Copied reply to clipboard — paste to send",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private companion object {
        const val TAG = "SuggestionOverlay"
    }
}

@Composable
private fun SuggestionOverlayBar(
    suggestions: List<String>,
    isGenerating: Boolean,
    errorMessage: String?,
    onSuggestClick: () -> Unit,
    onChipClick: (String) -> Unit,
    onDismissClick: () -> Unit,
    onDragVertical: (Float) -> Unit
) {
    val labels = remember { listOf("Casual", "Polite", "Short") }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = "Drag bar vertically",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(22.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onDragVertical(dragAmount.y)
                                    }
                                }
                        )

                        FilledTonalButton(
                            onClick = onSuggestClick,
                            enabled = !isGenerating,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Thinking...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("✨ Suggest", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (suggestions.isNotEmpty() && !isGenerating) {
                            IconButton(
                                onClick = onSuggestClick,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh suggestions",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismissClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss suggestion bar",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                if (suggestions.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        itemsIndexed(suggestions) { index, replyText ->
                            val tonePrefix = labels.getOrNull(index)
                            ElevatedSuggestionChip(
                                onClick = { onChipClick(replyText) },
                                label = {
                                    Text(
                                        text = if (tonePrefix != null) "$tonePrefix: $replyText" else replyText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 220.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
