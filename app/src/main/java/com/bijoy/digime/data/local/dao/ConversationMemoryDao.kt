package com.bijoy.digime.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.bijoy.digime.data.local.entity.ConversationMemoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * Stores a bounded rolling window of the last 6 messages per (appPackage, senderKey)
 * so local small models retain multi-turn context without exceeding context limits.
 */
@Dao
interface ConversationMemoryDao {

    @Query(
        "SELECT * FROM conversation_memory " +
            "WHERE appPackage = :appPackage AND senderKey = :senderKey " +
            "ORDER BY timestampMillis DESC, id DESC LIMIT :limit"
    )
    suspend fun getRecentTurnsDesc(
        appPackage: String,
        senderKey: String,
        limit: Int = MAX_TURNS_PER_THREAD
    ): List<ConversationMemoryEntity>

    @Query(
        "SELECT * FROM conversation_memory " +
            "WHERE appPackage = :appPackage AND senderKey = :senderKey " +
            "ORDER BY timestampMillis ASC, id ASC"
    )
    fun observeTurns(appPackage: String, senderKey: String): Flow<List<ConversationMemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(turn: ConversationMemoryEntity): Long

    @Query(
        "DELETE FROM conversation_memory " +
            "WHERE appPackage = :appPackage AND senderKey = :senderKey " +
            "AND id NOT IN (" +
            "SELECT id FROM conversation_memory " +
            "WHERE appPackage = :appPackage AND senderKey = :senderKey " +
            "ORDER BY timestampMillis DESC, id DESC LIMIT :limit" +
            ")"
    )
    suspend fun trimToLatest(
        appPackage: String,
        senderKey: String,
        limit: Int = MAX_TURNS_PER_THREAD
    )

    @Transaction
    suspend fun appendTurn(
        appPackage: String,
        senderKey: String,
        isFromOwner: Boolean,
        messageText: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        insert(
            ConversationMemoryEntity(
                appPackage = appPackage,
                senderKey = senderKey,
                isFromOwner = isFromOwner,
                messageText = messageText.trim(),
                timestampMillis = timestampMillis
            )
        )
        trimToLatest(appPackage = appPackage, senderKey = senderKey, limit = MAX_TURNS_PER_THREAD)
    }

    suspend fun getRecentTurnsChronological(
        appPackage: String,
        senderKey: String,
        limit: Int = MAX_TURNS_PER_THREAD
    ): List<ConversationMemoryEntity> {
        return getRecentTurnsDesc(appPackage, senderKey, limit).reversed()
    }

    @Query("DELETE FROM conversation_memory WHERE appPackage = :appPackage AND senderKey = :senderKey")
    suspend fun clearThread(appPackage: String, senderKey: String)

    @Query("DELETE FROM conversation_memory")
    suspend fun clearAll()

    companion object {
        const val MAX_TURNS_PER_THREAD = 6
    }
}
