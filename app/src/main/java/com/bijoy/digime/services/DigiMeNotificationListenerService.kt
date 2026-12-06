package com.bijoy.digime.services

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.bijoy.digime.AppContainer
import com.bijoy.digime.DigiMeApplication
import com.bijoy.digime.R
import com.bijoy.digime.ai.LlmInferenceConfig
import com.bijoy.digime.data.local.entity.ChatMessageEntity
import com.bijoy.digime.data.local.entity.ContactRuleEntity
import com.bijoy.digime.data.local.entity.ReplyLogEntity
import com.bijoy.digime.domain.model.ContactFilterMode
import com.bijoy.digime.domain.model.ContactListType
import com.bijoy.digime.domain.model.OwnerProfile
import com.bijoy.digime.domain.model.ReplyChannel
import com.bijoy.digime.domain.model.ReplyStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Automatic notification-based messaging auto-replier powered by offline LiteRT-LM.
 */
class DigiMeNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Anti-loop & deduplication caches
    private val processedFingerprints = ConcurrentHashMap<String, Long>()
    private val senderCooldownTimestamps = ConcurrentHashMap<String, Long>()
    private val recentSentEchoGuard = ConcurrentHashMap<String, Pair<String, Long>>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        ensureStatusNotificationChannel()
        appContainer()?.logger?.info(TAG, "NotificationListenerService connected and ready.")
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelGeneratingNotification()
        processedFingerprints.clear()
        senderCooldownTimestamps.clear()
        recentSentEchoGuard.clear()
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val container = appContainer() ?: return

        // 1. Fast synchronous pre-filters before launching a coroutine
        val appPackage = sbn.packageName ?: return
        if (appPackage == packageName) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        serviceScope.launch {
            handlePostedNotification(container, sbn, appPackage, notification)
        }
    }

    private suspend fun handlePostedNotification(
        container: AppContainer,
        sbn: StatusBarNotification,
        appPackage: String,
        notification: Notification
    ) {
        val logger = container.logger
        val settings = container.preferencesRepository.appSettings.first()

        // Guard 1: Master Switch
        if (!settings.masterEnabled) return

        // Guard 2: App Toggle in Rules
        val appRule = container.database.appRuleDao().getByPackage(appPackage)
        if (appRule == null || !appRule.isEnabled) return

        // Guard 3: Active model must be configured
        if (settings.activeModelPath.isBlank()) {
            logger.warn(TAG, "Skipped reply for ${appRule.appName}: no .litertlm model selected.")
            return
        }

        // Guard 4: Screen locked / off only toggle
        if (settings.replyOnlyWhenScreenLockedOrOff && !isScreenLockedOrOff()) {
            logger.debug(TAG, "Skipped ${appRule.appName}: screen is unlocked and active.")
            return
        }

        // Guard 5: Find inline Reply action with RemoteInput
        val replyActionPair = findInlineReplyAction(notification)
        if (replyActionPair == null) {
            logger.info(
                TAG,
                "Skipped ${appRule.appName} notification: no inline RemoteInput reply action found."
            )
            return
        }
        val (replyAction, remoteInput) = replyActionPair

        // Guard 6: Parse sender, message text, conversation title, and MessagingStyle
        val ownerProfile = container.preferencesRepository.ownerProfile.first()
        val parsed = parseNotificationContent(notification, ownerProfile) ?: return

        if (parsed.isOwnMessage) {
            logger.debug(TAG, "Ignored own message echo in ${appRule.appName}.")
            return
        }

        if (parsed.messageText.isBlank()) return

        // Guard 7: Group chat toggle
        if (settings.ignoreGroupChats && parsed.isGroupChat) {
            logger.info(TAG, "Skipped group chat in ${appRule.appName} (${parsed.conversationTitle ?: parsed.senderName}).")
            return
        }

        val senderKey = parsed.senderKey
        val threadKey = "$appPackage|$senderKey"
        val now = System.currentTimeMillis()

        // Guard 8: Deduplicate notification key + timestamp + message content
        val fingerprint = "${sbn.key}|${sbn.postTime}|${parsed.messageText.hashCode()}"
        pruneOldEntries(processedFingerprints, now, DEDUP_WINDOW_MS)
        if (processedFingerprints.putIfAbsent(fingerprint, now) != null) {
            logger.debug(TAG, "Ignored duplicate notification fingerprint for ${parsed.senderName}.")
            return
        }

        val cooldownMs = settings.cooldownSeconds * 1000L
        pruneCooldownAndEchoCaches(now, cooldownMs)

        // Guard 9: Echo guard (ignore if notification text matches what DigiMe just sent)
        val recentSent = recentSentEchoGuard[threadKey]
        if (recentSent != null && now - recentSent.second < ECHO_GUARD_WINDOW_MS &&
            recentSent.first.equals(parsed.messageText.trim(), ignoreCase = true)
        ) {
            logger.debug(TAG, "Ignored self-reply echo for ${parsed.senderName}.")
            return
        }

        // Guard 10: Contact Whitelist / Blacklist filter
        val contactAllowed = isContactAllowed(
            container = container,
            mode = settings.contactFilterMode,
            senderName = parsed.senderName,
            conversationTitle = parsed.conversationTitle.orEmpty()
        )
        if (!contactAllowed) {
            logger.info(
                TAG,
                "Blocked by ${settings.contactFilterMode.label}: ${parsed.senderName} (${appRule.appName})."
            )
            return
        }

        // Guard 11: Per-sender cooldown timer (anti-loop protection)
        val lastRepliedAt = senderCooldownTimestamps[threadKey] ?: 0L
        if (now - lastRepliedAt < cooldownMs) {
            val remainingSec = ((cooldownMs - (now - lastRepliedAt)) / 1000L).coerceAtLeast(1L)
            logger.info(
                TAG,
                "Cooldown active for ${parsed.senderName} (${remainingSec}s remaining). Skipped."
            )
            return
        }

        // Reserve cooldown slot immediately so rapid burst messages don't race
        senderCooldownTimestamps[threadKey] = now

        // --- Reply Pipeline ---
        showGeneratingNotification(appRule.appName, parsed.senderName)
        try {
            val facts = container.database.personaFactDao().getEnabledFacts()
            val overrides = container.database.contactOverrideDao().getAll()
            val matchedOverride = container.promptBuilder.findMatchingOverride(
                overrides = overrides,
                senderName = parsed.senderName,
                senderKey = senderKey
            )
            val recentTurns = container.database.conversationMemoryDao()
                .getRecentTurnsChronological(appPackage, senderKey)

            val compiledPrompt = container.promptBuilder.buildReplyPrompt(
                ownerProfile = ownerProfile,
                incomingMessage = parsed.messageText,
                senderName = parsed.senderName,
                contactOverride = matchedOverride,
                facts = facts,
                recentTurns = recentTurns,
                discloseAiReply = settings.discloseAiReply
            )

            val generationResult = container.llmEngine.generateReplyDetailed(
                modelPath = settings.activeModelPath,
                systemPrompt = compiledPrompt.systemPrompt,
                userPrompt = compiledPrompt.userPrompt,
                config = LlmInferenceConfig(
                    preferNpu = settings.useNpuBackend,
                    preferGpu = settings.useGpuBackend,
                    maxTokens = settings.maxTokens,
                    temperature = settings.temperature,
                    topK = settings.topK,
                    idleTimeoutMillis = settings.idleTimeoutMinutes * 60L * 1000L
                )
            )

            generationResult.fold(
                onSuccess = { generated ->
                    val cleanReply = container.promptBuilder.cleanSingleReply(generated.replyText)
                    if (cleanReply.isBlank()) {
                        logger.warn(TAG, "Model returned empty reply for ${parsed.senderName}; not sending.")
                        return@fold
                    }

                    sendInlineReply(replyAction, remoteInput, cleanReply)
                    recentSentEchoGuard[threadKey] = cleanReply to System.currentTimeMillis()
                    senderCooldownTimestamps[threadKey] = System.currentTimeMillis()

                    // Persist to rolling 6-turn memory, chat history, and Dashboard reply logs
                    container.database.conversationMemoryDao().appendTurn(
                        appPackage = appPackage,
                        senderKey = senderKey,
                        isFromOwner = false,
                        messageText = parsed.messageText
                    )
                    container.database.conversationMemoryDao().appendTurn(
                        appPackage = appPackage,
                        senderKey = senderKey,
                        isFromOwner = true,
                        messageText = cleanReply
                    )

                    container.database.chatMessageDao().insert(
                        ChatMessageEntity(
                            contactKey = threadKey,
                            contactName = parsed.senderName,
                            channel = ReplyChannel.NOTIFICATION.displayName,
                            isFromOwner = false,
                            content = parsed.messageText
                        )
                    )
                    container.database.chatMessageDao().insert(
                        ChatMessageEntity(
                            contactKey = threadKey,
                            contactName = parsed.senderName,
                            channel = ReplyChannel.NOTIFICATION.displayName,
                            isFromOwner = true,
                            content = cleanReply
                        )
                    )

                    container.database.replyLogDao().insert(
                        ReplyLogEntity(
                            senderName = parsed.senderName,
                            sourceApp = appRule.appName,
                            channel = appRule.appName,
                            incomingMessage = parsed.messageText,
                            generatedReply = cleanReply,
                            status = ReplyStatus.SENT.name,
                            latencyMillis = generated.durationMillis
                        )
                    )

                    logger.info(
                        TAG,
                        "Auto-replied to ${parsed.senderName} on ${appRule.appName} in ${generated.durationMillis}ms."
                    )
                },
                onFailure = { error ->
                    logger.error(TAG, "Auto-reply failed for ${parsed.senderName}", error)
                    container.database.replyLogDao().insert(
                        ReplyLogEntity(
                            senderName = parsed.senderName,
                            sourceApp = appRule.appName,
                            channel = appRule.appName,
                            incomingMessage = parsed.messageText,
                            generatedReply = error.message ?: "Inference error",
                            status = ReplyStatus.FAILED.name,
                            latencyMillis = 0L
                        )
                    )
                }
            )
        } catch (t: Throwable) {
            logger.error(TAG, "Unexpected error in notification reply pipeline", t)
        } finally {
            cancelGeneratingNotification()
        }
    }

    private fun parseNotificationContent(
        notification: Notification,
        ownerProfile: OwnerProfile
    ): ParsedNotificationMessage? {
        val extras = notification.extras ?: return null
        val messagingStyle = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(notification)

        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val lastMessage = messagingStyle.messages.last()
            val messageText = lastMessage.text?.toString()?.trim().orEmpty()
            val conversationTitle = messagingStyle.conversationTitle?.toString()?.trim()
            val personName = lastMessage.person?.name?.toString()?.trim()
            val userDisplayName = messagingStyle.user.name?.toString()?.trim()

            val isOwn = lastMessage.person == null ||
                (!userDisplayName.isNullOrBlank() && personName.equals(userDisplayName, ignoreCase = true)) ||
                isOwnerAlias(personName, ownerProfile)

            val senderName = personName?.takeIf { it.isNotBlank() }
                ?: conversationTitle?.takeIf { it.isNotBlank() }
                ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?: "Unknown"

            val isGroup = messagingStyle.isGroupConversation ||
                (!conversationTitle.isNullOrBlank() && !conversationTitle.equals(senderName, ignoreCase = true))

            val senderKey = (conversationTitle ?: senderName).lowercase()
            return ParsedNotificationMessage(
                senderName = senderName,
                senderKey = senderKey,
                messageText = messageText,
                conversationTitle = conversationTitle,
                isGroupChat = isGroup,
                isOwnMessage = isOwn
            )
        }

        // Standard extras fallback
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.trim().orEmpty()

        if (rawTitle.isBlank() || rawText.isBlank()) return null

        val extraIsGroup = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        } else {
            false
        }

        // Many apps format group notifications as "GroupName: SenderName"
        val (resolvedSender, resolvedGroupFlag) = if (rawTitle.contains(": ")) {
            val parts = rawTitle.split(": ", limit = 2)
            parts[1].trim() to true
        } else {
            rawTitle to (!conversationTitle.isNullOrBlank() && !conversationTitle.equals(rawTitle, ignoreCase = true))
        }

        val isOwn = isOwnerAlias(resolvedSender, ownerProfile)
        return ParsedNotificationMessage(
            senderName = resolvedSender,
            senderKey = (conversationTitle ?: resolvedSender).lowercase(),
            messageText = rawText,
            conversationTitle = conversationTitle,
            isGroupChat = extraIsGroup || resolvedGroupFlag,
            isOwnMessage = isOwn
        )
    }

    private fun isOwnerAlias(name: String?, ownerProfile: OwnerProfile): Boolean {
        if (name.isNullOrBlank()) return false
        val normalized = name.trim()
        return normalized.equals("You", ignoreCase = true) ||
            normalized.equals("Me", ignoreCase = true) ||
            (ownerProfile.displayName.isNotBlank() && normalized.equals(ownerProfile.displayName, ignoreCase = true)) ||
            (ownerProfile.nickname.isNotBlank() && normalized.equals(ownerProfile.nickname, ignoreCase = true))
    }

    private fun findInlineReplyAction(
        notification: Notification
    ): Pair<NotificationCompat.Action, RemoteInput>? {
        val actionCount = NotificationCompat.getActionCount(notification)
        var fallbackCandidate: Pair<NotificationCompat.Action, RemoteInput>? = null

        for (i in 0 until actionCount) {
            val action = NotificationCompat.getAction(notification, i) ?: continue
            val inputs = action.remoteInputs
            if (inputs.isNullOrEmpty() || action.actionIntent == null) continue

            val firstInput = inputs.firstOrNull() ?: continue
            val isExplicitReply =
                action.semanticAction == NotificationCompat.Action.SEMANTIC_ACTION_REPLY ||
                    action.title?.toString()?.contains("reply", ignoreCase = true) == true

            if (isExplicitReply) {
                return action to firstInput
            }
            if (fallbackCandidate == null) {
                fallbackCandidate = action to firstInput
            }
        }
        return fallbackCandidate
    }

    private fun sendInlineReply(
        action: NotificationCompat.Action,
        remoteInput: RemoteInput,
        replyText: String
    ) {
        val intent = Intent()
        val bundle = Bundle().apply {
            putCharSequence(remoteInput.resultKey, replyText)
        }
        RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
        action.actionIntent?.send(this, 0, intent)
    }

    private suspend fun isContactAllowed(
        container: AppContainer,
        mode: ContactFilterMode,
        senderName: String,
        conversationTitle: String
    ): Boolean {
        val targetListType = when (mode) {
            ContactFilterMode.ALL_EXCEPT_BLACKLIST -> ContactListType.BLACKLIST.name
            ContactFilterMode.ONLY_WHITELIST -> ContactListType.WHITELIST.name
        }
        val entries = container.database.contactRuleDao().getByListType(targetListType)
        val matched = matchesAnyContactRule(entries, senderName, conversationTitle)

        return when (mode) {
            ContactFilterMode.ALL_EXCEPT_BLACKLIST -> !matched
            ContactFilterMode.ONLY_WHITELIST -> matched
        }
    }

    private fun matchesAnyContactRule(
        entries: List<ContactRuleEntity>,
        senderName: String,
        conversationTitle: String
    ): Boolean {
        if (entries.isEmpty()) return false
        val nameLower = senderName.trim().lowercase()
        val convLower = conversationTitle.trim().lowercase()
        val senderDigits = senderName.filter { it.isDigit() }
        val convDigits = conversationTitle.filter { it.isDigit() }

        return entries.any { rule ->
            val keyLower = rule.contactKey.trim().lowercase()
            val labelLower = rule.displayName.trim().lowercase()
            val ruleDigits = rule.contactKey.filter { it.isDigit() }

            keyLower == nameLower ||
                labelLower == nameLower ||
                (convLower.isNotEmpty() && (keyLower == convLower || labelLower == convLower)) ||
                (ruleDigits.length >= 7 && senderDigits.length >= 7 &&
                    (senderDigits.endsWith(ruleDigits) || ruleDigits.endsWith(senderDigits))) ||
                (ruleDigits.length >= 7 && convDigits.length >= 7 &&
                    (convDigits.endsWith(ruleDigits) || ruleDigits.endsWith(convDigits)))
        }
    }

    private fun isScreenLockedOrOff(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val screenOff = powerManager?.isInteractive == false
        val locked = keyguardManager?.isKeyguardLocked == true
        return screenOff || locked
    }

    private fun ensureStatusNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(STATUS_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                STATUS_CHANNEL_ID,
                "DigiMe Reply Activity",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shown briefly while DigiMe generates an offline reply."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun showGeneratingNotification(appName: String, senderName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureStatusNotificationChannel()
        val notification = NotificationCompat.Builder(this, STATUS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_digime)
            .setContentTitle("DigiMe generating reply")
            .setContentText("Replying to $senderName on $appName...")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        runCatching {
            NotificationManagerCompat.from(this).notify(STATUS_NOTIFICATION_ID, notification)
        }
    }

    private fun cancelGeneratingNotification() {
        runCatching {
            NotificationManagerCompat.from(this).cancel(STATUS_NOTIFICATION_ID)
        }
    }

    private fun pruneOldEntries(map: ConcurrentHashMap<String, Long>, now: Long, maxAgeMs: Long) {
        if (map.size < 100) return
        val iterator = map.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value > maxAgeMs) {
                iterator.remove()
            }
        }
    }

    private fun pruneCooldownAndEchoCaches(now: Long, cooldownMs: Long) {
        if (senderCooldownTimestamps.size >= 50) {
            val maxAge = cooldownMs.coerceAtLeast(DEDUP_WINDOW_MS)
            val cooldownIter = senderCooldownTimestamps.entries.iterator()
            while (cooldownIter.hasNext()) {
                if (now - cooldownIter.next().value > maxAge) {
                    cooldownIter.remove()
                }
            }
        }
        if (recentSentEchoGuard.size >= 50) {
            val echoIter = recentSentEchoGuard.entries.iterator()
            while (echoIter.hasNext()) {
                if (now - echoIter.next().value.second > ECHO_GUARD_WINDOW_MS) {
                    echoIter.remove()
                }
            }
        }
    }

    private fun appContainer(): AppContainer? =
        (application as? DigiMeApplication)?.container

    private data class ParsedNotificationMessage(
        val senderName: String,
        val senderKey: String,
        val messageText: String,
        val conversationTitle: String?,
        val isGroupChat: Boolean,
        val isOwnMessage: Boolean
    )

    private companion object {
        const val TAG = "DigiMeNotifListener"
        const val STATUS_CHANNEL_ID = "digime_reply_status"
        const val STATUS_NOTIFICATION_ID = 4102
        const val DEDUP_WINDOW_MS = 60_000L
        const val ECHO_GUARD_WINDOW_MS = 15_000L
    }
}
