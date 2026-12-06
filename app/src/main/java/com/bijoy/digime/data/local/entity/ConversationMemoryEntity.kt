package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "conversation_memory",
    indices = [Index(value = ["appPackage", "senderKey", "timestampMillis"])]
)
data class ConversationMemoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val appPackage: String,
    val senderKey: String,
    val isFromOwner: Boolean,
    val messageText: String,
    val timestampMillis: Long = System.currentTimeMillis()
)
