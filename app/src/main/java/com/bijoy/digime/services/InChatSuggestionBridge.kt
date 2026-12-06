package com.bijoy.digime.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveChatContext(
    val appPackage: String,
    val appLabel: String,
    val senderTitle: String,
    val recentMessages: List<String>,
    val timestampMillis: Long = System.currentTimeMillis()
) {
    val threadFingerprint: String
        get() = "$appPackage|${senderTitle.lowercase()}"
}

/**
 * Lightweight process-local bridge connecting [ChatAccessibilityService] and
 * [SuggestionOverlayService] without leaking AccessibilityNodeInfo references.
 */
object InChatSuggestionBridge {

    private val _activeContext = MutableStateFlow<ActiveChatContext?>(null)
    val activeContext: StateFlow<ActiveChatContext?> = _activeContext.asStateFlow()

    private val _isOverlayVisible = MutableStateFlow(false)
    val isOverlayVisible: StateFlow<Boolean> = _isOverlayVisible.asStateFlow()

    @Volatile
    var insertTextCallback: ((String) -> Boolean)? = null

    @Volatile
    var refreshContextCallback: (() -> ActiveChatContext?)? = null

    fun updateContext(context: ActiveChatContext?) {
        _activeContext.value = context
    }

    fun setOverlayVisible(visible: Boolean) {
        _isOverlayVisible.value = visible
    }

    fun requestFreshContext(): ActiveChatContext? {
        return refreshContextCallback?.invoke() ?: _activeContext.value
    }

    fun insertTextIntoFocusedInput(text: String): Boolean {
        return insertTextCallback?.invoke(text) == true
    }

    fun clearCallbacks() {
        insertTextCallback = null
        refreshContextCallback = null
        _activeContext.value = null
        _isOverlayVisible.value = false
    }
}
