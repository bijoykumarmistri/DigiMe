package com.bijoy.digime.ui.screens.persona

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bijoy.digime.AppContainer
import com.bijoy.digime.data.local.entity.ContactOverrideEntity
import com.bijoy.digime.data.local.entity.PersonaFactEntity
import com.bijoy.digime.domain.model.OwnerProfile
import com.bijoy.digime.domain.model.WritingTone
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PersonaUiState(
    val ownerProfile: OwnerProfile = OwnerProfile(),
    val discloseAiReply: Boolean = false,
    val facts: List<PersonaFactEntity> = emptyList(),
    val contactOverrides: List<ContactOverrideEntity> = emptyList(),
    val promptPreview: String = "",
    val estimatedPromptTokens: Int = 0
)

class PersonaViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    val uiState: StateFlow<PersonaUiState> = combine(
        appContainer.preferencesRepository.ownerProfile,
        appContainer.preferencesRepository.appSettings,
        appContainer.database.personaFactDao().observeAllFacts(),
        appContainer.database.contactOverrideDao().observeAll()
    ) { profile, settings, facts, overrides ->
        val compiled = appContainer.promptBuilder.buildReplyPrompt(
            ownerProfile = profile,
            incomingMessage = "Hey, are you free right now?",
            senderName = overrides.firstOrNull()?.displayName ?: "Friend",
            contactOverride = overrides.firstOrNull(),
            facts = facts,
            discloseAiReply = settings.discloseAiReply
        )
        PersonaUiState(
            ownerProfile = profile,
            discloseAiReply = settings.discloseAiReply,
            facts = facts,
            contactOverrides = overrides,
            promptPreview = compiled.systemPrompt,
            estimatedPromptTokens = compiled.estimatedTokens
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PersonaUiState()
    )

    fun saveBasicProfile(displayName: String, nickname: String, shortBio: String) {
        viewModelScope.launch {
            val current = appContainer.preferencesRepository.ownerProfile.first()
            appContainer.preferencesRepository.updateOwnerProfile(
                current.copy(
                    displayName = displayName.trim(),
                    nickname = nickname.trim(),
                    shortBio = shortBio.trim()
                )
            )
            appContainer.logger.info("Persona", "Updated basic owner profile.")
        }
    }

    fun setCurrentStatus(status: String) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setOwnerStatus(status)
            appContainer.logger.info("Persona", "Owner status set to: $status")
        }
    }

    fun setMemorySummary(summary: String) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setMemorySummary(summary)
            val charCount = summary.trim().length
            appContainer.logger.info(
                "Persona",
                if (charCount == 0) "Cleared AI memory summary." else "Saved AI memory summary ($charCount chars)."
            )
        }
    }

    fun clearMemorySummary() {
        setMemorySummary("")
    }

    fun togglePreferredLanguage(language: String) {
        viewModelScope.launch {
            val current = appContainer.preferencesRepository.ownerProfile.first().preferredLanguages
            val updated = if (current.contains(language)) {
                (current - language).ifEmpty { listOf("English") }
            } else {
                current + language
            }
            appContainer.preferencesRepository.setPreferredLanguages(updated)
        }
    }

    fun setMatchSenderLanguage(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setMatchSenderLanguage(enabled)
        }
    }

    fun setWritingTone(tone: WritingTone) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setWritingTone(tone)
        }
    }

    fun setUseEmojis(enabled: Boolean) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setUseEmojis(enabled)
        }
    }

    fun setMaxReplySentences(sentences: Int) {
        viewModelScope.launch {
            appContainer.preferencesRepository.setMaxReplySentences(sentences)
        }
    }

    fun upsertFact(id: Long = 0L, factKey: String, factValue: String, isEnabled: Boolean = true) {
        val cleanKey = factKey.trim()
        val cleanVal = factValue.trim()
        if (cleanKey.isBlank() || cleanVal.isBlank()) return
        viewModelScope.launch {
            appContainer.database.personaFactDao().upsert(
                PersonaFactEntity(
                    id = id,
                    factKey = cleanKey,
                    factValue = cleanVal,
                    isEnabled = isEnabled,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            appContainer.logger.info("Persona", "Saved knowledge fact: $cleanKey")
        }
    }

    fun toggleFact(fact: PersonaFactEntity, enabled: Boolean) {
        viewModelScope.launch {
            appContainer.database.personaFactDao().upsert(
                fact.copy(isEnabled = enabled, updatedAtMillis = System.currentTimeMillis())
            )
        }
    }

    fun deleteFact(fact: PersonaFactEntity) {
        viewModelScope.launch {
            appContainer.database.personaFactDao().delete(fact)
            appContainer.logger.info("Persona", "Deleted knowledge fact: ${fact.factKey}")
        }
    }

    fun upsertContactOverride(
        id: Long = 0L,
        contactIdentifier: String,
        displayName: String,
        relationship: String,
        toneOverride: String,
        customInstruction: String
    ) {
        val cleanId = contactIdentifier.trim()
        if (cleanId.isBlank()) return
        viewModelScope.launch {
            appContainer.database.contactOverrideDao().upsert(
                ContactOverrideEntity(
                    id = id,
                    contactIdentifier = cleanId,
                    displayName = displayName.trim().ifBlank { cleanId },
                    relationship = relationship.trim(),
                    toneOverride = toneOverride.trim(),
                    customInstruction = customInstruction.trim(),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            appContainer.logger.info("Persona", "Saved contact override for: $cleanId")
        }
    }

    fun deleteContactOverride(override: ContactOverrideEntity) {
        viewModelScope.launch {
            appContainer.database.contactOverrideDao().delete(override)
            appContainer.logger.info("Persona", "Deleted contact override: ${override.displayName}")
        }
    }

    class Factory(private val appContainer: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PersonaViewModel(appContainer) as T
        }
    }
}
