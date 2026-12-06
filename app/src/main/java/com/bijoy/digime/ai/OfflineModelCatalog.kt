package com.bijoy.digime.ai

import com.bijoy.digime.domain.model.CatalogModel
import com.bijoy.digime.domain.model.ModelFamily

/**
 * Curated list of public, ungated LiteRT-LM (.litertlm) models from Hugging Face litert-community
 * that users can download directly on-device into filesDir/models/.
 */
object OfflineModelCatalog {
    val MODELS: List<CatalogModel> = listOf(
        CatalogModel(
            id = "qwen3_0_6b_4bit",
            displayName = "Qwen3 0.6B (Fast 4-bit)",
            fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm?download=true",
            sizeLabel = "343 MB",
            minRamLabel = "3 GB+ RAM",
            family = ModelFamily.QWEN,
            backendNote = "CPU & GPU",
            description = "Smallest and fastest option. Ideal for instant offline auto-replies on most phones.",
            isRecommended = true
        ),
        CatalogModel(
            id = "qwen3_0_6b_int8",
            displayName = "Qwen3 0.6B (Standard INT8)",
            fileName = "Qwen3-0.6B.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm?download=true",
            sizeLabel = "614 MB",
            minRamLabel = "4 GB+ RAM",
            family = ModelFamily.QWEN,
            backendNote = "CPU & GPU",
            description = "Higher precision 0.6B model for cleaner phrasing while remaining fast and lightweight."
        ),
        CatalogModel(
            id = "qwen3_1_7b_4bit",
            displayName = "Qwen3 1.7B (Balanced 4-bit)",
            fileName = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm?download=true",
            sizeLabel = "977 MB",
            minRamLabel = "6 GB+ RAM",
            family = ModelFamily.QWEN,
            backendNote = "CPU & GPU",
            description = "Best balance of speed, natural tone, and multilingual replies under 1 GB.",
            isRecommended = true
        ),
        CatalogModel(
            id = "qwen25_1_5b_int8",
            displayName = "Qwen2.5 1.5B Instruct (INT8)",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm?download=true",
            sizeLabel = "1.60 GB",
            minRamLabel = "6 GB+ RAM",
            family = ModelFamily.QWEN,
            backendNote = "CPU & GPU",
            description = "Strong instruction following and multi-turn conversation context (4K window)."
        ),
        CatalogModel(
            id = "smollm2_1_7b_int8",
            displayName = "SmolLM2 1.7B Instruct",
            fileName = "SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM2-1.7B-Instruct/resolve/main/SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm?download=true",
            sizeLabel = "1.73 GB",
            minRamLabel = "6 GB+ RAM",
            family = ModelFamily.SMOLLM,
            backendNote = "CPU & GPU",
            description = "Compact Hugging Face SmolLM2 model tuned for crisp, direct English replies."
        ),
        CatalogModel(
            id = "gemma_4_e2b_it",
            displayName = "Gemma 4 E2B IT (2B Quality)",
            fileName = "gemma-4-E2B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm?download=true",
            sizeLabel = "2.59 GB",
            minRamLabel = "8 GB+ RAM",
            family = ModelFamily.GEMMA,
            backendNote = "CPU & GPU",
            description = "High-quality Google Gemma model with strong persona adherence for flagship devices."
        ),
        CatalogModel(
            id = "gemma_4_e4b_it",
            displayName = "Gemma 4 E4B IT (4B Quality)",
            fileName = "gemma-4-E4B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm?download=true",
            sizeLabel = "3.66 GB",
            minRamLabel = "12 GB+ RAM",
            family = ModelFamily.GEMMA,
            backendNote = "CPU & GPU",
            description = "Larger 4B-effective Google Gemma 4 model for higher reasoning quality and natural replies on high-RAM phones."
        ),
        CatalogModel(
            id = "gemma_4_e2b_it_v3_qualcomm_sm8550_npu",
            displayName = "Gemma 4 E2B IT v3 (Qualcomm NPU)",
            fileName = "gemma-4-E2B-it-v3_Qualcomm_SM8550.litertlm",
            downloadUrl = "https://huggingface.co/Fertroll10/gemma-4-E2B-it-litert-lm-npu/resolve/main/gemma-4-E2B-it-v3_Qualcomm_SM8550.litertlm?download=true",
            sizeLabel = "3.16 GB",
            minRamLabel = "8 GB+ RAM",
            family = ModelFamily.GEMMA,
            backendNote = "Hexagon V73 NPU",
            description = "Community AOT-compiled build for Snapdragon Hexagon V73 NPU (SM8550 / 7s Gen 2, 4K context). Requires Prefer NPU Backend enabled."
        )
    )
}
