package com.bijoy.digime.domain.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class WritingTone(val label: String, val promptHint: String) {
    CASUAL("Casual", "casual, warm, and natural"),
    POLITE("Polite", "polite, respectful, and friendly"),
    SHORT_DIRECT("Short & Direct", "very brief, crisp, and direct"),
    PROFESSIONAL("Professional", "professional, clear, and courteous")
}

enum class ContactFilterMode(val label: String, val description: String) {
    ALL_EXCEPT_BLACKLIST(
        "All except Blacklist",
        "Auto-reply to everyone except contacts you block"
    ),
    ONLY_WHITELIST(
        "Only Whitelist",
        "Auto-reply strictly to contacts in your Whitelist"
    )
}

enum class ContactListType(val label: String) {
    WHITELIST("Whitelist"),
    BLACKLIST("Blacklist")
}

enum class ReplyChannel(val displayName: String) {
    NOTIFICATION("Notification"),
    SMS("SMS (Offline)"),
    ACCESSIBILITY("Accessibility"),
    OVERLAY("Overlay")
}

enum class ReplyStatus(val displayName: String) {
    SENT("Sent"),
    DRAFTED("Drafted"),
    SKIPPED("Skipped"),
    FAILED("Failed")
}

enum class EngineState(val label: String) {
    UNLOADED("Unloaded"),
    LOADING("Loading"),
    READY("Ready"),
    GENERATING("Generating"),
    ERROR("Error")
}

enum class ModelFamily(val tag: String) {
    GEMMA("Gemma"),
    QWEN("Qwen"),
    SMOLLM("SmolLM"),
    OTHER("LiteRT-LM");

    companion object {
        fun detectFromFileName(fileName: String): ModelFamily {
            val lower = fileName.lowercase()
            return when {
                lower.contains("gemma") -> GEMMA
                lower.contains("qwen") -> QWEN
                lower.contains("smollm") -> SMOLLM
                else -> OTHER
            }
        }
    }
}

data class CatalogModel(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeLabel: String,
    val minRamLabel: String,
    val family: ModelFamily,
    val backendNote: String,
    val description: String,
    val isRecommended: Boolean = false
)

data class InstalledModel(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val family: ModelFamily,
    val lastModifiedMillis: Long
)

sealed interface ModelStatus {
    data object NotConfigured : ModelStatus
    data class Loading(val modelName: String) : ModelStatus
    data class Ready(
        val modelName: String,
        val backend: String = "CPU"
    ) : ModelStatus
    data class Generating(
        val modelName: String,
        val backend: String = "CPU"
    ) : ModelStatus
    data class Error(val message: String) : ModelStatus
}

data class PermissionReadiness(
    val notificationListenerEnabled: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val smsPermissionsGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val supportsDirectSms: Boolean = false,
    val supportsAccessibilityOverlay: Boolean = false
) {
    val grantedCount: Int
        get() = buildList {
            add(notificationListenerEnabled)
            add(postNotificationsGranted)
            if (supportsDirectSms) add(smsPermissionsGranted)
            if (supportsAccessibilityOverlay) {
                add(overlayGranted)
                add(accessibilityEnabled)
            }
        }.count { it }

    val totalCount: Int
        get() = 2 +
            (if (supportsDirectSms) 1 else 0) +
            (if (supportsAccessibilityOverlay) 2 else 0)

    val isCoreReady: Boolean
        get() = notificationListenerEnabled && postNotificationsGranted
}

data class OwnerProfile(
    val displayName: String = "",
    val nickname: String = "",
    val shortBio: String = "",
    val memorySummary: String = "",
    val currentStatus: String = "Available",
    val preferredLanguages: List<String> = listOf("English", "Bengali", "Hinglish"),
    val matchSenderLanguage: Boolean = true,
    val writingTone: WritingTone = WritingTone.CASUAL,
    val useEmojis: Boolean = false,
    val maxReplySentences: Int = 2
) {
    companion object {
        const val MAX_MEMORY_SUMMARY_CHARS = 2_500

        val STATUS_PRESETS = listOf(
            "Available",
            "Busy studying/working",
            "Driving",
            "Sleeping — will call back later"
        )

        val LANGUAGE_OPTIONS = listOf(
            "English",
            "Bengali",
            "Hinglish",
            "Hindi"
        )
    }
}

data class AppSettings(
    val masterEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val activeModelPath: String = "",
    val activeModelName: String = "",
    val useNpuBackend: Boolean = false,
    val useGpuBackend: Boolean = true,
    val maxTokens: Int = 128,
    val temperature: Float = 0.6f,
    val topK: Int = 40,
    val idleTimeoutMinutes: Int = 3,
    val discloseAiReply: Boolean = false,
    val ignoreGroupChats: Boolean = true,
    val replyOnlyWhenScreenLockedOrOff: Boolean = false,
    val cooldownSeconds: Int = 15,
    val contactFilterMode: ContactFilterMode = ContactFilterMode.ALL_EXCEPT_BLACKLIST,
    val smsAutoReplyEnabled: Boolean = false,
    val smsOtpSpamFilterEnabled: Boolean = true,
    val dailySmsCap: Int = 30,
    val smsSentTodayCount: Int = 0,
    val inChatSuggestionsEnabled: Boolean = false,
    val autoSuggestOnOpen: Boolean = false
)
