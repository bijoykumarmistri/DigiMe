package com.bijoy.digime.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bijoy.digime.data.local.entity.ChatMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {

    @Query("SELECT * FROM chat_messages WHERE contactKey = :contactKey ORDER BY timestampMillis DESC LIMIT :limit")
    suspend fun getRecentForContact(contactKey: String, limit: Int = 20): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE contactKey = :contactKey ORDER BY timestampMillis ASC")
    fun observeForContact(contactKey: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE contactKey = :contactKey")
    suspend fun clearForContact(contactKey: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}
