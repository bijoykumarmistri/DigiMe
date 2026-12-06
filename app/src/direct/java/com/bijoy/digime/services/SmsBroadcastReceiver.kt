package com.bijoy.digime.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.bijoy.digime.DigiMeApplication

/**
 * Receives incoming SMS broadcasts, reassembles multipart messages via
 * [Telephony.Sms.Intents.getMessagesFromIntent], and hands off offline LLM
 * inference + sending to an expedited [SmsReplyWorker].
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val logger = (context.applicationContext as? DigiMeApplication)?.container?.logger

        // Extract dual-SIM subscription ID if present
        val subscriptionId = extractSubscriptionId(intent)

        // Reassemble multipart SMS grouped by originating sender address
        val groupedBodies = LinkedHashMap<String, StringBuilder>()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress
                ?.takeIf { it.isNotBlank() }
                ?: sms.originatingAddress
                ?: continue
            val bodyPart = sms.messageBody ?: ""
            groupedBodies.getOrPut(sender) { StringBuilder() }.append(bodyPart)
        }

        val workManager = WorkManager.getInstance(context.applicationContext)

        for ((senderAddress, bodyBuilder) in groupedBodies) {
            val fullMessage = bodyBuilder.toString().trim()
            if (fullMessage.isBlank()) continue

            logger?.debug(
                TAG,
                "SMS received from $senderAddress (${fullMessage.length} chars, subId=$subscriptionId); enqueueing SmsReplyWorker."
            )

            val inputData = workDataOf(
                SmsReplyWorker.KEY_SENDER_ADDRESS to senderAddress,
                SmsReplyWorker.KEY_MESSAGE_BODY to fullMessage,
                SmsReplyWorker.KEY_SUBSCRIPTION_ID to subscriptionId
            )

            val request = OneTimeWorkRequestBuilder<SmsReplyWorker>()
                .setInputData(inputData)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            val uniqueName = "digime_sms_${senderAddress.filter { it.isLetterOrDigit() }.takeLast(12)}"
            workManager.enqueueUniqueWork(
                uniqueName,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }

    private fun extractSubscriptionId(intent: Intent): Int {
        val extras = intent.extras ?: return SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val candidates = listOf(
            "subscription",
            "android.telephony.extra.SUBSCRIPTION_INDEX",
            "sub_id"
        )
        for (key in candidates) {
            if (extras.containsKey(key)) {
                val value = extras.getInt(key, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
                if (value != SubscriptionManager.INVALID_SUBSCRIPTION_ID && value >= 0) {
                    return value
                }
            }
        }
        return SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    private companion object {
        const val TAG = "SmsBroadcastReceiver"
    }
}
