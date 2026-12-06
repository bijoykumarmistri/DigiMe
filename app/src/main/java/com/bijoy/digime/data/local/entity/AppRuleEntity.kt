package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_rules")
data class AppRuleEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false
) {
    companion object {
        val DEFAULT_APPS: List<AppRuleEntity> = listOf(
            AppRuleEntity("com.whatsapp", "WhatsApp", isEnabled = true, isDefault = true),
            AppRuleEntity("com.whatsapp.w4b", "WhatsApp Business", isEnabled = true, isDefault = true),
            AppRuleEntity("org.telegram.messenger", "Telegram", isEnabled = true, isDefault = true),
            AppRuleEntity("org.telegram.messenger.web", "Telegram (Direct/Web)", isEnabled = true, isDefault = true),
            AppRuleEntity("com.instagram.android", "Instagram", isEnabled = true, isDefault = true),
            AppRuleEntity("com.facebook.orca", "Messenger", isEnabled = true, isDefault = true),
            AppRuleEntity("com.google.android.gm", "Gmail", isEnabled = false, isDefault = true),
            AppRuleEntity("com.google.android.apps.messaging", "Google Messages", isEnabled = true, isDefault = true)
        )
    }
}
