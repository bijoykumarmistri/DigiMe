package com.bijoy.digime.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.domain.model.ContactFilterMode
import com.bijoy.digime.domain.model.OwnerProfile
import com.bijoy.digime.domain.model.ThemeMode
import com.bijoy.digime.domain.model.WritingTone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.digiMeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "digime_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val ACTIVE_MODEL_PATH = stringPreferencesKey("active_model_path")
        val ACTIVE_MODEL_NAME = stringPreferencesKey("active_model_name")
        val USE_NPU_BACKEND = booleanPreferencesKey("use_npu_backend")
        val USE_GPU_BACKEND = booleanPreferencesKey("use_gpu_backend")
        val MAX_TOKENS = intPreferencesKey("llm_max_tokens")
        val TEMPERATURE = floatPreferencesKey("llm_temperature")
        val TOP_K = intPreferencesKey("llm_top_k")
        val IDLE_TIMEOUT_MINUTES = intPreferencesKey("llm_idle_timeout_minutes")
        val DISCLOSE_AI_REPLY = booleanPreferencesKey("disclose_ai_reply")

        // Auto-reply safety guards
        val IGNORE_GROUP_CHATS = booleanPreferencesKey("ignore_group_chats")
        val REPLY_ONLY_SCREEN_LOCKED_OR_OFF = booleanPreferencesKey("reply_only_screen_locked_or_off")
        val COOLDOWN_SECONDS = intPreferencesKey("cooldown_seconds")
        val CONTACT_FILTER_MODE = stringPreferencesKey("contact_filter_mode")

        // Offline SMS settings & daily cap counter
        val SMS_AUTO_REPLY_ENABLED = booleanPreferencesKey("sms_auto_reply_enabled")
        val SMS_OTP_SPAM_FILTER_ENABLED = booleanPreferencesKey("sms_otp_spam_filter_enabled")
        val DAILY_SMS_CAP = intPreferencesKey("daily_sms_cap")
        val SMS_SENT_DATE_KEY = stringPreferencesKey("sms_sent_date_key")
        val SMS_SENT_COUNT = intPreferencesKey("sms_sent_count")

        // In-chat keyboard suggestion overlay
        val IN_CHAT_SUGGESTIONS_ENABLED = booleanPreferencesKey("in_chat_suggestions_enabled")
        val AUTO_SUGGEST_ON_OPEN = booleanPreferencesKey("auto_suggest_on_open")

        // Owner Persona fields
        val OWNER_DISPLAY_NAME = stringPreferencesKey("owner_display_name")
        val OWNER_NICKNAME = stringPreferencesKey("owner_nickname")
        val OWNER_SHORT_BIO = stringPreferencesKey("owner_short_bio")
        val OWNER_MEMORY_SUMMARY = stringPreferencesKey("owner_memory_summary")
        val OWNER_CURRENT_STATUS = stringPreferencesKey("owner_current_status")
        val OWNER_PREFERRED_LANGUAGES = stringPreferencesKey("owner_preferred_languages")
        val OWNER_MATCH_SENDER_LANGUAGE = booleanPreferencesKey("owner_match_sender_language")
        val OWNER_WRITING_TONE = stringPreferencesKey("owner_writing_tone")
        val OWNER_USE_EMOJIS = booleanPreferencesKey("owner_use_emojis")
        val OWNER_MAX_REPLY_SENTENCES = intPreferencesKey("owner_max_reply_sentences")
    }

    private val safePreferences: Flow<Preferences> = context.digiMeDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val appSettings: Flow<AppSettings> = safePreferences.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(rawTheme) }.getOrDefault(ThemeMode.SYSTEM)
        val rawFilter = prefs[Keys.CONTACT_FILTER_MODE] ?: ContactFilterMode.ALL_EXCEPT_BLACKLIST.name
        val filterMode = runCatching { ContactFilterMode.valueOf(rawFilter) }
            .getOrDefault(ContactFilterMode.ALL_EXCEPT_BLACKLIST)

        val todayKey = currentDateKey()
        val storedDate = prefs[Keys.SMS_SENT_DATE_KEY]
        val sentToday = if (storedDate == todayKey) (prefs[Keys.SMS_SENT_COUNT] ?: 0) else 0

        AppSettings(
            masterEnabled = prefs[Keys.MASTER_ENABLED] ?: false,
            themeMode = themeMode,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
            activeModelPath = prefs[Keys.ACTIVE_MODEL_PATH] ?: "",
            activeModelName = prefs[Keys.ACTIVE_MODEL_NAME] ?: "",
            useNpuBackend = prefs[Keys.USE_NPU_BACKEND] ?: false,
            useGpuBackend = prefs[Keys.USE_GPU_BACKEND] ?: true,
            maxTokens = prefs[Keys.MAX_TOKENS] ?: 128,
            temperature = prefs[Keys.TEMPERATURE] ?: 0.6f,
            topK = prefs[Keys.TOP_K] ?: 40,
            idleTimeoutMinutes = prefs[Keys.IDLE_TIMEOUT_MINUTES] ?: 3,
            discloseAiReply = prefs[Keys.DISCLOSE_AI_REPLY] ?: false,
            ignoreGroupChats = prefs[Keys.IGNORE_GROUP_CHATS] ?: true,
            replyOnlyWhenScreenLockedOrOff = prefs[Keys.REPLY_ONLY_SCREEN_LOCKED_OR_OFF] ?: false,
            cooldownSeconds = (prefs[Keys.COOLDOWN_SECONDS] ?: 15).coerceIn(5, 120),
            contactFilterMode = filterMode,
            smsAutoReplyEnabled = prefs[Keys.SMS_AUTO_REPLY_ENABLED] ?: false,
            smsOtpSpamFilterEnabled = prefs[Keys.SMS_OTP_SPAM_FILTER_ENABLED] ?: true,
            dailySmsCap = (prefs[Keys.DAILY_SMS_CAP] ?: 30).coerceIn(5, 100),
            smsSentTodayCount = sentToday,
            inChatSuggestionsEnabled = prefs[Keys.IN_CHAT_SUGGESTIONS_ENABLED] ?: false,
            autoSuggestOnOpen = prefs[Keys.AUTO_SUGGEST_ON_OPEN] ?: false
        )
    }

    val ownerProfile: Flow<OwnerProfile> = safePreferences.map { prefs ->
        val rawLangs = prefs[Keys.OWNER_PREFERRED_LANGUAGES]
        val languages = if (rawLangs.isNullOrBlank()) {
            listOf("English", "Bengali", "Hinglish")
        } else {
            rawLangs.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }

        val rawTone = prefs[Keys.OWNER_WRITING_TONE] ?: WritingTone.CASUAL.name
        val tone = runCatching { WritingTone.valueOf(rawTone) }.getOrDefault(WritingTone.CASUAL)

        OwnerProfile(
            displayName = prefs[Keys.OWNER_DISPLAY_NAME] ?: "",
            nickname = prefs[Keys.OWNER_NICKNAME] ?: "",
            shortBio = prefs[Keys.OWNER_SHORT_BIO] ?: "",
            memorySummary = prefs[Keys.OWNER_MEMORY_SUMMARY] ?: "",
            currentStatus = prefs[Keys.OWNER_CURRENT_STATUS] ?: "Available",
            preferredLanguages = languages,
            matchSenderLanguage = prefs[Keys.OWNER_MATCH_SENDER_LANGUAGE] ?: true,
            writingTone = tone,
            useEmojis = prefs[Keys.OWNER_USE_EMOJIS] ?: false,
            maxReplySentences = (prefs[Keys.OWNER_MAX_REPLY_SENTENCES] ?: 2).coerceIn(1, 2)
        )
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.MASTER_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setActiveModel(name: String, path: String) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_MODEL_NAME] = name
            prefs[Keys.ACTIVE_MODEL_PATH] = path
        }
    }

    suspend fun clearActiveModel() {
        setActiveModel(name = "", path = "")
    }

    suspend fun setUseNpuBackend(useNpu: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.USE_NPU_BACKEND] = useNpu }
    }

    suspend fun setUseGpuBackend(useGpu: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.USE_GPU_BACKEND] = useGpu }
    }

    suspend fun setMaxTokens(maxTokens: Int) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.MAX_TOKENS] = maxTokens.coerceIn(32, 1024) }
    }

    suspend fun setTemperature(temperature: Float) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.TEMPERATURE] = temperature.coerceIn(0.0f, 1.5f) }
    }

    suspend fun setTopK(topK: Int) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.TOP_K] = topK.coerceIn(1, 100) }
    }

    suspend fun setIdleTimeoutMinutes(minutes: Int) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.IDLE_TIMEOUT_MINUTES] = minutes.coerceIn(1, 30) }
    }

    suspend fun setDiscloseAiReply(disclose: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.DISCLOSE_AI_REPLY] = disclose }
    }

    suspend fun setIgnoreGroupChats(ignore: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.IGNORE_GROUP_CHATS] = ignore }
    }

    suspend fun setReplyOnlyWhenScreenLockedOrOff(onlyWhenLockedOrOff: Boolean) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.REPLY_ONLY_SCREEN_LOCKED_OR_OFF] = onlyWhenLockedOrOff
        }
    }

    suspend fun setCooldownSeconds(seconds: Int) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.COOLDOWN_SECONDS] = seconds.coerceIn(5, 120)
        }
    }

    suspend fun setContactFilterMode(mode: ContactFilterMode) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.CONTACT_FILTER_MODE] = mode.name
        }
    }

    suspend fun setSmsAutoReplyEnabled(enabled: Boolean) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.SMS_AUTO_REPLY_ENABLED] = enabled
        }
    }

    suspend fun setSmsOtpSpamFilterEnabled(enabled: Boolean) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.SMS_OTP_SPAM_FILTER_ENABLED] = enabled
        }
    }

    suspend fun setDailySmsCap(cap: Int) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.DAILY_SMS_CAP] = cap.coerceIn(5, 100)
        }
    }

    suspend fun setInChatSuggestionsEnabled(enabled: Boolean) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.IN_CHAT_SUGGESTIONS_ENABLED] = enabled
        }
    }

    suspend fun setAutoSuggestOnOpen(enabled: Boolean) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.AUTO_SUGGEST_ON_OPEN] = enabled
        }
    }

    /**
     * Atomically checks the daily SMS safety cap and increments today's count if allowed.
     * Returns true if the slot was reserved, false if the daily cap has been reached.
     */
    suspend fun tryConsumeDailySmsQuota(): Boolean {
        var allowed = false
        val todayKey = currentDateKey()
        context.digiMeDataStore.edit { prefs ->
            val cap = (prefs[Keys.DAILY_SMS_CAP] ?: 30).coerceIn(5, 100)
            val storedDate = prefs[Keys.SMS_SENT_DATE_KEY]
            val currentCount = if (storedDate == todayKey) (prefs[Keys.SMS_SENT_COUNT] ?: 0) else 0
            if (currentCount < cap) {
                prefs[Keys.SMS_SENT_DATE_KEY] = todayKey
                prefs[Keys.SMS_SENT_COUNT] = currentCount + 1
                allowed = true
            }
        }
        return allowed
    }

    suspend fun updateOwnerProfile(profile: OwnerProfile) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.OWNER_DISPLAY_NAME] = profile.displayName.trim()
            prefs[Keys.OWNER_NICKNAME] = profile.nickname.trim()
            prefs[Keys.OWNER_SHORT_BIO] = profile.shortBio.trim()
            prefs[Keys.OWNER_MEMORY_SUMMARY] = profile.memorySummary.trim()
                .take(OwnerProfile.MAX_MEMORY_SUMMARY_CHARS)
            prefs[Keys.OWNER_CURRENT_STATUS] = profile.currentStatus.trim().ifBlank { "Available" }
            prefs[Keys.OWNER_PREFERRED_LANGUAGES] = profile.preferredLanguages.joinToString(",")
            prefs[Keys.OWNER_MATCH_SENDER_LANGUAGE] = profile.matchSenderLanguage
            prefs[Keys.OWNER_WRITING_TONE] = profile.writingTone.name
            prefs[Keys.OWNER_USE_EMOJIS] = profile.useEmojis
            prefs[Keys.OWNER_MAX_REPLY_SENTENCES] = profile.maxReplySentences.coerceIn(1, 2)
        }
    }

    suspend fun setMemorySummary(summary: String) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.OWNER_MEMORY_SUMMARY] = summary.trim()
                .take(OwnerProfile.MAX_MEMORY_SUMMARY_CHARS)
        }
    }

    suspend fun setOwnerStatus(status: String) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.OWNER_CURRENT_STATUS] = status.trim().ifBlank { "Available" }
        }
    }

    suspend fun setWritingTone(tone: WritingTone) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.OWNER_WRITING_TONE] = tone.name }
    }

    suspend fun setUseEmojis(useEmojis: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.OWNER_USE_EMOJIS] = useEmojis }
    }

    suspend fun setMaxReplySentences(sentences: Int) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.OWNER_MAX_REPLY_SENTENCES] = sentences.coerceIn(1, 2)
        }
    }

    suspend fun setMatchSenderLanguage(match: Boolean) {
        context.digiMeDataStore.edit { prefs -> prefs[Keys.OWNER_MATCH_SENDER_LANGUAGE] = match }
    }

    suspend fun setPreferredLanguages(languages: List<String>) {
        context.digiMeDataStore.edit { prefs ->
            prefs[Keys.OWNER_PREFERRED_LANGUAGES] = languages.joinToString(",")
        }
    }

    private fun currentDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
