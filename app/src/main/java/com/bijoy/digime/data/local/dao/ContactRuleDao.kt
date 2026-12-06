package com.bijoy.digime.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bijoy.digime.data.local.entity.ContactRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactRuleDao {

    @Query("SELECT * FROM contact_rules ORDER BY listType ASC, displayName ASC")
    fun observeAllRules(): Flow<List<ContactRuleEntity>>

    @Query("SELECT * FROM contact_rules WHERE listType = :listType ORDER BY displayName ASC")
    suspend fun getByListType(listType: String): List<ContactRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: ContactRuleEntity): Long

    @Delete
    suspend fun delete(rule: ContactRuleEntity)
}
