package com.bijoy.digime.domain.prompt

import com.bijoy.digime.ai.LlmInferenceConfig
import com.bijoy.digime.ai.LocalLlmEngine
import com.bijoy.digime.data.local.entity.ContactOverrideEntity
import com.bijoy.digime.data.local.entity.ConversationMemoryEntity
import com.bijoy.digime.data.local.entity.PersonaFactEntity
import com.bijoy.digime.domain.model.OwnerProfile

data class CompiledPrompt(
    val systemPrompt: String,
    val userPrompt: String,
    val estimatedTokens: Int
)

data class SuggestionsResult(
    val suggestions: List<String>,
    val rawOutput: String,
    val durationMillis: Long,
    val backendUsed: String,
    val modelName: String
)

/**
 * Token-efficient prompt compiler tuned for small 0.6B–2B on-device models (Gemma / Qwen).
 * Keeps total compiled prompts strictly under 450 tokens while preserving owner identity,
 * availability, per-contact tone overrides, relevant facts, and up to 6 conversation turns.
 */
class SystemPromptBuilder {

    fun buildReplyPrompt(
        ownerProfile: OwnerProfile,
        incomingMessage: String,
        senderName: String,
        contactOverride: ContactOverrideEntity? = null,
        facts: List<PersonaFactEntity> = emptyList(),
        recentTurns: List<ConversationMemoryEntity> = emptyList(),
        discloseAiReply: Boolean = false
    ): CompiledPrompt {
        val systemPrompt = buildSystemSection(
            ownerProfile = ownerProfile,
            contactOverride = contactOverride,
            facts = selectRelevantFacts(facts, incomingMessage, maxFacts = 5),
            incomingMessage = incomingMessage,
            discloseAiReply = discloseAiReply,
            isSuggestionMode = false
        )

        val remainingBudgetChars = (MAX_TOTAL_CHARS - systemPrompt.length).coerceAtLeast(220)
        val userPrompt = buildUserSection(
            senderName = senderName,
            incomingMessage = incomingMessage,
            recentTurns = recentTurns.takeLast(MAX_MEMORY_TURNS),
            maxChars = remainingBudgetChars,
            isSuggestionMode = false
        )

        return CompiledPrompt(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            estimatedTokens = estimateTokens(systemPrompt) + estimateTokens(userPrompt)
        )
    }

    fun buildSuggestionsPrompt(
        ownerProfile: OwnerProfile,
        incomingMessage: String,
        senderName: String,
        contactOverride: ContactOverrideEntity? = null,
        facts: List<PersonaFactEntity> = emptyList(),
        recentTurns: List<ConversationMemoryEntity> = emptyList(),
        discloseAiReply: Boolean = false
    ): CompiledPrompt {
        val systemPrompt = buildSystemSection(
            ownerProfile = ownerProfile,
            contactOverride = contactOverride,
            facts = selectRelevantFacts(facts, incomingMessage, maxFacts = 4),
            incomingMessage = incomingMessage,
            discloseAiReply = discloseAiReply,
            isSuggestionMode = true
        )

        val remainingBudgetChars = (MAX_TOTAL_CHARS - systemPrompt.length).coerceAtLeast(220)
        val userPrompt = buildUserSection(
            senderName = senderName,
            incomingMessage = incomingMessage,
            recentTurns = recentTurns.takeLast(MAX_MEMORY_TURNS),
            maxChars = remainingBudgetChars,
            isSuggestionMode = true
        )

        return CompiledPrompt(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            estimatedTokens = estimateTokens(systemPrompt) + estimateTokens(userPrompt)
        )
    }

    /**
     * Generates 3 short reply options (1 casual, 1 polite, 1 quick/short) separated by `|||`
     * for the keyboard assistant using [LocalLlmEngine].
     */
    suspend fun generateSuggestions(
        llmEngine: LocalLlmEngine,
        modelPath: String,
        ownerProfile: OwnerProfile,
        incomingMessage: String,
        senderName: String,
        contactOverride: ContactOverrideEntity? = null,
        facts: List<PersonaFactEntity> = emptyList(),
        recentTurns: List<ConversationMemoryEntity> = emptyList(),
        discloseAiReply: Boolean = false,
        config: LlmInferenceConfig = LlmInferenceConfig()
    ): Result<SuggestionsResult> {
        val compiled = buildSuggestionsPrompt(
            ownerProfile = ownerProfile,
            incomingMessage = incomingMessage,
            senderName = senderName,
            contactOverride = contactOverride,
            facts = facts,
            recentTurns = recentTurns,
            discloseAiReply = discloseAiReply
        )

        return llmEngine.generateReplyDetailed(
            modelPath = modelPath,
            systemPrompt = compiled.systemPrompt,
            userPrompt = compiled.userPrompt,
            config = config.copy(maxTokens = maxOf(config.maxTokens, 96))
        ).map { gen ->
            SuggestionsResult(
                suggestions = parseSuggestions(gen.replyText),
                rawOutput = gen.replyText,
                durationMillis = gen.durationMillis,
                backendUsed = gen.backendUsed,
                modelName = gen.modelName
            )
        }
    }

    fun findMatchingOverride(
        overrides: List<ContactOverrideEntity>,
        senderName: String,
        senderKey: String = ""
    ): ContactOverrideEntity? {
        val normalizedName = senderName.trim().lowercase()
        val normalizedKey = senderKey.trim().lowercase()
        val digitsKey = normalizePhoneDigits(senderKey.ifBlank { senderName })

        return overrides.firstOrNull { override ->
            val idLower = override.contactIdentifier.trim().lowercase()
            val nameLower = override.displayName.trim().lowercase()
            val idDigits = normalizePhoneDigits(override.contactIdentifier)

            (normalizedKey.isNotEmpty() && (idLower == normalizedKey || nameLower == normalizedKey)) ||
                (normalizedName.isNotEmpty() && (idLower == normalizedName || nameLower == normalizedName)) ||
                (digitsKey.length >= 7 && idDigits.length >= 7 &&
                    (digitsKey.endsWith(idDigits) || idDigits.endsWith(digitsKey)))
        }
    }

    fun parseSuggestions(rawOutput: String): List<String> {
        val parts = rawOutput
            .replace("\r\n", "\n")
            .split("|||")
            .map { cleanSingleReply(it) }
            .filter { it.isNotBlank() }

        if (parts.size >= 2) {
            return parts.take(3)
        }

        // Fallback if a tiny model used newlines instead of |||
        return rawOutput
            .lines()
            .map { cleanSingleReply(it) }
            .filter { it.isNotBlank() }
            .take(3)
    }

    fun cleanSingleReply(raw: String): String {
        return raw.trim()
            .removePrefix("1.").removePrefix("2.").removePrefix("3.")
            .removePrefix("-").removePrefix("*")
            .trim()
            .trim('"', '\'', '“', '”')
            .trim()
    }

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        // ~3.6 chars per token is a safe conservative estimate for English/Bengali/Hinglish
        return ((text.length + 3) / 3.6).toInt().coerceAtLeast(1)
    }

    private fun buildSystemSection(
        ownerProfile: OwnerProfile,
        contactOverride: ContactOverrideEntity?,
        facts: List<PersonaFactEntity>,
        incomingMessage: String,
        discloseAiReply: Boolean,
        isSuggestionMode: Boolean
    ): String {
        val ownerName = ownerProfile.displayName.trim().ifBlank { "the phone owner" }
        val nickPart = ownerProfile.nickname.trim().takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()

        val headerSection = buildString {
            append("Reply as $ownerName$nickPart.")
            ownerProfile.shortBio.trim().takeIf { it.isNotBlank() }?.let {
                append(" Bio: ${it.take(90)}.")
            }
            appendLine()

            val status = ownerProfile.currentStatus.trim().ifBlank { "Available" }
            appendLine("Status: ${status.take(70)}.")

            val toneText = contactOverride?.toneOverride?.takeIf { it.isNotBlank() }
                ?: ownerProfile.writingTone.promptHint
            val emojiRule = if (ownerProfile.useEmojis) "Light emojis ok." else "No emojis."
            val lenRule = "Max ${ownerProfile.maxReplySentences.coerceIn(1, 2)} short sentence(s)."
            appendLine("Style: $toneText. $emojiRule $lenRule")

            val langList = ownerProfile.preferredLanguages.takeIf { it.isNotEmpty() }?.joinToString("/") ?: "English"
            val langRule = if (ownerProfile.matchSenderLanguage) {
                "Languages: $langList. Always match the sender's language."
            } else {
                "Language: $langList."
            }
            appendLine(langRule)

            if (contactOverride != null) {
                val rel = contactOverride.relationship.trim().takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                val instr = contactOverride.customInstruction.trim().take(100)
                append("Contact: ${contactOverride.displayName.ifBlank { contactOverride.contactIdentifier }}$rel.")
                if (instr.isNotBlank()) append(" Rule: $instr.")
                appendLine()
            }

            if (facts.isNotEmpty()) {
                append("Facts: ")
                appendLine(
                    facts.joinToString("; ") { "${it.factKey.trim()}=${it.factValue.trim().take(70)}" }
                )
            }
        }

        val identityRule = if (discloseAiReply) {
            "Briefly note this is an auto-reply on behalf of $ownerName."
        } else {
            "Never say you are an AI or assistant."
        }

        val footerRule = if (isSuggestionMode) {
            "Return EXACTLY 3 short reply options separated by ||| in order: " +
                "casual ||| polite ||| quick/short. Output ONLY the 3 replies separated by |||, " +
                "no numbering, no quotes, no preamble. $identityRule"
        } else {
            "Output ONLY the message text. No quotes, no preamble like 'Sure, here is a reply:', " +
                "no disclaimers. $identityRule"
        }

        val memoryBudget = (MAX_SYSTEM_CHARS - headerSection.length - footerRule.length - 12)
            .coerceIn(0, MAX_MEMORY_PROMPT_CHARS)
        val memoryLine = if (ownerProfile.memorySummary.isNotBlank() && memoryBudget >= 40) {
            val compacted = compactMemorySummary(
                rawSummary = ownerProfile.memorySummary,
                incomingMessage = incomingMessage,
                maxChars = memoryBudget
            )
            if (compacted.isNotBlank()) "Memory: $compacted\n" else ""
        } else {
            ""
        }

        return (headerSection + memoryLine + footerRule).trim().take(MAX_SYSTEM_CHARS)
    }

    private fun compactMemorySummary(
        rawSummary: String,
        incomingMessage: String,
        maxChars: Int
    ): String {
        if (maxChars <= 0) return ""
        val lines = rawSummary
            .replace("\r\n", "\n")
            .lines()
            .map { line ->
                line.trim()
                    .removePrefix("•")
                    .removePrefix("-")
                    .removePrefix("*")
                    .trim()
            }
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) return ""

        val joined = lines.joinToString("; ")
        if (joined.length <= maxChars) return joined

        val queryTokens = incomingMessage
            .lowercase()
            .split(Regex("[^a-z0-9\\u0980-\\u09FF]+"))
            .filter { it.length >= 3 }
            .toSet()

        val candidates = lines.flatMapIndexed { lineIdx, line ->
            line.split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .mapIndexed { partIdx, part ->
                    val lower = part.lowercase()
                    val hits = if (queryTokens.isEmpty()) 0 else queryTokens.count { lower.contains(it) }
                    val introBonus = if (lineIdx == 0 && partIdx == 0) 5 else 0
                    Triple(lineIdx * 100 + partIdx, (hits * 10) + introBonus, part)
                }
        }

        val selected = mutableListOf<Pair<Int, String>>()
        var used = 0
        for ((order, _, part) in candidates.sortedByDescending { it.second }) {
            val extra = if (selected.isEmpty()) part.length else part.length + 2
            if (used + extra <= maxChars) {
                selected.add(order to part)
                used += extra
            } else if (selected.isEmpty()) {
                selected.add(order to part.take(maxChars))
                break
            }
        }

        return selected
            .sortedBy { it.first }
            .joinToString("; ") { it.second }
            .take(maxChars)
    }

    private fun buildUserSection(
        senderName: String,
        incomingMessage: String,
        recentTurns: List<ConversationMemoryEntity>,
        maxChars: Int,
        isSuggestionMode: Boolean
    ): String {
        val sender = senderName.trim().ifBlank { "Sender" }
        val latestBlock = buildString {
            appendLine("$sender: ${incomingMessage.trim().take(260)}")
            append(if (isSuggestionMode) "3 replies (|||):" else "Reply:")
        }

        if (recentTurns.isEmpty()) return latestBlock

        val historyBudget = (maxChars - latestBlock.length - 16).coerceAtLeast(0)
        if (historyBudget < 40) return latestBlock

        val keptLines = mutableListOf<String>()
        var used = 0
        for (turn in recentTurns.asReversed()) {
            val speaker = if (turn.isFromOwner) "Me" else sender
            val line = "$speaker: ${turn.messageText.trim().take(100)}"
            if (used + line.length + 1 > historyBudget) break
            keptLines.add(line)
            used += line.length + 1
        }

        if (keptLines.isEmpty()) return latestBlock

        return buildString {
            appendLine("Recent:")
            keptLines.asReversed().forEach { appendLine(it) }
            append(latestBlock)
        }
    }

    private fun selectRelevantFacts(
        facts: List<PersonaFactEntity>,
        incomingMessage: String,
        maxFacts: Int
    ): List<PersonaFactEntity> {
        val enabled = facts.filter { it.isEnabled && it.factKey.isNotBlank() && it.factValue.isNotBlank() }
        if (enabled.size <= maxFacts) return enabled.sortedByDescending { it.priority }

        val queryTokens = incomingMessage
            .lowercase()
            .split(Regex("[^a-z0-9\\u0980-\\u09FF]+"))
            .filter { it.length >= 3 }
            .toSet()

        return enabled
            .sortedByDescending { fact ->
                val haystack = "${fact.factKey} ${fact.factValue}".lowercase()
                val matches = queryTokens.count { token -> haystack.contains(token) }
                (matches * 10) + fact.priority
            }
            .take(maxFacts)
    }

    private fun normalizePhoneDigits(value: String): String =
        value.filter { it.isDigit() }

    companion object {
        private const val MAX_MEMORY_TURNS = 6
        private const val MAX_MEMORY_PROMPT_CHARS = 380
        private const val MAX_SYSTEM_CHARS = 1080
        private const val MAX_TOTAL_CHARS = 1580 // ~438 tokens (< 450 token budget)
    }
}
