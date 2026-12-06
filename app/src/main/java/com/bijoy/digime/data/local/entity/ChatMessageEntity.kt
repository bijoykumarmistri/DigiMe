package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["contactKey", "timestampMillis"])]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val contactKey: String,
    val contactName: String,
    val channel: String,
    val isFromOwner: Boolean,
    val content: String,
    val timestampMillis: Long = System.currentTimeMillis()
)
