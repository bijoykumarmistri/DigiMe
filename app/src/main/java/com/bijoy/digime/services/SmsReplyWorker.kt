package com.bijoy.digime.services

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.bijoy.digime.AppContainer
import com.bijoy.digime.DigiMeApplication
import com.bijoy.digime.R
import com.bijoy.digime.ai.LlmInferenceConfig
import com.bijoy.digime.data.local.entity.ChatMessageEntity
import com.bijoy.digime.data.local.entity.ContactRuleEntity
import com.bijoy.digime.data.local.entity.ReplyLogEntity
import com.bijoy.digime.domain.model.ContactFilterMode
import com.bijoy.digime.domain.model.ContactListType
import com.bijoy.digime.domain.model.ReplyStatus
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap

/**
 * Expedited WorkManager worker that runs 100% offline SMS filtering, LiteRT-LM inference,
 * dual-SIM SmsManager reply delivery, and Room history logging.
 */
class SmsReplyWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? DigiMeApplication)?.container
            ?: return Result.failure()
        val logger = container.logger

        val senderAddress = inputData.getString(KEY_SENDER_ADDRESS)?.trim().orEmpty()
        val messageBody = inputData.getString(KEY_MESSAGE_BODY)?.trim().orEmpty()
        val subscriptionId = inputData.getInt(
            KEY_SUBSCRIPTION_ID,
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        )

        if (senderAddress.isBlank() || messageBody.isBlank()) {
            return Result.success()
        }

        val settings = container.preferencesRepository.appSettings.first()

        // Guard 1: Master Switch + SMS Auto-Reply Toggle
        if (!settings.masterEnabled || !settings.smsAutoReplyEnabled) {
            logger.debug(TAG, "Skipped SMS from $senderAddress: master or SMS auto-reply disabled.")
            return Result.success()
        }

        // Guard 2: Runtime SEND_SMS permission check (never crash if denied)
        if (ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.SEND_SMS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            logger.warn(TAG, "Skipped SMS reply to $senderAddress: SEND_SMS permission not granted.")
            return Result.success()
        }

        // Guard 3: Active model check
        if (settings.activeModelPath.isBlank()) {
            logger.warn(TAG, "Skipped SMS reply to $senderAddress: no .litertlm model selected.")
            return Result.success()
        }

        // Guard 4: Screen locked / off guard
        if (settings.replyOnlyWhenScreenLockedOrOff && !isScreenLockedOrOff()) {
            logger.debug(TAG, "Skipped SMS from $senderAddress: screen is unlocked and active.")
            return Result.success()
        }

        // Guard 5: Strict OTP / Promotional / Transactional / Shortcode filter
        if (settings.smsOtpSpamFilterEnabled) {
            val blockReason = evaluateOtpSpamFilter(senderAddress, messageBody)
            if (blockReason != null) {
                logger.info(TAG, "Filtered SMS from $senderAddress: $blockReason")
                return Result.success()
            }
        }

        // Guard 6: Whitelist / Blacklist filter
        if (!isContactAllowed(container, settings.contactFilterMode, senderAddress)) {
            logger.info(
                TAG,
                "SMS sender $senderAddress blocked by ${settings.contactFilterMode.label}."
            )
            return Result.success()
        }

        // Guard 7: Per-number cooldown timer
        val normalizedNumber = normalizeNumberKey(senderAddress)
        val cooldownMs = settings.cooldownSeconds * 1000L
        val now = System.currentTimeMillis()
        pruneStaleCooldowns(now, cooldownMs)
        val lastRepliedAt = numberCooldownMap[normalizedNumber] ?: 0L
        if (now - lastRepliedAt < cooldownMs) {
            val remaining = ((cooldownMs - (now - lastRepliedAt)) / 1000L).coerceAtLeast(1L)
            logger.info(TAG, "SMS cooldown active for $senderAddress (${remaining}s left). Skipped.")
            return Result.success()
        }

        // Guard 8: Daily SMS safety cap (atomic check + increment)
        val quotaReserved = container.preferencesRepository.tryConsumeDailySmsQuota()
        if (!quotaReserved) {
            logger.warn(
                TAG,
                "Daily SMS safety cap reached (${settings.dailySmsCap}/day). Skipped reply to $senderAddress."
            )
            return Result.success()
        }

        // Reserve cooldown immediately
        numberCooldownMap[normalizedNumber] = now

        // Promote to shortService foreground worker while running multi-second local LLM inference
        runCatching {
            setForeground(createForegroundInfo(senderAddress))
        }

        val ownerProfile = container.preferencesRepository.ownerProfile.first()
        val facts = container.database.personaFactDao().getEnabledFacts()
        val overrides = container.database.contactOverrideDao().getAll()
        val matchedOverride = container.promptBuilder.findMatchingOverride(
            overrides = overrides,
            senderName = senderAddress,
            senderKey = normalizedNumber
        )
        val recentTurns = container.database.conversationMemoryDao()
            .getRecentTurnsChronological(SMS_APP_PACKAGE, normalizedNumber)

        val compiledPrompt = container.promptBuilder.buildReplyPrompt(
            ownerProfile = ownerProfile,
            incomingMessage = messageBody,
            senderName = matchedOverride?.displayName ?: senderAddress,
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
                    logger.warn(TAG, "Model produced empty SMS reply for $senderAddress; not sending.")
                    return Result.success()
                }

                sendOfflineSms(
                    destinationAddress = senderAddress,
                    messageText = cleanReply,
                    subscriptionId = subscriptionId
                )
                numberCooldownMap[normalizedNumber] = System.currentTimeMillis()

                // Persist to rolling memory, chat history, and Dashboard reply feed
                val senderLabel = matchedOverride?.displayName?.takeIf { it.isNotBlank() } ?: senderAddress
                container.database.conversationMemoryDao().appendTurn(
                    appPackage = SMS_APP_PACKAGE,
                    senderKey = normalizedNumber,
                    isFromOwner = false,
                    messageText = messageBody
                )
                container.database.conversationMemoryDao().appendTurn(
                    appPackage = SMS_APP_PACKAGE,
                    senderKey = normalizedNumber,
                    isFromOwner = true,
                    messageText = cleanReply
                )

                container.database.chatMessageDao().insert(
                    ChatMessageEntity(
                        contactKey = "$SMS_APP_PACKAGE|$normalizedNumber",
                        contactName = senderLabel,
                        channel = SOURCE_TAG,
                        isFromOwner = false,
                        content = messageBody
                    )
                )
                container.database.chatMessageDao().insert(
                    ChatMessageEntity(
                        contactKey = "$SMS_APP_PACKAGE|$normalizedNumber",
                        contactName = senderLabel,
                        channel = SOURCE_TAG,
                        isFromOwner = true,
                        content = cleanReply
                    )
                )

                container.database.replyLogDao().insert(
                    ReplyLogEntity(
                        senderName = senderLabel,
                        sourceApp = SOURCE_TAG,
                        channel = SOURCE_TAG,
                        incomingMessage = messageBody,
                        generatedReply = cleanReply,
                        status = ReplyStatus.SENT.name,
                        latencyMillis = generated.durationMillis
                    )
                )

                logger.info(
                    TAG,
                    "Sent offline SMS reply to $senderLabel in ${generated.durationMillis}ms (subId=$subscriptionId)."
                )
            },
            onFailure = { error ->
                logger.error(TAG, "Offline SMS inference failed for $senderAddress", error)
                container.database.replyLogDao().insert(
                    ReplyLogEntity(
                        senderName = senderAddress,
                        sourceApp = SOURCE_TAG,
                        channel = SOURCE_TAG,
                        incomingMessage = messageBody,
                        generatedReply = error.message ?: "Offline SMS inference failed",
                        status = ReplyStatus.FAILED.name,
                        latencyMillis = 0L
                    )
                )
            }
        )

        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val sender = inputData.getString(KEY_SENDER_ADDRESS) ?: "SMS"
        return createForegroundInfo(sender)
    }

    private fun createForegroundInfo(senderAddress: String): ForegroundInfo {
        ensureSmsChannel()
        val notification = NotificationCompat.Builder(applicationContext, SMS_STATUS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_digime)
            .setContentTitle("DigiMe Offline SMS")
            .setContentText("Generating offline reply to $senderAddress...")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(
                SMS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
            )
        } else {
            ForegroundInfo(SMS_NOTIFICATION_ID, notification)
        }
    }

    private fun ensureSmsChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (nm.getNotificationChannel(SMS_STATUS_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                SMS_STATUS_CHANNEL_ID,
                "DigiMe Offline SMS",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active briefly while DigiMe generates an offline SMS reply."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun sendOfflineSms(
        destinationAddress: String,
        messageText: String,
        subscriptionId: Int
    ) {
        val smsManager = resolveSmsManager(subscriptionId)
        val parts = smsManager.divideMessage(messageText)
        if (parts.size > 1) {
            smsManager.sendMultipartTextMessage(destinationAddress, null, parts, null, null)
        } else {
            smsManager.sendTextMessage(destinationAddress, null, messageText, null, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(subscriptionId: Int): SmsManager {
        val validSubId = subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subscriptionId >= 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = applicationContext.getSystemService(SmsManager::class.java)
            if (validSubId) base.createForSubscriptionId(subscriptionId) else base
        } else {
            if (validSubId) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    private fun evaluateOtpSpamFilter(senderAddress: String, messageBody: String): String? {
        // 1. Alphanumeric sender IDs (e.g., "AD-HDFCBK", "VM-JIOINF")
        if (senderAddress.any { it.isLetter() }) {
            return "alphanumeric sender ID"
        }

        // 2. Shortcodes (< 7 digits)
        val digitsOnly = senderAddress.filter { it.isDigit() }
        if (digitsOnly.length < 7) {
            return "shortcode (< 7 digits)"
        }

        // 3. Common OTP / transactional / banking keywords
        val lowerBody = messageBody.lowercase()
        val matchedKeyword = OTP_SPAM_KEYWORDS.firstOrNull { keyword ->
            lowerBody.contains(keyword)
        }
        if (matchedKeyword != null) {
            return "matched transactional/OTP keyword \"$matchedKeyword\""
        }

        return null
    }

    private suspend fun isContactAllowed(
        container: AppContainer,
        mode: ContactFilterMode,
        senderAddress: String
    ): Boolean {
        val targetListType = when (mode) {
            ContactFilterMode.ALL_EXCEPT_BLACKLIST -> ContactListType.BLACKLIST.name
            ContactFilterMode.ONLY_WHITELIST -> ContactListType.WHITELIST.name
        }
        val entries = container.database.contactRuleDao().getByListType(targetListType)
        val matched = matchesNumberRule(entries, senderAddress)
        return when (mode) {
            ContactFilterMode.ALL_EXCEPT_BLACKLIST -> !matched
            ContactFilterMode.ONLY_WHITELIST -> matched
        }
    }

    private fun matchesNumberRule(entries: List<ContactRuleEntity>, senderAddress: String): Boolean {
        if (entries.isEmpty()) return false
        val senderLower = senderAddress.trim().lowercase()
        val senderDigits = senderAddress.filter { it.isDigit() }
        return entries.any { rule ->
            val keyLower = rule.contactKey.trim().lowercase()
            val ruleDigits = rule.contactKey.filter { it.isDigit() }
            keyLower == senderLower ||
                (ruleDigits.length >= 7 && senderDigits.length >= 7 &&
                    (senderDigits.endsWith(ruleDigits) || ruleDigits.endsWith(senderDigits)))
        }
    }

    private fun isScreenLockedOrOff(): Boolean {
        val powerManager = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val keyguardManager = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return (powerManager?.isInteractive == false) || (keyguardManager?.isKeyguardLocked == true)
    }

    private fun normalizeNumberKey(address: String): String {
        val digits = address.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else address.trim().lowercase()
    }

    private fun pruneStaleCooldowns(now: Long, cooldownMs: Long) {
        if (numberCooldownMap.size < 50) return
        val maxAge = cooldownMs.coerceAtLeast(60_000L)
        val iterator = numberCooldownMap.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value > maxAge) {
                iterator.remove()
            }
        }
    }

    companion object {
        const val KEY_SENDER_ADDRESS = "sender_address"
        const val KEY_MESSAGE_BODY = "message_body"
        const val KEY_SUBSCRIPTION_ID = "subscription_id"

        const val SOURCE_TAG = "SMS (Offline)"
        private const val SMS_APP_PACKAGE = "com.bijoy.digime.sms"
        private const val TAG = "SmsReplyWorker"
        private const val SMS_STATUS_CHANNEL_ID = "digime_offline_sms_status"
        private const val SMS_NOTIFICATION_ID = 4103

        private val numberCooldownMap = ConcurrentHashMap<String, Long>()

        private val OTP_SPAM_KEYWORDS = listOf(
            "otp",
            "verification code",
            "do not share",
            "credited",
            "debited",
            "one time password",
            "one-time password",
            "a/c",
            "upi ref",
            "txn"
        )
    }
}
