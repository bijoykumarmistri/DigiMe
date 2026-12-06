package com.bijoy.digime.ui.screens.sandbox

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Debug
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bijoy.digime.AppContainer
import com.bijoy.digime.ai.LlmGenerationResult
import com.bijoy.digime.ai.LlmInferenceConfig
import com.bijoy.digime.ai.ModelTransferState
import com.bijoy.digime.ai.OfflineModelCatalog
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.CatalogModel
import com.bijoy.digime.domain.model.EngineState
import com.bijoy.digime.domain.model.InstalledModel
import com.bijoy.digime.domain.prompt.SuggestionsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RamUsageInfo(
    val appTotalPssMb: Int = 0,
    val nativeHeapMb: Int = 0,
    val deviceAvailableMb: Long = 0L,
    val deviceTotalMb: Long = 0L,
    val lowMemory: Boolean = false
)

data class SandboxTestState(
    val sampleInput: String = "",
    val isRunning: Boolean = false,
    val lastResult: LlmGenerationResult? = null,
    val lastSuggestions: SuggestionsResult? = null,
    val errorMessage: String? = null
)

data class ModelSandboxUiState(
    val engineState: EngineState = EngineState.UNLOADED,
    val activeBackend: String = "None",
    val loadedModelName: String? = null,
    val lastEngineError: String? = null,
    val settings: AppSettings = AppSettings(),
    val installedModels: List<InstalledModel> = emptyList(),
    val catalogModels: List<CatalogModel> = OfflineModelCatalog.MODELS,
    val transferState: ModelTransferState = ModelTransferState.Idle,
    val ramUsage: RamUsageInfo = RamUsageInfo(),
    val testState: SandboxTestState = SandboxTestState()
)

class ModelSandboxViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val _ramUsage = MutableStateFlow(RamUsageInfo())
    private val _testState = MutableStateFlow(SandboxTestState())
    private var ramRefreshJob: Job? = null

    private val engineSnapshot = combine(
        appContainer.llmEngine.engineState,
        appContainer.llmEngine.activeBackend,
        appContainer.llmEngine.loadedModelName,
        appContainer.llmEngine.lastError
    ) { state, backend, loadedName, error ->
        EngineSnapshot(state, backend, loadedName, error)
    }

    private val modelSnapshot = combine(
        appContainer.preferencesRepository.appSettings,
        appContainer.modelManager.installedModels,
        appContainer.modelManager.transferState
    ) { settings, models, transfer ->
        ModelSnapshot(settings, models, transfer)
    }

    val uiState: StateFlow<ModelSandboxUiState> = combine(
        engineSnapshot,
        modelSnapshot,
        _ramUsage,
        _testState
    ) { engine, model, ram, test ->
        ModelSandboxUiState(
            engineState = engine.state,
            activeBackend = engine.backend,
            loadedModelName = engine.loadedName,
            lastEngineError = engine.error,
            settings = model.settings,
            installedModels = model.models,
            catalogModels = appContainer.modelManager.catalogModels,
            transferState = model.transfer,
            ramUsage = ram,
            testState = test
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ModelSandboxUiState()
    )

    fun refreshModels() {
        appContainer.modelManager.refreshInstalledModels()
    }

    fun refreshRamUsage(context: Context) {
        if (ramRefreshJob?.isActive == true) return
        val appContext = context.applicationContext
        ramRefreshJob = viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val memInfo = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(memInfo)

                val debugMemInfo = Debug.MemoryInfo()
                Debug.getMemoryInfo(debugMemInfo)
                val appPssMb = debugMemInfo.totalPss / 1024
                val nativeMb = (Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)).toInt()

                RamUsageInfo(
                    appTotalPssMb = appPssMb,
                    nativeHeapMb = nativeMb,
                    deviceAvailableMb = memInfo.availMem / (1024L * 1024L),
                    deviceTotalMb = memInfo.totalMem / (1024L * 1024L),
                    lowMemory = memInfo.lowMemory
                )
            }
            _ramUsage.value = info
        }
    }

    fun importModel(uri: Uri) {
        appContainer.modelManager.importModelFromUri(uri)
    }

    fun downloadModel(url: String) {
        appContainer.modelManager.downloadModelFromUrl(url)
    }

    fun downloadCatalogModel(model: CatalogModel) {
        appContainer.modelManager.downloadCatalogModel(model)
    }

    fun useCatalogModel(model: CatalogModel) {
        val installed = uiState.value.installedModels.firstOrNull {
            it.fileName.equals(model.fileName, ignoreCase = true)
        }
        if (installed != null) {
            selectModel(installed)
        }
    }

    fun cancelTransfer() {
        appContainer.modelManager.cancelTransfer()
    }

    fun dismissTransferBanner() {
        appContainer.modelManager.dismissTransferBanner()
    }

    fun selectModel(model: InstalledModel) {
        viewModelScope.launch {
            appContainer.modelManager.selectActiveModel(model)
        }
    }

    fun deleteModel(model: InstalledModel) {
        viewModelScope.launch {
            appContainer.modelManager.deleteModel(model)
        }
    }

    fun loadActiveModel() {
        viewModelScope.launch {
            val settings = appContainer.preferencesRepository.appSettings.first()
            if (settings.activeModelPath.isBlank()) {
                appContainer.logger.warn("ModelSandbox", "No active model selected to load.")
                return@launch
            }
            appContainer.llmEngine.loadModel(
                modelPath = settings.activeModelPath,
                config = settings.toLlmConfig()
            )
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            appContainer.llmEngine.unload()
        }
    }

    fun setUseNpuBackend(useNpu: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setUseNpuBackend(useNpu)
        }
    }

    fun setUseGpuBackend(useGpu: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setUseGpuBackend(useGpu)
        }
    }

    fun setMaxTokens(maxTokens: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setMaxTokens(maxTokens)
        }
    }

    fun setTemperature(temperature: Float) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setTemperature(temperature)
        }
    }

    fun setTopK(topK: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setTopK(topK)
        }
    }

    fun updateSampleInput(text: String) {
        _testState.value = _testState.value.copy(sampleInput = text, errorMessage = null)
    }

    fun runTestReply() {
        val incoming = _testState.value.sampleInput.trim()
        if (incoming.isBlank()) {
            _testState.value = _testState.value.copy(
                errorMessage = "Enter a sample incoming message first."
            )
            return
        }

        viewModelScope.launch {
            val settings = appContainer.preferencesRepository.appSettings.first()
            if (settings.activeModelPath.isBlank()) {
                _testState.value = _testState.value.copy(
                    errorMessage = "Import or select a .litertlm model first."
                )
                return@launch
            }

            _testState.value = _testState.value.copy(
                isRunning = true,
                errorMessage = null
            )

            val ownerProfile = appContainer.preferencesRepository.ownerProfile.first()
            val personaFacts = appContainer.database.personaFactDao().getEnabledFacts()
            val overrides = appContainer.database.contactOverrideDao().getAll()
            val recentTurns = appContainer.database.conversationMemoryDao()
                .getRecentTurnsChronological(SANDBOX_APP_PACKAGE, SANDBOX_SENDER_KEY)

            val compiled = appContainer.promptBuilder.buildReplyPrompt(
                ownerProfile = ownerProfile,
                incomingMessage = incoming,
                senderName = SANDBOX_SENDER_NAME,
                contactOverride = appContainer.promptBuilder.findMatchingOverride(
                    overrides = overrides,
                    senderName = SANDBOX_SENDER_NAME,
                    senderKey = SANDBOX_SENDER_KEY
                ),
                facts = personaFacts,
                recentTurns = recentTurns,
                discloseAiReply = settings.discloseAiReply
            )

            val result = appContainer.llmEngine.generateReplyDetailed(
                modelPath = settings.activeModelPath,
                systemPrompt = compiled.systemPrompt,
                userPrompt = compiled.userPrompt,
                config = settings.toLlmConfig()
            )

            result.fold(
                onSuccess = { generated ->
                    val cleaned = appContainer.promptBuilder.cleanSingleReply(generated.replyText)
                    appContainer.database.conversationMemoryDao().appendTurn(
                        appPackage = SANDBOX_APP_PACKAGE,
                        senderKey = SANDBOX_SENDER_KEY,
                        isFromOwner = false,
                        messageText = incoming
                    )
                    appContainer.database.conversationMemoryDao().appendTurn(
                        appPackage = SANDBOX_APP_PACKAGE,
                        senderKey = SANDBOX_SENDER_KEY,
                        isFromOwner = true,
                        messageText = cleaned
                    )
                    _testState.value = _testState.value.copy(
                        isRunning = false,
                        lastResult = generated.copy(replyText = cleaned),
                        lastSuggestions = null,
                        errorMessage = null
                    )
                },
                onFailure = { error ->
                    _testState.value = _testState.value.copy(
                        isRunning = false,
                        errorMessage = error.message ?: "Local inference failed."
                    )
                }
            )
        }
    }

    fun runTestSuggestions() {
        val incoming = _testState.value.sampleInput.trim()
        if (incoming.isBlank()) {
            _testState.value = _testState.value.copy(
                errorMessage = "Enter a sample incoming message first."
            )
            return
        }

        viewModelScope.launch {
            val settings = appContainer.preferencesRepository.appSettings.first()
            if (settings.activeModelPath.isBlank()) {
                _testState.value = _testState.value.copy(
                    errorMessage = "Import or select a .litertlm model first."
                )
                return@launch
            }

            _testState.value = _testState.value.copy(
                isRunning = true,
                errorMessage = null
            )

            val ownerProfile = appContainer.preferencesRepository.ownerProfile.first()
            val personaFacts = appContainer.database.personaFactDao().getEnabledFacts()
            val overrides = appContainer.database.contactOverrideDao().getAll()
            val recentTurns = appContainer.database.conversationMemoryDao()
                .getRecentTurnsChronological(SANDBOX_APP_PACKAGE, SANDBOX_SENDER_KEY)

            val result = appContainer.promptBuilder.generateSuggestions(
                llmEngine = appContainer.llmEngine,
                modelPath = settings.activeModelPath,
                ownerProfile = ownerProfile,
                incomingMessage = incoming,
                senderName = SANDBOX_SENDER_NAME,
                contactOverride = appContainer.promptBuilder.findMatchingOverride(
                    overrides = overrides,
                    senderName = SANDBOX_SENDER_NAME,
                    senderKey = SANDBOX_SENDER_KEY
                ),
                facts = personaFacts,
                recentTurns = recentTurns,
                discloseAiReply = settings.discloseAiReply,
                config = settings.toLlmConfig()
            )

            result.fold(
                onSuccess = { suggestionsResult ->
                    _testState.value = _testState.value.copy(
                        isRunning = false,
                        lastSuggestions = suggestionsResult,
                        errorMessage = null
                    )
                },
                onFailure = { error ->
                    _testState.value = _testState.value.copy(
                        isRunning = false,
                        errorMessage = error.message ?: "Suggestion generation failed."
                    )
                }
            )
        }
    }

    private fun AppSettings.toLlmConfig(): LlmInferenceConfig = LlmInferenceConfig(
        preferNpu = useNpuBackend,
        preferGpu = useGpuBackend,
        maxTokens = maxTokens,
        temperature = temperature,
        topK = topK,
        idleTimeoutMillis = idleTimeoutMinutes * 60L * 1000L
    )

    private data class EngineSnapshot(
        val state: EngineState,
        val backend: String,
        val loadedName: String?,
        val error: String?
    )

    private data class ModelSnapshot(
        val settings: AppSettings,
        val models: List<InstalledModel>,
        val transfer: ModelTransferState
    )

    class Factory(private val appContainer: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ModelSandboxViewModel(appContainer) as T
        }
    }

    private companion object {
        const val SANDBOX_APP_PACKAGE = "com.bijoy.digime.sandbox"
        const val SANDBOX_SENDER_KEY = "sandbox_friend"
        const val SANDBOX_SENDER_NAME = "Friend"
    }
}
