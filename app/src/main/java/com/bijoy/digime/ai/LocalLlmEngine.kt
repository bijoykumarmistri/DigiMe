package com.bijoy.digime.ai

import android.content.ComponentCallbacks2
import android.content.Context
import com.bijoy.digime.domain.model.EngineState
import com.bijoy.digime.domain.model.ModelStatus
import com.bijoy.digime.logging.DigiMeLogger
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors

data class LlmInferenceConfig(
    val preferNpu: Boolean = false,
    val preferGpu: Boolean = true,
    val maxTokens: Int = 128,
    val temperature: Float = 0.6f,
    val topK: Int = 40,
    val idleTimeoutMillis: Long = DEFAULT_IDLE_TIMEOUT_MS
) {
    companion object {
        const val DEFAULT_IDLE_TIMEOUT_MS: Long = 3L * 60L * 1000L // 3 minutes
    }
}

data class LlmGenerationResult(
    val replyText: String,
    val durationMillis: Long,
    val backendUsed: String,
    val modelName: String
)

/**
 * Thread-safe singleton wrapper around Google's LiteRT-LM Android Kotlin API.
 *
 * - Owns all native [Engine] and [com.google.ai.edge.litertlm.Conversation] calls on a single
 *   dedicated background thread serialized by a Kotlin [Mutex].
 * - Supports GPU acceleration with automatic fallback to CPU if GPU initialization fails.
 * - Implements lazy loading and automatic idle unloading to protect device RAM and battery.
 */
class LocalLlmEngine private constructor(
    context: Context,
    private val logger: DigiMeLogger
) : LlmEngine {

    private val appContext = context.applicationContext
    private val cacheDir: File = File(appContext.cacheDir, "litertlm_cache").apply {
        if (!exists()) mkdirs()
    }

    private val engineDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DigiMe-LiteRtLm").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val engineScope = CoroutineScope(SupervisorJob() + engineDispatcher)
    private val mutex = Mutex()

    private var activeEngine: Engine? = null
    private var activeConfig: LlmInferenceConfig = LlmInferenceConfig()
    private var idleUnloadJob: Job? = null

    @Volatile
    var loadedModelPath: String? = null
        private set

    private val _engineState = MutableStateFlow(EngineState.UNLOADED)
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    private val _status = MutableStateFlow<ModelStatus>(ModelStatus.NotConfigured)
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    private val _activeBackend = MutableStateFlow("None")
    val activeBackend: StateFlow<String> = _activeBackend.asStateFlow()

    private val _loadedModelName = MutableStateFlow<String?>(null)
    val loadedModelName: StateFlow<String?> = _loadedModelName.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    override suspend fun initialize(modelPath: String, useGpu: Boolean) {
        loadModel(
            modelPath = modelPath,
            config = activeConfig.copy(preferGpu = useGpu)
        )
    }

    suspend fun loadModel(
        modelPath: String,
        config: LlmInferenceConfig = LlmInferenceConfig()
    ): Result<Unit> = mutex.withLock {
        withContext(engineDispatcher) {
            loadModelLocked(modelPath, config)
        }
    }

    override suspend fun generateReply(
        systemPrompt: String,
        userPrompt: String
    ): Result<String> {
        val path = loadedModelPath ?: return Result.failure(
            IllegalStateException("No active model loaded. Select a .litertlm model first.")
        )
        return generateReplyDetailed(
            modelPath = path,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            config = activeConfig
        ).map { it.replyText }
    }

    /**
     * Generates a reply locally, lazily initializing the model if unloaded or if the
     * requested [modelPath] / backend configuration has changed.
     */
    suspend fun generateReplyDetailed(
        modelPath: String,
        systemPrompt: String,
        userPrompt: String,
        config: LlmInferenceConfig = LlmInferenceConfig()
    ): Result<LlmGenerationResult> = mutex.withLock {
        withContext(engineDispatcher) {
            cancelIdleTimerLocked()

            val needsLoad = activeEngine == null ||
                loadedModelPath != modelPath ||
                activeConfig.preferNpu != config.preferNpu ||
                activeConfig.preferGpu != config.preferGpu

            if (needsLoad) {
                val loadResult = loadModelLocked(modelPath, config)
                if (loadResult.isFailure) {
                    return@withContext Result.failure(
                        loadResult.exceptionOrNull()
                            ?: IllegalStateException("Failed to initialize LiteRT-LM engine.")
                    )
                }
            } else {
                activeConfig = config
            }

            val engine = activeEngine ?: return@withContext Result.failure(
                IllegalStateException("LiteRT-LM engine is not initialized.")
            )
            val modelName = _loadedModelName.value ?: File(modelPath).name
            val backendLabel = _activeBackend.value

            _engineState.value = EngineState.GENERATING
            _status.value = ModelStatus.Generating(modelName = modelName, backend = backendLabel)
            _lastError.value = null

            val startMs = System.currentTimeMillis()
            try {
                val conversationConfig = ConversationConfig(
                    systemInstruction = if (systemPrompt.isNotBlank()) {
                        Contents.of(systemPrompt)
                    } else {
                        null
                    },
                    samplerConfig = SamplerConfig(
                        topK = config.topK,
                        topP = 0.95,
                        temperature = config.temperature.toDouble()
                    ),
                    maxOutputToken = config.maxTokens
                )

                val replyText = engine.createConversation(conversationConfig).use { conversation ->
                    val responseMessage = conversation.sendMessage(userPrompt)
                    val extracted = responseMessage.contents.contents
                        .filterIsInstance<Content.Text>()
                        .joinToString(separator = "") { it.text }
                        .trim()
                    extracted.ifBlank { responseMessage.toString().trim() }
                }

                val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                _engineState.value = EngineState.READY
                _status.value = ModelStatus.Ready(modelName = modelName, backend = backendLabel)
                scheduleIdleUnloadLocked(config.idleTimeoutMillis)

                logger.info(
                    TAG,
                    "Generated reply (${replyText.length} chars) in ${elapsedMs}ms via $backendLabel."
                )

                Result.success(
                    LlmGenerationResult(
                        replyText = replyText,
                        durationMillis = elapsedMs,
                        backendUsed = backendLabel,
                        modelName = modelName
                    )
                )
            } catch (t: Throwable) {
                val msg = t.message ?: "Local inference failed."
                _lastError.value = msg
                _engineState.value = EngineState.ERROR
                _status.value = ModelStatus.Error(msg)
                scheduleIdleUnloadLocked(config.idleTimeoutMillis)
                logger.error(TAG, "Inference failed for $modelName", t)
                Result.failure(t)
            }
        }
    }

    override suspend fun unload() {
        mutex.withLock {
            withContext(engineDispatcher) {
                unloadLocked(reason = "Manual unload")
            }
        }
    }

    /**
     * Releases the native/GPU LiteRT-LM engine under system memory pressure when idle,
     * preventing Android's lowmemorykiller from terminating background services.
     */
    fun onTrimMemory(level: Int) {
        @Suppress("DEPRECATION")
        val isCriticalPressure = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        if (!isCriticalPressure || activeEngine == null) return

        engineScope.launch {
            mutex.withLock {
                val state = _engineState.value
                if (activeEngine != null &&
                    (state == EngineState.READY || state == EngineState.ERROR)
                ) {
                    unloadLocked(reason = "System memory trim (level=$level)")
                }
            }
        }
    }

    private fun loadModelLocked(
        modelPath: String,
        config: LlmInferenceConfig
    ): Result<Unit> {
        cancelIdleTimerLocked()

        val modelFile = File(modelPath)
        if (modelPath.isBlank() || !modelFile.exists() || !modelFile.isFile) {
            val msg = "Model file not found on device storage."
            _lastError.value = msg
            _engineState.value = EngineState.ERROR
            _status.value = ModelStatus.Error(msg)
            return Result.failure(IllegalArgumentException(msg))
        }

        // Unload any previously initialized engine before loading a new one
        if (activeEngine != null) {
            unloadLocked(reason = "Switching model or backend")
        }

        val modelName = modelFile.name
        _engineState.value = EngineState.LOADING
        _status.value = ModelStatus.Loading(modelName)
        _lastError.value = null
        activeConfig = config

        // Total context window accommodates system prompt + chat history + maxTokens output.
        // Cap at 2048 tokens to prevent inflating KV-cache memory on 4B+ models (e.g. Gemma 4 E4B).
        val maxContextTokens = maxOf(1024, config.maxTokens * 4).coerceAtMost(2048)

        val hasNpuSection = config.preferNpu && hasPrecompiledNpuSection(modelFile)
        if (config.preferNpu && !hasNpuSection) {
            logger.info(
                TAG,
                "Skipping NPU for $modelName: no precompiled NPU section (TF_LITE_AUX) in model; using GPU/CPU instead."
            )
        }

        val attemptBackends: List<Pair<Backend, String>> = buildList {
            if (config.preferNpu && hasNpuSection) {
                val nativeLibDir = appContext.applicationInfo.nativeLibraryDir.orEmpty()
                add(Backend.NPU(nativeLibraryDir = nativeLibDir) to "NPU (Qualcomm Hexagon)")
            }
            if (config.preferGpu) {
                val gpuLabel = when {
                    config.preferNpu && !hasNpuSection -> "GPU (NPU N/A in model)"
                    config.preferNpu -> "GPU (NPU fallback)"
                    else -> "GPU"
                }
                add(Backend.GPU() to gpuLabel)
            }
            val cpuLabel = when {
                config.preferNpu && !hasNpuSection && !config.preferGpu -> "CPU (NPU N/A in model)"
                config.preferNpu || config.preferGpu -> "CPU (fallback)"
                else -> "CPU"
            }
            add(Backend.CPU() to cpuLabel)
        }

        var lastThrowable: Throwable? = null
        var npuThrowable: Throwable? = null
        for ((backend, backendLabel) in attemptBackends) {
            logger.info(TAG, "Initializing LiteRT-LM for $modelName on $backendLabel...")
            var engine: Engine? = null
            try {
                val engineConfig = EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = backend,
                    maxNumTokens = maxContextTokens,
                    cacheDir = cacheDir.absolutePath
                )
                engine = Engine(engineConfig)
                engine.initialize()

                // Store only after initialize() completes cleanly
                activeEngine = engine
                loadedModelPath = modelFile.absolutePath
                _loadedModelName.value = modelName
                _activeBackend.value = backendLabel
                _engineState.value = EngineState.READY
                _status.value = ModelStatus.Ready(modelName = modelName, backend = backendLabel)
                scheduleIdleUnloadLocked(config.idleTimeoutMillis)

                logger.info(TAG, "LiteRT-LM ready: $modelName ($backendLabel).")
                return Result.success(Unit)
            } catch (t: Throwable) {
                runCatching { engine?.close() }
                lastThrowable = t
                if (backend is Backend.NPU) {
                    npuThrowable = t
                }
                logger.warn(
                    TAG,
                    "Failed to initialize $modelName on $backendLabel: ${t.message ?: t.javaClass.simpleName}"
                )
            }
        }

        val rawError = lastThrowable?.message.orEmpty()
        val errorMsg = when {
            npuThrowable != null && rawError.contains("Input positions not found", ignoreCase = true) ->
                "Qualcomm Hexagon NPU failed to initialize on this device (FastRPC/CDSP access may be blocked by device firmware/SELinux), and this NPU-only model has no GPU/CPU fallback. Switch to a CPU & GPU model instead."
            hasPrecompiledNpuSection(modelFile) && rawError.contains("Input positions not found", ignoreCase = true) ->
                "This NPU-only model cannot run on GPU/CPU. Enable Prefer NPU Backend to test NPU, or switch to a CPU & GPU model."
            else ->
                rawError.ifBlank { "Failed to initialize LiteRT-LM engine." }
        }
        _lastError.value = errorMsg
        _engineState.value = EngineState.ERROR
        _status.value = ModelStatus.Error(errorMsg)
        logger.error(TAG, "All backends failed for $modelName: $errorMsg", lastThrowable)
        return Result.failure(IllegalStateException(errorMsg, lastThrowable))
    }

    private fun unloadLocked(reason: String) {
        cancelIdleTimerLocked()
        val engineToClose = activeEngine
        activeEngine = null
        loadedModelPath = null
        _loadedModelName.value = null
        _activeBackend.value = "None"
        _engineState.value = EngineState.UNLOADED
        _status.value = ModelStatus.NotConfigured

        if (engineToClose != null) {
            runCatching {
                engineToClose.close()
                logger.info(TAG, "LiteRT-LM engine unloaded ($reason).")
            }.onFailure { t ->
                logger.error(TAG, "Error while closing LiteRT-LM engine", t)
            }
        }
    }

    private fun scheduleIdleUnloadLocked(timeoutMillis: Long) {
        cancelIdleTimerLocked()
        if (timeoutMillis <= 0L) return
        idleUnloadJob = engineScope.launch {
            delay(timeoutMillis)
            mutex.withLock {
                val state = _engineState.value
                if (activeEngine != null &&
                    (state == EngineState.READY || state == EngineState.ERROR)
                ) {
                    unloadLocked(reason = "Idle timeout (${timeoutMillis / 1000}s)")
                }
            }
        }
    }

    private fun cancelIdleTimerLocked() {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
    }

    companion object {
        private const val TAG = "LocalLlmEngine"

        @Volatile
        private var instance: LocalLlmEngine? = null

        fun getInstance(context: Context, logger: DigiMeLogger): LocalLlmEngine {
            return instance ?: synchronized(this) {
                instance ?: LocalLlmEngine(context, logger).also { instance = it }
            }
        }

        /**
         * Checks the `.litertlm` container header/footer metadata for a precompiled NPU
         * subgraph (`TF_LITE_AUX`). Standard CPU/GPU `.litertlm` builds omit `TF_LITE_AUX`,
         * which causes LiteRT's NPU path to silently fall back to slow XNNPACK CPU execution.
         */
        fun hasPrecompiledNpuSection(modelFile: File): Boolean = runCatching {
            val fileLength = modelFile.length()
            if (fileLength <= 0L) return@runCatching false

            val windowBytes = 256 * 1024
            RandomAccessFile(modelFile, "r").use { raf ->
                val headSize = minOf(fileLength, windowBytes.toLong()).toInt()
                val headBytes = ByteArray(headSize)
                raf.seek(0L)
                raf.readFully(headBytes)
                if (String(headBytes, Charsets.ISO_8859_1).contains("tf_lite_aux", ignoreCase = true)) {
                    return@runCatching true
                }

                if (fileLength > windowBytes) {
                    val tailOffset = (fileLength - windowBytes.toLong()).coerceAtLeast(0L)
                    val tailSize = (fileLength - tailOffset).toInt()
                    val tailBytes = ByteArray(tailSize)
                    raf.seek(tailOffset)
                    raf.readFully(tailBytes)
                    if (String(tailBytes, Charsets.ISO_8859_1).contains("tf_lite_aux", ignoreCase = true)) {
                        return@runCatching true
                    }
                }
            }
            false
        }.getOrDefault(false)
    }
}
