package com.bijoy.digime.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bijoy.digime.data.local.entity.ReplyLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReplyLogDao {

    @Query("SELECT * FROM reply_logs ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 25): Flow<List<ReplyLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ReplyLogEntity): Long

    @Query("DELETE FROM reply_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reply_logs")
    suspend fun clearAll()
}
