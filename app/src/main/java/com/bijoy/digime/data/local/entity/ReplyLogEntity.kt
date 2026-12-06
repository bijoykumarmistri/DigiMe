package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reply_logs",
    indices = [Index(value = ["timestampMillis"])]
)
data class ReplyLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val senderName: String,
    val sourceApp: String,
    val channel: String,
    val incomingMessage: String,
    val generatedReply: String,
    val status: String,
    val latencyMillis: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis()
)
