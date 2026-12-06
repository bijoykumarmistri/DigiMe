package com.bijoy.digime.ai

import com.bijoy.digime.domain.model.ModelStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction over the on-device LLM inference engine (LiteRT-LM).
 */
interface LlmEngine {
    val status: StateFlow<ModelStatus>

    suspend fun initialize(modelPath: String, useGpu: Boolean = true)
    suspend fun generateReply(systemPrompt: String, userPrompt: String): Result<String>
    suspend fun unload()
}
