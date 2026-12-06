package com.bijoy.digime.services

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.bijoy.digime.DigiMeApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Monitors focused chat input fields ONLY inside user-enabled messaging apps
 * (excluding banking/UPI apps and password fields) and drives [SuggestionOverlayService].
 */
class ChatAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var suggestionsEnabled: Boolean = false

    @Volatile
    private var enabledPackages: Map<String, String> = emptyMap()

    @Volatile
    private var lastOverlayPackage: String? = null

    @Volatile
    private var lastContentWalkUptimeMs: Long = 0L

    private val overlayVisible: Boolean
        get() = InChatSuggestionBridge.isOverlayVisible.value

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = (application as? DigiMeApplication)?.container ?: return
        container.logger.info(TAG, "ChatAccessibilityService connected.")

        InChatSuggestionBridge.insertTextCallback = { text -> insertTextIntoFocusedNode(text) }
        InChatSuggestionBridge.refreshContextCallback = { captureCurrentChatContext() }

        serviceScope.launch {
            container.preferencesRepository.appSettings.collectLatest { settings ->
                suggestionsEnabled = settings.inChatSuggestionsEnabled
                if (!suggestionsEnabled && overlayVisible) {
                    hideOverlay()
                }
            }
        }

        serviceScope.launch {
            container.database.appRuleDao().observeAll().collectLatest { rules ->
                enabledPackages = rules
                    .filter { it.isEnabled && !isSensitiveFinancialPackage(it.packageName) }
                    .associate { it.packageName to it.appName }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!suggestionsEnabled) {
            if (overlayVisible) hideOverlay()
            return
        }

        val eventPackage = event.packageName?.toString().orEmpty()
        if (eventPackage.isBlank()) return

        // Ignore our own overlay / keyboard IME packages when deciding whether to dismiss
        if (eventPackage == packageName || isLikelyKeyboardPackage(eventPackage)) {
            return
        }

        // Strict privacy guard: NEVER inspect banking/UPI apps or non-whitelisted packages
        if (isSensitiveFinancialPackage(eventPackage) || eventPackage !in enabledPackages) {
            if (overlayVisible) hideOverlay()
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            if (overlayVisible) hideOverlay()
            return
        }

        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        ) {
            val nowUptime = SystemClock.uptimeMillis()
            if (nowUptime - lastContentWalkUptimeMs < CONTENT_CHANGE_DEBOUNCE_MS) {
                return
            }
            lastContentWalkUptimeMs = nowUptime
        }

        val contextSnapshot = captureCurrentChatContext(expectedPackage = eventPackage)
        if (contextSnapshot != null) {
            InChatSuggestionBridge.updateContext(contextSnapshot)
            if (!overlayVisible || lastOverlayPackage != eventPackage) {
                showOverlay()
                lastOverlayPackage = eventPackage
            }
        } else if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && overlayVisible) {
            hideOverlay()
        }
    }

    override fun onInterrupt() {
        hideOverlay()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hideOverlay()
        InChatSuggestionBridge.clearCallbacks()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        hideOverlay()
        InChatSuggestionBridge.clearCallbacks()
        serviceScope.cancel()
    }

    private fun captureCurrentChatContext(expectedPackage: String? = null): ActiveChatContext? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg.isBlank() || pkg == packageName) return null
        if (expectedPackage != null && pkg != expectedPackage) return null
        if (isSensitiveFinancialPackage(pkg)) return null
        val appLabel = enabledPackages[pkg] ?: return null

        val focusedInput = findFocusedEditableNode(root) ?: return null

        // Strict password privacy guard
        if (isPasswordField(focusedInput)) {
            if (overlayVisible) hideOverlay()
            return null
        }

        val inputRect = Rect()
        focusedInput.getBoundsInScreen(inputRect)
        val inputText = focusedInput.text?.toString()?.trim().orEmpty()

        val extracted = extractVisibleMessages(
            root = root,
            focusedInputRect = inputRect,
            focusedInputText = inputText,
            appLabel = appLabel
        )

        return ActiveChatContext(
            appPackage = pkg,
            appLabel = appLabel,
            senderTitle = extracted.senderTitle,
            recentMessages = extracted.messages
        )
    }

    private fun insertTextIntoFocusedNode(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg.isBlank() || isSensitiveFinancialPackage(pkg) || pkg !in enabledPackages) {
            return false
        }

        val focused = findFocusedEditableNode(root) ?: return false
        if (isPasswordField(focused)) return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return runCatching {
            focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }.getOrDefault(false)
    }

    private fun findFocusedEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val inputFocused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (inputFocused != null && inputFocused.isEditable && inputFocused.isFocused) {
            return inputFocused
        }

        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_NODE_TRAVERSAL) {
            val node = stack.removeLast()
            visited++
            if (node.isEditable && node.isFocused && node.isVisibleToUser) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.add(it) }
            }
        }
        return null
    }

    private fun isPasswordField(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true
        val variation = node.inputType and InputType.TYPE_MASK_VARIATION
        val cls = node.inputType and InputType.TYPE_MASK_CLASS
        return (cls == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )) || (cls == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
    }

    private fun extractVisibleMessages(
        root: AccessibilityNodeInfo,
        focusedInputRect: Rect,
        focusedInputText: String,
        appLabel: String
    ): ExtractedChatContent {
        val screenHeight = resources.displayMetrics.heightPixels
        val topHeaderCutoff = (screenHeight * 0.14f).toInt()
        val inputTopCutoff = if (focusedInputRect.top > 0) focusedInputRect.top - 8 else (screenHeight * 0.72f).toInt()

        var senderTitle: String? = null
        val messageCandidates = mutableListOf<Pair<Int, String>>()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODE_TRAVERSAL) {
            val node = queue.removeFirst()
            visited++

            if (!node.isVisibleToUser) continue
            if (node.isPassword) continue

            val text = node.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty() && !node.isEditable) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)

                if (bounds.top in 1..topHeaderCutoff && senderTitle == null &&
                    text.length in 2..40 && !isTimestampOrChrome(text)
                ) {
                    senderTitle = text
                } else if (bounds.top in topHeaderCutoff..inputTopCutoff &&
                    !bounds.intersect(focusedInputRect) &&
                    text != focusedInputText &&
                    !isTimestampOrChrome(text) &&
                    !node.className?.toString().orEmpty().contains("Button", ignoreCase = true)
                ) {
                    messageCandidates.add(bounds.top to text)
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        val orderedMessages = messageCandidates
            .sortedBy { it.first }
            .map { it.second }
            .distinct()
            .takeLast(6)

        return ExtractedChatContent(
            senderTitle = senderTitle ?: appLabel,
            messages = orderedMessages
        )
    }

    private fun isTimestampOrChrome(text: String): Boolean {
        if (text.length <= 1) return true
        if (TIMESTAMP_REGEX.matches(text)) return true
        val lower = text.lowercase()
        return lower in IGNORED_UI_LABELS ||
            lower.startsWith("last seen") ||
            lower.startsWith("typing") ||
            lower.startsWith("active ") ||
            lower.endsWith("unread messages") ||
            lower.endsWith("unread message")
    }

    private fun isSensitiveFinancialPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        if (lower in BLOCKED_FINANCIAL_PACKAGES) return true
        return FINANCIAL_KEYWORDS.any { keyword -> lower.contains(keyword) }
    }

    private fun isLikelyKeyboardPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains("gboard") ||
            lower.contains("swiftkey") ||
            lower == "com.android.systemui"
    }

    private fun showOverlay() {
        InChatSuggestionBridge.setOverlayVisible(true)
        (application as? DigiMeApplication)?.container?.logger?.debug(
            TAG,
            "Showing suggestion overlay for ${InChatSuggestionBridge.activeContext.value?.appLabel ?: "chat"}."
        )
        runCatching {
            startService(Intent(this, SuggestionOverlayService::class.java))
        }
    }

    private fun hideOverlay() {
        InChatSuggestionBridge.setOverlayVisible(false)
        lastOverlayPackage = null
        InChatSuggestionBridge.updateContext(null)
        runCatching {
            stopService(Intent(this, SuggestionOverlayService::class.java))
        }
    }

    private data class ExtractedChatContent(
        val senderTitle: String,
        val messages: List<String>
    )

    private companion object {
        const val TAG = "ChatAccessibility"
        const val MAX_NODE_TRAVERSAL = 280
        const val CONTENT_CHANGE_DEBOUNCE_MS = 250L

        val TIMESTAMP_REGEX = Regex(
            """^(\d{1,2}:\d{2}(\s?[aApP][mM])?|\d{1,2}/\d{1,2}(/\d{2,4})?|today|yesterday)$""",
            RegexOption.IGNORE_CASE
        )

        val IGNORED_UI_LABELS = setOf(
            "message", "type a message", "send", "search", "online",
            "delivered", "read", "seen", "sent", "call", "video call",
            "reply", "forward", "copy", "delete", "attach", "camera",
            "voice message", "ok", "cancel", "chat", "compose"
        )

        val BLOCKED_FINANCIAL_PACKAGES = setOf(
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.phonepe.app",                        // PhonePe
            "net.one97.paytm",                        // Paytm
            "in.org.npci.upiapp",                     // BHIM UPI
            "com.dreamplug.androidapp",               // CRED
            "com.sbi.lotusintouch",                   // YONO SBI
            "com.snapwork.hdfc",                      // HDFC Bank
            "com.csam.icici.bank.imobile",            // iMobile ICICI
            "com.axis.mobile",                        // Axis Mobile
            "com.msf.kbank.mobile",                   // Kotak
            "com.paypal.android.p2pmobile"            // PayPal
        )

        val FINANCIAL_KEYWORDS = listOf(
            ".bank", "banking", ".upi", "wallet", "paisa", "paytm", "phonepe", "authenticator"
        )
    }
}
